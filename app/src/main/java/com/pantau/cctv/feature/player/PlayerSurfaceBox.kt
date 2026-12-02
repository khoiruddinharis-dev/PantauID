package com.pantau.cctv.feature.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val EmptyStillFrameFlow: StateFlow<ImageBitmap?> = MutableStateFlow(null)

/**
 * Callback interface hiding [SingleActivePlayerController] details from Composables.
 */
interface PlayerSurfaceHost {
    val stillFrame: StateFlow<ImageBitmap?> get() = EmptyStillFrameFlow
    fun bindView(playerView: PlayerView)
    fun unbindView(playerView: PlayerView)
}

/**
 * Adaptive stage hosting either a Media3 [PlayerView] (for HLS) or a periodic still/MJPEG [Image] canvas.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerSurfaceBox(
    surfaceHost: PlayerSurfaceHost,
    modifier: Modifier = Modifier,
    isStillStreamMode: Boolean = false
) {
    val stillFrame by surfaceHost.stillFrame.collectAsStateWithLifecycle()

    if (isStillStreamMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.Black)
                .testTag("player_snapshot_viewer"),
            contentAlignment = Alignment.Center
        ) {
            stillFrame?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = "Siaran snapshot / MJPEG langsung",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        return
    }

    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                keepScreenOn = true
                setShutterBackgroundColor(Color.BLACK)
                surfaceHost.bindView(this)
            }
        },
        update = { view ->
            surfaceHost.bindView(view)
        },
        onRelease = { view ->
            surfaceHost.unbindView(view)
        },
        modifier = modifier.testTag("player_surface_view")
    )
}

@Composable
internal fun FullscreenSystemBarsEffect(isFullscreen: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, isFullscreen) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
