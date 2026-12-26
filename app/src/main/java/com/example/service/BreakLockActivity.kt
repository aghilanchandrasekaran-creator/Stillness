package com.example.service

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.StillnessApplication
import com.example.data.preferences.WellnessSettings
import com.example.ui.theme.StillnessTheme
import com.example.ui.theme.StillnessThemeTokens
import com.example.ui.theme.WarmOffWhite
import com.example.ui.theme.artworkTintColorFilter
import com.example.ui.theme.isThemeDark

class BreakLockActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )

        val app = application as StillnessApplication
        // Dismiss WindowManager overlay while full-screen BreakLockActivity is active
        app.overlayController.dismissOverlay()

        setContent {
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = WellnessSettings()
            )
            val dark = isThemeDark(settings.themeMode)

            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) {
                        SystemBarStyle.dark(android.graphics.Color.BLACK)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (dark) {
                        SystemBarStyle.dark(android.graphics.Color.BLACK)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            StillnessTheme(
                themeMode = settings.themeMode,
                accentPalette = settings.accentPalette
            ) {
                val liveState by app.coordinator.liveState.collectAsStateWithLifecycle()
                val webLiveState by app.webCoordinator.webLiveState.collectAsStateWithLifecycle()

                val isAnyBreakActive = liveState.isOnBreak ||
                    liveState.isDailyOpenLimitLocked ||
                    webLiveState.isOnWebBreak

                LaunchedEffect(isAnyBreakActive) {
                    if (!isAnyBreakActive) {
                        finish()
                    }
                }

                // Prevent backing out of the strict cooldown or daily limit lock
                BackHandler(enabled = true) {
                    goHome(app)
                }

                val displayAppName = when {
                    liveState.isOnBreak -> liveState.breakReasonAppName
                    webLiveState.isOnWebBreak -> webLiveState.breakReasonLabel
                    else -> liveState.dailyLimitAppName
                }
                val displayRemainingSeconds = when {
                    liveState.isOnBreak -> liveState.breakRemainingSeconds
                    webLiveState.isOnWebBreak -> webLiveState.breakRemainingSeconds
                    else -> 0
                }
                val displayTotalSeconds = when {
                    liveState.isOnBreak -> liveState.breakTotalSeconds
                    webLiveState.isOnWebBreak -> webLiveState.breakTotalSeconds
                    else -> 1
                }
                val isDailyLimitOnly = !liveState.isOnBreak &&
                    !webLiveState.isOnWebBreak &&
                    liveState.isDailyOpenLimitLocked

                BreakLockScreen(
                    appName = displayAppName,
                    remainingSeconds = displayRemainingSeconds,
                    totalSeconds = displayTotalSeconds,
                    isDailyLimitLock = isDailyLimitOnly,
                    dailyUsed = liveState.dailyLimitUsed,
                    dailyMax = liveState.dailyLimitMax,
                    reminderMessage = liveState.reminderMessage,
                    showEyeCareTips = liveState.showEyeCareTips,
                    onGoHome = { goHome(app) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        (application as StillnessApplication).overlayController.dismissOverlay()
    }

    override fun onResume() {
        super.onResume()
        (application as StillnessApplication).overlayController.dismissOverlay()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            val pm = getSystemService(POWER_SERVICE) as? android.os.PowerManager
            if (pm?.isInteractive != false) {
                val app = application as StillnessApplication
                if (isDailyLimitOnly(app)) {
                    app.coordinator.clearDailyLimitPresentation()
                }
                finish()
            }
        }
    }

    private fun isDailyLimitOnly(app: StillnessApplication): Boolean {
        val live = app.coordinator.liveState.value
        val web = app.webCoordinator.webLiveState.value
        return !live.isOnBreak && !web.isOnWebBreak && live.isDailyOpenLimitLocked
    }

    private fun goHome(app: StillnessApplication) {
        if (isDailyLimitOnly(app)) {
            app.coordinator.clearDailyLimitPresentation()
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finishAndRemoveTask()
    }
}

@Composable
private fun BreakLockScreen(
    appName: String,
    remainingSeconds: Int,
    totalSeconds: Int,
    isDailyLimitLock: Boolean,
    dailyUsed: Int,
    dailyMax: Int,
    reminderMessage: String,
    showEyeCareTips: Boolean,
    onGoHome: () -> Unit
) {
    val tokens = StillnessThemeTokens.colors

    val progress = if (isDailyLimitLock) {
        1f
    } else if (totalSeconds > 0) {
        (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val infiniteTransition = rememberInfiniteTransition(label = "breath")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )

    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val formattedTimer = String.format("%02d:%02d", mins, secs)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top lock badge + thumbnail
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = tokens.primaryContainer,
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = stringResource(R.string.cd_lock_badge),
                            tint = tokens.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isDailyLimitLock) "DAILY OPEN LIMIT REACHED" else "STRICT COOLDOWN ACTIVE",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.primarySoftText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, tokens.border),
                    colors = CardDefaults.cardColors(containerColor = tokens.surfaceElevated)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_wellness_thumbnail_1796750600621),
                            contentDescription = stringResource(R.string.cd_wellness_thumbnail),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            colorFilter = artworkTintColorFilter(tokens.accentPalette)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.74f)
                                        )
                                    )
                                )
                        )
                        Text(
                            text = when {
                                isDailyLimitLock && appName.isNotBlank() -> "$appName daily opens reached"
                                appName.isNotBlank() -> "$appName paused for eye rest"
                                else -> "Take a mindful pause"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = WarmOffWhite,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(14.dp)
                        )
                    }
                }
            }

            // Center countdown ring
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 24.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size((210 * breathScale).dp)
                ) {
                    CircularProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.fillMaxSize(),
                        color = tokens.border,
                        strokeWidth = 6.dp,
                        strokeCap = StrokeCap.Round
                    )
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxSize(),
                        color = tokens.primary,
                        strokeWidth = 6.dp,
                        strokeCap = StrokeCap.Round
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isDailyLimitLock) "$dailyUsed/$dailyMax" else formattedTimer,
                            style = MaterialTheme.typography.displayLarge,
                            color = tokens.textPrimary,
                            modifier = Modifier.testTag("break_lock_countdown")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isDailyLimitLock) "OPENS USED TODAY" else "REST YOUR EYES",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = reminderMessage,
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.textPrimary,
                    textAlign = TextAlign.Center
                )

                if (showEyeCareTips) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = tokens.surfaceElevated,
                        border = BorderStroke(1.dp, tokens.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RemoveRedEye,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "20-20-20 Eye Wellness: Look away at something 20 feet away, blink slowly, and roll your shoulders.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            }

            // Bottom Home return
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onGoHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("break_lock_home_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Home,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "Return to Home Screen",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (isDailyLimitLock) {
                        "This app is locked for today after $dailyMax completed sessions."
                    } else {
                        "Cooldown cannot be skipped. Monitored apps remain locked."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textDim,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
