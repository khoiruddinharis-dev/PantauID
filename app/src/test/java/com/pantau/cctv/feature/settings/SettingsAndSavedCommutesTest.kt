package com.pantau.cctv.feature.settings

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
import com.pantau.cctv.core.location.ManualCityPreferences
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.core.power.PowerPauseReason
import com.pantau.cctv.core.sync.CatalogSyncScheduler
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.data.repository.InMemoryAppSettingsRepository
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.domain.repository.ManualCameraInput
import com.pantau.cctv.domain.settings.AppSettings
import com.pantau.cctv.domain.settings.AppThemeMode
import com.pantau.cctv.domain.settings.DefaultVideoQuality
import com.pantau.cctv.domain.settings.ThumbnailIntervalOption
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.feature.maproute.GeocodingPlace
import com.pantau.cctv.feature.maproute.MapRouteEvent
import com.pantau.cctv.feature.maproute.MapRouteViewModel
import com.pantau.cctv.feature.maproute.RoutePathResult
import com.pantau.cctv.feature.maproute.RoutingRepository
import com.pantau.cctv.feature.player.PlayerEvent
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.ui.dashboard.DashboardEvent
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsAndSavedCommutesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun settingsPersistAndPropagateToHarvesterPowerGuardPlayerAndMapRoute() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            runCurrent()

            // Interval 3 menit updates diskCache TTL; Manual saja pauses via PowerGuard
            harness.settingsVm.onEvent(SettingsEvent.SelectThumbnailInterval(ThumbnailIntervalOption.THREE_MINUTES))
            runCurrent()
            assertEquals(180_000L, harness.diskCache.getDefaultTtlMs())
            assertTrue(harness.powerGuard.policyState.value.canHarvest)

            harness.settingsVm.onEvent(SettingsEvent.SelectThumbnailInterval(ThumbnailIntervalOption.MANUAL_ONLY))
            runCurrent()
            assertEquals(PowerPauseReason.MANUAL_ONLY, harness.powerGuard.policyState.value.pauseReason)
            assertFalse(harness.powerGuard.policyState.value.canHarvest)

            harness.settingsVm.onEvent(SettingsEvent.SelectThumbnailInterval(ThumbnailIntervalOption.FIVE_MINUTES))
            runCurrent()
            assertEquals(300_000L, harness.diskCache.getDefaultTtlMs())
            assertTrue(harness.powerGuard.policyState.value.canHarvest)

            // Power guard toggles (low battery < 20% & metered network 2x)
            harness.powerGuard.updateBattery(15, isCharging = false)
            assertEquals(PowerPauseReason.LOW_BATTERY, harness.powerGuard.policyState.value.pauseReason)
            harness.settingsVm.onEvent(SettingsEvent.SetPauseOnLowBattery(false))
            runCurrent()
            assertTrue(harness.powerGuard.policyState.value.canHarvest)

            harness.powerGuard.updateMeteredNetwork(true)
            assertEquals(600_000L, harness.powerGuard.policyState.value.effectiveTtlMs(300_000L))
            harness.settingsVm.onEvent(SettingsEvent.SetConserveOnMetered(false))
            runCurrent()
            assertEquals(300_000L, harness.powerGuard.policyState.value.effectiveTtlMs(300_000L))

            // Default quality propagates into PlayerViewModel -> ActivePlayerController.startSession
            harness.settingsVm.onEvent(SettingsEvent.SelectDefaultQuality(DefaultVideoQuality.FULL_HD_1080))
            runCurrent()
            val cam = harness.cameraRepo.camerasFlow.value.first()
            harness.playerVm.onEvent(PlayerEvent.OpenCamera(cam))
            runCurrent()
            assertEquals(QualityTier.FULL_HD_1080, harness.lastStartedQuality)

            // Default corridor radius propagates into MapRouteViewModel when opened
            harness.settingsVm.onEvent(SettingsEvent.SelectDefaultCorridorRadius(500))
            runCurrent()
            harness.mapRouteVm.onEvent(MapRouteEvent.OpenScreen)
            assertEquals(500, harness.mapRouteVm.uiState.value.corridorRadiusMeters)

            // Theme defaults to LIGHT (Crisp White & Cyan) and persists changes
            assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStoredName(null))
            assertEquals(AppThemeMode.LIGHT, harness.settingsVm.uiState.value.settings.themeMode)
            harness.settingsVm.onEvent(SettingsEvent.SelectThemeMode(AppThemeMode.DARK))
            runCurrent()
            assertEquals(AppThemeMode.DARK, harness.settingsVm.uiState.value.settings.themeMode)
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun remoteCatalogSyncManualCameraConnectionCheckAndClearCacheWorkEndToEnd() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val server = MockWebServer().apply { start() }
        val harness = createHarness(dispatcher)

        try {
            server.enqueue(MockResponse().setResponseCode(200))
            val probeUrl = server.url("/live/simpang-lima.m3u8").toString()

            harness.settingsVm.onEvent(SettingsEvent.UpdateRemoteCatalogUrl(server.url("/catalog.json").toString()))
            harness.settingsVm.onEvent(SettingsEvent.SyncRemoteCatalog)
            runCurrent()
            assertTrue(harness.settingsVm.uiState.value.statusMessage.orEmpty().contains("2 kamera"))

            // Manual camera dialog + connection test + save
            harness.settingsVm.onEvent(SettingsEvent.OpenManualCameraDialog)
            harness.settingsVm.onEvent(
                SettingsEvent.UpdateManualForm(
                    ManualCameraFormState(
                        name = "Simpang Lima Semarang",
                        city = "Semarang",
                        province = "Jawa Tengah",
                        streamUrl = probeUrl,
                        protocol = StreamProtocol.HLS
                    )
                )
            )
            harness.settingsVm.onEvent(SettingsEvent.TestManualCameraConnection)
            runCurrent()
            assertEquals(true, harness.settingsVm.uiState.value.connectionTestOk)
            assertTrue(harness.settingsVm.uiState.value.connectionTestMessage.orEmpty().contains("HTTP 200"))

            harness.settingsVm.onEvent(SettingsEvent.SaveManualCamera)
            runCurrent()
            assertFalse(harness.settingsVm.uiState.value.isManualDialogOpen)
            assertTrue(harness.cameraRepo.camerasFlow.value.any { it.name == "Simpang Lima Semarang" })

            // Write sample thumbnail -> verify size > 0 -> clear cache -> size 0
            harness.diskCache.putBytes("cam-1", ByteArray(2048) { 1 })
            harness.settingsVm.onEvent(SettingsEvent.RefreshCacheSize)
            runCurrent()
            assertTrue(harness.settingsVm.uiState.value.cacheSizeBytes >= 2048L)

            harness.settingsVm.onEvent(SettingsEvent.ClearThumbnailCache)
            runCurrent()
            assertEquals(0L, harness.settingsVm.uiState.value.cacheSizeBytes)
            assertEquals("0 B", harness.settingsVm.uiState.value.formattedCacheSize)
        } finally {
            server.shutdown()
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun savedCommutesOneTapLoadAndDeleteSynchronizeAcrossHomeAndMapRoute() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            runCurrent()
            val saved = SavedRoute(
                id = "commute-jogja",
                title = "PKU Muhammadiyah → Permata Senopati",
                originLat = -7.801283,
                originLon = 110.362061,
                destLat = -7.801544,
                destLon = 110.373073,
                corridorRadiusMeters = 100,
                createdAt = 1_700_000_000_000L
            )
            harness.routingRepo.savedFlow.value = listOf(saved)
            runCurrent()

            assertEquals(listOf(saved), harness.dashboardVm.uiState.value.savedRoutes)

            // 1-tap open from saved commute -> populates MapRoute and matches corridor cameras
            harness.mapRouteVm.onEvent(MapRouteEvent.OpenSavedRoute(saved))
            runCurrent()
            val mapState = harness.mapRouteVm.uiState.value
            assertTrue(mapState.isVisible)
            assertEquals(100, mapState.corridorRadiusMeters)
            assertNotNull(mapState.activeRoute)
            assertEquals(listOf("cam-1", "cam-2"), mapState.corridorCameras.map { it.camera.id })

            // Delete from dashboard -> clears both Dashboard and MapRoute
            harness.dashboardVm.onEvent(DashboardEvent.DeleteSavedRoute(saved.id))
            runCurrent()
            assertTrue(harness.dashboardVm.uiState.value.savedRoutes.isEmpty())
            assertEquals(0, harness.mapRouteVm.uiState.value.savedRoutesCount)
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun wifiOnlyToggleAndAutoSyncSchedulerPersistAndRecordLastSyncSummary() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val harness = createHarness(dispatcher)

        try {
            runCurrent()

            // Default settings pre-configure GitHub raw catalog URL + auto-sync ON and schedule immediately
            assertEquals(AppSettings.DEFAULT_REMOTE_CATALOG_URL, harness.settingsVm.uiState.value.settings.remoteCatalogUrl)
            assertEquals(AppSettings.DEFAULT_REMOTE_CATALOG_URL, harness.settingsVm.uiState.value.remoteUrlInput)
            assertTrue(harness.settingsVm.uiState.value.settings.autoSyncCatalogEnabled)
            assertTrue(harness.scheduler.calls.contains(true to AppSettings.DEFAULT_REMOTE_CATALOG_URL))

            // Enable Wi-Fi-only thumbnails -> reflected in AppSettings and PowerGuard
            harness.settingsVm.onEvent(SettingsEvent.SetWifiOnlyThumbnails(true))
            runCurrent()
            assertTrue(harness.settingsVm.uiState.value.settings.wifiOnlyThumbnails)
            assertTrue(harness.powerGuard.policyState.value.wifiOnlyThumbnailsEnabled)

            harness.powerGuard.updateNetworkState(isMetered = true, isUnmeteredWifi = false)
            assertFalse(harness.powerGuard.policyState.value.canHarvest)
            assertEquals(PowerPauseReason.WIFI_ONLY_REQUIRED, harness.powerGuard.policyState.value.pauseReason)

            harness.powerGuard.updateNetworkState(isMetered = false, isUnmeteredWifi = true)
            assertTrue(harness.powerGuard.policyState.value.canHarvest)

            // Persist HTTPS catalog URL + enable Auto-Sync -> scheduler invoked cleanly
            val rawUrl = "https://raw.githubusercontent.com/pantauid/catalog/main/docs/catalog/pantauid_catalog_v2.json"
            harness.settingsVm.onEvent(SettingsEvent.UpdateRemoteCatalogUrl(rawUrl))
            harness.settingsVm.onEvent(SettingsEvent.SetAutoSyncCatalog(true))
            runCurrent()
            assertEquals(rawUrl, harness.settingsVm.uiState.value.settings.remoteCatalogUrl)
            assertTrue(harness.settingsVm.uiState.value.settings.autoSyncCatalogEnabled)
            assertEquals(true to rawUrl, harness.scheduler.calls.last())

            // Trigger manual sync -> updates lastCatalogSyncEpochMs & summary
            harness.settingsVm.onEvent(SettingsEvent.SyncRemoteCatalog)
            runCurrent()
            assertEquals("2 kamera aktif · Berhasil", harness.settingsVm.uiState.value.settings.lastCatalogSyncSummary)
            assertNotNull(harness.settingsVm.uiState.value.settings.lastCatalogSyncEpochMs)

            // Disable auto-sync -> scheduler cancels unique work
            harness.settingsVm.onEvent(SettingsEvent.SetAutoSyncCatalog(false))
            runCurrent()
            assertFalse(harness.settingsVm.uiState.value.settings.autoSyncCatalogEnabled)
            assertEquals(false to rawUrl, harness.scheduler.calls.last())
        } finally {
            harness.close()
            Dispatchers.resetMain()
        }
    }

    private class Harness(
        val settingsRepo: InMemoryAppSettingsRepository,
        val settingsCoordinator: SettingsRuntimeCoordinator,
        val powerGuard: DevicePowerGuard,
        val diskCache: ThumbnailDiskCache,
        val harvester: StaggeredSequentialHarvester,
        val cameraRepo: FakeCameraRepo,
        val routingRepo: FakeRoutingRepo,
        val dashboardVm: DashboardViewModel,
        val mapRouteVm: MapRouteViewModel,
        val playerVm: PlayerViewModel,
        val settingsVm: SettingsViewModel,
        val scheduler: RecordingCatalogSyncScheduler,
        private val store: ViewModelStore,
        val qualityCapture: () -> QualityTier?
    ) {
        val lastStartedQuality: QualityTier? get() = qualityCapture()
        fun close() {
            store.clear()
            settingsCoordinator.shutdown()
            harvester.shutdown()
        }
    }

    private fun createHarness(dispatcher: kotlinx.coroutines.test.TestDispatcher): Harness {
        val dispatchers = TestDispatcherProvider(dispatcher)
        val logger = object : AppLogger {
            override fun info(tag: String, message: String) = Unit
            override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        }
        val cacheDir = tempFolder.newFolder("cache_${System.nanoTime()}")
        val diskCache = ThumbnailDiskCache(cacheDir, logger)
        val powerGuard = DevicePowerGuard(logger)
        var clock = 1_700_000_000_000L
        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(camera: Camera, targetFile: File): AppResult<ThumbnailExtractionOutcome> =
                    AppResult.Failure(AppError.Network("Offline test"))
            },
            powerGuard = powerGuard,
            dispatcherProvider = dispatchers,
            logger = logger,
            cooldownMs = 10L,
            clockMs = { clock++ }
        )
        val scheduler = RecordingCatalogSyncScheduler()
        val settingsRepo = InMemoryAppSettingsRepository()
        val coordinator = SettingsRuntimeCoordinator(settingsRepo, powerGuard, diskCache, harvester, dispatchers, scheduler).apply {
            start()
        }
        val cameraRepo = FakeCameraRepo()
        val routingRepo = FakeRoutingRepo()
        val locationProvider = LocationRegionProvider(
            coordinateFetcher = object : DeviceCoordinateFetcher {
                override fun hasLocationPermission(): Boolean = false
                override suspend fun fetchBalancedLocation(): CoordinateFix? = null
            },
            manualCityPreferences = object : ManualCityPreferences {
                override val manualCityFlow: Flow<String?> = MutableStateFlow(null)
                override suspend fun saveManualCity(city: String?) = Unit
            },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        var capturedQuality: QualityTier? = null
        val playerController = object : ActivePlayerController {
            override val state = MutableStateFlow(PlayerEngineState())
            override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
                capturedQuality = initialQuality
                state.value = PlayerEngineState(activeCamera = camera, playlist = playlist, isSessionActive = true)
            }
            override fun switchCamera(camera: Camera) = Unit
            override fun selectQuality(tier: QualityTier) = Unit
            override fun togglePlayPause() = Unit
            override fun toggleMute() = Unit
            override fun retry() = Unit
            override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) = Unit
            override fun closeSession() { state.value = PlayerEngineState() }
        }
        val okHttp = OkHttpClient()
        val healthChecker = CameraHealthChecker(okHttp, dispatchers, logger)
        val store = ViewModelStore()
        val rawDashboard = DashboardViewModel(cameraRepo, harvester, powerGuard, locationProvider, dispatchers, logger, routingRepository = routingRepo)
        val rawMap = MapRouteViewModel(cameraRepo, routingRepo, locationProvider, dispatchers, logger, settingsRepo.settings)
        val rawPlayer = PlayerViewModel(
            playerController, cameraRepo, { AppResult.Failure(AppError.Validation("Offline")) },
            harvester.playerSuspended, dispatchers, logger, defaultQualityProvider = { coordinator.currentDefaultQualityTier() }
        )
        val rawSettings = SettingsViewModel(settingsRepo, cameraRepo, healthChecker, diskCache, harvester, dispatchers, logger, scheduler, clockMs = { 1_750_000_000_000L })
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
                modelClass.isAssignableFrom(DashboardViewModel::class.java) -> rawDashboard as T
                modelClass.isAssignableFrom(MapRouteViewModel::class.java) -> rawMap as T
                modelClass.isAssignableFrom(PlayerViewModel::class.java) -> rawPlayer as T
                modelClass.isAssignableFrom(SettingsViewModel::class.java) -> rawSettings as T
                else -> throw IllegalArgumentException("Unknown VM")
            }
        }
        val provider = ViewModelProvider(store, factory)
        return Harness(
            settingsRepo = settingsRepo,
            settingsCoordinator = coordinator,
            powerGuard = powerGuard,
            diskCache = diskCache,
            harvester = harvester,
            cameraRepo = cameraRepo,
            routingRepo = routingRepo,
            dashboardVm = provider[DashboardViewModel::class.java],
            mapRouteVm = provider[MapRouteViewModel::class.java],
            playerVm = provider[PlayerViewModel::class.java],
            settingsVm = provider[SettingsViewModel::class.java],
            scheduler = scheduler,
            store = store,
            qualityCapture = { capturedQuality }
        )
    }

    private class RecordingCatalogSyncScheduler : CatalogSyncScheduler {
        val calls = mutableListOf<Pair<Boolean, String>>()
        override fun syncSchedule(autoSyncEnabled: Boolean, remoteCatalogUrl: String) {
            calls.add(autoSyncEnabled to remoteCatalogUrl)
        }
    }

    private class FakeCameraRepo : CameraRepository {
        val camerasFlow = MutableStateFlow(
            listOf(
                Camera(
                    id = "cam-1",
                    name = "PKU Muh",
                    city = "Yogyakarta",
                    province = "DIY",
                    streamUrl = "https://example.com/1.m3u8",
                    snapshotUrl = null,
                    protocol = StreamProtocol.HLS,
                    latitude = -7.801283,
                    longitude = 110.362061,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = false,
                    isOnline = true,
                    lastCheckedAt = null,
                    lastWatchedAt = null,
                    nativeResolution = null,
                    isCustom = false
                ),
                Camera(
                    id = "cam-2",
                    name = "KM Nol",
                    city = "Yogyakarta",
                    province = "DIY",
                    streamUrl = "https://example.com/2.m3u8",
                    snapshotUrl = null,
                    protocol = StreamProtocol.HLS,
                    latitude = -7.801076,
                    longitude = 110.364752,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = false,
                    isOnline = true,
                    lastCheckedAt = null,
                    lastWatchedAt = null,
                    nativeResolution = null,
                    isCustom = false
                )
            )
        )
        override fun observeCameras(cityFilter: String?, searchQuery: String, hideOffline: Boolean): Flow<List<Camera>> = camerasFlow
        override fun observeRegions(): Flow<List<RegionSummary>> = camerasFlow.map { emptyList() }
        override fun observeWatchHistory(limit: Int): Flow<List<Camera>> = MutableStateFlow(emptyList())
        override suspend fun seedIfEmpty(): AppResult<Int> = AppResult.Success(2)
        override suspend fun syncFromRemoteUrl(url: String): AppResult<Int> = AppResult.Success(2)
        override suspend fun addCustomCamera(input: ManualCameraInput): AppResult<Camera> {
            val added = Camera(
                id = "manual-${System.nanoTime()}",
                name = input.name,
                city = input.city,
                province = input.province,
                streamUrl = input.streamUrl,
                snapshotUrl = input.snapshotUrl,
                protocol = input.protocol,
                latitude = input.latitude,
                longitude = input.longitude,
                refererHeader = input.refererHeader,
                userAgentHeader = input.userAgentHeader,
                isFavorite = false,
                isOnline = true,
                lastCheckedAt = null,
                lastWatchedAt = null,
                nativeResolution = null,
                isCustom = true
            )
            camerasFlow.update { it + added }
            return AppResult.Success(added)
        }
        override suspend fun toggleFavorite(cameraId: String) = Unit
        override suspend fun markWatched(cameraId: String, watchedAtMs: Long) = Unit
        override suspend fun clearWatchHistory() = Unit
        override suspend fun refreshHealthAll(): AppResult<HealthRefreshSummary> = AppResult.Success(HealthRefreshSummary(2, 2, 0))
    }

    private class FakeRoutingRepo : RoutingRepository {
        val savedFlow = MutableStateFlow<List<SavedRoute>>(emptyList())
        override suspend fun searchPlaces(query: String) = AppResult.Success(emptyList<GeocodingPlace>())
        override suspend fun fetchDrivingRoute(origin: GeoPoint, destination: GeoPoint, originLabel: String, destinationLabel: String) =
            AppResult.Success(
                RoutePathResult(
                    originLabel = originLabel,
                    destinationLabel = destinationLabel,
                    points = listOf(GeoPoint(-7.801283, 110.362061), GeoPoint(-7.801076, 110.364752), GeoPoint(-7.801544, 110.373073)),
                    totalDistanceMeters = 1200.0,
                    durationSeconds = 180.0
                )
            )
        override fun observeSavedRoutes(): Flow<List<SavedRoute>> = savedFlow
        override suspend fun saveRoute(title: String, origin: GeoPoint, destination: GeoPoint, corridorRadiusMeters: Int): AppResult<SavedRoute> =
            AppResult.Success(SavedRoute("r-1", title, origin.latitude, origin.longitude, destination.latitude, destination.longitude, corridorRadiusMeters, 0L))
        override suspend fun deleteSavedRoute(id: String): AppResult<Unit> {
            savedFlow.update { list -> list.filterNot { it.id == id } }
            return AppResult.Success(Unit)
        }
    }
}
