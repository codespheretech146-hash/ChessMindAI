package com.chessmind.ai.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.chessmind.ai.core.data.settings.AppVisualTheme

@Immutable
data class ChessMindPalette(
    val background: Color,
    val backgroundElevated: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val border: Color,
    val borderGlow: Color,
    val accent: Color,
    val accentMuted: Color,
    val accentSoft: Color,
    val cyan: Color,
    val amber: Color,
    val crimson: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val boardLight: Color,
    val boardDark: Color,
)

private val NeonObsidianPalette = ChessMindPalette(
    background = Color(0xFF040607),
    backgroundElevated = Color(0xFF090D10),
    surface = Color(0xFF0F151A),
    surfaceHigh = Color(0xFF161F26),
    border = Color(0xFF1E2A33),
    borderGlow = Color(0xFF00F57A),
    accent = Color(0xFF00F57A),
    accentMuted = Color(0xFF00BD5F),
    accentSoft = Color(0x2600F57A),
    cyan = Color(0xFF22D3EE),
    amber = Color(0xFFFBBF24),
    crimson = Color(0xFFFF4D5A),
    textPrimary = Color(0xFFF4F7FA),
    textSecondary = Color(0xFF94A3B8),
    textTertiary = Color(0xFF5A6B7B),
    boardLight = Color(0xFF2F4047),
    boardDark = Color(0xFF182429),
)

private val EmeraldVoidPalette = ChessMindPalette(
    background = Color(0xFF050A08),
    backgroundElevated = Color(0xFF0A1310),
    surface = Color(0xFF101D18),
    surfaceHigh = Color(0xFF172922),
    border = Color(0xFF20382F),
    borderGlow = Color(0xFF34D399),
    accent = Color(0xFF34D399),
    accentMuted = Color(0xFF10B981),
    accentSoft = Color(0x2634D399),
    cyan = Color(0xFF38BDF8),
    amber = Color(0xFFF59E0B),
    crimson = Color(0xFFFB7185),
    textPrimary = Color(0xFFECFDF5),
    textSecondary = Color(0xFF8FB0A2),
    textTertiary = Color(0xFF587569),
    boardLight = Color(0xFF364D43),
    boardDark = Color(0xFF1B2C24),
)

private val TacticalSlatePalette = ChessMindPalette(
    background = Color(0xFF07090C),
    backgroundElevated = Color(0xFF0E1217),
    surface = Color(0xFF141A21),
    surfaceHigh = Color(0xFF1C252F),
    border = Color(0xFF273340),
    borderGlow = Color(0xFF10F0A0),
    accent = Color(0xFF10F0A0),
    accentMuted = Color(0xFF0BB87D),
    accentSoft = Color(0x2410F0A0),
    cyan = Color(0xFF2DD4BF),
    amber = Color(0xFFFBBF24),
    crimson = Color(0xFFF87171),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textTertiary = Color(0xFF64748B),
    boardLight = Color(0xFF3B4957),
    boardDark = Color(0xFF202A33),
)

private val HighContrastPalette = ChessMindPalette(
    background = Color(0xFF000000),
    backgroundElevated = Color(0xFF0A0A0A),
    surface = Color(0xFF121212),
    surfaceHigh = Color(0xFF1C1C1C),
    border = Color(0xFF3A444A),
    borderGlow = Color(0xFF39FF88),
    accent = Color(0xFF39FF88),
    accentMuted = Color(0xFF22D468),
    accentSoft = Color(0x3339FF88),
    cyan = Color(0xFF40E0FF),
    amber = Color(0xFFFFD43B),
    crimson = Color(0xFFFF5566),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFD0DAE2),
    textTertiary = Color(0xFF8C9BA6),
    boardLight = Color(0xFF4B5B63),
    boardDark = Color(0xFF1D262B),
)

val LocalChessMindPalette = staticCompositionLocalOf { NeonObsidianPalette }

private val ChessMindTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.5.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun ChessMindTheme(
    visualTheme: AppVisualTheme = AppVisualTheme.NEON_OBSIDIAN,
    content: @Composable () -> Unit,
) {
    val palette = when (visualTheme) {
        AppVisualTheme.NEON_OBSIDIAN -> NeonObsidianPalette
        AppVisualTheme.EMERALD_VOID -> EmeraldVoidPalette
        AppVisualTheme.TACTICAL_SLATE -> TacticalSlatePalette
        AppVisualTheme.HIGH_CONTRAST -> HighContrastPalette
    }

    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = Color(0xFF021A0C),
        secondary = palette.cyan,
        onSecondary = Color(0xFF03171D),
        tertiary = palette.amber,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceHigh,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border,
        error = palette.crimson,
        onError = Color(0xFF200306),
    )

    CompositionLocalProvider(LocalChessMindPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ChessMindTypography,
            content = content,
        )
    }
}

object ChessMindTokens {
    val palette: ChessMindPalette
        @Composable get() = LocalChessMindPalette.current
}
