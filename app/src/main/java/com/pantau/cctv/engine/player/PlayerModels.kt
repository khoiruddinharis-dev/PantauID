package com.pantau.cctv.engine.player

import com.pantau.cctv.domain.model.Camera
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstraction for the active video engine so ViewModels remain testable on JVM without Android Context.
 */
interface ActivePlayerController {
    val state: StateFlow<PlayerEngineState>
    fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier = QualityTier.AUTO)
    fun startInlinePreview(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier = QualityTier.AUTO) {
        startSession(camera, playlist, initialQuality)
    }
    fun switchCamera(camera: Camera)
    fun selectQuality(tier: QualityTier)
    fun togglePlayPause()
    fun toggleMute()
    fun retry()
    fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean)
    fun closeSession()
}

enum class QualityTier(
    val displayLabel: String,
    val badgeText: String
) {
    AUTO(displayLabel = "Auto", badgeText = "Auto"),
    HD_720(displayLabel = "HD (720p)", badgeText = "720p"),
    FULL_HD_1080(displayLabel = "Full HD (1080p+)", badgeText = "1080p+"),
    MAX(displayLabel = "Tertinggi (Max)", badgeText = "Max")
}

data class VideoTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val width: Int,
    val height: Int,
    val bitrateBps: Int,
    val mimeType: String?,
    val isSupported: Boolean,
    val isSelected: Boolean
)

data class QualityOptionUi(
    val tier: QualityTier,
    val title: String,
    val subtitle: String,
    val isAvailable: Boolean,
    val isSelected: Boolean
)

data class StreamQualitySnapshot(
    val selectedTier: QualityTier = QualityTier.AUTO,
    val options: List<QualityOptionUi> = QualityTier.entries.map { tier ->
        QualityOptionUi(
            tier = tier,
            title = tier.displayLabel,
            subtitle = "Adaptif sesuai jaringan",
            isAvailable = true,
            isSelected = tier == QualityTier.AUTO
        )
    },
    val activeResolutionLabel: String = "Auto",
    val isSingleBitrate: Boolean = false
)

data class PlayerErrorState(
    val title: String,
    val detail: String
)

data class PlayerEngineState(
    val activeCamera: Camera? = null,
    val playlist: List<Camera> = emptyList(),
    val isSessionActive: Boolean = false,
    val isInlinePreview: Boolean = false,
    val isStillStreamMode: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = false,
    val videoHeightHint: Int = 0,
    val qualitySnapshot: StreamQualitySnapshot = StreamQualitySnapshot(),
    val error: PlayerErrorState? = null
)
