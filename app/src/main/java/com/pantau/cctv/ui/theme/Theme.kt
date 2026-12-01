package com.pantau.cctv.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = PantauBlue,
    onPrimary = Color.White,
    primaryContainer = PantauBlueContainer,
    onPrimaryContainer = Color(0xFF001B4D),
    secondary = PantauTeal,
    onSecondary = Color.White,
    tertiary = PantauAmber,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = StatusOfflineRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = PantauBlueLight,
    onPrimary = Color(0xFF002255),
    primaryContainer = PantauBlueContainerDark,
    onPrimaryContainer = PantauBlueContainer,
    secondary = PantauTealLight,
    onSecondary = Color(0xFF003731),
    tertiary = PantauAmber,
    onTertiary = Color(0xFF281600),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

@Composable
fun PantauTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = PantauStatusColors()

    CompositionLocalProvider(LocalPantauStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PantauTypography,
            shapes = PantauShapes,
            content = content
        )
    }
}
