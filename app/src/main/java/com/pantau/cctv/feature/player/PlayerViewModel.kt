package com.pantau.cctv.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.JavaTollCorridorCatalog
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.feature.snapshots.ActiveFrameSnapshotCapturer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UDF ViewModel coordinating the YouTube-style live player screen, playlist order,
 * watch history persistence, HD+ track switching, and watermarked snapshot captures.
 */
class PlayerViewModel(
    private val playerController: ActivePlayerController,
    private val cameraRepository: CameraRepository,
    private val snapshotCapturer: ActiveFrameSnapshotCapturer,
    private val harvesterSuspendedFlow: StateFlow<Boolean>,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val defaultQualityProvider: () -> QualityTier = { QualityTier.AUTO }
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var allKnownCameras: List<Camera> = emptyList()

    init {
        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.observeCameras().collect { cameras ->
                allKnownCameras = cameras
                val byId = cameras.associateBy { it.id }
                _uiState.update { state ->
                    val updatedActive = state.activeCamera?.let { byId[it.id] ?: it }
                    val updatedPlaylist = state.playlist.map { byId[it.id] ?: it }
                    state.copy(
                        activeCamera = updatedActive,
                        playlist = updatedPlaylist
                    )
                }
            }
        }

        viewModelScope.launch(dispatcherProvider.main) {
            playerController.state.collect { engine ->
                _uiState.update { current ->
                    val currentCamerasById = allKnownCameras.associateBy { it.id }
                    val syncedCamera = engine.activeCamera?.let { currentCamerasById[it.id] ?: it }
                    current.copy(
                        isVisible = engine.isSessionActive && !engine.isInlinePreview,
                        activeCamera = syncedCamera,
                        playlist = engine.playlist.map { currentCamerasById[it.id] ?: it },
                        isStillStreamMode = engine.isStillStreamMode,
                        isPlaying = engine.isPlaying,
                        isBuffering = engine.isBuffering,
                        isMuted = engine.isMuted,
                        qualitySnapshot = engine.qualitySnapshot,
                        error = engine.error
                    )
                }
            }
        }

        viewModelScope.launch(dispatcherProvider.io) {
            harvesterSuspendedFlow.collect { suspended ->
                _uiState.update { it.copy(harvesterSuspended = suspended) }
            }
        }
    }

    fun openCameraById(cameraId: String, playlistCameraIds: List<String>? = null) {
        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.seedIfEmpty()
            val cameras = cameraRepository.observeCameras().first { it.isNotEmpty() }
            allKnownCameras = cameras
            val target = if (cameraId == "first_toll") {
                cameras.firstOrNull {
                    it.category == CameraCategory.TOLL && it.tollRoadName?.contains("Cikampek", true) == true
                } ?: cameras.firstOrNull { it.category == CameraCategory.TOLL }
            } else {
                cameras.firstOrNull { it.id == cameraId }
            } ?: cameras.firstOrNull() ?: return@launch
            startPlaybackInternal(target, playlistCameraIds)
        }
    }

    fun onEvent(event: PlayerEvent) {
        when (event) {
            is PlayerEvent.OpenCamera -> {
                startPlaybackInternal(event.camera, event.playlistCameraIds)
            }
            is PlayerEvent.SwitchCamera -> {
                playerController.switchCamera(event.camera)
                recordWatched(event.camera.id)
            }
            PlayerEvent.ClosePlayer -> {
                _uiState.update {
                    it.copy(
                        isFullscreen = false,
                        isQualityDialogOpen = false,
                        statusMessage = null
                    )
                }
                playerController.closeSession()
            }
            PlayerEvent.TogglePlayPause -> playerController.togglePlayPause()
            PlayerEvent.ToggleMute -> playerController.toggleMute()
            PlayerEvent.ToggleFullscreen -> {
                _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
            }
            PlayerEvent.OpenQualityDialog -> {
                _uiState.update { it.copy(isQualityDialogOpen = true) }
            }
            PlayerEvent.DismissQualityDialog -> {
                _uiState.update { it.copy(isQualityDialogOpen = false) }
            }
            is PlayerEvent.SelectQuality -> {
                playerController.selectQuality(event.tier)
                _uiState.update { it.copy(isQualityDialogOpen = false) }
            }
            PlayerEvent.CaptureSnapshot -> captureActiveSnapshot()
            PlayerEvent.ToggleFavoriteActiveCamera -> {
                val activeId = _uiState.value.activeCamera?.id ?: return
                viewModelScope.launch(dispatcherProvider.io) {
                    cameraRepository.toggleFavorite(activeId)
                }
            }
            PlayerEvent.RetryStream -> playerController.retry()
            PlayerEvent.DismissStatusMessage -> {
                _uiState.update { it.copy(statusMessage = null) }
            }
        }
    }

    private fun startPlaybackInternal(camera: Camera, playlistCameraIds: List<String>?) {
        val playlist = buildPlaylist(camera, playlistCameraIds)
        _uiState.update {
            it.copy(
                isFullscreen = false,
                isQualityDialogOpen = false,
                statusMessage = null
            )
        }
        playerController.startSession(
            camera = camera,
            playlist = playlist,
            initialQuality = defaultQualityProvider()
        )
        recordWatched(camera.id)
    }

    private fun buildPlaylist(active: Camera, requestedIds: List<String>?): List<Camera> {
        val known = if (allKnownCameras.isNotEmpty()) allKnownCameras else listOf(active)
        if (!requestedIds.isNullOrEmpty()) {
            val map = known.associateBy { it.id }
            val ordered = requestedIds.mapNotNull { map[it] }
            if (ordered.isNotEmpty()) {
                return if (ordered.any { it.id == active.id }) ordered else listOf(active) + ordered
            }
        }
        val combined = if (active.category == CameraCategory.TOLL && !active.tollRoadName.isNullOrBlank()) {
            val sameRoad = JavaTollCorridorCatalog.sortTollCamerasChronologically(
                known.filter { it.tollRoadName == active.tollRoadName }
            )
            val otherTolls = JavaTollCorridorCatalog.sortTollCamerasChronologically(
                known.filter { it.category == CameraCategory.TOLL && it.tollRoadName != active.tollRoadName }
            )
            (sameRoad + otherTolls).distinctBy { it.id }.take(120)
        } else {
            val sameCity = known.filter { it.city == active.city }
            val otherCities = known.filter { it.city != active.city }
            (sameCity + otherCities).distinctBy { it.id }.take(120)
        }
        return if (combined.any { it.id == active.id }) combined else listOf(active) + combined
    }

    private fun recordWatched(cameraId: String) {
        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.markWatched(cameraId, clockMs())
        }
    }

    private fun captureActiveSnapshot() {
        val camera = _uiState.value.activeCamera ?: return
        if (_uiState.value.isCapturingSnapshot) return
        _uiState.update { it.copy(isCapturingSnapshot = true) }
        viewModelScope.launch(dispatcherProvider.io) {
            when (val res = snapshotCapturer.captureActiveFrame(camera)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isCapturingSnapshot = false,
                            statusMessage = "Jepretan tersimpan di Pictures/PantauID"
                        )
                    }
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "Snapshot capture failed: ${res.error.message}", res.error.cause)
                    _uiState.update {
                        it.copy(
                            isCapturingSnapshot = false,
                            statusMessage = res.error.message
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "PlayerViewModel"
    }
}
