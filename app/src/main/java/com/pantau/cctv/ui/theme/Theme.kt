package com.pantau.cctv.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = PantauCyanPrimary,
    onPrimary = Color.White,
    primaryContainer = PantauCyanContainer,
    onPrimaryContainer = PantauCyanOnContainer,
    secondary = PantauCyanAccent,
    onSecondary = Color.White,
    secondaryContainer = PantauCyanSoftContainer,
    onSecondaryContainer = PantauCyanOnContainer,
    tertiary = PantauTollAccent,
    onTertiary = Color.White,
    tertiaryContainer = PantauTollBadgeLightContainer,
    onTertiaryContainer = PantauTollBadgeLightContent,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurface,
    surfaceContainerHighest = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = StatusOfflineRed,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = PantauCyanLight,
    onPrimary = Color(0xFF042F3B),
    primaryContainer = PantauCyanContainerDark,
    onPrimaryContainer = PantauCyanContainer,
    secondary = PantauCyanAccent,
    onSecondary = Color(0xFF032C35),
    secondaryContainer = PantauCyanSoftContainerDark,
    onSecondaryContainer = PantauCyanContainer,
    tertiary = PantauTollBadgeDarkContent,
    onTertiary = Color(0xFF3A1D0D),
    tertiaryContainer = PantauTollBadgeDarkContainer,
    onTertiaryContainer = PantauTollBadgeDarkContent,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFEE2E2)
)

@Composable
fun PantauTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isFullscreenPlayer: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        PantauStatusColors(
            tollBadgeContainer = PantauTollBadgeDarkContainer,
            tollBadgeContent = PantauTollBadgeDarkContent
        )
    } else {
        PantauStatusColors()
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivityWindow()
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                val useDarkIcons = !darkTheme && !isFullscreenPlayer
                controller.isAppearanceLightStatusBars = useDarkIcons
                controller.isAppearanceLightNavigationBars = useDarkIcons
            }
        }
    }

    CompositionLocalProvider(LocalPantauStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PantauTypography,
            shapes = PantauShapes,
            content = content
        )
    }
}

private tailrec fun Context.findActivityWindow(): android.view.Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findActivityWindow()
    else -> null
}
