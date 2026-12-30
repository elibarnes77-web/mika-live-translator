package com.livetranslator.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NeonDark = darkColorScheme(
    primary = Color(0xFF3DDCFF),
    onPrimary = Color(0xFF041018),
    primaryContainer = Color(0xFF1E6BFF),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF3DDC84),
    onSecondary = Color(0xFF04140C),
    secondaryContainer = Color(0xFF1F8F55),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFE14BFF),
    background = Color(0xFF070B16),
    onBackground = Color(0xFFF4F7FF),
    surface = Color(0xFF12182A),
    onSurface = Color(0xFFF4F7FF),
    surfaceVariant = Color(0xFF1A2238),
    onSurfaceVariant = Color(0xFFC5CEE0),
    outline = Color(0xFF2C3650),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF3B0907),
)

@Composable
fun LiveTranslatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NeonDark,
        typography = Typography,
        content = content,
    )
}
