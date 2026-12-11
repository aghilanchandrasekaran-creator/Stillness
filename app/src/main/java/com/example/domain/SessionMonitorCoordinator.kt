package com.example.domain

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.data.local.MonitoredAppEntity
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

interface FocusServiceBridge {
    fun performHomeReturn()
}

class SessionMonitorCoordinator(
    private val context: Context,
    private val settingsRepository: WellnessSettingsRepository,
    private val wellnessRepository: WellnessRepository,
    private val notificationHelper: NotificationHelper,
    private val overlayController: BreakOverlayController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _liveState = MutableStateFlow(LiveMonitorState())
    val liveState: StateFlow<LiveMonitorState> = _liveState.asStateFlow()

    @Volatile
    private var currentSettings: WellnessSettings = WellnessSettings()

    @Volatile
    private var monitoredAppsMap: Map<String, MonitoredAppEntity> = emptyMap()

    @Volatile
    private var serviceBridge: FocusServiceBridge? = null

    @Volatile
    private var currentForegroundPackage: String? = null

    @Volatile
    private var trackedAppPackage: String? = null

    @Volatile
    private var trackedAppName: String? = null

    @Volatile
    private var continuousElapsedSeconds: Int = 0

    @Volatile
    private var sessionOwnerPackage: String? = null

    @Volatile
    private var sessionOwnerName: String? = null

    @Volatile
    private var sessionOwnerElapsedSeconds: Int = 0

    @Volatile
    private var lastLeftMonitoredAtMillis: Long = 0L

    @Volatile
    private var lastActiveTickElapsedMs: Long = 0L

    @Volatile
    private var isScreenInteractive: Boolean = true

    @Volatile
    private var dailyLimitLockActive: Boolean = false

    @Volatile
    private var dailyLimitLockAppName: String = ""

    @Volatile
    private var dailyLimitUsedCount: Int = 0

    @Volatile
    private var dailyLimitMaxCount: Int = 0

    init {
        observeConfig()
        startTickerLoop()
    }

    fun attachService(bridge: FocusServiceBridge) {
        serviceBridge = bridge
        _liveState.update { it.copy(isServiceConnected = true) }
    }

    fun detachService() {
        serviceBridge = null
        lastActiveTickElapsedMs = 0L
        _liveState.update { it.copy(isServiceConnected = false) }
    }

    fun onScreenStateChanged(interactive: Boolean) {
        isScreenInteractive = interactive
        if (!interactive) {
            lastActiveTickElapsedMs = 0L
            if (trackedAppPackage != null) {
                lastLeftMonitoredAtMillis = System.currentTimeMillis()
            }
        } else if (trackedAppPackage != null) {
            lastLeftMonitoredAtMillis = 0L
            lastActiveTickElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    fun onForegroundPackageObserved(packageName: String?) {
        if (packageName == "com.android.systemui") return

        val settings = currentSettings
        val monitored = if (packageName != null) monitoredAppsMap[packageName] else null
        // Only retain monitored package names in memory; discard unmonitored/payment apps
        currentForegroundPackage = monitored?.packageName

        if (monitored == null && packageName != null && packageName != context.packageName) {
            overlayController.dismissOverlay()
        }

        // Check active strict break cooldown first (app or web break)
        val now = System.currentTimeMillis()
        val isAppBreakActive = settings.breakEndTimestampMillis > now
        val isWebBreakActive = settings.webBreakEndTimestampMillis > now

        if (isAppBreakActive || isWebBreakActive) {
            if (isAppBreakActive && monitored != null) {
                enforceStrictBreakLock(monitored.appName)
                return
            }
            if (settings.lockSettingsDuringBreak && SettingsGuardHelper.isGuardedSettingsPackage(packageName)) {
                enforceStrictBreakLock("Device Settings & App Protection")
                return
            }
            if (isAppBreakActive) {
                return
            }
        }

        if (!settings.isMonitoringEnabled) {
            if (trackedAppPackage != null || continuousElapsedSeconds > 0) {
                resetTrackingState()
            }
            return
        }

        if (monitored != null) {
            // Check daily open limit if configured (> 0)
            val usedOpens = wellnessRepository.effectiveDailyOpenCount(monitored)
            if (settings.maxDailyOpens > 0 && usedOpens >= settings.maxDailyOpens) {
                resetTrackingState()
                enforceDailyOpenLimitLock(
                    appName = monitored.appName,
                    usedOpens = usedOpens,
                    maxOpens = settings.maxDailyOpens,
                    settings = settings
                )
                return
            }

            // Fast-path if already actively tracking this exact monitored app
            if (trackedAppPackage == monitored.packageName && !dailyLimitLockActive) {
                if (isScreenInteractive && lastActiveTickElapsedMs == 0L) {
                    lastActiveTickElapsedMs = SystemClock.elapsedRealtime()
                }
                return
            }

            if (trackedAppPackage == null && lastLeftMonitoredAtMillis > 0L) {
                val awayMillis = now - lastLeftMonitoredAtMillis
                if (awayMillis > settings.graceResetSeconds * 1000L) {
                    flushPendingUsageSession(wasBlocked = false)
                    continuousElapsedSeconds = 0
                }
            }
            if (sessionOwnerPackage != null && sessionOwnerPackage != monitored.packageName) {
                flushPendingUsageSession(wasBlocked = false)
            }
            sessionOwnerPackage = monitored.packageName
            sessionOwnerName = monitored.appName
            trackedAppPackage = monitored.packageName
            trackedAppName = monitored.appName
            lastLeftMonitoredAtMillis = 0L
            lastActiveTickElapsedMs = if (isScreenInteractive) SystemClock.elapsedRealtime() else 0L
            publishSnapshot()
        } else {
            if (trackedAppPackage != null) {
                trackedAppPackage = null
                lastLeftMonitoredAtMillis = now
                lastActiveTickElapsedMs = 0L
                publishSnapshot()
            }
        }
    }

    fun clearDailyLimitPresentation() {
        dailyLimitLockActive = false
        dailyLimitLockAppName = ""
        dailyLimitUsedCount = 0
        dailyLimitMaxCount = 0
        overlayController.dismissOverlay()
        publishSnapshot()
    }

    fun triggerTestBreak(durationSeconds: Int = 15) {
        scope.launch {
            val now = System.currentTimeMillis()
            val endMillis = now + durationSeconds * 1000L
            val settings = currentSettings
            settingsRepository.startBreakCooldown(
                endTimestampMillis = endMillis,
                durationSeconds = durationSeconds,
                appName = "Test Session"
            )
            notificationHelper.clearLiveTimerNotification()
            notificationHelper.sendBreakReminderNotification(
                appName = "Test Session",
                reminderMessage = settings.reminderMessage,
                breakMinutes = (durationSeconds / 60).coerceAtLeast(1),
                playSound = settings.soundOnBreak,
                vibrate = settings.vibrateOnBreak
            )
            enforceBreakPresentation(
                appName = "Test Session",
                remainingSeconds = durationSeconds,
                totalSeconds = durationSeconds,
                settings = settings
            )
        }
    }

    private fun observeConfig() {
        scope.launch {
            combine(
                settingsRepository.settingsFlow,
                wellnessRepository.observeEnabledApps()
            ) { settings, apps ->
                settings to apps
            }.collect { (settings, apps) ->
                currentSettings = settings
                monitoredAppsMap = apps.associateBy { it.packageName }

                val currentPkg = currentForegroundPackage
                if (currentPkg != null && !monitoredAppsMap.containsKey(currentPkg) && trackedAppPackage == currentPkg) {
                    trackedAppPackage = null
                    lastLeftMonitoredAtMillis = System.currentTimeMillis()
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

    private suspend fun tickOneSecond() {
        val settings = currentSettings
        val now = System.currentTimeMillis()

        // 1. Handle active break cooldown
        if (settings.breakEndTimestampMillis > 0L) {
            val remainingMillis = settings.breakEndTimestampMillis - now
            if (remainingMillis <= 0L) {
                settingsRepository.clearBreakCooldown()
                overlayController.dismissOverlay()
                notificationHelper.clearBreakNotification()
                publishSnapshot()
            } else {
                val remainingSec = ceil(remainingMillis / 1000.0).toInt().coerceAtLeast(1)
                val totalSec = settings.breakDurationSnapshotSeconds.coerceAtLeast(remainingSec)
                overlayController.updateRemainingSeconds(
                    remainingSeconds = remainingSec,
                    totalSeconds = totalSec,
                    appName = settings.lastBrokenAppName,
                    reminderMessage = settings.reminderMessage,
                    showEyeCareTips = settings.showEyeCareTips,
                    themeMode = settings.themeMode,
                    accentPalette = settings.accentPalette
                )
                val fgPkg = currentForegroundPackage
                if (fgPkg != null && monitoredAppsMap.containsKey(fgPkg)) {
                    enforceStrictBreakLock(monitoredAppsMap[fgPkg]?.appName ?: "")
                }
                publishSnapshot()
                return
            }
        }

        // 2. If monitoring disabled, ensure clean state
        if (!settings.isMonitoringEnabled) {
            if (continuousElapsedSeconds > 0 || trackedAppPackage != null) {
                resetTrackingState()
            }
            return
        }

        // 3. Increment continuous usage if user is actively inside a monitored app with screen on
        val activePkg = trackedAppPackage
        val activeName = trackedAppName
        if (activePkg != null && activeName != null && isScreenInteractive) {
            if (!monitoredAppsMap.containsKey(activePkg)) {
                resetTrackingState()
                return
            }

            val nowElapsed = SystemClock.elapsedRealtime()
            val elapsedStep = if (lastActiveTickElapsedMs <= 0L) {
                lastActiveTickElapsedMs = nowElapsed
                1
            } else {
                val deltaMs = (nowElapsed - lastActiveTickElapsedMs).coerceAtLeast(0L)
                if (deltaMs < 700L) {
                    0
                } else {
                    val step = ((deltaMs + 250L) / 1000L).toInt().coerceIn(1, 30)
                    if (step >= 30) {
                        lastActiveTickElapsedMs = nowElapsed
                    } else {
                        lastActiveTickElapsedMs += step * 1000L
                    }
                    step
                }
            }

            if (elapsedStep <= 0) return

            continuousElapsedSeconds += elapsedStep
            sessionOwnerElapsedSeconds += elapsedStep
            val limitSeconds = settings.sessionLimitMinutes * 60

            if (settings.showLiveTimerNotification) {
                notificationHelper.updateLiveTimerNotification(
                    appName = activeName,
                    elapsedSeconds = continuousElapsedSeconds,
                    limitSeconds = limitSeconds
                )
            } else {
                notificationHelper.clearLiveTimerNotification()
            }

            if (continuousElapsedSeconds >= limitSeconds) {
                val triggeredDuration = continuousElapsedSeconds
                val appElapsed = sessionOwnerElapsedSeconds.coerceAtLeast(1)
                val breakSec = settings.breakDurationMinutes * 60
                val endMillis = now + breakSec * 1000L

                continuousElapsedSeconds = 0
                sessionOwnerPackage = null
                sessionOwnerName = null
                sessionOwnerElapsedSeconds = 0
                trackedAppPackage = null
                trackedAppName = null
                lastLeftMonitoredAtMillis = 0L
                lastActiveTickElapsedMs = 0L

                notificationHelper.clearLiveTimerNotification()
                wellnessRepository.recordUsageSession(
                    packageName = activePkg,
                    appName = activeName,
                    durationSeconds = appElapsed,
                    wasBlocked = true,
                    endedAtTimestamp = now
                )
                wellnessRepository.incrementDailyOpenCount(activePkg)
                settingsRepository.startBreakCooldown(
                    endTimestampMillis = endMillis,
                    durationSeconds = breakSec,
                    appName = activeName
                )
                wellnessRepository.recordBreak(
                    packageName = activePkg,
                    appName = activeName,
                    usageDurationSeconds = triggeredDuration,
                    breakDurationSeconds = breakSec
                )
                notificationHelper.sendBreakReminderNotification(
                    appName = activeName,
                    reminderMessage = settings.reminderMessage,
                    breakMinutes = settings.breakDurationMinutes,
                    playSound = settings.soundOnBreak,
                    vibrate = settings.vibrateOnBreak
                )
                enforceBreakPresentation(
                    appName = activeName,
                    remainingSeconds = breakSec,
                    totalSeconds = breakSec,
                    settings = settings
                )
            }
            publishSnapshot()
        } else if (continuousElapsedSeconds > 0 && lastLeftMonitoredAtMillis > 0L) {
            val awayMillis = now - lastLeftMonitoredAtMillis
            if (awayMillis >= settings.graceResetSeconds * 1000L) {
                resetTrackingState()
            } else {
                publishSnapshot()
            }
        }
    }

    private fun enforceStrictBreakLock(attemptedAppName: String) {
        val settings = currentSettings
        val now = System.currentTimeMillis()
        val isAppBreak = settings.breakEndTimestampMillis > now
        val targetEnd = if (isAppBreak) settings.breakEndTimestampMillis else settings.webBreakEndTimestampMillis
        val snapshotSec = if (isAppBreak) {
            settings.breakDurationSnapshotSeconds
        } else {
            settings.webBreakDurationSnapshotSeconds
        }
        val remainingMillis = (targetEnd - now).coerceAtLeast(1000L)
        val remainingSec = ceil(remainingMillis / 1000.0).toInt()
        val totalSec = snapshotSec.coerceAtLeast(remainingSec)
        val fallbackLabel = if (isAppBreak) settings.lastBrokenAppName else settings.lastBrokenWebLabel
        val displayApp = attemptedAppName.ifBlank { fallbackLabel }

        enforceBreakPresentation(
            appName = displayApp,
            remainingSeconds = remainingSec,
            totalSeconds = totalSec,
            settings = settings
        )
    }

    private fun enforceBreakPresentation(
        appName: String,
        remainingSeconds: Int,
        totalSeconds: Int,
        settings: WellnessSettings
    ) {
        // Show break overlay first (satisfying Android 14/15 visible window check if granted),
        // then return watched app to Home and launch BreakLockActivity.
        overlayController.showBreakOverlay(
            appName = appName,
            remainingSeconds = remainingSeconds,
            totalSeconds = totalSeconds,
            reminderMessage = settings.reminderMessage,
            showEyeCareTips = settings.showEyeCareTips,
            themeMode = settings.themeMode,
            accentPalette = settings.accentPalette,
            onOverlayReady = {
                serviceBridge?.performHomeReturn()
                launchBreakLockActivity()
            }
        )
    }

    private fun enforceDailyOpenLimitLock(
        appName: String,
        usedOpens: Int,
        maxOpens: Int,
        settings: WellnessSettings
    ) {
        dailyLimitLockActive = true
        dailyLimitLockAppName = appName
        dailyLimitUsedCount = usedOpens
        dailyLimitMaxCount = maxOpens
        publishSnapshot()

        notificationHelper.sendDailyLimitNotification(
            appName = appName,
            usedOpens = usedOpens,
            maxOpens = maxOpens,
            reminderMessage = settings.reminderMessage,
            playSound = settings.soundOnBreak,
            vibrate = settings.vibrateOnBreak
        )
        overlayController.showDailyLimitOverlay(
            appName = appName,
            usedOpens = usedOpens,
            maxOpens = maxOpens,
            reminderMessage = settings.reminderMessage,
            showEyeCareTips = settings.showEyeCareTips,
            themeMode = settings.themeMode,
            accentPalette = settings.accentPalette,
            onOverlayReady = {
                serviceBridge?.performHomeReturn()
                launchBreakLockActivity()
            }
        )
    }

    private fun launchBreakLockActivity() {
        val intent = Intent(context, BreakLockActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        runCatching { context.startActivity(intent) }
    }

    private fun flushPendingUsageSession(wasBlocked: Boolean) {
        val pkg = sessionOwnerPackage
        val name = sessionOwnerName
        val sec = sessionOwnerElapsedSeconds
        sessionOwnerPackage = null
        sessionOwnerName = null
        sessionOwnerElapsedSeconds = 0
        if (pkg != null && name != null && sec >= 5) {
            scope.launch {
                wellnessRepository.recordUsageSession(
                    packageName = pkg,
                    appName = name,
                    durationSeconds = sec,
                    wasBlocked = wasBlocked
                )
            }
        }
    }

    private fun resetTrackingState() {
        flushPendingUsageSession(wasBlocked = false)
        trackedAppPackage = null
        trackedAppName = null
        continuousElapsedSeconds = 0
        lastLeftMonitoredAtMillis = 0L
        lastActiveTickElapsedMs = 0L
        notificationHelper.clearLiveTimerNotification()
        publishSnapshot()
    }

    private fun publishSnapshot() {
        val settings = currentSettings
        val now = System.currentTimeMillis()
        val remainingMillis = (settings.breakEndTimestampMillis - now).coerceAtLeast(0L)
        val isOnBreak = remainingMillis > 0L
        val breakRemSec = if (isOnBreak) ceil(remainingMillis / 1000.0).toInt() else 0

        _liveState.value = LiveMonitorState(
            isServiceConnected = serviceBridge != null,
            isMonitoringEnabled = settings.isMonitoringEnabled,
            activePackageName = trackedAppPackage,
            activeAppName = trackedAppName,
            elapsedSeconds = continuousElapsedSeconds,
            sessionLimitSeconds = settings.sessionLimitMinutes * 60,
            isOnBreak = isOnBreak,
            breakRemainingSeconds = breakRemSec,
            breakTotalSeconds = settings.breakDurationSnapshotSeconds.coerceAtLeast(1),
            breakReasonAppName = settings.lastBrokenAppName,
            reminderMessage = settings.reminderMessage,
            showEyeCareTips = settings.showEyeCareTips,
            isDailyOpenLimitLocked = dailyLimitLockActive,
            dailyLimitAppName = dailyLimitLockAppName,
            dailyLimitUsed = dailyLimitUsedCount,
            dailyLimitMax = dailyLimitMaxCount
        )
    }
}
