package com.pantau.cctv

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.pantau.cctv.di.PantauViewModelFactory
import com.pantau.cctv.domain.settings.AppThemeMode
import com.pantau.cctv.feature.maproute.DefaultPresetCorridors
import com.pantau.cctv.feature.maproute.MapRouteEvent
import com.pantau.cctv.feature.maproute.MapRouteViewModel
import com.pantau.cctv.feature.player.PlayerEvent
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.feature.settings.SettingsViewModel
import com.pantau.cctv.feature.snapshots.SnapshotsViewModel
import com.pantau.cctv.ui.dashboard.DashboardEvent
import com.pantau.cctv.ui.dashboard.DashboardFilterCategory
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import com.pantau.cctv.ui.navigation.PantauNavTab
import com.pantau.cctv.ui.shell.PantauApp
import com.pantau.cctv.ui.theme.PantauTheme
import kotlinx.coroutines.launch

/**
 * Single Activity entry point computing [WindowSizeClass], coordinating Picture-in-Picture (PiP),
 * and releasing the active player deterministically on non-PiP background exits.
 */
class MainActivity : ComponentActivity() {

    private val appContainer by lazy { (application as PantauApplication).appContainer }
    private val viewModelFactory by lazy { PantauViewModelFactory(appContainer) }

    private val dashboardViewModel: DashboardViewModel by viewModels { viewModelFactory }
    private val playerViewModel: PlayerViewModel by viewModels { viewModelFactory }
    private val snapshotsViewModel: SnapshotsViewModel by viewModels { viewModelFactory }
    private val mapRouteViewModel: MapRouteViewModel by viewModels { viewModelFactory }
    private val settingsViewModel: SettingsViewModel by viewModels { viewModelFactory }

    private var isInPipMode by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        isInPipMode = isInPictureInPictureMode

