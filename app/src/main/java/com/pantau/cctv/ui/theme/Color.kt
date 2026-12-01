package com.pantau.cctv.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val PantauBlue = Color(0xFF0F62FE)
val PantauBlueLight = Color(0xFF60A5FA)
val PantauBlueContainer = Color(0xFFDCE8FF)
val PantauBlueContainerDark = Color(0xFF17366D)

val PantauTeal = Color(0xFF0F766E)
val PantauTealLight = Color(0xFF2DD4BF)
val PantauAmber = Color(0xFFD97706)

val LightBackground = Color(0xFFF5F7FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEEF2F8)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569)
val LightOutline = Color(0xFFCBD5E1)
val LightOutlineVariant = Color(0xFFE2E8F0)

val DarkBackground = Color(0xFF0B111A)
val DarkSurface = Color(0xFF121B28)
val DarkSurfaceVariant = Color(0xFF1A2638)
val DarkOnSurface = Color(0xFFF1F5F9)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)
val DarkOutline = Color(0xFF334155)
val DarkOutlineVariant = Color(0xFF1E293B)

val StatusOnlineGreen = Color(0xFF16A34A)
val StatusOfflineRed = Color(0xFFDC2626)
val StatusWarningAmber = Color(0xFFD97706)
val CameraCardDarkCanvas = Color(0xFF0D131D)

@Immutable
data class PantauStatusColors(
    val online: Color = StatusOnlineGreen,
    val offline: Color = StatusOfflineRed,
    val warning: Color = StatusWarningAmber,
    val cardCanvas: Color = CameraCardDarkCanvas
)

val LocalPantauStatusColors = staticCompositionLocalOf { PantauStatusColors() }
