package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.WebBlockMode
import com.example.data.local.WebRuleEntity
import com.example.ui.WebUiState
import com.example.ui.components.SettingsStyleCollapsingScaffold
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StillnessThemeTokens
import kotlin.math.roundToInt

private val WEB_QUICK_PRESETS = listOf(
    "youtube.com",
    "instagram.com",
    "x.com",
    "reddit.com",
    "tiktok.com",
    "facebook.com"
)
private val WEB_SESSION_PRESETS = listOf(5, 10, 15, 20, 30, 45)
private val WEB_BREAK_PRESETS = listOf(1, 3, 5, 10, 15)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebGuardScreen(
    state: WebUiState,
    onToggleWebGuard: (Boolean) -> Unit,
    onRequestVpnConsent: () -> Unit,
    onAddWebRule: (String, WebBlockMode, (Boolean) -> Unit) -> Unit,
    onToggleRuleEnabled: (String, Boolean) -> Unit,
    onUpdateRuleMode: (String, WebBlockMode) -> Unit,
    onDeleteRule: (String) -> Unit,
    onUpdateWebSessionLimit: (Int) -> Unit,
    onUpdateWebBreakDuration: (Int) -> Unit,
    onStartManualWebSession: (WebRuleEntity) -> Unit,
    onOpenNetworkSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    val live = state.webLiveState
    val locked = state.isWebSettingsLocked
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current

    var linkInput by remember { mutableStateOf("") }
    var selectedNewMode by remember { mutableStateOf(WebBlockMode.ALWAYS_BLOCK) }
    var inputError by remember { mutableStateOf<String?>(null) }
    var showTimersEditor by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val activeRulesCount = remember(state.webRules) {
        state.webRules.count { it.isEnabled }
    }
    val todayKey = state.todayDateKey
    val todayAttemptsCount = remember(state.webRules, todayKey) {
        state.webRules.sumOf { rule ->
            if (todayKey.isEmpty() || rule.lastAttemptDate == todayKey) rule.blockedAttemptsToday else 0
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background),
        contentAlignment = Alignment.TopCenter
    ) {
        SettingsStyleCollapsingScaffold(
            title = "Web & Link Guard",
            subtitle = "$activeRulesCount active rules • $todayAttemptsCount blocked today",
            listState = listState,
            horizontalPadding = 20.dp,
            verticalSpacing = 16.dp,
            bottomPadding = 24.dp,
            compactTrailing = {
                val pillActive = state.isWebGuardEnabled && live.isVpnRunning
                Surface(
                    shape = CircleShape,
                    color = if (live.isOnWebBreak) tokens.alertContainer else if (pillActive) tokens.primaryContainer else tokens.surfaceElevated,
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Text(
                        text = when {
                            live.isOnWebBreak -> "LOCKED"
                            pillActive -> "ACTIVE"
                            state.isWebGuardEnabled -> "SETUP"
                            else -> "PAUSED"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (live.isOnWebBreak) tokens.alert else if (pillActive) tokens.primary else tokens.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            },
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            // 1. Header & Web Shield Master Card
            item(key = "web_header_card", contentType = "web_status") {
                WebShieldStatusCard(
                    state = state,
                    activeRulesCount = activeRulesCount,
                    todayAttemptsCount = todayAttemptsCount,
                    onToggleWebGuard = { enable ->
                        if (enable && !state.isVpnConsentGranted) {
                            onRequestVpnConsent()
                        } else {
                            onToggleWebGuard(enable)
                        }
                    },
                    onRequestVpnConsent = onRequestVpnConsent,
                    onOpenNetworkSettings = onOpenNetworkSettings
                )
            }

            // 2. Paste Website Link Card
            item(key = "web_paste_card") {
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
                                imageVector = Icons.Filled.AddLink,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Paste Website or Link",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "DNS filtering blocks or times the whole domain; URL paths (like /shorts or /reels) are not supported.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = linkInput,
                            onValueChange = {
                                linkInput = it
                                inputError = null
                            },
                            placeholder = {
                                Text(
                                    text = "youtube.com or x.com",
                                    color = tokens.textDim
                                )
                            },
                            singleLine = true,
                            isError = inputError != null,
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (linkInput.isNotEmpty()) {
                                        IconButton(onClick = {
                                            linkInput = ""
                                            inputError = null
                                        }) {
                                            Icon(
                                                imageVector = Icons.Filled.Clear,
                                                contentDescription = "Clear link",
                                                tint = tokens.textSecondary
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            val clip = clipboardManager.getText()?.text.orEmpty().trim()
                                            if (clip.isNotEmpty()) {
                                                linkInput = clip
                                                inputError = null
                                            }
                                        },
                                        modifier = Modifier.testTag("paste_web_link_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentPaste,
                                            contentDescription = "Paste from clipboard",
                                            tint = tokens.primary
                                        )
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    onAddWebRule(linkInput, selectedNewMode) { added ->
                                        if (added) {
                                            linkInput = ""
                                            inputError = null
                                            if (!state.isWebGuardEnabled) {
                                                if (!state.isVpnConsentGranted) {
                                                    onRequestVpnConsent()
                                                } else {
                                                    onToggleWebGuard(true)
                                                }
                                            }
                                        } else {
                                            inputError = "Enter a valid website domain (e.g. reddit.com)"
                                        }
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("web_link_input"),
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

                        if (inputError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = inputError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.error
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WebModeChip(
                                label = "Always Block",
                                selected = selectedNewMode == WebBlockMode.ALWAYS_BLOCK,
                                onClick = { selectedNewMode = WebBlockMode.ALWAYS_BLOCK },
                                modifier = Modifier.weight(1f),
                                testTag = "new_rule_always_block_chip"
                            )
                            WebModeChip(
                                label = "Timed (${state.webSessionLimitMinutes}m)",
                                selected = selectedNewMode == WebBlockMode.TIMED_ACCESS,
                                onClick = { selectedNewMode = WebBlockMode.TIMED_ACCESS },
                                modifier = Modifier.weight(1f),
                                testTag = "new_rule_timed_chip"
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onAddWebRule(linkInput, selectedNewMode) { added ->
                                    if (added) {
                                        linkInput = ""
                                        inputError = null
                                        if (!state.isWebGuardEnabled) {
                                            if (!state.isVpnConsentGranted) {
                                                onRequestVpnConsent()
                                            } else {
                                                onToggleWebGuard(true)
                                            }
                                        }
                                    } else {
                                        inputError = "Enter a valid website domain (e.g. reddit.com)"
                                    }
                                }
                            },
                            enabled = linkInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_web_rule_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primary,
                                contentColor = tokens.onPrimary
                            ),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text("Add to Web Guard", style = MaterialTheme.typography.labelLarge)
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Quick Add Sites",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WEB_QUICK_PRESETS.forEach { domain ->
                                val alreadyAdded = state.webRules.any { it.domain == domain }
                                FilterChip(
                                    selected = alreadyAdded,
                                    enabled = !(alreadyAdded && locked),
                                    onClick = {
                                        if (alreadyAdded) {
                                            if (!locked) {
                                                onDeleteRule(domain)
                                            }
                                        } else {
                                            onAddWebRule(domain, selectedNewMode) { added ->
                                                if (added && !state.isWebGuardEnabled) {
                                                    if (!state.isVpnConsentGranted) {
                                                        onRequestVpnConsent()
                                                    } else {
                                                        onToggleWebGuard(true)
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = domain,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = tokens.primaryContainer,
                                        selectedLabelColor = tokens.primary,
                                        containerColor = tokens.surfaceElevated,
                                        labelColor = tokens.textSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = !(alreadyAdded && locked),
                                        selected = alreadyAdded,
                                        borderColor = tokens.border,
                                        selectedBorderColor = tokens.primary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 3. Web Timer & Break Settings (Collapsible)
            item(key = "web_timers_card") {
                WebTimersCard(
                    expanded = showTimersEditor,
                    onToggleExpand = { showTimersEditor = !showTimersEditor },
                    sessionLimitMinutes = state.webSessionLimitMinutes,
                    breakDurationMinutes = state.webBreakDurationMinutes,
                    locked = locked,
                    onUpdateSessionLimit = onUpdateWebSessionLimit,
                    onUpdateBreakDuration = onUpdateWebBreakDuration
                )
            }

            // 4. Rules List Header
            item(key = "web_rules_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Protected Websites (${state.webRules.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    if (live.lastBlockedLabel != null) {
                        Text(
                            text = "Last blocked: ${live.lastBlockedLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.alert
                        )
                    }
                }
            }

            if (state.webRules.isEmpty()) {
                item(key = "web_rules_empty") {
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
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "No websites added yet. Paste any site link above or tap a quick-add domain to block or limit it.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(
                    items = state.webRules,
                    key = { it.domain },
                    contentType = { "web_rule" }
                ) { rule ->
                    Box(modifier = Modifier.animateItem()) {
                        WebRuleRowCard(
                            rule = rule,
                            attemptsToday = if (todayKey.isEmpty() || rule.lastAttemptDate == todayKey) {
                                rule.blockedAttemptsToday
                            } else {
                                0
                            },
                            isCurrentlyActiveTimed = live.activeDomain == rule.domain,
                            isOnWebBreak = live.isOnWebBreak,
                            locked = locked,
                            onToggleEnabled = { onToggleRuleEnabled(rule.domain, it) },
                            onCycleMode = {
                                val next = if (rule.modeEnum == WebBlockMode.ALWAYS_BLOCK) {
                                    WebBlockMode.TIMED_ACCESS
                                } else {
                                    WebBlockMode.ALWAYS_BLOCK
                                }
                                onUpdateRuleMode(rule.domain, next)
                            },
                            onStartTimedSession = { onStartManualWebSession(rule) },
                            onDelete = { onDeleteRule(rule.domain) }
                        )
                    }
                }
            }

            // 5. Private DNS & GPay-Safe Transparency Note
            item(key = "web_privacy_note") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = tokens.surfaceElevated),
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Safe Local DNS Filtering",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Stillness blocks or times websites on-device via a local DNS VPN without Accessibility permissions—keeping Google Pay and banking safe. If a blocked site still loads in Chrome, open Chrome Settings -> Privacy & security -> Use secure DNS and turn it Off, and set Android Private DNS to Off.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenNetworkSettings,
                            border = BorderStroke(1.dp, tokens.border),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SettingsEthernet,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Open Network & Private DNS Settings",
                                color = tokens.primary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item(key = "web_bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun WebShieldStatusCard(
    state: WebUiState,
    activeRulesCount: Int,
    todayAttemptsCount: Int,
    onToggleWebGuard: (Boolean) -> Unit,
    onRequestVpnConsent: () -> Unit,
    onOpenNetworkSettings: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val live = state.webLiveState
    val strictPrivateDnsHost = live.privateDnsServerName?.takeIf { it.isNotBlank() }

    val statusLabel = when {
        live.isOnWebBreak -> "WEB COOLDOWN LOCK"
        state.isWebGuardEnabled && !state.isVpnConsentGranted -> "VPN CONSENT NEEDED"
        state.isWebGuardEnabled && strictPrivateDnsHost != null -> "PRIVATE DNS BYPASS"
        state.isWebGuardEnabled && live.isVpnRunning -> "SHIELD ACTIVE"
        state.isWebGuardEnabled -> "STARTING SHIELD"
        else -> "SHIELD PAUSED"
    }
    val isAlert = live.isOnWebBreak ||
        (state.isWebGuardEnabled && !state.isVpnConsentGranted) ||
        (state.isWebGuardEnabled && strictPrivateDnsHost != null)
    val badgeBg = if (isAlert) tokens.alertContainer else tokens.primaryContainer
    val badgeFg = if (isAlert) tokens.alert else tokens.primary

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (live.isOnWebBreak) Icons.Filled.Lock else Icons.Filled.Shield,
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

                Switch(
                    checked = state.isWebGuardEnabled,
                    onCheckedChange = onToggleWebGuard,
                    enabled = !state.isWebSettingsLocked,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("web_guard_master_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.onPrimary,
                        checkedTrackColor = tokens.primary,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.surfaceElevated,
                        uncheckedBorderColor = tokens.border
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Web & Link Guard",
                style = MaterialTheme.typography.headlineSmall,
                color = tokens.textPrimary
            )
            Text(
                text = if (live.isVpnRunning) {
                    "$activeRulesCount active rules • $todayAttemptsCount blocks • ${live.queriesProcessed} DNS checks"
                } else {
                    "$activeRulesCount active rules • $todayAttemptsCount blocks today • ${state.webSessionLimitMinutes}m limit / ${state.webBreakDurationMinutes}m break"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )

            if (state.isWebGuardEnabled && !state.isVpnConsentGranted) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onRequestVpnConsent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("grant_vpn_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    ),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("Enable Local VPN Shield", style = MaterialTheme.typography.labelLarge)
                }
            }

            if (state.isWebGuardEnabled && state.isVpnConsentGranted && strictPrivateDnsHost != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = tokens.alertContainer,
                    border = BorderStroke(1.dp, tokens.alert.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Private DNS ($strictPrivateDnsHost) is bypassing Web Guard",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.alert
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Android sends encrypted DNS directly to $strictPrivateDnsHost. Set Private DNS to Off in Network Settings so Stillness can block websites.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenNetworkSettings,
                            border = BorderStroke(1.dp, tokens.alert),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_private_dns_button")
                        ) {
                            Text(
                                text = "Open Private DNS Settings",
                                color = tokens.alert
                            )
                        }
                    }
                }
            }

            if (live.isOnWebBreak) {
                Spacer(modifier = Modifier.height(14.dp))
                val mins = live.breakRemainingSeconds / 60
                val secs = live.breakRemainingSeconds % 60
                val progress by animateFloatAsState(
                    targetValue = (live.breakRemainingSeconds.toFloat() / live.breakTotalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
                    animationSpec = spring(),
                    label = "webBreakProgress"
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = tokens.primaryContainer,
                    border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "BREAK COOLDOWN • ${live.breakReasonLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.primary
                            )
                            Text(
                                text = String.format("%02d:%02d", mins, secs),
                                style = MaterialTheme.typography.displaySmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Timed websites stay locked until cooldown ends",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.primarySoftText
                            )
                        }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxSize(),
                                color = tokens.primary,
                                trackColor = tokens.border,
                                strokeWidth = 5.dp,
                                strokeCap = StrokeCap.Round
                            )
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            } else if (live.activeDomain != null && live.activeLabel != null) {
                Spacer(modifier = Modifier.height(14.dp))
                val rem = (live.sessionLimitSeconds - live.elapsedSeconds).coerceAtLeast(0)
                val mins = rem / 60
                val secs = rem % 60
                val progress by animateFloatAsState(
                    targetValue = (live.elapsedSeconds.toFloat() / live.sessionLimitSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
                    animationSpec = spring(),
                    label = "webSessionProgress"
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = tokens.surfaceElevated,
                    border = BorderStroke(1.dp, tokens.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE WEB TIMER • ${live.activeLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.primary
                            )
                            Text(
                                text = String.format("%02d:%02d", mins, secs),
                                style = MaterialTheme.typography.displaySmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Whole-domain timer runs while active",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxSize(),
                                color = tokens.primary,
                                trackColor = tokens.border,
                                strokeWidth = 5.dp,
                                strokeCap = StrokeCap.Round
                            )
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = null,
                                tint = tokens.primarySoftText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebTimersCard(
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    sessionLimitMinutes: Int,
    breakDurationMinutes: Int,
    locked: Boolean,
    onUpdateSessionLimit: (Int) -> Unit,
    onUpdateBreakDuration: (Int) -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val focusManager = LocalFocusManager.current

    var isDraggingSession by remember { mutableStateOf(false) }
    var sliderSession by remember(sessionLimitMinutes) {
        mutableFloatStateOf(sessionLimitMinutes.toFloat().coerceIn(1f, 90f))
    }
    val displayedSession = if (isDraggingSession) sliderSession.roundToInt() else sessionLimitMinutes

    var isDraggingBreak by remember { mutableStateOf(false) }
    var sliderBreak by remember(breakDurationMinutes) {
        mutableFloatStateOf(breakDurationMinutes.toFloat().coerceIn(1f, 30f))
    }
    val displayedBreak = if (isDraggingBreak) sliderBreak.roundToInt() else breakDurationMinutes

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onToggleExpand)
                    .testTag("web_timers_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Website Timer & Break",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "$displayedSession min limit • $displayedBreak min cooldown",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse timers" else "Expand timers",
                    tint = tokens.textSecondary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = tokens.border)
                    Spacer(modifier = Modifier.height(14.dp))

                    // Timed Site Session Limit
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Timed Site Limit",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "$displayedSession min",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WEB_SESSION_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = displayedSession == preset,
                                enabled = !locked,
                                onClick = {
                                    isDraggingSession = false
                                    focusManager.clearFocus()
                                    onUpdateSessionLimit(preset)
                                },
                                label = { Text("${preset}m", maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tokens.primaryContainer,
                                    selectedLabelColor = tokens.primary,
                                    containerColor = tokens.surfaceElevated,
                                    labelColor = tokens.textSecondary
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Slider(
                            value = if (isDraggingSession) sliderSession else sessionLimitMinutes.toFloat().coerceIn(1f, 90f),
                            onValueChange = {
                                isDraggingSession = true
                                sliderSession = it
                            },
                            onValueChangeFinished = {
                                val committed = sliderSession.roundToInt()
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
                        WebMinuteBox(
                            value = displayedSession,
                            min = 1,
                            max = 480,
                            enabled = !locked,
                            onCommit = {
                                isDraggingSession = false
                                onUpdateSessionLimit(it)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Web Break Cooldown Duration
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Web Break Cooldown",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "$displayedBreak min",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WEB_BREAK_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = displayedBreak == preset,
                                enabled = !locked,
                                onClick = {
                                    isDraggingBreak = false
                                    focusManager.clearFocus()
                                    onUpdateBreakDuration(preset)
                                },
                                label = { Text("${preset}m", maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tokens.primaryContainer,
                                    selectedLabelColor = tokens.primary,
                                    containerColor = tokens.surfaceElevated,
                                    labelColor = tokens.textSecondary
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Slider(
                            value = if (isDraggingBreak) sliderBreak else breakDurationMinutes.toFloat().coerceIn(1f, 30f),
                            onValueChange = {
                                isDraggingBreak = true
                                sliderBreak = it
                            },
                            onValueChangeFinished = {
                                val committed = sliderBreak.roundToInt()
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
                        WebMinuteBox(
                            value = displayedBreak,
                            min = 1,
                            max = 180,
                            enabled = !locked,
                            onCommit = {
                                isDraggingBreak = false
                                onUpdateBreakDuration(it)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebRuleRowCard(
    rule: WebRuleEntity,
    attemptsToday: Int,
    isCurrentlyActiveTimed: Boolean,
    isOnWebBreak: Boolean,
    locked: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onCycleMode: () -> Unit,
    onStartTimedSession: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val mode = rule.modeEnum

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(
            1.dp,
            if (isCurrentlyActiveTimed) tokens.primary else tokens.border
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (mode == WebBlockMode.ALWAYS_BLOCK) tokens.alertContainer else tokens.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (mode == WebBlockMode.ALWAYS_BLOCK) Icons.Filled.Block else Icons.Filled.Public,
                            contentDescription = null,
                            tint = if (mode == WebBlockMode.ALWAYS_BLOCK) tokens.alert else tokens.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = rule.domain,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = rule.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    enabled = !locked || !rule.isEnabled,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.onPrimary,
                        checkedTrackColor = tokens.primary,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.surfaceElevated,
                        uncheckedBorderColor = tokens.border
                    )
                )
                IconButton(
                    onClick = onDelete,
                    enabled = !locked,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Remove ${rule.label}",
                        tint = if (locked) tokens.textDim else tokens.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tokens.surfaceElevated,
                    border = BorderStroke(1.dp, tokens.border),
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = !locked, onClick = onCycleMode)
                ) {
                    Text(
                        text = if (mode == WebBlockMode.ALWAYS_BLOCK) {
                            "Mode: Always Block (tap to switch)"
                        } else {
                            "Mode: Timed + Break (tap to switch)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.primarySoftText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                if (mode == WebBlockMode.TIMED_ACCESS && rule.isEnabled && !isOnWebBreak && !isCurrentlyActiveTimed) {
                    TextButton(
                        onClick = onStartTimedSession,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            tint = tokens.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Start Timer", color = tokens.primary)
                    }
                } else {
                    Text(
                        text = "$attemptsToday today",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textDim
                    )
                }
            }
        }
    }
}

@Composable
private fun WebModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val tokens = StillnessThemeTokens.colors
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) tokens.primaryContainer else tokens.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) tokens.primary else tokens.border),
        modifier = modifier
            .height(44.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) tokens.primary else tokens.textSecondary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun WebMinuteBox(
    value: Int,
    min: Int,
    max: Int,
    enabled: Boolean,
    onCommit: (Int) -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val focusManager = LocalFocusManager.current
    var text by remember(value) { mutableStateOf(value.toString()) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(value) {
        if (!isFocused && text != value.toString()) {
            text = value.toString()
        }
    }

    fun commit() {
        val parsed = text.toIntOrNull()
        if (parsed != null) {
            val clamped = parsed.coerceIn(min, max)
            text = clamped.toString()
            onCommit(clamped)
        } else {
            text = value.toString()
        }
    }

    Row(
        modifier = Modifier
            .width(78.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (isFocused) tokens.primary else tokens.border,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        BasicTextField(
            value = text,
            onValueChange = { incoming ->
                val digits = incoming.filter { it.isDigit() }.take(3)
                text = digits
                val parsed = digits.toIntOrNull()
                if (parsed != null && parsed in min..max) {
                    onCommit(parsed)
                }
            },
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.labelLarge.copy(
                color = if (enabled) tokens.textPrimary else tokens.textDim,
                fontFamily = JetBrainsMonoFamily,
                textAlign = TextAlign.End
            ),
            cursorBrush = SolidColor(tokens.primary),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    commit()
                    focusManager.clearFocus()
                }
            ),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focusState ->
                    if (isFocused && !focusState.isFocused) {
                        commit()
                    }
                    isFocused = focusState.isFocused
                }
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = "m",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textDim
        )
    }
}
