package com.example.domain

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil

interface FocusServiceBridge {
    fun performHomeReturn()
    fun onBreakLockTriggered(lockedPackage: String?) {}
}

class SessionMonitorCoordinator(
    private val context: Context,
    private val settingsRepository: WellnessSettingsRepository,
    private val wellnessRepository: WellnessRepository,
    private val notificationHelper: NotificationHelper,
    private val overlayController: BreakOverlayController,
    private val grayscaleController: GrayscaleController = GrayscaleController.create(context)
) {
    companion object {
        private const val MAX_RECOVERED_GAP_SECONDS = 300

        private val EXPLICIT_BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
            "com.sec.android.app.sbrowser",
            "com.sec.android.app.sbrowser.beta",
            "org.mozilla.firefox",
            "org.mozilla.firefox_beta",
            "org.mozilla.fenix",
            "org.mozilla.focus",
            "com.microsoft.emmx",
            "com.brave.browser",
            "com.brave.browser_beta",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.opera.gx",
            "com.duckduckgo.mobile.android",
            "com.hihonor.browser",
            "com.huawei.browser",
            "com.vivaldi.browser",
            "com.kiwibrowser.browser",
            "com.UCMobile.intl",
            "com.yandex.browser"
        )

        fun shouldEnableGrayscale(
            featureEnabled: Boolean,
            isMonitoringEnabled: Boolean,
            isScreenInteractive: Boolean,
            isAppBreakActive: Boolean,
            isDailyLimitLocked: Boolean,
            activeMonitoredPackage: String?,
            isPaymentApp: Boolean
        ): Boolean {
            return featureEnabled &&
                isMonitoringEnabled &&
                isScreenInteractive &&
                !isAppBreakActive &&
                !isDailyLimitLocked &&
                activeMonitoredPackage != null &&
                !isPaymentApp
        }

        fun shouldResetAfterGrace(
            lastLeftMillis: Long,
            nowMillis: Long,
            graceResetSeconds: Int
        ): Boolean {
            if (lastLeftMillis <= 0L || graceResetSeconds <= 0) return false
            return (nowMillis - lastLeftMillis) > graceResetSeconds * 1000L
        }

        fun isDailyLimitLockExpired(
            lockDate: String,
            todayDate: String,
            maxDailyOpens: Int,
            effectiveOpens: Int
        ): Boolean {
            if (maxDailyOpens <= 0) return true
            if (lockDate.isNotEmpty() && lockDate != todayDate) return true
            return effectiveOpens < maxDailyOpens
        }

        fun capRecoveredGapSeconds(gapSeconds: Int, sessionLimitMinutes: Int): Int {
            if (gapSeconds <= 0) return 0
            val maxAllowed = minOf(MAX_RECOVERED_GAP_SECONDS, sessionLimitMinutes.coerceAtLeast(1) * 60)
            return gapSeconds.coerceIn(1, maxAllowed)
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tickerWakeSignal = Channel<Unit>(Channel.CONFLATED)
    private val advanceMutex = Mutex()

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
    private var dailyLimitLockPackage: String? = null

    @Volatile
    private var dailyLimitLockDate: String = ""

    @Volatile
    private var dailyLimitUsedCount: Int = 0

    @Volatile
    private var dailyLimitMaxCount: Int = 0

    @Volatile
    private var hasHydratedSession: Boolean = false

    @Volatile
    private var lastPersistedElapsedSeconds: Int = 0

    @Volatile
    private var lastPersistedAtMillis: Long = 0L

    @Volatile
    private var isBrowserCurrentlyForeground: Boolean = false

    @Volatile
    private var lastLockEnforcedPackage: String? = null

    @Volatile
    private var lastLockEnforcedElapsedMs: Long = 0L

    @Volatile
    private var lastObservedRawPackage: String? = null

    @Volatile
    private var cachedBrowserPackages: Set<String> = EXPLICIT_BROWSER_PACKAGES

    @Volatile
    private var cachedLauncherPackages: Set<String> = emptySet()

    @Volatile
    private var lastPackageCacheRefreshMs: Long = 0L

    private val stateLock = Any()

    val lastPersistedSessionAtMillis: Long
        get() = lastPersistedAtMillis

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
        grayscaleController.restoreIfApplied()
        _liveState.update { it.copy(isServiceConnected = false) }
    }

    private fun wakeTicker() {
        tickerWakeSignal.trySend(Unit)
    }

    fun onScreenStateChanged(interactive: Boolean) {
        val now = System.currentTimeMillis()
        synchronized(stateLock) {
            isScreenInteractive = interactive
            if (!interactive) {
                lastActiveTickElapsedMs = 0L
                if (trackedAppPackage != null) {
                    lastLeftMonitoredAtMillis = now
                }
            } else if (trackedAppPackage != null) {
                lastLeftMonitoredAtMillis = 0L
                lastActiveTickElapsedMs = SystemClock.elapsedRealtime()
            }
        }
        syncGrayscaleState(now)
        if (!interactive) {
            persistActiveSessionIfNeeded(force = true, now = now)
        }
        wakeTicker()
    }

    fun isBrowserInForeground(): Boolean = isBrowserCurrentlyForeground

    fun isExcludedSurfaceInForeground(): Boolean {
        val pkg = lastObservedRawPackage ?: return false
        if (pkg == context.packageName || pkg == "com.android.systemui") return true
        refreshDynamicPackageCachesIfNeeded()
        return pkg in cachedLauncherPackages
    }

    private fun refreshDynamicPackageCachesIfNeeded() {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (lastPackageCacheRefreshMs != 0L && (nowElapsed - lastPackageCacheRefreshMs) < 60_000L) {
            return
        }
        lastPackageCacheRefreshMs = nowElapsed
        val pm = context.packageManager
        runCatching {
            val browserIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
            val browserInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    browserIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(browserIntent, 0)
            }
            val dynamicBrowsers = browserInfos.mapNotNull { it.activityInfo?.packageName?.lowercase() }
            cachedBrowserPackages = EXPLICIT_BROWSER_PACKAGES + dynamicBrowsers
        }
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolvedHome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            val defaultLauncher = resolvedHome?.activityInfo?.packageName
            val launchers = if (defaultLauncher != null && defaultLauncher != "android") {
                setOf(defaultLauncher)
            } else {
                emptySet()
            }
            cachedLauncherPackages = launchers
        }
    }

    private fun isProtectedPaymentApp(packageName: String?): Boolean {
        return packageName == "com.google.android.apps.nbu.paisa.user" ||
            packageName == "com.google.android.apps.walletnfcrel"
    }

    private fun isBrowserPackage(packageName: String?): Boolean {
        if (packageName == null) return false
        refreshDynamicPackageCachesIfNeeded()
        val lower = packageName.lowercase()
        return lower in cachedBrowserPackages || lower.startsWith("com.chrome.")
    }

    fun onForegroundPackageObserved(
        packageName: String?,
        recoveredGapSeconds: Int = 0,
        className: String? = null
    ) {
        if (packageName == "com.android.systemui") return

        val now = System.currentTimeMillis()
        val settings = currentSettings
        val isAppBreakActive = settings.breakEndTimestampMillis > now
        val isWebBreakActive = settings.webBreakEndTimestampMillis > now

        lastObservedRawPackage = packageName
        isBrowserCurrentlyForeground = isBrowserPackage(packageName)

        // Reset stale daily-limit lock across midnight or setting changes
        if (dailyLimitLockActive) {
            val lockedPkg = dailyLimitLockPackage
            val lockedApp = lockedPkg?.let { monitoredAppsMap[it] }
            val effectiveOpens = lockedApp?.let { wellnessRepository.effectiveDailyOpenCount(it) } ?: 0
            if (isDailyLimitLockExpired(dailyLimitLockDate, wellnessRepository.todayDateString(), settings.maxDailyOpens, effectiveOpens)) {
                clearDailyLimitStateOnly()
            }
        }

        if (isProtectedPaymentApp(packageName)) {
            val hadTracked = synchronized(stateLock) {
                if (trackedAppPackage != null) {
                    true
                } else {
                    false
                }
            }
            // Flush pending usage session before clearing tracked package
            if (hadTracked) {
                persistActiveSessionIfNeeded(force = true, now = now)
            }
            synchronized(stateLock) {
                if (trackedAppPackage != null) {
                    trackedAppPackage = null
                    trackedAppName = null
                    lastLeftMonitoredAtMillis = now
                    lastActiveTickElapsedMs = 0L
                }
            }
            currentForegroundPackage = null
            grayscaleController.setGrayscaleActive(false)
            // Never dismiss an active break or daily-limit overlay just because a payment app flashed
            if (!isAppBreakActive && !isWebBreakActive && !dailyLimitLockActive) {
                overlayController.dismissOverlay()
            }
            wakeTicker()
            return
        }

        val monitored = if (packageName != null) monitoredAppsMap[packageName] else null
        // Only retain monitored package names in memory; discard unmonitored/payment apps
        currentForegroundPackage = monitored?.packageName

        if (monitored == null && packageName != context.packageName) {
            val inLockedBrowser = isWebBreakActive && isBrowserCurrentlyForeground
            if (!inLockedBrowser) {
                val elapsedSinceLock = SystemClock.elapsedRealtime() - lastLockEnforcedElapsedMs
                if (packageName != null || lastLockEnforcedElapsedMs == 0L || elapsedSinceLock >= 1_500L) {
                    overlayController.dismissOverlay()
                }
            }
        }

        if (isAppBreakActive || isWebBreakActive) {
            if (isAppBreakActive && monitored != null) {
                grayscaleController.setGrayscaleActive(false)
                val nowElapsed = SystemClock.elapsedRealtime()
                if (lastLockEnforcedPackage != monitored.packageName ||
                    (nowElapsed - lastLockEnforcedElapsedMs) >= 1_800L
                ) {
                    enforceStrictBreakLock(monitored.appName, monitored.packageName)
                }
                return
            }
            if (isWebBreakActive && isBrowserCurrentlyForeground && packageName != null) {
                grayscaleController.setGrayscaleActive(false)
                val nowElapsed = SystemClock.elapsedRealtime()
                if (lastLockEnforcedPackage != packageName ||
                    (nowElapsed - lastLockEnforcedElapsedMs) >= 1_800L
                ) {
                    enforceStrictBreakLock(settings.lastBrokenWebLabel, packageName)
                }
                return
            }
            if (isAppBreakActive) {
                grayscaleController.setGrayscaleActive(false)
                return
            }
        }

        if (!settings.isMonitoringEnabled) {
            grayscaleController.setGrayscaleActive(false)
            if (trackedAppPackage != null || continuousElapsedSeconds > 0 || sessionOwnerPackage != null) {
                resetTrackingState()
            }
            return
        }

        if (monitored != null) {
            // Check daily open limit if configured (> 0)
            val usedOpens = wellnessRepository.effectiveDailyOpenCount(monitored)
            if (settings.maxDailyOpens > 0 && usedOpens >= settings.maxDailyOpens) {
                resetTrackingState()
                val nowElapsed = SystemClock.elapsedRealtime()
                if (lastLockEnforcedPackage != monitored.packageName ||
                    (nowElapsed - lastLockEnforcedElapsedMs) >= 1_800L
                ) {
                    enforceDailyOpenLimitLock(
                        lockedPackage = monitored.packageName,
                        appName = monitored.appName,
                        usedOpens = usedOpens,
                        maxOpens = settings.maxDailyOpens,
                        settings = settings
                    )
                }
                return
            }

            var switchedFromOtherApp = false
            var becameActive = false
            var graceExpired = false

            synchronized(stateLock) {
                if (lastLeftMonitoredAtMillis > 0L &&
                    shouldResetAfterGrace(lastLeftMonitoredAtMillis, now, settings.graceResetSeconds)
                ) {
                    continuousElapsedSeconds = 0
                    sessionOwnerElapsedSeconds = 0
                    lastPersistedElapsedSeconds = 0
                    lastPersistedAtMillis = 0L
                    sessionOwnerPackage = null
                    sessionOwnerName = null
                    graceExpired = true
                }

                if (trackedAppPackage == monitored.packageName && !dailyLimitLockActive) {
                    lastLeftMonitoredAtMillis = 0L
                    if (isScreenInteractive && lastActiveTickElapsedMs == 0L) {
                        lastActiveTickElapsedMs = SystemClock.elapsedRealtime()
                    }
                } else {
                    if (sessionOwnerPackage != null && sessionOwnerPackage != monitored.packageName) {
                        switchedFromOtherApp = true
                    }
                    sessionOwnerPackage = monitored.packageName
                    sessionOwnerName = monitored.appName
                    trackedAppPackage = monitored.packageName
                    trackedAppName = monitored.appName
                    lastLeftMonitoredAtMillis = 0L
                    lastActiveTickElapsedMs = if (isScreenInteractive) SystemClock.elapsedRealtime() else 0L
                    becameActive = true
                }
            }

            if (graceExpired) {
                scope.launch { settingsRepository.clearActiveSessionProgress() }
            }

            if (switchedFromOtherApp) {
                flushPendingUsageSession(wasBlocked = false, keepContinuousTimer = true)
            }

            if (recoveredGapSeconds > 0 && isScreenInteractive) {
                syncGrayscaleState(now)
                applyRecoveredForegroundGap(
                    pkg = monitored.packageName,
                    appName = monitored.appName,
                    gapSeconds = recoveredGapSeconds,
                    now = now,
                    settings = settings
                )
            } else {
                syncGrayscaleState(now)
                if (becameActive || graceExpired) {
                    wakeTicker()
                    publishSnapshot()
                }
            }
        } else {
            val pausedNow = synchronized(stateLock) {
                if (trackedAppPackage != null) {
                    trackedAppPackage = null
                    trackedAppName = null
                    lastLeftMonitoredAtMillis = now
                    lastActiveTickElapsedMs = 0L
                    true
                } else {
                    false
                }
            }
            grayscaleController.setGrayscaleActive(false)
            if (pausedNow) {
                persistActiveSessionIfNeeded(force = true, now = now)
                wakeTicker()
                publishSnapshot()
            }
        }

        // Safety restore if grayscale somehow remained active when guard conditions are false
        if (grayscaleController.isGrayscaleActive()) {
            syncGrayscaleState(now)
        }
    }

    private fun clearDailyLimitStateOnly() {
        dailyLimitLockActive = false
        dailyLimitLockAppName = ""
        dailyLimitLockPackage = null
        dailyLimitLockDate = ""
        dailyLimitUsedCount = 0
        dailyLimitMaxCount = 0
    }

    fun clearDailyLimitPresentation() {
        val now = System.currentTimeMillis()
        val settings = currentSettings
        val hasActiveBreak = settings.breakEndTimestampMillis > now || settings.webBreakEndTimestampMillis > now
        clearDailyLimitStateOnly()
        if (!hasActiveBreak) {
            overlayController.dismissOverlay()
        }
        publishSnapshot()
    }

    fun resetCurrentSessionManually() {
        val settings = currentSettings
        val now = System.currentTimeMillis()
        if (settings.breakEndTimestampMillis > now || settings.webBreakEndTimestampMillis > now) {
            return
        }
        resetTrackingState()
    }

    fun triggerTestBreak(durationSeconds: Int = 15) {
        grayscaleController.setGrayscaleActive(false)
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
                val now = System.currentTimeMillis()
                val isBreakActive = settings.breakEndTimestampMillis > now

                if (!hasHydratedSession) {
                    hasHydratedSession = true
                    if (
                        settings.isMonitoringEnabled &&
                        !isBreakActive &&
                        settings.activeSessionElapsedSeconds > 0 &&
                        settings.activeSessionPackage.isNotBlank()
                    ) {
                        val matchedApp = monitoredAppsMap[settings.activeSessionPackage]
                        if (matchedApp != null) {
                            synchronized(stateLock) {
                                val saved = settings.activeSessionElapsedSeconds
                                val mergedElapsed = saved + continuousElapsedSeconds
                                if (continuousElapsedSeconds < saved) {
                                    sessionOwnerPackage = sessionOwnerPackage ?: matchedApp.packageName
                                    sessionOwnerName = sessionOwnerName
                                        ?: settings.activeSessionAppName.ifBlank { matchedApp.appName }
                                    continuousElapsedSeconds = mergedElapsed
                                    sessionOwnerElapsedSeconds = saved + sessionOwnerElapsedSeconds
                                    lastPersistedElapsedSeconds = saved
                                    lastPersistedAtMillis = settings.activeSessionUpdatedAtMillis
                                }
                            }
                        } else {
                            scope.launch { settingsRepository.clearActiveSessionProgress() }
                        }
                    }
                }

                val currentPkg = currentForegroundPackage
                if (currentPkg != null && !monitoredAppsMap.containsKey(currentPkg) && trackedAppPackage == currentPkg) {
                    synchronized(stateLock) {
                        trackedAppPackage = null
                        trackedAppName = null
                        lastLeftMonitoredAtMillis = now
                        lastActiveTickElapsedMs = 0L
                    }
                }

                val ownerPkg = sessionOwnerPackage
                if (ownerPkg != null && !monitoredAppsMap.containsKey(ownerPkg) && !isBreakActive) {
                    resetTrackingState()
                    return@collect
                }

                if (!settings.isMonitoringEnabled && !isBreakActive &&
                    (continuousElapsedSeconds > 0 || sessionOwnerPackage != null || trackedAppPackage != null)
                ) {
                    resetTrackingState()
                    return@collect
                }

                if (dailyLimitLockActive) {
                    val lockedPkg = dailyLimitLockPackage
                    val lockedApp = lockedPkg?.let { monitoredAppsMap[it] }
                    val effectiveOpens = lockedApp?.let { wellnessRepository.effectiveDailyOpenCount(it) } ?: 0
                    if (isDailyLimitLockExpired(dailyLimitLockDate, wellnessRepository.todayDateString(), settings.maxDailyOpens, effectiveOpens)) {
                        clearDailyLimitStateOnly()
                    }
                }

                syncGrayscaleState(now)
                wakeTicker()
                publishSnapshot()
            }
        }
    }

    fun shouldTriggerBackgroundOverlayLock(
        foregroundPackage: String?,
        foregroundClass: String? = null
    ): Boolean {
        if (foregroundPackage == null) return false
        val settings = currentSettings
        val now = System.currentTimeMillis()
        val monitored = monitoredAppsMap[foregroundPackage] ?: return false
        val isAppBreakActive = settings.breakEndTimestampMillis > now
        if (isAppBreakActive) return true
        val usedOpens = wellnessRepository.effectiveDailyOpenCount(monitored)
        return settings.maxDailyOpens > 0 && usedOpens >= settings.maxDailyOpens
    }

    private fun startTickerLoop() {
        scope.launch {
            while (isActive) {
                val sleepMs = computeNextTickerDelayMs()
                withTimeoutOrNull(sleepMs) {
                    tickerWakeSignal.receive()
                }
                runCatching { tickOneSecond() }
            }
        }
    }

    private fun computeNextTickerDelayMs(): Long {
        val settings = currentSettings
        val hasPendingBreak = settings.breakEndTimestampMillis > 0L
        val activelyWatching = isScreenInteractive && trackedAppPackage != null && settings.isMonitoringEnabled
        return if (hasPendingBreak || activelyWatching) {
            1000L
        } else {
            60_000L
        }
    }

    private suspend fun tickOneSecond() {
        val settings = currentSettings
        val now = System.currentTimeMillis()

        // 1. Handle active break cooldown (session progress resets only when full cooldown completes)
        if (settings.breakEndTimestampMillis > 0L) {
            val remainingMillis = settings.breakEndTimestampMillis - now
            if (remainingMillis <= 0L) {
                synchronized(stateLock) {
                    continuousElapsedSeconds = 0
                    sessionOwnerPackage = null
                    sessionOwnerName = null
                    sessionOwnerElapsedSeconds = 0
                    lastPersistedElapsedSeconds = 0
                    lastPersistedAtMillis = 0L
                }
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
                publishSnapshot()
                return
            }
        }

        // 2. If monitoring disabled, ensure clean state
        if (!settings.isMonitoringEnabled) {
            if (continuousElapsedSeconds > 0 || trackedAppPackage != null || sessionOwnerPackage != null) {
                resetTrackingState()
            }
            return
        }

        // 3. Increment cumulative usage if user is actively inside a monitored app with screen on
        val activePkg = trackedAppPackage
        val activeName = trackedAppName
        if (activePkg != null && activeName != null && isScreenInteractive) {
            if (!monitoredAppsMap.containsKey(activePkg)) {
                resetTrackingState()
                return
            }

            val elapsedStep = synchronized(stateLock) {
                val nowElapsed = SystemClock.elapsedRealtime()
                if (lastActiveTickElapsedMs <= 0L) {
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
            }

            if (elapsedStep <= 0) return

            advanceSessionAndCheckLimit(
                activePkg = activePkg,
                activeName = activeName,
                stepSeconds = elapsedStep,
                now = now,
                settings = settings
            )
            publishSnapshot()
        } else if (grayscaleController.isGrayscaleActive()) {
            syncGrayscaleState(now)
        }
    }

    private fun applyRecoveredForegroundGap(
        pkg: String,
        appName: String,
        gapSeconds: Int,
        now: Long,
        settings: WellnessSettings
    ) {
        if (!isScreenInteractive || trackedAppPackage != pkg) return
        val cappedGap = capRecoveredGapSeconds(gapSeconds, settings.sessionLimitMinutes)
        if (cappedGap <= 0) return
        scope.launch {
            advanceSessionAndCheckLimit(
                activePkg = pkg,
                activeName = appName,
                stepSeconds = cappedGap,
                now = now,
                settings = settings
            )
            publishSnapshot()
        }
    }

    private suspend fun advanceSessionAndCheckLimit(
        activePkg: String,
        activeName: String,
        stepSeconds: Int,
        now: Long,
        settings: WellnessSettings
    ) = advanceMutex.withLock {
        val latestSettings = currentSettings
        if (!latestSettings.isMonitoringEnabled || !isScreenInteractive) return@withLock
        if (latestSettings.breakEndTimestampMillis > now) return@withLock
        if (trackedAppPackage != activePkg) return@withLock

        val newElapsed: Int
        val appElapsed: Int
        val limitSeconds = latestSettings.sessionLimitMinutes * 60
        var shouldPersistPeriodic = false

        synchronized(stateLock) {
            continuousElapsedSeconds += stepSeconds
            sessionOwnerElapsedSeconds += stepSeconds
            newElapsed = continuousElapsedSeconds
            appElapsed = sessionOwnerElapsedSeconds
            val persistInterval = if ((limitSeconds - newElapsed) <= 60) 1 else 5
            if (newElapsed < limitSeconds && (newElapsed - lastPersistedElapsedSeconds) >= persistInterval) {
                lastPersistedElapsedSeconds = newElapsed
                lastPersistedAtMillis = now
                shouldPersistPeriodic = true
            }
        }

        if (settings.showLiveTimerNotification) {
            notificationHelper.updateLiveTimerNotification(
                appName = activeName,
                elapsedSeconds = newElapsed,
                limitSeconds = limitSeconds
            )
        } else {
            notificationHelper.clearLiveTimerNotification()
        }

        if (newElapsed >= limitSeconds) {
            val breakSec = settings.breakDurationMinutes * 60
            val endMillis = now + breakSec * 1000L

            synchronized(stateLock) {
                continuousElapsedSeconds = 0
                sessionOwnerPackage = null
                sessionOwnerName = null
                sessionOwnerElapsedSeconds = 0
                trackedAppPackage = null
                trackedAppName = null
                lastLeftMonitoredAtMillis = 0L
                lastActiveTickElapsedMs = 0L
                lastPersistedElapsedSeconds = 0
                lastPersistedAtMillis = 0L
            }

            notificationHelper.clearLiveTimerNotification()
            settingsRepository.clearActiveSessionProgress()
            wellnessRepository.recordUsageSession(
                packageName = activePkg,
                appName = activeName,
                durationSeconds = appElapsed.coerceAtLeast(1),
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
                usageDurationSeconds = appElapsed.coerceAtLeast(1),
                breakDurationSeconds = breakSec
            )
            notificationHelper.sendBreakReminderNotification(
                appName = activeName,
                reminderMessage = settings.reminderMessage,
                breakMinutes = settings.breakDurationMinutes,
                playSound = settings.soundOnBreak,
                vibrate = settings.vibrateOnBreak
            )
            lastLockEnforcedPackage = activePkg
            lastLockEnforcedElapsedMs = SystemClock.elapsedRealtime()
            currentForegroundPackage = null
            grayscaleController.setGrayscaleActive(false)
            serviceBridge?.onBreakLockTriggered(activePkg)
            val livePkg = lastObservedRawPackage
            val stillInTargetOrUnknown = livePkg == null || livePkg == activePkg || livePkg == context.packageName
            if (stillInTargetOrUnknown) {
                enforceBreakPresentation(
                    appName = activeName,
                    remainingSeconds = breakSec,
                    totalSeconds = breakSec,
                    settings = settings,
                    targetLockedPackage = activePkg
                )
            }
        } else if (shouldPersistPeriodic) {
            settingsRepository.saveActiveSessionProgress(
                packageName = activePkg,
                appName = activeName,
                elapsedSeconds = newElapsed,
                updatedAtMillis = now
            )
        }
    }

    private fun persistActiveSessionIfNeeded(force: Boolean, now: Long) {
        val pkg: String?
        val name: String?
        val elapsed: Int
        synchronized(stateLock) {
            pkg = sessionOwnerPackage ?: trackedAppPackage
            name = sessionOwnerName ?: trackedAppName
            elapsed = continuousElapsedSeconds
            if (!force && (elapsed - lastPersistedElapsedSeconds) < 5) {
                return
            }
            if (pkg != null && name != null && elapsed > 0) {
                lastPersistedElapsedSeconds = elapsed
                lastPersistedAtMillis = now
            }
        }
        if (pkg != null && name != null && elapsed > 0) {
            scope.launch {
                settingsRepository.saveActiveSessionProgress(
                    packageName = pkg,
                    appName = name,
                    elapsedSeconds = elapsed,
                    updatedAtMillis = now
                )
            }
        }
    }

    private fun enforceStrictBreakLock(attemptedAppName: String, lockedPackage: String? = null) {
        lastLockEnforcedPackage = lockedPackage
        lastLockEnforcedElapsedMs = SystemClock.elapsedRealtime()
        currentForegroundPackage = null
        grayscaleController.setGrayscaleActive(false)
        serviceBridge?.onBreakLockTriggered(lockedPackage)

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
            settings = settings,
            targetLockedPackage = lockedPackage
        )
    }

    private fun isUnselectedAppNowForeground(targetLockedPackage: String?): Boolean {
        val currentPkg = lastObservedRawPackage ?: return false
        if (currentPkg == targetLockedPackage || currentPkg == context.packageName) return false
        val isWebBreakActive = currentSettings.webBreakEndTimestampMillis > System.currentTimeMillis()
        if (isWebBreakActive && isBrowserPackage(currentPkg)) return false
        if (monitoredAppsMap.containsKey(currentPkg)) return false
        return true
    }

    private fun enforceBreakPresentation(
        appName: String,
        remainingSeconds: Int,
        totalSeconds: Int,
        settings: WellnessSettings,
        targetLockedPackage: String? = null
    ) {
        if (targetLockedPackage != null && isUnselectedAppNowForeground(targetLockedPackage)) {
            overlayController.dismissOverlay()
            return
        }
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
                if (targetLockedPackage != null && isUnselectedAppNowForeground(targetLockedPackage)) {
                    overlayController.dismissOverlay()
                } else {
                    performHomeReturnCompat()
                    launchBreakLockActivity()
                }
            }
        )
    }

    private fun performHomeReturnCompat() {
        val bridge = serviceBridge
        if (bridge != null) {
            bridge.performHomeReturn()
        } else {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(homeIntent) }
        }
    }

    private fun enforceDailyOpenLimitLock(
        lockedPackage: String,
        appName: String,
        usedOpens: Int,
        maxOpens: Int,
        settings: WellnessSettings
    ) {
        lastLockEnforcedPackage = lockedPackage
        lastLockEnforcedElapsedMs = SystemClock.elapsedRealtime()
        currentForegroundPackage = null
        grayscaleController.setGrayscaleActive(false)
        serviceBridge?.onBreakLockTriggered(lockedPackage)

        dailyLimitLockActive = true
        dailyLimitLockAppName = appName
        dailyLimitLockPackage = lockedPackage
        dailyLimitLockDate = wellnessRepository.todayDateString()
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
                if (isUnselectedAppNowForeground(lockedPackage)) {
                    overlayController.dismissOverlay()
                } else {
                    performHomeReturnCompat()
                    launchBreakLockActivity()
                }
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

    private fun flushPendingUsageSession(wasBlocked: Boolean, keepContinuousTimer: Boolean = false) {
        val pkg: String?
        val name: String?
        val sec: Int
        synchronized(stateLock) {
            pkg = sessionOwnerPackage
            name = sessionOwnerName
            sec = if (keepContinuousTimer) {
                sessionOwnerElapsedSeconds
            } else {
                continuousElapsedSeconds.coerceAtLeast(sessionOwnerElapsedSeconds)
            }
            sessionOwnerPackage = null
            sessionOwnerName = null
            sessionOwnerElapsedSeconds = 0
        }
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
        grayscaleController.setGrayscaleActive(false)
        flushPendingUsageSession(wasBlocked = false, keepContinuousTimer = false)
        synchronized(stateLock) {
            trackedAppPackage = null
            trackedAppName = null
            continuousElapsedSeconds = 0
            lastLeftMonitoredAtMillis = 0L
            lastActiveTickElapsedMs = 0L
            lastPersistedElapsedSeconds = 0
            lastPersistedAtMillis = 0L
        }
        scope.launch {
            settingsRepository.clearActiveSessionProgress()
        }
        notificationHelper.clearLiveTimerNotification()
        publishSnapshot()
    }

    private fun syncGrayscaleState(nowMillis: Long = System.currentTimeMillis()) {
        val settings = currentSettings
        val activePkg = trackedAppPackage
        val monitoredPkg = if (activePkg != null && monitoredAppsMap.containsKey(activePkg)) activePkg else null
        val isPayment = isProtectedPaymentApp(activePkg) || isProtectedPaymentApp(lastObservedRawPackage)
        val shouldBeGray = shouldEnableGrayscale(
            featureEnabled = settings.grayscaleSelectedAppsEnabled,
            isMonitoringEnabled = settings.isMonitoringEnabled,
            isScreenInteractive = isScreenInteractive,
            isAppBreakActive = settings.breakEndTimestampMillis > nowMillis,
            isDailyLimitLocked = dailyLimitLockActive,
            activeMonitoredPackage = monitoredPkg,
            isPaymentApp = isPayment
        )
        grayscaleController.setGrayscaleActive(shouldBeGray)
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
            activeAppName = trackedAppName ?: sessionOwnerName,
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
