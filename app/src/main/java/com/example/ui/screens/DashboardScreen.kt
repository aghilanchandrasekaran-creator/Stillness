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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.outlined.Schedule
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ui.components.ElasticScrollContainer
import com.example.ui.components.rememberPremiumFlingBehavior
import com.example.ui.theme.StillnessThemeTokens
import com.example.ui.theme.WarmOffWhite
import com.example.ui.theme.artworkTintColorFilter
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
    onOpenOverlaySettings: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenManufacturerSettings: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onRestartGuardService: () -> Unit,
    onTestWatchdog: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBreakLockScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    val live = state.liveState
    val settings = state.settings
    val perms = state.permissionStatus
    val listState = rememberLazyListState()
    val flingBehavior = rememberPremiumFlingBehavior()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background),
        contentAlignment = Alignment.TopCenter
    ) {
        ElasticScrollContainer(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                flingBehavior = flingBehavior,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Minimalist Wellness Thumbnail Hero Card with subtle scroll parallax
                item(key = "dash_hero", contentType = "hero") {
                    WellnessHeroCard(
                        isMonitoringEnabled = settings.isMonitoringEnabled,
                        hasUsageAccess = perms.usageStatsEnabled,
                        isServiceConnected = live.isServiceConnected,
                        isOnBreak = live.isOnBreak,
                        monitoredCount = state.monitoredApps.size,
                        sessionLimitMinutes = settings.sessionLimitMinutes,
                        onToggleMonitoring = onToggleMonitoring,
                        isLocked = state.isSettingsLocked,
                        scrollOffsetProvider = {
                            if (listState.firstVisibleItemIndex == 0) {
                                listState.firstVisibleItemScrollOffset.toFloat()
                            } else {
                                0f
                            }
                        }
                    )
                }

                // 2. Active Break Cooldown OR Active Session Progress Card
                item(key = "dash_active_status", contentType = "active_status") {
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
                            isCurrentlyInForeground = live.activePackageName != null,
                            elapsedSeconds = live.elapsedSeconds,
                            limitSeconds = live.sessionLimitSeconds,
                            breakMinutes = settings.breakDurationMinutes,
                            isGuardReady = perms.usageStatsEnabled &&
                                live.isServiceConnected &&
                                settings.isMonitoringEnabled &&
                                state.monitoredApps.isNotEmpty(),
                            onCustomizeTimers = onNavigateToSettings
                        )
                    }
                }

                // 3. Guided Permissions Setup Card (shown prominently if any core permission or battery exemption is missing)
                item(key = "dash_permissions", contentType = "permissions") {
                    AnimatedVisibility(visible = !perms.allCoreGranted || !perms.batteryOptimizationIgnored) {
                        PermissionChecklistCard(
                            usageStatsGranted = perms.usageStatsEnabled,
                            overlayGranted = perms.overlayEnabled,
                            notificationsGranted = perms.notificationsEnabled,
                            batteryUnrestricted = perms.batteryOptimizationIgnored,
                            onOpenUsageStats = onOpenUsageSettings,
                            onOpenOverlay = onOpenOverlaySettings,
                            onRequestNotifications = onRequestNotificationPermission,
                            onRequestBatteryOptimization = onRequestBatteryOptimization
                        )
                    }
                }

                // 3b. Manufacturer Background Guarantee Card
                item(key = "dash_oem_guard", contentType = "oem_guard") {
                    val serviceOffline = settings.isMonitoringEnabled && perms.usageStatsEnabled && !live.isServiceConnected
                    ManufacturerBackgroundCard(
                        deviceInfo = state.deviceInfo,
                        brandGuide = state.brandGuide,
                        batteryUnrestricted = perms.batteryOptimizationIgnored,
                        exactAlarmsAllowed = perms.exactAlarmsAllowed,
                        strictKeepAliveEnabled = settings.strictKeepAliveEnabled,
                        serviceOffline = serviceOffline,
                        jobSchedulerActive = perms.jobSchedulerActive,
                        onRestartGuard = onRestartGuardService,
                        onOpenManufacturerSettings = onOpenManufacturerSettings,
                        onRequestBatteryOptimization = onRequestBatteryOptimization,
                        onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                        onTestWatchdogs = onTestWatchdog
                    )
                }

                // 4. Today's Wellness Summary Metrics
                item(key = "dash_metrics", contentType = "metrics") {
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
            item(key = "dash_monitored_summary", contentType = "monitored_summary") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = tokens.surface),
                    border = BorderStroke(1.dp, tokens.border)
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
                                    tint = tokens.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Guarded Apps",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary
                                )
                            }
                            OutlinedButton(
                                onClick = onNavigateToApps,
                                border = BorderStroke(1.dp, tokens.border),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("dashboard_manage_apps_button")
                            ) {
                                Text(
                                    text = if (state.monitoredApps.isEmpty()) "Select Apps" else "Manage",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = tokens.primary,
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
                                color = tokens.textSecondary
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.monitoredApps.forEach { app ->
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = tokens.surfaceElevated,
                                        border = BorderStroke(1.dp, tokens.border)
                                    ) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = tokens.primarySoftText,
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
            item(key = "dash_breaks_header", contentType = "section_header") {
                Text(
                    text = "Recent Eye-Rest Breaks",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (state.recentBreaks.isEmpty()) {
                item(key = "dash_breaks_empty", contentType = "empty_state") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = tokens.surface),
                        border = BorderStroke(1.dp, tokens.border)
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
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Your enforced breaks and completed cooldowns will appear here privately on-device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(
                    items = state.recentBreaks.take(8),
                    key = { it.id },
                    contentType = { "break_history_row" }
                ) { item ->
                    Box(modifier = Modifier.animateItem()) {
                        BreakHistoryRow(entry = item)
                    }
                }
            }

            item(key = "dash_bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(12.dp)) }
        }
        }
    }
}

