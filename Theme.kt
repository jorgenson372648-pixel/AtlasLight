package com.atlaslight.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7C5CFF),
    onPrimary = Color.White,
    secondary = Color(0xFF00E5C0),
    onSecondary = Color.Black,
    background = Color(0xFF0D0D0F),
    surface = Color(0xFF16161A),
    surfaceVariant = Color(0xFF1E1E24),
    onBackground = Color(0xFFE8E8ED),
    onSurface = Color(0xFFE8E8ED),
    onSurfaceVariant = Color(0xFFA0A0B0),
    outline = Color(0xFF2A2A32)
)

@Composable
fun AtlasTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = Typography(),
        content = content
    )
}
