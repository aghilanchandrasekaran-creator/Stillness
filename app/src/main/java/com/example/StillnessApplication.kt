package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.data.local.AppDatabase
import com.example.data.preferences.WellnessSettingsRepository
import com.example.data.repository.WellnessRepository
import com.example.domain.LauncherIconManager
import com.example.domain.SessionMonitorCoordinator
import com.example.service.BreakOverlayController
import com.example.service.FocusMonitorService
import com.example.service.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class StillnessApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val settingsRepository: WellnessSettingsRepository by lazy { WellnessSettingsRepository(this) }
    val wellnessRepository: WellnessRepository by lazy {
        WellnessRepository(
            context = this,
            monitoredAppDao = database.monitoredAppDao(),
            breakHistoryDao = database.breakHistoryDao(),
            usageSessionDao = database.usageSessionDao()
        )
    }
    val notificationHelper: NotificationHelper by lazy { NotificationHelper(this) }
    val overlayController: BreakOverlayController by lazy { BreakOverlayController(this) }
    val coordinator: SessionMonitorCoordinator by lazy {
        SessionMonitorCoordinator(
            context = this,
            settingsRepository = settingsRepository,
            wellnessRepository = wellnessRepository,
            notificationHelper = notificationHelper,
            overlayController = overlayController
        )
    }

    private var startedActivityCount = 0
    private var isChangingConfigurations = false

    override fun onCreate() {
        super.onCreate()
        // Touch coordinator on startup so break cooldowns survive restarts
        coordinator

        appScope.launch {
            val enabled = runCatching {
                settingsRepository.settingsFlow.first().isMonitoringEnabled
            }.getOrDefault(true)
            FocusMonitorService.syncStateFromBackground(this@StillnessApplication, enabled)
        }

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            override fun onActivityStarted(activity: Activity) {
                isChangingConfigurations = false
                startedActivityCount += 1
            }

            override fun onActivityResumed(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) {
                isChangingConfigurations = activity.isChangingConfigurations
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                if (!isChangingConfigurations && startedActivityCount == 0) {
                    LauncherIconManager.applyPendingIconIfNeeded(applicationContext)
                }
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
