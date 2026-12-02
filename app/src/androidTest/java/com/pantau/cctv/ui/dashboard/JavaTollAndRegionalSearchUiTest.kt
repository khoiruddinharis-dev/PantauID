package com.pantau.cctv.ui.dashboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.player.SingleActivePlayerController
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.feature.maproute.GeocodingPlace
import com.pantau.cctv.feature.maproute.MapRouteViewModel
import com.pantau.cctv.feature.maproute.RoutingRepository
import com.pantau.cctv.feature.player.PlayerEvent
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.feature.settings.SettingsViewModel
import com.pantau.cctv.feature.snapshots.ActiveFrameSnapshotCapturer
import com.pantau.cctv.feature.snapshots.MediaImageStorage
import com.pantau.cctv.feature.snapshots.RoomMediaStoreSnapshotRepository
import com.pantau.cctv.feature.snapshots.SnapshotsViewModel
import com.pantau.cctv.ui.shell.PantauApp
import com.pantau.cctv.ui.theme.PantauTheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JavaTollAndRegionalSearchUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: PantauDatabase
    private lateinit var harvester: StaggeredSequentialHarvester
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var cacheDir: File
    private lateinit var seedCameras: List<Camera>
    private var realPlayerController: SingleActivePlayerController? = null
    private var snapshotServer: MockWebServer? = null

    @After
    fun tearDown() {
        realPlayerController?.closeSession()
        snapshotServer?.shutdown()
        if (::viewModelStore.isInitialized) viewModelStore.clear()
        if (::harvester.isInitialized) harvester.shutdown()
        android.os.SystemClock.sleep(150L)
        if (::database.isInitialized) database.close()
        if (::cacheDir.isInitialized) cacheDir.deleteRecursively()
    }

    @Test
    fun searchBogorSelectJavaTollCorridorOpenPlayerAndVerifySmartEmptyState() {
        val (dashVm, playerVm, _) = setupUiHarness(useRealSnapshotPlayer = false)

        // 1. Search "bogor" -> verifies Kota Bogor appears live
        val firstBogorCityCam = seedCameras
            .filter { it.city == "Kota Bogor" }
            .sortedWith(compareBy<Camera> { it.city }.thenBy { it.name })
            .first()
        composeRule.onNodeWithTag("search_camera_input").performTextInput("bogor")
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            val state = dashVm.uiState.value
            state.cameras.isNotEmpty() &&
                state.cameras.size < seedCameras.size &&
                state.cameras.any { it.id == firstBogorCityCam.id }
        }
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("camera_card_${firstBogorCityCam.id}"))
        composeRule.onNodeWithTag("camera_card_${firstBogorCityCam.id}").assertIsDisplayed()

        // 2. Smart empty state when region has no open camera
        composeRule.onNodeWithTag("monitor_grid").performScrollToIndex(0)
        composeRule.onNodeWithTag("search_camera_input").performTextReplacement("atlantiskota99")
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            dashVm.uiState.value.cameras.isEmpty() &&
                dashVm.uiState.value.searchQuery == "atlantiskota99"
        }
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("empty_camera_filter_card"))
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("btn_empty_reset_filter"))
        composeRule.onNodeWithTag("btn_empty_sync_catalog").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_empty_add_manual").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_empty_reset_filter").performClick()

        // 3. Dedicated "Jalan Tol Jawa" mode -> select Tol Jakarta-Cikampek -> check KM badge -> open Player
        composeRule.onNodeWithTag("monitor_grid").performScrollToIndex(0)
        composeRule.onNodeWithTag("chip_category_toll").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            composeRule.onAllNodesWithTag("toll_corridor_bar").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("toll_corridor_bar")
            .performScrollToNode(hasTestTag("chip_toll_tol_jakarta_cikampek"))
        composeRule.onNodeWithTag("chip_toll_tol_jakarta_cikampek").performClick()

        val firstJapekCam = seedCameras
            .filter { it.tollRoadName == "Tol Jakarta–Cikampek" && it.kmMarker != null }
            .sortedWith(compareBy<Camera> { it.kmMarker }.thenBy { it.city }.thenBy { it.name })
            .first()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            val state = dashVm.uiState.value
            state.selectedTollRoad == "Tol Jakarta–Cikampek" &&
                state.cameras.any { it.id == firstJapekCam.id }
        }
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("camera_card_${firstJapekCam.id}"))
        composeRule.onNodeWithTag("km_badge_${firstJapekCam.id}", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("camera_card_${firstJapekCam.id}").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            composeRule.onAllNodesWithTag("player_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("player_playlist_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("player_btn_back").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("monitor_grid").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun snapshotCameraPlaysViaStillViewerWithoutExoErrors() {
        val server = MockWebServer().apply { start() }
        snapshotServer = server
        val jpegBytes = createSampleJpegBytes()
        repeat(4) {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "image/jpeg")
                    .setBody(Buffer().write(jpegBytes))
            )
        }

        val (_, playerVm, _) = setupUiHarness(useRealSnapshotPlayer = true)
        val snapCam = Camera(
            id = "slo-test-snap",
            name = "Agas Snapshot Solo",
            city = "Surakarta",
            province = "Jawa Tengah",
            streamUrl = server.url("/thumb.jpg").toString(),
            snapshotUrl = server.url("/thumb.jpg").toString(),
            protocol = StreamProtocol.SNAPSHOT,
            latitude = -7.5755,
            longitude = 110.8243,
            refererHeader = "https://ccroom-dishub.surakarta.go.id/",
            userAgentHeader = null,
            isFavorite = false,
            isOnline = true,
            lastCheckedAt = null,
            lastWatchedAt = null,
            nativeResolution = null,
            isCustom = false
        )

        composeRule.runOnUiThread {
            playerVm.onEvent(PlayerEvent.OpenCamera(snapCam))
        }
        composeRule.waitUntil(timeoutMillis = 8_000L) {
            composeRule.onAllNodesWithTag("player_snapshot_viewer", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("player_snapshot_viewer", useUnmergedTree = true).assertIsDisplayed()
        assert(
            composeRule.onAllNodesWithTag("player_error_overlay", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    private fun setupUiHarness(useRealSnapshotPlayer: Boolean): Triple<DashboardViewModel, PlayerViewModel, SettingsViewModel> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
        val seedJson = context.assets.open("catalog_seed.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val parser = CameraCatalogParser(logger)
        seedCameras = (parser.parse(seedJson) as AppResult.Success).value.cameras

        database = Room.inMemoryDatabaseBuilder(context, PantauDatabase::class.java).build()
        val offlineClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("".toResponseBody(null))
                    .build()
            })
            .build()
        val healthChecker = CameraHealthChecker(offlineClient, dispatchers, logger)
        val repository = CatalogSyncRepository(
            cameraDao = database.cameraDao(),
            catalogParser = parser,
            healthChecker = healthChecker,
            okHttpClient = offlineClient,
            seedJsonProvider = { seedJson },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        cacheDir = File(context.cacheDir, "toll_ui_test_${System.nanoTime()}").apply { mkdirs() }
        val powerGuard = DevicePowerGuard(logger)
        val diskCache = ThumbnailDiskCache(cacheDir, logger)
        harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(camera: Camera, targetFile: File): AppResult<ThumbnailExtractionOutcome> {
                    targetFile.parentFile?.mkdirs()
                    val bmp = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
                    FileOutputStream(targetFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 70, it) }
                    bmp.recycle()
                    return AppResult.Success(ThumbnailExtractionOutcome(targetFile.absolutePath, System.currentTimeMillis(), targetFile.length()))
                }
            },
            powerGuard = powerGuard,
            dispatcherProvider = dispatchers,
            logger = logger,
            cooldownMs = 15L
        )

        val fakeFlow = MutableStateFlow(PlayerEngineState())
        val controller: ActivePlayerController
        val surfaceHost: PlayerSurfaceHost
        if (useRealSnapshotPlayer) {
            val real = SingleActivePlayerController(context, OkHttpClient(), harvester, dispatchers, logger)
            realPlayerController = real
            controller = real
            surfaceHost = object : PlayerSurfaceHost {
                override val stillFrame: StateFlow<ImageBitmap?> get() = real.stillImageFrame
                override fun bindView(playerView: PlayerView) = real.bindPlayerView(playerView)
                override fun unbindView(playerView: PlayerView) = real.unbindPlayerView(playerView)
            }
        } else {
            controller = object : ActivePlayerController {
                override val state = fakeFlow
                override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
                    fakeFlow.value = PlayerEngineState(activeCamera = camera, playlist = playlist, isSessionActive = true)
                }
                override fun switchCamera(camera: Camera) {
                    fakeFlow.update { it.copy(activeCamera = camera, isSessionActive = true) }
                }
                override fun selectQuality(tier: QualityTier) = Unit
                override fun togglePlayPause() = Unit
                override fun toggleMute() = Unit
                override fun retry() = Unit
                override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) = Unit
                override fun closeSession() { fakeFlow.value = PlayerEngineState() }
            }
            surfaceHost = object : PlayerSurfaceHost {
                override fun bindView(playerView: PlayerView) = Unit
                override fun unbindView(playerView: PlayerView) = Unit
            }
        }

        val snapshotRepo = RoomMediaStoreSnapshotRepository(
            snapshotRecordDao = database.snapshotRecordDao(),
            imageStorage = object : MediaImageStorage {
                override suspend fun saveJpeg(displayName: String, relativeDirectory: String, writer: (OutputStream) -> Boolean) =
                    AppResult.Success("content://media/1")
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
                private val f = MutableStateFlow<String?>(null)
                override val manualCityFlow: Flow<String?> = f
                override suspend fun saveManualCity(city: String?) { f.value = city }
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

        viewModelStore = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
                modelClass.isAssignableFrom(DashboardViewModel::class.java) ->
                    DashboardViewModel(repository, harvester, powerGuard, locationProvider, dispatchers, logger) as T
                modelClass.isAssignableFrom(PlayerViewModel::class.java) ->
                    PlayerViewModel(controller, repository, ActiveFrameSnapshotCapturer { AppResult.Failure(AppError.Validation("x")) }, harvester.playerSuspended, dispatchers, logger) as T
                modelClass.isAssignableFrom(SnapshotsViewModel::class.java) ->
                    SnapshotsViewModel(snapshotRepo, dispatchers, logger) as T
                modelClass.isAssignableFrom(MapRouteViewModel::class.java) ->
                    MapRouteViewModel(repository, routingRepo, locationProvider, dispatchers, logger) as T
                modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                    SettingsViewModel(InMemoryAppSettingsRepository(), repository, healthChecker, diskCache, harvester, dispatchers, logger) as T
                else -> error("Unknown VM")
            }
        }
        val provider = ViewModelProvider(viewModelStore, factory)
        val dashVm = provider[DashboardViewModel::class.java]
        val playerVm = provider[PlayerViewModel::class.java]
        val snapVm = provider[SnapshotsViewModel::class.java]
        val mapVm = provider[MapRouteViewModel::class.java]
        val settingsVm = provider[SettingsViewModel::class.java]

        val metrics = context.resources.displayMetrics
        val windowSizeClass = WindowSizeClass.calculateFromSize(
            DpSize((metrics.widthPixels / metrics.density).dp, (metrics.heightPixels / metrics.density).dp)
        )
        composeRule.setContent {
            PantauTheme {
                PantauApp(windowSizeClass, dashVm, playerVm, snapVm, mapVm, settingsVm, surfaceHost)
            }
        }
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            composeRule.onAllNodesWithTag("chip_category_toll").fetchSemanticsNodes().isNotEmpty()
        }
        return Triple(dashVm, playerVm, settingsVm)
    }

    private fun createSampleJpegBytes(): ByteArray {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
