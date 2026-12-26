package com.example.service

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.example.data.preferences.AppAccentPalette
import com.example.data.preferences.AppThemeMode
import com.example.ui.theme.buildStillnessPalette

class BreakOverlayController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var overlayView: View? = null
    private var badgeTextView: TextView? = null
    private var timerTextView: TextView? = null
    private var subtitleTextView: TextView? = null
    private var messageTextView: TextView? = null
    private var homeButtonView: Button? = null
    private var noteTextView: TextView? = null

    private var appliedStyleKey: Pair<Boolean, AppAccentPalette>? = null
    private val overlayGeneration = java.util.concurrent.atomic.AtomicLong(0L)

    fun showBreakOverlay(
        appName: String,
        remainingSeconds: Int,
        totalSeconds: Int,
        reminderMessage: String,
        showEyeCareTips: Boolean,
        themeMode: AppThemeMode = AppThemeMode.DARK,
        accentPalette: AppAccentPalette = AppAccentPalette.SAGE,
        onOverlayReady: (() -> Unit)? = null
    ) {
        val requestGen = overlayGeneration.get()
        mainHandler.post {
            if (requestGen != overlayGeneration.get()) return@post
            if (!canDrawOverlaysSafe()) {
                onOverlayReady?.invoke()
                return@post
            }
            if (overlayView == null) {
                createAndAttachOverlay(themeMode, accentPalette)
            } else {
                applyStyle(themeMode, accentPalette)
            }
            if (overlayView != null) {
                runCatching { bindContent(appName, remainingSeconds, reminderMessage, showEyeCareTips) }
            }
            onOverlayReady?.invoke()
        }
    }

    fun updateRemainingSeconds(
        remainingSeconds: Int,
        totalSeconds: Int,
        appName: String,
        reminderMessage: String,
        showEyeCareTips: Boolean,
        themeMode: AppThemeMode = AppThemeMode.DARK,
        accentPalette: AppAccentPalette = AppAccentPalette.SAGE
    ) {
        val requestGen = overlayGeneration.get()
        mainHandler.post {
            if (requestGen != overlayGeneration.get()) return@post
            if (overlayView != null) {
                applyStyle(themeMode, accentPalette)
                bindContent(appName, remainingSeconds, reminderMessage, showEyeCareTips)
            }
        }
    }

    fun showDailyLimitOverlay(
        appName: String,
        usedOpens: Int,
        maxOpens: Int,
        reminderMessage: String,
        showEyeCareTips: Boolean,
        themeMode: AppThemeMode = AppThemeMode.DARK,
        accentPalette: AppAccentPalette = AppAccentPalette.SAGE,
        onOverlayReady: (() -> Unit)? = null
    ) {
        val requestGen = overlayGeneration.get()
        mainHandler.post {
            if (requestGen != overlayGeneration.get()) return@post
            if (!canDrawOverlaysSafe()) {
                onOverlayReady?.invoke()
                return@post
            }
            if (overlayView == null) {
                createAndAttachOverlay(themeMode, accentPalette)
            } else {
                applyStyle(themeMode, accentPalette)
            }
            if (overlayView != null) {
                badgeTextView?.text = "DAILY OPEN LIMIT REACHED"
                timerTextView?.text = "$usedOpens / $maxOpens"
                subtitleTextView?.text = "$appName locked for the rest of today"
                val tipSuffix = if (showEyeCareTips) {
                    "\n\n20-20-20 Rule: Rest your eyes and return tomorrow or update your limit in Settings."
                } else {
                    ""
                }
                messageTextView?.text = "$reminderMessage$tipSuffix"
            }
            onOverlayReady?.invoke()
        }
    }

    fun dismissOverlay() {
        overlayGeneration.incrementAndGet()
        mainHandler.post {
            overlayView?.let { view ->
                runCatching { windowManager.removeView(view) }
            }
            clearOverlayReferences()
        }
    }

    private fun canDrawOverlaysSafe(): Boolean {
        return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    }

    private fun clearOverlayReferences() {
        overlayView = null
        badgeTextView = null
        timerTextView = null
        subtitleTextView = null
        messageTextView = null
        homeButtonView = null
        noteTextView = null
        appliedStyleKey = null
    }

    private fun resolveIsDark(themeMode: AppThemeMode): Boolean {
        return when (themeMode) {
            AppThemeMode.DARK -> true
            AppThemeMode.LIGHT -> false
            AppThemeMode.SYSTEM -> {
                val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightMask == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun createAndAttachOverlay(
        themeMode: AppThemeMode,
        accentPalette: AppAccentPalette
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(40), dp(28), dp(40))
        }

        val badge = TextView(context).apply {
            text = "STRICT BREAK COOLDOWN"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        badgeTextView = badge

        val subtitle = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, dp(8))
        }
        subtitleTextView = subtitle

        val timer = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 58f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(18))
        }
        timerTextView = timer

        val message = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setLineSpacing(dp(4).toFloat(), 1.1f)
            setPadding(dp(12), dp(8), dp(12), dp(28))
        }
        messageTextView = message

        val homeButton = Button(context).apply {
            text = "Return to Home Screen"
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setPadding(dp(26), dp(14), dp(26), dp(14))
            setOnClickListener {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { context.startActivity(homeIntent) }
                dismissOverlay()
            }
        }
        homeButtonView = homeButton

        val note = TextView(context).apply {
            text = "Selected apps stay locked until the timer completes."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        }
        noteTextView = note

        root.addView(badge)
        root.addView(subtitle)
        root.addView(timer)
        root.addView(message)
        root.addView(homeButton)
        root.addView(note)

        overlayView = root
        applyStyle(themeMode, accentPalette)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        runCatching {
            windowManager.addView(root, params)
        }.onFailure {
            clearOverlayReferences()
        }
    }

    private fun applyStyle(
        themeMode: AppThemeMode,
        accentPalette: AppAccentPalette
    ) {
        val isDark = resolveIsDark(themeMode)
        val styleKey = isDark to accentPalette
        if (appliedStyleKey == styleKey) return
        appliedStyleKey = styleKey

        val palette = buildStillnessPalette(isDark = isDark, accent = accentPalette)
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val bgBase = palette.background.toArgb()
        val overlayBg = Color.argb(
            250,
            Color.red(bgBase),
            Color.green(bgBase),
            Color.blue(bgBase)
        )
        overlayView?.setBackgroundColor(overlayBg)

        badgeTextView?.apply {
            setTextColor(palette.primary.toArgb())
            background = GradientDrawable().apply {
                setColor(palette.primaryContainer.toArgb())
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), palette.primaryDeep.toArgb())
            }
        }
        subtitleTextView?.setTextColor(palette.textSecondary.toArgb())
        timerTextView?.setTextColor(palette.textPrimary.toArgb())
        messageTextView?.setTextColor(palette.primarySoftText.toArgb())
        homeButtonView?.apply {
            setTextColor(palette.onPrimary.toArgb())
            background = GradientDrawable().apply {
                setColor(palette.primary.toArgb())
                cornerRadius = dp(16).toFloat()
            }
        }
        noteTextView?.setTextColor(palette.textDim.toArgb())
    }

    private fun bindContent(
        appName: String,
        remainingSeconds: Int,
        reminderMessage: String,
        showEyeCareTips: Boolean
    ) {
        badgeTextView?.text = "STRICT BREAK COOLDOWN"
        val mins = remainingSeconds / 60
        val secs = remainingSeconds % 60
        timerTextView?.text = String.format("%02d:%02d", mins, secs)

        subtitleTextView?.text = if (appName.isNotBlank()) {
            "$appName paused • Break remaining"
        } else {
            "Break remaining"
        }

        val tipSuffix = if (showEyeCareTips) {
            "\n\n20-20-20 Rule: Look at an object 20 feet away to relax eye focus."
        } else {
            ""
        }
        messageTextView?.text = "$reminderMessage$tipSuffix"
    }
}
