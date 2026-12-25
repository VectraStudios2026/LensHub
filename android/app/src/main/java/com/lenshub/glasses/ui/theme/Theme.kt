package com.lenshub.glasses.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B0E14)
val SurfaceDark = Color(0xFF141923)
val SurfaceElevated = Color(0xFF1C2331)
val AccentOrange = Color(0xFFFF5A1F)
val AccentOrangeSoft = Color(0x33FF5A1F)
val LiveGreen = Color(0xFF10B981)
val PttRed = Color(0xFFEF4444)
val InfoBlue = Color(0xFF3B82F6)
val TextPrimary = Color(0xFFF3F4F6)
val TextSecondary = Color(0xFF9CA3AF)
val BorderSubtle = Color(0xFF273142)

private val LensHubColors = darkColorScheme(
    primary = AccentOrange,
    onPrimary = Color.White,
    secondary = LiveGreen,
    onSecondary = Color.Black,
    tertiary = InfoBlue,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = PttRed,
    outline = BorderSubtle
)

@Composable
fun LensHubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LensHubColors,
        content = content
    )
}
