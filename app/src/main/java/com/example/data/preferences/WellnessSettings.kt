package com.example.data.preferences

import androidx.compose.runtime.Immutable

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("Auto");

    companion object {
        fun fromStored(value: String?): AppThemeMode =
            entries.firstOrNull { it.name == value } ?: DARK
    }
}

enum class AppAccentPalette(val label: String) {
    SAGE("Sage"),
    MIST("Mist"),
    SAND("Sand"),
    DUSK("Dusk"),
    STONE("Stone");

    companion object {
        fun fromStored(value: String?): AppAccentPalette =
            entries.firstOrNull { it.name == value } ?: SAGE
    }
}

@Immutable
data class WellnessSettings(
    val sessionLimitMinutes: Int = 15,
    val breakDurationMinutes: Int = 5,
    val graceResetSeconds: Int = 0, // 0 = Never reset (strict pause & resume)
    val maxDailyOpens: Int = 0, // 0 = Unlimited
    val reminderMessage: String = DEFAULT_REMINDER_MESSAGE,
    val showEyeCareTips: Boolean = true,
    val vibrateOnBreak: Boolean = true,
    val soundOnBreak: Boolean = true,
    val showLiveTimerNotification: Boolean = true,
    val isMonitoringEnabled: Boolean = true,
    val breakEndTimestampMillis: Long = 0L,
    val breakDurationSnapshotSeconds: Int = 300,
    val lastBrokenAppName: String = "",
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val accentPalette: AppAccentPalette = AppAccentPalette.SAGE,
    val isWebGuardEnabled: Boolean = false,
    val webSessionLimitMinutes: Int = 15,
    val webBreakDurationMinutes: Int = 5,
    val webBreakEndTimestampMillis: Long = 0L,
    val webBreakDurationSnapshotSeconds: Int = 300,
    val lastBrokenWebLabel: String = "",
    val activeSessionPackage: String = "",
    val activeSessionAppName: String = "",
    val activeSessionElapsedSeconds: Int = 0,
    val activeSessionUpdatedAtMillis: Long = 0L,
    val strictKeepAliveEnabled: Boolean = true,
    val grayscaleSelectedAppsEnabled: Boolean = false
) {
    companion object {
        const val MAX_REMINDER_MESSAGE_LENGTH = 240
        const val DEFAULT_REMINDER_MESSAGE =
            "Time to rest your eyes. Step away from the screen, stretch, or look at something 20 feet away for a few minutes."
    }
}
