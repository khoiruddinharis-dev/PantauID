package com.pantau.cctv.feature.maproute

import android.content.Context
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertTrue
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
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.feature.player.PlayerViewModel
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
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapRouteAndNearbyUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val stores = mutableListOf<ViewModelStore>()
    private val harvesters = mutableListOf<StaggeredSequentialHarvester>()
    private val databases = mutableListOf<PantauDatabase>()
    private val cacheDirs = mutableListOf<File>()
    private val servers = mutableListOf<MockWebServer>()

    @After
    fun tearDown() {
        stores.forEach { it.clear() }
        harvesters.forEach { it.shutdown() }
        android.os.SystemClock.sleep(150L)
        databases.forEach { it.close() }
        cacheDirs.forEach { it.deleteRecursively() }
        servers.forEach { runCatching { it.shutdown() } }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun nearbyManualFallbackAndCorridorRouteOpenOrderedPlaylistInPlayer() {
        val server = createRoutingMockServer()
        val harness = createHarness(server)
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

        composeRule.waitUntil(8_000L) {
            harness.dashboardVm.uiState.value.allCamerasCount >= 1400 &&
                harness.dashboardVm.uiState.value.regions.isNotEmpty() &&
                composeRule.onAllNodesWithTag("chip_nearby_hook").fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Activate "Sekitar Saya" with manual city fallback
        composeRule.onNodeWithTag("chip_nearby_hook").performClick()
        composeRule.onNodeWithTag("dialog_nearby_chooser").assertIsDisplayed()
        composeRule.onNodeWithTag("nearby_region_list")
            .performScrollToNode(hasTestTag("nearby_manual_city_yogyakarta"))
        composeRule.onNodeWithTag("nearby_manual_city_yogyakarta").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Sekitar Saya (Yogyakarta)", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("chip_nearby_hook").assertTextContains("Yogyakarta", substring = true)
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("camera_card_jogja-17"))
        composeRule.onNodeWithTag("distance_badge_jogja-17", useUnmergedTree = true)
            .assertIsDisplayed()

        // Verify Daftar tab also displays nearby distance badges
        composeRule.onNodeWithTag("nav_tab_list").performClick()
        composeRule.onNodeWithTag("directory_list_screen").assertIsDisplayed()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("m", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("nav_tab_monitor").performClick()

        // 2. Open Peta & Koridor Rute screen and run preset Yogyakarta corridor
        composeRule.onNodeWithTag("shortcut_route_map").performClick()
        composeRule.onNodeWithTag("map_route_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("map_route_twopane").assertIsDisplayed()

        composeRule.onNodeWithTag("preset-jogja").performClick()
        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("corridor_item_1_jogja-17").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("corridor_list_header").assertTextContains("CCTV Sepanjang Rute", substring = true)
        val matcher14 = corridorMatcherFor("jogja-14")
        val matcher6 = corridorMatcherFor("jogja-6")
        val matcher16 = corridorMatcherFor("jogja-16")
        composeRule.onNodeWithTag("map_route_panel").performScrollToNode(matcher14)
        composeRule.onNode(matcher14).assertIsDisplayed()
        val order14 = extractOrderIndex(matcher14)
        composeRule.onNodeWithTag("map_route_panel").performScrollToNode(matcher6)
        composeRule.onNode(matcher6).assertIsDisplayed()
        val order6 = extractOrderIndex(matcher6)
        composeRule.onNodeWithTag("map_route_panel").performScrollToNode(matcher16)
        composeRule.onNode(matcher16).assertIsDisplayed()
        val order16 = extractOrderIndex(matcher16)
        assertTrue(
            "Expected chronological route order jogja-17(1) < jogja-14($order14) < jogja-6($order6) < jogja-16($order16)",
            1 < order14 && order14 < order6 && order6 < order16
        )

        // Save route to SavedRouteDao
        composeRule.onNodeWithTag("map_route_panel").performScrollToNode(hasTestTag("btn_save_route"))
        composeRule.onNodeWithTag("btn_save_route").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("map_route_status_banner").fetchSemanticsNodes().isNotEmpty()
        }

        // Open first corridor CCTV -> launches PlayerScreen with ordered corridor playlist
        composeRule.onNodeWithTag("map_route_panel").performScrollToNode(hasTestTag("corridor_item_1_jogja-17"))
        composeRule.onNodeWithTag("corridor_item_1_jogja-17").performClick()
        composeRule.onNodeWithTag("player_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("player_playlist_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("player_playlist_list").performScrollToNode(hasTestTag("playlist_item_jogja-14"))
        composeRule.onNodeWithTag("playlist_item_jogja-14").assertIsDisplayed()
        composeRule.onNodeWithTag("player_playlist_list").performScrollToNode(hasTestTag("playlist_item_jogja-6"))
        composeRule.onNodeWithTag("playlist_item_jogja-6").assertIsDisplayed()
        composeRule.onNodeWithTag("player_playlist_list").performScrollToNode(hasTestTag("playlist_item_jogja-16"))
        composeRule.onNodeWithTag("playlist_item_jogja-16").assertIsDisplayed()
    }

    private fun corridorMatcherFor(cameraId: String): SemanticsMatcher = SemanticsMatcher(
        "corridor item ending with _$cameraId"
    ) { node ->
        val tag = node.config.getOrNull(SemanticsProperties.TestTag) ?: return@SemanticsMatcher false
        tag.startsWith("corridor_item_") && tag.endsWith("_$cameraId")
    }

    private fun extractOrderIndex(matcher: SemanticsMatcher): Int {
        val tag = composeRule.onNode(matcher).fetchSemanticsNode().config.getOrNull(SemanticsProperties.TestTag)
            .orEmpty()
        return tag.removePrefix("corridor_item_").substringBefore('_').toInt()
    }

    private fun createRoutingMockServer(): MockWebServer {
        val osrmRouteJson = """
            {
              "code": "Ok",
              "routes": [
                {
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
                }
              ]
            }
        """.trimIndent()
        return MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return if (path.startsWith("/route/v1/")) {
                        MockResponse().setResponseCode(200).setBody(osrmRouteJson)
                    } else {
                        MockResponse().setResponseCode(200).setBody("[]")
                    }
                }
            }
            start()
            servers.add(this)
        }
    }

    private fun createHarness(server: MockWebServer): TestHarness {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
        val seedJson = context.assets.open("catalog_seed.json").bufferedReader().use { it.readText() }
        val db = Room.inMemoryDatabaseBuilder(context, PantauDatabase::class.java).build().also { databases.add(it) }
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
        val cacheDir = File(context.cacheDir, "map_route_ui_test").also {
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

        val playerState = MutableStateFlow(PlayerEngineState())
        val controller = object : ActivePlayerController {
            override val state = playerState
            override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
                harvester.suspendForPlayer()
                playerState.value = PlayerEngineState(activeCamera = camera, playlist = playlist, isSessionActive = true)
            }
            override fun switchCamera(camera: Camera) {
                playerState.value = playerState.value.copy(activeCamera = camera, isSessionActive = true)
            }
            override fun selectQuality(tier: QualityTier) = Unit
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
                    AppResult.Success("content://media/external/images/media/1")
                override suspend fun deleteUri(contentUri: String) = AppResult.Success(Unit)
            },
            dispatcherProvider = dispatchers,
            logger = logger
        )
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
        val baseUrl = server.url("/").toString().trimEnd('/')
        val routingRepo = OsmRoutingRepository(okHttp, db.savedRouteDao(), dispatchers, logger, baseUrl, baseUrl)

        val store = ViewModelStore().also { stores.add(it) }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
                modelClass.isAssignableFrom(DashboardViewModel::class.java) -> DashboardViewModel(
                    repo, harvester, powerGuard, locationProvider, dispatchers, logger
                ) as T
                modelClass.isAssignableFrom(PlayerViewModel::class.java) -> PlayerViewModel(
                    controller, repo, { AppResult.Failure(AppError.Validation("Offline")) }, harvester.playerSuspended, dispatchers, logger
                ) as T
                modelClass.isAssignableFrom(SnapshotsViewModel::class.java) -> SnapshotsViewModel(
                    snapshotRepo, dispatchers, logger
                ) as T
                modelClass.isAssignableFrom(MapRouteViewModel::class.java) -> MapRouteViewModel(
                    repo, routingRepo, locationProvider, dispatchers, logger
                ) as T
                modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                    InMemoryAppSettingsRepository(), repo, healthChecker, diskCache, harvester, dispatchers, logger
                ) as T
                else -> throw IllegalArgumentException("Unknown VM")
            }
        }
        val provider = ViewModelProvider(store, factory)
        return TestHarness(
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

    private data class TestHarness(
        val dashboardVm: DashboardViewModel,
        val playerVm: PlayerViewModel,
        val snapshotsVm: SnapshotsViewModel,
        val mapRouteVm: MapRouteViewModel,
        val settingsVm: SettingsViewModel,
        val surfaceHost: PlayerSurfaceHost
    )
}
