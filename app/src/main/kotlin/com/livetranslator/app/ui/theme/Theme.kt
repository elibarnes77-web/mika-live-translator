package com.livetranslator.app.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FallbackDark = darkColorScheme(
    primary = Teal,
    onPrimary = Color(0xFF003734),
    primaryContainer = TealDeep,
    onPrimaryContainer = TealSoft,
    secondary = Amber,
    onSecondary = Color(0xFF3A2A00),
    tertiary = Color(0xFF9BB7FF),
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
    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = dynamicDarkColorScheme(LocalContext.current)
        dynamic.copy(
            background = Ink,
            surface = InkRaised,
            surfaceVariant = InkCard,
            onBackground = Mist,
            onSurface = Mist,
        )
    } else {
        FallbackDark
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography,
        content = content,
    )
}
