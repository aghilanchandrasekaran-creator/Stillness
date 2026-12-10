package com.example.domain

import androidx.compose.runtime.Immutable

@Immutable
data class DailyBucketPoint(
    val index: Int,
    val label: String,
    val rangeLabel: String,
    val minutes: Float,
    val sessionsCount: Int
)

@Immutable
data class WeeklyDayPoint(
    val dateKey: String,
    val dayLabel: String,
    val fullDateLabel: String,
    val minutes: Float,
    val blockedCount: Int
)

@Immutable
data class BlockedAppWeeklyAverage(
    val packageName: String,
    val appName: String,
    val weeklyTotalMinutes: Float,
    val dailyAverageMinutes: Float,
    val blockedCount: Int,
    val sessionCount: Int
)

@Immutable
data class AnalyticsSummary(
    val todayTotalMinutes: Float = 0f,
    val todayBuckets: List<DailyBucketPoint> = emptyList(),
    val weeklyTotalMinutes: Float = 0f,
    val weeklyDailyAverageMinutes: Float = 0f,
    val weeklyDays: List<WeeklyDayPoint> = emptyList(),
    val blockedAppAverages: List<BlockedAppWeeklyAverage> = emptyList(),
    val totalBlocksThisWeek: Int = 0,
    val usageStatsGranted: Boolean = false
)
