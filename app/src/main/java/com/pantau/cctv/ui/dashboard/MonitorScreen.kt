package com.pantau.cctv.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pantau.cctv.domain.grid.ScreenWidthTier
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Adaptive camera grid monitoring screen with viewport-prioritized thumbnail tracking.
 */
@Composable
fun MonitorScreen(
    state: DashboardUiState,
    columns: Int,
    widthTier: ScreenWidthTier,
    availableWidthDp: Int,
    onEvent: (DashboardEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()

    LaunchedEffect(gridState, state.cameras) {
        snapshotFlow {
            val visibleIndices = gridState.layoutInfo.visibleItemsInfo.map { it.index }
            if (visibleIndices.isEmpty() || state.cameras.isEmpty()) {
                emptyList()
            } else {
                // Header items occupy indices 0..1; camera items start at index 2
                val cameraIndices = visibleIndices
                    .map { it - HEADER_ITEM_COUNT }
                    .filter { it in state.cameras.indices }
                if (cameraIndices.isEmpty()) {
                    state.cameras.take(6).map { it.id }
                } else {
                    val minIdx = (cameraIndices.min() - 2).coerceAtLeast(0)
                    val maxIdx = (cameraIndices.max() + 4).coerceAtMost(state.cameras.lastIndex)
                    (minIdx..maxIdx).map { state.cameras[it].id }
                }
            }
        }
            .distinctUntilChanged()
            .collect { prioritized ->
                onEvent(DashboardEvent.OnVisibleCamerasChanged(prioritized))
            }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = modifier
            .fillMaxSize()
            .testTag("monitor_grid"),
        contentPadding = PaddingValues(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            PantauMonitorHeader(
                state = state,
                columns = columns,
                widthTier = widthTier,
                availableWidthDp = availableWidthDp,
                onSelectDensity = { onEvent(DashboardEvent.SelectDensityMode(it)) }
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            FilterAndSearchBar(state = state, onEvent = onEvent)
        }

        if (state.cameras.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyCameraFilterCard(
                    searchQuery = state.searchQuery,
                    emptyStateFallback = state.emptyStateFallback,
                    onShowFallback = { onEvent(DashboardEvent.ApplyEmptyStateFallback(it)) },
                    onReset = {
                        onEvent(DashboardEvent.SelectCategory(DashboardFilterCategory.ALL))
                        onEvent(DashboardEvent.SelectCity(null))
                        onEvent(DashboardEvent.UpdateSearchQuery(""))
                    },
                    onSyncCatalog = { onEvent(DashboardEvent.RequestCatalogSyncFromEmpty) },
                    onOpenManualAdd = { onEvent(DashboardEvent.RequestManualCameraFromEmpty) }
                )
            }
        } else {
            items(
                items = state.cameras,
                key = { it.id }
            ) { camera ->
                CameraGridCard(
                    camera = camera,
                    thumbnail = state.thumbnails[camera.id],
                    onCardClick = { onEvent(DashboardEvent.OnCameraSelected(camera)) },
                    onToggleFavorite = { onEvent(DashboardEvent.ToggleFavorite(camera.id)) },
                    distanceMeters = state.distanceMetersByCameraId[camera.id]
                )
            }
        }
    }
}

private const val HEADER_ITEM_COUNT = 2
