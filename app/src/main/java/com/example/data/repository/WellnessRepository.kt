package com.example.data.repository

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.ConcurrentHashMap
import com.example.data.local.BreakHistoryDao
import com.example.data.local.BreakHistoryEntity
import com.example.data.local.MonitoredAppDao
import com.example.data.local.MonitoredAppEntity
import com.example.data.local.UsageSessionDao
import com.example.data.local.UsageSessionEntity
import com.example.data.local.WebBlockMode
import com.example.data.local.WebRuleDao
import com.example.data.local.WebRuleEntity
import com.example.domain.AnalyticsSummary
import com.example.domain.BlockedAppWeeklyAverage
import com.example.domain.DailyBucketPoint
import com.example.domain.LiveMonitorState
import com.example.domain.ParsedWebRule
import com.example.domain.WeeklyDayPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class WellnessRepository(
    private val context: Context,
    private val monitoredAppDao: MonitoredAppDao,
    private val breakHistoryDao: BreakHistoryDao,
    private val usageSessionDao: UsageSessionDao,
    private val webRuleDao: WebRuleDao
) {
    private val appIconCache = ConcurrentHashMap<String, ImageBitmap>()

    fun todayDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    fun effectiveDailyOpenCount(app: MonitoredAppEntity): Int {
        return if (app.lastOpenCountDate == todayDateString()) app.dailyOpenCount else 0
    }

    fun observeAllMonitoredApps(): Flow<List<MonitoredAppEntity>> =
        monitoredAppDao.observeAllApps()

    fun observeEnabledApps(): Flow<List<MonitoredAppEntity>> =
        monitoredAppDao.observeEnabledApps()

    fun observeRecentBreaks(limit: Int = 30): Flow<List<BreakHistoryEntity>> =
        breakHistoryDao.observeRecentBreaks(limit)

    fun observeTodayBreaks(): Flow<List<BreakHistoryEntity>> {
        return breakHistoryDao.observeBreaksSince(startOfDayMillis(0))
    }

    fun observeBreaksLast7Days(): Flow<List<BreakHistoryEntity>> {
        return breakHistoryDao.observeBreaksSince(startOfDayMillis(-6))
    }

    fun observeSessionsLast7Days(): Flow<List<UsageSessionEntity>> {
        return usageSessionDao.observeSessionsSince(startOfDayMillis(-6))
    }

    suspend fun setAppMonitored(packageName: String, appName: String, enabled: Boolean) {
        if (enabled) {
            val existing = monitoredAppDao.getAppByPackage(packageName)
            val today = todayDateString()
            val preservedCount = if (existing != null && existing.lastOpenCountDate == today) {
                existing.dailyOpenCount
            } else {
                0
            }
            monitoredAppDao.upsertApp(
                MonitoredAppEntity(
                    packageName = packageName,
                    appName = appName,
                    isEnabled = true,
                    dailyOpenCount = preservedCount,
                    lastOpenCountDate = today
                )
            )
        } else {
            monitoredAppDao.deleteByPackage(packageName)
        }
    }

    suspend fun incrementDailyOpenCount(packageName: String): Int {
        return monitoredAppDao.incrementDailyOpenCountAtomic(packageName, todayDateString())
    }

    suspend fun resetDailyOpenCounts() {
        monitoredAppDao.resetAllOpenCounts(todayDateString())
    }

    suspend fun clearAllMonitoredApps() {
        monitoredAppDao.clearAll()
    }

    fun observeAllWebRules(): Flow<List<WebRuleEntity>> =
        webRuleDao.observeAllRules()

    fun observeEnabledWebRules(): Flow<List<WebRuleEntity>> =
        webRuleDao.observeEnabledRules()

    fun effectiveWebAttemptsToday(rule: WebRuleEntity): Int {
        return if (rule.lastAttemptDate == todayDateString()) rule.blockedAttemptsToday else 0
    }

    suspend fun addOrUpdateWebRule(parsed: ParsedWebRule, mode: WebBlockMode) {
        val today = todayDateString()
        val existing = webRuleDao.getByDomain(parsed.domain)
        val preservedAttempts = if (existing != null && existing.lastAttemptDate == today) {
            existing.blockedAttemptsToday
        } else {
            0
        }
        webRuleDao.upsertRule(
            WebRuleEntity(
                domain = parsed.domain,
                displayUrl = parsed.displayUrl,
                pathFilter = parsed.pathFilter,
                label = parsed.label,
                blockMode = mode.name,
                isEnabled = true,
                blockedAttemptsToday = preservedAttempts,
                lastAttemptDate = today,
                createdAtTimestamp = existing?.createdAtTimestamp ?: System.currentTimeMillis()
            )
        )
    }

    suspend fun setWebRuleEnabled(domain: String, enabled: Boolean) {
        webRuleDao.setRuleEnabled(domain, enabled)
    }

    suspend fun setWebRuleMode(domain: String, mode: WebBlockMode) {
        webRuleDao.setRuleMode(domain, mode.name)
    }

    suspend fun deleteWebRule(domain: String) {
        webRuleDao.deleteByDomain(domain)
    }

    suspend fun incrementWebAttempt(domain: String): Int {
        return webRuleDao.incrementWebAttemptAtomic(domain, todayDateString())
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

    suspend fun recordUsageSession(
        packageName: String,
        appName: String,
        durationSeconds: Int,
        wasBlocked: Boolean,
        endedAtTimestamp: Long = System.currentTimeMillis()
    ) {
        if (durationSeconds < 5) return
        val cal = Calendar.getInstance().apply { timeInMillis = endedAtTimestamp }
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(endedAtTimestamp))
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        usageSessionDao.insertSession(
            UsageSessionEntity(
                packageName = packageName,
                appName = appName,
                durationSeconds = durationSeconds,
                wasBlocked = wasBlocked,
                endedAtTimestamp = endedAtTimestamp,
                dateKey = dateKey,
                hourOfDay = hour
            )
        )
    }

    suspend fun clearBreakHistory() {
        breakHistoryDao.clearHistory()
    }

    suspend fun clearAllUsageAndBreakHistory() {
        usageSessionDao.clearAll()
        breakHistoryDao.clearHistory()
    }

    suspend fun buildAnalyticsSummary(
        monitoredApps: List<MonitoredAppEntity>,
        sessionsLast7Days: List<UsageSessionEntity>,
        breaksLast7Days: List<BreakHistoryEntity>,
        liveState: LiveMonitorState,
        usageStatsGranted: Boolean
    ): AnalyticsSummary = withContext(Dispatchers.IO) {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayShortFormat = SimpleDateFormat("EEE", Locale.getDefault())
        val fullDateFormat = SimpleDateFormat("MMM d", Locale.getDefault())

        val dayKeys = (-6..0).map { offset ->
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            Triple(
                dateFormat.format(cal.time),
                dayShortFormat.format(cal.time).take(3),
                fullDateFormat.format(cal.time)
            )
        }
        val todayKey = dayKeys.last().first
        val monitoredMap = monitoredApps.associateBy { it.packageName }
        val monitoredPackages = monitoredMap.keys

        // Combine local Room sessions + legacy break entries without double-counting
        val roomSecondsByDayAndPkg = mutableMapOf<Pair<String, String>, Int>()
        val roomTodayBucketSeconds = IntArray(8)
        val roomTodayBucketSessions = IntArray(8)
        val blocksByDay = mutableMapOf<String, Int>()
        val blocksByPkg = mutableMapOf<String, Int>()
        val sessionsByPkg = mutableMapOf<String, Int>()

        sessionsLast7Days.forEach { session ->
            val key = session.dateKey to session.packageName
            roomSecondsByDayAndPkg[key] = (roomSecondsByDayAndPkg[key] ?: 0) + session.durationSeconds
            sessionsByPkg[session.packageName] = (sessionsByPkg[session.packageName] ?: 0) + 1
            if (session.dateKey == todayKey) {
                val bucketIdx = (session.hourOfDay / 3).coerceIn(0, 7)
                roomTodayBucketSeconds[bucketIdx] += session.durationSeconds
                roomTodayBucketSessions[bucketIdx] += 1
            }
        }

        breaksLast7Days.forEach { brk ->
            val bDate = dateFormat.format(Date(brk.triggeredAtTimestamp))
            blocksByDay[bDate] = (blocksByDay[bDate] ?: 0) + 1
            blocksByPkg[brk.packageName] = (blocksByPkg[brk.packageName] ?: 0) + 1

            val hasMatchingSession = sessionsLast7Days.any {
                it.packageName == brk.packageName &&
                    it.wasBlocked &&
                    abs(it.endedAtTimestamp - brk.triggeredAtTimestamp) < 5_000L
            }
            if (!hasMatchingSession) {
                val key = bDate to brk.packageName
                roomSecondsByDayAndPkg[key] = (roomSecondsByDayAndPkg[key] ?: 0) + brk.usageDurationSeconds
                sessionsByPkg[brk.packageName] = (sessionsByPkg[brk.packageName] ?: 0) + 1
                if (bDate == todayKey) {
                    val cal = Calendar.getInstance().apply { timeInMillis = brk.triggeredAtTimestamp }
                    val bucketIdx = (cal.get(Calendar.HOUR_OF_DAY) / 3).coerceIn(0, 7)
                    roomTodayBucketSeconds[bucketIdx] += brk.usageDurationSeconds
                    roomTodayBucketSessions[bucketIdx] += 1
                }
            }
        }

        // Include live in-progress session seconds
        val activePkg = liveState.activePackageName
        if (activePkg != null && liveState.elapsedSeconds > 0) {
            val key = todayKey to activePkg
            roomSecondsByDayAndPkg[key] = (roomSecondsByDayAndPkg[key] ?: 0) + liveState.elapsedSeconds
            val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val bucketIdx = (currentHour / 3).coerceIn(0, 7)
            roomTodayBucketSeconds[bucketIdx] += liveState.elapsedSeconds
        }

        // Enrich with OS UsageStatsManager if granted and monitored packages exist
        val osSecondsByDayAndPkg = mutableMapOf<Pair<String, String>, Int>()
        val osTodayBucketSeconds = IntArray(8)
        if (usageStatsGranted && monitoredPackages.isNotEmpty()) {
            queryOsDailyAndTodayBuckets(
                monitoredPackages = monitoredPackages,
                dateFormat = dateFormat,
                osSecondsByDayAndPkg = osSecondsByDayAndPkg,
                osTodayBucketSeconds = osTodayBucketSeconds
            )
        }

        val mergedDaySeconds = mutableMapOf<String, Int>()
        val mergedPkgSeconds = mutableMapOf<String, Int>()

        val allKeys = (roomSecondsByDayAndPkg.keys + osSecondsByDayAndPkg.keys).toSet()
        allKeys.forEach { key ->
            val (dKey, pkg) = key
            if (!monitoredPackages.contains(pkg) && !roomSecondsByDayAndPkg.containsKey(key)) {
                return@forEach
            }
            val bestSeconds = maxOf(
                roomSecondsByDayAndPkg[key] ?: 0,
                osSecondsByDayAndPkg[key] ?: 0
            )
            mergedDaySeconds[dKey] = (mergedDaySeconds[dKey] ?: 0) + bestSeconds
            mergedPkgSeconds[pkg] = (mergedPkgSeconds[pkg] ?: 0) + bestSeconds
        }

        val bucketLabels = listOf("12a", "3a", "6a", "9a", "12p", "3p", "6p", "9p")
        val bucketRanges = listOf(
            "12 AM – 3 AM",
            "3 AM – 6 AM",
            "6 AM – 9 AM",
            "9 AM – 12 PM",
            "12 PM – 3 PM",
            "3 PM – 6 PM",
            "6 PM – 9 PM",
            "9 PM – 12 AM"
        )
        val todayBuckets = (0..7).map { idx ->
            val bestSec = maxOf(roomTodayBucketSeconds[idx], osTodayBucketSeconds[idx])
            DailyBucketPoint(
                index = idx,
                label = bucketLabels[idx],
                rangeLabel = bucketRanges[idx],
                minutes = bestSec / 60f,
                sessionsCount = roomTodayBucketSessions[idx]
            )
        }

        val weeklyDays = dayKeys.map { (dKey, shortLabel, fullDate) ->
            WeeklyDayPoint(
                dateKey = dKey,
                dayLabel = shortLabel,
                fullDateLabel = fullDate,
                minutes = (mergedDaySeconds[dKey] ?: 0) / 60f,
                blockedCount = blocksByDay[dKey] ?: 0
            )
        }

        val weeklyTotalMinutes = weeklyDays.sumOf { it.minutes.toDouble() }.toFloat()
        val todayTotalMinutes = (mergedDaySeconds[todayKey] ?: 0) / 60f

        val appNamesFromHistory = (sessionsLast7Days.associate { it.packageName to it.appName } +
            breaksLast7Days.associate { it.packageName to it.appName })
        val allReportPackages = (monitoredPackages + mergedPkgSeconds.keys).distinct()

        val blockedAppAverages = allReportPackages.map { pkg ->
            val totalMin = (mergedPkgSeconds[pkg] ?: 0) / 60f
            val name = monitoredMap[pkg]?.appName ?: appNamesFromHistory[pkg] ?: pkg
            BlockedAppWeeklyAverage(
                packageName = pkg,
                appName = name,
                weeklyTotalMinutes = totalMin,
                dailyAverageMinutes = totalMin / 7f,
                blockedCount = blocksByPkg[pkg] ?: 0,
                sessionCount = sessionsByPkg[pkg] ?: 0
            )
        }.sortedByDescending { it.weeklyTotalMinutes }

        AnalyticsSummary(
            todayTotalMinutes = todayTotalMinutes,
            todayBuckets = todayBuckets,
            weeklyTotalMinutes = weeklyTotalMinutes,
            weeklyDailyAverageMinutes = weeklyTotalMinutes / 7f,
            weeklyDays = weeklyDays,
            blockedAppAverages = blockedAppAverages,
            totalBlocksThisWeek = breaksLast7Days.size,
            usageStatsGranted = usageStatsGranted
        )
    }

    private fun queryOsDailyAndTodayBuckets(
        monitoredPackages: Set<String>,
        dateFormat: SimpleDateFormat,
        osSecondsByDayAndPkg: MutableMap<Pair<String, String>, Int>,
        osTodayBucketSeconds: IntArray
    ) {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val now = System.currentTimeMillis()
        val weekStart = startOfDayMillis(-6)

        runCatching {
            val dailyStats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, weekStart, now)
            dailyStats?.forEach { stat ->
                if (monitoredPackages.contains(stat.packageName) && stat.totalTimeInForeground > 0L) {
                    val midStamp = (stat.firstTimeStamp + stat.lastTimeStamp) / 2L
                    val dKey = dateFormat.format(Date(midStamp))
                    val key = dKey to stat.packageName
                    val sec = (stat.totalTimeInForeground / 1000L).toInt()
                    osSecondsByDayAndPkg[key] = maxOf(osSecondsByDayAndPkg[key] ?: 0, sec)
                }
            }
        }

        runCatching {
            val todayStart = startOfDayMillis(0)
            val events = usm.queryEvents(todayStart, now)
            val event = UsageEvents.Event()
            val activeStarts = mutableMapOf<Pair<String, String>, Long>()
            val intervalsByPkg = mutableMapOf<String, MutableList<Pair<Long, Long>>>()

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (!monitoredPackages.contains(pkg)) continue
                val key = pkg to (event.className ?: "")

                @Suppress("DEPRECATION")
                val isForeground = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                @Suppress("DEPRECATION")
                val isBackground = event.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                    event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND

                if (isForeground) {
                    activeStarts.putIfAbsent(key, event.timeStamp)
                } else if (isBackground) {
                    val start = activeStarts.remove(key) ?: continue
                    if (event.timeStamp > start) {
                        intervalsByPkg.getOrPut(pkg) { mutableListOf() }.add(start to event.timeStamp)
                    }
                }
            }

            // Merge overlapping activity intervals per package to prevent double counting
            intervalsByPkg.values.forEach { intervals ->
                if (intervals.isEmpty()) return@forEach
                val sorted = intervals.sortedBy { it.first }
                var curStart = sorted[0].first
                var curEnd = sorted[0].second
                for (i in 1 until sorted.size) {
                    val (s, e) = sorted[i]
                    if (s <= curEnd) {
                        if (e > curEnd) curEnd = e
                    } else {
                        addIntervalToBuckets(curStart, curEnd, osTodayBucketSeconds)
                        curStart = s
                        curEnd = e
                    }
                }
                addIntervalToBuckets(curStart, curEnd, osTodayBucketSeconds)
            }
        }
    }

    private fun addIntervalToBuckets(startMs: Long, endMs: Long, buckets: IntArray) {
        val durSec = ((endMs - startMs) / 1000L).toInt().coerceAtLeast(0)
        if (durSec <= 0) return
        val cal = Calendar.getInstance().apply { timeInMillis = endMs }
        val bucketIdx = (cal.get(Calendar.HOUR_OF_DAY) / 3).coerceIn(0, 7)
        buckets[bucketIdx] += durSec
    }

    private fun startOfDayMillis(dayOffset: Int): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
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
                    val cachedIcon = appIconCache[pkg] ?: run {
                        val decoded = runCatching {
                            info.loadIcon(pm)?.toBitmap(width = 84, height = 84)?.asImageBitmap()
                        }.getOrNull()
                        if (decoded != null) {
                            appIconCache[pkg] = decoded
                        }
                        decoded
                    }
                    InstalledAppInfo(
                        packageName = pkg,
                        appName = label,
                        iconBitmap = cachedIcon,
                        isMonitored = enabledPackages.contains(pkg)
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }
        }
}
