package com.pantau.cctv.ui.shell

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pantau.cctv.domain.grid.AdaptiveGridColumnCalculator
import com.pantau.cctv.feature.maproute.MapRouteEvent
import com.pantau.cctv.feature.maproute.MapRouteScreen
import com.pantau.cctv.feature.maproute.MapRouteViewModel
import com.pantau.cctv.feature.player.PlayerEvent
import com.pantau.cctv.feature.player.PlayerScreen
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.feature.settings.SettingsEvent
import com.pantau.cctv.feature.settings.SettingsScreen
import com.pantau.cctv.feature.settings.SettingsViewModel
import com.pantau.cctv.feature.snapshots.SnapshotsScreen
import com.pantau.cctv.feature.snapshots.SnapshotsViewModel
import com.pantau.cctv.ui.dashboard.ActiveTopSheet
import com.pantau.cctv.ui.dashboard.DashboardEvent
import com.pantau.cctv.ui.dashboard.DashboardFilterCategory
import com.pantau.cctv.ui.dashboard.DashboardUiState
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import com.pantau.cctv.ui.dashboard.DirectoryListScreen
import com.pantau.cctv.ui.dashboard.HealthStatusSheet
import com.pantau.cctv.ui.dashboard.HomeScreen
import com.pantau.cctv.ui.dashboard.MonitorScreen
import com.pantau.cctv.ui.dashboard.NearbyRegionChooserDialog
import com.pantau.cctv.ui.dashboard.WatchHistorySheet
import com.pantau.cctv.ui.navigation.AdaptiveScaffold
import com.pantau.cctv.ui.navigation.PantauNavTab

/**
 * Root adaptive application shell coordinating Dashboard tabs, Snapshots gallery,
 * Open-Source Map Route Corridor, and YouTube-style live [PlayerScreen] with PiP.
 */
