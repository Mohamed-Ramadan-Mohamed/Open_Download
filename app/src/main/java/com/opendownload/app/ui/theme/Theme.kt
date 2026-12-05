package com.opendownload.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F4C5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0ECF2),
    onPrimaryContainer = Color(0xFF052933),
    secondary = Color(0xFF1B7A8C),
    onSecondary = Color.White,
    background = Color(0xFFF7FAFB),
    surface = Color.White,
    surfaceVariant = Color(0xFFEAF1F3),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CE0E8),
    onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF0F4C5C),
    onPrimaryContainer = Color(0xFFD0ECF2),
    secondary = Color(0xFF6BC2D0),
    onSecondary = Color(0xFF00363D),
    background = Color(0xFF0F1416),
    surface = Color(0xFF171D1F),
    surfaceVariant = Color(0xFF232C2F),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A)
)

@Composable
fun OpenDownloadTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
