package com.pantau.cctv.ui.dashboard

import android.content.Context
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.media3.ui.PlayerView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DefaultDispatcherProvider
import com.pantau.cctv.core.common.RegionMatcher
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
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JabodetabekRegionUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: PantauDatabase
    private lateinit var harvester: StaggeredSequentialHarvester
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var cacheDir: File

    @After
    fun tearDown() {
        if (::viewModelStore.isInitialized) viewModelStore.clear()
        if (::harvester.isInitialized) harvester.shutdown()
        android.os.SystemClock.sleep(150L)
        if (::database.isInitialized) database.close()
        if (::cacheDir.isInitialized) cacheDir.deleteRecursively()
    }

    @Test
    fun kotaTangerangTangerangSelatanAndJakartaChipsSearchFallbackAndNearbyWork() {
        val dashVm = launchHarness()

        // 1. Jakarta chip on Semua -> > 0 cameras
        composeRule.onNodeWithTag("city_filter_bar").performScrollToNode(hasTestTag("chip_city_jakarta"))
        composeRule.onNodeWithTag("chip_city_jakarta").performClick()
        composeRule.waitUntil(6_000L) {
            val s = dashVm.uiState.value
            s.selectedCity == "Jakarta" &&
                s.cameras.isNotEmpty() &&
                s.cameras.all { RegionMatcher.matchesRegion(it, "Jakarta") }
        }
        val firstJkt = dashVm.uiState.value.cameras.first()
        composeRule.onNodeWithTag("monitor_grid").performScrollToNode(hasTestTag("camera_card_${firstJkt.id}"))
        composeRule.onNodeWithTag("camera_card_${firstJkt.id}").assertIsDisplayed()

        // 2. Tangerang Selatan chip -> > 0 cameras
        composeRule.onNodeWithTag("monitor_grid").performScrollToNode(hasTestTag("category_segmented_row"))
        composeRule.onNodeWithTag("city_filter_bar").performScrollToNode(hasTestTag("chip_city_tangerang selatan"))
        composeRule.onNodeWithTag("chip_city_tangerang selatan").performClick()
        composeRule.waitUntil(6_000L) {
            val s = dashVm.uiState.value
            s.selectedCity == "Tangerang Selatan" &&
                s.cameras.isNotEmpty() &&
                s.cameras.all { RegionMatcher.matchesRegion(it, "Tangerang Selatan") }
        }
        assertTrue(dashVm.uiState.value.cameras.isNotEmpty())

        // 3. Switch to Jalan Kota (STREET): 0-street cities disappear from chip bar; searching "kota tangerang" offers 1-tap Toll Fallback
        composeRule.onNodeWithTag("chip_category_street").performClick()
        composeRule.waitUntil(6_000L) {
            dashVm.uiState.value.selectedCategory == DashboardFilterCategory.STREET &&
                dashVm.uiState.value.emptyStateFallback != null
        }
        assertTrue(composeRule.onAllNodesWithTag("chip_city_kota tangerang").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("monitor_grid").performScrollToNode(hasTestTag("empty_camera_filter_card"))
        composeRule.onNodeWithTag("empty_camera_filter_card").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_empty_show_toll").assertIsDisplayed()

        // Tap "Tampilkan Kamera Tol" fallback -> opens Kota Tangerang / Tangsel Toll cameras immediately
        composeRule.onNodeWithTag("monitor_grid").performScrollToNode(hasTestTag("category_segmented_row"))
        composeRule.onNodeWithTag("city_filter_bar").performScrollToNode(hasTestTag("chip_city_all"))
        composeRule.onNodeWithTag("chip_city_all").performClick()
        composeRule.onNodeWithTag("search_camera_input").performTextInput("kota tangerang")
        composeRule.waitUntil(6_000L) {
            dashVm.uiState.value.emptyStateFallback?.tollCount ?: 0 > 0
        }
        composeRule.onNodeWithTag("monitor_grid").performScrollToNode(hasTestTag("btn_empty_show_toll"))
        composeRule.onNodeWithTag("btn_empty_show_toll").performClick()
        composeRule.waitUntil(6_000L) {
            val s = dashVm.uiState.value
            s.selectedCategory == DashboardFilterCategory.TOLL &&
                s.cameras.isNotEmpty() &&
                s.cameras.all { it.category == CameraCategory.TOLL }
        }
        val firstTng = dashVm.uiState.value.cameras.first()
        composeRule.onNodeWithTag("monitor_grid").performScrollToNode(hasTestTag("camera_card_${firstTng.id}"))
        composeRule.onNodeWithTag("camera_card_${firstTng.id}").assertIsDisplayed()

        // 4. Nearby dialog manual selection for Tangerang Selatan clears TOLL lock cleanly
        composeRule.onNodeWithTag("monitor_grid").performScrollToNode(hasTestTag("search_camera_input"))
        composeRule.onNodeWithTag("search_camera_input").performTextReplacement("")
        composeRule.onNodeWithTag("monitor_grid").performScrollToNode(hasTestTag("category_segmented_row"))
        composeRule.onNodeWithTag("chip_category_all").performClick()
        composeRule.onNodeWithTag("chip_nearby_hook").performClick()
        composeRule.onNodeWithTag("nearby_region_list")
            .performScrollToNode(hasTestTag("nearby_manual_city_tangerang selatan"))
        composeRule.onNodeWithTag("nearby_manual_city_tangerang selatan").performClick()
        composeRule.waitUntil(6_000L) {
            val s = dashVm.uiState.value
            s.isNearbyActive &&
                s.nearbyCity == "Tangerang Selatan" &&
                s.cameras.isNotEmpty() &&
                s.cameras.all { RegionMatcher.matchesRegion(it, "Tangerang Selatan") }
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    private fun launchHarness(): DashboardViewModel {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
        val seedJson = context.assets.open("catalog_seed.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val parser = CameraCatalogParser(logger)

        database = Room.inMemoryDatabaseBuilder(context, PantauDatabase::class.java).build()
        val okClient = OkHttpClient.Builder()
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
        val healthChecker = CameraHealthChecker(okClient, dispatchers, logger)
        val repository = CatalogSyncRepository(database.cameraDao(), parser, healthChecker, okClient, { seedJson }, dispatchers, logger)
        cacheDir = File(context.cacheDir, "jabodetabek_ui_${System.nanoTime()}").apply { mkdirs() }
        val powerGuard = DevicePowerGuard(logger)
        val diskCache = ThumbnailDiskCache(cacheDir, logger)
        harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = object : FrameExtractor {
                override suspend fun extractToWebp(camera: Camera, targetFile: File): AppResult<ThumbnailExtractionOutcome> =
                    AppResult.Failure(AppError.Network("Stub"))
            },
            powerGuard = powerGuard,
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val playerState = MutableStateFlow(PlayerEngineState())
        val controller = object : ActivePlayerController {
            override val state = playerState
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
            database.snapshotRecordDao(),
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
                override fun hasLocationPermission(): Boolean = false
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
        val p = ViewModelProvider(viewModelStore, factory)
        val metrics = context.resources.displayMetrics
        val windowSizeClass = WindowSizeClass.calculateFromSize(
            DpSize((metrics.widthPixels / metrics.density).dp, (metrics.heightPixels / metrics.density).dp)
        )
        val surfaceHost = object : PlayerSurfaceHost {
            override fun bindView(playerView: PlayerView) = Unit
            override fun unbindView(playerView: PlayerView) = Unit
        }
        composeRule.setContent {
            PantauTheme {
                PantauApp(windowSizeClass, p[DashboardViewModel::class.java], p[PlayerViewModel::class.java], p[SnapshotsViewModel::class.java], p[MapRouteViewModel::class.java], p[SettingsViewModel::class.java], surfaceHost)
            }
        }
        val dashVm = p[DashboardViewModel::class.java]
        composeRule.waitUntil(8_000L) {
            dashVm.uiState.value.allCamerasCount >= 1400 &&
                composeRule.onAllNodesWithTag("chip_city_jakarta").fetchSemanticsNodes().isNotEmpty()
        }
        return dashVm
    }
}