@Composable
private fun WellnessHeroCard(
    isMonitoringEnabled: Boolean,
    hasUsageAccess: Boolean,
    isServiceConnected: Boolean,
    isOnBreak: Boolean,
    monitoredCount: Int,
    sessionLimitMinutes: Int,
    onToggleMonitoring: (Boolean) -> Unit,
    isLocked: Boolean,
    scrollOffsetProvider: () -> Float = { 0f }
) {
    val tokens = StillnessThemeTokens.colors
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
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
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = scrollOffsetProvider().coerceIn(0f, 400f)
                            translationY = offset * 0.28f
                            scaleX = 1.04f
                            scaleY = 1.04f
                        },
                    contentScale = ContentScale.Crop,
                    colorFilter = artworkTintColorFilter(tokens.accentPalette)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.20f),
                                    Color.Black.copy(alpha = 0.86f)
                                )
                            )
                        )
                )

                val statusLabel = when {
                    isOnBreak -> "COOLDOWN LOCK"
                    !hasUsageAccess -> "SETUP NEEDED"
                    !isMonitoringEnabled -> "PAUSED"
                    !isServiceConnected -> "GUARD STOPPED"
                    monitoredCount > 0 -> "GUARD ACTIVE"
                    else -> "SELECT APPS"
                }
                val isAlertBadge = isOnBreak || !hasUsageAccess || (isMonitoringEnabled && !isServiceConnected)
                val badgeBg = if (isAlertBadge) tokens.alertContainer else tokens.primaryContainer
                val badgeFg = if (isAlertBadge) tokens.alert else tokens.primary

                Surface(
                    shape = CircleShape,
                    color = badgeBg.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, tokens.border),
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
                        color = Color(0xFFD5DED8)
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
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (isMonitoringEnabled) "Continuous Focus Guard" else "Guard Paused",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (isLocked) {
                            "Locked until break timer ends"
                        } else {
                            "Auto-exit after $sessionLimitMinutes min continuous use"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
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
                        checkedThumbColor = tokens.onPrimary,
                        checkedTrackColor = tokens.primary,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.surfaceElevated,
                        uncheckedBorderColor = tokens.border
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
    val tokens = StillnessThemeTokens.colors
    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val progress by animateFloatAsState(
        targetValue = (remainingSeconds.toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = spring(),
        label = "cooldownProgress"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.primaryContainer),
        border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.5f))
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
                        color = tokens.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format("%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.displayMedium,
                        color = tokens.textPrimary,
                        modifier = Modifier.testTag("dashboard_cooldown_timer")
                    )
                    if (appName.isNotBlank()) {
                        Text(
                            text = "$appName locked until timer ends",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.primarySoftText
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
                        color = tokens.border,
                        strokeWidth = 5.dp,
                        strokeCap = StrokeCap.Round
                    )
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxSize(),
                        color = tokens.primary,
                        strokeWidth = 5.dp,
                        strokeCap = StrokeCap.Round
                    )
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = reminderMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.primarySoftText
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onOpenBreakScreen,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_break_lock_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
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
    isCurrentlyInForeground: Boolean,
    elapsedSeconds: Int,
    limitSeconds: Int,
    breakMinutes: Int,
    isGuardReady: Boolean,
    onCustomizeTimers: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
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
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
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
                    text = when {
                        activeAppName != null && isCurrentlyInForeground -> "ACTIVE SESSION • $activeAppName"
                        activeAppName != null && elapsedSeconds > 0 -> "PAUSED SESSION • $activeAppName"
                        else -> "SESSION LIMIT"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = String.format("%02d:%02d", mins, secs),
                    style = MaterialTheme.typography.displayMedium,
                    color = tokens.textPrimary,
                    modifier = Modifier.testTag("dashboard_session_timer")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        activeAppName != null && isCurrentlyInForeground -> "Auto-exits to Home when timer reaches 00:00"
                        activeAppName != null && elapsedSeconds > 0 -> "Progress saved — resets only after a full break"
                        isGuardReady -> "Ready • $breakMinutes min strict break on limit"
                        else -> "Complete setup & pick apps to start guarding"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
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
                    color = tokens.border,
                    strokeWidth = 5.dp,
                    strokeCap = StrokeCap.Round
                )
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    color = tokens.primary,
                    strokeWidth = 5.dp,
                    strokeCap = StrokeCap.Round
                )
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = "Customize break timers",
                    tint = tokens.primarySoftText,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionChecklistCard(
    usageStatsGranted: Boolean,
    overlayGranted: Boolean,
    notificationsGranted: Boolean,
    batteryUnrestricted: Boolean,
    onOpenUsageStats: () -> Unit,
    onOpenOverlay: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBatteryOptimization: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surfaceElevated),
        border = BorderStroke(1.dp, tokens.alert.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Required Android Guard Permissions",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Enable these local permissions so Stillness stays alive in the background, detects watched apps via Usage Access, and shows the break lock screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
            Spacer(modifier = Modifier.height(14.dp))

            PermissionRow(
                icon = Icons.Outlined.QueryStats,
                title = "Usage Access",
                subtitle = "Detects continuous time in watched apps without Accessibility",
                granted = usageStatsGranted,
                onClick = onOpenUsageStats,
                testTag = "perm_usage_row"
            )
            HorizontalDivider(color = tokens.border, modifier = Modifier.padding(vertical = 8.dp))
            PermissionRow(
                icon = Icons.Outlined.Layers,
                title = "Display Over Other Apps",
                subtitle = "Returns to Home & shows strict unskippable break lock",
                granted = overlayGranted,
                onClick = onOpenOverlay,
                testTag = "perm_overlay_row"
            )
            HorizontalDivider(color = tokens.border, modifier = Modifier.padding(vertical = 8.dp))
            PermissionRow(
                icon = Icons.Outlined.BatteryChargingFull,
                title = "Unrestricted Background Battery",
                subtitle = "Prevents Android from pausing Stillness after 30+ min phone idle",
                granted = batteryUnrestricted,
                onClick = onRequestBatteryOptimization,
                testTag = "perm_battery_row"
            )
            HorizontalDivider(color = tokens.border, modifier = Modifier.padding(vertical = 8.dp))
            PermissionRow(
                icon = Icons.Filled.Notifications,
                title = "Break Reminder Notifications",
                subtitle = "Sends eye-rest reminder alerts",
                granted = notificationsGranted,
                onClick = onRequestNotifications,
                testTag = "perm_notifications_row"
            )
        }
    }
}

