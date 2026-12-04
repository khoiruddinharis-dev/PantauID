package com.pantau.cctv.feature.settings

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DefaultDispatcherProvider
import com.pantau.cctv.core.location.CoordinateFix
import com.pantau.cctv.core.location.DeviceCoordinateFetcher
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.core.location.ManualCityPreferences
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.core.sync.CatalogSyncScheduler
import com.pantau.cctv.core.sync.WorkManagerCatalogSyncScheduler
import com.pantau.cctv.data.local.PantauDatabase
import com.pantau.cctv.data.local.entity.SavedRouteEntity
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.data.repository.CatalogSyncRepository
import com.pantau.cctv.data.repository.InMemoryAppSettingsRepository
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.settings.AppSettings
import com.pantau.cctv.domain.settings.AppThemeMode
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.feature.maproute.MapRouteViewModel
import com.pantau.cctv.feature.maproute.OsmRoutingRepository
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.feature.snapshots.MediaImageStorage
import com.pantau.cctv.feature.snapshots.RoomMediaStoreSnapshotRepository
import com.pantau.cctv.feature.snapshots.SnapshotsViewModel
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import com.pantau.cctv.ui.shell.PantauApp
import com.pantau.cctv.ui.theme.PantauTheme
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsAndSavedCommutesUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val stores = mutableListOf<ViewModelStore>()
    private val coordinators = mutableListOf<SettingsRuntimeCoordinator>()
    private val harvesters = mutableListOf<StaggeredSequentialHarvester>()
    private val databases = mutableListOf<PantauDatabase>()
    private val cacheDirs = mutableListOf<File>()
    private val servers = mutableListOf<MockWebServer>()

    @After
    fun tearDown() {
        runCatching {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            WorkManager.getInstance(ctx).cancelUniqueWork(CatalogSyncScheduler.UNIQUE_WORK_NAME)
        }
        stores.forEach { it.clear() }
        coordinators.forEach { it.shutdown() }
        harvesters.forEach { it.shutdown() }
        android.os.SystemClock.sleep(150L)
        databases.forEach { it.close() }
        cacheDirs.forEach { it.deleteRecursively() }
        servers.forEach { runCatching { it.shutdown() } }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun settingsTabPersistsPreferencesAddsManualCameraAndClearsCacheAndSavedCommutesLaunch() {
        val server = startRoutingMockServer()
        val harness = createHarness(server)
        val expandedSize = WindowSizeClass.calculateFromSize(DpSize(1137.dp, 711.dp))

        composeRule.setContent {
            val settingsState by harness.settingsVm.uiState.collectAsStateWithLifecycle()
            val darkTheme = when (settingsState.settings.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            PantauTheme(darkTheme = darkTheme) {
                PantauApp(
                    windowSizeClass = expandedSize,
                    viewModel = harness.dashboardVm,
                    playerViewModel = harness.playerVm,
                    snapshotsViewModel = harness.snapshotsVm,
                    mapRouteViewModel = harness.mapRouteVm,
                    settingsViewModel = harness.settingsVm,
                    surfaceHost = harness.surfaceHost
                )
            }
        }

        // 1. Open Lainnya (Settings) tab and test interactive controls
        composeRule.onNodeWithTag("nav_tab_more").performClick()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_layout_twocol").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_interval_5").performClick()
        composeRule.onNodeWithTag("settings_quality_FULL_HD_1080").performClick()
        composeRule.onNodeWithTag("settings_radius_500").performClick()
        composeRule.onNodeWithTag("settings_theme_DARK").performClick()

        // Enable Wi-Fi-only thumbnails switch and verify PowerGuard persistence
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("switch_wifi_only_thumbnails"))
        composeRule.onNodeWithTag("switch_wifi_only_thumbnails").performClick()
        composeRule.waitUntil(3_000L) {
            harness.settingsVm.uiState.value.settings.wifiOnlyThumbnails
        }

        // Default GitHub catalog URL & auto-sync schedule WorkManager immediately; verify replacement + toggle OFF/ON
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val wm = WorkManager.getInstance(ctx)
        composeRule.waitUntil(5_000L) {
            harness.settingsVm.uiState.value.remoteUrlInput == AppSettings.DEFAULT_REMOTE_CATALOG_URL &&
                wm.getWorkInfosForUniqueWork(CatalogSyncScheduler.UNIQUE_WORK_NAME).get()
                    .any { it.state == WorkInfo.State.ENQUEUED }
        }
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_remote_catalog_input"))
        composeRule.onNodeWithTag("settings_remote_catalog_input")
            .performTextReplacement("https://raw.githubusercontent.com/pantauid/catalog/main/docs/catalog/pantauid_catalog_v2.json")
        composeRule.waitUntil(5_000L) {
            wm.getWorkInfosForUniqueWork(CatalogSyncScheduler.UNIQUE_WORK_NAME).get()
                .any { it.state == WorkInfo.State.ENQUEUED }
        }
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("switch_auto_sync_catalog"))
        composeRule.onNodeWithTag("switch_auto_sync_catalog").performClick()
        composeRule.waitUntil(15_000L) {
            !harness.settingsVm.uiState.value.settings.autoSyncCatalogEnabled &&
                wm.getWorkInfosForUniqueWork(CatalogSyncScheduler.UNIQUE_WORK_NAME).get()
                    .none { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
        }
        composeRule.onNodeWithTag("switch_auto_sync_catalog").performClick()
        composeRule.waitUntil(15_000L) {
            harness.settingsVm.uiState.value.settings.autoSyncCatalogEnabled &&
                wm.getWorkInfosForUniqueWork(CatalogSyncScheduler.UNIQUE_WORK_NAME).get()
                    .any { it.state == WorkInfo.State.ENQUEUED }
        }

        // Verify Clear Cache drops cached WebP bytes to 0 B
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("btn_clear_cache"))
        composeRule.onNodeWithTag("btn_clear_cache").performClick()
        composeRule.onNodeWithTag("settings_cache_size").assertTextContains("0 B", substring = true)

        // Open Manual Camera dialog, fill fields, and save
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("btn_open_manual_camera_dialog"))
        composeRule.onNodeWithTag("btn_open_manual_camera_dialog").performClick()
        composeRule.onNodeWithTag("dialog_manual_camera").assertIsDisplayed()
        composeRule.onNodeWithTag("manual_cam_name").performTextInput("Simpang Tugu Live")
        composeRule.onNodeWithTag("manual_cam_city").performTextInput("Yogyakarta")
        composeRule.onNodeWithTag("manual_cam_url").performTextInput("https://example.com/tugu.m3u8")
        composeRule.onNodeWithTag("btn_save_manual_camera").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("dialog_manual_camera").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(AppThemeMode.DARK, harness.settingsVm.uiState.value.settings.themeMode)

        // 2. Navigate to Beranda -> tap Saved Commute -> auto opens MapRouteScreen with corridor list -> back & delete
        composeRule.onNodeWithTag("nav_tab_home").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("home_saved_route_commute-1").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_saved_route_commute-1").performClick()

        composeRule.onNodeWithTag("map_route_screen").assertIsDisplayed()
        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("corridor_item_1_jogja-17").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("map_route_btn_back").performClick()

        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_delete_home_saved_route_commute-1").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("home_saved_route_commute-1").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun startRoutingMockServer(): MockWebServer {
        val osrmJson = """
            {
              "code": "Ok",
              "routes": [{
                "distance": 1240.0,
                "duration": 180.0,
                "geometry": {
                  "type": "LineString",
                  "coordinates": [
                    [110.362061, -7.801283],
                    [110.364752, -7.801076],
                    [110.369172, -7.801683],
                    [110.373073, -7.801544]
                  ]
                }
              }]
            }
        """.trimIndent()
        return MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    MockResponse().setResponseCode(200).setBody(osrmJson)
            }
            start()
            servers.add(this)
        }
    }

    private fun createHarness(server: MockWebServer): Harness {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
        val seedJson = context.assets.open("catalog_seed.json").bufferedReader().use { it.readText() }
        val db = Room.inMemoryDatabaseBuilder(context, PantauDatabase::class.java).build().also { databases.add(it) }
        runBlocking {
            db.savedRouteDao().upsert(
                SavedRouteEntity(
                    id = "commute-1",
                    title = "Simpang PKU → Simpang Permata",
                    originLat = -7.801283,
                    originLon = 110.362061,
                    destLat = -7.801544,
                    destLon = 110.373073,
                    corridorRadiusMeters = 200,
                    createdAt = 1_700_000_000_000L
                )
            )
        }
        val okHttp = OkHttpClient()
        val healthChecker = CameraHealthChecker(okHttp, dispatchers, logger)
        val repo = CatalogSyncRepository(db.cameraDao(), CameraCatalogParser(logger), healthChecker, okHttp, { seedJson }, dispatchers, logger)
        val cacheDir = File(context.cacheDir, "settings_ui_test").also { it.mkdirs(); cacheDirs.add(it) }
        val diskCache = ThumbnailDiskCache(cacheDir, logger)
        diskCache.putBytes("seed-thumb", ByteArray(4096) { 2 })
        val powerGuard = DevicePowerGuard(logger)
        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(camera: Camera, targetFile: File): AppResult<ThumbnailExtractionOutcome> =
                    AppResult.Failure(AppError.Network("Offline test"))
            },
            powerGuard = powerGuard,
            dispatcherProvider = dispatchers,
            logger = logger
        ).also { harvesters.add(it) }

        val scheduler = WorkManagerCatalogSyncScheduler(context, logger)
        val settingsRepo = InMemoryAppSettingsRepository()
        val coordinator = SettingsRuntimeCoordinator(settingsRepo, powerGuard, diskCache, harvester, dispatchers, scheduler).also {
            it.start()
            coordinators.add(it)
        }
        val baseUrl = server.url("/").toString().trimEnd('/')
        val routingRepo = OsmRoutingRepository(okHttp, db.savedRouteDao(), dispatchers, logger, baseUrl, baseUrl)
        val locationProvider = LocationRegionProvider(
            coordinateFetcher = object : DeviceCoordinateFetcher {
                override fun hasLocationPermission(): Boolean = false
                override suspend fun fetchBalancedLocation(): CoordinateFix? = null
            },
            manualCityPreferences = object : ManualCityPreferences {
                private val flow = MutableStateFlow<String?>(null)
                override val manualCityFlow: Flow<String?> = flow
                override suspend fun saveManualCity(city: String?) { flow.value = city }
            },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val snapshotRepo = RoomMediaStoreSnapshotRepository(
            db.snapshotRecordDao(),
            object : MediaImageStorage {
                override suspend fun saveJpeg(displayName: String, relativeDirectory: String, writer: (OutputStream) -> Boolean) =
                    AppResult.Success("content://media/external/images/media/1")
                override suspend fun deleteUri(contentUri: String) = AppResult.Success(Unit)
            },
            dispatchers,
            logger
        )
        val playerState = MutableStateFlow(PlayerEngineState())
        val playerController = object : ActivePlayerController {
            override val state = playerState
            override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
                playerState.value = PlayerEngineState(activeCamera = camera, playlist = playlist, isSessionActive = true)
            }
            override fun switchCamera(camera: Camera) = Unit
            override fun selectQuality(tier: QualityTier) = Unit
            override fun togglePlayPause() = Unit
            override fun toggleMute() = Unit
            override fun retry() = Unit
            override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) = Unit
            override fun closeSession() { playerState.value = PlayerEngineState() }
        }
        val store = ViewModelStore().also { stores.add(it) }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
                modelClass.isAssignableFrom(DashboardViewModel::class.java) -> DashboardViewModel(
                    repo, harvester, powerGuard, locationProvider, dispatchers, logger, routingRepository = routingRepo
                ) as T
                modelClass.isAssignableFrom(PlayerViewModel::class.java) -> PlayerViewModel(
                    playerController, repo, { AppResult.Failure(AppError.Validation("Offline")) },
                    harvester.playerSuspended, dispatchers, logger, defaultQualityProvider = { coordinator.currentDefaultQualityTier() }
                ) as T
                modelClass.isAssignableFrom(SnapshotsViewModel::class.java) -> SnapshotsViewModel(snapshotRepo, dispatchers, logger) as T
                modelClass.isAssignableFrom(MapRouteViewModel::class.java) -> MapRouteViewModel(
                    repo, routingRepo, locationProvider, dispatchers, logger, settingsRepo.settings
                ) as T
                modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                    settingsRepo, repo, healthChecker, diskCache, harvester, dispatchers, logger, scheduler
                ) as T
                else -> throw IllegalArgumentException("Unknown VM")
            }
        }
        val provider = ViewModelProvider(store, factory)
        return Harness(
            dashboardVm = provider[DashboardViewModel::class.java],
            playerVm = provider[PlayerViewModel::class.java],
            snapshotsVm = provider[SnapshotsViewModel::class.java],
            mapRouteVm = provider[MapRouteViewModel::class.java],
            settingsVm = provider[SettingsViewModel::class.java],
            surfaceHost = object : PlayerSurfaceHost {
                override fun bindView(playerView: PlayerView) = Unit
                override fun unbindView(playerView: PlayerView) = Unit
            }
        )
    }

    private data class Harness(
        val dashboardVm: DashboardViewModel,
        val playerVm: PlayerViewModel,
        val snapshotsVm: SnapshotsViewModel,
        val mapRouteVm: MapRouteViewModel,
        val settingsVm: SettingsViewModel,
        val surfaceHost: PlayerSurfaceHost
    )
}
