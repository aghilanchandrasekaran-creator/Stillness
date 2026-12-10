package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Repeat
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.WellnessUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MutedSlateSage
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageMist
import com.example.ui.theme.SagePrimary
import com.example.ui.theme.SoftRoseError
import com.example.ui.theme.SubtleDimText
import com.example.ui.theme.TerracottaAlert
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.WarmOffWhite
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: WellnessUiState,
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
    onToggleLockSettingsDuringBreak: (Boolean) -> Unit,
    onTestBreak: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            containerColor = ObsidianElevated,
            titleContentColor = WarmOffWhite,
            textContentColor = MutedSlateSage,
            title = { Text("Clear Break History?") },
            text = { Text("This deletes your local eye-rest break logs from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearHistory()
                    showClearDialog = false
                }) {
                    Text("Clear", color = SoftRoseError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = SagePrimary)
                }
            }
        )
    }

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
            item {
                Column {
                    Text(
                        text = "Break & Guard Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = WarmOffWhite
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Customize session limits, break cooldown periods, and your eye-rest reminder.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSlateSage
                    )
                }
            }

            if (locked) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = TerracottaContainer,
                        border = BorderStroke(1.dp, TerracottaAlert.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = TerracottaAlert,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Strict guard active: timer and lock settings are frozen until your break finishes.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TerracottaAlert
                            )
                        }
                    }
                }
            }

            // 1. Continuous Usage Limit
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = SagePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Continuous Usage Limit",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = WarmOffWhite
                                )
                            }
                            Text(
                                text = "${settings.sessionLimitMinutes} min",
                                style = MaterialTheme.typography.titleLarge,
                                color = SagePrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("session_limit_value")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Automatically exits to Home after this much uninterrupted use of a watched app.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlateSage
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(5, 10, 15, 20, 30, 45, 60).forEach { preset ->
                                PresetChip(
                                    label = "${preset}m",
                                    selected = settings.sessionLimitMinutes == preset,
                                    enabled = !locked,
                                    onClick = {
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
                                value = settings.sessionLimitMinutes.toFloat().coerceIn(1f, 90f),
                                onValueChange = {
                                    focusManager.clearFocus()
                                    onUpdateSessionLimit(it.roundToInt())
                                },
                                valueRange = 1f..90f,
                                enabled = !locked,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = SagePrimary,
                                    activeTrackColor = SagePrimary,
                                    inactiveTrackColor = ObsidianBorder
                                )
                            )
                            MinuteNumberBox(
                                value = settings.sessionLimitMinutes,
                                min = 1,
                                max = 480,
                                enabled = !locked,
                                onValueCommit = onUpdateSessionLimit,
                                testTag = "session_limit_input"
                            )
                        }
                    }
                }
            }

            // 2. Break Cooldown Duration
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
                            Text(
                                text = "Break Cooldown Duration",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarmOffWhite,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            )
                            Text(
                                text = "${settings.breakDurationMinutes} min",
                                style = MaterialTheme.typography.titleLarge,
                                color = SagePrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("break_duration_value")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Strict unskippable rest period before watched apps can be reopened.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlateSage
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(1, 3, 5, 10, 15).forEach { preset ->
                                PresetChip(
                                    label = "${preset}m",
                                    selected = settings.breakDurationMinutes == preset,
                                    enabled = !locked,
                                    onClick = {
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
                                value = settings.breakDurationMinutes.toFloat().coerceIn(1f, 30f),
                                onValueChange = {
                                    focusManager.clearFocus()
                                    onUpdateBreakDuration(it.roundToInt())
                                },
                                valueRange = 1f..30f,
                                enabled = !locked,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = SagePrimary,
                                    activeTrackColor = SagePrimary,
                                    inactiveTrackColor = ObsidianBorder
                                )
                            )
                            MinuteNumberBox(
                                value = settings.breakDurationMinutes,
                                min = 1,
                                max = 180,
                                enabled = !locked,
                                onValueCommit = onUpdateBreakDuration,
                                testTag = "break_duration_input"
                            )
                        }
                    }
                }
            }

            // 3. Grace Reset Window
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
                            Text(
                                text = "Away Reset Grace Window",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarmOffWhite,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            )
                            Text(
                                text = "${settings.graceResetSeconds}s",
                                style = MaterialTheme.typography.titleMedium,
                                color = SagePrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "How long you must stay out of watched apps before the continuous timer resets.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlateSage
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(15, 30, 60, 120).forEach { preset ->
                                PresetChip(
                                    label = "${preset}s",
                                    selected = settings.graceResetSeconds == preset,
                                    enabled = !locked,
                                    onClick = { onUpdateGraceReset(preset) },
                                    testTag = "grace_preset_$preset"
                                )
                            }
                        }
                    }
                }
            }

            // 3b. Daily App Open Limit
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Repeat,
                                    contentDescription = null,
                                    tint = SagePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Daily App Open Limit",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = WarmOffWhite
                                )
                            }
                            Text(
                                text = if (settings.maxDailyOpens == 0) {
                                    "Unlimited"
                                } else {
                                    "${settings.maxDailyOpens}x / day"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = SagePrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("max_daily_opens_value")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Opening a watched app starts the session timer; reopening within that period doesn't count. Once the timer ends, it counts as 1 open.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlateSage
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PresetChip(
                                label = "Unlimited",
                                selected = settings.maxDailyOpens == 0,
                                enabled = !locked,
                                onClick = { onUpdateMaxDailyOpens(0) },
                                testTag = "opens_preset_0"
                            )
                            listOf(1, 2, 3, 5, 8, 10).forEach { preset ->
                                PresetChip(
                                    label = "${preset}x",
                                    selected = settings.maxDailyOpens == preset,
                                    enabled = !locked,
                                    onClick = { onUpdateMaxDailyOpens(preset) },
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
                                    onUpdateMaxDailyOpens((settings.maxDailyOpens - 1).coerceAtLeast(0))
                                },
                                enabled = !locked && settings.maxDailyOpens > 0,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("opens_decrement_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "Decrease open limit",
                                    tint = SagePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Slider(
                                value = settings.maxDailyOpens.toFloat(),
                                onValueChange = { onUpdateMaxDailyOpens(it.roundToInt()) },
                                valueRange = 0f..20f,
                                enabled = !locked,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = SagePrimary,
                                    activeTrackColor = SagePrimary,
                                    inactiveTrackColor = ObsidianBorder
                                )
                            )
                            OutlinedButton(
                                onClick = {
                                    onUpdateMaxDailyOpens((settings.maxDailyOpens + 1).coerceAtMost(50))
                                },
                                enabled = !locked && settings.maxDailyOpens < 50,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("opens_increment_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Increase open limit",
                                    tint = SagePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (state.monitoredApps.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onResetDailyOpenCounts,
                                enabled = !locked,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reset_open_counts_button")
                            ) {
                                Text(
                                    text = "Reset Today's Open Counts",
                                    color = MutedSlateSage,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 4. Custom Eye-Rest Reminder Text
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = SagePrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Reminder Message",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarmOffWhite
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draftReminder,
                            onValueChange = { draftReminder = it },
                            enabled = !locked,
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reminder_message_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianElevated,
                                unfocusedContainerColor = ObsidianElevated,
                                focusedBorderColor = SagePrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = WarmOffWhite,
                                unfocusedTextColor = WarmOffWhite,
                                cursorColor = SagePrimary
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
                                border = BorderStroke(1.dp, ObsidianBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Reset Default",
                                    color = MutedSlateSage,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = { onUpdateReminderMessage(draftReminder) },
                                enabled = !locked && draftReminder.isNotBlank() && draftReminder != settings.reminderMessage,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SagePrimary,
                                    contentColor = OledBlack
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_reminder_button")
                            ) {
                                Text(
                                    text = "Save Message",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 14.dp))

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
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                tint = SagePrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Security & Alerts",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarmOffWhite
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        SettingToggleRow(
                            title = "Lock Settings During Active Break",
                            subtitle = "Prevents editing limits or unguarding apps mid-break",
                            checked = settings.lockSettingsDuringBreak,
                            enabled = !locked,
                            onCheckedChange = onToggleLockSettingsDuringBreak
                        )
                        HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 10.dp))
                        SettingToggleRow(
                            title = "Live Session Timer Notification",
                            subtitle = "Show silent countdown while watching selected apps",
                            checked = settings.showLiveTimerNotification,
                            enabled = true,
                            onCheckedChange = onToggleLiveTimerNotification
                        )
                        HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 10.dp))
                        SettingToggleRow(
                            title = "Gentle Vibration on Break",
                            subtitle = "Tactile alert when session limit is reached",
                            checked = settings.vibrateOnBreak,
                            enabled = true,
                            onCheckedChange = onToggleVibrateOnBreak
                        )
                        HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 10.dp))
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
                            enabled = !state.liveState.isOnBreak,
                            border = BorderStroke(1.dp, SagePrimary.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_break_button")
                        ) {
                            Text(
                                text = "Test Break Alert & Overlay (15s)",
                                color = SagePrimary
                            )
                        }
                    }
                }
            }

            // 6. Privacy & Data Card
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = ObsidianElevated),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "On-Device Privacy Guarantee",
                            style = MaterialTheme.typography.titleMedium,
                            color = WarmOffWhite
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Stillness requests zero internet permissions, disables cloud/ADB backups, never reads screen text, and secures the break lock screen against screenshots.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlateSage
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showClearDialog = true },
                            enabled = state.recentBreaks.isNotEmpty(),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = if (state.recentBreaks.isNotEmpty()) SoftRoseError else SubtleDimText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Clear Local Break History",
                                color = if (state.recentBreaks.isNotEmpty()) SoftRoseError else SubtleDimText
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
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
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = SageContainer,
            selectedLabelColor = SagePrimary,
            containerColor = ObsidianElevated,
            labelColor = SageMist
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = ObsidianBorder,
            selectedBorderColor = SagePrimary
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
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = WarmOffWhite
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlateSage
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.minimumInteractiveComponentSize(),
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

@Composable
private fun MinuteNumberBox(
    value: Int,
    min: Int,
    max: Int,
    enabled: Boolean,
    onValueCommit: (Int) -> Unit,
    testTag: String
) {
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
        color = ObsidianElevated,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !enabled -> ObsidianBorder.copy(alpha = 0.5f)
                isFocused -> SagePrimary
                else -> ObsidianBorder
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
                cursorBrush = SolidColor(SagePrimary),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    color = if (enabled) WarmOffWhite else MutedSlateSage,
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
                color = MutedSlateSage,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
