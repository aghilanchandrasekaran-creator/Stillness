package com.example.service

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.StillnessApplication
import com.example.domain.FocusServiceBridge
import com.example.domain.PermissionChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Monitors foreground app switches strictly for user-selected apps using Android's
 * UsageStatsManager API (zero AccessibilityService hooks, zero screen-content access).
 */
class FocusMonitorService : Service(), FocusServiceBridge {

    companion object {
        private const val TAG = "FocusMonitorService"
        private const val SETTINGS_TIMEOUT_MS = 3_000L
        private const val ACTION_PING_POLL = "com.example.action.PING_FOCUS_POLL"
        private const val POLL_INTERVAL_MS = 1000L
        private const val IDLE_HEARTBEAT_MS = 60_000L
        private const val INITIAL_LOOKBACK_MS = 4 * 60 * 60_000L
        private const val STALE_QUERY_THRESHOLD_MS = 120_000L
        private const val HEARTBEAT_STALE_MS = 15_000L
        private const val WATCHDOG_INTERVAL_MS = 3 * 60_000L
        private const val WATCHDOG_RESTART_DELAY_MS = 1_500L
        private const val WATCHDOG_REQUEST_CODE = 5001
        private const val ALARM_SHOW_REQUEST_CODE = 5002

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var isPollingLoopActive: Boolean = false
            private set

        @Volatile
        var isScreenActivelyInteractive: Boolean = true
            private set

        @Volatile
        var lastPollElapsedMs: Long = 0L
            private set

        @Volatile
        private var cachedMonitoringEnabled: Boolean = true

        @Volatile
        private var cachedStrictKeepAliveEnabled: Boolean = true

        fun isHealthy(): Boolean {
            if (!isRunning || !isPollingLoopActive) return false
            if (!isScreenActivelyInteractive) return true
            val heartbeat = lastPollElapsedMs
            return heartbeat == 0L || (SystemClock.elapsedRealtime() - heartbeat) < HEARTBEAT_STALE_MS
        }

        fun syncState(
            context: Context,
            isMonitoringEnabled: Boolean,
            strictKeepAliveEnabled: Boolean = cachedStrictKeepAliveEnabled
        ) {
            cachedMonitoringEnabled = isMonitoringEnabled
            cachedStrictKeepAliveEnabled = strictKeepAliveEnabled
            val shouldRun = isMonitoringEnabled && PermissionChecker.isUsageStatsGranted(context)
            val intent = Intent(context, FocusMonitorService::class.java)
            if (shouldRun) {
                scheduleWatchdog(context, WATCHDOG_INTERVAL_MS, strictKeepAliveEnabled)
                WatchdogScheduler.scheduleJob(context)
                if (!isRunning) {
                    runCatching { ContextCompat.startForegroundService(context, intent) }
                } else {
                    val pingIntent = Intent(context, FocusMonitorService::class.java).apply {
                        action = ACTION_PING_POLL
                    }
                    val pingSent = runCatching {
                        ContextCompat.startForegroundService(context, pingIntent)
                        true
                    }.getOrDefault(false)
                    if (!pingSent || !isHealthy()) {
                        runCatching { ContextCompat.startForegroundService(context, intent) }
                    }
                }
            } else {
                cancelWatchdog(context)
                runCatching { context.stopService(intent) }
            }
        }

        fun syncStateFromBackground(
            context: Context,
            isMonitoringEnabled: Boolean,
            strictKeepAliveEnabled: Boolean = cachedStrictKeepAliveEnabled
        ) {
            cachedMonitoringEnabled = isMonitoringEnabled
            cachedStrictKeepAliveEnabled = strictKeepAliveEnabled
            val shouldRun = isMonitoringEnabled && PermissionChecker.isUsageStatsGranted(context)
            val intent = Intent(context, FocusMonitorService::class.java)
            if (shouldRun) {
                scheduleWatchdog(context, WATCHDOG_INTERVAL_MS, strictKeepAliveEnabled)
                WatchdogScheduler.scheduleJob(context)
                if (!isHealthy()) {
                    val started = runCatching {
                        ContextCompat.startForegroundService(context, intent)
                    }.isSuccess
                    if (!started) {
                        val app = context.applicationContext as? StillnessApplication
                        val fgSnapshot = queryForegroundPackageSnapshot(context)
                        val fgPkg = fgSnapshot?.first
                        val fgClass = fgSnapshot?.second
                        val coordinator = app?.coordinator
                        val hasOverlay = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
                        if (coordinator != null && fgPkg != null && hasOverlay &&
                            coordinator.shouldTriggerBackgroundOverlayLock(fgPkg, fgClass)
                        ) {
                            runCatching { coordinator.onForegroundPackageObserved(fgPkg, className = fgClass) }
                                .onFailure { error ->
                                    Log.w(TAG, "Background lock trigger failed: ${error.javaClass.simpleName}")
                                }
                            // Android 15+ allows FGS start once an overlay window is visible; retry shortly
                            runCatching {
                                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                    if (PermissionChecker.isUsageStatsGranted(context)) {
                                        runCatching { ContextCompat.startForegroundService(context, intent) }
                                    }
                                }, 250L)
                            }
                        }
                        runCatching { app?.notificationHelper?.sendResumeGuardNotification() }
                    }
                }
            } else {
                cancelWatchdog(context)
                runCatching { context.stopService(intent) }
            }
        }

        private fun queryForegroundPackageSnapshot(context: Context): Pair<String, String?>? {
            if (!PermissionChecker.isUsageStatsGranted(context)) return null
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
            val now = System.currentTimeMillis()
            val tracker = ForegroundEventTracker()
            val start = (now - 15 * 60_000L).coerceAtLeast(0L)
            querySampledEventsStatic(usm, start, now)?.let { events ->
                tracker.processEvents(events.asSequence(), nowMillis = now)
            }
            if (tracker.activePackage == null && tracker.lastTransitionTimestampMillis == 0L) {
                queryFallbackRecentPackageInfoStatic(usm, now, context.packageName)?.let { fallback ->
                    tracker.applyRecentStatsFallbackIfNeeded(
                        fallbackPackage = fallback.first,
                        fallbackLastTimeUsedMillis = fallback.second,
                        nowMillis = now,
                        isInitialOrStale = true
                    )
                }
            }
            val pkg = tracker.activePackage ?: return null
            return pkg to tracker.activeClass
        }

        private fun watchdogPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context.applicationContext, WatchdogAlarmReceiver::class.java)
            return PendingIntent.getBroadcast(
                context.applicationContext,
                WATCHDOG_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun alarmShowPendingIntent(context: Context): PendingIntent {
            val launchIntent = Intent(context.applicationContext, com.example.MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            return PendingIntent.getActivity(
                context.applicationContext,
                ALARM_SHOW_REQUEST_CODE,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun scheduleWatchdog(
            context: Context,
            delayMillis: Long = WATCHDOG_INTERVAL_MS,
            strictKeepAlive: Boolean = cachedStrictKeepAliveEnabled
        ) {
            cachedStrictKeepAliveEnabled = strictKeepAlive
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val elapsedTriggerAt = SystemClock.elapsedRealtime() + delayMillis
            val rtcTriggerAt = System.currentTimeMillis() + delayMillis
            val pendingIntent = watchdogPendingIntent(context)
            val hasExactPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            val canExactFallback = hasExactPermission || PermissionChecker.isIgnoringBatteryOptimizations(context)

            val alarmClockScheduled = if (strictKeepAlive && canExactFallback) {
                runCatching {
                    val info = AlarmManager.AlarmClockInfo(rtcTriggerAt, alarmShowPendingIntent(context))
                    alarmManager.setAlarmClock(info, pendingIntent)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (alarmClockScheduled) return

            val exactScheduled = if (canExactFallback) {
                runCatching {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        elapsedTriggerAt,
                        pendingIntent
                    )
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (!exactScheduled) {
                runCatching {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        elapsedTriggerAt,
                        pendingIntent
                    )
                }
            }
        }

        fun cancelWatchdog(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching {
                alarmManager.cancel(watchdogPendingIntent(context))
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollingJob: Job? = null
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    private var usageStatsManager: UsageStatsManager? = null
    private var powerManager: PowerManager? = null
    private var keyguardManager: KeyguardManager? = null

    private val foregroundTracker = ForegroundEventTracker()
    private val pollLock = Any()
    private var lastQueryTimestampMillis: Long = 0L

    @Volatile
    private var isInteractive: Boolean = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF,
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT,
                Intent.ACTION_USER_UNLOCKED -> Unit
                else -> return
            }
            val activeNow = computeIsActivelyInteractive()
            val becameActive = activeNow && !isInteractive
            isInteractive = activeNow
            isScreenActivelyInteractive = activeNow
            if (becameActive) {
                lastPollElapsedMs = SystemClock.elapsedRealtime()
            }
            (application as StillnessApplication).coordinator.onScreenStateChanged(activeNow)
            wakeSignal.trySend(Unit)
            if (activeNow) {
                serviceScope.launch {
                    runCatching { pollForegroundPackage() }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        lastPollElapsedMs = SystemClock.elapsedRealtime()
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager

        val app = application as StillnessApplication
        app.grayscaleController.restoreIfApplied()
        app.notificationHelper.clearResumeGuardNotification()
        app.coordinator.attachService(this)

        isInteractive = computeIsActivelyInteractive()
        isScreenActivelyInteractive = isInteractive
        app.coordinator.onScreenStateChanged(isInteractive)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_USER_UNLOCKED)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        if (!startForegroundCompat()) {
            isRunning = false
            stopSelf()
            return
        }
        scheduleWatchdog(this, WATCHDOG_INTERVAL_MS, cachedStrictKeepAliveEnabled)
        startPollingLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startForegroundCompat()) {
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (pollingJob?.isActive != true) {
            startPollingLoop()
        }
        serviceScope.launch {
            val app = application as StillnessApplication
            val settings = runCatching {
                withTimeoutOrNull(SETTINGS_TIMEOUT_MS) {
                    app.settingsRepository.settingsFlow.first()
                }
            }.getOrNull()
            val monitoringEnabled = settings?.isMonitoringEnabled ?: cachedMonitoringEnabled
            val strictKeepAlive = settings?.strictKeepAliveEnabled ?: cachedStrictKeepAliveEnabled
            cachedMonitoringEnabled = monitoringEnabled
            cachedStrictKeepAliveEnabled = strictKeepAlive
            val canMonitor = PermissionChecker.isUsageStatsGranted(this@FocusMonitorService)
            if (!canMonitor || !monitoringEnabled) {
                runCatching { cancelWatchdog(this@FocusMonitorService) }
                runCatching {
                    ServiceCompat.stopForeground(this@FocusMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                }
                stopSelf()
            } else {
                runCatching { scheduleWatchdog(this@FocusMonitorService, WATCHDOG_INTERVAL_MS, strictKeepAlive) }
                    .onFailure { error ->
                        Log.w(TAG, "Watchdog reschedule failed: ${error.javaClass.simpleName}")
                    }
                runCatching { pollForegroundPackage() }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching {
            (application as? StillnessApplication)?.grayscaleController?.restoreIfApplied()
        }.onFailure { error ->
            Log.w(TAG, "Grayscale restore on task removal failed: ${error.javaClass.simpleName}")
        }
        runCatching {
            if (cachedMonitoringEnabled && PermissionChecker.isUsageStatsGranted(applicationContext)) {
                scheduleWatchdog(applicationContext, WATCHDOG_RESTART_DELAY_MS, cachedStrictKeepAliveEnabled)
                WatchdogScheduler.scheduleImmediateReviveJob(applicationContext)
            }
        }.onFailure { error ->
            Log.w(TAG, "Task removal recovery scheduling failed: ${error.javaClass.simpleName}")
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isRunning = false
        isPollingLoopActive = false
        lastPollElapsedMs = 0L
        pollingJob?.cancel()
        pollingJob = null
        wakeSignal.close()
        serviceScope.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        val app = application as StillnessApplication
        app.grayscaleController.restoreIfApplied()
        app.coordinator.detachService()
        super.onDestroy()
    }

    override fun performHomeReturn() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(homeIntent) }
    }

    override fun onBreakLockTriggered(lockedPackage: String?) {
        synchronized(pollLock) {
            foregroundTracker.clearActiveOnLock(lockedPackage, System.currentTimeMillis())
        }
    }

    private fun computeIsActivelyInteractive(): Boolean {
        val screenOn = powerManager?.isInteractive ?: true
        val locked = keyguardManager?.isKeyguardLocked ?: false
        return screenOn && !locked
    }

    private fun startForegroundCompat(): Boolean {
        val app = application as StillnessApplication
        val notification = app.notificationHelper.buildForegroundGuardNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        return runCatching {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.SERVICE_NOTIFICATION_ID,
                notification,
                fgsType
            )
            true
        }.getOrDefault(false)
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = serviceScope.launch {
            isPollingLoopActive = true
            try {
                while (isActive) {
                    val activeNow = computeIsActivelyInteractive()
                    isScreenActivelyInteractive = activeNow
                    if (activeNow != isInteractive) {
                        isInteractive = activeNow
                        (application as StillnessApplication).coordinator.onScreenStateChanged(activeNow)
                    }
                    lastPollElapsedMs = SystemClock.elapsedRealtime()
                    if (activeNow) {
                        runCatching { pollForegroundPackage() }
                    }
                    val sleepMs = if (activeNow) POLL_INTERVAL_MS else IDLE_HEARTBEAT_MS
                    withTimeoutOrNull(sleepMs) {
                        wakeSignal.receive()
                    }
                }
            } finally {
                isPollingLoopActive = false
            }
        }
    }

    private fun pollForegroundPackage() {
        val app = application as StillnessApplication
        var recoveredGapSeconds = 0
        var observedClass: String? = null
        val observedPackage: String? = synchronized(pollLock) {
            if (!PermissionChecker.isUsageStatsGranted(this)) return
            val usm = usageStatsManager ?: return

            val now = System.currentTimeMillis()
            val previousQueryTs = lastQueryTimestampMillis
            val isInitialOrStale = previousQueryTs == 0L ||
                (now - previousQueryTs) > STALE_QUERY_THRESHOLD_MS

            if (isInitialOrStale) {
                foregroundTracker.reset()
            }

            val windowStart = if (isInitialOrStale) {
                val maxLookback = (now - INITIAL_LOOKBACK_MS).coerceAtLeast(0L)
                if (previousQueryTs > 0L) {
                    maxOf(maxLookback, previousQueryTs - 5_000L)
                } else {
                    maxLookback
                }
            } else {
                (previousQueryTs - 2_000L).coerceAtLeast(now - 60_000L)
            }

            val sampledEvents = querySampledEventsStatic(usm, windowStart, now)
            if (sampledEvents != null) {
                foregroundTracker.processEvents(sampledEvents.asSequence(), nowMillis = now)
            }

            if (foregroundTracker.activePackage == null || foregroundTracker.hasPendingPause) {
                val fallbackInfo = queryFallbackRecentPackageInfoStatic(usm, now, packageName)
                if (fallbackInfo != null) {
                    foregroundTracker.applyRecentStatsFallbackIfNeeded(
                        fallbackPackage = fallbackInfo.first,
                        fallbackLastTimeUsedMillis = fallbackInfo.second,
                        nowMillis = now,
                        isInitialOrStale = isInitialOrStale && foregroundTracker.activePackage == null
                    )
                }
            }

            val activePkg = foregroundTracker.activePackage
            observedClass = foregroundTracker.activeClass
            if (isInitialOrStale && activePkg != null && sampledEvents != null) {
                val sinceTs = maxOf(app.coordinator.lastPersistedSessionAtMillis, previousQueryTs)
                recoveredGapSeconds = ForegroundEventTracker.estimateCurrentStintSeconds(
                    events = sampledEvents.asSequence(),
                    targetPackage = activePkg,
                    nowMillis = now,
                    sinceTimestampMillis = sinceTs
                )
            }

            lastQueryTimestampMillis = now
            lastPollElapsedMs = SystemClock.elapsedRealtime()
            activePkg
        }

        app.coordinator.onForegroundPackageObserved(
            packageName = observedPackage,
            recoveredGapSeconds = recoveredGapSeconds,
            className = observedClass
        )
    }
}

private fun querySampledEventsStatic(
    usm: UsageStatsManager,
    startMillis: Long,
    endMillis: Long
): List<ForegroundEventTracker.SampledEvent>? {
    return runCatching {
        val events = usm.queryEvents(startMillis, endMillis) ?: return@runCatching null
        val event = UsageEvents.Event()
        val list = ArrayList<ForegroundEventTracker.SampledEvent>(24)

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue

            @Suppress("DEPRECATION")
            val kind = when {
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) ||
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    ForegroundEventTracker.EventKind.RESUMED
                }
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    event.eventType == UsageEvents.Event.ACTIVITY_PAUSED) ||
                    event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    ForegroundEventTracker.EventKind.PAUSED
                }
                event.eventType == UsageEvents.Event.USER_INTERACTION -> {
                    ForegroundEventTracker.EventKind.INTERACTED
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    event.eventType == UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    ForegroundEventTracker.EventKind.SCREEN_ON
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    event.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    ForegroundEventTracker.EventKind.SCREEN_OFF
                }
                else -> ForegroundEventTracker.EventKind.OTHER
            }

            if (kind != ForegroundEventTracker.EventKind.OTHER) {
                list.add(
                    ForegroundEventTracker.SampledEvent(
                        packageName = pkg,
                        className = event.className,
                        kind = kind,
                        timestampMillis = event.timeStamp
                    )
                )
            }
        }
        list
    }.getOrNull()
}

private fun queryFallbackRecentPackageInfoStatic(
    usm: UsageStatsManager,
    now: Long,
    ownPackageName: String
): Pair<String, Long>? {
    return runCatching {
        val stats = usm.queryUsageStats(
            UsageStatsManager.INTERVAL_BEST,
            now - 6 * 60 * 60_000L,
            now
        )
        val recencyCutoff = now - 2 * 60_000L
        var bestPkg: String? = null
        var bestAt = 0L
        stats?.forEach { stat ->
            val pkg = stat.packageName ?: return@forEach
            if (pkg == "com.android.systemui" || pkg == "android" || pkg == ownPackageName) return@forEach
            val lastActive = stat.lastTimeUsed
            if (lastActive >= recencyCutoff && lastActive > bestAt) {
                bestAt = lastActive
                bestPkg = pkg
            }
        }
        bestPkg?.let { it to bestAt }
    }.getOrNull()
}
