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
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

@Immutable
data class PermissionStatus(
    val usageStatsEnabled: Boolean = false,
    val overlayEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val batteryOptimizationIgnored: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    val jobSchedulerActive: Boolean = false,
    val deviceAdminActive: Boolean = false,
    val writeSecureSettingsGranted: Boolean = false
) {
    val allCoreGranted: Boolean
        get() = usageStatsEnabled && overlayEnabled && notificationsEnabled
}

object PermissionChecker {
    fun checkAll(context: Context): PermissionStatus {
        return PermissionStatus(
            usageStatsEnabled = isUsageStatsGranted(context),
            overlayEnabled = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false),
            notificationsEnabled = isNotificationsGranted(context),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(context),
            exactAlarmsAllowed = isExactAlarmsAllowed(context),
            jobSchedulerActive = runCatching {
                com.example.service.WatchdogScheduler.isJobScheduled(context)
            }.getOrDefault(false),
            deviceAdminActive = runCatching {
                DeviceAdminManager.isDeviceAdminActive(context)
            }.getOrDefault(false),
            writeSecureSettingsGranted = isWriteSecureSettingsGranted(context)
        )
    }

    fun isWriteSecureSettingsGranted(context: Context): Boolean {
        return runCatching {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_SECURE_SETTINGS
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun isUsageStatsGranted(context: Context): Boolean {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return@runCatching false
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
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    fun isNotificationsGranted(context: Context): Boolean {
        val systemEnabled = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
        if (!systemEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun isExactAlarmsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
    }
}
