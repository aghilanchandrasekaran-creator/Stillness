package com.example.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.example.StillnessApplication

class StillnessDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val app = context.applicationContext as? StillnessApplication
        val liveState = app?.coordinator?.liveState?.value
        val webLiveState = app?.webCoordinator?.webLiveState?.value
        val breakActive = liveState?.isOnBreak == true ||
            liveState?.isDailyOpenLimitLocked == true ||
            webLiveState?.isOnWebBreak == true

        return if (breakActive) {
            "A break is currently in progress. Stillness Device Admin only adds a confirmation step — you can still deactivate it here in Settings at any time. It cannot prevent force-stop or uninstall."
        } else {
            "Deactivating Stillness as a device administrator removes the extra confirmation step in Settings. It can be re-enabled anytime and does not prevent force-stop or uninstall."
        }
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
    }
}
