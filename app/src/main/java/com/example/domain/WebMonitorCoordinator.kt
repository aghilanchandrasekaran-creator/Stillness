package com.example.domain

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import com.example.data.local.WebBlockMode
import com.example.data.local.WebRuleEntity
import com.example.data.preferences.WellnessSettings
import com.example.data.preferences.WellnessSettingsRepository
import com.example.data.repository.WellnessRepository
import com.example.service.BreakLockActivity
import com.example.service.BreakOverlayController
import com.example.service.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

@Immutable
data class WebLiveState(
    val isVpnRunning: Boolean = false,
    val isWebGuardEnabled: Boolean = false,
    val activeDomain: String? = null,
    val activeLabel: String? = null,
    val elapsedSeconds: Int = 0,
    val sessionLimitSeconds: Int = 15 * 60,
    val isOnWebBreak: Boolean = false,
    val breakRemainingSeconds: Int = 0,
    val breakTotalSeconds: Int = 5 * 60,
    val breakReasonLabel: String = "",
    val lastBlockedDomain: String? = null,
    val lastBlockedLabel: String? = null,
    val lastBlockedTimestampMillis: Long = 0L,
    val queriesProcessed: Long = 0L,
    val isPrivateDnsActive: Boolean = false,
    val privateDnsServerName: String? = null
)

