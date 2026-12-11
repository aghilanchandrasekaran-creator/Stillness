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
            "An eye-rest break is currently in progress! Stillness protects your focus by disallowing uninstallation until the break ends."
        } else {
            "Deactivating Stillness as a device administrator removes anti-uninstall protection during focus breaks."
        }
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
    }
}
