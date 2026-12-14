package com.example.service

import android.app.job.JobParameters
import android.app.job.JobService
import com.example.StillnessApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Native Android JobService keeper that runs periodically (every 15 min or when idle)
 * via JobScheduler to ensure FocusMonitorService and WebGuardVpnService remain active
 * on aggressive OEM Android distributions.
 */
class WatchdogJobService : JobService() {

    private val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters?): Boolean {
        jobScope.launch {
            try {
                val app = application as? StillnessApplication ?: return@launch
                val settings = runCatching { app.settingsRepository.settingsFlow.first() }.getOrNull()
                val focusMonitoringEnabled = settings?.isMonitoringEnabled ?: true
                val webGuardEnabled = settings?.isWebGuardEnabled ?: false

                FocusMonitorService.syncStateFromBackground(applicationContext, focusMonitoringEnabled)
                if (webGuardEnabled && !WebGuardVpnService.isTunnelLoopAlive) {
                    WebGuardVpnService.syncState(applicationContext, true)
                }
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        jobScope.cancel()
        return true
    }
}
