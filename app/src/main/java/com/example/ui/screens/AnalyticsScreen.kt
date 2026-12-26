package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AnalyticsSummary
import com.example.domain.BlockedAppWeeklyAverage
import com.example.domain.DailyBucketPoint
import com.example.domain.WeeklyDayPoint
import com.example.ui.components.SettingsStyleCollapsingScaffold
import com.example.ui.theme.StillnessThemeTokens
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    summary: AnalyticsSummary,
    sessionLimitMinutes: Int,
    onOpenUsageSettings: () -> Unit,
    onNavigateToApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    val listState = rememberLazyListState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background),
        contentAlignment = Alignment.TopCenter
    ) {
        SettingsStyleCollapsingScaffold(
            title = "Analytics",
            subtitle = "Daily rhythm and 7-day trends across apps you guard.",
            listState = listState,
            horizontalPadding = 20.dp,
            verticalSpacing = 16.dp,
            bottomPadding = 24.dp,
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
                item(key = "analytics_usage_prompt", contentType = "usage_prompt") {
                    AnimatedVisibility(visible = !summary.usageStatsGranted) {
                        UsageAccessPromptCard(onEnableClick = onOpenUsageSettings)
                    }
                }

                item(key = "analytics_overview_metrics", contentType = "overview_metrics") {
                    OverviewMetricsRow(summary = summary)
                }

                item(key = "analytics_daily_chart", contentType = "daily_chart") {
                    DailyUsageChartCard(
                        buckets = summary.todayBuckets,
                        todayTotalMinutes = summary.todayTotalMinutes,
                        sessionLimitMinutes = sessionLimitMinutes
                    )
                }

                item(key = "analytics_weekly_chart", contentType = "weekly_chart") {
                    WeeklyUsageBreakdownCard(
                        weeklyDays = summary.weeklyDays,
                        weeklyDailyAverageMinutes = summary.weeklyDailyAverageMinutes,
                        weeklyTotalMinutes = summary.weeklyTotalMinutes
                    )
                }

                item(key = "analytics_blocked_averages", contentType = "blocked_averages") {
                    BlockedAppsWeeklyAverageCard(
                        apps = summary.blockedAppAverages,
                        overallWeeklyDailyAverageMinutes = summary.weeklyDailyAverageMinutes,
                        onNavigateToApps = onNavigateToApps
                    )
                }

                item(key = "analytics_bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
        }
    }
}

