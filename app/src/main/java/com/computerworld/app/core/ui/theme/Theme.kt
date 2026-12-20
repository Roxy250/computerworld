package com.computerworld.app.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Black = Color(0xFF000000)
private val White = Color(0xFFFFFFFF)

/** Plain black and white. */
private val LightColors = lightColorScheme(
    primary = Black,
    onPrimary = White,
    primaryContainer = Color(0xFFEDEDED),
    onPrimaryContainer = Black,
    secondary = Color(0xFF3A3A3A),
    onSecondary = White,
    secondaryContainer = Color(0xFFE6E6E6),
    onSecondaryContainer = Black,
    tertiary = Color(0xFF3A3A3A),
    onTertiary = White,
    background = White,
    onBackground = Black,
    surface = White,
    onSurface = Black,
    surfaceVariant = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFF4A4A4A),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = White,
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color(0xFFF2F2F2),
    surfaceContainerHigh = Color(0xFFEDEDED),
    surfaceContainerHighest = Color(0xFFE6E6E6),
    outline = Color(0xFF8C8C8C),
    outlineVariant = Color(0xFFD0D0D0),
    error = Color(0xFFB3261E),
    onError = White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

/** Pure black background so AMOLED screens switch the pixels off. */
private val DarkColors = darkColorScheme(
    primary = White,
    onPrimary = Black,
    primaryContainer = Color(0xFF1C1C1C),
    onPrimaryContainer = White,
    secondary = Color(0xFFCFCFCF),
    onSecondary = Black,
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = White,
    tertiary = Color(0xFFCFCFCF),
    onTertiary = Black,
    background = Black,
    onBackground = White,
    surface = Black,
    onSurface = White,
    surfaceVariant = Color(0xFF141414),
    onSurfaceVariant = Color(0xFFB8B8B8),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
    outline = Color(0xFF6E6E6E),
    outlineVariant = Color(0xFF2A2A2A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF601410),
    onErrorContainer = Color(0xFFF9DEDC)
)

@Composable
fun ComputerWorldTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
