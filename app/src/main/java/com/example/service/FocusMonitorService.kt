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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Monitors foreground app switches strictly for user-selected apps using Android's
 * UsageStatsManager API (zero AccessibilityService hooks, zero screen-content access).
 */
class FocusMonitorService : Service(), FocusServiceBridge {

    companion object {
        private const val ACTION_PING_POLL = "com.example.action.PING_FOCUS_POLL"
        private const val POLL_INTERVAL_MS = 1000L
        private const val INITIAL_LOOKBACK_MS = 4 * 60 * 60_000L
        private const val STALE_QUERY_THRESHOLD_MS = 120_000L
        private const val HEARTBEAT_STALE_MS = 15_000L
        private const val WATCHDOG_INTERVAL_MS = 10 * 60_000L
        private const val WATCHDOG_RESTART_DELAY_MS = 1_500L
        private const val WATCHDOG_REQUEST_CODE = 5001

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var lastPollElapsedMs: Long = 0L
            private set

        @Volatile
        private var cachedMonitoringEnabled: Boolean = true

        fun isHealthy(): Boolean {
            if (!isRunning) return false
            val heartbeat = lastPollElapsedMs
            return heartbeat == 0L || (SystemClock.elapsedRealtime() - heartbeat) < HEARTBEAT_STALE_MS
        }

        fun syncState(context: Context, isMonitoringEnabled: Boolean) {
            cachedMonitoringEnabled = isMonitoringEnabled
            val shouldRun = isMonitoringEnabled && PermissionChecker.isUsageStatsGranted(context)
            val intent = Intent(context, FocusMonitorService::class.java)
            if (shouldRun) {
                scheduleWatchdog(context, WATCHDOG_INTERVAL_MS)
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

        fun syncStateFromBackground(context: Context, isMonitoringEnabled: Boolean) {
            cachedMonitoringEnabled = isMonitoringEnabled
            val shouldRun = isMonitoringEnabled && PermissionChecker.isUsageStatsGranted(context)
            val intent = Intent(context, FocusMonitorService::class.java)
            if (shouldRun) {
                scheduleWatchdog(context, WATCHDOG_INTERVAL_MS)
                WatchdogScheduler.scheduleJob(context)
                if (!isHealthy()) {
                    val started = runCatching {
                        ContextCompat.startForegroundService(context, intent)
                    }.isSuccess
                    if (!started) {
                        (context.applicationContext as? StillnessApplication)
                            ?.notificationHelper
                            ?.sendResumeGuardNotification()
                    }
                }
            } else {
                cancelWatchdog(context)
                runCatching { context.stopService(intent) }
            }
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

        fun scheduleWatchdog(context: Context, delayMillis: Long = WATCHDOG_INTERVAL_MS) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val triggerAt = SystemClock.elapsedRealtime() + delayMillis
            val pendingIntent = watchdogPendingIntent(context)
            runCatching {
                val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alarmManager.canScheduleExactAlarms()
                } else {
                    true
                }
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        triggerAt,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        triggerAt,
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
                Intent.ACTION_USER_PRESENT -> Unit
                else -> return
            }
            val activeNow = computeIsActivelyInteractive()
            isInteractive = activeNow
            (application as StillnessApplication).coordinator.onScreenStateChanged(activeNow)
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
        app.notificationHelper.clearResumeGuardNotification()
        app.coordinator.attachService(this)

        isInteractive = computeIsActivelyInteractive()
        app.coordinator.onScreenStateChanged(isInteractive)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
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
        scheduleWatchdog(this, WATCHDOG_INTERVAL_MS)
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
            val settings = runCatching { app.settingsRepository.settingsFlow.first() }.getOrNull()
            val monitoringEnabled = settings?.isMonitoringEnabled ?: cachedMonitoringEnabled
            cachedMonitoringEnabled = monitoringEnabled
            val canMonitor = PermissionChecker.isUsageStatsGranted(this@FocusMonitorService)
            if (!canMonitor || !monitoringEnabled) {
                cancelWatchdog(this@FocusMonitorService)
                ServiceCompat.stopForeground(this@FocusMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            } else {
                scheduleWatchdog(this@FocusMonitorService, WATCHDOG_INTERVAL_MS)
                runCatching { pollForegroundPackage() }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (cachedMonitoringEnabled && PermissionChecker.isUsageStatsGranted(applicationContext)) {
            scheduleWatchdog(applicationContext, WATCHDOG_RESTART_DELAY_MS)
            WatchdogScheduler.scheduleImmediateReviveJob(applicationContext)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isRunning = false
        lastPollElapsedMs = 0L
        pollingJob?.cancel()
        pollingJob = null
        serviceScope.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        (application as StillnessApplication).coordinator.detachService()
        super.onDestroy()
    }

    override fun performHomeReturn() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(homeIntent) }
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
            while (isActive) {
                lastPollElapsedMs = SystemClock.elapsedRealtime()
                val activeNow = computeIsActivelyInteractive()
                if (activeNow != isInteractive) {
                    isInteractive = activeNow
                    (application as StillnessApplication).coordinator.onScreenStateChanged(activeNow)
                }
                if (activeNow) {
                    runCatching { pollForegroundPackage() }
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun pollForegroundPackage() {
        val observedPackage: String? = synchronized(pollLock) {
            if (!PermissionChecker.isUsageStatsGranted(this)) return
            val usm = usageStatsManager ?: return

            val now = System.currentTimeMillis()
            val isInitialOrStale = lastQueryTimestampMillis == 0L ||
                (now - lastQueryTimestampMillis) > STALE_QUERY_THRESHOLD_MS

            if (isInitialOrStale) {
                foregroundTracker.reset()
            }

            val windowStart = if (isInitialOrStale) {
                (now - INITIAL_LOOKBACK_MS).coerceAtLeast(0L)
            } else {
                (lastQueryTimestampMillis - 2_000L).coerceAtLeast(now - 60_000L)
            }

            querySampledEvents(usm, windowStart, now)?.let { events ->
                foregroundTracker.processEvents(events.asSequence())
            }

            if (foregroundTracker.activePackage == null) {
                val fallbackInfo = queryFallbackRecentPackageInfo(usm, now)
                if (fallbackInfo != null) {
                    foregroundTracker.applyRecentStatsFallbackIfNeeded(
                        fallbackPackage = fallbackInfo.first,
                        fallbackLastTimeUsedMillis = fallbackInfo.second,
                        nowMillis = now,
                        isInitialOrStale = isInitialOrStale
                    )
                }
            }

            lastQueryTimestampMillis = now
            lastPollElapsedMs = SystemClock.elapsedRealtime()
            foregroundTracker.activePackage
        }

        (application as StillnessApplication).coordinator
            .onForegroundPackageObserved(observedPackage)
    }

    private fun querySampledEvents(
        usm: UsageStatsManager,
        startMillis: Long,
        endMillis: Long
    ): List<ForegroundEventTracker.SampledEvent>? {
        return runCatching {
            val events = usm.queryEvents(startMillis, endMillis) ?: return@runCatching null
            val event = UsageEvents.Event()
            val list = ArrayList<ForegroundEventTracker.SampledEvent>(16)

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

    private fun queryFallbackRecentPackageInfo(usm: UsageStatsManager, now: Long): Pair<String, Long>? {
        return runCatching {
            val stats = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_BEST,
                now - 6 * 60 * 60_000L,
                now
            )
            val recencyCutoff = now - 30 * 60_000L
            val top = stats
                ?.filter {
                    it.packageName != "com.android.systemui" &&
                        it.packageName != "android" &&
                        it.lastTimeUsed >= recencyCutoff
                }
                ?.maxByOrNull { it.lastTimeUsed }
            if (top != null) top.packageName to top.lastTimeUsed else null
        }.getOrNull()
    }
}