@Composable
private fun UsageAccessPromptCard(onEnableClick: () -> Unit) {
    val tokens = StillnessThemeTokens.colors
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surfaceElevated),
        border = BorderStroke(1.dp, tokens.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = tokens.alertContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.QueryStats,
                        contentDescription = null,
                        tint = tokens.alert,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Include 7-day OS screen time",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Grant Usage Access to merge system app history with Stillness break logs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
            }
            OutlinedButton(
                onClick = onEnableClick,
                border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.primaryBright),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("analytics_enable_usage_button")
            ) {
                Text(
                    text = "Enable",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun OverviewMetricsRow(summary: AnalyticsSummary) {
    val tokens = StillnessThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OverviewStatTile(
            label = "Weekly Avg",
            value = formatMinutesCompact(summary.weeklyDailyAverageMinutes),
            caption = "per day",
            accentColor = tokens.primaryBright,
            modifier = Modifier
                .weight(1f)
                .testTag("metric_weekly_avg")
        )
        OverviewStatTile(
            label = "Today",
            value = formatMinutesCompact(summary.todayTotalMinutes),
            caption = "monitored",
            accentColor = tokens.textPrimary,
            modifier = Modifier
                .weight(1f)
                .testTag("metric_today_total")
        )
        OverviewStatTile(
            label = "Breaks",
            value = "${summary.totalBlocksThisWeek}",
            caption = "7-day locks",
            accentColor = if (summary.totalBlocksThisWeek > 0) tokens.alert else tokens.textSecondary,
            modifier = Modifier
                .weight(1f)
                .testTag("metric_weekly_breaks")
        )
    }
}

@Composable
private fun OverviewStatTile(
    label: String,
    value: String,
    caption: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MaterialTheme.typography.displayMedium.fontFamily
                ),
                color = accentColor,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textDim,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun DailyUsageChartCard(
    buckets: List<DailyBucketPoint>,
    todayTotalMinutes: Float,
    sessionLimitMinutes: Int
) {
    val tokens = StillnessThemeTokens.colors
    val defaultIndex = remember(buckets) {
        val peak = buckets.maxByOrNull { it.minutes }
        if (peak != null && peak.minutes > 0f) {
            peak.index
        } else {
            (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 3).coerceIn(0, 7)
        }
    }
    var selectedIndex by remember(buckets.size) { mutableIntStateOf(defaultIndex) }
    val selectedBucket = buckets.getOrNull(selectedIndex)

    val maxBucketMinutes = buckets.maxOfOrNull { it.minutes } ?: 0f
    val chartMaxMinutes = remember(maxBucketMinutes, sessionLimitMinutes) {
        val baseline = max(maxBucketMinutes, sessionLimitMinutes.toFloat())
        niceAxisMax(max(baseline, 15f))
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_usage_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Daily Usage",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Today in 3-hour windows",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.primaryContainer
                ) {
                    Text(
                        text = formatMinutesCompact(todayTotalMinutes),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.primaryBright,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (selectedBucket != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.surfaceElevated,
                    border = BorderStroke(1.dp, tokens.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedBucket.rangeLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        val sessionSuffix = if (selectedBucket.sessionsCount > 0) {
                            " · ${selectedBucket.sessionsCount} sess"
                        } else {
                            ""
                        }
                        Text(
                            text = "${formatMinutesCompact(selectedBucket.minutes)}$sessionSuffix",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedBucket.minutes >= sessionLimitMinutes) tokens.alert else tokens.primaryBright,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            DailyBucketsBarChart(
                buckets = buckets,
                selectedIndex = selectedIndex,
                chartMaxMinutes = chartMaxMinutes,
                sessionLimitMinutes = sessionLimitMinutes,
                onSelectBucket = { selectedIndex = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartLegendDot(color = tokens.primary, label = "Usage time")
                ChartLegendDash(color = tokens.alert, label = "Limit (${sessionLimitMinutes}m)")
            }
        }
    }
}

@Composable
private fun DailyBucketsBarChart(
    buckets: List<DailyBucketPoint>,
    selectedIndex: Int,
    chartMaxMinutes: Float,
    sessionLimitMinutes: Int,
    onSelectBucket: (Int) -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val animatedRatios = buckets.map { point ->
        val target = (point.minutes / chartMaxMinutes).coerceIn(0f, 1f)
        val anim by animateFloatAsState(
            targetValue = target,
            animationSpec = tween(durationMillis = 450),
            label = "daily_bar_${point.index}"
        )
        anim
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier
                    .width(36.dp)
                    .fillMaxHeight()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${chartMaxMinutes.roundToInt()}m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = tokens.textDim,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "${(chartMaxMinutes / 2f).roundToInt()}m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = tokens.textDim,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "0m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = tokens.textDim,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridSteps = 2
                    for (step in 0..gridSteps) {
                        val y = size.height * (step.toFloat() / gridSteps.toFloat())
                        drawLine(
                            color = tokens.border,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val limitRatio = (sessionLimitMinutes.toFloat() / chartMaxMinutes).coerceIn(0f, 1f)
                    if (limitRatio > 0f && limitRatio <= 1f) {
                        val limitY = size.height * (1f - limitRatio)
                        drawLine(
                            color = tokens.alert.copy(alpha = 0.72f),
                            start = Offset(0f, limitY),
                            end = Offset(size.width, limitY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }

                    if (buckets.isNotEmpty()) {
                        val slotWidth = size.width / buckets.size
                        val barWidth = (slotWidth * 0.52f).coerceAtLeast(8.dp.toPx())
                        val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                        buckets.forEachIndexed { idx, bucket ->
                            val ratio = animatedRatios.getOrElse(idx) { 0f }
                            val isSelected = bucket.index == selectedIndex
                            val minStub = 3.dp.toPx()
                            val barHeight = if (bucket.minutes > 0f) {
                                max(size.height * ratio, 6.dp.toPx())
                            } else {
                                minStub
                            }
                            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                            val top = size.height - barHeight

                            val barColor = when {
                                bucket.minutes <= 0f -> if (isSelected) tokens.primaryDeep.copy(alpha = 0.55f) else tokens.surfaceHigh
                                bucket.minutes >= sessionLimitMinutes -> if (isSelected) tokens.alert else tokens.alert.copy(alpha = 0.8f)
                                isSelected -> tokens.primaryBright
                                else -> tokens.primary.copy(alpha = 0.8f)
                            }

                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxSize()) {
                    buckets.forEach { bucket ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics {
                                    contentDescription = "${bucket.rangeLabel}: ${formatMinutesCompact(bucket.minutes)}"
                                }
                                .testTag("daily_bar_${bucket.index}")
                                .clickable { onSelectBucket(bucket.index) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 36.dp)
        ) {
            buckets.forEach { bucket ->
                val isSelected = bucket.index == selectedIndex
                Text(
                    text = bucket.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = if (isSelected) tokens.textPrimary else tokens.textDim,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun WeeklyUsageBreakdownCard(
    weeklyDays: List<WeeklyDayPoint>,
    weeklyDailyAverageMinutes: Float,
    weeklyTotalMinutes: Float
) {
    val tokens = StillnessThemeTokens.colors
    var selectedDayIdx by remember(weeklyDays.size) {
        mutableIntStateOf((weeklyDays.size - 1).coerceAtLeast(0))
    }
    val selectedDay = weeklyDays.getOrNull(selectedDayIdx)
    val maxDayMinutes = weeklyDays.maxOfOrNull { it.minutes } ?: 0f
    val chartMaxMinutes = remember(maxDayMinutes, weeklyDailyAverageMinutes) {
        val baseline = max(maxDayMinutes, weeklyDailyAverageMinutes)
        niceAxisMax(max(baseline, 20f))
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_usage_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Weekly Breakdown",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Last 7 days · ${formatMinutesCompact(weeklyTotalMinutes)} total",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.primaryContainer
                ) {
                    Text(
                        text = "Avg ${formatMinutesCompact(weeklyDailyAverageMinutes)}/d",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.primaryBright,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (selectedDay != null) {
                val dayPrefix = if (selectedDayIdx == weeklyDays.lastIndex) {
                    "Today (${selectedDay.fullDateLabel})"
                } else {
                    "${selectedDay.dayLabel}, ${selectedDay.fullDateLabel}"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.surfaceElevated,
                    border = BorderStroke(1.dp, tokens.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dayPrefix,
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        val blockText = if (selectedDay.blockedCount > 0) {
                            " · ${selectedDay.blockedCount} lock${if (selectedDay.blockedCount == 1) "" else "s"}"
                        } else {
                            ""
                        }
                        Text(
                            text = "${formatMinutesCompact(selectedDay.minutes)}$blockText",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.primaryBright,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            WeeklyBarsChart(
                weeklyDays = weeklyDays,
                selectedIdx = selectedDayIdx,
                chartMaxMinutes = chartMaxMinutes,
                weeklyAverageMinutes = weeklyDailyAverageMinutes,
                onSelectDay = { selectedDayIdx = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartLegendDot(color = tokens.primary, label = "Daily time")
                ChartLegendDash(color = tokens.primarySoftText, label = "7-day avg (${formatMinutesCompact(weeklyDailyAverageMinutes)})")
                ChartLegendDot(color = tokens.alert, label = "Break lock")
            }
        }
    }
}

@Composable
private fun WeeklyBarsChart(
    weeklyDays: List<WeeklyDayPoint>,
    selectedIdx: Int,
    chartMaxMinutes: Float,
    weeklyAverageMinutes: Float,
    onSelectDay: (Int) -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val animatedRatios = weeklyDays.mapIndexed { idx, day ->
        val target = (day.minutes / chartMaxMinutes).coerceIn(0f, 1f)
        val anim by animateFloatAsState(
            targetValue = target,
            animationSpec = tween(durationMillis = 480),
            label = "weekly_bar_$idx"
        )
        anim
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier
                    .width(36.dp)
                    .fillMaxHeight()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${chartMaxMinutes.roundToInt()}m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = tokens.textDim,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "${(chartMaxMinutes / 2f).roundToInt()}m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = tokens.textDim,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "0m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = tokens.textDim,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridSteps = 2
                    for (step in 0..gridSteps) {
                        val y = size.height * (step.toFloat() / gridSteps.toFloat())
                        drawLine(
                            color = tokens.border,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val avgRatio = (weeklyAverageMinutes / chartMaxMinutes).coerceIn(0f, 1f)
                    if (avgRatio > 0f) {
                        val avgY = size.height * (1f - avgRatio)
                        drawLine(
                            color = tokens.primarySoftText.copy(alpha = 0.78f),
                            start = Offset(0f, avgY),
                            end = Offset(size.width, avgY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                    }

                    if (weeklyDays.isNotEmpty()) {
                        val slotWidth = size.width / weeklyDays.size
                        val barWidth = (slotWidth * 0.48f).coerceAtLeast(10.dp.toPx())
                        val corner = CornerRadius(7.dp.toPx(), 7.dp.toPx())

                        weeklyDays.forEachIndexed { idx, day ->
                            val ratio = animatedRatios.getOrElse(idx) { 0f }
                            val isSelected = idx == selectedIdx
                            val barHeight = if (day.minutes > 0f) {
                                max(size.height * ratio, 6.dp.toPx())
                            } else {
                                3.dp.toPx()
                            }
                            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                            val top = size.height - barHeight

                            val barColor = when {
                                day.minutes <= 0f -> if (isSelected) tokens.primaryDeep.copy(alpha = 0.55f) else tokens.surfaceHigh
                                isSelected -> tokens.primaryBright
                                else -> tokens.primary.copy(alpha = 0.82f)
                            }

                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )

                            if (day.blockedCount > 0) {
                                val dotCenterY = (top - 7.dp.toPx()).coerceAtLeast(4.dp.toPx())
                                drawCircle(
                                    color = tokens.alert,
                                    radius = 3.dp.toPx(),
                                    center = Offset(left + barWidth / 2f, dotCenterY)
                                )
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxSize()) {
                    weeklyDays.forEachIndexed { idx, day ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics {
                                    contentDescription = "${day.fullDateLabel}: ${formatMinutesCompact(day.minutes)}"
                                }
                                .testTag("weekly_bar_$idx")
                                .clickable { onSelectDay(idx) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 36.dp)
        ) {
            weeklyDays.forEachIndexed { idx, day ->
                val isSelected = idx == selectedIdx
                val isToday = idx == weeklyDays.lastIndex
                Text(
                    text = if (isToday) "Today" else day.dayLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = when {
                        isSelected -> tokens.textPrimary
                        isToday -> tokens.primary
                        else -> tokens.textDim
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BlockedAppsWeeklyAverageCard(
    apps: List<BlockedAppWeeklyAverage>,
    overallWeeklyDailyAverageMinutes: Float,
    onNavigateToApps: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val maxAppAvg = remember(apps) {
        (apps.maxOfOrNull { it.dailyAverageMinutes } ?: 0f).coerceAtLeast(1f)
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("blocked_apps_weekly_avg_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Blocked Apps · Weekly Avg",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "7-day daily average time in apps you set limits on",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.primaryContainer
                ) {
                    Text(
                        text = "${formatMinutesCompact(overallWeeklyDailyAverageMinutes)}/d",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.primaryBright,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (apps.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = tokens.surfaceElevated,
                    border = BorderStroke(1.dp, tokens.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BarChart,
                            contentDescription = null,
                            tint = tokens.textDim,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "No monitored apps selected yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Pick social or video apps to track your weekly daily average and enforce eye-rest breaks.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = onNavigateToApps,
                            border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.primaryBright),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("analytics_pick_apps_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Apps,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Select Apps",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                apps.forEachIndexed { index, app ->
                    BlockedAppAverageRow(
                        app = app,
                        maxDailyAverage = maxAppAvg
                    )
                    if (index < apps.lastIndex) {
                        HorizontalDivider(color = tokens.border, thickness = 1.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockedAppAverageRow(
    app: BlockedAppWeeklyAverage,
    maxDailyAverage: Float
) {
    val tokens = StillnessThemeTokens.colors
    val progressRatio = (app.dailyAverageMinutes / maxDailyAverage).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progressRatio,
        animationSpec = tween(durationMillis = 450),
        label = "app_avg_${app.packageName}"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
            Text(
                text = "${formatMinutesCompact(app.dailyAverageMinutes)}/day",
                style = MaterialTheme.typography.labelMedium,
                color = if (app.dailyAverageMinutes > 0f) tokens.primaryBright else tokens.textSecondary,
                maxLines = 1,
                softWrap = false
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(tokens.surfaceHigh)
        ) {
            if (animatedProgress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress.coerceAtLeast(0.03f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (app.blockedCount > 0) tokens.primary else tokens.primaryDeep)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${formatMinutesCompact(app.weeklyTotalMinutes)} total (7d)",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Text(
                text = "${app.blockedCount} block${if (app.blockedCount == 1) "" else "s"}",
                style = MaterialTheme.typography.labelSmall,
                color = if (app.blockedCount > 0) tokens.alert else tokens.textDim,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    val tokens = StillnessThemeTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ChartLegendDash(color: Color, label: String) {
    val tokens = StillnessThemeTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(14.dp)
                .height(4.dp)
        ) {
            drawLine(
                color = color,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun formatMinutesCompact(minutes: Float): String {
    if (minutes <= 0f) return "0m"
    val totalSec = (minutes * 60f).roundToInt()
    if (totalSec in 1..59) return "<1m"
    val roundedMin = minutes.roundToInt()
    val hours = roundedMin / 60
    val remMin = roundedMin % 60
    return when {
        hours > 0 && remMin > 0 -> "${hours}h ${remMin}m"
        hours > 0 -> "${hours}h"
        else -> "${roundedMin}m"
    }
}

private fun niceAxisMax(rawMax: Float): Float {
    return when {
        rawMax <= 15f -> 15f
        rawMax <= 30f -> 30f
        rawMax <= 45f -> 45f
        rawMax <= 60f -> 60f
        rawMax <= 90f -> 90f
        rawMax <= 120f -> 120f
        else -> (ceil(rawMax / 30f) * 30f)
    }
}
