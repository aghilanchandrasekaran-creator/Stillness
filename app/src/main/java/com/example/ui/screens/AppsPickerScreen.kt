package com.example.ui.screens

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import com.example.data.repository.InstalledAppInfo
import com.example.ui.WellnessUiState
import com.example.ui.theme.StillnessThemeTokens

@Composable
fun AppsPickerScreen(
    state: WellnessUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelectedChange: (Boolean) -> Unit,
    onToggleApp: (InstalledAppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    val filteredApps = state.filteredInstalledApps
    val selectedCount = state.monitoredApps.size

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Monitored Apps",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Only apps you select here are tracked for the ${state.settings.sessionLimitMinutes}-minute continuous limit.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (state.isSettingsLocked) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = tokens.alertContainer,
                    border = BorderStroke(1.dp, tokens.alert.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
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
                            text = "Break cooldown active: already guarded apps cannot be unguarded until the timer ends.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.alert
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apps_search_input"),
                placeholder = {
                    Text(
                        text = "Search video or social apps...",
                        color = tokens.textDim
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = tokens.textSecondary
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                tint = tokens.textSecondary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = tokens.surface,
                    unfocusedContainerColor = tokens.surface,
                    focusedBorderColor = tokens.primary,
                    unfocusedBorderColor = tokens.border,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    cursorColor = tokens.primary
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !state.showOnlySelected,
                    onClick = { onFilterSelectedChange(false) },
                    label = { Text("All (${state.installedApps.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tokens.primaryContainer,
                        selectedLabelColor = tokens.primary,
                        containerColor = tokens.surface,
                        labelColor = tokens.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = !state.showOnlySelected,
                        borderColor = tokens.border,
                        selectedBorderColor = tokens.primary
                    ),
                    modifier = Modifier.testTag("filter_all_apps")
                )
                FilterChip(
                    selected = state.showOnlySelected,
                    onClick = { onFilterSelectedChange(true) },
                    label = { Text("Guarded ($selectedCount)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tokens.primaryContainer,
                        selectedLabelColor = tokens.primary,
                        containerColor = tokens.surface,
                        labelColor = tokens.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = state.showOnlySelected,
                        borderColor = tokens.border,
                        selectedBorderColor = tokens.primary
                    ),
                    modifier = Modifier.testTag("filter_guarded_apps")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                state.isLoadingApps -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = tokens.primary)
                    }
                }
                filteredApps.isEmpty() -> {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = tokens.surface),
                        border = BorderStroke(1.dp, tokens.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Apps,
                                contentDescription = null,
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = if (state.showOnlySelected) {
                                    "No apps guarded yet"
                                } else {
                                    "No matching apps found"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (state.showOnlySelected) {
                                    "Switch to 'All' to pick specific video or social apps."
                                } else {
                                    "Try another search term."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val toggleDisabled = app.isMonitored && state.isSettingsLocked
                            InstalledAppRow(
                                app = app,
                                maxDailyOpens = state.settings.maxDailyOpens,
                                toggleEnabled = !toggleDisabled,
                                onToggle = { onToggleApp(app) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledAppRow(
    app: InstalledAppInfo,
    maxDailyOpens: Int,
    toggleEnabled: Boolean,
    onToggle: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (app.isMonitored) tokens.surfaceElevated else tokens.surface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (app.isMonitored) tokens.primary.copy(alpha = 0.45f) else tokens.border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AppIconThumbnail(drawable = app.icon, appName = app.appName)

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (app.isMonitored && maxDailyOpens > 0) {
                        "${app.dailyOpenCount}/$maxDailyOpens opens used today"
                    } else {
                        app.packageName
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (app.isMonitored && maxDailyOpens > 0 && app.dailyOpenCount >= maxDailyOpens) {
                        tokens.alert
                    } else if (app.isMonitored && maxDailyOpens > 0) {
                        tokens.primary
                    } else {
                        tokens.textDim
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = app.isMonitored,
                onCheckedChange = { onToggle() },
                enabled = toggleEnabled,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("app_toggle_${app.packageName}"),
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

@Composable
private fun AppIconThumbnail(drawable: Drawable?, appName: String) {
    val tokens = StillnessThemeTokens.colors
    val bitmap = remember(drawable) {
        runCatching { drawable?.toBitmap(width = 96, height = 96)?.asImageBitmap() }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "$appName icon",
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = appName.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.primary
            )
        }
    }
}
