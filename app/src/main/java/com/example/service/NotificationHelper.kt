package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_MONITOR_ID = "stillness_monitor_channel"
        const val CHANNEL_BREAK_ID = "stillness_break_channel"
        const val MONITOR_NOTIFICATION_ID = 4001
        const val BREAK_NOTIFICATION_ID = 4002
        const val SERVICE_NOTIFICATION_ID = 4003
        const val RESUME_GUARD_NOTIFICATION_ID = 4004
        const val WEB_SHIELD_NOTIFICATION_ID = 4005
        const val GRAYSCALE_WARNING_NOTIFICATION_ID = 4006
    }

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return

                val monitorChannel = NotificationChannel(
                    CHANNEL_MONITOR_ID,
                    context.getString(R.string.notification_channel_monitor_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_monitor_desc)
                    setShowBadge(false)
                }

                val breakChannel = NotificationChannel(
                    CHANNEL_BREAK_ID,
                    context.getString(R.string.notification_channel_break_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_break_desc)
                    enableVibration(true)
                    val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    setSound(
                        soundUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }

                manager.createNotificationChannel(monitorChannel)
                manager.createNotificationChannel(breakChannel)
            }
        }
    }

    fun buildForegroundGuardNotification(): android.app.Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            3,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(context, CHANNEL_MONITOR_ID)
            .setSmallIcon(R.drawable.ic_stat_stillness)
            .setContentTitle(context.getString(R.string.focus_guard_service_title))
            .setContentText(context.getString(R.string.focus_guard_service_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent)
            .build()
    }

    fun buildWebShieldNotification(): android.app.Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            5,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(context, CHANNEL_MONITOR_ID)
            .setSmallIcon(R.drawable.ic_stat_stillness)
            .setContentTitle(context.getString(R.string.web_shield_service_title))
            .setContentText(context.getString(R.string.web_shield_service_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent)
            .build()
    }

    fun updateLiveTimerNotification(appName: String, elapsedSeconds: Int, limitSeconds: Int) {
        if (!canNotify()) return
        val remaining = (limitSeconds - elapsedSeconds).coerceAtLeast(0)
        val mins = remaining / 60
        val secs = remaining % 60
        val formatted = String.format("%02d:%02d", mins, secs)

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MONITOR_ID)
            .setSmallIcon(R.drawable.ic_stat_stillness)
            .setContentTitle("Watching $appName")
            .setContentText("Break reminder in $formatted")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .setProgress(limitSeconds, elapsedSeconds.coerceAtMost(limitSeconds), false)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(MONITOR_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun clearLiveTimerNotification() {
        runCatching { NotificationManagerCompat.from(context).cancel(MONITOR_NOTIFICATION_ID) }
    }

    fun sendBreakReminderNotification(
        appName: String,
        reminderMessage: String,
        breakMinutes: Int,
        playSound: Boolean,
        vibrate: Boolean
    ) {
        if (vibrate) {
            triggerGentleVibration()
        }
        if (!canNotify()) return

        val breakIntent = PendingIntent.getActivity(
            context,
            1,
            Intent(context, BreakLockActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (appName.isNotBlank()) {
            "$appName closed — take a $breakMinutes min break"
        } else {
            "Take a $breakMinutes min eye-rest break"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_BREAK_ID)
            .setSmallIcon(R.drawable.ic_stat_stillness)
            .setContentTitle(title)
            .setContentText(reminderMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminderMessage))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(breakIntent)

        if (!playSound) {
            builder.setSilent(true)
        }

        try {
            NotificationManagerCompat.from(context).notify(BREAK_NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun clearBreakNotification() {
        runCatching { NotificationManagerCompat.from(context).cancel(BREAK_NOTIFICATION_ID) }
    }

    fun sendDailyLimitNotification(
        appName: String,
        usedOpens: Int,
        maxOpens: Int,
        reminderMessage: String,
        playSound: Boolean,
        vibrate: Boolean
    ) {
        if (vibrate) {
            triggerGentleVibration()
        }
        if (!canNotify()) return

        val breakIntent = PendingIntent.getActivity(
            context,
            2,
            Intent(context, BreakLockActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = "$appName daily limit reached ($usedOpens/$maxOpens opens)"
        val body = "You've reached today's open limit for $appName. $reminderMessage"

        val builder = NotificationCompat.Builder(context, CHANNEL_BREAK_ID)
            .setSmallIcon(R.drawable.ic_stat_stillness)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(breakIntent)

        if (!playSound) {
            builder.setSilent(true)
        }

        try {
            NotificationManagerCompat.from(context).notify(BREAK_NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun sendResumeGuardNotification() {
        if (!canNotify()) return
        val openAppIntent = PendingIntent.getActivity(
            context,
            4,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BREAK_ID)
            .setSmallIcon(R.drawable.ic_stat_stillness)
            .setContentTitle(context.getString(R.string.resume_guard_notification_title))
            .setContentText(context.getString(R.string.resume_guard_notification_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(RESUME_GUARD_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun clearResumeGuardNotification() {
        runCatching { NotificationManagerCompat.from(context).cancel(RESUME_GUARD_NOTIFICATION_ID) }
    }

    fun sendGrayscaleRestoreWarningNotification() {
        if (!canNotify()) return
        val openAppIntent = PendingIntent.getActivity(
            context,
            6,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BREAK_ID)
            .setSmallIcon(R.drawable.ic_stat_stillness)
            .setContentTitle(context.getString(R.string.grayscale_restore_warning_title))
            .setContentText(context.getString(R.string.grayscale_restore_warning_text))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.grayscale_restore_warning_text))
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(GRAYSCALE_WARNING_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun clearGrayscaleRestoreWarningNotification() {
        runCatching { NotificationManagerCompat.from(context).cancel(GRAYSCALE_WARNING_NOTIFICATION_ID) }
    }

    private fun triggerGentleVibration() {
        runCatching {
            val pattern = longArrayOf(0L, 180L, 100L, 260L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, -1)
                }
            }
        }
    }

    private fun canNotify(): Boolean {
        val systemEnabled = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
        if (!systemEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            true
        }
    }
}
