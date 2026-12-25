package com.lenshub.glasses.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Apple Human Interface Guidelines (iOS 18 / visionOS) palette.
 * Supports both crisp Apple Light (default) and Apple OLED Dark appearances.
 */
data class ApplePalette(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val grouped: Color,
    val separator: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val blue: Color,
    val green: Color,
    val red: Color,
    val orange: Color,
    val indigo: Color,
    val pillBg: Color,
    val tabBarBg: Color
)

val AppleLightPalette = ApplePalette(
    isDark = false,
    canvas = Color(0xFFF5F5F7),
    card = Color(0xFFFFFFFF),
    grouped = Color(0xFFEBEBF0),
    separator = Color(0xFFE5E5EA),
    label = Color(0xFF1D1D1F),
    secondaryLabel = Color(0xFF6E6E73),
    tertiaryLabel = Color(0xFF8E8E93),
    blue = Color(0xFF007AFF),
    green = Color(0xFF34C759),
    red = Color(0xFFFF3B30),
    orange = Color(0xFFFF9500),
    indigo = Color(0xFF5856D6),
    pillBg = Color(0xFFE8E8ED),
    tabBarBg = Color(0xF5FFFFFF)
)

val AppleDarkPalette = ApplePalette(
    isDark = true,
    canvas = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    grouped = Color(0xFF2C2C2E),
    separator = Color(0xFF38383A),
    label = Color(0xFFF5F5F7),
    secondaryLabel = Color(0xFF98989D),
    tertiaryLabel = Color(0xFF636366),
    blue = Color(0xFF0A84FF),
    green = Color(0xFF30D158),
    red = Color(0xFFFF453A),
    orange = Color(0xFFFF9F0A),
    indigo = Color(0xFF5E5CE6),
    pillBg = Color(0xFF2C2C2E),
    tabBarBg = Color(0xF51C1C1E)
)

val LocalApplePalette = staticCompositionLocalOf { AppleLightPalette }

private val AppleTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 21.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    )
)

@Composable
fun LensHubTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) AppleDarkPalette else AppleLightPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.blue,
            onPrimary = Color.White,
            secondary = palette.green,
            onSecondary = Color.White,
            tertiary = palette.indigo,
            background = palette.canvas,
            onBackground = palette.label,
            surface = palette.card,
            onSurface = palette.label,
            surfaceVariant = palette.grouped,
            onSurfaceVariant = palette.secondaryLabel,
            error = palette.red,
            outline = palette.separator
        )
    } else {
        lightColorScheme(
            primary = palette.blue,
            onPrimary = Color.White,
            secondary = palette.green,
            onSecondary = Color.White,
            tertiary = palette.indigo,
            background = palette.canvas,
            onBackground = palette.label,
            surface = palette.card,
            onSurface = palette.label,
            surfaceVariant = palette.grouped,
            onSurfaceVariant = palette.secondaryLabel,
            error = palette.red,
            outline = palette.separator
        )
    }

    CompositionLocalProvider(LocalApplePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppleTypography,
            content = content
        )
    }
}
