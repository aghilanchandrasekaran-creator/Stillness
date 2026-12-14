package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.wellnessDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "stillness_secure_prefs"
)

class WellnessSettingsRepository(private val context: Context) {

    private object Keys {
        val SESSION_LIMIT_MINUTES = intPreferencesKey("session_limit_minutes")
        val BREAK_DURATION_MINUTES = intPreferencesKey("break_duration_minutes")
        val GRACE_RESET_SECONDS = intPreferencesKey("grace_reset_seconds")
        val MAX_DAILY_OPENS = intPreferencesKey("max_daily_opens")
        val REMINDER_MESSAGE = stringPreferencesKey("reminder_message")
        val SHOW_EYE_CARE_TIPS = booleanPreferencesKey("show_eye_care_tips")
        val VIBRATE_ON_BREAK = booleanPreferencesKey("vibrate_on_break")
        val SOUND_ON_BREAK = booleanPreferencesKey("sound_on_break")
        val SHOW_LIVE_TIMER_NOTIFICATION = booleanPreferencesKey("show_live_timer_notification")
        val LOCK_SETTINGS_DURING_BREAK = booleanPreferencesKey("lock_settings_during_break")
        val IS_MONITORING_ENABLED = booleanPreferencesKey("is_monitoring_enabled")
        val BREAK_END_TIMESTAMP = longPreferencesKey("break_end_timestamp")
        val BREAK_DURATION_SNAPSHOT_SECONDS = intPreferencesKey("break_duration_snapshot_seconds")
        val LAST_BROKEN_APP_NAME = stringPreferencesKey("last_broken_app_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val IS_WEB_GUARD_ENABLED = booleanPreferencesKey("is_web_guard_enabled")
        val WEB_SESSION_LIMIT_MINUTES = intPreferencesKey("web_session_limit_minutes")
        val WEB_BREAK_DURATION_MINUTES = intPreferencesKey("web_break_duration_minutes")
        val WEB_BREAK_END_TIMESTAMP = longPreferencesKey("web_break_end_timestamp")
        val WEB_BREAK_DURATION_SNAPSHOT_SECONDS = intPreferencesKey("web_break_duration_snapshot_seconds")
        val LAST_BROKEN_WEB_LABEL = stringPreferencesKey("last_broken_web_label")
        val ACTIVE_SESSION_PACKAGE = stringPreferencesKey("active_session_package")
        val ACTIVE_SESSION_APP_NAME = stringPreferencesKey("active_session_app_name")
        val ACTIVE_SESSION_ELAPSED_SECONDS = intPreferencesKey("active_session_elapsed_seconds")
        val ACTIVE_SESSION_UPDATED_AT_MILLIS = longPreferencesKey("active_session_updated_at_millis")
        val STRICT_KEEP_ALIVE_ENABLED = booleanPreferencesKey("strict_keep_alive_enabled")
    }

