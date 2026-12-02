package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.geo.GeoMath
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.SnapshotStreamSessionManager

/**
 * Coordinates inline live preview playback, stacked camera stepping, and engine state syncing
 * on top of the single shared [ActivePlayerController] without leaking extra ExoPlayer instances.
 */
internal object MapRoutePreviewCoordinator {

    fun openPreview(
        resolution: MapCameraTapResolution,
        state: MapRouteUiState,
        playerController: ActivePlayerController?
    ): MapCameraPreviewState {
        val cam = resolution.primaryCamera
        val playlistIds = buildContextPlaylistIds(cam, state.corridorCameras, state.allCameras)
        val byId = state.allCameras.associateBy { it.id }
        val playlist = playlistIds.mapNotNull { byId[it] }.ifEmpty { listOf(cam) }
        playerController?.startInlinePreview(cam, playlist)
        return MapCameraPreviewState(
            activeCamera = cam,
            stackedCameras = resolution.stackedCameras.ifEmpty { listOf(cam) },
            activeIndex = 0,
            isStillStreamMode = SnapshotStreamSessionManager.isStillProtocol(cam),
            isPlaying = false,
            isBuffering = true,
            isMuted = true,
            error = null
        )
    }

    fun stepStacked(
        current: MapCameraPreviewState,
        delta: Int,
        playerController: ActivePlayerController?
    ): MapCameraPreviewState {
        val total = current.stackedCameras.size
        if (total <= 1) return current
        val nextIndex = ((current.activeIndex + delta) % total + total) % total
        val nextCamera = current.stackedCameras[nextIndex]
        playerController?.switchCamera(nextCamera)
        return current.copy(
            activeCamera = nextCamera,
            activeIndex = nextIndex,
            isStillStreamMode = SnapshotStreamSessionManager.isStillProtocol(nextCamera),
            isBuffering = true,
            error = null
        )
    }

    fun syncEngineState(
        current: MapCameraPreviewState,
        engine: PlayerEngineState
    ): MapCameraPreviewState? {
        if (!engine.isSessionActive || !engine.isInlinePreview) return null
        if (engine.activeCamera?.id != current.activeCamera.id) return current
        return current.copy(
            isStillStreamMode = engine.isStillStreamMode,
            isPlaying = engine.isPlaying,
            isBuffering = engine.isBuffering,
            isMuted = engine.isMuted,
            error = engine.error
        )
    }

    fun resolveCameraTargetForPreview(
        cameraId: String,
        cameras: List<Camera>
    ): MapCameraTapResolution? {
        if (cameras.isEmpty()) return null
        val target = when (cameraId) {
            "first_toll" -> cameras.firstOrNull {
                it.category == CameraCategory.TOLL && it.tollRoadName?.contains("Cikampek", true) == true
            } ?: cameras.firstOrNull { it.category == CameraCategory.TOLL }
            "first_street" -> cameras.firstOrNull { it.category == CameraCategory.STREET }
            else -> cameras.firstOrNull { it.id == cameraId }
        } ?: return null

        val nearbyStacked = cameras.filter { other ->
            other.id == target.id ||
                GeoMath.haversineMeters(target.latitude, target.longitude, other.latitude, other.longitude) <= 8.0
        }.sortedWith(compareBy<Camera> { it.id != target.id }.thenBy { it.name })

        return MapCameraTapResolution(
            primaryCamera = target,
            stackedCameras = if (nearbyStacked.isNotEmpty()) nearbyStacked else listOf(target)
        )
    }
}
