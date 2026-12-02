package com.pantau.cctv.feature.maproute

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.ui.dashboard.DashboardFilterCategory

/**
 * Adaptive open-source map & 200m corridor route explorer with zoom-scaled camera pins
 * and floating inline live CCTV preview reusing the app's single ExoPlayer instance.
 */
@Composable
fun MapRouteScreen(
    state: MapRouteUiState,
    widthSizeClass: WindowWidthSizeClass,
    onEvent: (MapRouteEvent) -> Unit,
    onOpenCorridorCamera: (Camera) -> Unit,
    modifier: Modifier = Modifier,
    surfaceHost: PlayerSurfaceHost? = null
) {
    BackHandler {
        if (state.previewState != null) onEvent(MapRouteEvent.DismissCameraPreview)
        else onEvent(MapRouteEvent.CloseScreen)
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
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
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
            ) state.allCameras else state.visibleMapCameras
            val catalogLookup = remember(state.allCameras) { state.allCameras.associateBy { it.id } }
            val activePreview = state.previewState
            val openFullPlayerFromPreview: (Camera) -> Unit = { cam ->
                onEvent(MapRouteEvent.PrepareOpenFullPlayer)
                onOpenCorridorCamera(cam)
            }

            if (widthSizeClass == WindowWidthSizeClass.Expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("map_route_twopane"),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight()
                    ) {
                        MapLibreRouteCanvas(
                            allCameras = mapCameras,
                            cameraCatalogLookup = catalogLookup,
                            activeRoute = state.activeRoute,
                            corridorCameras = state.corridorCameras,
                            selectedPreviewCamera = activePreview?.activeCamera,
                            focusTarget = state.mapFocusPoint,
                            focusZoom = state.mapFocusZoom,
                            focusSequence = state.mapFocusSequence,
                            onMapCameraTap = { res -> onEvent(MapRouteEvent.SelectMapPin(res)) },
                            onMapLongClick = { pt -> onEvent(MapRouteEvent.SetOriginFromMap(pt)) },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                        )
                        if (activePreview != null) {
                            MapCameraPreviewCard(
                                preview = activePreview,
                                surfaceHost = surfaceHost,
                                onToggleMute = { onEvent(MapRouteEvent.TogglePreviewMute) },
                                onRetry = { onEvent(MapRouteEvent.RetryPreviewStream) },
                                onOpenFullscreen = { openFullPlayerFromPreview(activePreview.activeCamera) },
                                onPreviousStacked = { onEvent(MapRouteEvent.PreviousStackedPreview) },
                                onNextStacked = { onEvent(MapRouteEvent.NextStackedPreview) },
                                onDismiss = { onEvent(MapRouteEvent.DismissCameraPreview) },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .widthIn(max = 500.dp)
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .weight(0.42f)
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
                        cameraCatalogLookup = catalogLookup,
                        activeRoute = state.activeRoute,
                        corridorCameras = state.corridorCameras,
                        selectedPreviewCamera = activePreview?.activeCamera,
                        focusTarget = state.mapFocusPoint,
                        focusZoom = state.mapFocusZoom,
                        focusSequence = state.mapFocusSequence,
                        onMapCameraTap = { res -> onEvent(MapRouteEvent.SelectMapPin(res)) },
                        onMapLongClick = { pt -> onEvent(MapRouteEvent.SetOriginFromMap(pt)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (activePreview != null) 260.dp else 330.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    if (activePreview != null) {
                        MapCameraPreviewCard(
                            preview = activePreview,
                            surfaceHost = surfaceHost,
                            onToggleMute = { onEvent(MapRouteEvent.TogglePreviewMute) },
                            onRetry = { onEvent(MapRouteEvent.RetryPreviewStream) },
                            onOpenFullscreen = { openFullPlayerFromPreview(activePreview.activeCamera) },
                            onPreviousStacked = { onEvent(MapRouteEvent.PreviousStackedPreview) },
                            onNextStacked = { onEvent(MapRouteEvent.NextStackedPreview) },
                            onDismiss = { onEvent(MapRouteEvent.DismissCameraPreview) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp,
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
