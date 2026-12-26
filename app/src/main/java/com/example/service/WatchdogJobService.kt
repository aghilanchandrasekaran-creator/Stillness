package com.example.service

import android.app.job.JobParameters
import android.app.job.JobService
import android.util.Log
import com.example.StillnessApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Native Android JobService keeper that runs periodically (every 15 min or when idle)
 * via JobScheduler to ensure FocusMonitorService and WebGuardVpnService remain active
 * on aggressive OEM Android distributions.
 */
class WatchdogJobService : JobService() {

    private companion object {
        private const val TAG = "WatchdogJobService"
        private const val SETTINGS_TIMEOUT_MS = 3_000L
    }

    private val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters?): Boolean {
        jobScope.launch {
            try {
                val app = application as? StillnessApplication ?: return@launch
                val settings = runCatching {
                    withTimeoutOrNull(SETTINGS_TIMEOUT_MS) {
                        app.settingsRepository.settingsFlow.first()
                    }
                }.getOrNull()
                val focusMonitoringEnabled = settings?.isMonitoringEnabled == true
                val webGuardEnabled = settings?.isWebGuardEnabled == true

                runCatching {
                    FocusMonitorService.syncStateFromBackground(applicationContext, focusMonitoringEnabled)
                }.onFailure { error ->
                    Log.w(TAG, "Scheduled focus sync failed: ${error.javaClass.simpleName}")
                }
                if (webGuardEnabled && !WebGuardVpnService.isTunnelLoopAlive) {
                    runCatching {
                        WebGuardVpnService.syncState(applicationContext, true)
                    }.onFailure { error ->
                        Log.w(TAG, "Scheduled VPN sync failed: ${error.javaClass.simpleName}")
                    }
                }
            } finally {
                runCatching { jobFinished(params, false) }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        jobScope.coroutineContext.cancelChildren()
        return true
    }
}
