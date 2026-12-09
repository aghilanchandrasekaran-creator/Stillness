package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BreakHistoryEntity
import com.example.ui.WellnessUiState
import com.example.ui.theme.MutedSlateSage
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageMist
import com.example.ui.theme.SagePrimary
import com.example.ui.theme.SubtleDimText
import com.example.ui.theme.TerracottaAlert
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.WarmOffWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: WellnessUiState,
    onToggleMonitoring: (Boolean) -> Unit,
    onNavigateToApps: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBreakLockScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val live = state.liveState
    val settings = state.settings
    val perms = state.permissionStatus

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Minimalist Wellness Thumbnail Hero Card
            item {
                WellnessHeroCard(
                    isMonitoringEnabled = settings.isMonitoringEnabled,
                    isServiceConnected = perms.accessibilityEnabled,
                    isOnBreak = live.isOnBreak,
                    monitoredCount = state.monitoredApps.size,
                    sessionLimitMinutes = settings.sessionLimitMinutes,
                    onToggleMonitoring = onToggleMonitoring,
                    isLocked = state.isSettingsLocked
                )
            }

            // 2. Active Break Cooldown OR Active Session Progress Card
            item {
                if (live.isOnBreak) {
                    ActiveBreakCooldownCard(
                        appName = live.breakReasonAppName,
                        remainingSeconds = live.breakRemainingSeconds,
                        totalSeconds = live.breakTotalSeconds,
                        reminderMessage = live.reminderMessage,
                        onOpenBreakScreen = onOpenBreakLockScreen
                    )
                } else {
                    ActiveFocusStatusCard(
                        activeAppName = live.activeAppName,
                        elapsedSeconds = live.elapsedSeconds,
                        limitSeconds = live.sessionLimitSeconds,
                        breakMinutes = settings.breakDurationMinutes,
                        isGuardReady = perms.accessibilityEnabled && settings.isMonitoringEnabled && state.monitoredApps.isNotEmpty(),
                        onCustomizeTimers = onNavigateToSettings
                    )
                }
            }

            // 3. Guided Permissions Setup Card (shown prominently if any core permission is missing)
            item {
                AnimatedVisibility(visible = !perms.allCoreGranted || !perms.usageStatsEnabled) {
                    PermissionChecklistCard(
                        accessibilityGranted = perms.accessibilityEnabled,
                        overlayGranted = perms.overlayEnabled,
                        usageStatsGranted = perms.usageStatsEnabled,
                        notificationsGranted = perms.notificationsEnabled,
                        onOpenAccessibility = onOpenAccessibilitySettings,
                        onOpenOverlay = onOpenOverlaySettings,
                        onOpenUsageStats = onOpenUsageSettings,
                        onRequestNotifications = onRequestNotificationPermission
                    )
                }
            }

            // 4. Today's Wellness Summary Metrics
            item {
                val totalGuardedMinutes = state.todayBreaks.sumOf { it.usageDurationSeconds } / 60
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricCard(
                        label = "Breaks Today",
                        value = state.todayBreaks.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "Guarded Min",
                        value = "${totalGuardedMinutes}m",
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "Watched Apps",
                        value = state.monitoredApps.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 5. Monitored Apps Quick Summary / Empty State
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Apps,
                                    contentDescription = null,
                                    tint = SagePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Guarded Apps",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = WarmOffWhite
                                )
                            }
                            OutlinedButton(
                                onClick = onNavigateToApps,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("dashboard_manage_apps_button")
                            ) {
                                Text(
                                    text = if (state.monitoredApps.isEmpty()) "Select Apps" else "Manage",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SagePrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (state.monitoredApps.isEmpty()) {
                            Text(
                                text = "No apps are being monitored yet. Select the video or social media apps you want Stillness to close after ${settings.sessionLimitMinutes} minutes.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlateSage
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.monitoredApps.forEach { app ->
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = ObsidianElevated,
                                        border = BorderStroke(1.dp, ObsidianBorder)
                                    ) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SageMist,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Recent Eye-Rest Break History
            item {
                Text(
                    text = "Recent Eye-Rest Breaks",
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmOffWhite,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (state.recentBreaks.isEmpty()) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RemoveRedEye,
                                contentDescription = null,
                                tint = MutedSlateSage,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Your enforced breaks and completed cooldowns will appear here privately on-device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlateSage
                            )
                        }
                    }
                }
            } else {
                items(state.recentBreaks.take(8), key = { it.id }) { item ->
                    BreakHistoryRow(entry = item)
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun WellnessHeroCard(
    isMonitoringEnabled: Boolean,
    isServiceConnected: Boolean,
    isOnBreak: Boolean,
    monitoredCount: Int,
    sessionLimitMinutes: Int,
    onToggleMonitoring: (Boolean) -> Unit,
    isLocked: Boolean
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_wellness_thumbnail_1796750600621),
                    contentDescription = stringResource(R.string.cd_wellness_thumbnail),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    OledBlack.copy(alpha = 0.20f),
                                    OledBlack.copy(alpha = 0.88f)
                                )
                            )
                        )
                )

                // Status badge top-left
                val statusLabel = when {
                    isOnBreak -> "COOLDOWN LOCK"
                    isMonitoringEnabled && isServiceConnected && monitoredCount > 0 -> "GUARD ACTIVE"
                    !isServiceConnected -> "SETUP NEEDED"
                    else -> "PAUSED"
                }
                val badgeBg = if (isOnBreak) TerracottaContainer else SageContainer
                val badgeFg = if (isOnBreak) TerracottaAlert else SagePrimary

                Surface(
                    shape = CircleShape,
                    color = badgeBg.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isOnBreak) Icons.Filled.Lock else Icons.Filled.Shield,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeFg
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        color = WarmOffWhite
                    )
                    Text(
                        text = stringResource(R.string.app_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SageMist
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isMonitoringEnabled) "Continuous Focus Guard" else "Guard Paused",
                        style = MaterialTheme.typography.titleMedium,
                        color = WarmOffWhite
                    )
                    Text(
                        text = if (isLocked) {
                            "Locked until break timer ends"
                        } else {
                            "Auto-exit after $sessionLimitMinutes min continuous use"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSlateSage
                    )
                }
                Switch(
                    checked = isMonitoringEnabled,
                    onCheckedChange = onToggleMonitoring,
                    enabled = !isLocked,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("master_monitoring_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OledBlack,
                        checkedTrackColor = SagePrimary,
                        uncheckedThumbColor = MutedSlateSage,
                        uncheckedTrackColor = ObsidianElevated,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }
        }
    }
}

