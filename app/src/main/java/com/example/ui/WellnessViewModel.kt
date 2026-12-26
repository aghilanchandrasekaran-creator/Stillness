package com.example.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.StillnessApplication
import com.example.data.local.BreakHistoryEntity
import com.example.data.local.MonitoredAppEntity
import com.example.data.local.WebBlockMode
import com.example.data.local.WebRuleEntity
import com.example.data.preferences.AppAccentPalette
import com.example.data.preferences.AppThemeMode
import com.example.data.preferences.WellnessSettings
import com.example.data.preferences.WellnessSettingsRepository
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.WellnessRepository
import androidx.fragment.app.FragmentActivity
import com.example.domain.AnalyticsSummary
import com.example.domain.BrandReliabilityGuide
import com.example.domain.DeviceAdminManager
import com.example.domain.DeviceInfo
import com.example.domain.EmergencyAuthHelper
import com.example.domain.LiveMonitorState
import com.example.domain.ManufacturerCompat
import com.example.domain.PermissionChecker
import com.example.domain.PermissionStatus
import com.example.domain.SessionMonitorCoordinator
import com.example.domain.WebLiveState
import com.example.domain.WebMonitorCoordinator
import com.example.domain.WebRuleParser
import com.example.service.FocusMonitorService
import com.example.service.WatchdogScheduler
import com.example.service.WebGuardVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class WellnessUiState(
    val settings: WellnessSettings = WellnessSettings(),
    val liveState: LiveMonitorState = LiveMonitorState(),
    val monitoredApps: List<MonitoredAppEntity> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val filteredInstalledApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = true,
    val searchQuery: String = "",
    val showOnlySelected: Boolean = false,
    val todayBreaks: List<BreakHistoryEntity> = emptyList(),
    val recentBreaks: List<BreakHistoryEntity> = emptyList(),
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val deviceInfo: DeviceInfo = ManufacturerCompat.getDeviceInfo(),
    val brandGuide: BrandReliabilityGuide = ManufacturerCompat.getGuide(),
    val isWebBreakActive: Boolean = false
) {
    val isSettingsLocked: Boolean
        get() {
            val now = System.currentTimeMillis()
            return liveState.isOnBreak ||
                isWebBreakActive ||
                settings.breakEndTimestampMillis > now ||
                settings.webBreakEndTimestampMillis > now
        }
}

@Immutable
data class WebUiState(
    val isWebGuardEnabled: Boolean = false,
    val isVpnConsentGranted: Boolean = false,
    val webSessionLimitMinutes: Int = 15,
    val webBreakDurationMinutes: Int = 5,
    val webBreakEndTimestampMillis: Long = 0L,
    val reminderMessage: String = WellnessSettings.DEFAULT_REMINDER_MESSAGE,
    val webLiveState: WebLiveState = WebLiveState(),
    val webRules: List<WebRuleEntity> = emptyList(),
    val todayDateKey: String = ""
) {
    val isWebSettingsLocked: Boolean
        get() = webLiveState.isOnWebBreak || webBreakEndTimestampMillis > System.currentTimeMillis()
}

