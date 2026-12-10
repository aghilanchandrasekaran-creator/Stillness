package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppAccentPalette
import com.example.data.preferences.AppThemeMode

private val LocalStillnessPalette = staticCompositionLocalOf {
    buildStillnessPalette(isDark = true, accent = AppAccentPalette.SAGE)
}

object StillnessThemeTokens {
    val colors: StillnessPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalStillnessPalette.current
}

private val StillnessShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun isThemeDark(themeMode: AppThemeMode): Boolean {
    return when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

@Composable
fun StillnessTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accentPalette: AppAccentPalette = AppAccentPalette.SAGE,
    content: @Composable () -> Unit
) {
    val dark = isThemeDark(themeMode)
    val palette = remember(dark, accentPalette) {
        buildStillnessPalette(isDark = dark, accent = accentPalette)
    }

    val colorScheme = remember(palette) {
        if (dark) {
            darkColorScheme(
                primary = palette.primary,
                onPrimary = palette.onPrimary,
                primaryContainer = palette.primaryContainer,
                onPrimaryContainer = palette.primarySoftText,
                secondary = palette.primaryDeep,
                onSecondary = palette.textPrimary,
                secondaryContainer = palette.surfaceElevated,
                onSecondaryContainer = palette.primarySoftText,
                tertiary = palette.alert,
                onTertiary = palette.onPrimary,
                tertiaryContainer = palette.alertContainer,
                onTertiaryContainer = palette.alert,
                error = palette.error,
                onError = palette.onPrimary,
                errorContainer = palette.errorContainer,
                onErrorContainer = palette.error,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceElevated,
                onSurfaceVariant = palette.textSecondary,
                surfaceContainerLowest = palette.background,
                surfaceContainerLow = palette.surface,
                surfaceContainer = palette.surfaceElevated,
                surfaceContainerHigh = palette.surfaceHigh,
                outline = palette.border,
                outlineVariant = palette.border
            )
        } else {
            lightColorScheme(
                primary = palette.primary,
                onPrimary = palette.onPrimary,
                primaryContainer = palette.primaryContainer,
                onPrimaryContainer = palette.primarySoftText,
                secondary = palette.primaryDeep,
                onSecondary = palette.onPrimary,
                secondaryContainer = palette.surfaceElevated,
                onSecondaryContainer = palette.primarySoftText,
                tertiary = palette.alert,
                onTertiary = palette.onPrimary,
                tertiaryContainer = palette.alertContainer,
                onTertiaryContainer = palette.alert,
                error = palette.error,
                onError = palette.onPrimary,
                errorContainer = palette.errorContainer,
                onErrorContainer = palette.error,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceElevated,
                onSurfaceVariant = palette.textSecondary,
                surfaceContainerLowest = palette.surface,
                surfaceContainerLow = palette.surface,
                surfaceContainer = palette.surfaceElevated,
                surfaceContainerHigh = palette.surfaceHigh,
                outline = palette.border,
                outlineVariant = palette.border
            )
        }
    }

    CompositionLocalProvider(LocalStillnessPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StillnessTypography,
            shapes = StillnessShapes,
            content = content
        )
    }
}
