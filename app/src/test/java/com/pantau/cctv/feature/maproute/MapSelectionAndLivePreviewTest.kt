package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.core.location.CoordinateFix
import com.pantau.cctv.core.location.DeviceCoordinateFetcher
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.core.location.ManualCityPreferences
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.domain.repository.ManualCameraInput
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.PlayerErrorState
import com.pantau.cctv.engine.player.QualityTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MapSelectionAndLivePreviewTest {

    private val density = 2.25f // Redmi Pad 2 density (360 dpi = 2.25f)

    @Test
    fun resolverEnforcesPriorityCorridorOverTollOverStreetAndClosestTap() {
        val corridorCam = sampleCam("cor-1", "Malioboro", "Yogyakarta", -7.795, 110.365, CameraCategory.STREET)
        val tollCam = sampleCam("tol-1", "Cikampek KM 10", "Bekasi", -6.25, 106.95, CameraCategory.TOLL, "Tol Jakarta–Cikampek", 10.0)
        val streetCam = sampleCam("str-1", "Simpang Bekasi", "Bekasi", -6.251, 106.951, CameraCategory.STREET)

        // Corridor wins over Toll & Street inside ±18dp hit box
        val resPriority = MapCameraSelectionResolver.resolveSelection(
            hits = listOf(
                MapRenderedCameraHit(streetCam, MapPinLayerPriority.STREET, 502f, 502f),
                MapRenderedCameraHit(tollCam, MapPinLayerPriority.TOLL, 508f, 500f),
                MapRenderedCameraHit(corridorCam, MapPinLayerPriority.CORRIDOR, 520f, 512f)
            ),
            tapX = 500f,
            tapY = 500f,
            density = density
        )
        assertNotNull(resPriority)
        assertEquals("cor-1", resPriority!!.primaryCamera.id)

        // Toll wins over Street; within Toll layer nearest distance wins (and >=8dp away stays single)
        val tollFar = sampleCam("tol-far", "Cikampek KM 12", "Bekasi", -6.26, 106.96, CameraCategory.TOLL, "Tol Jakarta–Cikampek", 12.0)
        val resTollNearest = MapCameraSelectionResolver.resolveSelection(
            hits = listOf(
                MapRenderedCameraHit(streetCam, MapPinLayerPriority.STREET, 500f, 500f),
                MapRenderedCameraHit(tollFar, MapPinLayerPriority.TOLL, 550f, 500f),
                MapRenderedCameraHit(tollCam, MapPinLayerPriority.TOLL, 526f, 504f)
            ),
            tapX = 520f,
            tapY = 502f,
            density = density
        )
        assertEquals("tol-1", resTollNearest!!.primaryCamera.id)
        assertEquals(1, resTollNearest.stackedCameras.size)
    }

    @Test
    fun resolverGroupsOnlyTrulyStackedPinsBelow8dpAndSeparatesZoomedPins() {
        val camA = sampleCam("tol-a", "Kunciran KM 14 Jalur A", "Kota Tangerang", -6.21, 106.65, CameraCategory.TOLL, "Tol Kunciran–Serpong", 14.0)
        val camB = sampleCam("tol-b", "Kunciran KM 14 Jalur B", "Kota Tangerang", -6.21, 106.65, CameraCategory.TOLL, "Tol Kunciran–Serpong", 14.0)

        // 4px apart (< 8.dp * 2.25 = 18px) -> grouped as stacked 1/2
        val stacked = MapCameraSelectionResolver.resolveSelection(
            hits = listOf(
                MapRenderedCameraHit(camA, MapPinLayerPriority.TOLL, 300f, 400f),
                MapRenderedCameraHit(camB, MapPinLayerPriority.TOLL, 304f, 402f)
            ),
            tapX = 301f,
            tapY = 401f,
            density = density
        )
        assertEquals(listOf("tol-a", "tol-b"), stacked!!.stackedCameras.map { it.id })

        // Zoomed in: 30px apart (>= 18px) -> isolated single camera
        val separated = MapCameraSelectionResolver.resolveSelection(
            hits = listOf(
                MapRenderedCameraHit(camA, MapPinLayerPriority.TOLL, 300f, 400f),
                MapRenderedCameraHit(camB, MapPinLayerPriority.TOLL, 330f, 400f)
            ),
            tapX = 302f,
            tapY = 400f,
            density = density
        )
        assertEquals("tol-a", separated!!.primaryCamera.id)
        assertEquals(1, separated.stackedCameras.size)

        // Empty map area -> null
        assertNull(MapCameraSelectionResolver.resolveSelection(emptyList(), 100f, 100f, density))
    }

    @Test
    fun mapRouteViewModelInlinePreviewCycleMuteRetryDismissFullPlayerAndDynamicOrigin() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val cams = listOf(
            sampleCam("tng-14a", "KM 14+000", "Kota Tangerang", -6.205, 106.66, CameraCategory.TOLL, "Tol Kunciran–Serpong", 14.0),
            sampleCam("tng-14b", "KM 14+200", "Kota Tangerang", -6.205, 106.66, CameraCategory.TOLL, "Tol Kunciran–Serpong", 14.2),
            sampleCam("jkt-1", "Cawang", "Jakarta", -6.245, 106.87, CameraCategory.TOLL, "Tol Dalam Kota", 2.0),
            sampleCam("kbt-1", "Cikupa 1", "Kab. Tangerang", -6.228, 106.52, CameraCategory.STREET)
        )
        val controller = FakeInlinePlayerController()
        val vm = createViewModel(cams, controller, dispatcher)

        try {
            runCurrent()
            // Dynamic city origin adapts to Jabodetabek instead of locked Jogja
            vm.onEvent(MapRouteEvent.OpenScreenForCity("Kota Tangerang"))
            runCurrent()
            assertTrue(vm.uiState.value.originLabel.contains("Kota Tangerang"))
            assertTrue(vm.uiState.value.originPoint.longitude < 107.0)

            // Open stacked toll pins -> inline preview starts muted on singleton controller
            val camA = cams[0]
            val camB = cams[1]
            vm.onEvent(MapRouteEvent.SelectMapPin(MapCameraTapResolution(camA, listOf(camA, camB))))
            runCurrent()

            assertEquals(1, controller.inlinePreviewStartCount)
            assertEquals(0, controller.fullStartCount)
            assertNotNull(vm.uiState.value.previewState)
            assertTrue(vm.uiState.value.previewState!!.isMuted)
            assertTrue(vm.uiState.value.previewState!!.isPlaying)
            assertTrue(vm.uiState.value.previewState!!.hasStackedSiblings)
            assertEquals(0, vm.uiState.value.previewState!!.activeIndex)

            // Cycle stacked camera & toggle mute
            vm.onEvent(MapRouteEvent.NextStackedPreview)
            vm.onEvent(MapRouteEvent.TogglePreviewMute)
            runCurrent()
            assertEquals("tng-14b", vm.uiState.value.previewState!!.activeCamera.id)
            assertEquals(1, vm.uiState.value.previewState!!.activeIndex)
            assertFalse(vm.uiState.value.previewState!!.isMuted)

            // Error + Retry
            controller.emitError("Timeout", "Stream terputus")
            runCurrent()
            assertEquals("Timeout", vm.uiState.value.previewState!!.error?.title)
            vm.onEvent(MapRouteEvent.RetryPreviewStream)
            runCurrent()
            assertEquals(1, controller.retryCount)
            assertNull(vm.uiState.value.previewState!!.error)

            // Prepare full player preserves session handoff without closing player first
            val playlistIds = vm.buildPlaylistIdsForSelection(camB)
            assertTrue(playlistIds.containsAll(listOf("tng-14a", "tng-14b")))
            vm.onEvent(MapRouteEvent.PrepareOpenFullPlayer)
            runCurrent()
            assertNull(vm.uiState.value.previewState)
            assertEquals(0, controller.closeCount)

            // Open again & dismiss -> releases player cleanly
            vm.onEvent(MapRouteEvent.SelectMapPin(MapCameraTapResolution(cams[3], listOf(cams[3]))))
            runCurrent()
            assertFalse(vm.uiState.value.previewState!!.hasStackedSiblings)
            vm.onEvent(MapRouteEvent.DismissCameraPreview)
            runCurrent()
            assertNull(vm.uiState.value.previewState)
            assertEquals(1, controller.closeCount)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun createViewModel(
        cams: List<Camera>,
        controller: ActivePlayerController,
        dispatcher: kotlinx.coroutines.test.TestDispatcher
    ): MapRouteViewModel {
        val dispatchers = TestDispatcherProvider(dispatcher)
        val logger = object : AppLogger {
            override fun info(tag: String, message: String) = Unit
            override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        }
        val camRepo = object : CameraRepository {
            override fun observeCameras(cityFilter: String?, searchQuery: String, hideOffline: Boolean) = MutableStateFlow(cams)
            override fun observeRegions(): Flow<List<RegionSummary>> = MutableStateFlow(emptyList())
            override fun observeWatchHistory(limit: Int): Flow<List<Camera>> = MutableStateFlow(emptyList())
            override suspend fun seedIfEmpty() = AppResult.Success(0)
            override suspend fun syncFromRemoteUrl(url: String) = AppResult.Success(0)
            override suspend fun addCustomCamera(input: ManualCameraInput) = AppResult.Failure(AppError.Validation("Unused"))
            override suspend fun toggleFavorite(cameraId: String) = Unit
            override suspend fun markWatched(cameraId: String, watchedAtMs: Long) = Unit
            override suspend fun clearWatchHistory() = Unit
            override suspend fun refreshHealthAll() = AppResult.Success(HealthRefreshSummary(0, 0, 0))
        }
        val routingRepo = object : RoutingRepository {
            override suspend fun searchPlaces(query: String) = AppResult.Success(emptyList<GeocodingPlace>())
            override suspend fun fetchDrivingRoute(origin: GeoPoint, destination: GeoPoint, originLabel: String, destinationLabel: String) =
                AppResult.Failure(AppError.Validation("Unused"))
            override fun observeSavedRoutes(): Flow<List<SavedRoute>> = MutableStateFlow(emptyList())
            override suspend fun saveRoute(title: String, origin: GeoPoint, destination: GeoPoint, corridorRadiusMeters: Int) =
                AppResult.Failure(AppError.Validation("Unused"))
            override suspend fun deleteSavedRoute(id: String) = AppResult.Success(Unit)
        }
        val locProvider = LocationRegionProvider(
            object : DeviceCoordinateFetcher {
                override fun hasLocationPermission() = false
                override suspend fun fetchBalancedLocation(): CoordinateFix? = null
            },
            object : ManualCityPreferences {
                private val f = MutableStateFlow<String?>(null)
                override val manualCityFlow: Flow<String?> = f
                override suspend fun saveManualCity(city: String?) { f.value = city }
            },
            dispatchers,
            logger
        )
        return MapRouteViewModel(camRepo, routingRepo, locProvider, dispatchers, logger, null, controller)
    }

    private class FakeInlinePlayerController : ActivePlayerController {
        var fullStartCount = 0
        var inlinePreviewStartCount = 0
        var switchCount = 0
        var retryCount = 0
        var closeCount = 0
        private val _state = MutableStateFlow(PlayerEngineState())
        override val state = _state

        override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
            fullStartCount++
            _state.value = PlayerEngineState(activeCamera = camera, playlist = playlist, isSessionActive = true, isInlinePreview = false, isPlaying = true, isMuted = false)
        }

        override fun startInlinePreview(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
            inlinePreviewStartCount++
            _state.value = PlayerEngineState(activeCamera = camera, playlist = playlist, isSessionActive = true, isInlinePreview = true, isPlaying = true, isMuted = true)
        }

        override fun switchCamera(camera: Camera) {
            switchCount++
            _state.update { it.copy(activeCamera = camera, isPlaying = true, error = null) }
        }

        override fun selectQuality(tier: QualityTier) = Unit
        override fun togglePlayPause() = Unit
        override fun toggleMute() { _state.update { it.copy(isMuted = !it.isMuted) } }
        override fun retry() {
            retryCount++
            _state.update { it.copy(error = null, isPlaying = true) }
        }
        override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) = Unit
        override fun closeSession() {
            closeCount++
            _state.value = PlayerEngineState()
        }

        fun emitError(title: String, detail: String) {
            _state.update { it.copy(isPlaying = false, isBuffering = false, error = PlayerErrorState(title, detail)) }
        }
    }

    private fun sampleCam(
        id: String,
        name: String,
        city: String,
        lat: Double,
        lon: Double,
        cat: CameraCategory,
        toll: String? = null,
        km: Double? = null,
        protocol: StreamProtocol = StreamProtocol.HLS
    ) = Camera(
        id = id,
        name = name,
        city = city,
        province = "Indonesia",
        streamUrl = "https://example.com/$id.m3u8",
        snapshotUrl = if (protocol == StreamProtocol.SNAPSHOT) "https://example.com/$id.jpg" else null,
        protocol = protocol,
        latitude = lat,
        longitude = lon,
        refererHeader = null,
        userAgentHeader = null,
        isFavorite = false,
        isOnline = true,
        lastCheckedAt = null,
        lastWatchedAt = null,
        nativeResolution = "1280x720",
        isCustom = false,
        category = cat,
        tollRoadName = toll,
        kmMarker = km
    )
}
