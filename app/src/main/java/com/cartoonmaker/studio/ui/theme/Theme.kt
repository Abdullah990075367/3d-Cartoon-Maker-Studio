package com.cartoonmaker.studio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val StudioBg = Color(0xFF0F172A)
val StudioSurface = Color(0xFF1E293B)
val StudioCard = Color(0xFF283548)
val StudioPrimary = Color(0xFF38BDF8)
val StudioAccent = Color(0xFF8B5CF6)
val StudioSuccess = Color(0xFF22C55E)
val StudioWarn = Color(0xFFFACC15)
val StudioDanger = Color(0xFFEF4444)

private val DarkColors = darkColorScheme(
    primary = StudioPrimary,
    secondary = StudioAccent,
    background = StudioBg,
    surface = StudioSurface,
    surfaceVariant = StudioCard,
    onPrimary = Color(0xFF091220),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9)
)

@Composable
fun CartoonStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
