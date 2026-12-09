package com.example.data.preferences

data class WellnessSettings(
    val sessionLimitMinutes: Int = 15,
    val breakDurationMinutes: Int = 5,
    val graceResetSeconds: Int = 30,
    val maxDailyOpens: Int = 0, // 0 = Unlimited
    val reminderMessage: String = DEFAULT_REMINDER_MESSAGE,
    val showEyeCareTips: Boolean = true,
    val vibrateOnBreak: Boolean = true,
    val soundOnBreak: Boolean = true,
    val showLiveTimerNotification: Boolean = true,
    val lockSettingsDuringBreak: Boolean = true,
    val isMonitoringEnabled: Boolean = true,
    val breakEndTimestampMillis: Long = 0L,
    val breakDurationSnapshotSeconds: Int = 300,
    val lastBrokenAppName: String = ""
) {
    companion object {
        const val DEFAULT_REMINDER_MESSAGE =
            "Time to rest your eyes. Step away from the screen, stretch, or look at something 20 feet away for a few minutes."
    }
}
