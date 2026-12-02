package com.pantau.cctv.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Adaptive YouTube-style live video screen supporting Landscape Two-Pane, Portrait Stacked,
 * immersive Fullscreen, and clean Picture-in-Picture rendering.
 */
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    widthSizeClass: WindowWidthSizeClass,
    isInPictureInPictureMode: Boolean,
    surfaceHost: PlayerSurfaceHost,
    onRequestPip: () -> Unit,
    onEvent: (PlayerEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCamera = state.activeCamera ?: return
    var controlsVisible by remember(activeCamera.id) { mutableStateOf(true) }

    LaunchedEffect(controlsVisible, state.isPlaying, state.isBuffering, state.error, state.isQualityDialogOpen) {
        if (controlsVisible && state.isPlaying && !state.isBuffering && state.error == null && !state.isQualityDialogOpen) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    BackHandler(enabled = !isInPictureInPictureMode) {
        if (state.isFullscreen) {
            onEvent(PlayerEvent.ToggleFullscreen)
        } else {
            onEvent(PlayerEvent.ClosePlayer)
        }
    }

    FullscreenSystemBarsEffect(isFullscreen = state.isFullscreen && !isInPictureInPictureMode)

    if (isInPictureInPictureMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("player_pip_surface")
        ) {
            PlayerSurfaceBox(
                surfaceHost = surfaceHost,
                isStillStreamMode = state.isStillStreamMode,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    if (state.isFullscreen) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("player_fullscreen_container")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { controlsVisible = !controlsVisible }
        ) {
            PlayerSurfaceBox(
                surfaceHost = surfaceHost,
                isStillStreamMode = state.isStillStreamMode,
                modifier = Modifier.fillMaxSize()
            )
            PlayerOverlayControls(
                state = state,
                controlsVisible = controlsVisible,
                onRequestPip = onRequestPip,
                onEvent = onEvent
            )
        }
    } else {
        Surface(
            modifier = modifier
                .fillMaxSize()
                .testTag("player_screen"),
            color = MaterialTheme.colorScheme.background
        ) {
            val isExpandedTwoPane = widthSizeClass == WindowWidthSizeClass.Expanded
            if (isExpandedTwoPane) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp)
                        .testTag("player_layout_twopane"),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.68f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        VideoStageCard(
                            state = state,
                            controlsVisible = controlsVisible,
                            surfaceHost = surfaceHost,
                            onToggleControls = { controlsVisible = !controlsVisible },
                            onRequestPip = onRequestPip,
                            onEvent = onEvent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .aspectRatio(16f / 9f)
                        )
                        PlayerCameraDetailCard(
                            camera = activeCamera,
                            harvesterSuspended = state.harvesterSuspended,
                            qualitySnapshot = state.qualitySnapshot,
                            statusMessage = state.statusMessage,
                            onToggleFavorite = { onEvent(PlayerEvent.ToggleFavoriteActiveCamera) },
                            onDismissStatus = { onEvent(PlayerEvent.DismissStatusMessage) }
                        )
                    }
                    OtherCamerasPanel(
                        cameras = state.playlist,
                        activeCameraId = activeCamera.id,
                        onSelectCamera = { onEvent(PlayerEvent.SwitchCamera(it)) },
                        modifier = Modifier
                            .weight(0.32f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(14.dp)
                        .testTag("player_layout_stacked")
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        VideoStageCard(
                            state = state,
                            controlsVisible = controlsVisible,
                            surfaceHost = surfaceHost,
                            onToggleControls = { controlsVisible = !controlsVisible },
                            onRequestPip = onRequestPip,
                            onEvent = onEvent,
                            modifier = Modifier
                                .widthIn(max = 640.dp)
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    PlayerCameraDetailCard(
                        camera = activeCamera,
                        harvesterSuspended = state.harvesterSuspended,
                        qualitySnapshot = state.qualitySnapshot,
                        statusMessage = state.statusMessage,
                        onToggleFavorite = { onEvent(PlayerEvent.ToggleFavoriteActiveCamera) },
                        onDismissStatus = { onEvent(PlayerEvent.DismissStatusMessage) }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OtherCamerasPanel(
                        cameras = state.playlist,
                        activeCameraId = activeCamera.id,
                        onSelectCamera = { onEvent(PlayerEvent.SwitchCamera(it)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        }
    }

    if (state.isQualityDialogOpen) {
        QualitySelectionDialog(
            snapshot = state.qualitySnapshot,
            onSelectTier = { onEvent(PlayerEvent.SelectQuality(it)) },
            onDismiss = { onEvent(PlayerEvent.DismissQualityDialog) }
        )
    }
}

@Composable
private fun VideoStageCard(
    state: PlayerUiState,
    controlsVisible: Boolean,
    surfaceHost: PlayerSurfaceHost,
    onToggleControls: () -> Unit,
    onRequestPip: () -> Unit,
    onEvent: (PlayerEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .testTag("player_video_stage")
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggleControls
            )
    ) {
        PlayerSurfaceBox(
            surfaceHost = surfaceHost,
            isStillStreamMode = state.isStillStreamMode,
            modifier = Modifier.fillMaxSize()
        )
        PlayerOverlayControls(
            state = state,
            controlsVisible = controlsVisible,
            onRequestPip = onRequestPip,
            onEvent = onEvent
        )
    }
}
