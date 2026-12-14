package com.example.domain

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat

@Immutable
data class PermissionStatus(
    val usageStatsEnabled: Boolean = false,
    val overlayEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val batteryOptimizationIgnored: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    val jobSchedulerActive: Boolean = false,
    val deviceAdminActive: Boolean = false
) {
    val allCoreGranted: Boolean
        get() = usageStatsEnabled && overlayEnabled && notificationsEnabled
}

object PermissionChecker {
    fun checkAll(context: Context): PermissionStatus {
        return PermissionStatus(
            usageStatsEnabled = isUsageStatsGranted(context),
            overlayEnabled = Settings.canDrawOverlays(context),
            notificationsEnabled = isNotificationsGranted(context),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(context),
            exactAlarmsAllowed = isExactAlarmsAllowed(context),
            jobSchedulerActive = com.example.service.WatchdogScheduler.isJobScheduled(context),
            deviceAdminActive = DeviceAdminManager.isDeviceAdminActive(context)
        )
    }

    fun isUsageStatsGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isNotificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
    }

    fun isExactAlarmsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        if (isIgnoringBatteryOptimizations(context)) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
    }
}
