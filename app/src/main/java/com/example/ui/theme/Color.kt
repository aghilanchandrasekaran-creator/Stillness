package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.example.data.preferences.AppAccentPalette

// Base brand defaults (used as fallback / preview references)
val OledBlack = Color(0xFF000000)
val ObsidianSurface = Color(0xFF0B0E0C)
val ObsidianElevated = Color(0xFF121714)
val ObsidianCardHigh = Color(0xFF18201B)
val ObsidianBorder = Color(0xFF1F2822)

val SagePrimary = Color(0xFF84A98C)
val SageBright = Color(0xFFA3C4AB)
val SageDeep = Color(0xFF52796F)
val SageContainer = Color(0xFF1C2B21)
val SageMist = Color(0xFFCAD2C5)

val WarmOffWhite = Color(0xFFF2F5F3)
val MutedSlateSage = Color(0xFF8E9B92)
val SubtleDimText = Color(0xFF5C6960)

val TerracottaAlert = Color(0xFFD4A373)
val TerracottaContainer = Color(0xFF2B2118)
val SoftRoseError = Color(0xFFE07A5F)
val SoftRoseContainer = Color(0xFF2E1A16)

@Immutable
data class StillnessPalette(
    val isDark: Boolean,
    val accentPalette: AppAccentPalette,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHigh: Color,
    val border: Color,
    val primary: Color,
    val primaryBright: Color,
    val primaryDeep: Color,
    val primaryContainer: Color,
    val primarySoftText: Color,
    val onPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDim: Color,
    val alert: Color,
    val alertContainer: Color,
    val error: Color,
    val errorContainer: Color
)

fun accentPreviewSwatch(palette: AppAccentPalette, isDark: Boolean): Color {
    return when (palette) {
        AppAccentPalette.SAGE -> if (isDark) Color(0xFF84A98C) else Color(0xFF4A7456)
        AppAccentPalette.MIST -> if (isDark) Color(0xFF7BA3B8) else Color(0xFF3D6D85)
        AppAccentPalette.SAND -> if (isDark) Color(0xFFC6A47E) else Color(0xFF84633E)
        AppAccentPalette.DUSK -> if (isDark) Color(0xFFA799C4) else Color(0xFF645487)
        AppAccentPalette.STONE -> if (isDark) Color(0xFFC8CECA) else Color(0xFF363B38)
    }
}

