package com.opendownload.app.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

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
    content: @Composable () -> Unit
) {
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(LocalContext.current)
    } else {
        DarkColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
