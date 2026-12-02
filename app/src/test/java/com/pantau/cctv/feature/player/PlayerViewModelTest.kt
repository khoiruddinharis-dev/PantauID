package com.pantau.cctv.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SnapshotRecord
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.domain.repository.ManualCameraInput
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.PlayerErrorState
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.player.StreamQualitySnapshot
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.feature.snapshots.ActiveFrameSnapshotCapturer
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun openSwitchAndClosePlayerManageHarvesterYieldPlaylistOrderAndWatchHistory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            runCurrent()
            val jogja1 = harness.cameras.first { it.id == "jogja-1" }
            val bandung1 = harness.cameras.first { it.id == "bdg-1" }

            // Open with explicit corridor playlist order (Phase 5 readiness)
            harness.viewModel.onEvent(
                PlayerEvent.OpenCamera(
                    camera = jogja1,
                    playlistCameraIds = listOf("jogja-1", "bdg-1")
                )
            )
            runCurrent()

            assertTrue(harness.viewModel.uiState.value.isVisible)
            assertTrue("Harvester must suspend immediately on player open", harness.harvester.playerSuspended.value)
            assertTrue(harness.viewModel.uiState.value.harvesterSuspended)
            assertEquals("jogja-1", harness.viewModel.uiState.value.activeCamera?.id)
            assertEquals(listOf("jogja-1", "bdg-1"), harness.viewModel.uiState.value.playlist.map { it.id })
            assertEquals(listOf("jogja-1"), harness.repository.watchedIds)

            // Switch camera from "CCTV Lainnya" -> reuses same controller & records watch history
            harness.viewModel.onEvent(PlayerEvent.SwitchCamera(bandung1))
            runCurrent()

            assertEquals(1, harness.controller.startCount)
            assertEquals(1, harness.controller.switchCount)
            assertEquals("bdg-1", harness.viewModel.uiState.value.activeCamera?.id)
            assertEquals(listOf("jogja-1", "bdg-1"), harness.repository.watchedIds)

            // Capture snapshot updates status message
            harness.viewModel.onEvent(PlayerEvent.CaptureSnapshot)
            runCurrent()
            assertEquals("Jepretan tersimpan di Pictures/PantauID", harness.viewModel.uiState.value.statusMessage)

            // Close player -> resumes harvester deterministically
            harness.viewModel.onEvent(PlayerEvent.ClosePlayer)
            runCurrent()

            assertFalse(harness.viewModel.uiState.value.isVisible)
            assertFalse("Harvester must resume cleanly after player closes", harness.harvester.playerSuspended.value)
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun streamErrorsPropagateToUiAndRetryClearsErrorState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            runCurrent()
            harness.viewModel.openCameraById("jogja-1")
            runCurrent()

            harness.controller.emitError("HTTP 403 Forbidden", "Server menolak koneksi")
            runCurrent()

            val errorState = harness.viewModel.uiState.value.error
            assertNotNull(errorState)
            assertEquals("HTTP 403 Forbidden", errorState?.title)

            harness.viewModel.onEvent(PlayerEvent.RetryStream)
            runCurrent()

            assertNull(harness.viewModel.uiState.value.error)
            assertEquals(1, harness.controller.retryCount)
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun snapshotAndMjpegCamerasUseStillViewerAndTollPlaylistSortsByKmAsc() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val extraCams = listOf(
            sampleCam("slo-agas", "Agas Surakarta", "Surakarta", protocol = StreamProtocol.SNAPSHOT),
            sampleCam("kdl-4", "Purin Kendal", "Kendal", protocol = StreamProtocol.MJPEG),
            sampleCam("tol-jgw-34", "JAGORAWI KM 34+000", "Bogor", category = com.pantau.cctv.domain.model.CameraCategory.TOLL, tollRoadName = "Tol Jagorawi", kmMarker = 34.0),
            sampleCam("tol-jgw-05", "JAGORAWI KM 05+000", "Jakarta", category = com.pantau.cctv.domain.model.CameraCategory.TOLL, tollRoadName = "Tol Jagorawi", kmMarker = 5.0),
            sampleCam("tol-jgw-21", "JAGORAWI KM 21+000", "Bogor", category = com.pantau.cctv.domain.model.CameraCategory.TOLL, tollRoadName = "Tol Jagorawi", kmMarker = 21.0)
        )
        val harness = createHarness(dispatcher, extraCams = extraCams)

        try {
            runCurrent()
            val snapCam = harness.cameras.first { it.id == "slo-agas" }
            harness.viewModel.onEvent(PlayerEvent.OpenCamera(snapCam))
            runCurrent()
            assertTrue(harness.viewModel.uiState.value.isStillStreamMode)
            assertTrue(harness.viewModel.uiState.value.isPlaying)
            assertNull(harness.viewModel.uiState.value.error)
            assertTrue(harness.viewModel.uiState.value.harvesterSuspended)

            val mjpegCam = harness.cameras.first { it.id == "kdl-4" }
            harness.viewModel.onEvent(PlayerEvent.SwitchCamera(mjpegCam))
            runCurrent()
            assertTrue(harness.viewModel.uiState.value.isStillStreamMode)
            assertNull(harness.viewModel.uiState.value.error)

            val tollMid = harness.cameras.first { it.id == "tol-jgw-21" }
            harness.viewModel.onEvent(PlayerEvent.OpenCamera(tollMid))
            runCurrent()
            val jagorawiOrder = harness.viewModel.uiState.value.playlist
                .filter { it.tollRoadName == "Tol Jagorawi" }
                .map { it.id }
            assertEquals(listOf("tol-jgw-05", "tol-jgw-21", "tol-jgw-34"), jagorawiOrder)
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    private fun createHarness(
        dispatcher: TestDispatcher,
        extraCams: List<Camera> = emptyList()
    ): PlayerTestHarness {
        var fakeClock = 5_000_000L
        val logger = object : AppLogger {
            override fun info(tag: String, message: String) = Unit
            override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        }
        val dispatchers = TestDispatcherProvider(dispatcher)
        val cams = listOf(
            sampleCam("jogja-1", "Simpang APMD", "Yogyakarta"),
            sampleCam("jogja-2", "Simpang Jlagran", "Yogyakarta"),
            sampleCam("bdg-1", "Alun-Alun", "Bandung")
        ) + extraCams
        val repository = FakePlayerCameraRepository(cams)
        val harvester = StaggeredSequentialHarvester(
            diskCache = ThumbnailDiskCache(tempFolder.root, logger, clockMs = { fakeClock }),
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(
                    camera: Camera,
                    targetFile: File
                ): AppResult<ThumbnailExtractionOutcome> =
                    AppResult.Failure(AppError.Network("Disabled in PlayerViewModelTest"))
            },
            powerGuard = DevicePowerGuard(logger),
            dispatcherProvider = dispatchers,
            logger = logger,
            clockMs = { fakeClock }
        )
        val controller = FakeActivePlayerController(harvester)
        val capturer = object : ActiveFrameSnapshotCapturer {
            override suspend fun captureActiveFrame(camera: Camera): AppResult<SnapshotRecord> =
                AppResult.Success(
                    SnapshotRecord(
                        id = "snap-1",
                        cameraId = camera.id,
                        cameraName = camera.name,
                        city = camera.city,
                        contentUri = "content://media/external/images/media/42",
                        capturedAt = fakeClock
                    )
                )
        }
        val rawVm = PlayerViewModel(
            playerController = controller,
            cameraRepository = repository,
            snapshotCapturer = capturer,
            harvesterSuspendedFlow = harvester.playerSuspended,
            dispatcherProvider = dispatchers,
            logger = logger,
            clockMs = { fakeClock++ }
        )
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = rawVm as T
        }
        val vm = ViewModelProvider(store, factory)[PlayerViewModel::class.java]
        return PlayerTestHarness(vm, controller, repository, harvester, store, cams)
    }

    private class PlayerTestHarness(
        val viewModel: PlayerViewModel,
        val controller: FakeActivePlayerController,
        val repository: FakePlayerCameraRepository,
        val harvester: StaggeredSequentialHarvester,
        private val store: ViewModelStore,
        val cameras: List<Camera>
    ) {
        fun close() {
            store.clear()
            harvester.shutdown()
        }
    }

    private class FakeActivePlayerController(
        private val harvester: StaggeredSequentialHarvester
    ) : ActivePlayerController {
        private val _state = MutableStateFlow(PlayerEngineState())
        override val state: StateFlow<PlayerEngineState> = _state.asStateFlow()

        var startCount = 0
        var switchCount = 0
        var retryCount = 0

        override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
            startCount++
            harvester.suspendForPlayer()
            val still = camera.protocol == StreamProtocol.SNAPSHOT || camera.protocol == StreamProtocol.MJPEG
            _state.value = PlayerEngineState(
                activeCamera = camera,
                playlist = playlist,
                isSessionActive = true,
                isStillStreamMode = still,
                isPlaying = true,
                qualitySnapshot = StreamQualitySnapshot(activeResolutionLabel = if (still) "${camera.protocol.name} Live" else "1080p")
            )
        }

        override fun switchCamera(camera: Camera) {
            switchCount++
            harvester.suspendForPlayer()
            val still = camera.protocol == StreamProtocol.SNAPSHOT || camera.protocol == StreamProtocol.MJPEG
            _state.update {
                it.copy(
                    activeCamera = camera,
                    isSessionActive = true,
                    isStillStreamMode = still,
                    isPlaying = true,
                    error = null
                )
            }
        }

        override fun selectQuality(tier: QualityTier) {
            _state.update { current ->
                current.copy(qualitySnapshot = current.qualitySnapshot.copy(selectedTier = tier))
            }
        }

        override fun togglePlayPause() {
            _state.update { it.copy(isPlaying = !it.isPlaying) }
        }

        override fun toggleMute() {
            _state.update { it.copy(isMuted = !it.isMuted) }
        }

        override fun retry() {
            retryCount++
            _state.update { it.copy(error = null, isPlaying = true) }
        }

        override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) {
            if (!inPictureInPictureMode) closeSession()
        }

        override fun closeSession() {
            _state.value = PlayerEngineState()
            harvester.resumeAfterPlayer()
        }

        fun emitError(title: String, detail: String) {
            _state.update {
                it.copy(isPlaying = false, isBuffering = false, error = PlayerErrorState(title, detail))
            }
        }
    }

    private class FakePlayerCameraRepository(initial: List<Camera>) : CameraRepository {
        private val camerasFlow = MutableStateFlow(initial)
        val watchedIds = mutableListOf<String>()

        override fun observeCameras(
            cityFilter: String?,
            searchQuery: String,
            hideOffline: Boolean
        ): Flow<List<Camera>> = camerasFlow.map { list ->
            list.filter { cityFilter == null || it.city == cityFilter }
        }

        override fun observeRegions(): Flow<List<RegionSummary>> = MutableStateFlow(emptyList())
        override fun observeWatchHistory(limit: Int): Flow<List<Camera>> = MutableStateFlow(emptyList())
        override suspend fun seedIfEmpty(): AppResult<Int> = AppResult.Success(0)
        override suspend fun syncFromRemoteUrl(url: String): AppResult<Int> = AppResult.Success(0)
        override suspend fun addCustomCamera(input: ManualCameraInput): AppResult<Camera> =
            AppResult.Failure(AppError.Validation("Unused"))

        override suspend fun toggleFavorite(cameraId: String) {
            camerasFlow.value = camerasFlow.value.map {
                if (it.id == cameraId) it.copy(isFavorite = !it.isFavorite) else it
            }
        }

        override suspend fun markWatched(cameraId: String, watchedAtMs: Long) {
            watchedIds.add(cameraId)
            camerasFlow.value = camerasFlow.value.map {
                if (it.id == cameraId) it.copy(lastWatchedAt = watchedAtMs) else it
            }
        }

        override suspend fun clearWatchHistory() = Unit
        override suspend fun refreshHealthAll(): AppResult<HealthRefreshSummary> =
            AppResult.Success(HealthRefreshSummary(0, 0, 0))
    }

    private fun sampleCam(
        id: String,
        name: String,
        city: String,
        protocol: StreamProtocol = StreamProtocol.HLS,
        category: com.pantau.cctv.domain.model.CameraCategory = com.pantau.cctv.domain.model.CameraCategory.STREET,
        tollRoadName: String? = null,
        kmMarker: Double? = null
    ) = Camera(
        id = id,
        name = name,
        city = city,
        province = city,
        streamUrl = "https://example.org/$id.m3u8",
        snapshotUrl = if (protocol == StreamProtocol.SNAPSHOT) "https://example.org/$id.jpg" else null,
        protocol = protocol,
        latitude = -7.8,
        longitude = 110.36,
        refererHeader = null,
        userAgentHeader = null,
        isFavorite = false,
        isOnline = true,
        lastCheckedAt = null,
        lastWatchedAt = null,
        nativeResolution = "1280x720",
        isCustom = false,
        category = category,
        tollRoadName = tollRoadName,
        kmMarker = kmMarker
    )
}