    val settingsFlow: Flow<WellnessSettings> = context.wellnessDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            WellnessSettings(
                sessionLimitMinutes = (prefs[Keys.SESSION_LIMIT_MINUTES] ?: 15).coerceIn(1, 480),
                breakDurationMinutes = (prefs[Keys.BREAK_DURATION_MINUTES] ?: 5).coerceIn(1, 180),
                graceResetSeconds = (prefs[Keys.GRACE_RESET_SECONDS] ?: 30).coerceIn(5, 300),
                maxDailyOpens = (prefs[Keys.MAX_DAILY_OPENS] ?: 0).coerceIn(0, 50),
                reminderMessage = prefs[Keys.REMINDER_MESSAGE]
                    ?.takeIf { it.isNotBlank() }
                    ?: WellnessSettings.DEFAULT_REMINDER_MESSAGE,
                showEyeCareTips = prefs[Keys.SHOW_EYE_CARE_TIPS] ?: true,
                vibrateOnBreak = prefs[Keys.VIBRATE_ON_BREAK] ?: true,
                soundOnBreak = prefs[Keys.SOUND_ON_BREAK] ?: true,
                showLiveTimerNotification = prefs[Keys.SHOW_LIVE_TIMER_NOTIFICATION] ?: true,
                lockSettingsDuringBreak = prefs[Keys.LOCK_SETTINGS_DURING_BREAK] ?: true,
                isMonitoringEnabled = prefs[Keys.IS_MONITORING_ENABLED] ?: true,
                breakEndTimestampMillis = prefs[Keys.BREAK_END_TIMESTAMP] ?: 0L,
                breakDurationSnapshotSeconds = prefs[Keys.BREAK_DURATION_SNAPSHOT_SECONDS] ?: 300,
                lastBrokenAppName = prefs[Keys.LAST_BROKEN_APP_NAME] ?: "",
                themeMode = AppThemeMode.fromStored(prefs[Keys.THEME_MODE]),
                accentPalette = AppAccentPalette.fromStored(prefs[Keys.ACCENT_PALETTE]),
                isWebGuardEnabled = prefs[Keys.IS_WEB_GUARD_ENABLED] ?: false,
                webSessionLimitMinutes = (prefs[Keys.WEB_SESSION_LIMIT_MINUTES] ?: 15).coerceIn(1, 480),
                webBreakDurationMinutes = (prefs[Keys.WEB_BREAK_DURATION_MINUTES] ?: 5).coerceIn(1, 180),
                webBreakEndTimestampMillis = prefs[Keys.WEB_BREAK_END_TIMESTAMP] ?: 0L,
                webBreakDurationSnapshotSeconds = prefs[Keys.WEB_BREAK_DURATION_SNAPSHOT_SECONDS] ?: 300,
                lastBrokenWebLabel = prefs[Keys.LAST_BROKEN_WEB_LABEL] ?: "",
                activeSessionPackage = prefs[Keys.ACTIVE_SESSION_PACKAGE] ?: "",
                activeSessionAppName = prefs[Keys.ACTIVE_SESSION_APP_NAME] ?: "",
                activeSessionElapsedSeconds = (prefs[Keys.ACTIVE_SESSION_ELAPSED_SECONDS] ?: 0).coerceAtLeast(0),
                activeSessionUpdatedAtMillis = prefs[Keys.ACTIVE_SESSION_UPDATED_AT_MILLIS] ?: 0L,
                strictKeepAliveEnabled = prefs[Keys.STRICT_KEEP_ALIVE_ENABLED] ?: true
            )
        }

    suspend fun setSessionLimitMinutes(minutes: Int) {
        context.wellnessDataStore.edit {
            it[Keys.SESSION_LIMIT_MINUTES] = minutes.coerceIn(1, 480)
        }
    }

    suspend fun setBreakDurationMinutes(minutes: Int) {
        context.wellnessDataStore.edit {
            it[Keys.BREAK_DURATION_MINUTES] = minutes.coerceIn(1, 180)
        }
    }

    suspend fun setGraceResetSeconds(seconds: Int) {
        context.wellnessDataStore.edit {
            it[Keys.GRACE_RESET_SECONDS] = seconds.coerceIn(5, 300)
        }
    }

    suspend fun setMaxDailyOpens(maxOpens: Int) {
        context.wellnessDataStore.edit {
            it[Keys.MAX_DAILY_OPENS] = maxOpens.coerceIn(0, 50)
        }
    }

    suspend fun setReminderMessage(message: String) {
        context.wellnessDataStore.edit {
            it[Keys.REMINDER_MESSAGE] = message.trim()
        }
    }

    suspend fun setShowEyeCareTips(enabled: Boolean) {
        context.wellnessDataStore.edit { it[Keys.SHOW_EYE_CARE_TIPS] = enabled }
    }

    suspend fun setVibrateOnBreak(enabled: Boolean) {
        context.wellnessDataStore.edit { it[Keys.VIBRATE_ON_BREAK] = enabled }
    }

    suspend fun setSoundOnBreak(enabled: Boolean) {
        context.wellnessDataStore.edit { it[Keys.SOUND_ON_BREAK] = enabled }
    }

    suspend fun setShowLiveTimerNotification(enabled: Boolean) {
        context.wellnessDataStore.edit { it[Keys.SHOW_LIVE_TIMER_NOTIFICATION] = enabled }
    }

