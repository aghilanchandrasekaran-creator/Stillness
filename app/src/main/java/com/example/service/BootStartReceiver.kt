package com.example.service

import android.app.AlarmManager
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
 * Restarts FocusMonitorService automatically after device boot, user unlock, app update,
 * or exact-alarm permission changes whenever Focus Guard is enabled and Usage Access is granted.
 */
class BootStartReceiver : BroadcastReceiver() {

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
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val app = appContext as? StillnessApplication ?: return@launch
                val settings = runCatching {
                    app.settingsRepository.settingsFlow.first()
                }.getOrNull()
                val enabled = settings?.isMonitoringEnabled ?: true
                val strictKeepAlive = settings?.strictKeepAliveEnabled ?: true
                val webGuardEnabled = settings?.isWebGuardEnabled ?: false
                WatchdogScheduler.scheduleJob(appContext)
                FocusMonitorService.syncStateFromBackground(appContext, enabled, strictKeepAlive)
                if (webGuardEnabled && !WebGuardVpnService.isTunnelLoopAlive) {
                    WebGuardVpnService.syncState(appContext, true)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
