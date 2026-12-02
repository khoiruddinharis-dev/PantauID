package com.pantau.cctv.feature.player

import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.engine.player.PlayerErrorState
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.player.StreamQualitySnapshot

data class PlayerUiState(
    val isVisible: Boolean = false,
    val activeCamera: Camera? = null,
    val playlist: List<Camera> = emptyList(),
    val isStillStreamMode: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = false,
    val isFullscreen: Boolean = false,
    val isQualityDialogOpen: Boolean = false,
    val isCapturingSnapshot: Boolean = false,
    val harvesterSuspended: Boolean = false,
    val qualitySnapshot: StreamQualitySnapshot = StreamQualitySnapshot(),
    val error: PlayerErrorState? = null,
    val statusMessage: String? = null
)

sealed interface PlayerEvent {
    data class OpenCamera(
        val camera: Camera,
        val playlistCameraIds: List<String>? = null
    ) : PlayerEvent

    data class SwitchCamera(val camera: Camera) : PlayerEvent
    data object ClosePlayer : PlayerEvent
    data object TogglePlayPause : PlayerEvent
    data object ToggleMute : PlayerEvent
    data object ToggleFullscreen : PlayerEvent
    data object OpenQualityDialog : PlayerEvent
    data object DismissQualityDialog : PlayerEvent
    data class SelectQuality(val tier: QualityTier) : PlayerEvent
    data object CaptureSnapshot : PlayerEvent
    data object ToggleFavoriteActiveCamera : PlayerEvent
    data object RetryStream : PlayerEvent
    data object DismissStatusMessage : PlayerEvent
}
