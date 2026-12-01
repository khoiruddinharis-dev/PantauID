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
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DefaultDispatcherProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.data.local.PantauDatabase
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.data.repository.CatalogSyncRepository
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.engine.thumbnail.FrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.engine.thumbnail.ThumbnailExtractionOutcome
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import com.pantau.cctv.ui.theme.PantauTheme
import java.io.File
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
        databases.forEach { it.close() }
        cacheDirs.forEach { it.deleteRecursively() }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun mediumPortraitWidthShowsFloatingBottomNavBar() {
        val viewModel = createTestDashboardViewModel("portrait")
        val portraitWindowSize = WindowSizeClass.calculateFromSize(DpSize(711.dp, 1137.dp))

        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = portraitWindowSize,
                    viewModel = viewModel
                )
            }
        }

        composeRule.onNodeWithTag("nav_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail").assertDoesNotExist()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun expandedLandscapeWidthShowsNavigationRail() {
        val viewModel = createTestDashboardViewModel("landscape")
        val landscapeWindowSize = WindowSizeClass.calculateFromSize(DpSize(1137.dp, 711.dp))

        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = landscapeWindowSize,
                    viewModel = viewModel
                )
            }
        }

        composeRule.onNodeWithTag("nav_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_bottom_bar").assertDoesNotExist()
    }

    private fun createTestDashboardViewModel(suffix: String): DashboardViewModel {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = AndroidAppLogger()
        val dispatchers = DefaultDispatcherProvider()
        val db = Room.inMemoryDatabaseBuilder(context, PantauDatabase::class.java).build().also {
            databases.add(it)
        }
        val okHttp = OkHttpClient()
        val repo = CatalogSyncRepository(
            cameraDao = db.cameraDao(),
            catalogParser = CameraCatalogParser(logger),
            healthChecker = CameraHealthChecker(okHttp, dispatchers, logger),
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
        val harvester = StaggeredSequentialHarvester(
            diskCache = ThumbnailDiskCache(cacheDir, logger),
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

        val rawVm = DashboardViewModel(
            cameraRepository = repo,
            harvester = harvester,
            powerGuard = powerGuard,
            dispatcherProvider = dispatchers,
            logger = logger
        )
        val store = ViewModelStore().also { stores.add(it) }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = rawVm as T
        }
        return ViewModelProvider(store, factory)[DashboardViewModel::class.java]
    }
}
