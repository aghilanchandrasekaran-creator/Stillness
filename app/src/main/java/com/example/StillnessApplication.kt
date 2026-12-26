package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.preferences.WellnessSettingsRepository
import com.example.data.repository.WellnessRepository
import com.example.domain.GrayscaleController
import com.example.domain.LauncherIconManager
import com.example.domain.SessionMonitorCoordinator
import com.example.domain.WebMonitorCoordinator
import com.example.service.BreakOverlayController
import com.example.service.FocusMonitorService
import com.example.service.NotificationHelper
import com.example.service.WebGuardVpnService
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

class StillnessApplication : Application() {

    private companion object {
        private const val TAG = "StillnessApplication"
        private const val STARTUP_SETTINGS_TIMEOUT_MS = 3_000L
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w(TAG, "Unhandled app-scope error: ${throwable.javaClass.simpleName}")
    }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val settingsRepository: WellnessSettingsRepository by lazy { WellnessSettingsRepository(this) }
    val wellnessRepository: WellnessRepository by lazy {
        WellnessRepository(
            context = this,
            monitoredAppDao = database.monitoredAppDao(),
            breakHistoryDao = database.breakHistoryDao(),
            usageSessionDao = database.usageSessionDao(),
            webRuleDao = database.webRuleDao()
        )
    }
    val notificationHelper: NotificationHelper by lazy { NotificationHelper(this) }
    val overlayController: BreakOverlayController by lazy { BreakOverlayController(this) }
    val grayscaleController: GrayscaleController by lazy {
        GrayscaleController.create(
            context = this,
            onRestoreBlockedWithoutPermission = {
                notificationHelper.sendGrayscaleRestoreWarningNotification()
            }
        )
    }
    val coordinator: SessionMonitorCoordinator by lazy {
        SessionMonitorCoordinator(
            context = this,
            settingsRepository = settingsRepository,
            wellnessRepository = wellnessRepository,
            notificationHelper = notificationHelper,
            overlayController = overlayController,
            grayscaleController = grayscaleController
        )
    }
    val webCoordinator: WebMonitorCoordinator by lazy {
        WebMonitorCoordinator(
            context = this,
            settingsRepository = settingsRepository,
            wellnessRepository = wellnessRepository,
            notificationHelper = notificationHelper,
            overlayController = overlayController,
            isBrowserForeground = { coordinator.isBrowserInForeground() },
            isExcludedSurfaceForeground = { coordinator.isExcludedSurfaceInForeground() }
        )
    }

    private val startedActivityCount = AtomicInteger(0)
    private var isChangingConfigurations = false

    override fun onCreate() {
        super.onCreate()
        // Recover display color cleanly if the OS killed Stillness while grayscale was active
        grayscaleController.restoreIfApplied()
        // Touch coordinators on startup so break cooldowns survive restarts
        coordinator
        webCoordinator

        // Multi-tier OEM background keeper: schedule persistent JobScheduler watchdog
        com.example.service.WatchdogScheduler.scheduleJob(this)

        appScope.launch {
            kotlinx.coroutines.delay(400L)
            val saved = runCatching {
                withTimeoutOrNull(STARTUP_SETTINGS_TIMEOUT_MS) {
                    settingsRepository.settingsFlow.first()
                }
            }.onFailure { error ->
                Log.w(TAG, "Failed to read startup settings: ${error.javaClass.simpleName}")
            }.getOrNull()
            val monitoring = saved?.isMonitoringEnabled == true
            runCatching {
                if (startedActivityCount.get() > 0) {
                    FocusMonitorService.syncState(this@StillnessApplication, monitoring)
                } else {
                    FocusMonitorService.syncStateFromBackground(this@StillnessApplication, monitoring)
                }
            }.onFailure { error ->
                Log.w(TAG, "Startup focus service sync failed: ${error.javaClass.simpleName}")
            }
            if (saved?.isWebGuardEnabled == true) {
                runCatching {
                    WebGuardVpnService.syncState(this@StillnessApplication, true)
                }.onFailure { error ->
                    Log.w(TAG, "Startup VPN sync failed: ${error.javaClass.simpleName}")
                }
            }
        }

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            override fun onActivityStarted(activity: Activity) {
                isChangingConfigurations = false
                startedActivityCount.incrementAndGet()
            }

            override fun onActivityResumed(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) {
                isChangingConfigurations = activity.isChangingConfigurations
                val remaining = startedActivityCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
                if (!isChangingConfigurations && remaining == 0) {
                    LauncherIconManager.applyPendingIconIfNeeded(applicationContext)
                }
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
