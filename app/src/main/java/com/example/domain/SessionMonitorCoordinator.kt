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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
    private val overlayController: BreakOverlayController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tickerWakeSignal = Channel<Unit>(Channel.CONFLATED)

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
        if (!interactive) {
            persistActiveSessionIfNeeded(force = true, now = now)
        }
        wakeTicker()
    }

    fun isBrowserInForeground(): Boolean = isBrowserCurrentlyForeground

    private fun isProtectedPaymentApp(packageName: String?): Boolean {
        return packageName == "com.google.android.apps.nbu.paisa.user" ||
            packageName == "com.google.android.apps.walletnfcrel"
    }

    private fun isBrowserPackage(packageName: String?): Boolean {
        if (packageName == null) return false
        val lower = packageName.lowercase()
        return lower == "com.android.chrome" ||
            lower.startsWith("com.chrome.") ||
            lower == "com.sec.android.app.sbrowser" ||
            lower == "org.mozilla.firefox" ||
            lower == "org.mozilla.focus" ||
            lower == "com.microsoft.emmx" ||
            lower == "com.brave.browser" ||
            lower == "com.opera.browser" ||
            lower == "com.opera.mini.native" ||
            lower == "com.duckduckgo.mobile.android" ||
            lower == "com.hihonor.browser" ||
            lower == "com.huawei.browser" ||
            lower == "com.vivaldi.browser" ||
            lower == "com.kiwibrowser.browser" ||
            lower.contains("browser")
    }

    fun onForegroundPackageObserved(packageName: String?, recoveredGapSeconds: Int = 0) {
        if (packageName == "com.android.systemui") return

        lastObservedRawPackage = packageName
        isBrowserCurrentlyForeground = isBrowserPackage(packageName)

        if (isProtectedPaymentApp(packageName)) {
            currentForegroundPackage = null
            overlayController.dismissOverlay()
            return
        }

        val settings = currentSettings
        val monitored = if (packageName != null) monitoredAppsMap[packageName] else null
        // Only retain monitored package names in memory; discard unmonitored/payment apps
        currentForegroundPackage = monitored?.packageName

        // Check active strict break cooldown first (app or web break)
        val now = System.currentTimeMillis()
        val isAppBreakActive = settings.breakEndTimestampMillis > now
        val isWebBreakActive = settings.webBreakEndTimestampMillis > now
        val isGuardedSettings = (isAppBreakActive || isWebBreakActive) &&
            settings.lockSettingsDuringBreak &&
            SettingsGuardHelper.isGuardedSettingsPackage(packageName)

        if (monitored == null && !isGuardedSettings && packageName != context.packageName) {
            val elapsedSinceLock = SystemClock.elapsedRealtime() - lastLockEnforcedElapsedMs
            if (packageName != null || lastLockEnforcedElapsedMs == 0L || elapsedSinceLock >= 1_500L) {
                overlayController.dismissOverlay()
            }
        }

        if (isAppBreakActive || isWebBreakActive) {
            if (isAppBreakActive && monitored != null) {
                val nowElapsed = SystemClock.elapsedRealtime()
                if (lastLockEnforcedPackage != monitored.packageName ||
                    (nowElapsed - lastLockEnforcedElapsedMs) >= 1_800L
                ) {
                    enforceStrictBreakLock(monitored.appName, monitored.packageName)
                }
                return
            }
            if (isGuardedSettings) {
                val nowElapsed = SystemClock.elapsedRealtime()
                if (lastLockEnforcedPackage != packageName ||
                    (nowElapsed - lastLockEnforcedElapsedMs) >= 1_800L
                ) {
                    enforceStrictBreakLock("Device Settings & App Protection", packageName)
                }
                return
            }
            if (isAppBreakActive) {
                return
            }
        }

        if (!settings.isMonitoringEnabled) {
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

            synchronized(stateLock) {
                if (trackedAppPackage == monitored.packageName && !dailyLimitLockActive) {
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

            if (switchedFromOtherApp) {
                flushPendingUsageSession(wasBlocked = false, keepContinuousTimer = true)
            }

            if (recoveredGapSeconds > 0 && isScreenInteractive) {
                applyRecoveredForegroundGap(
                    pkg = monitored.packageName,
                    appName = monitored.appName,
                    gapSeconds = recoveredGapSeconds,
                    now = now,
                    settings = settings
                )
            } else if (becameActive) {
                wakeTicker()
                publishSnapshot()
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
            if (pausedNow) {
                // Keep cumulative elapsed seconds intact until a full break cooldown completes
                persistActiveSessionIfNeeded(force = true, now = now)
                wakeTicker()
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

    fun resetCurrentSessionManually() {
        val settings = currentSettings
        val now = System.currentTimeMillis()
        if (settings.breakEndTimestampMillis > now || settings.webBreakEndTimestampMillis > now) {
            return
        }
        resetTrackingState()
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
                                if (continuousElapsedSeconds == 0 && trackedAppPackage == null) {
                                    sessionOwnerPackage = matchedApp.packageName
                                    sessionOwnerName = settings.activeSessionAppName.ifBlank { matchedApp.appName }
                                    continuousElapsedSeconds = settings.activeSessionElapsedSeconds
                                    sessionOwnerElapsedSeconds = settings.activeSessionElapsedSeconds
                                    lastPersistedElapsedSeconds = settings.activeSessionElapsedSeconds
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

                wakeTicker()
                publishSnapshot()
            }
        }
    }

    fun shouldTriggerBackgroundOverlayLock(foregroundPackage: String?): Boolean {
        if (foregroundPackage == null) return false
        val settings = currentSettings
        val now = System.currentTimeMillis()
        val monitored = monitoredAppsMap[foregroundPackage]
        val isAppBreakActive = settings.breakEndTimestampMillis > now
        val isWebBreakActive = settings.webBreakEndTimestampMillis > now
        if ((isAppBreakActive || isWebBreakActive) &&
            settings.lockSettingsDuringBreak &&
            SettingsGuardHelper.isGuardedSettingsPackage(foregroundPackage)
        ) {
            return true
        }
        if (monitored == null) return false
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
        }
    }

    private fun applyRecoveredForegroundGap(
        pkg: String,
        appName: String,
        gapSeconds: Int,
        now: Long,
        settings: WellnessSettings
    ) {
        if (gapSeconds <= 0) return
        val cappedGap = gapSeconds.coerceIn(1, settings.sessionLimitMinutes * 60)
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
    ) {
        val newElapsed: Int
        val appElapsed: Int
        val limitSeconds = settings.sessionLimitMinutes * 60
        var shouldPersistPeriodic = false

        synchronized(stateLock) {
            continuousElapsedSeconds += stepSeconds
            sessionOwnerElapsedSeconds += stepSeconds
            newElapsed = continuousElapsedSeconds
            appElapsed = sessionOwnerElapsedSeconds
            if (newElapsed < limitSeconds && (newElapsed - lastPersistedElapsedSeconds) >= 5) {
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
                usageDurationSeconds = newElapsed,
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
        if (monitoredAppsMap.containsKey(currentPkg)) return false
        val settings = currentSettings
        val breakActive = settings.breakEndTimestampMillis > System.currentTimeMillis() ||
            settings.webBreakEndTimestampMillis > System.currentTimeMillis()
        if (breakActive && settings.lockSettingsDuringBreak &&
            SettingsGuardHelper.isGuardedSettingsPackage(currentPkg)
        ) {
            return false
        }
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
        serviceBridge?.onBreakLockTriggered(lockedPackage)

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
