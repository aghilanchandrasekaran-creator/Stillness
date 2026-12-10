package com.example.service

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
        private const val POLL_INTERVAL_MS = 1000L

        fun syncState(context: Context, isMonitoringEnabled: Boolean) {
            val shouldRun = isMonitoringEnabled && PermissionChecker.isUsageStatsGranted(context)
            val intent = Intent(context, FocusMonitorService::class.java)
            if (shouldRun) {
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else {
                runCatching { context.stopService(intent) }
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollingJob: Job? = null

    private var usageStatsManager: UsageStatsManager? = null
    private var lastQueryTimestampMillis: Long = 0L
    private var lastReportedPackage: String? = null

    @Volatile
    private var isInteractive: Boolean = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val interactive = when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> false
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> true
                else -> return
            }
            isInteractive = interactive
            (application as StillnessApplication).coordinator.onScreenStateChanged(interactive)
            if (interactive) {
                serviceScope.launch { pollForegroundPackage() }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

        val app = application as StillnessApplication
        app.coordinator.attachService(this)

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isInteractive = powerManager?.isInteractive ?: true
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

        startForegroundCompat()
        startPollingLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        serviceScope.launch {
            val app = application as StillnessApplication
            val settings = runCatching { app.settingsRepository.settingsFlow.first() }.getOrNull()
            val canMonitor = PermissionChecker.isUsageStatsGranted(this@FocusMonitorService)
            if (!canMonitor || settings?.isMonitoringEnabled == false) {
                ServiceCompat.stopForeground(this@FocusMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            } else {
                pollForegroundPackage()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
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

    private fun startForegroundCompat() {
        val app = application as StillnessApplication
        val notification = app.notificationHelper.buildForegroundGuardNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.SERVICE_NOTIFICATION_ID,
                notification,
                fgsType
            )
        }
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = serviceScope.launch {
            while (isActive) {
                if (isInteractive) {
                    pollForegroundPackage()
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun pollForegroundPackage() {
        if (!PermissionChecker.isUsageStatsGranted(this)) return
        val usm = usageStatsManager ?: return

        val now = System.currentTimeMillis()
        val isInitialQuery = lastQueryTimestampMillis == 0L
        val windowStart = if (isInitialQuery) {
            now - 10 * 60_000L
        } else {
            (lastQueryTimestampMillis - 2_000L).coerceAtLeast(now - 60_000L)
        }

        var latestForegroundPkg = queryLatestForegroundPackage(usm, windowStart, now)
        if (latestForegroundPkg == null && isInitialQuery) {
            latestForegroundPkg = queryFallbackRecentPackage(usm, now)
        }
        lastQueryTimestampMillis = now

        if (latestForegroundPkg != null && latestForegroundPkg != lastReportedPackage) {
            lastReportedPackage = latestForegroundPkg
            (application as StillnessApplication).coordinator.onForegroundPackageChanged(latestForegroundPkg)
        }
    }

    private fun queryLatestForegroundPackage(
        usm: UsageStatsManager,
        startMillis: Long,
        endMillis: Long
    ): String? {
        return runCatching {
            val events = usm.queryEvents(startMillis, endMillis) ?: return@runCatching null
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTime = -1L

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (pkg == "com.android.systemui" || pkg == "android") continue

                @Suppress("DEPRECATION")
                val isForegroundEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }

                if (isForegroundEvent && event.timeStamp >= latestTime) {
                    latestTime = event.timeStamp
                    latestPkg = pkg
                }
            }
            latestPkg
        }.getOrNull()
    }

    private fun queryFallbackRecentPackage(usm: UsageStatsManager, now: Long): String? {
        return runCatching {
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60_000L, now)
            stats
                ?.filter { it.packageName != "com.android.systemui" && it.packageName != "android" }
                ?.maxByOrNull { it.lastTimeUsed }
                ?.packageName
        }.getOrNull()
    }
}
