package com.pantau.cctv.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.core.common.RegionMatcher
import com.pantau.cctv.core.location.CoordinateFix
import com.pantau.cctv.core.location.DeviceCoordinateFetcher
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.core.location.ManualCityPreferences
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.domain.grid.GridDensityMode
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SmartCameraSearchEngine
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.domain.repository.ManualCameraInput
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.engine.thumbnail.ThumbnailStatus
import com.pantau.cctv.ui.navigation.PantauNavTab
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun filterSearchHideOfflineAndDensityUpdatesUiStateDeterministically() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            runCurrent()
            val initial = harness.viewModel.uiState.value
            assertEquals("SELAMAT SIANG", initial.greetingText)
            assertEquals("12:30:45", initial.formattedClock)
            assertEquals(3, initial.allCamerasCount)
            assertEquals(2, initial.totalOnlineCount)
            assertEquals(2, initial.regions.size)

            harness.viewModel.onEvent(DashboardEvent.SelectCity("Yogyakarta"))
            runCurrent()
            assertEquals(listOf("yg-1", "yg-2"), harness.viewModel.uiState.value.cameras.map { it.id })

            harness.viewModel.onEvent(DashboardEvent.ToggleHideOffline)
            runCurrent()
            assertEquals(listOf("yg-1"), harness.viewModel.uiState.value.cameras.map { it.id })

            harness.viewModel.onEvent(DashboardEvent.SelectCity(null))
            harness.viewModel.onEvent(DashboardEvent.ToggleHideOffline)
            harness.viewModel.onEvent(DashboardEvent.UpdateSearchQuery("Bandung"))
            runCurrent()
            advanceTimeBy(250L)
            runCurrent()
            assertEquals(listOf("bd-1"), harness.viewModel.uiState.value.cameras.map { it.id })

            harness.viewModel.onEvent(DashboardEvent.OpenCityInMonitor("Bandung"))
            runCurrent()
            assertEquals(PantauNavTab.MONITOR, harness.viewModel.uiState.value.selectedTab)
            assertEquals("Bandung", harness.viewModel.uiState.value.selectedCity)

            harness.viewModel.onEvent(DashboardEvent.SelectDensityMode(GridDensityMode.COMPACT))
            assertEquals(GridDensityMode.COMPACT, harness.viewModel.uiState.value.densityMode)
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun favoritePreviewAndWatchHistoryActionsUpdateRepositoryAndState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            runCurrent()
            val targetCam = harness.viewModel.uiState.value.cameras.first { it.id == "yg-1" }

            harness.viewModel.onEvent(DashboardEvent.ToggleFavorite(targetCam.id))
            runCurrent()
            assertEquals(listOf("yg-1"), harness.viewModel.uiState.value.favoriteCameras.map { it.id })

            harness.viewModel.onEvent(DashboardEvent.OnCameraSelected(targetCam))
            runCurrent()
            assertEquals(listOf("yg-1"), harness.viewModel.uiState.value.watchHistory.map { it.id })

            harness.viewModel.onEvent(DashboardEvent.ClearWatchHistory)
            runCurrent()
            assertTrue(harness.viewModel.uiState.value.watchHistory.isEmpty())
            assertEquals("Riwayat tontonan dibersihkan", harness.viewModel.uiState.value.statusMessage)

            harness.viewModel.onEvent(DashboardEvent.DismissStatusMessage)
            assertNull(harness.viewModel.uiState.value.statusMessage)
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun viewportPriorityTriggersHarvesterAndHealthCheckUpdatesSummaryAndErrorState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            harness.viewModel.onEvent(DashboardEvent.OnVisibleCamerasChanged(listOf("bd-1", "yg-1")))
            runCurrent()
            advanceTimeBy(120L)
            runCurrent()

            assertEquals("bd-1", harness.extractedOrder.firstOrNull())
            assertEquals(
                ThumbnailStatus.READY,
                harness.viewModel.uiState.value.thumbnails["bd-1"]?.status
            )

            harness.viewModel.onEvent(DashboardEvent.OpenTopSheet(ActiveTopSheet.HEALTH))
            assertEquals(ActiveTopSheet.HEALTH, harness.viewModel.uiState.value.activeSheet)

            harness.viewModel.onEvent(DashboardEvent.TriggerHealthCheckAll)
            runCurrent()
            assertEquals(3, harness.viewModel.uiState.value.lastHealthSummary?.totalChecked)
            assertTrue(harness.viewModel.uiState.value.statusMessage?.contains("2/3 kamera online") == true)

            harness.repository.failNextHealthRefresh = true
            harness.viewModel.onEvent(DashboardEvent.TriggerHealthCheckAll)
            runCurrent()
            assertEquals(false, harness.viewModel.uiState.value.isCheckingHealth)
            assertTrue(harness.viewModel.uiState.value.statusMessage?.contains("Gagal memeriksa server") == true)
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun timeLabelFormatterProducesExpectedGreetingsAgesAndCompactResolutions() {
        assertEquals("SELAMAT PAGI", TimeLabelFormatter.formatGreetingUpper(6))
        assertEquals("SELAMAT SIANG", TimeLabelFormatter.formatGreetingUpper(12))
        assertEquals("SELAMAT SORE", TimeLabelFormatter.formatGreetingUpper(16))
        assertEquals("SELAMAT MALAM", TimeLabelFormatter.formatGreetingUpper(22))

        assertEquals("Menunggu", TimeLabelFormatter.formatRelativeAge(0L, 1_000L))
        assertEquals("Baru saja", TimeLabelFormatter.formatRelativeAge(10_000L, 25_000L))
        assertEquals("3 mnt lalu", TimeLabelFormatter.formatRelativeAge(0L + 1_000L, 181_000L))
        assertEquals("2 jam lalu", TimeLabelFormatter.formatRelativeAge(1_000L, 7_201_000L))

        assertEquals("720p", TimeLabelFormatter.formatCompactResolution("1280x720"))
        assertNull(TimeLabelFormatter.formatCompactResolution("Unknown"))
        assertNull(TimeLabelFormatter.formatCompactResolution(null))

        val formattedTime = TimeLabelFormatter.formatClockFromEpoch(
            epochMs = Instant.parse("2026-01-15T08:05:00Z").toEpochMilli(),
            zoneId = ZoneId.of("UTC")
        )
        assertEquals("08:05", formattedTime)
    }

    @Test
    fun nearbyManualFallbackFiltersToCityAndAnnotatesDistances() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            runCurrent()
            harness.viewModel.onEvent(DashboardEvent.OnNearbyChipClicked)
            assertEquals(ActiveTopSheet.NEARBY_CHOOSER, harness.viewModel.uiState.value.activeSheet)

            harness.viewModel.onEvent(DashboardEvent.SelectManualNearbyCity("Yogyakarta"))
            runCurrent()

            val state = harness.viewModel.uiState.value
            assertTrue(state.isNearbyActive)
            assertEquals("Yogyakarta", state.nearbyCity)
            assertEquals(setOf("yg-1", "yg-2"), state.cameras.map { it.id }.toSet())
            assertTrue(state.distanceMetersByCameraId.containsKey("yg-1"))
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    private fun createHarness(
        dispatcher: kotlinx.coroutines.test.TestDispatcher
    ): TestHarness {
        var clock = 1_000_000L
        val logger = object : AppLogger {
            override fun info(tag: String, message: String) = Unit
            override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        }
        val dispatchers = TestDispatcherProvider(dispatcher)
        val repository = FakeDashboardCameraRepository(sampleCameras())
        val extractedOrder = mutableListOf<String>()
        val extractor = object : FrameExtractor {
            override suspend fun extractToWebp(
                camera: Camera,
                targetFile: File
            ): AppResult<ThumbnailExtractionOutcome> {
                delay(15L)
                targetFile.parentFile?.mkdirs()
                targetFile.writeBytes(byteArrayOf(7, 8, 9))
                extractedOrder.add(camera.id)
                return AppResult.Success(
                    ThumbnailExtractionOutcome(
                        filePath = targetFile.absolutePath,
                        updatedAtEpochMs = clock,
                        byteCount = 3L
                    )
                )
            }
        }
        val harvester = StaggeredSequentialHarvester(
            diskCache = ThumbnailDiskCache(tempFolder.root, logger, clockMs = { clock }),
            frameExtractor = extractor,
            powerGuard = DevicePowerGuard(logger),
            dispatcherProvider = dispatchers,
            logger = logger,
            cooldownMs = 50L,
            clockMs = { clock }
        )
        val locationProvider = LocationRegionProvider(
            coordinateFetcher = object : DeviceCoordinateFetcher {
                override fun hasLocationPermission(): Boolean = false
                override suspend fun fetchBalancedLocation(): CoordinateFix? = null
            },
            manualCityPreferences = object : ManualCityPreferences {
                private val flow = MutableStateFlow<String?>(null)
                override val manualCityFlow: Flow<String?> = flow
                override suspend fun saveManualCity(city: String?) {
                    flow.value = city
                }
            },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val rawVm = DashboardViewModel(
            cameraRepository = repository,
            harvester = harvester,
            powerGuard = DevicePowerGuard(logger),
            locationRegionProvider = locationProvider,
            dispatcherProvider = dispatchers,
            logger = logger,
            timeProvider = { LocalTime.of(12, 30, 45) },
            clockMs = { clock++ }
        )
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = rawVm as T
        }
        val vm = ViewModelProvider(store, factory)[DashboardViewModel::class.java]
        return TestHarness(vm, repository, harvester, store, extractedOrder)
    }

    private class TestHarness(
        val viewModel: DashboardViewModel,
        val repository: FakeDashboardCameraRepository,
        private val harvester: StaggeredSequentialHarvester,
        private val store: ViewModelStore,
        val extractedOrder: List<String>
    ) {
        fun close() {
            store.clear()
            harvester.shutdown()
        }
    }

    private class FakeDashboardCameraRepository(
        initial: List<Camera>
    ) : CameraRepository {
        private val camerasFlow = MutableStateFlow(initial)
        var failNextHealthRefresh: Boolean = false

        override fun observeCameras(
            cityFilter: String?,
            searchQuery: String,
            hideOffline: Boolean
        ): Flow<List<Camera>> = observeCamerasFiltered(cityFilter, null, null, searchQuery, hideOffline)

        override fun observeCamerasFiltered(
            cityFilter: String?,
            categoryFilter: CameraCategory?,
            tollRoadFilter: String?,
            searchQuery: String,
            hideOffline: Boolean
        ): Flow<List<Camera>> = camerasFlow.map { list ->
            list.filter { cam ->
                RegionMatcher.matchesRegion(cam, cityFilter) &&
                    (categoryFilter == null || cam.category == categoryFilter) &&
                    (tollRoadFilter == null || cam.tollRoadName == tollRoadFilter) &&
                    (!hideOffline || cam.isOnline) &&
                    SmartCameraSearchEngine.matches(cam, searchQuery)
            }
        }

        override fun observeRegions(): Flow<List<RegionSummary>> = camerasFlow.map { list ->
            list.groupBy { it.city to it.province }
                .map { (key, cams) ->
                    RegionSummary(
                        city = key.first,
                        province = key.second,
                        totalCameras = cams.size,
                        onlineCameras = cams.count { it.isOnline }
                    )
                }
        }

        override fun observeWatchHistory(limit: Int): Flow<List<Camera>> = camerasFlow.map { list ->
            list.filter { it.lastWatchedAt != null }
                .sortedByDescending { it.lastWatchedAt }
                .take(limit)
        }

        override suspend fun seedIfEmpty(): AppResult<Int> = AppResult.Success(0)
        override suspend fun syncFromRemoteUrl(url: String): AppResult<Int> = AppResult.Success(0)
        override suspend fun addCustomCamera(input: ManualCameraInput): AppResult<Camera> =
            AppResult.Failure(AppError.Validation("Not needed"))

        override suspend fun toggleFavorite(cameraId: String) {
            camerasFlow.value = camerasFlow.value.map {
                if (it.id == cameraId) it.copy(isFavorite = !it.isFavorite) else it
            }
        }

        override suspend fun markWatched(cameraId: String, watchedAtMs: Long) {
            camerasFlow.value = camerasFlow.value.map {
                if (it.id == cameraId) it.copy(lastWatchedAt = watchedAtMs) else it
            }
        }

        override suspend fun clearWatchHistory() {
            camerasFlow.value = camerasFlow.value.map { it.copy(lastWatchedAt = null) }
        }

        override suspend fun refreshHealthAll(): AppResult<HealthRefreshSummary> {
            return if (failNextHealthRefresh) {
                AppResult.Failure(AppError.Network("Timeout simulasi"))
            } else {
                val cams = camerasFlow.value
                AppResult.Success(
                    HealthRefreshSummary(
                        totalChecked = cams.size,
                        onlineCount = cams.count { it.isOnline },
                        offlineCount = cams.count { !it.isOnline }
                    )
                )
            }
        }
    }

    private fun sampleCameras(): List<Camera> = listOf(
        Camera("yg-1", "Simpang Tugu", "Yogyakarta", "DI Yogyakarta", "https://example.org/tugu.m3u8", null, StreamProtocol.HLS, -7.7829, 110.3670, null, null, false, true, null, null, "1280x720", false),
        Camera("yg-2", "Malioboro", "Yogyakarta", "DI Yogyakarta", "https://example.org/malioboro.m3u8", null, StreamProtocol.HLS, -7.7926, 110.3658, null, null, false, false, null, null, null, false),
        Camera("bd-1", "Dago", "Bandung", "Jawa Barat", "https://example.org/dago.m3u8", null, StreamProtocol.HLS, -6.8850, 107.6130, null, null, false, true, null, null, "1920x1080", false)
    )
}
