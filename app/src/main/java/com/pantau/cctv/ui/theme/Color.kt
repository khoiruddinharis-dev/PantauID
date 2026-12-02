package com.pantau.cctv.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Crisp White & Cyan Primary Palette
val PantauCyanPrimary = Color(0xFF0891B2)
val PantauCyanAccent = Color(0xFF06B6D4)
val PantauCyanLight = Color(0xFF22D3EE)
val PantauCyanContainer = Color(0xFFCFFAFE)
val PantauCyanOnContainer = Color(0xFF0E7490)
val PantauCyanSoftContainer = Color(0xFFECFEFF)
val PantauCyanContainerDark = Color(0xFF0E4A5C)
val PantauCyanSoftContainerDark = Color(0xFF133A46)

val LightBackground = Color(0xFFF4F9FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceLow = Color(0xFFF8FCFD)
val LightSurfaceVariant = Color(0xFFEAF4F8)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569)
val LightOutline = Color(0xFFBED8E3)
val LightOutlineVariant = Color(0xFFD5E6EE)

val DarkBackground = Color(0xFF0B111A)
val DarkSurface = Color(0xFF121B28)
val DarkSurfaceVariant = Color(0xFF1A2638)
val DarkOnSurface = Color(0xFFF1F5F9)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)
val DarkOutline = Color(0xFF334155)
val DarkOutlineVariant = Color(0xFF1E293B)

val StatusOnlineEmerald = Color(0xFF10B981)
val StatusOfflineRed = Color(0xFFDC2626)
val LightErrorContainer = Color(0xFFFEF2F2)
val LightOnErrorContainer = Color(0xFF991B1B)
val StatusWarningAmber = Color(0xFFD97706)
val PantauStarGold = Color(0xFFFACC15)

val PantauTollAccent = Color(0xFFEA580C)
val PantauTollBadgeLightContainer = Color(0xFFFFF7ED)
val PantauTollBadgeLightContent = Color(0xFFC2410C)
val PantauTollBadgeDarkContainer = Color(0xFF3A1D0D)
val PantauTollBadgeDarkContent = Color(0xFFFDBA74)

val CameraCardDarkCanvas = Color(0xFF0F172A)

@Immutable
data class PantauStatusColors(
    val online: Color = StatusOnlineEmerald,
    val offline: Color = StatusOfflineRed,
    val warning: Color = StatusWarningAmber,
    val cardCanvas: Color = CameraCardDarkCanvas,
    val tollAccent: Color = PantauTollAccent,
    val tollBadgeContainer: Color = PantauTollBadgeLightContainer,
    val tollBadgeContent: Color = PantauTollBadgeLightContent,
    val starGold: Color = PantauStarGold,
    val corridorPin: Color = PantauCyanPrimary
)

val LocalPantauStatusColors = staticCompositionLocalOf { PantauStatusColors() }
