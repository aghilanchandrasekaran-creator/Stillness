package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.service.BreakLockActivity
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AppsPickerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.StillnessThemeTokens

object StillnessRoutes {
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_APPS = "apps"
    const val ROUTE_ANALYTICS = "analytics"
    const val ROUTE_SETTINGS = "settings"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavDestinationItem(
        route = StillnessRoutes.ROUTE_DASHBOARD,
        labelRes = R.string.nav_dashboard,
        selectedIcon = Icons.Filled.Shield,
        unselectedIcon = Icons.Outlined.Shield,
        testTag = "nav_dashboard"
    ),
    NavDestinationItem(
        route = StillnessRoutes.ROUTE_APPS,
        labelRes = R.string.nav_apps,
        selectedIcon = Icons.Filled.Apps,
        unselectedIcon = Icons.Outlined.Apps,
        testTag = "nav_apps"
    ),
    NavDestinationItem(
        route = StillnessRoutes.ROUTE_ANALYTICS,
        labelRes = R.string.nav_analytics,
        selectedIcon = Icons.Filled.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
        testTag = "nav_analytics"
    ),
    NavDestinationItem(
        route = StillnessRoutes.ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)

@Composable
fun StillnessApp(viewModel: WellnessViewModel) {
    val tokens = StillnessThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { viewModel.refreshPermissions() }
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                viewModel.refreshInstalledApps()
                viewModel.refreshAnalytics()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: StillnessRoutes.ROUTE_DASHBOARD

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = tokens.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail) {
                    Column {
                        HorizontalDivider(color = tokens.border, thickness = 1.dp)
                        NavigationBar(
                            containerColor = tokens.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            NAV_ITEMS.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(item.labelRes),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = tokens.primary,
                                        selectedTextColor = tokens.primary,
                                        indicatorColor = tokens.primaryContainer,
                                        unselectedIconColor = tokens.textSecondary,
                                        unselectedTextColor = tokens.textSecondary
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = tokens.surface
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = tokens.primary,
                                    selectedTextColor = tokens.primary,
                                    indicatorColor = tokens.primaryContainer,
                                    unselectedIconColor = tokens.textSecondary,
                                    unselectedTextColor = tokens.textSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = StillnessRoutes.ROUTE_DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(StillnessRoutes.ROUTE_DASHBOARD) {
                        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                        DashboardScreen(
                            state = uiState,
                            onToggleMonitoring = viewModel::setMonitoringEnabled,
                            onNavigateToApps = { navigateToTab(StillnessRoutes.ROUTE_APPS) },
                            onNavigateToSettings = { navigateToTab(StillnessRoutes.ROUTE_SETTINGS) },
                            onOpenOverlaySettings = { openOverlaySettings(context) },
                            onOpenUsageSettings = { openUsageAccessSettings(context) },
                            onOpenBatterySettings = { openAppBatteryDetails(context) },
                            onRestartGuardService = viewModel::restartGuardService,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openAppNotificationSettings(context)
                                }
                            },
                            onOpenBreakLockScreen = {
                                context.startActivity(
                                    Intent(context, BreakLockActivity::class.java)
                                )
                            }
                        )
                    }

                    composable(StillnessRoutes.ROUTE_APPS) {
                        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                        AppsPickerScreen(
                            state = uiState,
                            onSearchQueryChange = viewModel::onSearchQueryChange,
                            onFilterSelectedChange = viewModel::onShowOnlySelectedChange,
                            onToggleApp = viewModel::toggleAppMonitored
                        )
                    }

                    composable(StillnessRoutes.ROUTE_ANALYTICS) {
                        val analyticsSummary by viewModel.analyticsSummary.collectAsStateWithLifecycle()
                        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                        AnalyticsScreen(
                            summary = analyticsSummary,
                            sessionLimitMinutes = uiState.settings.sessionLimitMinutes,
                            onOpenUsageSettings = { openUsageAccessSettings(context) },
                            onNavigateToApps = { navigateToTab(StillnessRoutes.ROUTE_APPS) }
                        )
                    }

                    composable(StillnessRoutes.ROUTE_SETTINGS) {
                        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                        SettingsScreen(
                            state = uiState,
                            onUpdateThemeMode = viewModel::updateThemeMode,
                            onUpdateAccentPalette = viewModel::updateAccentPalette,
                            onUpdateSessionLimit = viewModel::updateSessionLimit,
                            onUpdateBreakDuration = viewModel::updateBreakDuration,
                            onUpdateGraceReset = viewModel::updateGraceReset,
                            onUpdateMaxDailyOpens = viewModel::updateMaxDailyOpens,
                            onResetDailyOpenCounts = viewModel::resetDailyOpenCounts,
                            onUpdateReminderMessage = viewModel::updateReminderMessage,
                            onResetReminderMessage = viewModel::resetReminderMessageToDefault,
                            onToggleEyeCareTips = viewModel::toggleEyeCareTips,
                            onToggleVibrateOnBreak = viewModel::toggleVibrateOnBreak,
                            onToggleSoundOnBreak = viewModel::toggleSoundOnBreak,
                            onToggleLiveTimerNotification = viewModel::toggleLiveTimerNotification,
                            onToggleLockSettingsDuringBreak = viewModel::toggleLockSettingsDuringBreak,
                            onTestBreak = viewModel::triggerTestBreak,
                            onClearHistory = viewModel::clearBreakHistory
                        )
                    }
                }
            }
        }
    }
}

private fun openOverlaySettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openUsageAccessSettings(context: Context) {
    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openAppBatteryDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
