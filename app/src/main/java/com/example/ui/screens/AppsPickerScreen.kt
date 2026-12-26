package com.example.ui.screens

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.InstalledAppInfo
import com.example.ui.WellnessUiState
import com.example.ui.components.ElasticScrollContainer
import com.example.ui.components.rememberPremiumFlingBehavior
import com.example.ui.theme.StillnessThemeTokens
import kotlinx.coroutines.launch

@Composable
fun AppsPickerScreen(
    state: WellnessUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelectedChange: (Boolean) -> Unit,
    onToggleApp: (InstalledAppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    val density = LocalDensity.current
    val filteredApps = state.filteredInstalledApps
    val selectedCount = state.monitoredApps.size
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }
    val flingBehavior = rememberPremiumFlingBehavior()

    val compactStartPx = remember(density) { with(density) { 104.dp.toPx() } }
    val compactFadeRangePx = remember(density) { with(density) { 56.dp.toPx() } }
    val compactSlidePx = remember(density) { with(density) { 10.dp.toPx() } }

    // Boolean flips at most once across threshold so scrolling never recomposes the list
    val showCompactInteractive by remember(listState, compactStartPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > compactStartPx
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            ElasticScrollContainer(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    flingBehavior = flingBehavior,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 12.dp,
                        bottom = 24.dp
                    )
                ) {
                    // Header lives inside LazyColumn for 1:1 native drag momentum anywhere on screen
                    item(key = "apps_expanded_header", contentType = "screen_header") {
                        ExpandedMonitoredHeader(
                            sessionLimitMinutes = state.settings.sessionLimitMinutes,
                            isSettingsLocked = state.isSettingsLocked,
                            searchQuery = state.searchQuery,
                            allCount = state.installedApps.size,
                            selectedCount = selectedCount,
                            showOnlySelected = state.showOnlySelected,
                            searchFocusRequester = searchFocusRequester,
                            onSearchQueryChange = onSearchQueryChange,
                            onFilterSelectedChange = onFilterSelectedChange
                        )
                    }

                    when {
                        state.isLoadingApps -> {
                            item(key = "apps_loading", contentType = "loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = tokens.primary)
                                }
                            }
                        }
                        filteredApps.isEmpty() -> {
                            item(key = "apps_empty", contentType = "empty_state") {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = tokens.surface),
                                    border = BorderStroke(1.dp, tokens.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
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
                        }
                        else -> {
                            items(
                                items = filteredApps,
                                key = { it.packageName },
                                contentType = { "installed_app" }
                            ) { app ->
                                val isDailyLimitReached = state.settings.maxDailyOpens > 0 &&
                                    app.dailyOpenCount >= state.settings.maxDailyOpens
                                val toggleDisabled = app.isMonitored &&
                                    (state.isSettingsLocked || isDailyLimitReached)
                                Box(modifier = Modifier.animateItem()) {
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

            // Static pinned compact bar overlaid strictly via GPU graphicsLayer (zero relayout per frame)
            if (showCompactInteractive) {
                CompactMonitoredHeaderBar(
                    selectedCount = selectedCount,
                    showOnlySelected = state.showOnlySelected,
                    onFilterSelectedChange = onFilterSelectedChange,
                    onExpandAndSearch = {
                        coroutineScope.launch {
                            listState.animateScrollToItem(0)
                            runCatching { searchFocusRequester.requestFocus() }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            val scrollY = if (listState.firstVisibleItemIndex == 0) {
                                listState.firstVisibleItemScrollOffset.toFloat()
                            } else {
                                compactStartPx + compactFadeRangePx
                            }
                            val progress = ((scrollY - compactStartPx) / compactFadeRangePx)
                                .coerceIn(0f, 1f)
                            alpha = progress
                            translationY = (1f - progress) * -compactSlidePx
                        }
                )
            }
        }
    }
}

@Composable
private fun ExpandedMonitoredHeader(
    sessionLimitMinutes: Int,
    isSettingsLocked: Boolean,
    searchQuery: String,
    allCount: Int,
    selectedCount: Int,
    showOnlySelected: Boolean,
    searchFocusRequester: FocusRequester,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelectedChange: (Boolean) -> Unit
) {
    val tokens = StillnessThemeTokens.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp)
    ) {
        Text(
            text = "Monitored Apps",
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Only apps you select here are tracked for the $sessionLimitMinutes-minute continuous limit.",
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (isSettingsLocked) {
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
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(searchFocusRequester)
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
                if (searchQuery.isNotEmpty()) {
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
                selected = !showOnlySelected,
                onClick = { onFilterSelectedChange(false) },
                label = {
                    Text(
                        text = "All ($allCount)",
                        maxLines = 1,
                        softWrap = false
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = tokens.primaryContainer,
                    selectedLabelColor = tokens.primary,
                    containerColor = tokens.surface,
                    labelColor = tokens.textSecondary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = !showOnlySelected,
                    borderColor = tokens.border,
                    selectedBorderColor = tokens.primary
                ),
                modifier = Modifier.testTag("filter_all_apps")
            )
            FilterChip(
                selected = showOnlySelected,
                onClick = { onFilterSelectedChange(true) },
                label = {
                    Text(
                        text = "Guarded ($selectedCount)",
                        maxLines = 1,
                        softWrap = false
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = tokens.primaryContainer,
                    selectedLabelColor = tokens.primary,
                    containerColor = tokens.surface,
                    labelColor = tokens.textSecondary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = showOnlySelected,
                    borderColor = tokens.border,
                    selectedBorderColor = tokens.primary
                ),
                modifier = Modifier.testTag("filter_guarded_apps")
            )
        }
    }
}

@Composable
private fun CompactMonitoredHeaderBar(
    selectedCount: Int,
    showOnlySelected: Boolean,
    onFilterSelectedChange: (Boolean) -> Unit,
    onExpandAndSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.surface.copy(alpha = 0.97f))
            .testTag("apps_compact_header")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Monitored Apps",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Surface(
                shape = CircleShape,
                color = if (selectedCount > 0) tokens.primaryContainer else tokens.surfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selectedCount > 0) tokens.primary.copy(alpha = 0.5f) else tokens.border
                ),
                onClick = { onFilterSelectedChange(!showOnlySelected) },
                modifier = Modifier.testTag("apps_compact_guarded_pill")
            ) {
                Text(
                    text = if (showOnlySelected) "Guarded ($selectedCount)" else "$selectedCount guarded",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selectedCount > 0) tokens.primary else tokens.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }

            IconButton(
                onClick = onExpandAndSearch,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("apps_compact_search_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Expand search",
                    tint = tokens.primary
                )
            }
        }
        HorizontalDivider(color = tokens.border, thickness = 1.dp)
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
            AppIconThumbnail(iconBitmap = app.iconBitmap, appName = app.appName)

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

            if (app.isMonitored && !toggleEnabled) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Locked during active break",
                    tint = tokens.alert,
                    modifier = Modifier.size(16.dp)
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
                    disabledCheckedThumbColor = tokens.onPrimary.copy(alpha = 0.72f),
                    disabledCheckedTrackColor = tokens.primary.copy(alpha = 0.42f),
                    uncheckedThumbColor = tokens.textSecondary,
                    uncheckedTrackColor = tokens.surfaceElevated,
                    uncheckedBorderColor = tokens.border
                )
            )
        }
    }
}

@Composable
private fun AppIconThumbnail(iconBitmap: ImageBitmap?, appName: String) {
    val tokens = StillnessThemeTokens.colors
    if (iconBitmap != null) {
        Image(
            bitmap = iconBitmap,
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
