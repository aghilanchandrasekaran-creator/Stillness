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
                val settings = runCatching {
                    app.settingsRepository.settingsFlow.first()
                }.getOrNull()
                val focusEnabled = settings?.isMonitoringEnabled ?: true
                val strictKeepAlive = settings?.strictKeepAliveEnabled ?: true
                val webGuardEnabled = settings?.isWebGuardEnabled ?: false
                FocusMonitorService.syncStateFromBackground(appContext, focusEnabled, strictKeepAlive)
                if (webGuardEnabled && !WebGuardVpnService.isTunnelLoopAlive) {
                    WebGuardVpnService.syncState(appContext, true)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