@Composable
private fun ManufacturerBackgroundCard(
    deviceInfo: com.example.domain.DeviceInfo,
    brandGuide: com.example.domain.BrandReliabilityGuide,
    batteryUnrestricted: Boolean,
    exactAlarmsAllowed: Boolean,
    strictKeepAliveEnabled: Boolean,
    serviceOffline: Boolean,
    jobSchedulerActive: Boolean,
    onRestartGuard: () -> Unit,
    onOpenManufacturerSettings: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onTestWatchdogs: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    var expandedGuide by remember { mutableStateOf(false) }
    var testFeedback by remember { mutableStateOf<String?>(null) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surfaceElevated),
        border = BorderStroke(
            1.dp,
            if (!batteryUnrestricted || !exactAlarmsAllowed || serviceOffline) tokens.alert.copy(alpha = 0.5f) else tokens.border
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhoneAndroid,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "${deviceInfo.manufacturer} Background Guarantee",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${deviceInfo.brandLabel} • ${deviceInfo.model}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.primarySoftText
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (batteryUnrestricted && !serviceOffline) tokens.primaryContainer else tokens.alertContainer,
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Text(
                        text = if (batteryUnrestricted && !serviceOffline) "OPTIMIZED" else "ACTION NEEDED",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (batteryUnrestricted && !serviceOffline) tokens.primary else tokens.alert,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = brandGuide.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Dual-layer watchdog indicators
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tokens.surface,
                    border = BorderStroke(1.dp, tokens.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = if (exactAlarmsAllowed) tokens.primary else tokens.alert,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when {
                                strictKeepAliveEnabled && exactAlarmsAllowed -> "AlarmClock Anchor"
                                exactAlarmsAllowed -> "Exact Watchdog"
                                else -> "Inexact Watchdog"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tokens.surface,
                    border = BorderStroke(1.dp, tokens.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircleOutline,
                            contentDescription = null,
                            tint = if (jobSchedulerActive) tokens.primary else tokens.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "JobScheduler",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            if (!exactAlarmsAllowed) {
                Spacer(modifier = Modifier.height(12.dp))
                PermissionRow(
                    icon = Icons.Outlined.Schedule,
                    title = "Allow Alarms & Reminders",
                    subtitle = "Keeps idle wake watchdogs exact so Stillness revives automatically after sleep",
                    granted = false,
                    onClick = onOpenExactAlarmSettings,
                    testTag = "exact_alarm_row"
                )
            }

            if (serviceOffline) {
                Spacer(modifier = Modifier.height(12.dp))
                PermissionRow(
                    icon = Icons.Outlined.Refresh,
                    title = "Background Guard Paused",
                    subtitle = "Tap to immediately restart the background timer monitor",
                    granted = false,
                    onClick = onRestartGuard,
                    testTag = "restart_guard_row"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenManufacturerSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f).testTag("open_oem_settings_button")
                ) {
                    Text(
                        text = brandGuide.actionButtonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (!batteryUnrestricted) {
                    OutlinedButton(
                        onClick = onRequestBatteryOptimization,
                        border = BorderStroke(1.dp, tokens.border),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("request_battery_opt_button")
                    ) {
                        Text(
                            text = "Allow Unrestricted",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Expandable Step-by-Step OEM Guide
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { expandedGuide = !expandedGuide }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (expandedGuide) "Hide ${deviceInfo.brandLabel} Step-by-Step Guide" else "View ${deviceInfo.brandLabel} Step-by-Step Guide",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary
                )
                Icon(
                    imageVector = if (expandedGuide) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = tokens.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expandedGuide) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(tokens.surface, shape = MaterialTheme.shapes.medium)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    brandGuide.steps.forEach { step ->
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = {
                        onTestWatchdogs()
                        testFeedback = "All background watchdogs operational"
                    },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        text = "Ping Background Keepers",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                }
                if (testFeedback != null) {
                    Text(
                        text = testFeedback.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primary
                    )
                }
            }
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
    val tokens = StillnessThemeTokens.colors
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
            tint = if (granted) tokens.primary else tokens.alert,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Enabled",
                tint = tokens.primary,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Grant permission",
                tint = tokens.alert,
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
    val tokens = StillnessThemeTokens.colors
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BreakHistoryRow(entry: BreakHistoryEntity) {
    val tokens = StillnessThemeTokens.colors
    val timeText = remember(entry.triggeredAtTimestamp) {
        SimpleDateFormat("MMM d • h:mm a", Locale.getDefault()).format(Date(entry.triggeredAtTimestamp))
    }
    val usageMins = (entry.usageDurationSeconds / 60).coerceAtLeast(1)
    val breakMins = (entry.breakDurationSeconds / 60).coerceAtLeast(1)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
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
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textDim
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = tokens.surfaceElevated,
                border = BorderStroke(1.dp, tokens.border)
            ) {
                Text(
                    text = "${usageMins}m -> ${breakMins}m break",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primarySoftText,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
