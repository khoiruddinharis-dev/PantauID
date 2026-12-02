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
import com.pantau.cctv.data.remote.CameraCatalogParser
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
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class RegionMatcherAndJabodetabekFallbackTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun regionMatcherBridgesAdminPrefixesWithoutCrossCityFalsePositives() {
        val kotaTangerangLegacy = testCam("tng-old", "JANGER KM 17", "Tangerang", "Banten", CameraCategory.TOLL, "tangerang")
        val kotaTangerangNew = testCam("tng-new", "JANGER KM 19", "Kota Tangerang", "Banten", CameraCategory.TOLL, "kota tangerang karawaci")
        val tangsel = testCam("tangsel-1", "BSD KM 13", "Tangerang Selatan", "Banten", CameraCategory.TOLL, "tangsel serpong bsd")
        val kabTng = testCam("kbtng-1", "Cikupa 1", "Kab. Tangerang", "Banten", CameraCategory.STREET, "kab. tangerang cikupa")
        val jakarta = testCam("jkt-1", "Cawang KM 00", "Jakarta", "DKI Jakarta", CameraCategory.TOLL, "dki jakarta jakarta timur")
        val karawangJapek = testCam("krw-1", "CIKAMPEK KM 47", "Karawang", "Jawa Barat", CameraCategory.TOLL, "tol jakarta cikampek karawang")
        val merakSerang = testCam("srg-1", "Merak Exit", "Serang", "Banten", CameraCategory.TOLL, "tol tangerang merak serang")

        assertTrue(RegionMatcher.matchesRegion(kotaTangerangLegacy, "Kota Tangerang"))
        assertTrue(RegionMatcher.matchesRegion(kotaTangerangNew, "Kota Tangerang"))
        assertFalse(RegionMatcher.matchesRegion(tangsel, "Kota Tangerang"))
        assertFalse(RegionMatcher.matchesRegion(kabTng, "Kota Tangerang"))
        assertFalse(RegionMatcher.matchesRegion(merakSerang, "Kota Tangerang"))

        assertTrue(RegionMatcher.matchesRegion(tangsel, "Tangerang Selatan"))
        assertTrue(RegionMatcher.matchesRegion(tangsel, "Tangsel"))
        assertTrue(RegionMatcher.matchesRegion(tangsel, "Serpong"))
        assertFalse(RegionMatcher.matchesRegion(kotaTangerangNew, "Tangerang Selatan"))

        assertTrue(RegionMatcher.matchesRegion(jakarta, "DKI Jakarta"))
        assertTrue(RegionMatcher.matchesRegion(jakarta, "Jakarta Selatan"))
        assertFalse(RegionMatcher.matchesRegion(karawangJapek, "Jakarta"))
    }

    @Test
    fun regionChipsAndSmartSearchReturnLiveCamerasForKotaTangerangTangselAndJakarta() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarnessFromBundledSeed(dispatcher)

        try {
            runCurrent()
            val allState = harness.vm.uiState.value
            assertTrue(allState.allCamerasCount >= 1400)

            // 1. Selecting region chips under ALL category matches non-empty results matching chip counts
            listOf("Kota Tangerang", "Tangerang Selatan", "Jakarta").forEach { city ->
                harness.vm.onEvent(DashboardEvent.SelectCity(city))
                runCurrent()
                val st = harness.vm.uiState.value
                assertTrue("Expected >0 cameras for $city chip", st.cameras.isNotEmpty())
                val chipCount = st.filterBarRegions.firstOrNull { it.city == city }?.totalCameras
                assertEquals("Chip count must equal filtered result size for $city", chipCount, st.cameras.size)
            }

            // 2. Text queries across admin variants & abbreviations
            harness.vm.onEvent(DashboardEvent.SelectCity(null))
            listOf("kota tangerang", "tangerang selatan", "tangsel", "jakarta", "dki jakarta").forEach { q ->
                harness.vm.onEvent(DashboardEvent.UpdateSearchQuery(q))
                runCurrent()
                advanceTimeBy(250L)
                runCurrent()
                val res = harness.vm.uiState.value.cameras
                assertTrue("Expected >0 search results for '$q'", res.isNotEmpty())
            }
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun conflictingCategoryOrTollRoadTriggersSmartFallbackAndResetsCleanly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarnessFromBundledSeed(dispatcher)

        try {
            runCurrent()
            // Switch to STREET category: chip row omits 0-street cities like Jakarta/Kota Tangerang/Tangsel
            harness.vm.onEvent(DashboardEvent.SelectCategory(DashboardFilterCategory.STREET))
            runCurrent()
            val streetChips = harness.vm.uiState.value.filterBarRegions.map { it.city }
            assertFalse(streetChips.contains("Kota Tangerang"))
            assertFalse(streetChips.contains("Tangerang Selatan"))
            assertFalse(streetChips.contains("Jakarta"))
            assertTrue(streetChips.contains("Kab. Tangerang"))

            // Selecting/searching "kota tangerang" while on STREET produces Smart Toll Fallback (not dead-end)
            harness.vm.onEvent(DashboardEvent.SelectCity("Kota Tangerang"))
            runCurrent()
            val blockedState = harness.vm.uiState.value
            assertTrue(blockedState.cameras.isEmpty())
            assertNotNull(blockedState.emptyStateFallback)
            val tollAvailable = blockedState.emptyStateFallback!!.tollCount
            assertTrue("Expected >0 toll cameras in fallback for Kota Tangerang", tollAvailable > 0)

            // 1-tap fallback switches cleanly to TOLL and renders all toll cameras
            harness.vm.onEvent(DashboardEvent.ApplyEmptyStateFallback(DashboardFilterCategory.TOLL))
            runCurrent()
            val recovered = harness.vm.uiState.value
            assertEquals(DashboardFilterCategory.TOLL, recovered.selectedCategory)
            assertEquals(tollAvailable, recovered.cameras.size)

            // Conflicting tollRoad filter is cleared when user switches to a different city chip
            harness.vm.onEvent(DashboardEvent.SelectTollRoad("Tol Cipularang"))
            runCurrent()
            harness.vm.onEvent(DashboardEvent.SelectCity("Jakarta"))
            runCurrent()
            assertNull(harness.vm.uiState.value.selectedTollRoad)
            assertTrue(harness.vm.uiState.value.cameras.isNotEmpty())
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun nearbyManualDialogSelectionsAlwaysResetConflictsAndReturnCameras() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarnessFromBundledSeed(dispatcher)

        try {
            runCurrent()
            listOf("Kota Tangerang", "Tangerang Selatan", "Jakarta").forEach { city ->
                // Simulate user previously trapped in STREET category + unrelated search/toll filter
                harness.vm.onEvent(DashboardEvent.SelectCategory(DashboardFilterCategory.STREET))
                harness.vm.onEvent(DashboardEvent.SelectManualNearbyCity(city))
                runCurrent()
                val st = harness.vm.uiState.value
                assertEquals(DashboardFilterCategory.ALL, st.selectedCategory)
                assertNull(st.selectedTollRoad)
                assertTrue(st.isNearbyActive)
                assertEquals(city, st.nearbyCity)
                assertTrue("Expected >0 nearby cameras for manual fallback '$city'", st.cameras.isNotEmpty())
            }
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    private fun createHarnessFromBundledSeed(dispatcher: kotlinx.coroutines.test.TestDispatcher): Harness {
        val seedFile = listOf(
            File("src/main/assets/catalog_seed.json"),
            File("app/src/main/assets/catalog_seed.json")
        ).firstOrNull { it.exists() } ?: error("catalog_seed.json missing")
        val logger = object : AppLogger {
            override fun info(tag: String, message: String) = Unit
            override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        }
        val dispatchers = TestDispatcherProvider(dispatcher)
        val cameras = (CameraCatalogParser(logger).parse(seedFile.readText(Charsets.UTF_8)) as AppResult.Success).value.cameras
        val repo = InMemoryCatalogRepo(cameras)
        val harvester = StaggeredSequentialHarvester(
            diskCache = ThumbnailDiskCache(tempFolder.newFolder("cache"), logger),
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(camera: Camera, targetFile: File): AppResult<ThumbnailExtractionOutcome> =
                    AppResult.Failure(AppError.Network("Stub"))
            },
            powerGuard = DevicePowerGuard(logger),
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val locationProvider = LocationRegionProvider(
            coordinateFetcher = object : DeviceCoordinateFetcher {
                override fun hasLocationPermission(): Boolean = false
                override suspend fun fetchBalancedLocation(): CoordinateFix? = null
            },
            manualCityPreferences = object : ManualCityPreferences {
                private val f = MutableStateFlow<String?>(null)
                override val manualCityFlow: Flow<String?> = f
                override suspend fun saveManualCity(city: String?) { f.value = city }
            },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = DashboardViewModel(
                    cameraRepository = repo,
                    harvester = harvester,
                    powerGuard = DevicePowerGuard(logger),
                    locationRegionProvider = locationProvider,
                    dispatcherProvider = dispatchers,
                    logger = logger,
                    timeProvider = { LocalTime.of(12, 0, 0) }
                ) as T
            }
        )[DashboardViewModel::class.java]
        return Harness(vm, store, harvester)
    }

    private class Harness(
        val vm: DashboardViewModel,
        private val store: ViewModelStore,
        private val harvester: StaggeredSequentialHarvester
    ) {
        fun close() {
            store.clear()
            harvester.shutdown()
        }
    }

    private class InMemoryCatalogRepo(initial: List<Camera>) : CameraRepository {
        private val flow = MutableStateFlow(initial)
        override fun observeCameras(cityFilter: String?, searchQuery: String, hideOffline: Boolean): Flow<List<Camera>> =
            observeCamerasFiltered(cityFilter, null, null, searchQuery, hideOffline)

        override fun observeCamerasFiltered(
            cityFilter: String?,
            categoryFilter: CameraCategory?,
            tollRoadFilter: String?,
            searchQuery: String,
            hideOffline: Boolean
        ): Flow<List<Camera>> = flow.map { list ->
            list.filter { cam ->
                RegionMatcher.matchesRegion(cam, cityFilter) &&
                    (categoryFilter == null || cam.category == categoryFilter) &&
                    (tollRoadFilter == null || cam.tollRoadName == tollRoadFilter) &&
                    (!hideOffline || cam.isOnline) &&
                    SmartCameraSearchEngine.matches(cam, searchQuery)
            }
        }

        override fun observeRegions(): Flow<List<RegionSummary>> = flow.map { list ->
            list.groupBy { it.city to it.province }
                .map { (k, v) -> RegionSummary(k.first, k.second, v.size, v.count { it.isOnline }) }
                .sortedWith(compareByDescending<RegionSummary> { it.totalCameras }.thenBy { it.city })
        }

        override fun observeWatchHistory(limit: Int): Flow<List<Camera>> = MutableStateFlow(emptyList())
        override suspend fun seedIfEmpty(): AppResult<Int> = AppResult.Success(0)
        override suspend fun syncFromRemoteUrl(url: String): AppResult<Int> = AppResult.Success(0)
        override suspend fun addCustomCamera(input: ManualCameraInput): AppResult<Camera> =
            AppResult.Failure(AppError.Validation("Unused"))
        override suspend fun toggleFavorite(cameraId: String) = Unit
        override suspend fun markWatched(cameraId: String, watchedAtMs: Long) = Unit
        override suspend fun clearWatchHistory() = Unit
        override suspend fun refreshHealthAll(): AppResult<HealthRefreshSummary> =
            AppResult.Success(HealthRefreshSummary(0, 0, 0))
    }

    private fun testCam(
        id: String,
        name: String,
        city: String,
        province: String,
        category: CameraCategory,
        aliases: String
    ) = Camera(
        id = id,
        name = name,
        city = city,
        province = province,
        streamUrl = "https://example.org/$id.m3u8",
        snapshotUrl = null,
        protocol = StreamProtocol.HLS,
        latitude = -6.2,
        longitude = 106.7,
        refererHeader = null,
        userAgentHeader = null,
        isFavorite = false,
        isOnline = true,
        lastCheckedAt = null,
        lastWatchedAt = null,
        nativeResolution = null,
        isCustom = false,
        category = category,
        tollRoadName = if (category == CameraCategory.TOLL) "Tol Uji" else null,
        kmMarker = null,
        searchAliases = aliases,
        sourcePortal = "Test"
    )
}
