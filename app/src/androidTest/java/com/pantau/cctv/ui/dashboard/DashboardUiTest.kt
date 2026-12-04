package com.pantau.cctv.ui.dashboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.engine.player.ActivePlayerController
import com.pantau.cctv.engine.player.PlayerEngineState
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.feature.maproute.GeocodingPlace
import com.pantau.cctv.feature.maproute.MapRouteViewModel
import com.pantau.cctv.feature.maproute.RoutingRepository
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.feature.settings.SettingsViewModel
import com.pantau.cctv.feature.snapshots.ActiveFrameSnapshotCapturer
import com.pantau.cctv.feature.snapshots.MediaImageStorage
import com.pantau.cctv.feature.snapshots.RoomMediaStoreSnapshotRepository
import com.pantau.cctv.feature.snapshots.SnapshotsViewModel
import com.pantau.cctv.ui.shell.PantauApp
import com.pantau.cctv.ui.theme.PantauTheme
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DashboardUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: PantauDatabase
    private lateinit var harvester: StaggeredSequentialHarvester
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var cacheDir: File
    private lateinit var seedCameras: List<Camera>

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
        val seedJson = context.assets.open("catalog_seed.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val parser = CameraCatalogParser(logger)
        val parsed = parser.parse(seedJson) as AppResult.Success
        seedCameras = parsed.value.cameras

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

        cacheDir = File(context.cacheDir, "dashboard_ui_test_${System.nanoTime()}").apply { mkdirs() }
        val powerGuard = DevicePowerGuard(logger)
        val diskCache = ThumbnailDiskCache(cacheDir, logger)
        harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(
                    camera: Camera,
                    targetFile: File
                ): AppResult<ThumbnailExtractionOutcome> {
                    targetFile.parentFile?.mkdirs()
                    writeSampleWebp(targetFile)
                    return AppResult.Success(
                        ThumbnailExtractionOutcome(
                            filePath = targetFile.absolutePath,
                            updatedAtEpochMs = System.currentTimeMillis(),
                            byteCount = targetFile.length()
                        )
                    )
                }
            },
            powerGuard = powerGuard,
            dispatcherProvider = dispatchers,
            logger = logger,
            cooldownMs = 15L
        )

        val playerStateFlow = MutableStateFlow(PlayerEngineState())
        val controller = object : ActivePlayerController {
            override val state = playerStateFlow
            override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
                playerStateFlow.value = PlayerEngineState(
                    activeCamera = camera,
                    playlist = playlist,
                    isSessionActive = true,
                    isPlaying = false
                )
            }
            override fun switchCamera(camera: Camera) {
                playerStateFlow.update { it.copy(activeCamera = camera, isSessionActive = true) }
            }
            override fun selectQuality(tier: QualityTier) = Unit
            override fun togglePlayPause() = Unit
            override fun toggleMute() = Unit
            override fun retry() = Unit
            override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) = Unit
            override fun closeSession() {
                playerStateFlow.value = PlayerEngineState()
            }
        }
        val snapshotRepo = RoomMediaStoreSnapshotRepository(
            snapshotRecordDao = database.snapshotRecordDao(),
            imageStorage = object : MediaImageStorage {
                override suspend fun saveJpeg(displayName: String, relativeDirectory: String, writer: (OutputStream) -> Boolean) =
                    AppResult.Success("content://media/external/images/media/1")
                override suspend fun deleteUri(contentUri: String) = AppResult.Success(Unit)
            },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val capturer = ActiveFrameSnapshotCapturer {
            AppResult.Failure(AppError.Validation("Offline test"))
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

        viewModelStore = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
                modelClass.isAssignableFrom(DashboardViewModel::class.java) -> DashboardViewModel(
                    cameraRepository = repository,
                    harvester = harvester,
                    powerGuard = powerGuard,
                    locationRegionProvider = locationProvider,
                    dispatcherProvider = dispatchers,
                    logger = logger
                ) as T
                modelClass.isAssignableFrom(PlayerViewModel::class.java) -> PlayerViewModel(
                    playerController = controller,
                    cameraRepository = repository,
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
                    cameraRepository = repository,
                    routingRepository = routingRepo,
                    locationRegionProvider = locationProvider,
                    dispatcherProvider = dispatchers,
                    logger = logger
                ) as T
                modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                    settingsRepository = InMemoryAppSettingsRepository(),
                    cameraRepository = repository,
                    healthChecker = healthChecker,
                    thumbnailDiskCache = diskCache,
                    thumbnailHarvester = harvester,
                    dispatcherProvider = dispatchers,
                    logger = logger
                ) as T
                else -> throw IllegalArgumentException("Unknown VM")
            }
        }
        val provider = ViewModelProvider(viewModelStore, factory)
        val surfaceHost = object : PlayerSurfaceHost {
            override fun bindView(playerView: PlayerView) = Unit
            override fun unbindView(playerView: PlayerView) = Unit
        }
        launchApp(
            context = context,
            viewModel = provider[DashboardViewModel::class.java],
            playerViewModel = provider[PlayerViewModel::class.java],
            snapshotsViewModel = provider[SnapshotsViewModel::class.java],
            mapRouteViewModel = provider[MapRouteViewModel::class.java],
            settingsViewModel = provider[SettingsViewModel::class.java],
            surfaceHost = surfaceHost
        )
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        harvester.shutdown()
        android.os.SystemClock.sleep(150L)
        database.close()
        cacheDir.deleteRecursively()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    private fun launchApp(
        context: Context,
        viewModel: DashboardViewModel,
        playerViewModel: PlayerViewModel,
        snapshotsViewModel: SnapshotsViewModel,
        mapRouteViewModel: MapRouteViewModel,
        settingsViewModel: SettingsViewModel,
        surfaceHost: PlayerSurfaceHost
    ) {
        val metrics = context.resources.displayMetrics
        val widthDp = (metrics.widthPixels / metrics.density).dp
        val heightDp = (metrics.heightPixels / metrics.density).dp
        val windowSizeClass = WindowSizeClass.calculateFromSize(DpSize(widthDp, heightDp))
        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = windowSizeClass,
                    viewModel = viewModel,
                    playerViewModel = playerViewModel,
                    snapshotsViewModel = snapshotsViewModel,
                    mapRouteViewModel = mapRouteViewModel,
                    settingsViewModel = settingsViewModel,
                    surfaceHost = surfaceHost
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("chip_city_yogyakarta").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun monitorScreenFiltersByCitySearchScrollsAndTogglesFavorite() {
        val sortedSeed = seedCameras.sortedWith(compareBy<Camera> { it.city }.thenBy { it.name })
        val jogjaCameras = sortedSeed.filter { it.city == "Yogyakarta" }
        val firstJogja = jogjaCameras.first()
        val scrollTargetJogja = jogjaCameras[minOf(15, jogjaCameras.lastIndex)]
        val firstBandung = sortedSeed.first { it.city == "Bandung" }

        composeRule.onNodeWithTag("camera_region_summary")
            .assertTextContains("${seedCameras.size} kamera", substring = true)

        // Filter to Yogyakarta (148 cameras)
        composeRule.onNodeWithTag("chip_city_yogyakarta").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("camera_card_${firstBandung.id}").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithTag("camera_card_${firstJogja.id}").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("camera_card_${firstJogja.id}").assertIsDisplayed()

        // Scroll Yogyakarta grid to off-screen item and toggle favorite
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("camera_card_${scrollTargetJogja.id}"))
        composeRule.onNodeWithTag("camera_card_${scrollTargetJogja.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("favorite_btn_${scrollTargetJogja.id}").performClick()

        // Scroll back to header and clear city filter, then search for Bandung camera name
        composeRule.onNodeWithTag("monitor_grid").performScrollToIndex(0)
        composeRule.onNodeWithTag("chip_city_all").performClick()
        composeRule.onNodeWithTag("search_camera_input").performTextInput(firstBandung.name)
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag("camera_card_${firstBandung.id}").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("monitor_grid")
            .performScrollToNode(hasTestTag("camera_card_${firstBandung.id}"))
        composeRule.onNodeWithTag("camera_card_${firstBandung.id}").assertIsDisplayed()

        composeRule.onNodeWithTag("search_camera_input").performTextReplacement("")
        composeRule.onNodeWithTag("chip_hide_offline").performClick()
        composeRule.onNodeWithTag("chip_hide_offline").performClick()
    }

    @Test
    fun previewWatchHistoryHealthSheetAndRegionNavigationWorkEndToEnd() {
        val sortedSeed = seedCameras.sortedWith(compareBy<Camera> { it.city }.thenBy { it.name })
        val firstJogja = sortedSeed.first { it.city == "Yogyakarta" }

        // Filter to Yogyakarta, open PlayerScreen (marks watch history), then return cleanly
        composeRule.onNodeWithTag("chip_city_yogyakarta").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("camera_card_${firstJogja.id}").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("camera_card_${firstJogja.id}").performClick()
        composeRule.onNodeWithTag("player_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("player_btn_back").performClick()
        composeRule.onNodeWithTag("monitor_grid").assertIsDisplayed()

        // History top-bar shortcut displays watched camera and clears history cleanly
        composeRule.onNodeWithTag("shortcut_history").performClick()
        composeRule.onNodeWithTag("sheet_watch_history").assertIsDisplayed()
        composeRule.onNodeWithTag("history_item_${firstJogja.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_clear_history").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("btn_clear_history").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("btn_close_history_sheet").performClick()

        // Health top-bar shortcut displays region stats and triggers server re-check
        composeRule.onNodeWithTag("shortcut_health").performClick()
        composeRule.onNodeWithTag("sheet_health_status").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_recheck_all_servers").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("status_message_banner").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("btn_close_health_sheet").performClick()

        // Beranda region row jumps straight into Monitor filtered to Yogyakarta
        composeRule.onNodeWithTag("nav_tab_home").performClick()
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_grid").assertDoesNotExist()
        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_region_yogyakarta"))
        composeRule.onNodeWithTag("home_region_yogyakarta").performClick()
        composeRule.onNodeWithTag("monitor_grid").assertIsDisplayed()

        // Daftar tab renders grouped directory
        composeRule.onNodeWithTag("nav_tab_list").performClick()
        composeRule.onNodeWithTag("directory_list_screen").assertIsDisplayed()
    }

    @Suppress("DEPRECATION")
    private fun writeSampleWebp(targetFile: File) {
        val bmp = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.DKGRAY)
        try {
            FileOutputStream(targetFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.WEBP, 80, out)
            }
        } finally {
            bmp.recycle()
        }
    }
}
