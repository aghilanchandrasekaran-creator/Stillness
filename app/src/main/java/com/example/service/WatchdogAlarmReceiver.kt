package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.StillnessApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Periodic & task-removal watchdog receiver that verifies FocusMonitorService is alive
 * and restarts it if the OS reclaimed the service in the background.
 */
class WatchdogAlarmReceiver : BroadcastReceiver() {

    private companion object {
        private const val TAG = "WatchdogAlarmReceiver"
        private const val SETTINGS_TIMEOUT_MS = 3_000L
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        receiverScope.launch {
            try {
                val app = appContext as? StillnessApplication ?: return@launch
                val settings = runCatching {
                    withTimeoutOrNull(SETTINGS_TIMEOUT_MS) {
                        app.settingsRepository.settingsFlow.first()
                    }
                }.getOrNull()
                val focusEnabled = settings?.isMonitoringEnabled == true
                val strictKeepAlive = settings?.strictKeepAliveEnabled == true
                val webGuardEnabled = settings?.isWebGuardEnabled == true
                runCatching {
                    FocusMonitorService.syncStateFromBackground(appContext, focusEnabled, strictKeepAlive)
                }.onFailure { error ->
                    Log.w(TAG, "Focus watchdog sync failed: ${error.javaClass.simpleName}")
                }
                if (webGuardEnabled && !WebGuardVpnService.isTunnelLoopAlive) {
                    runCatching {
                        WebGuardVpnService.syncState(appContext, true)
                    }.onFailure { error ->
                        Log.w(TAG, "VPN watchdog sync failed: ${error.javaClass.simpleName}")
                    }
                }
            } finally {
                runCatching { pendingResult.finish() }
                receiverScope.cancel()
            }
        }
    }
}
