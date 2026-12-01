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
import com.pantau.cctv.feature.player.PlayerEvent
import com.pantau.cctv.feature.player.PlayerScreen
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.feature.snapshots.SnapshotsScreen
import com.pantau.cctv.feature.snapshots.SnapshotsViewModel
import com.pantau.cctv.ui.dashboard.ActiveTopSheet
import com.pantau.cctv.ui.dashboard.DashboardEvent
import com.pantau.cctv.ui.dashboard.DashboardUiState
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import com.pantau.cctv.ui.dashboard.DirectoryListScreen
import com.pantau.cctv.ui.dashboard.HealthStatusSheet
import com.pantau.cctv.ui.dashboard.HomeScreen
import com.pantau.cctv.ui.dashboard.HookInfoDialog
import com.pantau.cctv.ui.dashboard.MonitorScreen
import com.pantau.cctv.ui.dashboard.WatchHistorySheet
import com.pantau.cctv.ui.navigation.AdaptiveScaffold
import com.pantau.cctv.ui.navigation.PantauNavTab

/**
 * Root adaptive application shell routing between Dashboard tabs, Snapshots gallery,
 * and the YouTube-style live [PlayerScreen] with full Picture-in-Picture support.
 */
@Composable
fun PantauApp(
    windowSizeClass: WindowSizeClass,
    viewModel: DashboardViewModel,
    playerViewModel: PlayerViewModel,
    snapshotsViewModel: SnapshotsViewModel,
    surfaceHost: PlayerSurfaceHost,
    isInPictureInPictureMode: Boolean = false,
    onRequestPip: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val snapshotsState by snapshotsViewModel.uiState.collectAsStateWithLifecycle()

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

    val dispatchDashboardEvent: (DashboardEvent) -> Unit = { event ->
        if (event is DashboardEvent.OnCameraSelected) {
            viewModel.onEvent(DashboardEvent.DismissTopSheet)
            playerViewModel.onEvent(PlayerEvent.OpenCamera(camera = event.camera))
        } else {
            viewModel.onEvent(event)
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
                        val sheet = when (action) {
                            QuickShortcutAction.ROUTE_MAP -> ActiveTopSheet.ROUTE_MAP_HOOK
                            QuickShortcutAction.HISTORY -> ActiveTopSheet.HISTORY
                            QuickShortcutAction.HEALTH -> ActiveTopSheet.HEALTH
                        }
                        dispatchDashboardEvent(DashboardEvent.OpenTopSheet(sheet))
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
                        TabFoundationSection(
                            tab = uiState.selectedTab,
                            widthTierLabel = widthTier.displayLabel,
                            columns = columns,
                            availableWidthDp = availableWidthDp,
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
                onSelectCamera = { cam ->
                    onEvent(DashboardEvent.OnCameraSelected(cam))
                },
                onClearHistory = { onEvent(DashboardEvent.ClearWatchHistory) },
                onDismiss = { onEvent(DashboardEvent.DismissTopSheet) }
            )
        }
        ActiveTopSheet.HEALTH -> {
            HealthStatusSheet(
                state = uiState,
                onRefreshHealth = { onEvent(DashboardEvent.TriggerHealthCheckAll) },
                onDismiss = { onEvent(DashboardEvent.DismissTopSheet) }
            )
        }
        ActiveTopSheet.ROUTE_MAP_HOOK -> {
            HookInfoDialog(
                title = QuickShortcutAction.ROUTE_MAP.title,
                message = QuickShortcutAction.ROUTE_MAP.description,
                onDismiss = { onEvent(DashboardEvent.DismissTopSheet) }
            )
        }
        ActiveTopSheet.NEARBY_HOOK -> {
            HookInfoDialog(
                title = "Kamera Sekitar Saya",
                message = "Deteksi lokasi FusedLocation & filter radius kamera terdekat akan aktif pada Fase 5.",
                onDismiss = { onEvent(DashboardEvent.DismissTopSheet) }
            )
        }
        ActiveTopSheet.NONE -> Unit
    }
}