@OptIn(ExperimentalCoroutinesApi::class)
class WellnessViewModel(
    application: Application,
    private val settingsRepository: WellnessSettingsRepository,
    private val wellnessRepository: WellnessRepository,
    private val coordinator: SessionMonitorCoordinator,
    private val webCoordinator: WebMonitorCoordinator
) : AndroidViewModel(application) {

    private val installedAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val isLoadingAppsFlow = MutableStateFlow(true)
    private val searchQueryFlow = MutableStateFlow("")
    private val showOnlySelectedFlow = MutableStateFlow(false)
    private val permissionStatusFlow = MutableStateFlow(PermissionChecker.checkAll(application))
    private val vpnConsentGrantedFlow = MutableStateFlow(WebGuardVpnService.isVpnConsentGranted(application))
    private val analyticsRefreshFlow = MutableStateFlow(0L)

    val themeConfig: StateFlow<Pair<AppThemeMode, AppAccentPalette>> = settingsRepository.settingsFlow
        .map { it.themeMode to it.accentPalette }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppThemeMode.DARK to AppAccentPalette.SAGE
        )

    private val filteredAppsFlow = combine(
        installedAppsFlow,
        wellnessRepository.observeEnabledApps(),
        searchQueryFlow,
        showOnlySelectedFlow
    ) { installed, monitored, rawQuery, onlySelected ->
        val today = wellnessRepository.todayDateString()
        val enabledMap = monitored
            .filter { it.isEnabled }
            .associateBy { it.packageName }
        val query = rawQuery.trim().lowercase()
        installed
            .map { app ->
                val entity = enabledMap[app.packageName]
                val opensToday = if (entity != null && entity.lastOpenCountDate == today) {
                    entity.dailyOpenCount
                } else {
                    0
                }
                if (app.isMonitored == (entity != null) && app.dailyOpenCount == opensToday) {
                    app
                } else {
                    app.copy(
                        isMonitored = entity != null,
                        dailyOpenCount = opensToday
                    )
                }
            }
            .filter { app ->
                val matchesFilter = !onlySelected || app.isMonitored
                val matchesQuery = query.isEmpty() ||
                    app.appName.lowercase().contains(query) ||
                    app.packageName.lowercase().contains(query)
                matchesFilter && matchesQuery
            }
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<WellnessUiState> = combine(
        settingsRepository.settingsFlow,
        coordinator.liveState,
        wellnessRepository.observeEnabledApps(),
        installedAppsFlow,
        filteredAppsFlow,
        isLoadingAppsFlow,
        searchQueryFlow,
        showOnlySelectedFlow,
        wellnessRepository.observeTodayBreaks(),
        wellnessRepository.observeRecentBreaks(),
        permissionStatusFlow,
        webCoordinator.webLiveState.map { it.isOnWebBreak }.distinctUntilChanged()
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        WellnessUiState(
            settings = values[0] as WellnessSettings,
            liveState = values[1] as LiveMonitorState,
            monitoredApps = values[2] as List<MonitoredAppEntity>,
            installedApps = values[3] as List<InstalledAppInfo>,
            filteredInstalledApps = values[4] as List<InstalledAppInfo>,
            isLoadingApps = values[5] as Boolean,
            searchQuery = values[6] as String,
            showOnlySelected = values[7] as Boolean,
            todayBreaks = values[8] as List<BreakHistoryEntity>,
            recentBreaks = values[9] as List<BreakHistoryEntity>,
            permissionStatus = values[10] as PermissionStatus,
            isWebBreakActive = values[11] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WellnessUiState(permissionStatus = PermissionChecker.checkAll(application))
    )

    val analyticsSummary: StateFlow<AnalyticsSummary> = combine(
        wellnessRepository.observeEnabledApps(),
        wellnessRepository.observeSessionsLast7Days(),
        wellnessRepository.observeBreaksLast7Days(),
        coordinator.liveState.distinctUntilChangedBy {
            Triple(it.activePackageName, it.elapsedSeconds / 10, it.isOnBreak)
        },
        permissionStatusFlow,
        analyticsRefreshFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        AnalyticsInputs(
            monitoredApps = values[0] as List<MonitoredAppEntity>,
            sessionsLast7Days = values[1] as List<com.example.data.local.UsageSessionEntity>,
            breaksLast7Days = values[2] as List<BreakHistoryEntity>,
            liveState = values[3] as LiveMonitorState,
            usageStatsGranted = (values[4] as PermissionStatus).usageStatsEnabled
        )
    }.mapLatest { inputs ->
        wellnessRepository.buildAnalyticsSummary(
            monitoredApps = inputs.monitoredApps,
            sessionsLast7Days = inputs.sessionsLast7Days,
            breaksLast7Days = inputs.breaksLast7Days,
            liveState = inputs.liveState,
            usageStatsGranted = inputs.usageStatsGranted
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AnalyticsSummary(usageStatsGranted = PermissionChecker.checkAll(application).usageStatsEnabled)
    )

    val webUiState: StateFlow<WebUiState> = combine(
        settingsRepository.settingsFlow,
        webCoordinator.webLiveState,
        wellnessRepository.observeAllWebRules(),
        vpnConsentGrantedFlow
    ) { settings, live, rules, vpnGranted ->
        WebUiState(
            isWebGuardEnabled = settings.isWebGuardEnabled,
            isVpnConsentGranted = vpnGranted,
            webSessionLimitMinutes = settings.webSessionLimitMinutes,
            webBreakDurationMinutes = settings.webBreakDurationMinutes,
            webBreakEndTimestampMillis = settings.webBreakEndTimestampMillis,
            reminderMessage = settings.reminderMessage,
            webLiveState = live,
            webRules = rules,
            todayDateKey = wellnessRepository.todayDateString()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WebUiState(
            isVpnConsentGranted = WebGuardVpnService.isVpnConsentGranted(application),
            todayDateKey = wellnessRepository.todayDateString()
        )
    )

    private data class AnalyticsInputs(
        val monitoredApps: List<MonitoredAppEntity>,
        val sessionsLast7Days: List<com.example.data.local.UsageSessionEntity>,
        val breaksLast7Days: List<BreakHistoryEntity>,
        val liveState: LiveMonitorState,
        val usageStatsGranted: Boolean
    )

    init {
        refreshInstalledApps()
        viewModelScope.launch {
            val savedSettings = settingsRepository.settingsFlow.first()
            com.example.domain.LauncherIconManager.scheduleIfOutOfSync(getApplication(), savedSettings.accentPalette)
            FocusMonitorService.syncState(
                getApplication(),
                savedSettings.isMonitoringEnabled,
                savedSettings.strictKeepAliveEnabled
            )
            WebGuardVpnService.syncState(getApplication(), savedSettings.isWebGuardEnabled)
        }
    }

    fun refreshPermissions() {
        val status = PermissionChecker.checkAll(getApplication())
        permissionStatusFlow.value = status
        vpnConsentGrantedFlow.value = WebGuardVpnService.isVpnConsentGranted(getApplication())
        analyticsRefreshFlow.value += 1L
        viewModelScope.launch {
            val saved = settingsRepository.settingsFlow.first()
            if (!status.writeSecureSettingsGranted && saved.grayscaleSelectedAppsEnabled) {
                settingsRepository.setGrayscaleSelectedAppsEnabled(false)
            }
            // If permission just returned while an orphaned grayscale restore is pending, restore safely
            if (status.writeSecureSettingsGranted) {
                val app = getApplication<StillnessApplication>()
                if (app.grayscaleController.isRestorePending() && !saved.grayscaleSelectedAppsEnabled) {
                    app.grayscaleController.restoreIfApplied()
                }
            }
            FocusMonitorService.syncState(
                getApplication(),
                saved.isMonitoringEnabled,
                saved.strictKeepAliveEnabled
            )
            WebGuardVpnService.syncState(getApplication(), saved.isWebGuardEnabled)
        }
    }

    fun restartGuardService() {
        viewModelScope.launch {
            val saved = settingsRepository.settingsFlow.first()
            FocusMonitorService.syncState(
                getApplication(),
                saved.isMonitoringEnabled,
                saved.strictKeepAliveEnabled
            )
            WatchdogScheduler.scheduleJob(getApplication())
            permissionStatusFlow.value = PermissionChecker.checkAll(getApplication())
        }
    }

    fun openManufacturerSettings(context: android.content.Context) {
        ManufacturerCompat.openManufacturerSettings(context)
        refreshPermissions()
    }

    fun requestBatteryOptimization(context: android.content.Context) {
        ManufacturerCompat.requestIgnoreBatteryOptimizations(context)
        refreshPermissions()
    }

    fun openExactAlarmSettings(context: android.content.Context) {
        ManufacturerCompat.openExactAlarmSettings(context)
        refreshPermissions()
    }

    fun triggerWatchdogPing(context: android.content.Context) {
        val strictKeepAlive = uiState.value.settings.strictKeepAliveEnabled
        WatchdogScheduler.scheduleJob(context, forceReschedule = true)
        FocusMonitorService.scheduleWatchdog(context, 1000L, strictKeepAlive)
        refreshPermissions()
    }

    fun openDeviceAdminActivation(context: android.content.Context) {
        val intent = DeviceAdminManager.createAddAdminIntent(context)
        runCatching { context.startActivity(intent) }
        refreshPermissions()
    }

    fun removeDeviceAdminWithAuth(activity: FragmentActivity, onResult: (Boolean, String) -> Unit) {
        val state = uiState.value
        if (state.liveState.isOnBreak || state.liveState.isDailyOpenLimitLocked || state.isWebBreakActive) {
            onResult(false, "Device Admin cannot be deactivated from Stillness during an active break.")
            return
        }
        EmergencyAuthHelper.authenticate(
            activity = activity,
            title = "Deactivate Device Admin",
            subtitle = "Verify fingerprint or device PIN to remove the extra confirmation step",
            onSuccess = {
                val removed = DeviceAdminManager.removeDeviceAdmin(activity)
                refreshPermissions()
                if (removed) {
                    onResult(true, "Device administrator deactivated.")
                } else {
                    onResult(false, "Could not remove device administrator.")
                }
            },
            onError = { err ->
                onResult(false, err)
            }
        )
    }

    private suspend fun isAnyBreakActiveNow(): Boolean {
        val now = System.currentTimeMillis()
        val settings = settingsRepository.settingsFlow.first()
        return coordinator.liveState.value.isOnBreak ||
            webCoordinator.webLiveState.value.isOnWebBreak ||
            settings.breakEndTimestampMillis > now ||
            settings.webBreakEndTimestampMillis > now
    }

    private suspend fun isWebBreakActiveNow(): Boolean {
        val now = System.currentTimeMillis()
        val settings = settingsRepository.settingsFlow.first()
        return webCoordinator.webLiveState.value.isOnWebBreak ||
            settings.webBreakEndTimestampMillis > now
    }

    private suspend fun isAppDailyOpenLimitReachedNow(packageName: String): Boolean {
        val settings = settingsRepository.settingsFlow.first()
        if (settings.maxDailyOpens <= 0) return false
        val monitored = wellnessRepository.observeEnabledApps().first()
            .firstOrNull { it.packageName == packageName && it.isEnabled }
            ?: return false
        return wellnessRepository.effectiveDailyOpenCount(monitored) >= settings.maxDailyOpens
    }

    fun setWebGuardEnabled(enabled: Boolean) {
        if (!enabled && webUiState.value.isWebSettingsLocked) return
        viewModelScope.launch {
            if (!enabled && isWebBreakActiveNow()) return@launch
            vpnConsentGrantedFlow.value = WebGuardVpnService.isVpnConsentGranted(getApplication())
            settingsRepository.setWebGuardEnabled(enabled)
            WebGuardVpnService.syncState(getApplication(), enabled)
        }
    }

    fun onVpnConsentResult(granted: Boolean) {
        vpnConsentGrantedFlow.value = granted || WebGuardVpnService.isVpnConsentGranted(getApplication())
        if (vpnConsentGrantedFlow.value) {
            setWebGuardEnabled(true)
        }
    }

    fun addWebRule(
        rawUrlOrDomain: String,
        mode: WebBlockMode,
        onResult: (Boolean) -> Unit
    ) {
        val parsed = WebRuleParser.parse(rawUrlOrDomain)
        if (parsed == null) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val saved = runCatching {
                wellnessRepository.addOrUpdateWebRule(parsed, mode)
            }.isSuccess
            if (saved && webUiState.value.isWebGuardEnabled && WebGuardVpnService.isVpnConsentGranted(getApplication())) {
                WebGuardVpnService.refreshTunnel(getApplication())
            }
            onResult(saved)
        }
    }

    fun toggleWebRuleEnabled(domain: String, enabled: Boolean) {
        if (!enabled && webUiState.value.isWebSettingsLocked) return
        viewModelScope.launch {
            if (!enabled && isWebBreakActiveNow()) return@launch
            wellnessRepository.setWebRuleEnabled(domain, enabled)
            if (webUiState.value.isWebGuardEnabled && WebGuardVpnService.isVpnConsentGranted(getApplication())) {
                WebGuardVpnService.refreshTunnel(getApplication())
            }
        }
    }

    fun updateWebRuleMode(domain: String, mode: WebBlockMode) {
        if (webUiState.value.isWebSettingsLocked) return
        viewModelScope.launch {
            if (isWebBreakActiveNow()) return@launch
            wellnessRepository.setWebRuleMode(domain, mode)
            if (webUiState.value.isWebGuardEnabled && WebGuardVpnService.isVpnConsentGranted(getApplication())) {
                WebGuardVpnService.refreshTunnel(getApplication())
            }
        }
    }

    fun deleteWebRule(domain: String) {
        if (webUiState.value.isWebSettingsLocked) return
        viewModelScope.launch {
            if (isWebBreakActiveNow()) return@launch
            wellnessRepository.deleteWebRule(domain)
        }
    }

    fun updateWebSessionLimit(minutes: Int) {
        if (webUiState.value.isWebSettingsLocked) return
        viewModelScope.launch {
            if (isWebBreakActiveNow()) return@launch
            settingsRepository.setWebSessionLimitMinutes(minutes)
        }
    }

    fun updateWebBreakDuration(minutes: Int) {
        if (webUiState.value.isWebSettingsLocked) return
        viewModelScope.launch {
            if (isWebBreakActiveNow()) return@launch
            settingsRepository.setWebBreakDurationMinutes(minutes)
        }
    }

    fun startManualWebSession(rule: WebRuleEntity) {
        webCoordinator.startManualWebSession(rule)
    }

    fun refreshAnalytics() {
        analyticsRefreshFlow.value += 1L
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            if (installedAppsFlow.value.isEmpty()) {
                isLoadingAppsFlow.value = true
            }
            val enabled = wellnessRepository.observeEnabledApps().first()
                .filter { it.isEnabled }
                .map { it.packageName }
                .toSet()
            val updated = wellnessRepository.loadLaunchableApps(enabled)
            val current = installedAppsFlow.value
            val listChanged = current.size != updated.size ||
                current.indices.any { idx ->
                    val a = current[idx]
                    val b = updated[idx]
                    a.packageName != b.packageName ||
                        a.appName != b.appName ||
                        (a.iconBitmap == null) != (b.iconBitmap == null)
                }
            if (listChanged || current.isEmpty()) {
                installedAppsFlow.value = updated
            }
            isLoadingAppsFlow.value = false
        }
    }

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
    }

    fun onShowOnlySelectedChange(onlySelected: Boolean) {
        showOnlySelectedFlow.value = onlySelected
    }

    fun toggleAppMonitored(app: InstalledAppInfo) {
        val cachedEnabled = uiState.value.monitoredApps.any {
            it.packageName == app.packageName && it.isEnabled
        }
        // Prevent removing a monitored app while a break cooldown or its daily limit lock is active
        if (cachedEnabled && uiState.value.isSettingsLocked) {
            return
        }
        viewModelScope.launch {
            val currentlyEnabled = wellnessRepository.observeEnabledApps().first().any {
                it.packageName == app.packageName && it.isEnabled
            }
            if (currentlyEnabled && (isAnyBreakActiveNow() || isAppDailyOpenLimitReachedNow(app.packageName))) {
                return@launch
            }
            wellnessRepository.setAppMonitored(
                packageName = app.packageName,
                appName = app.appName,
                enabled = !currentlyEnabled
            )
            if (!currentlyEnabled) {
                val saved = settingsRepository.settingsFlow.first()
                FocusMonitorService.syncState(
                    getApplication(),
                    saved.isMonitoringEnabled,
                    saved.strictKeepAliveEnabled
                )
            }
        }
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        if (!enabled && uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (!enabled && isAnyBreakActiveNow()) return@launch
            val strictKeepAlive = settingsRepository.settingsFlow.first().strictKeepAliveEnabled
            settingsRepository.setMonitoringEnabled(enabled)
            FocusMonitorService.syncState(getApplication(), enabled, strictKeepAlive)
        }
    }

    fun toggleStrictKeepAlive(enabled: Boolean) {
        if (!enabled && uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (!enabled && isAnyBreakActiveNow()) return@launch
            settingsRepository.setStrictKeepAliveEnabled(enabled)
            val isMonitoring = settingsRepository.settingsFlow.first().isMonitoringEnabled
            FocusMonitorService.syncState(getApplication(), isMonitoring, enabled)
        }
    }

    fun resetCurrentSession() {
        if (uiState.value.isSettingsLocked) return
        coordinator.resetCurrentSessionManually()
    }

    fun updateThemeMode(mode: com.example.data.preferences.AppThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun updateAccentPalette(palette: com.example.data.preferences.AppAccentPalette) {
        viewModelScope.launch {
            settingsRepository.setAccentPalette(palette)
            com.example.domain.LauncherIconManager.scheduleAccentIcon(palette)
        }
    }

    fun updateSessionLimit(minutes: Int) {
        if (uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (isAnyBreakActiveNow()) return@launch
            settingsRepository.setSessionLimitMinutes(minutes)
        }
    }

    fun updateBreakDuration(minutes: Int) {
        if (uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (isAnyBreakActiveNow()) return@launch
            settingsRepository.setBreakDurationMinutes(minutes)
        }
    }

    fun updateGraceReset(seconds: Int) {
        if (uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (isAnyBreakActiveNow()) return@launch
            settingsRepository.setGraceResetSeconds(seconds)
        }
    }

    fun updateMaxDailyOpens(maxOpens: Int) {
        if (uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (isAnyBreakActiveNow()) return@launch
            settingsRepository.setMaxDailyOpens(maxOpens)
        }
    }

    fun resetDailyOpenCounts() {
        if (uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (isAnyBreakActiveNow()) return@launch
            wellnessRepository.resetDailyOpenCounts()
        }
    }

    fun updateReminderMessage(message: String) {
        if (uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (isAnyBreakActiveNow()) return@launch
            settingsRepository.setReminderMessage(message)
        }
    }

    fun resetReminderMessageToDefault() {
        if (uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (isAnyBreakActiveNow()) return@launch
            settingsRepository.setReminderMessage(WellnessSettings.DEFAULT_REMINDER_MESSAGE)
        }
    }

    fun toggleEyeCareTips(enabled: Boolean) {
        if (uiState.value.isSettingsLocked) return
        viewModelScope.launch {
            if (isAnyBreakActiveNow()) return@launch
            settingsRepository.setShowEyeCareTips(enabled)
        }
    }

    fun toggleVibrateOnBreak(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setVibrateOnBreak(enabled) }
    }

    fun toggleSoundOnBreak(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSoundOnBreak(enabled) }
    }

    fun toggleLiveTimerNotification(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowLiveTimerNotification(enabled) }
    }

    fun toggleGrayscaleSelectedApps(enabled: Boolean) {
        if (!enabled && uiState.value.isSettingsLocked) return
        val hasPermission = PermissionChecker.isWriteSecureSettingsGranted(getApplication())
        if (enabled && !hasPermission) {
            viewModelScope.launch {
                settingsRepository.setGrayscaleSelectedAppsEnabled(false)
            }
            refreshPermissions()
            return
        }
        viewModelScope.launch {
            if (!enabled && isAnyBreakActiveNow()) return@launch
            settingsRepository.setGrayscaleSelectedAppsEnabled(enabled && hasPermission)
            if (!enabled) {
                getApplication<StillnessApplication>().grayscaleController.setGrayscaleActive(false)
            }
        }
    }

    fun triggerTestBreak() {
        coordinator.triggerTestBreak(durationSeconds = 15)
    }

    fun clearBreakHistory() {
        viewModelScope.launch {
            wellnessRepository.clearBreakHistory()
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            wellnessRepository.clearAllUsageAndBreakHistory()
        }
    }

    class Factory(private val app: StillnessApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WellnessViewModel(
                application = app,
                settingsRepository = app.settingsRepository,
                wellnessRepository = app.wellnessRepository,
                coordinator = app.coordinator,
                webCoordinator = app.webCoordinator
            ) as T
        }
    }
}
