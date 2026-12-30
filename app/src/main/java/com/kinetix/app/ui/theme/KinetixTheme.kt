package com.kinetix.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class KinetixPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val glassFill: Color,
    val hairlineRim: Color,
    val cyanPrimary: Color,
    val cyanBright: Color,
    val cyanDeep: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color,
    val amber: Color,
    val danger: Color,
    val pillInactive: Color
)

val ObsidianPalette = KinetixPalette(
    background = Color(0xFF0B0D10),
    surface = Color(0xFF14181F),
    surfaceElevated = Color(0xFF1B2029),
    glassFill = Color(0xCC14181F),
    hairlineRim = Color(0x1FFFFFFF),
    cyanPrimary = Color(0xFF00E5FF),
    cyanBright = Color(0xFF38BDF8),
    cyanDeep = Color(0xFF0284C7),
    textPrimary = Color(0xFFF3F6FA),
    textSecondary = Color(0xFF9AA4B2),
    textMuted = Color(0xFF6B7686),
    success = Color(0xFF34D399),
    amber = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    pillInactive = Color(0xFF1E242E)
)

val LightGlassPalette = KinetixPalette(
    background = Color(0xFFF1F5F9),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE8EEF5),
    glassFill = Color(0xE6FFFFFF),
    hairlineRim = Color(0x220F172A),
    cyanPrimary = Color(0xFF0284C7),
    cyanBright = Color(0xFF0EA5E9),
    cyanDeep = Color(0xFF0369A1),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    success = Color(0xFF059669),
    amber = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    pillInactive = Color(0xFFE2E8F0)
)

val LocalKinetixPalette = staticCompositionLocalOf { ObsidianPalette }

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

private val KinetixTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 1.6.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = 0.2.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.5.sp
    )
)

@Composable
fun KinetixTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) ObsidianPalette else LightGlassPalette
    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.cyanPrimary,
            secondary = palette.cyanBright,
            tertiary = palette.cyanDeep,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceElevated,
            onPrimary = Color(0xFF06131A),
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.cyanPrimary,
            secondary = palette.cyanBright,
            tertiary = palette.cyanDeep,
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceElevated,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalKinetixPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KinetixTypography,
            content = content
        )
    }
}
