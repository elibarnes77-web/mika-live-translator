package com.livetranslator.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Teal,
    onPrimary = Color(0xFF003734),
    primaryContainer = TealDeep,
    onPrimaryContainer = TealSoft,
    secondary = Amber,
    onSecondary = Color(0xFF3A2A00),
    background = Ink,
    onBackground = Mist,
    surface = InkRaised,
    onSurface = Mist,
    surfaceVariant = InkCard,
    onSurfaceVariant = MistMuted,
    outline = Hairline,
    error = Coral,
    onError = Color(0xFF3B0907),
)

@Composable
fun LiveTranslatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content,
    )
}
