package com.example.domain

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.service.StillnessDeviceAdminReceiver

object DeviceAdminManager {

    fun getAdminComponent(context: Context): ComponentName {
        return ComponentName(context, StillnessDeviceAdminReceiver::class.java)
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return runCatching { dpm.isAdminActive(getAdminComponent(context)) }.getOrDefault(false)
    }

    fun createAddAdminIntent(context: Context): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, getAdminComponent(context))
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Stillness uses Device Administrator protection to prevent impulse uninstallation or force-stopping during scheduled eye-rest break times. In emergencies, biometric or PIN authentication unlocks the app."
            )
        }
    }

    fun removeDeviceAdmin(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return runCatching {
            dpm.removeActiveAdmin(getAdminComponent(context))
            true
        }.getOrDefault(false)
    }
}