class WebMonitorCoordinator(
    private val context: Context,
    private val settingsRepository: WellnessSettingsRepository,
    private val wellnessRepository: WellnessRepository,
    private val notificationHelper: NotificationHelper,
    private val overlayController: BreakOverlayController,
    private val isBrowserForeground: () -> Boolean = { true },
    private val isExcludedSurfaceForeground: () -> Boolean = { false }
) {
    enum class DomainDecision {
        ALLOW,
        ALLOW_TIMED,
        BLOCK
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val _webLiveState = MutableStateFlow(WebLiveState())
    val webLiveState: StateFlow<WebLiveState> = _webLiveState.asStateFlow()

    @Volatile
    private var currentSettings: WellnessSettings = WellnessSettings()

    @Volatile
    private var enabledRules: List<WebRuleEntity> = emptyList()

    @Volatile
    private var isVpnActive: Boolean = false

    private val sessionTracker = WebTimedSessionTracker()

    @Volatile
    private var lastTimedTickElapsedMs: Long = 0L

    @Volatile
    private var lastBlockedDomain: String? = null

    @Volatile
    private var lastBlockedLabel: String? = null

    @Volatile
    private var lastBlockedAtMillis: Long = 0L

    @Volatile
    private var queriesProcessedCount: Long = 0L

    @Volatile
    private var privateDnsActive: Boolean = false

    @Volatile
    private var privateDnsHost: String? = null

    private val lastAttemptRecordedByDomain = ConcurrentHashMap<String, Long>()

    init {
        observeConfig()
        startTickerLoop()
    }

    fun setVpnRunning(running: Boolean) {
        isVpnActive = running
        if (!running) {
            lastTimedTickElapsedMs = 0L
        }
        publishSnapshot()
    }

    fun updateNetworkDnsStatus(isPrivateDnsActive: Boolean, serverName: String?) {
        val cleanHost = serverName?.takeIf { it.isNotBlank() }
        if (privateDnsActive != isPrivateDnsActive || privateDnsHost != cleanHost) {
            privateDnsActive = isPrivateDnsActive
            privateDnsHost = cleanHost
            publishSnapshot()
        }
    }

    fun recordQueryProcessed() {
        queriesProcessedCount += 1L
    }

    fun evaluateDomainQuery(queriedHost: String): DomainDecision {
        val settings = currentSettings
        if (!settings.isWebGuardEnabled) return DomainDecision.ALLOW

        val matched = enabledRules.firstOrNull { rule ->
            WebRuleParser.matchesHost(rule.domain, queriedHost)
        } ?: return DomainDecision.ALLOW

        val now = System.currentTimeMillis()
        if (matched.modeEnum == WebBlockMode.ALWAYS_BLOCK) {
            recordBlockedAttemptThrottled(matched, now)
            return DomainDecision.BLOCK
        }

        // TIMED_ACCESS mode
        if (settings.webBreakEndTimestampMillis > now) {
            recordBlockedAttemptThrottled(matched, now)
            return DomainDecision.BLOCK
        }

        onTimedDomainAccessed(matched, now)
        return DomainDecision.ALLOW_TIMED
    }

    fun startManualWebSession(rule: WebRuleEntity) {
        val now = System.currentTimeMillis()
        val settings = currentSettings
        if (!settings.isWebGuardEnabled) return
        if (!rule.isEnabled || rule.modeEnum != WebBlockMode.TIMED_ACCESS) return
        if (settings.webBreakEndTimestampMillis > now) return
        onTimedDomainAccessed(rule, now)
    }

    internal fun stopActiveWebSession() {
        sessionTracker.clearAll()
        lastTimedTickElapsedMs = 0L
        publishSnapshot()
    }

    private fun onTimedDomainAccessed(rule: WebRuleEntity, nowMillis: Long) {
        sessionTracker.onDomainAccessed(rule.domain, rule.label, nowMillis)
        if (lastTimedTickElapsedMs == 0L) {
            lastTimedTickElapsedMs = SystemClock.elapsedRealtime()
        }
        publishSnapshot()
    }

    private fun recordBlockedAttemptThrottled(rule: WebRuleEntity, nowMillis: Long) {
        val previousBlockedDomain = lastBlockedDomain
        lastBlockedDomain = rule.domain
        lastBlockedLabel = rule.label
        lastBlockedAtMillis = nowMillis

        val prev = lastAttemptRecordedByDomain[rule.domain] ?: 0L
        val shouldIncrementDb = nowMillis - prev >= 5_000L
        if (shouldIncrementDb) {
            lastAttemptRecordedByDomain[rule.domain] = nowMillis
            scope.launch {
                wellnessRepository.incrementWebAttempt(rule.domain)
            }
        }
        if (shouldIncrementDb || previousBlockedDomain != rule.domain) {
            publishSnapshot()
        }
    }

    private fun observeConfig() {
        scope.launch {
            combine(
                settingsRepository.settingsFlow,
                wellnessRepository.observeEnabledWebRules()
            ) { settings, rules ->
                settings to rules
            }.collect { (settings, rules) ->
                currentSettings = settings
                enabledRules = rules
                val timedDomains = rules
                    .filter { it.modeEnum == WebBlockMode.TIMED_ACCESS }
                    .mapTo(mutableSetOf()) { it.domain }
                sessionTracker.pruneToEnabledTimedDomains(timedDomains)
                if (sessionTracker.snapshot().first == null) {
                    lastTimedTickElapsedMs = 0L
                }
                publishSnapshot()
            }
        }
    }

    private fun startTickerLoop() {
        scope.launch {
            while (isActive) {
                delay(1000L)
                runCatching { tickOneSecond() }
            }
        }
    }

    private var lastPublishedQueryCount: Long = 0L

    private suspend fun tickOneSecond() {
        val settings = currentSettings
        val now = System.currentTimeMillis()
        val currentQueries = queriesProcessedCount

        // 1. Handle active web break cooldown
        if (settings.webBreakEndTimestampMillis > 0L) {
            val remainingMillis = settings.webBreakEndTimestampMillis - now
            if (remainingMillis <= 0L) {
                settingsRepository.clearWebBreakCooldown()
                overlayController.dismissOverlay()
                notificationHelper.clearBreakNotification()
                publishSnapshot()
            } else {
                val remainingSec = ceil(remainingMillis / 1000.0).toInt().coerceAtLeast(1)
                val totalSec = settings.webBreakDurationSnapshotSeconds.coerceAtLeast(remainingSec)
                overlayController.updateRemainingSeconds(
                    remainingSeconds = remainingSec,
                    totalSeconds = totalSec,
                    appName = settings.lastBrokenWebLabel,
                    reminderMessage = settings.reminderMessage,
                    showEyeCareTips = settings.showEyeCareTips,
                    themeMode = settings.themeMode,
                    accentPalette = settings.accentPalette
                )
                publishSnapshot()
            }
            return
        }

        // 2. Count active timed website session using strict surface/grace rules
        val (domain, _, _) = sessionTracker.snapshot()
        if (settings.isWebGuardEnabled && domain != null) {
            val interactive = powerManager?.isInteractive ?: true
            val inBrowser = isBrowserForeground()
            val excludedSurface = isExcludedSurfaceForeground()

            val nowElapsed = SystemClock.elapsedRealtime()
            val canAdvanceClock = interactive && !excludedSurface
            val step = if (!canAdvanceClock) {
                lastTimedTickElapsedMs = 0L
                0
            } else if (lastTimedTickElapsedMs <= 0L) {
                lastTimedTickElapsedMs = nowElapsed
                1
            } else {
                val deltaMs = (nowElapsed - lastTimedTickElapsedMs).coerceAtLeast(0L)
                if (deltaMs < 700L) {
                    0
                } else {
                    val s = ((deltaMs + 250L) / 1000L).toInt().coerceIn(1, 30)
                    if (s >= 30) lastTimedTickElapsedMs = nowElapsed else lastTimedTickElapsedMs += s * 1000L
                    s
                }
            }

            val result = sessionTracker.advanceTick(
                stepSeconds = step,
                nowMillis = now,
                limitSeconds = settings.webSessionLimitMinutes * 60,
                graceResetSeconds = settings.graceResetSeconds,
                isScreenInteractive = interactive,
                isBrowserForeground = inBrowser,
                isExcludedSurfaceForeground = excludedSurface
            )

            val triggeredDomain = result.triggeredDomain
            val triggeredLabel = result.triggeredLabel
            if (triggeredDomain != null && triggeredLabel != null) {
                val breakSec = settings.webBreakDurationMinutes * 60
                val endMillis = now + breakSec * 1000L
                lastTimedTickElapsedMs = 0L

                wellnessRepository.incrementWebAttempt(triggeredDomain)
                settingsRepository.startWebBreakCooldown(
                    endTimestampMillis = endMillis,
                    durationSeconds = breakSec,
                    label = triggeredLabel
                )
                notificationHelper.sendBreakReminderNotification(
                    appName = triggeredLabel,
                    reminderMessage = settings.reminderMessage,
                    breakMinutes = settings.webBreakDurationMinutes,
                    playSound = settings.soundOnBreak,
                    vibrate = settings.vibrateOnBreak
                )
                if (isBrowserForeground()) {
                    overlayController.showBreakOverlay(
                        appName = triggeredLabel,
                        remainingSeconds = breakSec,
                        totalSeconds = breakSec,
                        reminderMessage = settings.reminderMessage,
                        showEyeCareTips = settings.showEyeCareTips,
                        themeMode = settings.themeMode,
                        accentPalette = settings.accentPalette,
                        onOverlayReady = {
                            if (!isBrowserForeground()) {
                                overlayController.dismissOverlay()
                                return@showBreakOverlay
                            }
                            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                                addCategory(Intent.CATEGORY_HOME)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(homeIntent) }
                            val lockIntent = Intent(context, BreakLockActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                                )
                            }
                            runCatching { context.startActivity(lockIntent) }
                        }
                    )
                }
            }
            publishSnapshot()
        } else if (currentQueries != lastPublishedQueryCount) {
            lastPublishedQueryCount = currentQueries
            publishSnapshot()
        }
    }

    private fun publishSnapshot() {
        val settings = currentSettings
        val now = System.currentTimeMillis()
        val remainingMillis = (settings.webBreakEndTimestampMillis - now).coerceAtLeast(0L)
        val isOnBreak = remainingMillis > 0L
        val breakRemSec = if (isOnBreak) ceil(remainingMillis / 1000.0).toInt() else 0
        val currentQueries = queriesProcessedCount
        lastPublishedQueryCount = currentQueries
        val (activeDomain, activeLabel, activeElapsed) = sessionTracker.snapshot()

        _webLiveState.value = WebLiveState(
            isVpnRunning = isVpnActive,
            isWebGuardEnabled = settings.isWebGuardEnabled,
            activeDomain = activeDomain,
            activeLabel = activeLabel,
            elapsedSeconds = activeElapsed,
            sessionLimitSeconds = settings.webSessionLimitMinutes * 60,
            isOnWebBreak = isOnBreak,
            breakRemainingSeconds = breakRemSec,
            breakTotalSeconds = settings.webBreakDurationSnapshotSeconds.coerceAtLeast(1),
            breakReasonLabel = settings.lastBrokenWebLabel,
            lastBlockedDomain = lastBlockedDomain,
            lastBlockedLabel = lastBlockedLabel,
            lastBlockedTimestampMillis = lastBlockedAtMillis,
            queriesProcessed = currentQueries,
            isPrivateDnsActive = privateDnsActive,
            privateDnsServerName = privateDnsHost
        )
    }
}