fun buildStillnessPalette(
    isDark: Boolean,
    accent: AppAccentPalette
): StillnessPalette {
    return if (isDark) {
        when (accent) {
            AppAccentPalette.SAGE -> StillnessPalette(
                isDark = true,
                accentPalette = accent,
                background = OledBlack,
                surface = Color(0xFF0B0E0C),
                surfaceElevated = Color(0xFF121714),
                surfaceHigh = Color(0xFF18201B),
                border = Color(0xFF1F2822),
                primary = Color(0xFF84A98C),
                primaryBright = Color(0xFFA3C4AB),
                primaryDeep = Color(0xFF52796F),
                primaryContainer = Color(0xFF1C2B21),
                primarySoftText = Color(0xFFCAD2C5),
                onPrimary = OledBlack,
                textPrimary = Color(0xFFF2F5F3),
                textSecondary = Color(0xFF8E9B92),
                textDim = Color(0xFF5C6960),
                alert = TerracottaAlert,
                alertContainer = TerracottaContainer,
                error = SoftRoseError,
                errorContainer = SoftRoseContainer
            )
            AppAccentPalette.MIST -> StillnessPalette(
                isDark = true,
                accentPalette = accent,
                background = OledBlack,
                surface = Color(0xFF0A0D0F),
                surfaceElevated = Color(0xFF11161A),
                surfaceHigh = Color(0xFF171F24),
                border = Color(0xFF1E272E),
                primary = Color(0xFF7BA3B8),
                primaryBright = Color(0xFF9EC2D4),
                primaryDeep = Color(0xFF4E748A),
                primaryContainer = Color(0xFF16252D),
                primarySoftText = Color(0xFFC2D4DE),
                onPrimary = OledBlack,
                textPrimary = Color(0xFFF1F4F6),
                textSecondary = Color(0xFF8D9AA2),
                textDim = Color(0xFF5B676E),
                alert = TerracottaAlert,
                alertContainer = TerracottaContainer,
                error = SoftRoseError,
                errorContainer = SoftRoseContainer
            )
            AppAccentPalette.SAND -> StillnessPalette(
                isDark = true,
                accentPalette = accent,
                background = OledBlack,
                surface = Color(0xFF0E0C0A),
                surfaceElevated = Color(0xFF161310),
                surfaceHigh = Color(0xFF1F1B16),
                border = Color(0xFF28221C),
                primary = Color(0xFFC6A47E),
                primaryBright = Color(0xFFDEC09E),
                primaryDeep = Color(0xFF8B6D4B),
                primaryContainer = Color(0xFF292117),
                primarySoftText = Color(0xFFDDD0C0),
                onPrimary = OledBlack,
                textPrimary = Color(0xFFF5F3F0),
                textSecondary = Color(0xFF9C9389),
                textDim = Color(0xFF696057),
                alert = Color(0xFFE09F67),
                alertContainer = Color(0xFF2D2014),
                error = SoftRoseError,
                errorContainer = SoftRoseContainer
            )
            AppAccentPalette.DUSK -> StillnessPalette(
                isDark = true,
                accentPalette = accent,
                background = OledBlack,
                surface = Color(0xFF0C0B0F),
                surfaceElevated = Color(0xFF14121A),
                surfaceHigh = Color(0xFF1C1924),
                border = Color(0xFF252130),
                primary = Color(0xFFA799C4),
                primaryBright = Color(0xFFC3B7DB),
                primaryDeep = Color(0xFF736494),
                primaryContainer = Color(0xFF211D2B),
                primarySoftText = Color(0xFFD1CBE0),
                onPrimary = OledBlack,
                textPrimary = Color(0xFFF3F2F6),
                textSecondary = Color(0xFF9690A1),
                textDim = Color(0xFF635E6E),
                alert = TerracottaAlert,
                alertContainer = TerracottaContainer,
                error = SoftRoseError,
                errorContainer = SoftRoseContainer
            )
            AppAccentPalette.STONE -> StillnessPalette(
                isDark = true,
                accentPalette = accent,
                background = OledBlack,
                surface = Color(0xFF0B0B0B),
                surfaceElevated = Color(0xFF141414),
                surfaceHigh = Color(0xFF1C1C1C),
                border = Color(0xFF252525),
                primary = Color(0xFFC8CECA),
                primaryBright = Color(0xFFE3E8E4),
                primaryDeep = Color(0xFF7E8580),
                primaryContainer = Color(0xFF212322),
                primarySoftText = Color(0xFFD4D8D5),
                onPrimary = OledBlack,
                textPrimary = Color(0xFFF3F4F3),
                textSecondary = Color(0xFF949895),
                textDim = Color(0xFF626663),
                alert = TerracottaAlert,
                alertContainer = TerracottaContainer,
                error = SoftRoseError,
                errorContainer = SoftRoseContainer
            )
        }
    } else {
        when (accent) {
            AppAccentPalette.SAGE -> StillnessPalette(
                isDark = false,
                accentPalette = accent,
                background = Color(0xFFF6F8F6),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFEEF2EF),
                surfaceHigh = Color(0xFFE2E8E3),
                border = Color(0xFFDCE3DE),
                primary = Color(0xFF4A7456),
                primaryBright = Color(0xFF395D44),
                primaryDeep = Color(0xFF6B9476),
                primaryContainer = Color(0xFFE1ECE4),
                primarySoftText = Color(0xFF2F4D38),
                onPrimary = Color(0xFFFFFFFF),
                textPrimary = Color(0xFF141916),
                textSecondary = Color(0xFF5A655E),
                textDim = Color(0xFF87928B),
                alert = Color(0xFFB36A2E),
                alertContainer = Color(0xFFF6EAE0),
                error = Color(0xFFC24B36),
                errorContainer = Color(0xFFFBE9E6)
            )
            AppAccentPalette.MIST -> StillnessPalette(
                isDark = false,
                accentPalette = accent,
                background = Color(0xFFF5F8FA),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFEDF2F5),
                surfaceHigh = Color(0xFFE1E8ED),
                border = Color(0xFFD9E2E8),
                primary = Color(0xFF3D6D85),
                primaryBright = Color(0xFF2D5569),
                primaryDeep = Color(0xFF608EA6),
                primaryContainer = Color(0xFFDFECF2),
                primarySoftText = Color(0xFF264859),
                onPrimary = Color(0xFFFFFFFF),
                textPrimary = Color(0xFF13181C),
                textSecondary = Color(0xFF59646B),
                textDim = Color(0xFF869198),
                alert = Color(0xFFB36A2E),
                alertContainer = Color(0xFFF6EAE0),
                error = Color(0xFFC24B36),
                errorContainer = Color(0xFFFBE9E6)
            )
            AppAccentPalette.SAND -> StillnessPalette(
                isDark = false,
                accentPalette = accent,
                background = Color(0xFFF9F7F4),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFF3EFE9),
                surfaceHigh = Color(0xFFE9E2D8),
                border = Color(0xFFE4DDD3),
                primary = Color(0xFF84633E),
                primaryBright = Color(0xFF694D2E),
                primaryDeep = Color(0xFFA6845E),
                primaryContainer = Color(0xFFF1E8DD),
                primarySoftText = Color(0xFF543E25),
                onPrimary = Color(0xFFFFFFFF),
                textPrimary = Color(0xFF1B1814),
                textSecondary = Color(0xFF696157),
                textDim = Color(0xFF948C81),
                alert = Color(0xFFB55D26),
                alertContainer = Color(0xFFF7E7DC),
                error = Color(0xFFC24B36),
                errorContainer = Color(0xFFFBE9E6)
            )
            AppAccentPalette.DUSK -> StillnessPalette(
                isDark = false,
                accentPalette = accent,
                background = Color(0xFFF7F6FA),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFF0EEF5),
                surfaceHigh = Color(0xFFE4E0ED),
                border = Color(0xFFE0DCE8),
                primary = Color(0xFF645487),
                primaryBright = Color(0xFF4F406E),
                primaryDeep = Color(0xFF8272A6),
                primaryContainer = Color(0xFFEAE5F4),
                primarySoftText = Color(0xFF3E3159),
                onPrimary = Color(0xFFFFFFFF),
                textPrimary = Color(0xFF17151C),
                textSecondary = Color(0xFF615C6B),
                textDim = Color(0xFF8D8896),
                alert = Color(0xFFB36A2E),
                alertContainer = Color(0xFFF6EAE0),
                error = Color(0xFFC24B36),
                errorContainer = Color(0xFFFBE9E6)
            )
            AppAccentPalette.STONE -> StillnessPalette(
                isDark = false,
                accentPalette = accent,
                background = Color(0xFFF7F7F7),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFEFEFEF),
                surfaceHigh = Color(0xFFE4E4E4),
                border = Color(0xFFE0E0E0),
                primary = Color(0xFF363B38),
                primaryBright = Color(0xFF1E2220),
                primaryDeep = Color(0xFF636A66),
                primaryContainer = Color(0xFFE8EAE9),
                primarySoftText = Color(0xFF282C2A),
                onPrimary = Color(0xFFFFFFFF),
                textPrimary = Color(0xFF151615),
                textSecondary = Color(0xFF5F6360),
                textDim = Color(0xFF8B8F8C),
                alert = Color(0xFFB36A2E),
                alertContainer = Color(0xFFF6EAE0),
                error = Color(0xFFC24B36),
                errorContainer = Color(0xFFFBE9E6)
            )
        }
    }
}

fun artworkTintColorFilter(accent: AppAccentPalette): ColorFilter? {
    if (accent == AppAccentPalette.SAGE) return null
    val (rWeight, gWeight, bWeight) = when (accent) {
        AppAccentPalette.MIST -> Triple(0.68f, 0.90f, 1.12f)
        AppAccentPalette.SAND -> Triple(1.12f, 0.92f, 0.68f)
        AppAccentPalette.DUSK -> Triple(0.92f, 0.80f, 1.12f)
        AppAccentPalette.STONE -> Triple(0.95f, 0.95f, 0.95f)
        AppAccentPalette.SAGE -> Triple(1f, 1f, 1f)
    }
    val matrix = ColorMatrix(
        floatArrayOf(
            0.2126f * rWeight, 0.7152f * rWeight, 0.0722f * rWeight, 0f, 0f,
            0.2126f * gWeight, 0.7152f * gWeight, 0.0722f * gWeight, 0f, 0f,
            0.2126f * bWeight, 0.7152f * bWeight, 0.0722f * bWeight, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    return ColorFilter.colorMatrix(matrix)
}
