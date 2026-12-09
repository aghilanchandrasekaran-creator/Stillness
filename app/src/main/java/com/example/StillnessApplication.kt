package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.WellnessSettingsRepository
import com.example.data.repository.WellnessRepository
import com.example.domain.SessionMonitorCoordinator
import com.example.service.BreakOverlayController
import com.example.service.NotificationHelper

class StillnessApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val settingsRepository: WellnessSettingsRepository by lazy { WellnessSettingsRepository(this) }
    val wellnessRepository: WellnessRepository by lazy {
        WellnessRepository(
            context = this,
            monitoredAppDao = database.monitoredAppDao(),
            breakHistoryDao = database.breakHistoryDao()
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

    override fun onCreate() {
        super.onCreate()
        // Touch coordinator on startup so break cooldowns survive restarts
        coordinator
    }
}
