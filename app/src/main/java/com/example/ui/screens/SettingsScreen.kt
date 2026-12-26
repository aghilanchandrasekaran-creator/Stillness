package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.preferences.AppAccentPalette
import com.example.data.preferences.AppThemeMode
import com.example.ui.WellnessUiState
import com.example.ui.components.SettingsStyleCollapsingScaffold
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StillnessThemeTokens
import com.example.ui.theme.accentPreviewSwatch
import kotlin.math.roundToInt

private val SESSION_LIMIT_PRESETS = listOf(5, 10, 15, 20, 30, 45, 60)
private val BREAK_DURATION_PRESETS = listOf(1, 3, 5, 10, 15)
private val GRACE_RESET_PRESETS = listOf(0, 900, 1800, 3600)
private val DAILY_OPEN_PRESETS = listOf(1, 2, 3, 5, 8, 10)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: WellnessUiState,
    onUpdateThemeMode: (AppThemeMode) -> Unit,
    onUpdateAccentPalette: (AppAccentPalette) -> Unit,
    onUpdateSessionLimit: (Int) -> Unit,
    onUpdateBreakDuration: (Int) -> Unit,
    onUpdateGraceReset: (Int) -> Unit,
    onUpdateMaxDailyOpens: (Int) -> Unit,
    onResetDailyOpenCounts: () -> Unit,
    onUpdateReminderMessage: (String) -> Unit,
    onResetReminderMessage: () -> Unit,
    onToggleEyeCareTips: (Boolean) -> Unit,
    onToggleVibrateOnBreak: (Boolean) -> Unit,
    onToggleSoundOnBreak: (Boolean) -> Unit,
    onToggleLiveTimerNotification: (Boolean) -> Unit,
    onToggleGrayscaleSelectedApps: (Boolean) -> Unit = {},
    onOpenDeveloperSettings: () -> Unit = {},
    onRefreshGrayscalePermission: () -> Unit = {},
    onTestBreak: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenManufacturerSettings: () -> Unit = {},
    onRequestBatteryOptimization: () -> Unit = {},
    onTestWatchdog: () -> Unit = {},
    onToggleStrictKeepAlive: (Boolean) -> Unit = {},
    onResetCurrentSession: () -> Unit = {},
    onOpenDeviceAdminActivation: () -> Unit = {},
    onRemoveDeviceAdminWithAuth: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    val settings = state.settings
    val locked = state.isSettingsLocked
    val focusManager = LocalFocusManager.current

    var draftReminder by remember { mutableStateOf(settings.reminderMessage) }
    var showClearDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.reminderMessage) {
        draftReminder = settings.reminderMessage
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = tokens.surfaceElevated,
            titleContentColor = tokens.textPrimary,
            textContentColor = tokens.textSecondary,
            title = { Text("Clear All Usage & Break History?") },
            text = { Text("This deletes all local usage sessions and eye-rest break logs from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearHistory()
                    showClearDialog = false
                }) {
                    Text("Clear", color = tokens.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = tokens.primary)
                }
            }
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalInset = if (maxWidth < 380.dp) 16.dp else 20.dp
        val listState = rememberLazyListState()

        SettingsStyleCollapsingScaffold(
            title = "Settings",
            subtitle = "Personalize your calm theme, session limits, break cooldowns, and reminder text.",
            listState = listState,
            horizontalPadding = horizontalInset,
            verticalSpacing = 16.dp,
            bottomPadding = 24.dp,
            compactTrailing = {
                if (locked) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Strict guard active",
                        tint = tokens.alert,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
                if (locked) {
                    item(key = "settings_locked_banner", contentType = "alert_banner") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = tokens.alertContainer,
                            border = BorderStroke(1.dp, tokens.alert.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                        ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = tokens.alert,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Strict guard active: timer and lock settings are frozen until your break finishes.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.alert
                            )
                        }
                    }
                }
            }

            // 0. Minimalist Theme & Accent Customization
            item(key = "settings_appearance") {
                AppearanceSettingsCard(
                    selectedThemeMode = settings.themeMode,
                    selectedAccent = settings.accentPalette,
                    onSelectThemeMode = onUpdateThemeMode,
                    onSelectAccent = onUpdateAccentPalette
                )
            }

            // 1. Continuous Usage Limit
            item(key = "settings_session_limit") {
                var isDraggingSession by remember { mutableStateOf(false) }
                var sliderSessionLimit by remember(settings.sessionLimitMinutes) {
                    mutableFloatStateOf(settings.sessionLimitMinutes.toFloat().coerceIn(1f, 90f))
                }
                val displayedSessionMinutes = if (isDraggingSession) {
                    sliderSessionLimit.roundToInt()
                } else {
                    settings.sessionLimitMinutes
                }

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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = tokens.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Continuous Usage Limit",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary
                                )
                            }
                            Text(
                                text = "$displayedSessionMinutes min",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("session_limit_value")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Automatically exits to Home after this much uninterrupted use of a watched app.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SESSION_LIMIT_PRESETS.forEach { preset ->
                                PresetChip(
                                    label = "${preset}m",
                                    selected = displayedSessionMinutes == preset,
                                    enabled = !locked,
                                    onClick = {
                                        isDraggingSession = false
                                        focusManager.clearFocus()
                                        onUpdateSessionLimit(preset)
                                    },
                                    testTag = "session_preset_$preset"
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Slider(
                                value = if (isDraggingSession) {
                                    sliderSessionLimit
                                } else {
                                    settings.sessionLimitMinutes.toFloat().coerceIn(1f, 90f)
                                },
                                onValueChange = {
                                    if (!isDraggingSession) focusManager.clearFocus()
                                    isDraggingSession = true
                                    sliderSessionLimit = it
                                },
                                onValueChangeFinished = {
                                    val committed = sliderSessionLimit.roundToInt()
                                    isDraggingSession = false
                                    onUpdateSessionLimit(committed)
                                },
                                valueRange = 1f..90f,
                                enabled = !locked,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.primary,
                                    activeTrackColor = tokens.primary,
                                    inactiveTrackColor = tokens.border
                                )
                            )
                            MinuteNumberBox(
                                value = displayedSessionMinutes,
                                min = 1,
                                max = 480,
                                enabled = !locked,
                                onValueCommit = {
                                    isDraggingSession = false
                                    onUpdateSessionLimit(it)
                                },
                                testTag = "session_limit_input"
                            )
                        }
                    }
                }
            }

            // 1b. Grayscale Mode for Selected Apps
            item(key = "settings_grayscale_mode") {
                GrayscaleModeCard(
                    grayscaleEnabled = settings.grayscaleSelectedAppsEnabled,
                    writeSecureSettingsGranted = state.permissionStatus.writeSecureSettingsGranted,
                    sessionLimitMinutes = settings.sessionLimitMinutes,
                    isLocked = locked,
                    onToggleGrayscale = onToggleGrayscaleSelectedApps,
                    onOpenDeveloperSettings = onOpenDeveloperSettings,
                    onRefreshPermission = onRefreshGrayscalePermission
                )
            }

            // 2. Break Cooldown Duration
            item(key = "settings_break_duration") {
                var isDraggingBreak by remember { mutableStateOf(false) }
                var sliderBreakMinutes by remember(settings.breakDurationMinutes) {
                    mutableFloatStateOf(settings.breakDurationMinutes.toFloat().coerceIn(1f, 30f))
                }
                val displayedBreakMinutes = if (isDraggingBreak) {
                    sliderBreakMinutes.roundToInt()
                } else {
                    settings.breakDurationMinutes
                }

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
                            Text(
                                text = "Break Cooldown Duration",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            )
                            Text(
                                text = "$displayedBreakMinutes min",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("break_duration_value")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Strict unskippable rest period before watched apps can be reopened.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BREAK_DURATION_PRESETS.forEach { preset ->
                                PresetChip(
                                    label = "${preset}m",
                                    selected = displayedBreakMinutes == preset,
                                    enabled = !locked,
                                    onClick = {
                                        isDraggingBreak = false
                                        focusManager.clearFocus()
                                        onUpdateBreakDuration(preset)
                                    },
                                    testTag = "break_preset_$preset"
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Slider(
                                value = if (isDraggingBreak) {
                                    sliderBreakMinutes
                                } else {
                                    settings.breakDurationMinutes.toFloat().coerceIn(1f, 30f)
                                },
                                onValueChange = {
                                    if (!isDraggingBreak) focusManager.clearFocus()
                                    isDraggingBreak = true
                                    sliderBreakMinutes = it
                                },
                                onValueChangeFinished = {
                                    val committed = sliderBreakMinutes.roundToInt()
                                    isDraggingBreak = false
                                    onUpdateBreakDuration(committed)
                                },
                                valueRange = 1f..30f,
                                enabled = !locked,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.primary,
                                    activeTrackColor = tokens.primary,
                                    inactiveTrackColor = tokens.border
                                )
                            )
                            MinuteNumberBox(
                                value = displayedBreakMinutes,
                                min = 1,
                                max = 180,
                                enabled = !locked,
                                onValueCommit = {
                                    isDraggingBreak = false
                                    onUpdateBreakDuration(it)
                                },
                                testTag = "break_duration_input"
                            )
                        }
                    }
                }
            }

            // 3. Cumulative Session Retention
            item(key = "settings_grace_reset") {
                val activeAppName = state.liveState.activeAppName
                val elapsedSeconds = state.liveState.elapsedSeconds
                val hasSavedSession = !state.liveState.isOnBreak && elapsedSeconds > 0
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
                            Text(
                                text = "Grace Period Reset",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            )
                            Surface(
                                shape = CircleShape,
                                color = tokens.primaryContainer,
                                border = BorderStroke(1.dp, tokens.border)
                            ) {
                                val graceLabel = when {
                                    settings.graceResetSeconds <= 0 -> "Never (Paused)"
                                    settings.graceResetSeconds % 60 == 0 -> "${settings.graceResetSeconds / 60}m"
                                    else -> "${settings.graceResetSeconds}s"
                                }
                                Text(
                                    text = graceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (settings.graceResetSeconds <= 0) {
                                "Leaving a guarded app or locking your screen pauses the timer right where you left off. It only resets after your break finishes."
                            } else {
                                "Stepping away longer than this resets your current session progress. Choose Never to prevent skipping breaks."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GRACE_RESET_PRESETS.forEach { preset ->
                                val chipLabel = when {
                                    preset <= 0 -> "Never"
                                    preset % 60 == 0 -> "${preset / 60}m"
                                    else -> "${preset}s"
                                }
                                PresetChip(
                                    label = chipLabel,
                                    selected = settings.graceResetSeconds == preset,
                                    enabled = !locked,
                                    onClick = { onUpdateGraceReset(preset) },
                                    testTag = "grace_preset_$preset"
                                )
                            }
                        }
                        if (hasSavedSession) {
                            Spacer(modifier = Modifier.height(12.dp))
                            val savedMins = elapsedSeconds / 60
                            val savedSecs = elapsedSeconds % 60
                            OutlinedButton(
                                onClick = onResetCurrentSession,
                                enabled = !locked,
                                border = BorderStroke(1.dp, tokens.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reset_active_session_button")
                            ) {
                                Text(
                                    text = if (!activeAppName.isNullOrBlank()) {
                                        "Reset Saved Progress (${activeAppName} • ${String.format("%02d:%02d", savedMins, savedSecs)})"
                                    } else {
                                        "Reset Saved Progress (${String.format("%02d:%02d", savedMins, savedSecs)})"
                                    },
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3b. Daily App Open Limit
            item(key = "settings_daily_opens") {
                var isDraggingOpens by remember { mutableStateOf(false) }
                var sliderOpens by remember(settings.maxDailyOpens) {
                    mutableFloatStateOf(settings.maxDailyOpens.toFloat().coerceIn(0f, 20f))
                }
                val displayedOpens = if (isDraggingOpens) {
                    sliderOpens.roundToInt()
                } else {
                    settings.maxDailyOpens
                }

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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Repeat,
                                    contentDescription = null,
                                    tint = tokens.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Daily App Open Limit",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary
                                )
                            }
                            Text(
                                text = if (displayedOpens == 0) {
                                    "Unlimited"
                                } else {
                                    "${displayedOpens}x / day"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("max_daily_opens_value")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Opening a watched app starts the session timer; reopening within that period doesn't count. Once the timer ends, it counts as 1 open.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PresetChip(
                                label = "Unlimited",
                                selected = displayedOpens == 0,
                                enabled = !locked,
                                onClick = {
                                    isDraggingOpens = false
                                    onUpdateMaxDailyOpens(0)
                                },
                                testTag = "opens_preset_0"
                            )
                            DAILY_OPEN_PRESETS.forEach { preset ->
                                PresetChip(
                                    label = "${preset}x",
                                    selected = displayedOpens == preset,
                                    enabled = !locked,
                                    onClick = {
                                        isDraggingOpens = false
                                        onUpdateMaxDailyOpens(preset)
                                    },
                                    testTag = "opens_preset_$preset"
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    isDraggingOpens = false
                                    onUpdateMaxDailyOpens((settings.maxDailyOpens - 1).coerceAtLeast(0))
                                },
                                enabled = !locked && settings.maxDailyOpens > 0,
                                border = BorderStroke(1.dp, tokens.border),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("opens_decrement_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "Decrease open limit",
                                    tint = tokens.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Slider(
                                value = if (isDraggingOpens) {
                                    sliderOpens
                                } else {
                                    settings.maxDailyOpens.toFloat().coerceIn(0f, 20f)
                                },
                                onValueChange = {
                                    isDraggingOpens = true
                                    sliderOpens = it
                                },
                                onValueChangeFinished = {
                                    val committed = sliderOpens.roundToInt()
                                    isDraggingOpens = false
                                    onUpdateMaxDailyOpens(committed)
                                },
                                valueRange = 0f..20f,
                                enabled = !locked,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.primary,
                                    activeTrackColor = tokens.primary,
                                    inactiveTrackColor = tokens.border
                                )
                            )
                            OutlinedButton(
                                onClick = {
                                    isDraggingOpens = false
                                    onUpdateMaxDailyOpens((settings.maxDailyOpens + 1).coerceAtMost(50))
                                },
                                enabled = !locked && settings.maxDailyOpens < 50,
                                border = BorderStroke(1.dp, tokens.border),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("opens_increment_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Increase open limit",
                                    tint = tokens.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (state.monitoredApps.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onResetDailyOpenCounts,
                                enabled = !locked,
                                border = BorderStroke(1.dp, tokens.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reset_open_counts_button")
                            ) {
                                Text(
                                    text = "Reset Today's Open Counts",
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 4. Custom Eye-Rest Reminder Text
            item(key = "settings_reminder") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = tokens.surface),
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Reminder Message",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draftReminder,
                            onValueChange = { incoming ->
                                draftReminder = incoming.take(com.example.data.preferences.WellnessSettings.MAX_REMINDER_MESSAGE_LENGTH)
                            },
                            enabled = !locked,
                            minLines = 2,
                            maxLines = 4,
                            supportingText = {
                                Text(
                                    text = "${draftReminder.length}/${com.example.data.preferences.WellnessSettings.MAX_REMINDER_MESSAGE_LENGTH}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textDim,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reminder_message_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = tokens.surfaceElevated,
                                unfocusedContainerColor = tokens.surfaceElevated,
                                focusedBorderColor = tokens.primary,
                                unfocusedBorderColor = tokens.border,
                                focusedTextColor = tokens.textPrimary,
                                unfocusedTextColor = tokens.textPrimary,
                                cursorColor = tokens.primary
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onResetReminderMessage,
                                enabled = !locked,
                                border = BorderStroke(1.dp, tokens.border),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Reset Default",
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onUpdateReminderMessage(draftReminder) },
                                enabled = !locked && draftReminder.isNotBlank() && draftReminder != settings.reminderMessage,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primary,
                                    contentColor = tokens.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_reminder_button")
                            ) {
                                Text(
                                    text = "Save Message",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        HorizontalDivider(color = tokens.border, modifier = Modifier.padding(vertical = 14.dp))

                        SettingToggleRow(
                            title = "Show 20-20-20 Eye-Care Tips",
                            subtitle = "Include gentle eye-relaxation guidance during breaks",
                            checked = settings.showEyeCareTips,
                            enabled = !locked,
                            onCheckedChange = onToggleEyeCareTips
                        )
                    }
                }
            }

            // 5. Security, Alerts & Local Privacy
            item(key = "settings_security") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = tokens.surface),
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Security & Alerts",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        SettingToggleRow(
                            title = "Live Session Timer Notification",
                            subtitle = "Show silent countdown while watching selected apps",
                            checked = settings.showLiveTimerNotification,
                            enabled = true,
                            onCheckedChange = onToggleLiveTimerNotification
                        )
                        HorizontalDivider(color = tokens.border, modifier = Modifier.padding(vertical = 10.dp))
                        SettingToggleRow(
                            title = "Gentle Vibration on Break",
                            subtitle = "Tactile alert when session limit is reached",
                            checked = settings.vibrateOnBreak,
                            enabled = true,
                            onCheckedChange = onToggleVibrateOnBreak
                        )
                        HorizontalDivider(color = tokens.border, modifier = Modifier.padding(vertical = 10.dp))
                        SettingToggleRow(
                            title = "Notification Chime",
                            subtitle = "Play reminder tone when break starts",
                            checked = settings.soundOnBreak,
                            enabled = true,
                            onCheckedChange = onToggleSoundOnBreak
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        OutlinedButton(
                            onClick = onTestBreak,
                            enabled = !state.liveState.isOnBreak && !state.isWebBreakActive,
                            border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_break_button")
                        ) {
                            Text(
                                text = "Test Break Alert & Overlay (15s)",
                                color = tokens.primary
                            )
                        }
                    }
                }
            }

            // 5b. Strict Anti-Uninstall Guard Card
            item(key = "settings_strict_anti_uninstall") {
                StrictBreakProtectionCard(
                    deviceAdminActive = state.permissionStatus.deviceAdminActive,
                    isOnBreak = state.liveState.isOnBreak ||
                        state.liveState.isDailyOpenLimitLocked ||
                        state.isWebBreakActive,
                    onActivateDeviceAdmin = onOpenDeviceAdminActivation,
                    onDeactivateWithAuth = onRemoveDeviceAdminWithAuth
                )
            }

            // 5c. Manufacturer Background Guarantee Card
            item(key = "settings_oem_guarantee") {
                ManufacturerSettingsCard(
                    deviceInfo = state.deviceInfo,
                    brandGuide = state.brandGuide,
                    batteryUnrestricted = state.permissionStatus.batteryOptimizationIgnored,
                    exactAlarmsAllowed = state.permissionStatus.exactAlarmsAllowed,
                    strictKeepAliveEnabled = settings.strictKeepAliveEnabled,
                    isLocked = locked,
                    jobSchedulerActive = state.permissionStatus.jobSchedulerActive,
                    onToggleStrictKeepAlive = onToggleStrictKeepAlive,
                    onOpenManufacturerSettings = onOpenManufacturerSettings,
                    onRequestBatteryOptimization = onRequestBatteryOptimization,
                    onTestWatchdogs = onTestWatchdog
                )
            }

            // 6. Privacy & Data Card
            item(key = "settings_privacy") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = tokens.surfaceElevated),
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "On-Device Privacy Guarantee",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Stillness sends zero telemetry or browsing history off-device, requests zero Accessibility permissions, keeps payment apps untouched, and secures the break lock screen against screenshots.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showClearDialog = true },
                            enabled = true,
                            border = BorderStroke(1.dp, tokens.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_all_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = tokens.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Clear All Usage & Break History",
                                color = tokens.error
                            )
                        }
                    }
                }
            }

            item(key = "settings_version_footer") {
                Text(
                    text = "Stillness v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun AppearanceSettingsCard(
    selectedThemeMode: AppThemeMode,
    selectedAccent: AppAccentPalette,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectAccent: (AppAccentPalette) -> Unit
) {
    val tokens = StillnessThemeTokens.colors

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("appearance_settings_card")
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
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                }
                Text(
                    text = "${selectedThemeMode.label} · ${selectedAccent.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Minimalist segmented surface selector: Dark / Light / Auto
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.surfaceElevated,
                border = BorderStroke(1.dp, tokens.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        val selected = mode == selectedThemeMode
                        val modeIcon = when (mode) {
                            AppThemeMode.DARK -> Icons.Outlined.DarkMode
                            AppThemeMode.LIGHT -> Icons.Outlined.LightMode
                            AppThemeMode.SYSTEM -> Icons.Outlined.Contrast
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) tokens.primaryContainer else tokens.surfaceElevated,
                            border = if (selected) {
                                BorderStroke(1.dp, tokens.primary.copy(alpha = 0.65f))
                            } else {
                                null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectThemeMode(mode) }
                                .testTag("theme_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                    tint = if (selected) tokens.primary else tokens.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) tokens.primary else tokens.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Accent Palette",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppAccentPalette.entries.forEach { palette ->
                        val selected = palette == selectedAccent
                        val swatch = accentPreviewSwatch(palette, isDark = tokens.isDark)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectAccent(palette) }
                                .padding(vertical = 6.dp)
                                .testTag("accent_palette_${palette.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.dp, tokens.textPrimary, CircleShape)
                                        } else {
                                            Modifier.border(1.dp, tokens.border, CircleShape)
                                        }
                                    )
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "${palette.label} selected",
                                        tint = if (tokens.isDark) {
                                            tokens.background
                                        } else {
                                            tokens.onPrimary
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Text(
                                text = palette.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) tokens.textPrimary else tokens.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tokens = StillnessThemeTokens.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = tokens.primaryContainer,
            selectedLabelColor = tokens.primary,
            containerColor = tokens.surfaceElevated,
            labelColor = tokens.primarySoftText
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = tokens.border,
            selectedBorderColor = tokens.primary
        ),
        modifier = Modifier.testTag(testTag)
    )
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String? = null
) {
    val tokens = StillnessThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .let { base -> if (switchTestTag != null) base.testTag(switchTestTag) else base },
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

@Composable
private fun MinuteNumberBox(
    value: Int,
    min: Int,
    max: Int,
    enabled: Boolean,
    onValueCommit: (Int) -> Unit,
    testTag: String
) {
    val tokens = StillnessThemeTokens.colors
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(value.toString()) }

    LaunchedEffect(value, isFocused) {
        if (!isFocused) {
            text = value.toString()
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !enabled -> tokens.border.copy(alpha = 0.5f)
                isFocused -> tokens.primary
                else -> tokens.border
            }
        ),
        modifier = Modifier
            .width(84.dp)
            .height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BasicTextField(
                value = text,
                onValueChange = { incoming ->
                    val digits = incoming.filter { it.isDigit() }.take(3)
                    text = digits
                    val parsed = digits.toIntOrNull()
                    if (parsed != null && parsed in min..max) {
                        onValueCommit(parsed)
                    }
                },
                enabled = enabled,
                singleLine = true,
                cursorBrush = SolidColor(tokens.primary),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    color = if (enabled) tokens.textPrimary else tokens.textSecondary,
                    fontFamily = JetBrainsMonoFamily,
                    textAlign = TextAlign.End
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val parsed = text.toIntOrNull()
                        val resolved = when {
                            parsed == null -> value
                            parsed < min -> min
                            parsed > max -> max
                            else -> parsed
                        }
                        text = resolved.toString()
                        onValueCommit(resolved)
                        focusManager.clearFocus()
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focusState ->
                        val wasFocused = isFocused
                        isFocused = focusState.isFocused
                        if (wasFocused && !focusState.isFocused) {
                            val parsed = text.toIntOrNull()
                            val resolved = when {
                                parsed == null -> value
                                parsed < min -> min
                                parsed > max -> max
                                else -> parsed
                            }
                            text = resolved.toString()
                            onValueCommit(resolved)
                        }
                    }
                    .testTag(testTag)
            )
            Text(
                text = "m",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textSecondary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ManufacturerSettingsCard(
    deviceInfo: com.example.domain.DeviceInfo,
    brandGuide: com.example.domain.BrandReliabilityGuide,
    batteryUnrestricted: Boolean,
    exactAlarmsAllowed: Boolean,
    strictKeepAliveEnabled: Boolean,
    isLocked: Boolean,
    jobSchedulerActive: Boolean,
    onToggleStrictKeepAlive: (Boolean) -> Unit,
    onOpenManufacturerSettings: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onTestWatchdogs: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    var expandedGuide by remember { mutableStateOf(false) }
    var testFeedback by remember { mutableStateOf<String?>(null) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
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
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhoneAndroid,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Manufacturer Background Guarantee",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${deviceInfo.brandLabel} (${deviceInfo.model})",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.primarySoftText
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (batteryUnrestricted) tokens.primaryContainer else tokens.alertContainer,
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Text(
                        text = if (batteryUnrestricted) "UNRESTRICTED" else "OPTIMIZED",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (batteryUnrestricted) tokens.primary else tokens.alert,
                        maxLines = 1,
                        softWrap = false,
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

            SettingToggleRow(
                title = "Auto-Enforce Strict Keep-Alive",
                subtitle = "Uses an OS-exempt AlarmClock wakeup anchor so idle sleep cannot stop Stillness",
                checked = strictKeepAliveEnabled,
                enabled = !isLocked,
                onCheckedChange = onToggleStrictKeepAlive,
                switchTestTag = "strict_keep_alive_switch"
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tokens.surfaceElevated,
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
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tokens.surfaceElevated,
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
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenManufacturerSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_open_oem_button")
                ) {
                    Text(
                        text = brandGuide.actionButtonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!batteryUnrestricted) {
                    OutlinedButton(
                        onClick = onRequestBatteryOptimization,
                        border = BorderStroke(1.dp, tokens.border),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_request_battery_button")
                    ) {
                        Text(
                            text = "Allow Unrestricted Battery",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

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
                    text = if (expandedGuide) "Hide ${deviceInfo.brandLabel} Steps" else "Show ${deviceInfo.brandLabel} Steps",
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
                        .background(tokens.surfaceElevated, shape = MaterialTheme.shapes.medium)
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
                        testFeedback = "Dual-layer keepers operational"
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
                        color = tokens.primary,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StrictBreakProtectionCard(
    deviceAdminActive: Boolean,
    isOnBreak: Boolean,
    onActivateDeviceAdmin: () -> Unit,
    onDeactivateWithAuth: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (deviceAdminActive) tokens.primary.copy(alpha = 0.45f) else tokens.border
        ),
        modifier = Modifier.testTag("strict_anti_uninstall_card")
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
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Optional Device Admin Confirmation",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (deviceAdminActive) {
                                "Adds a confirmation prompt before deactivation in Settings"
                            } else {
                                "Adds an extra confirmation step before deactivation"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (deviceAdminActive) tokens.primaryContainer else tokens.surfaceElevated,
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Text(
                        text = if (deviceAdminActive) "ACTIVE" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (deviceAdminActive) tokens.primary else tokens.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Stillness Device Admin only adds a confirmation step before deactivation. It can be deactivated at any time in Android Settings and cannot prevent force-stop or uninstall.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (!deviceAdminActive) {
                Button(
                    onClick = onActivateDeviceAdmin,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("activate_device_admin_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Enable Device Admin Prompt", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                OutlinedButton(
                    onClick = onDeactivateWithAuth,
                    enabled = !isOnBreak,
                    border = BorderStroke(1.dp, tokens.border),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("deactivate_device_admin_button")
                ) {
                    Icon(
                        imageVector = if (isOnBreak) Icons.Filled.Lock else Icons.Filled.Fingerprint,
                        contentDescription = null,
                        tint = if (isOnBreak) tokens.textDim else tokens.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = if (isOnBreak) {
                            "Disabled Here During Active Break"
                        } else {
                            "Deactivate via Fingerprint / PIN"
                        },
                        color = if (isOnBreak) tokens.textDim else tokens.textPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}