@Composable
private fun ActiveBreakCooldownCard(
    appName: String,
    remainingSeconds: Int,
    totalSeconds: Int,
    reminderMessage: String,
    onOpenBreakScreen: () -> Unit
) {
    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val progress by animateFloatAsState(
        targetValue = (remainingSeconds.toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = spring(),
        label = "cooldownProgress"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = SageContainer),
        border = BorderStroke(1.dp, SagePrimary.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EYE-REST COOLDOWN",
                        style = MaterialTheme.typography.labelMedium,
                        color = SagePrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format("%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.displayMedium,
                        color = WarmOffWhite,
                        modifier = Modifier.testTag("dashboard_cooldown_timer")
                    )
                    if (appName.isNotBlank()) {
                        Text(
                            text = "$appName locked until timer ends",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SageMist
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(64.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.fillMaxSize(),
                        color = ObsidianBorder,
                        strokeWidth = 5.dp,
                        strokeCap = StrokeCap.Round
                    )
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxSize(),
                        color = SagePrimary,
                        strokeWidth = 5.dp,
                        strokeCap = StrokeCap.Round
                    )
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = SagePrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = reminderMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = SageMist
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onOpenBreakScreen,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_break_lock_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SagePrimary,
                    contentColor = OledBlack
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("Enter Full-Screen Break View", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ActiveFocusStatusCard(
    activeAppName: String?,
    elapsedSeconds: Int,
    limitSeconds: Int,
    breakMinutes: Int,
    isGuardReady: Boolean,
    onCustomizeTimers: () -> Unit
) {
    val remaining = (limitSeconds - elapsedSeconds).coerceAtLeast(0)
    val mins = remaining / 60
    val secs = remaining % 60
    val progress by animateFloatAsState(
        targetValue = (elapsedSeconds.toFloat() / limitSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = spring(),
        label = "sessionProgress"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (activeAppName != null) "ACTIVE SESSION • $activeAppName" else "SESSION LIMIT",
                    style = MaterialTheme.typography.labelMedium,
                    color = SagePrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = String.format("%02d:%02d", mins, secs),
                    style = MaterialTheme.typography.displayMedium,
                    color = WarmOffWhite,
                    modifier = Modifier.testTag("dashboard_session_timer")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        activeAppName != null -> "Auto-exits to Home when timer reaches 00:00"
                        isGuardReady -> "Ready • $breakMinutes min strict break on limit"
                        else -> "Complete setup & pick apps to start guarding"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlateSage
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCustomizeTimers)
            ) {
                CircularProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBorder,
                    strokeWidth = 5.dp,
                    strokeCap = StrokeCap.Round
                )
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    color = SagePrimary,
                    strokeWidth = 5.dp,
                    strokeCap = StrokeCap.Round
                )
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = "Customize break timers",
                    tint = SageMist,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionChecklistCard(
    accessibilityGranted: Boolean,
    overlayGranted: Boolean,
    usageStatsGranted: Boolean,
    notificationsGranted: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenUsageStats: () -> Unit,
    onRequestNotifications: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ObsidianElevated),
        border = BorderStroke(1.dp, TerracottaAlert.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Required Android Guard Permissions",
                style = MaterialTheme.typography.titleMedium,
                color = WarmOffWhite
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Enable these local permissions so Stillness can detect watched apps, return you to Home, and show the break lock overlay.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlateSage
            )
            Spacer(modifier = Modifier.height(14.dp))

            PermissionRow(
                icon = Icons.Outlined.AccessibilityNew,
                title = "Focus Accessibility Service",
                subtitle = "Detects watched apps & returns to Home at limit",
                granted = accessibilityGranted,
                onClick = onOpenAccessibility,
                testTag = "perm_accessibility_row"
            )
            HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 8.dp))
            PermissionRow(
                icon = Icons.Outlined.Layers,
                title = "Display Over Other Apps",
                subtitle = "Shows strict unskippable break lock overlay",
                granted = overlayGranted,
                onClick = onOpenOverlay,
                testTag = "perm_overlay_row"
            )
            HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 8.dp))
            PermissionRow(
                icon = Icons.Filled.Notifications,
                title = "Break Reminder Notifications",
                subtitle = "Sends eye-rest reminder alerts",
                granted = notificationsGranted,
                onClick = onRequestNotifications,
                testTag = "perm_notifications_row"
            )
            HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 8.dp))
            PermissionRow(
                icon = Icons.Outlined.QueryStats,
                title = "Usage Access (Recommended)",
                subtitle = "Helps verify app usage sessions accurately",
                granted = usageStatsGranted,
                onClick = onOpenUsageStats,
                testTag = "perm_usage_row"
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) SagePrimary else TerracottaAlert,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = WarmOffWhite
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlateSage,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Enabled",
                tint = SagePrimary,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Grant permission",
                tint = TerracottaAlert,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = SagePrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlateSage,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BreakHistoryRow(entry: BreakHistoryEntity) {
    val formatter = SimpleDateFormat("MMM d • h:mm a", Locale.getDefault())
    val timeText = formatter.format(Date(entry.triggeredAtTimestamp))
    val usageMins = (entry.usageDurationSeconds / 60).coerceAtLeast(1)
    val breakMins = (entry.breakDurationSeconds / 60).coerceAtLeast(1)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmOffWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SubtleDimText
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ObsidianElevated,
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Text(
                    text = "${usageMins}m -> ${breakMins}m break",
                    style = MaterialTheme.typography.labelMedium,
                    color = SageMist,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