    suspend fun setLockSettingsDuringBreak(enabled: Boolean) {
        context.wellnessDataStore.edit { it[Keys.LOCK_SETTINGS_DURING_BREAK] = enabled }
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        context.wellnessDataStore.edit { it[Keys.IS_MONITORING_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.wellnessDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPalette(palette: AppAccentPalette) {
        context.wellnessDataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun startBreakCooldown(
        endTimestampMillis: Long,
        durationSeconds: Int,
        appName: String
    ) {
        context.wellnessDataStore.edit {
            it[Keys.BREAK_END_TIMESTAMP] = endTimestampMillis
            it[Keys.BREAK_DURATION_SNAPSHOT_SECONDS] = durationSeconds
            it[Keys.LAST_BROKEN_APP_NAME] = appName
        }
    }

    suspend fun clearBreakCooldown() {
        context.wellnessDataStore.edit {
            it[Keys.BREAK_END_TIMESTAMP] = 0L
            it[Keys.LAST_BROKEN_APP_NAME] = ""
            it[Keys.ACTIVE_SESSION_PACKAGE] = ""
            it[Keys.ACTIVE_SESSION_APP_NAME] = ""
            it[Keys.ACTIVE_SESSION_ELAPSED_SECONDS] = 0
            it[Keys.ACTIVE_SESSION_UPDATED_AT_MILLIS] = 0L
        }
    }

    suspend fun saveActiveSessionProgress(
        packageName: String,
        appName: String,
        elapsedSeconds: Int,
        updatedAtMillis: Long
    ) {
        context.wellnessDataStore.edit {
            it[Keys.ACTIVE_SESSION_PACKAGE] = packageName
            it[Keys.ACTIVE_SESSION_APP_NAME] = appName
            it[Keys.ACTIVE_SESSION_ELAPSED_SECONDS] = elapsedSeconds.coerceAtLeast(0)
            it[Keys.ACTIVE_SESSION_UPDATED_AT_MILLIS] = updatedAtMillis
        }
    }

    suspend fun clearActiveSessionProgress() {
        context.wellnessDataStore.edit {
            it[Keys.ACTIVE_SESSION_PACKAGE] = ""
            it[Keys.ACTIVE_SESSION_APP_NAME] = ""
            it[Keys.ACTIVE_SESSION_ELAPSED_SECONDS] = 0
            it[Keys.ACTIVE_SESSION_UPDATED_AT_MILLIS] = 0L
        }
    }

    suspend fun setStrictKeepAliveEnabled(enabled: Boolean) {
        context.wellnessDataStore.edit { it[Keys.STRICT_KEEP_ALIVE_ENABLED] = enabled }
    }

    suspend fun setWebGuardEnabled(enabled: Boolean) {
        context.wellnessDataStore.edit { it[Keys.IS_WEB_GUARD_ENABLED] = enabled }
    }

    suspend fun setWebSessionLimitMinutes(minutes: Int) {
        context.wellnessDataStore.edit {
            it[Keys.WEB_SESSION_LIMIT_MINUTES] = minutes.coerceIn(1, 480)
        }
    }

    suspend fun setWebBreakDurationMinutes(minutes: Int) {
        context.wellnessDataStore.edit {
            it[Keys.WEB_BREAK_DURATION_MINUTES] = minutes.coerceIn(1, 180)
        }
    }

    suspend fun startWebBreakCooldown(
        endTimestampMillis: Long,
        durationSeconds: Int,
        label: String
    ) {
        context.wellnessDataStore.edit {
            it[Keys.WEB_BREAK_END_TIMESTAMP] = endTimestampMillis
            it[Keys.WEB_BREAK_DURATION_SNAPSHOT_SECONDS] = durationSeconds
            it[Keys.LAST_BROKEN_WEB_LABEL] = label
        }
    }

    suspend fun clearWebBreakCooldown() {
        context.wellnessDataStore.edit {
            it[Keys.WEB_BREAK_END_TIMESTAMP] = 0L
            it[Keys.LAST_BROKEN_WEB_LABEL] = ""
        }
    }
}
