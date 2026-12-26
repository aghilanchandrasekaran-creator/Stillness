package com.example.service

import android.app.AlarmManager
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
 * Restarts FocusMonitorService automatically after device boot, user unlock, app update,
 * or exact-alarm permission changes whenever Focus Guard is enabled and Usage Access is granted.
 */
class BootStartReceiver : BroadcastReceiver() {

    private companion object {
        private const val TAG = "BootStartReceiver"
        private const val SETTINGS_TIMEOUT_MS = 3_000L
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_USER_UNLOCKED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ) {
            return
        }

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
                val enabled = settings?.isMonitoringEnabled == true
                val strictKeepAlive = settings?.strictKeepAliveEnabled == true
                val webGuardEnabled = settings?.isWebGuardEnabled == true
                runCatching { WatchdogScheduler.scheduleJob(appContext) }
                    .onFailure { error ->
                        Log.w(TAG, "Watchdog schedule on boot failed: ${error.javaClass.simpleName}")
                    }
                runCatching { FocusMonitorService.syncStateFromBackground(appContext, enabled, strictKeepAlive) }
                    .onFailure { error ->
                        Log.w(TAG, "Focus service boot recovery failed: ${error.javaClass.simpleName}")
                    }
                if (webGuardEnabled && !WebGuardVpnService.isTunnelLoopAlive) {
                    runCatching { WebGuardVpnService.syncState(appContext, true) }
                        .onFailure { error ->
                            Log.w(TAG, "VPN boot recovery failed: ${error.javaClass.simpleName}")
                        }
                }
            } finally {
                runCatching { pendingResult.finish() }
                receiverScope.cancel()
            }
        }
    }
}
