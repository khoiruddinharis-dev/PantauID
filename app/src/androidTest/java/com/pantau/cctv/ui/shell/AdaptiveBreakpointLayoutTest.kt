package com.pantau.cctv.ui.shell

import android.content.Context
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
import com.pantau.cctv.feature.maproute.RoutePathResult
import com.pantau.cctv.feature.maproute.RoutingRepository
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.feature.settings.SettingsViewModel
import com.pantau.cctv.feature.snapshots.ActiveFrameSnapshotCapturer
import com.pantau.cctv.feature.snapshots.MediaImageStorage
import com.pantau.cctv.feature.snapshots.RoomMediaStoreSnapshotRepository
import com.pantau.cctv.feature.snapshots.SnapshotsViewModel
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import com.pantau.cctv.ui.theme.PantauTheme
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptiveBreakpointLayoutTest {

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
    fun mediumPortraitWidthShowsFloatingBottomNavBar() {
        val harness = createTestHarness("portrait")
        val portraitWindowSize = WindowSizeClass.calculateFromSize(DpSize(711.dp, 1137.dp))

        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = portraitWindowSize,
                    viewModel = harness.dashboardVm,
                    playerViewModel = harness.playerVm,
                    snapshotsViewModel = harness.snapshotsVm,
                    mapRouteViewModel = harness.mapRouteVm,
                    settingsViewModel = harness.settingsVm,
                    surfaceHost = harness.surfaceHost
                )
            }
        }

        composeRule.onNodeWithTag("nav_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail").assertDoesNotExist()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun expandedLandscapeWidthShowsNavigationRail() {
        val harness = createTestHarness("landscape")
        val landscapeWindowSize = WindowSizeClass.calculateFromSize(DpSize(1137.dp, 711.dp))

        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = landscapeWindowSize,
                    viewModel = harness.dashboardVm,
                    playerViewModel = harness.playerVm,
                    snapshotsViewModel = harness.snapshotsVm,
                    mapRouteViewModel = harness.mapRouteVm,
                    settingsViewModel = harness.settingsVm,
                    surfaceHost = harness.surfaceHost
                )
            }
        }

        composeRule.onNodeWithTag("nav_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_bottom_bar").assertDoesNotExist()
    }

    private data class BreakpointHarness(
        val dashboardVm: DashboardViewModel,
        val playerVm: PlayerViewModel,
        val snapshotsVm: SnapshotsViewModel,
        val mapRouteVm: MapRouteViewModel,
        val settingsVm: SettingsViewModel,
        val surfaceHost: PlayerSurfaceHost
    )

    private fun createTestHarness(suffix: String): BreakpointHarness {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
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
            seedJsonProvider = { "[]" },
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val cacheDir = File(context.cacheDir, "breakpoint_test_$suffix").also {
            it.mkdirs()
            cacheDirs.add(it)
        }
        val powerGuard = DevicePowerGuard(logger)
        val diskCache = ThumbnailDiskCache(cacheDir, logger)
        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(
                    camera: Camera,
                    targetFile: File
                ): AppResult<ThumbnailExtractionOutcome> =
                    AppResult.Failure(AppError.Network("Offline layout test"))
            },
            powerGuard = powerGuard,
            dispatcherProvider = dispatchers,
            logger = logger
        ).also { harvesters.add(it) }

        val controller = object : ActivePlayerController {
            override val state = MutableStateFlow(PlayerEngineState())
            override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) = Unit
            override fun switchCamera(camera: Camera) = Unit
            override fun selectQuality(tier: QualityTier) = Unit
            override fun togglePlayPause() = Unit
            override fun toggleMute() = Unit
            override fun retry() = Unit
            override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) = Unit
            override fun closeSession() = Unit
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
        val surfaceHost = object : PlayerSurfaceHost {
            override fun bindView(playerView: PlayerView) = Unit
            override fun unbindView(playerView: PlayerView) = Unit
        }
        val provider = ViewModelProvider(store, factory)
        return BreakpointHarness(
            dashboardVm = provider[DashboardViewModel::class.java],
            playerVm = provider[PlayerViewModel::class.java],
            snapshotsVm = provider[SnapshotsViewModel::class.java],
            mapRouteVm = provider[MapRouteViewModel::class.java],
            settingsVm = provider[SettingsViewModel::class.java],
            surfaceHost = surfaceHost
        )
    }
}
