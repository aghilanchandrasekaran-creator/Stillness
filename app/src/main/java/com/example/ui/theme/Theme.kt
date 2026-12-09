package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StillnessDarkColorScheme = darkColorScheme(
    primary = SagePrimary,
    onPrimary = OledBlack,
    primaryContainer = SageContainer,
    onPrimaryContainer = SageMist,
    secondary = SageDeep,
    onSecondary = WarmOffWhite,
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = SageMist,
    tertiary = TerracottaAlert,
    onTertiary = OledBlack,
    tertiaryContainer = TerracottaContainer,
    onTertiaryContainer = TerracottaAlert,
    error = SoftRoseError,
    onError = OledBlack,
    errorContainer = SoftRoseContainer,
    onErrorContainer = SoftRoseError,
    background = OledBlack,
    onBackground = WarmOffWhite,
    surface = ObsidianSurface,
    onSurface = WarmOffWhite,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = MutedSlateSage,
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianElevated,
    surfaceContainerHigh = ObsidianCardHigh,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder
)

private val StillnessShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StillnessTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StillnessDarkColorScheme,
        typography = StillnessTypography,
        shapes = StillnessShapes,
        content = content
    )
}