@Composable
fun PantauApp(
    windowSizeClass: WindowSizeClass,
    viewModel: DashboardViewModel,
    playerViewModel: PlayerViewModel,
    snapshotsViewModel: SnapshotsViewModel,
    mapRouteViewModel: MapRouteViewModel,
    settingsViewModel: SettingsViewModel,
    surfaceHost: PlayerSurfaceHost,
    isInPictureInPictureMode: Boolean = false,
    onRequestPip: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val snapshotsState by snapshotsViewModel.uiState.collectAsStateWithLifecycle()
    val mapRouteState by mapRouteViewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    if (playerState.isVisible && playerState.activeCamera != null) {
        PlayerScreen(
            state = playerState,
            widthSizeClass = windowSizeClass.widthSizeClass,
            isInPictureInPictureMode = isInPictureInPictureMode,
            surfaceHost = surfaceHost,
            onRequestPip = onRequestPip,
            onEvent = playerViewModel::onEvent,
            modifier = modifier
        )
        return
    }

    if (mapRouteState.isVisible) {
        MapRouteScreen(
            state = mapRouteState,
            widthSizeClass = windowSizeClass.widthSizeClass,
            surfaceHost = surfaceHost,
            onEvent = mapRouteViewModel::onEvent,
            onOpenCorridorCamera = { camera ->
                val playlistIds = mapRouteViewModel.buildPlaylistIdsForSelection(camera)
                playerViewModel.onEvent(PlayerEvent.OpenCamera(camera, playlistCameraIds = playlistIds))
            },
            modifier = modifier
        )
        return
    }

    val dispatchDashboardEvent: (DashboardEvent) -> Unit = { event ->
        when (event) {
            is DashboardEvent.OnCameraSelected -> {
                viewModel.onEvent(DashboardEvent.DismissTopSheet)
                viewModel.onEvent(event)
                val tollPlaylistIds = if (uiState.selectedCategory == DashboardFilterCategory.TOLL) {
                    val sameRoad = uiState.cameras.filter { it.tollRoadName == event.camera.tollRoadName }
                    (if (sameRoad.isNotEmpty()) sameRoad else uiState.cameras.take(60)).map { it.id }
                } else {
                    null
                }
                playerViewModel.onEvent(PlayerEvent.OpenCamera(camera = event.camera, playlistCameraIds = tollPlaylistIds))
            }
            is DashboardEvent.OpenSavedRoute -> {
                viewModel.onEvent(DashboardEvent.DismissTopSheet)
                mapRouteViewModel.onEvent(MapRouteEvent.OpenSavedRoute(event.route))
            }
            DashboardEvent.RequestCatalogSyncFromEmpty -> {
                viewModel.onEvent(DashboardEvent.SelectTab(PantauNavTab.MORE))
                settingsViewModel.onEvent(SettingsEvent.SyncRemoteCatalog)
            }
            DashboardEvent.RequestManualCameraFromEmpty -> {
                viewModel.onEvent(DashboardEvent.SelectTab(PantauNavTab.MORE))
                settingsViewModel.onEvent(SettingsEvent.OpenManualCameraDialog)
            }
            else -> viewModel.onEvent(event)
        }
    }

    AdaptiveScaffold(
        widthSizeClass = windowSizeClass.widthSizeClass,
        selectedTab = uiState.selectedTab,
        onSelectTab = { tab -> dispatchDashboardEvent(DashboardEvent.SelectTab(tab)) },
        modifier = modifier
    ) { contentPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
        ) {
            val availableWidthDp = maxWidth.value.toInt().coerceAtLeast(0)
            val widthTier = AdaptiveGridColumnCalculator.resolveWidthTier(availableWidthDp)
            val columns = AdaptiveGridColumnCalculator.calculateColumns(
                widthDp = availableWidthDp,
                densityMode = uiState.densityMode
            )

            Column(modifier = Modifier.fillMaxSize()) {
                PantauTopBar(
                    onShortcutClick = { action ->
                        when (action) {
                            QuickShortcutAction.ROUTE_MAP -> mapRouteViewModel.onEvent(
                                MapRouteEvent.OpenScreenForCity(uiState.selectedCity ?: uiState.nearbyCity)
                            )
                            QuickShortcutAction.HISTORY -> dispatchDashboardEvent(DashboardEvent.OpenTopSheet(ActiveTopSheet.HISTORY))
                            QuickShortcutAction.HEALTH -> dispatchDashboardEvent(DashboardEvent.OpenTopSheet(ActiveTopSheet.HEALTH))
                        }
                    }
                )

                val message = uiState.statusMessage
                if (message != null) {
                    StatusMessageBanner(
                        message = message,
                        onDismiss = { dispatchDashboardEvent(DashboardEvent.DismissStatusMessage) }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                when (uiState.selectedTab) {
                    PantauNavTab.HOME -> {
                        HomeScreen(
                            state = uiState,
                            onEvent = dispatchDashboardEvent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PantauNavTab.MONITOR -> {
                        MonitorScreen(
                            state = uiState,
                            columns = columns,
                            widthTier = widthTier,
                            availableWidthDp = availableWidthDp,
                            onEvent = dispatchDashboardEvent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PantauNavTab.LIST -> {
                        DirectoryListScreen(
                            state = uiState,
                            onEvent = dispatchDashboardEvent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PantauNavTab.SNAPSHOTS -> {
                        SnapshotsScreen(
                            state = snapshotsState,
                            columns = columns,
                            onEvent = snapshotsViewModel::onEvent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PantauNavTab.MORE -> {
                        SettingsScreen(
                            state = settingsState,
                            widthSizeClass = windowSizeClass.widthSizeClass,
                            onEvent = settingsViewModel::onEvent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    DashboardSheetHost(uiState = uiState, onEvent = dispatchDashboardEvent)
}

@Composable
private fun DashboardSheetHost(
    uiState: DashboardUiState,
    onEvent: (DashboardEvent) -> Unit
) {
    when (uiState.activeSheet) {
        ActiveTopSheet.HISTORY -> {
            WatchHistorySheet(
                history = uiState.watchHistory,
                onSelectCamera = { cam -> onEvent(DashboardEvent.OnCameraSelected(cam)) },
                onClearHistory = { onEvent(DashboardEvent.ClearWatchHistory) },
                onDismiss = { onEvent(DashboardEvent.DismissTopSheet) }
            )
        }
        ActiveTopSheet.HEALTH -> {
            HealthStatusSheet(
                state = uiState,
                onRefreshHealth = { onEvent(DashboardEvent.TriggerHealthCheckAll) },
                onStopHealthCheck = { onEvent(DashboardEvent.StopHealthCheck) },
                onDismiss = { onEvent(DashboardEvent.DismissTopSheet) }
            )
        }
        ActiveTopSheet.NEARBY_CHOOSER -> {
            NearbyRegionChooserDialog(
                regions = uiState.regions,
                onGpsPermissionGranted = { onEvent(DashboardEvent.ActivateNearbyWithGps) },
                onSelectManualCity = { city -> onEvent(DashboardEvent.SelectManualNearbyCity(city)) },
                onDismiss = { onEvent(DashboardEvent.DismissNearbyPrompt) }
            )
        }
        ActiveTopSheet.NONE -> Unit
    }
}
