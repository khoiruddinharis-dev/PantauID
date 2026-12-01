package com.pantau.cctv.feature.maproute

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.core.location.CoordinateFix
import com.pantau.cctv.core.location.DeviceCoordinateFetcher
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.core.location.LocationSourceMode
import com.pantau.cctv.core.location.ManualCityPreferences
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.domain.repository.ManualCameraInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocationRegionAndMapRouteViewModelTest {

    @Test
    fun locationProviderResolvesGpsOrFallsBackToManualPreferenceDeterministically() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val logger = silentLogger()
        val prefs = FakeManualCityPreferences("Yogyakarta")
        val fetcher = FakeCoordinateFetcher(granted = false, fix = null)
        val provider = LocationRegionProvider(fetcher, prefs, TestDispatcherProvider(dispatcher), logger)
        val cameras = sampleRouteCameras()

        // Permission denied -> manual fallback
        val fallbackState = provider.activateNearby(cameras)
        assertEquals(LocationSourceMode.MANUAL_FALLBACK, fallbackState.sourceMode)
        assertEquals("Yogyakarta", fallbackState.selectedCity)
        assertTrue(fallbackState.isNearbyFilterActive)

        // Manual override persists
        val manualBandung = provider.selectManualFallbackCity("Bandung")
        assertEquals("Bandung", manualBandung.selectedCity)
        assertEquals("Bandung", prefs.manualCityFlow.first())

        // GPS granted near Yogyakarta resolves Yogyakarta with coordinates
        fetcher.granted = true
        fetcher.fix = CoordinateFix(-7.8012, 110.3650)
        val gpsState = provider.activateNearby(cameras)
        assertEquals(LocationSourceMode.GPS_BALANCED, gpsState.sourceMode)
        assertEquals("Yogyakarta", gpsState.selectedCity)
        assertEquals(-7.8012, gpsState.userLat ?: 0.0, 0.0001)
    }

    @Test
    fun mapRouteViewModelMatchesCorridorPresetsAdjustsRadiusAndBuildsOrderedPlayerPlaylist() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createMapHarness(dispatcher)

        try {
            runCurrent()
            val preset = DefaultPresetCorridors.entries.first { it.id == "preset-jogja" }
            harness.viewModel.onEvent(MapRouteEvent.RunPresetRoute(preset))
            runCurrent()

            val stateAfterPreset = harness.viewModel.uiState.value
            assertEquals(1, harness.routingRepo.routeFetchCount)
            assertEquals(
                listOf("jogja-17", "jogja-14", "jogja-6"),
                stateAfterPreset.corridorCameras.map { it.camera.id }
            )

            // Widening corridor radius to 500m immediately catches cam ~400m away without extra OSRM call
            harness.viewModel.onEvent(MapRouteEvent.SelectRadius(500))
            runCurrent()
            assertEquals(1, harness.routingRepo.routeFetchCount)
            assertEquals(
                listOf("jogja-17", "jogja-14", "jogja-offroute-400m", "jogja-6"),
                harness.viewModel.uiState.value.corridorCameras.map { it.camera.id }
            )

            // Clicking corridor item returns ordered route playlist for PlayerScreen
            val gondomanan = harness.cameras.first { it.id == "jogja-6" }
            val playlistIds = harness.viewModel.buildPlaylistIdsForSelection(gondomanan)
            assertEquals(listOf("jogja-17", "jogja-14", "jogja-offroute-400m", "jogja-6"), playlistIds)

            // Save route persists to SavedRoutes
            harness.viewModel.onEvent(MapRouteEvent.SaveCurrentRoute)
            runCurrent()
            assertEquals(1, harness.viewModel.uiState.value.savedRoutesCount)
        } finally {
            harness.store.clear()
            Dispatchers.resetMain()
        }
    }

    private fun createMapHarness(dispatcher: TestDispatcher): MapHarness {
        val dispatchers = TestDispatcherProvider(dispatcher)
        val logger = silentLogger()
        val cams = sampleRouteCameras()
        val camRepo = object : CameraRepository {
            override fun observeCameras(cityFilter: String?, searchQuery: String, hideOffline: Boolean): Flow<List<Camera>> =
                MutableStateFlow(cams)
            override fun observeRegions(): Flow<List<RegionSummary>> = MutableStateFlow(emptyList())
            override fun observeWatchHistory(limit: Int): Flow<List<Camera>> = MutableStateFlow(emptyList())
            override suspend fun seedIfEmpty() = AppResult.Success(0)
            override suspend fun syncFromRemoteUrl(url: String) = AppResult.Success(0)
            override suspend fun addCustomCamera(input: ManualCameraInput) =
                AppResult.Failure(AppError.Validation("Unused"))
            override suspend fun toggleFavorite(cameraId: String) = Unit
            override suspend fun markWatched(cameraId: String, watchedAtMs: Long) = Unit
            override suspend fun clearWatchHistory() = Unit
            override suspend fun refreshHealthAll() = AppResult.Success(HealthRefreshSummary(0, 0, 0))
        }
        val routingRepo = FakeRoutingRepo()
        val locProvider = LocationRegionProvider(
            FakeCoordinateFetcher(false, null),
            FakeManualCityPreferences("Yogyakarta"),
            dispatchers,
            logger
        )
        val rawVm = MapRouteViewModel(camRepo, routingRepo, locProvider, dispatchers, logger)
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = rawVm as T
        }
        val vm = ViewModelProvider(store, factory)[MapRouteViewModel::class.java]
        return MapHarness(vm, routingRepo, store, cams)
    }

    private class MapHarness(
        val viewModel: MapRouteViewModel,
        val routingRepo: FakeRoutingRepo,
        val store: ViewModelStore,
        val cameras: List<Camera>
    )

    private class FakeRoutingRepo : RoutingRepository {
        var routeFetchCount = 0
        private val saved = MutableStateFlow<List<SavedRoute>>(emptyList())

        override suspend fun searchPlaces(query: String) = AppResult.Success(
            listOf(GeocodingPlace(query, -7.801544, 110.373073))
        )

        override suspend fun fetchDrivingRoute(
            origin: GeoPoint,
            destination: GeoPoint,
            originLabel: String,
            destinationLabel: String
        ): AppResult<RoutePathResult> {
            routeFetchCount++
            return AppResult.Success(
                RoutePathResult(
                    originLabel = originLabel,
                    destinationLabel = destinationLabel,
                    points = listOf(
                        GeoPoint(-7.801283, 110.362061),
                        GeoPoint(-7.801076, 110.364752),
                        GeoPoint(-7.801683, 110.369172),
                        GeoPoint(-7.801544, 110.373073)
                    ),
                    totalDistanceMeters = 1220.0,
                    durationSeconds = 210.0
                )
            )
        }

        override fun observeSavedRoutes(): Flow<List<SavedRoute>> = saved

        override suspend fun saveRoute(
            title: String,
            origin: GeoPoint,
            destination: GeoPoint,
            corridorRadiusMeters: Int
        ): AppResult<SavedRoute> {
            val route = SavedRoute(
                id = "r-${saved.value.size + 1}",
                title = title,
                originLat = origin.latitude,
                originLon = origin.longitude,
                destLat = destination.latitude,
                destLon = destination.longitude,
                corridorRadiusMeters = corridorRadiusMeters,
                createdAt = 1_700_000_000_000L
            )
            saved.value = saved.value + route
            return AppResult.Success(route)
        }

        override suspend fun deleteSavedRoute(id: String) = AppResult.Success(Unit)
    }

    private class FakeCoordinateFetcher(
        var granted: Boolean,
        var fix: CoordinateFix?
    ) : DeviceCoordinateFetcher {
        override fun hasLocationPermission(): Boolean = granted
        override suspend fun fetchBalancedLocation(): CoordinateFix? = fix
    }

    private class FakeManualCityPreferences(initial: String?) : ManualCityPreferences {
        private val flow = MutableStateFlow(initial)
        override val manualCityFlow: Flow<String?> = flow
        override suspend fun saveManualCity(city: String?) {
            flow.value = city
        }
    }

    private fun sampleRouteCameras() = listOf(
        cam("jogja-6", "Gondomanan", "Yogyakarta", -7.801683, 110.369172),
        cam("jogja-14", "KM Nol", "Yogyakarta", -7.801076, 110.364752),
        cam("jogja-offroute-400m", "Agak Utara 400m", "Yogyakarta", -7.797800, 110.367000),
        cam("jogja-17", "PKU Muh", "Yogyakarta", -7.801283, 110.362061),
        cam("bdg-1", "Alun-Alun", "Bandung", -6.921062, 107.606394)
    )

    private fun cam(id: String, name: String, city: String, lat: Double, lon: Double) = Camera(
        id = id, name = name, city = city, province = city,
        streamUrl = "https://example.org/$id.m3u8", snapshotUrl = null, protocol = StreamProtocol.HLS,
        latitude = lat, longitude = lon, refererHeader = null, userAgentHeader = null,
        isFavorite = false, isOnline = true, lastCheckedAt = null, lastWatchedAt = null,
        nativeResolution = "1280x720", isCustom = false
    )

    private fun silentLogger() = object : AppLogger {
        override fun info(tag: String, message: String) = Unit
        override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }
}