        addOnPictureInPictureModeChangedListener { info ->
            isInPipMode = info.isInPictureInPictureMode
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                playerViewModel.uiState.collect { playerState ->
                    updatePipParams(autoEnter = playerState.isVisible && playerState.isPlaying)
                }
            }
        }

        if (savedInstanceState == null) {
            handleLaunchExtras(intent)
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
            val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = when (settingsState.settings.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            val isFullscreenPlayer = playerState.isVisible && playerState.isFullscreen && !isInPipMode
            LaunchedEffect(darkTheme, isFullscreenPlayer) {
                val barStyle = if (darkTheme || isFullscreenPlayer) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            PantauTheme(darkTheme = darkTheme, isFullscreenPlayer = isFullscreenPlayer) {
                PantauApp(
                    windowSizeClass = windowSizeClass,
                    viewModel = dashboardViewModel,
                    playerViewModel = playerViewModel,
                    snapshotsViewModel = snapshotsViewModel,
                    mapRouteViewModel = mapRouteViewModel,
                    settingsViewModel = settingsViewModel,
                    surfaceHost = appContainer.playerSurfaceHost,
                    isInPictureInPictureMode = isInPipMode,
                    onRequestPip = ::requestPictureInPicture
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchExtras(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val state = playerViewModel.uiState.value
            if (state.isVisible && state.isPlaying) {
                requestPictureInPicture()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode && !isChangingConfigurations) {
            appContainer.playerController.pauseOrReleaseOnBackground(inPictureInPictureMode = false)
        }
    }

    private fun handleLaunchExtras(launchIntent: Intent?) {
        val targetCameraId = launchIntent?.getStringExtra(EXTRA_INITIAL_CAMERA_ID)?.trim()
        if (!targetCameraId.isNullOrEmpty()) {
            playerViewModel.openCameraById(targetCameraId)
            return
        }
        val targetScreen = launchIntent?.getStringExtra(EXTRA_INITIAL_SCREEN)?.lowercase()
        if (targetScreen == "map_route") {
            if (playerViewModel.uiState.value.isVisible) {
                playerViewModel.onEvent(PlayerEvent.ClosePlayer)
            }
            val mapCity = normalizeCityExtra(launchIntent.getStringExtra(EXTRA_INITIAL_CITY))
            if (!mapCity.isNullOrEmpty()) {
                mapRouteViewModel.onEvent(MapRouteEvent.OpenScreenForCity(mapCity))
            } else {
                mapRouteViewModel.onEvent(MapRouteEvent.OpenScreen)
            }
            val mapCamId = launchIntent.getStringExtra(EXTRA_INITIAL_MAP_CAMERA_ID)?.trim()
            if (!mapCamId.isNullOrEmpty()) {
                mapRouteViewModel.onEvent(MapRouteEvent.OpenInitialMapPreviewCamera(mapCamId))
            }
            val presetId = launchIntent.getStringExtra(EXTRA_INITIAL_PRESET)?.trim()
            val preset = DefaultPresetCorridors.entries.firstOrNull { it.id == presetId }
            if (preset != null) {
                mapRouteViewModel.onEvent(MapRouteEvent.RunPresetRoute(preset))
            }
            return
        }
        val targetTab = when (launchIntent?.getStringExtra(EXTRA_INITIAL_TAB)?.lowercase()) {
            "home" -> PantauNavTab.HOME
            "monitor" -> PantauNavTab.MONITOR
            "list" -> PantauNavTab.LIST
            "snapshots" -> PantauNavTab.SNAPSHOTS
            "more" -> PantauNavTab.MORE
            else -> null
        }
        if (targetTab != null) {
            if (playerViewModel.uiState.value.isVisible) {
                playerViewModel.onEvent(PlayerEvent.ClosePlayer)
            }
            if (mapRouteViewModel.uiState.value.isVisible) {
                mapRouteViewModel.onEvent(MapRouteEvent.CloseScreen)
            }
            dashboardViewModel.onEvent(DashboardEvent.SelectTab(targetTab))
        }
        val initialCategory = when (launchIntent?.getStringExtra(EXTRA_INITIAL_CATEGORY)?.lowercase()) {
            "toll" -> DashboardFilterCategory.TOLL
            "street" -> DashboardFilterCategory.STREET
            "all" -> DashboardFilterCategory.ALL
            else -> null
        }
        if (initialCategory != null) {
            dashboardViewModel.onEvent(DashboardEvent.SelectCategory(initialCategory))
        }
        val initialTollRoad = launchIntent?.getStringExtra(EXTRA_INITIAL_TOLL_ROAD)?.trim()
        if (!initialTollRoad.isNullOrEmpty()) {
            dashboardViewModel.onEvent(DashboardEvent.SelectTollRoad(initialTollRoad))
        }
        val initialCity = normalizeCityExtra(launchIntent?.getStringExtra(EXTRA_INITIAL_CITY))
        if (!initialCity.isNullOrEmpty()) {
            dashboardViewModel.onEvent(DashboardEvent.SelectCity(initialCity))
        }
        val initialSearch = launchIntent?.getStringExtra(EXTRA_INITIAL_SEARCH)
        if (initialSearch != null) {
            dashboardViewModel.onEvent(DashboardEvent.UpdateSearchQuery(initialSearch))
        }
    }

    private fun normalizeCityExtra(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (trimmed.lowercase()) {
            "kota_tangerang" -> "Kota Tangerang"
            "tangerang_selatan" -> "Tangerang Selatan"
            "kab_tangerang" -> "Kab. Tangerang"
            else -> trimmed
        }
    }

    private fun buildPipParams(autoEnter: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }

    private fun updatePipParams(autoEnter: Boolean) {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        try {
            setPictureInPictureParams(buildPipParams(autoEnter))
        } catch (e: IllegalStateException) {
            appContainer.logger.warn(TAG, "Unable to update PiP params", e)
        }
    }

    private fun requestPictureInPicture() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        try {
            enterPictureInPictureMode(buildPipParams(autoEnter = true))
        } catch (e: IllegalStateException) {
            appContainer.logger.warn(TAG, "PiP entry rejected in current Activity state", e)
        }
    }

    companion object {
        private const val TAG = "MainActivity"
        const val EXTRA_INITIAL_CAMERA_ID = "initial_camera_id"
        const val EXTRA_INITIAL_TAB = "initial_tab"
        const val EXTRA_INITIAL_SCREEN = "initial_screen"
        const val EXTRA_INITIAL_PRESET = "initial_preset"
        const val EXTRA_INITIAL_MAP_CAMERA_ID = "initial_map_camera_id"
        const val EXTRA_INITIAL_CATEGORY = "initial_category"
        const val EXTRA_INITIAL_TOLL_ROAD = "initial_toll_road"
        const val EXTRA_INITIAL_CITY = "initial_city"
        const val EXTRA_INITIAL_SEARCH = "initial_search"
    }
}
