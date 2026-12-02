package com.pantau.cctv.engine.player

import android.content.Context
import android.graphics.Bitmap
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.ImageBitmap
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Singleton media controller enforcing <= 1 ExoPlayer instance for HLS while routing
 * SNAPSHOT/MJPEG cameras cleanly to [SnapshotStreamSessionManager] with instant harvester yield.
 */
@OptIn(UnstableApi::class)
class SingleActivePlayerController(
    context: Context,
    baseOkHttpClient: OkHttpClient,
    private val harvester: StaggeredSequentialHarvester,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger
) : ActivePlayerController {

    private val appContext = context.applicationContext
    private val mainScope = CoroutineScope(SupervisorJob() + dispatcherProvider.main)
    private val headerInterceptor = DynamicCameraHeaderInterceptor()
    private val playerOkHttpClient = baseOkHttpClient.newBuilder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(headerInterceptor)
        .build()

    private val snapshotSession = SnapshotStreamSessionManager(baseOkHttpClient, mainScope, dispatcherProvider, logger)
    val stillImageFrame: StateFlow<ImageBitmap?> get() = snapshotSession.imageBitmap

    private var exoPlayer: ExoPlayer? = null
    private var attachedViewRef: WeakReference<PlayerView>? = null
    private val activePlayerCount = AtomicInteger(0)

    private val _state = MutableStateFlow(PlayerEngineState())
    override val state: StateFlow<PlayerEngineState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { it.copy(isBuffering = playbackState == Player.STATE_BUFFERING) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val player = exoPlayer ?: return
            val cur = _state.value
            val snap = HlsQualityTrackManager.inspectCurrentTracks(player, cur.qualitySnapshot.selectedTier, cur.videoHeightHint)
            _state.update { it.copy(qualitySnapshot = snap) }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.height <= 0) return
            val player = exoPlayer ?: return
            _state.update { cur ->
                val updated = HlsQualityTrackManager.inspectCurrentTracks(player, cur.qualitySnapshot.selectedTier, videoSize.height)
                cur.copy(videoHeightHint = videoSize.height, qualitySnapshot = updated)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            logger.warn(TAG, "ExoPlayer playback error (${error.errorCodeName}): ${error.message}", error)
            _state.update { it.copy(isPlaying = false, isBuffering = false, error = PlayerErrorMapper.map(error)) }
        }
    }

    override fun startSession(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
        beginPlaybackState(camera = camera, playlist = playlist, tier = initialQuality, initialMuted = false, inlinePreview = false)
    }

    override fun startInlinePreview(camera: Camera, playlist: List<Camera>, initialQuality: QualityTier) {
        beginPlaybackState(camera = camera, playlist = playlist, tier = initialQuality, initialMuted = true, inlinePreview = true)
    }

    override fun switchCamera(camera: Camera) {
        val current = _state.value
        val currentPlaylist = current.playlist
        val playlist = if (currentPlaylist.any { it.id == camera.id }) currentPlaylist else listOf(camera) + currentPlaylist
        beginPlaybackState(camera, playlist, current.qualitySnapshot.selectedTier, current.isMuted, current.isInlinePreview)
    }

    private fun beginPlaybackState(
        camera: Camera,
        playlist: List<Camera>,
        tier: QualityTier,
        initialMuted: Boolean,
        inlinePreview: Boolean
    ) {
        harvester.suspendForPlayer()
        val stillMode = SnapshotStreamSessionManager.isStillProtocol(camera)
        _state.update {
            it.copy(
                activeCamera = camera,
                playlist = playlist,
                isSessionActive = true,
                isInlinePreview = inlinePreview,
                isStillStreamMode = stillMode,
                isBuffering = true,
                isMuted = initialMuted,
                videoHeightHint = parseHintHeight(camera.nativeResolution),
                qualitySnapshot = if (stillMode) {
                    SnapshotStreamSessionManager.stillQualitySnapshot(camera, null)
                } else {
                    StreamQualitySnapshot(selectedTier = tier)
                },
                error = null
            )
        }
        mainScope.launch { launchActiveMedia(camera, tier, initialMuted) }
    }

    override fun selectQuality(tier: QualityTier) {
        if (_state.value.isStillStreamMode) return
        mainScope.launch {
            val player = exoPlayer ?: return@launch
            val snapshot = HlsQualityTrackManager.applyTierToPlayer(player, tier, _state.value.videoHeightHint)
            _state.update { it.copy(qualitySnapshot = snapshot) }
        }
    }

    override fun togglePlayPause() {
        val currentCam = _state.value.activeCamera ?: return
        if (_state.value.isStillStreamMode) {
            if (_state.value.isPlaying) {
                snapshotSession.pause { _state.update { it.copy(isPlaying = false, isBuffering = false) } }
            } else {
                snapshotSession.resume { buf, play, res, err -> updateStillState(currentCam, buf, play, res, err) }
            }
            return
        }
        mainScope.launch {
            val player = exoPlayer ?: return@launch
            if (player.isPlaying || player.playWhenReady) player.pause()
            else {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    override fun toggleMute() {
        mainScope.launch {
            val nextMuted = !_state.value.isMuted
            exoPlayer?.volume = if (nextMuted) 0f else 1f
            _state.update { it.copy(isMuted = nextMuted) }
        }
    }

    override fun retry() {
        val currentCam = _state.value.activeCamera ?: return
        val currentTier = _state.value.qualitySnapshot.selectedTier
        val muted = _state.value.isMuted
        _state.update { it.copy(isBuffering = true, error = null) }
        if (_state.value.isStillStreamMode) {
            snapshotSession.retry { buf, play, res, err -> updateStillState(currentCam, buf, play, res, err) }
            return
        }
        mainScope.launch { prepareMediaOnMain(currentCam, currentTier, muted) }
    }

    override fun pauseOrReleaseOnBackground(inPictureInPictureMode: Boolean) {
        if (!inPictureInPictureMode && _state.value.isSessionActive) {
            logger.info(TAG, "Releasing active player session on background exit (non-PiP)")
            closeSession()
        }
    }

    override fun closeSession() {
        _state.update { PlayerEngineState() }
        snapshotSession.stop()
        mainScope.launch {
            releasePlayerOnMain()
            harvester.resumeAfterPlayer()
        }
    }

    fun bindPlayerView(playerView: PlayerView) {
        mainScope.launch {
            attachedViewRef = WeakReference(playerView)
            playerView.player = exoPlayer
        }
    }

    fun unbindPlayerView(playerView: PlayerView) {
        if (attachedViewRef?.get() === playerView) {
            playerView.player = null
            attachedViewRef = null
        }
    }

    fun currentSurfaceView(): SurfaceView? = attachedViewRef?.get()?.videoSurfaceView as? SurfaceView
    fun currentStillBitmap(): Bitmap? = snapshotSession.currentStillBitmap()
    fun currentActiveInstanceCount(): Int = activePlayerCount.get()

    private fun launchActiveMedia(camera: Camera, initialQuality: QualityTier, initialMuted: Boolean) {
        if (SnapshotStreamSessionManager.isStillProtocol(camera)) {
            releasePlayerOnMain()
            snapshotSession.start(camera) { buf, play, res, err -> updateStillState(camera, buf, play, res, err) }
        } else {
            snapshotSession.stop()
            prepareMediaOnMain(camera, initialQuality, initialMuted)
        }
    }

    private fun updateStillState(cam: Camera, buffering: Boolean, playing: Boolean, resolution: String?, error: PlayerErrorState?) {
        _state.update { cur ->
            if (cur.activeCamera?.id != cam.id) cur
            else cur.copy(
                isBuffering = buffering,
                isPlaying = playing,
                qualitySnapshot = SnapshotStreamSessionManager.stillQualitySnapshot(cam, resolution),
                error = error
            )
        }
    }

    private fun prepareMediaOnMain(camera: Camera, initialQuality: QualityTier?, initialMuted: Boolean) {
        val player = getOrCreatePlayerOnMain()
        player.volume = if (initialMuted) 0f else 1f
        headerInterceptor.updateHeaders(CameraHttpHeadersResolver.resolve(camera))
        if (initialQuality != null) HlsQualityTrackManager.applyTierToPlayer(player, initialQuality, parseHintHeight(camera.nativeResolution))
        val uri = camera.streamUrl.ifBlank { camera.snapshotUrl.orEmpty() }
        val itemBuilder = MediaItem.Builder().setUri(uri)
        if (camera.protocol == StreamProtocol.HLS || uri.contains(".m3u8", ignoreCase = true)) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        player.setMediaItem(itemBuilder.build())
        player.playWhenReady = true
        player.prepare()
    }

    private fun getOrCreatePlayerOnMain(): ExoPlayer {
        exoPlayer?.let { return it }
        val mediaSourceFactory = DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(OkHttpDataSource.Factory(playerOkHttpClient))
        val created = ExoPlayer.Builder(appContext).setMediaSourceFactory(mediaSourceFactory).build().apply {
            addListener(playerListener)
            volume = if (_state.value.isMuted) 0f else 1f
        }
        exoPlayer = created
        val count = activePlayerCount.incrementAndGet()
        logger.info(TAG, "Created single ExoPlayer instance (activeCount=$count)")
        attachedViewRef?.get()?.player = created
        return created
    }

    private fun releasePlayerOnMain() {
        attachedViewRef?.get()?.player = null
        val existing = exoPlayer ?: return headerInterceptor.clear()
        existing.removeListener(playerListener)
        existing.stop()
        existing.clearMediaItems()
        existing.release()
        exoPlayer = null
        activePlayerCount.decrementAndGet().coerceAtLeast(0)
        logger.info(TAG, "Released ExoPlayer deterministically")
        headerInterceptor.clear()
    }

    private fun parseHintHeight(raw: String?): Int = raw?.substringAfter('x', "")?.trim()?.toIntOrNull() ?: 0

    companion object {
        private const val TAG = "SingleActivePlayer"
    }
}
