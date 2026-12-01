package com.pantau.cctv.ui.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pantau.cctv.domain.grid.AdaptiveGridColumnCalculator
import com.pantau.cctv.ui.dashboard.ActiveTopSheet
import com.pantau.cctv.ui.dashboard.CameraPreviewDialog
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
 * Root adaptive application shell connecting [DashboardViewModel] state to all primary tabs.
 */
@Composable
fun PantauApp(
    windowSizeClass: WindowSizeClass,
    viewModel: DashboardViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AdaptiveScaffold(
        widthSizeClass = windowSizeClass.widthSizeClass,
        selectedTab = uiState.selectedTab,
        onSelectTab = { tab -> viewModel.onEvent(DashboardEvent.SelectTab(tab)) },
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
                        viewModel.onEvent(DashboardEvent.OpenTopSheet(sheet))
                    }
                )

                val message = uiState.statusMessage
                if (message != null) {
                    StatusMessageBanner(
                        message = message,
                        onDismiss = { viewModel.onEvent(DashboardEvent.DismissStatusMessage) }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                when (uiState.selectedTab) {
                    PantauNavTab.HOME -> {
                        HomeScreen(
                            state = uiState,
                            onEvent = viewModel::onEvent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PantauNavTab.MONITOR -> {
                        MonitorScreen(
                            state = uiState,
                            columns = columns,
                            widthTier = widthTier,
                            availableWidthDp = availableWidthDp,
                            onEvent = viewModel::onEvent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PantauNavTab.LIST -> {
                        DirectoryListScreen(
                            state = uiState,
                            onEvent = viewModel::onEvent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PantauNavTab.SNAPSHOTS, PantauNavTab.MORE -> {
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

    DashboardSheetHost(uiState = uiState, onEvent = viewModel::onEvent)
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
                    onEvent(DashboardEvent.DismissTopSheet)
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

    val previewCam = uiState.selectedCameraPreview
    if (previewCam != null) {
        val livePreview = uiState.cameras.firstOrNull { it.id == previewCam.id }
            ?: uiState.favoriteCameras.firstOrNull { it.id == previewCam.id }
            ?: uiState.watchHistory.firstOrNull { it.id == previewCam.id }
            ?: previewCam
        CameraPreviewDialog(
            camera = livePreview,
            thumbnail = uiState.thumbnails[livePreview.id],
            onToggleFavorite = { onEvent(DashboardEvent.ToggleFavorite(livePreview.id)) },
            onDismiss = { onEvent(DashboardEvent.DismissCameraPreview) }
        )
    }
}

@Composable
private fun StatusMessageBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("status_message_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        }
    }
}

@Composable
private fun TabFoundationSection(
    tab: PantauNavTab,
    widthTierLabel: String,
    columns: Int,
    availableWidthDp: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 12.dp)
            .testTag("tab_foundation_${tab.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = tab.label,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "Layar ${tab.label}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = tab.subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Konfigurasi layar aktif: $widthTierLabel (${availableWidthDp}dp) · $columns kolom.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
