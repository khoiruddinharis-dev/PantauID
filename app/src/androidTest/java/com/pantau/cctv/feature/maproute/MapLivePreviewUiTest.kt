package com.pantau.cctv.feature.maproute

import android.content.Context
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.engine.player.SingleActivePlayerController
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
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapLivePreviewUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val stores = mutableListOf<ViewModelStore>()
    private val harvesters = mutableListOf<StaggeredSequentialHarvester>()
    private val databases = mutableListOf<PantauDatabase>()
    private val cacheDirs = mutableListOf<File>()
    private val controllers = mutableListOf<SingleActivePlayerController>()
    private val servers = mutableListOf<MockWebServer>()

    @After
    fun tearDown() {
        controllers.forEach { it.closeSession() }
        stores.forEach { it.clear() }
        harvesters.forEach { it.shutdown() }
        android.os.SystemClock.sleep(150L)
        databases.forEach { it.close() }
        cacheDirs.forEach { it.deleteRecursively() }
        servers.forEach { runCatching { it.shutdown() } }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun mapPinPreviewForTollAndStreetPlaysInSingleExoPlayerDismissesCleanlyAndOpensFullPlayer() {
        val h = createHarness()
        val expandedSize = WindowSizeClass.calculateFromSize(DpSize(1137.dp, 711.dp))

        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = expandedSize,
                    viewModel = h.dashVm,
                    playerViewModel = h.playerVm,
                    snapshotsViewModel = h.snapshotsVm,
                    mapRouteViewModel = h.mapVm,
                    settingsViewModel = h.settingsVm,
                    surfaceHost = h.surfaceHost
                )
            }
        }

        composeRule.waitUntil(8_000L) {
            h.dashVm.uiState.value.allCamerasCount >= 1400 &&
                composeRule.onAllNodesWithTag("chip_city_jakarta").fetchSemanticsNodes().isNotEmpty()
        }

        // Select Jakarta on monitor, then open MapRouteScreen -> origin adapts away from Jogja
        composeRule.onNodeWithTag("chip_city_jakarta").performClick()
        composeRule.onNodeWithTag("shortcut_route_map").performClick()
        composeRule.onNodeWithTag("map_route_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("map_route_twopane").assertIsDisplayed()
        composeRule.onNodeWithTag("maplibre_route_view").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_category_toll").assertIsDisplayed()
        composeRule.onNodeWithText("Jalan Tol Jawa", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Pusat Jakarta", substring = true).assertIsDisplayed()

        // 1. Open inline live preview for a Java Toll camera (orange dot) -> single ExoPlayer starts muted
        val tollCam = h.mapVm.uiState.value.allCameras.first {
            it.category == CameraCategory.TOLL &&
                it.protocol == StreamProtocol.HLS &&
                !it.tollRoadName.isNullOrBlank()
        }
        composeRule.runOnUiThread {
            h.mapVm.onEvent(MapRouteEvent.SelectMapPin(MapCameraTapResolution(tollCam, listOf(tollCam))))
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("map_camera_preview_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("map_preview_camera_name").assertIsDisplayed()
        composeRule.onNodeWithTag("map_preview_meta").assertIsDisplayed()
        composeRule.onNodeWithTag("map_preview_btn_mute").assertIsDisplayed()
        composeRule.onNodeWithTag("map_preview_stack_bar").assertDoesNotExist()
        assertTrue(h.playerController.state.value.isSessionActive)
        assertTrue(h.playerController.state.value.isInlinePreview)
        assertTrue(h.playerController.state.value.isMuted)
        assertTrue(h.playerController.currentActiveInstanceCount() <= 1)

        // 2. Tap Tutup (X) -> preview closes and ExoPlayer releases deterministically
        composeRule.onNodeWithTag("map_preview_btn_close").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("map_camera_preview_card").fetchSemanticsNodes().isEmpty() &&
                h.playerController.currentActiveInstanceCount() == 0
        }
        assertFalse(h.playerController.state.value.isSessionActive)

        // 3. Re-open preview for a stacked Street pair (blue-slate pin) -> counter appears; tap Buka Pemutar Penuh
        val streetCams = h.mapVm.uiState.value.allCameras.filter {
            it.category == CameraCategory.STREET && it.protocol == StreamProtocol.HLS
        }.take(2)
        val firstStreet = streetCams[0]
        val secondStreet = streetCams[1]
        composeRule.runOnUiThread {
            h.mapVm.onEvent(
                MapRouteEvent.SelectMapPin(MapCameraTapResolution(firstStreet, listOf(firstStreet, secondStreet)))
            )
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("map_preview_stack_bar").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("map_preview_btn_next").performClick()
        composeRule.waitUntil(3_000L) {
            h.mapVm.uiState.value.previewState?.activeCamera?.id == secondStreet.id
        }
        assertEquals(1, h.playerController.currentActiveInstanceCount())

        composeRule.onNodeWithTag("map_preview_btn_fullscreen").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("player_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("player_screen").assertIsDisplayed()
        assertEquals(1, h.playerController.currentActiveInstanceCount())
        assertEquals(secondStreet.id, h.playerVm.uiState.value.activeCamera?.id)
        assertTrue(h.playerVm.uiState.value.playlist.isNotEmpty())
    }

    private fun createHarness(): TestHarness {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
        val server = MockWebServer().apply {
            enqueue(MockResponse().setResponseCode(200).setBody("#EXTM3U"))
            start()
            servers.add(this)
        }
        val seedJson = context.assets.open("catalog_seed.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val db = Room.inMemoryDatabaseBuilder(context, PantauDatabase::class.java).build().also { databases.add(it) }
        val okHttp = OkHttpClient()
        val healthChecker = CameraHealthChecker(okHttp, dispatchers, logger)
        val repo = CatalogSyncRepository(db.cameraDao(), CameraCatalogParser(logger), healthChecker, okHttp, { seedJson }, dispatchers, logger)
        val cacheDir = File(context.cacheDir, "map_preview_ui_${System.nanoTime()}").apply {
            mkdirs()
            cacheDirs.add(this)
        }
        val powerGuard = DevicePowerGuard(logger)
        val diskCache = ThumbnailDiskCache(cacheDir, logger)
        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(camera: Camera, targetFile: File): AppResult<ThumbnailExtractionOutcome> =
                    AppResult.Failure(AppError.Network("Stub"))
            },
            powerGuard = powerGuard,
            dispatcherProvider = dispatchers,
            logger = logger
        ).also { harvesters.add(it) }

        val controller = SingleActivePlayerController(context, okHttp, harvester, dispatchers, logger).also { controllers.add(it) }
        val surfaceHost = object : PlayerSurfaceHost {
            override val stillFrame: StateFlow<androidx.compose.ui.graphics.ImageBitmap?> get() = controller.stillImageFrame
            override fun bindView(playerView: PlayerView) = controller.bindPlayerView(playerView)
            override fun unbindView(playerView: PlayerView) = controller.unbindPlayerView(playerView)
        }
        val snapshotRepo = RoomMediaStoreSnapshotRepository(
            db.snapshotRecordDao(),
            object : MediaImageStorage {
                override suspend fun saveJpeg(displayName: String, relativeDirectory: String, writer: (OutputStream) -> Boolean) =
                    AppResult.Success("content://media/1")
                override suspend fun deleteUri(contentUri: String) = AppResult.Success(Unit)
            },
            dispatchers,
            logger
        )
        val locationProvider = LocationRegionProvider(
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
                modelClass.isAssignableFrom(DashboardViewModel::class.java) ->
                    DashboardViewModel(repo, harvester, powerGuard, locationProvider, dispatchers, logger) as T
                modelClass.isAssignableFrom(PlayerViewModel::class.java) ->
                    PlayerViewModel(controller, repo, ActiveFrameSnapshotCapturer { AppResult.Failure(AppError.Validation("x")) }, harvester.playerSuspended, dispatchers, logger) as T
                modelClass.isAssignableFrom(SnapshotsViewModel::class.java) ->
                    SnapshotsViewModel(snapshotRepo, dispatchers, logger) as T
                modelClass.isAssignableFrom(MapRouteViewModel::class.java) ->
                    MapRouteViewModel(repo, routingRepo, locationProvider, dispatchers, logger, null, controller) as T
                modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                    SettingsViewModel(InMemoryAppSettingsRepository(), repo, healthChecker, diskCache, harvester, dispatchers, logger) as T
                else -> error("Unknown VM")
            }
        }
        val p = ViewModelProvider(store, factory)
        val baseUrl = server.url("/").toString()
        check(baseUrl.isNotEmpty())
        return TestHarness(
            dashVm = p[DashboardViewModel::class.java],
            playerVm = p[PlayerViewModel::class.java],
            snapshotsVm = p[SnapshotsViewModel::class.java],
            mapVm = p[MapRouteViewModel::class.java],
            settingsVm = p[SettingsViewModel::class.java],
            surfaceHost = surfaceHost,
            playerController = controller
        )
    }

    private data class TestHarness(
        val dashVm: DashboardViewModel,
        val playerVm: PlayerViewModel,
        val snapshotsVm: SnapshotsViewModel,
        val mapVm: MapRouteViewModel,
        val settingsVm: SettingsViewModel,
        val surfaceHost: PlayerSurfaceHost,
        val playerController: SingleActivePlayerController
    )
}
