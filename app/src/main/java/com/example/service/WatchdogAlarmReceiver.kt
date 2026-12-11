package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.StillnessApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Periodic & task-removal watchdog receiver that verifies FocusMonitorService is alive
 * and restarts it if the OS reclaimed the service in the background.
 */
class WatchdogAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val app = appContext as? StillnessApplication ?: return@launch
                val enabled = runCatching {
                    app.settingsRepository.settingsFlow.first().isMonitoringEnabled
                }.getOrDefault(true)
                FocusMonitorService.syncStateFromBackground(appContext, enabled)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
