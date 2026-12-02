package com.pantau.cctv.feature.player

import android.content.Context
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.media3.ui.PlayerView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DefaultDispatcherProvider
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.core.location.CoordinateFix
import com.pantau.cctv.core.location.DeviceCoordinateFetcher
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.core.location.ManualCityPreferences
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.data.local.PantauDatabase
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.data.repository.CatalogSyncRepository
import com.pantau.cctv.data.repository.InMemoryAppSettingsRepository
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.HlsQualityTrackManager
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.player.VideoTrackInfo
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.feature.maproute.GeocodingPlace
import com.pantau.cctv.feature.maproute.MapRouteViewModel
import com.pantau.cctv.feature.maproute.RoutingRepository
import com.pantau.cctv.feature.settings.SettingsViewModel
import com.pantau.cctv.feature.snapshots.ActiveFrameSnapshotCapturer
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
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerAndSnapshotsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val stores = mutableListOf<ViewModelStore>()
    private val harvesters = mutableListOf<StaggeredSequentialHarvester>()
    private val databases = mutableListOf<PantauDatabase>()
    private val cacheDirs = mutableListOf<File>()

    @After
    fun tearDown() {
        stores.forEach { it.clear() }
        harvesters.forEach { it.shutdown() }
        android.os.SystemClock.sleep(150L)
        databases.forEach { it.close() }
        cacheDirs.forEach { it.deleteRecursively() }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun landscapeTwoPaneSuspendsHarvesterAndSwitchesOtherCamerasCleanly() {
        val harness = createHarness("twopane")
        val expandedSize = WindowSizeClass.calculateFromSize(DpSize(1137.dp, 711.dp))

        composeRule.setContent {
            PantauTheme {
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

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("chip_city_yogyakarta").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("chip_city_yogyakarta").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("camera_card_jogja-844").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("camera_card_jogja-1").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("camera_card_jogja-1"))
        composeRule.onNodeWithTag("camera_card_jogja-1").performClick()

        composeRule.onNodeWithTag("player_layout_twopane").assertIsDisplayed()
        composeRule.onNodeWithTag("player_playlist_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("player_harvester_badge").assertTextContains("Harvester dijeda", substring = true)
        assertTrue(harness.harvester.playerSuspended.value)

        // Tap second Yogyakarta camera in "CCTV Lainnya" panel -> switches active stream cleanly
        composeRule.onNodeWithTag("player_playlist_list")
            .performScrollToNode(hasTestTag("playlist_item_jogja-2"))
        composeRule.onNodeWithTag("playlist_item_jogja-2").performClick()
        composeRule.onNodeWithTag("player_detail_name").assertTextContains("Jlagran", substring = true)

        // Back closes player & resumes thumbnail harvester
        composeRule.onNodeWithTag("player_btn_back").performClick()
        composeRule.onNodeWithTag("monitor_grid").assertIsDisplayed()
        assertFalse(harness.harvester.playerSuspended.value)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun portraitStackedLayoutRendersAbovePlaylistAndCapturesSnapshotToTab() {
        val harness = createHarness("stacked")
        val portraitSize = WindowSizeClass.calculateFromSize(DpSize(711.dp, 1137.dp))

        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = portraitSize,
                    viewModel = harness.dashboardVm,
                    playerViewModel = harness.playerVm,
                    snapshotsViewModel = harness.snapshotsVm,
                    mapRouteViewModel = harness.mapRouteVm,
                    settingsViewModel = harness.settingsVm,
                    surfaceHost = harness.surfaceHost
                )
            }
        }

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("chip_city_jakarta").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("chip_city_jakarta").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("camera_card_tol-6-tol-dalam-kota-k-23-150").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("camera_card_qa-mux-bbb").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("camera_card_qa-mux-bbb"))
        composeRule.onNodeWithTag("camera_card_qa-mux-bbb").performClick()

        composeRule.onNodeWithTag("player_layout_stacked").assertIsDisplayed()
        composeRule.onNodeWithTag("player_playlist_panel").assertIsDisplayed()

        // Capture snapshot -> saved into SnapshotRecordDao -> close -> inspect Jepretan tab
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_btn_snapshot").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("player_status_banner").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("player_btn_back").performClick()

        composeRule.onNodeWithTag("nav_tab_snapshots").performClick()
        composeRule.onNodeWithTag("snapshots_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("snapshots_count_label").assertTextContains("1 tangkapan", substring = true)
    }

    private data class UiHarness(
        val dashboardVm: DashboardViewModel,
        val playerVm: PlayerViewModel,
        val snapshotsVm: SnapshotsViewModel,
        val mapRouteVm: MapRouteViewModel,
        val settingsVm: SettingsViewModel,
        val surfaceHost: PlayerSurfaceHost,
        val harvester: StaggeredSequentialHarvester
    )

    private fun createHarness(suffix: String): UiHarness {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
        val seedJson = context.assets.open("catalog_seed.json").bufferedReader().use { it.readText() }
        val db = Room.inMemoryDatabaseBuilder(context, PantauDatabase::class.java).build().also {
            databases.add(it)
        }
        val okHttp = OkHttpClient()
        val healthChecker = CameraHealthChecker(okHttp, dispatchers, logger)
        val repo = CatalogSyncRepository(
            cameraDao = db.cameraDao(),
            catalogParser = CameraCatalogParser(logger),
            healthChecker = healthChecker,
            okHttpClient = okHttp,
            seedJsonProvider = { seedJson },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val cacheDir = File(context.cacheDir, "player_ui_test_$suffix").also {
            it.mkdirs()
            cacheDirs.add(it)
        }
        val powerGuard = DevicePowerGuard(logger)
        val diskCache = ThumbnailDiskCache(cacheDir, logger)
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

        val fakeTracks = listOf(
            VideoTrackInfo(0, 0, 1280, 720, 2_400_000, "video/avc", isSupported = true, isSelected = false),
            VideoTrackInfo(0, 1, 1920, 1080, 5_000_000, "video/avc", isSupported = true, isSelected = true)
        )
        val playerState = MutableStateFlow(PlayerEngineState())
        val controller = object : ActivePlayerController {
            override val state = playerState
            override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
                harvester.suspendForPlayer()
                playerState.value = PlayerEngineState(
                    activeCamera = camera,
                    playlist = playlist,
                    isSessionActive = true,
                    isPlaying = false,
                    qualitySnapshot = HlsQualityTrackManager.buildSelectionPlan(fakeTracks, QualityTier.AUTO).snapshot
                )
            }
            override fun switchCamera(camera: Camera) {
                playerState.update { it.copy(activeCamera = camera, isSessionActive = true) }
            }
            override fun selectQuality(tier: QualityTier) {
                playerState.update {
                    it.copy(qualitySnapshot = HlsQualityTrackManager.buildSelectionPlan(fakeTracks, tier).snapshot)
                }
            }
            override fun togglePlayPause() = Unit
            override fun toggleMute() = Unit
            override fun retry() = Unit
            override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) = Unit
            override fun closeSession() {
                playerState.value = PlayerEngineState()
                harvester.resumeAfterPlayer()
            }
        }
        val snapshotRepo = RoomMediaStoreSnapshotRepository(
            snapshotRecordDao = db.snapshotRecordDao(),
            imageStorage = object : MediaImageStorage {
                override suspend fun saveJpeg(displayName: String, relativeDirectory: String, writer: (OutputStream) -> Boolean) =
                    AppResult.Success("content://media/external/images/media/999")
                override suspend fun deleteUri(contentUri: String) = AppResult.Success(Unit)
            },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val capturer = ActiveFrameSnapshotCapturer { cam ->
            snapshotRepo.saveCapturedImage(cam, System.currentTimeMillis()) { out ->
                out.write(byteArrayOf(-1, -40, 0, 1))
                true
            }
        }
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
        val routingRepo = object : RoutingRepository {
            override suspend fun searchPlaces(query: String) = AppResult.Success(emptyList<GeocodingPlace>())
            override suspend fun fetchDrivingRoute(origin: GeoPoint, destination: GeoPoint, originLabel: String, destinationLabel: String) =
                AppResult.Failure(AppError.Validation("Offline"))
            override fun observeSavedRoutes(): Flow<List<SavedRoute>> = MutableStateFlow(emptyList())
            override suspend fun saveRoute(title: String, origin: GeoPoint, destination: GeoPoint, corridorRadiusMeters: Int) =
                AppResult.Failure(AppError.Validation("Offline"))
            override suspend fun deleteSavedRoute(id: String) = AppResult.Success(Unit)
        }

        val store = ViewModelStore().also { stores.add(it) }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
                modelClass.isAssignableFrom(DashboardViewModel::class.java) -> DashboardViewModel(
                    cameraRepository = repo,
                    harvester = harvester,
                    powerGuard = powerGuard,
                    locationRegionProvider = locationProvider,
                    dispatcherProvider = dispatchers,
                    logger = logger
                ) as T
                modelClass.isAssignableFrom(PlayerViewModel::class.java) -> PlayerViewModel(
                    playerController = controller,
                    cameraRepository = repo,
                    snapshotCapturer = capturer,
                    harvesterSuspendedFlow = harvester.playerSuspended,
                    dispatcherProvider = dispatchers,
                    logger = logger
                ) as T
                modelClass.isAssignableFrom(SnapshotsViewModel::class.java) -> SnapshotsViewModel(
                    snapshotRepository = snapshotRepo,
                    dispatcherProvider = dispatchers,
                    logger = logger
                ) as T
                modelClass.isAssignableFrom(MapRouteViewModel::class.java) -> MapRouteViewModel(
                    cameraRepository = repo,
                    routingRepository = routingRepo,
                    locationRegionProvider = locationProvider,
                    dispatcherProvider = dispatchers,
                    logger = logger
                ) as T
                modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                    settingsRepository = InMemoryAppSettingsRepository(),
                    cameraRepository = repo,
                    healthChecker = healthChecker,
                    thumbnailDiskCache = diskCache,
                    thumbnailHarvester = harvester,
                    dispatcherProvider = dispatchers,
                    logger = logger
                ) as T
                else -> throw IllegalArgumentException("Unknown VM")
            }
        }
        val provider = ViewModelProvider(store, factory)
        return UiHarness(
            dashboardVm = provider[DashboardViewModel::class.java],
            playerVm = provider[PlayerViewModel::class.java],
            snapshotsVm = provider[SnapshotsViewModel::class.java],
            mapRouteVm = provider[MapRouteViewModel::class.java],
            settingsVm = provider[SettingsViewModel::class.java],
            surfaceHost = object : PlayerSurfaceHost {
                override fun bindView(playerView: PlayerView) = Unit
                override fun unbindView(playerView: PlayerView) = Unit
            },
            harvester = harvester
        )
    }
}
