package com.pantau.cctv.feature.maproute

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.ui.dashboard.DashboardFilterCategory

/**
 * Adaptive open-source map & 200m corridor route explorer supporting Landscape Two-Pane
 * and Portrait Stacked views on Redmi Pad 2.
 */
@Composable
fun MapRouteScreen(
    state: MapRouteUiState,
    widthSizeClass: WindowWidthSizeClass,
    onEvent: (MapRouteEvent) -> Unit,
    onOpenCorridorCamera: (Camera) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onEvent(MapRouteEvent.CloseScreen)
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("map_route_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { onEvent(MapRouteEvent.CloseScreen) },
                    modifier = Modifier.testTag("map_route_btn_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali"
                    )
                }
                Text(
                    text = "Peta & Koridor Rute CCTV",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (state.savedRoutesCount > 0) {
                    Text(
                        text = "${state.savedRoutesCount} rute tersimpan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            val mapCameras = if (
                state.selectedCategory == DashboardFilterCategory.ALL && state.visibleMapCameras.isEmpty()
            ) {
                state.allCameras
            } else {
                state.visibleMapCameras
            }
            val isExpanded = widthSizeClass == WindowWidthSizeClass.Expanded
            if (isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("map_route_twopane"),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    MapLibreRouteCanvas(
                        allCameras = mapCameras,
                        activeRoute = state.activeRoute,
                        corridorCameras = state.corridorCameras,
                        originPoint = state.originPoint,
                        onCorridorMarkerClick = { camId ->
                            state.allCameras.firstOrNull { it.id == camId }?.let(onOpenCorridorCamera)
                        },
                        onMapLongClick = { pt -> onEvent(MapRouteEvent.SetOriginFromMap(pt)) },
                        modifier = Modifier
                            .weight(0.62f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight()
                    ) {
                        MapRouteControlPanel(
                            state = state,
                            onEvent = onEvent,
                            onOpenCorridorCamera = onOpenCorridorCamera,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("map_route_stacked"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MapLibreRouteCanvas(
                        allCameras = mapCameras,
                        activeRoute = state.activeRoute,
                        corridorCameras = state.corridorCameras,
                        originPoint = state.originPoint,
                        onCorridorMarkerClick = { camId ->
                            state.allCameras.firstOrNull { it.id == camId }?.let(onOpenCorridorCamera)
                        },
                        onMapLongClick = { pt -> onEvent(MapRouteEvent.SetOriginFromMap(pt)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        MapRouteControlPanel(
                            state = state,
                            onEvent = onEvent,
                            onOpenCorridorCamera = onOpenCorridorCamera,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}
