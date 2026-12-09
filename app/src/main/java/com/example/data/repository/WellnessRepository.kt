package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.local.BreakHistoryDao
import com.example.data.local.BreakHistoryEntity
import com.example.data.local.MonitoredAppDao
import com.example.data.local.MonitoredAppEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.Calendar

class WellnessRepository(
    private val context: Context,
    private val monitoredAppDao: MonitoredAppDao,
    private val breakHistoryDao: BreakHistoryDao
) {
    fun observeAllMonitoredApps(): Flow<List<MonitoredAppEntity>> =
        monitoredAppDao.observeAllApps()

    fun observeEnabledApps(): Flow<List<MonitoredAppEntity>> =
        monitoredAppDao.observeEnabledApps()

    fun observeRecentBreaks(limit: Int = 30): Flow<List<BreakHistoryEntity>> =
        breakHistoryDao.observeRecentBreaks(limit)

    fun observeTodayBreaks(): Flow<List<BreakHistoryEntity>> {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return breakHistoryDao.observeBreaksSince(calendar.timeInMillis)
    }

    suspend fun setAppMonitored(packageName: String, appName: String, enabled: Boolean) {
        if (enabled) {
            monitoredAppDao.upsertApp(
                MonitoredAppEntity(
                    packageName = packageName,
                    appName = appName,
                    isEnabled = true
                )
            )
        } else {
            monitoredAppDao.deleteByPackage(packageName)
        }
    }

    suspend fun clearAllMonitoredApps() {
        monitoredAppDao.clearAll()
    }

    suspend fun recordBreak(
        packageName: String,
        appName: String,
        usageDurationSeconds: Int,
        breakDurationSeconds: Int
    ) {
        breakHistoryDao.insertBreak(
            BreakHistoryEntity(
                packageName = packageName,
                appName = appName,
                usageDurationSeconds = usageDurationSeconds,
                breakDurationSeconds = breakDurationSeconds
            )
        )
    }

    suspend fun clearBreakHistory() {
        breakHistoryDao.clearHistory()
    }

    suspend fun loadLaunchableApps(enabledPackages: Set<String>): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }

            resolveInfos
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                    val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                    InstalledAppInfo(
                        packageName = pkg,
                        appName = label,
                        icon = icon,
                        isMonitored = enabledPackages.contains(pkg)
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }
        }
}
