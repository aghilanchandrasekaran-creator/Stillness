package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StillnessThemeTokens

@Composable
fun GrayscaleModeCard(
    grayscaleEnabled: Boolean,
    writeSecureSettingsGranted: Boolean,
    sessionLimitMinutes: Int,
    isLocked: Boolean,
    onToggleGrayscale: (Boolean) -> Unit,
    onOpenDeveloperSettings: () -> Unit,
    onRefreshPermission: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val context = LocalContext.current
    val adbCommand = "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    val statusText: String
    val statusColor = when {
        !writeSecureSettingsGranted -> tokens.alert
        grayscaleEnabled -> tokens.primary
        else -> tokens.textSecondary
    }
    val statusContainer = when {
        !writeSecureSettingsGranted -> tokens.alertContainer
        grayscaleEnabled -> tokens.primaryContainer
        else -> tokens.surfaceElevated
    }
    statusText = when {
        !writeSecureSettingsGranted -> "SETUP NEEDED"
        grayscaleEnabled -> "ON"
        else -> "READY"
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (grayscaleEnabled && writeSecureSettingsGranted) {
                tokens.primary.copy(alpha = 0.45f)
            } else {
                tokens.border
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("grayscale_mode_card")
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
                        .padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Contrast,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Grayscale Mode",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = statusContainer,
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Removes screen color inside selected apps during your ${sessionLimitMinutes}-minute usage limit so distracting feeds feel dull. Full color restores when you leave, open a payment app, or start a break. If Stillness is force-stopped while grayscale is active, colors restore on the next launch.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Grayscale Selected Apps",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = when {
                            !writeSecureSettingsGranted ->
                                "Grant one-time ADB permission below to activate hardware grayscale"
                            grayscaleEnabled ->
                                "Monochrome active automatically inside watched apps"
                            else ->
                                "Permission ready — turn on to drain color from watched apps"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
                Switch(
                    checked = grayscaleEnabled && writeSecureSettingsGranted,
                    onCheckedChange = onToggleGrayscale,
                    enabled = !isLocked && writeSecureSettingsGranted,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("grayscale_selected_apps_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.onPrimary,
                        checkedTrackColor = tokens.primary,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.surfaceElevated,
                        uncheckedBorderColor = tokens.border
                    )
                )
            }

            AnimatedVisibility(visible = !writeSecureSettingsGranted) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    HorizontalDivider(color = tokens.border)
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = tokens.surfaceElevated,
                        border = BorderStroke(1.dp, tokens.alert.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "One-Time System Color Setup",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.alert
                            )
                            Text(
                                text = "Android keeps system monochrome behind a protected setting so Stillness does not need invasive Accessibility permissions. Grant it once via ADB:",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                            Text(
                                text = "1. Enable USB Debugging in Developer Options.\n2. Connect to a computer (or Wireless Debugging) and run this command once:\n3. Return here and tap Verify Permission.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = tokens.background,
                                border = BorderStroke(1.dp, tokens.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = adbCommand,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = tokens.primary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("Stillness ADB Command", adbCommand))
                                        Toast.makeText(context, "ADB command copied", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.primary,
                                        contentColor = tokens.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("grayscale_copy_adb_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Copy Command",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenDeveloperSettings,
                                    border = BorderStroke(1.dp, tokens.border),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("grayscale_open_dev_options_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = null,
                                        tint = tokens.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Developer Opts",
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onRefreshPermission,
                                border = BorderStroke(1.dp, tokens.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("grayscale_check_permission_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = tokens.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Verify Permission",
                                    color = tokens.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = writeSecureSettingsGranted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .background(tokens.surfaceElevated, shape = MaterialTheme.shapes.small)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircleOutline,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "System color correction permission granted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
        }
    }
}
