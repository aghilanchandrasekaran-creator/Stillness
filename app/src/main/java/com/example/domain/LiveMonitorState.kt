package com.example.domain

import androidx.compose.runtime.Immutable

@Immutable
data class LiveMonitorState(
    val isServiceConnected: Boolean = false,
    val isMonitoringEnabled: Boolean = true,
    val activePackageName: String? = null,
    val activeAppName: String? = null,
    val elapsedSeconds: Int = 0,
    val sessionLimitSeconds: Int = 15 * 60,
    val isOnBreak: Boolean = false,
    val breakRemainingSeconds: Int = 0,
    val breakTotalSeconds: Int = 5 * 60,
    val breakReasonAppName: String = "",
    val reminderMessage: String = "",
    val showEyeCareTips: Boolean = true,
    val isDailyOpenLimitLocked: Boolean = false,
    val dailyLimitAppName: String = "",
    val dailyLimitUsed: Int = 0,
    val dailyLimitMax: Int = 0
)
