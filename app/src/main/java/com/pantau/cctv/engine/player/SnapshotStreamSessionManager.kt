package com.pantau.cctv.engine.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import java.io.IOException
import java.security.cert.CertPathValidatorException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Power-efficient auto-refreshing HTTP frame viewer for SNAPSHOT and MJPEG cameras.
 * Fetches 1 fresh frame every ~3.5s via OkHttp (with custom Referer/UA headers and standard TLS verification).
 */
internal class SnapshotStreamSessionManager(
    baseOkHttpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger
) {
    private val client: OkHttpClient = baseOkHttpClient.newBuilder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private val _imageBitmap = MutableStateFlow<ImageBitmap?>(null)
    val imageBitmap: StateFlow<ImageBitmap?> = _imageBitmap.asStateFlow()

    private val currentBitmapRef = AtomicReference<Bitmap?>(null)
    private var activeCamera: Camera? = null
    private var pollingJob: Job? = null
    private var isPaused: Boolean = false

    fun start(
        camera: Camera,
        onStateUpdate: (isBuffering: Boolean, isPlaying: Boolean, resolution: String?, error: PlayerErrorState?) -> Unit
    ) {
        stopInternal(clearImage = true)
        activeCamera = camera
        isPaused = false
        launchPollLoop(camera, onStateUpdate)
    }

    fun pause(onPaused: () -> Unit) {
        isPaused = true
        pollingJob?.cancel()
        pollingJob = null
        onPaused()
    }

    fun resume(
        onStateUpdate: (isBuffering: Boolean, isPlaying: Boolean, resolution: String?, error: PlayerErrorState?) -> Unit
    ) {
        val cam = activeCamera ?: return
        isPaused = false
        launchPollLoop(cam, onStateUpdate)
    }

    fun retry(
        onStateUpdate: (isBuffering: Boolean, isPlaying: Boolean, resolution: String?, error: PlayerErrorState?) -> Unit
    ) {
        val cam = activeCamera ?: return
        isPaused = false
        launchPollLoop(cam, onStateUpdate)
    }

    fun stop() {
        activeCamera = null
        isPaused = false
        stopInternal(clearImage = true)
    }

    fun currentStillBitmap(): Bitmap? {
        return currentBitmapRef.get()?.takeIf { !it.isRecycled }
    }

    private fun stopInternal(clearImage: Boolean) {
        pollingJob?.cancel()
        pollingJob = null
        if (clearImage) {
            _imageBitmap.value = null
            currentBitmapRef.getAndSet(null)
        }
    }

    private fun launchPollLoop(
        camera: Camera,
        onStateUpdate: (isBuffering: Boolean, isPlaying: Boolean, resolution: String?, error: PlayerErrorState?) -> Unit
    ) {
        pollingJob?.cancel()
        pollingJob = scope.launch(dispatcherProvider.io) {
            var isFirstFrame = true
            while (isActive && !isPaused) {
                if (isFirstFrame) {
                    withContext(dispatcherProvider.main) {
                        onStateUpdate(true, false, null, null)
                    }
                }
                val result = fetchFrameBitmap(camera)
                result.fold(
                    onSuccess = { bmp ->
                        val resLabel = "${bmp.width}x${bmp.height}"
                        currentBitmapRef.set(bmp)
                        _imageBitmap.value = bmp.asImageBitmap()
                        isFirstFrame = false
                        withContext(dispatcherProvider.main) {
                            onStateUpdate(false, true, resLabel, null)
                        }
                    },
                    onFailure = { err ->
                        val mapped = mapFetchError(err)
                        logger.warn(TAG, "Snapshot/MJPEG frame error for ${camera.id}: ${mapped.detail}", err)
                        withContext(dispatcherProvider.main) {
                            onStateUpdate(false, false, null, mapped)
                        }
                        return@launch
                    }
                )
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun fetchFrameBitmap(camera: Camera): Result<Bitmap> {
        val targetUrl = camera.snapshotUrl?.takeIf { it.isNotBlank() && camera.protocol == StreamProtocol.SNAPSHOT }
            ?: camera.streamUrl.ifBlank { camera.snapshotUrl.orEmpty() }
        val resolved = CameraHttpHeadersResolver.resolve(camera)
        val reqBuilder = Request.Builder()
            .url(targetUrl)
            .header("User-Agent", resolved.userAgent)
            .header("Accept", "image/*,multipart/x-mixed-replace,*/*")
        resolved.referer?.let { reqBuilder.header("Referer", it) }

        return try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(IOException("Server mengembalikan HTTP ${response.code}"))
                }
                val body = response.body ?: return Result.failure(IOException("Respons frame kosong"))
                val ct = response.header("Content-Type").orEmpty().lowercase()
                val bytes = if (camera.protocol == StreamProtocol.MJPEG || ct.contains("multipart")) {
                    body.byteStream().use { MjpegFrameDecoder.readSingleJpegFrame(it) }
                } else {
                    body.bytes()
                }
                if (bytes == null || bytes.isEmpty()) {
                    return Result.failure(IOException("Tidak dapat mendekode frame gambar"))
                }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: return Result.failure(IOException("Format frame JPEG/PNG tidak valid"))
                Result.success(bitmap)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapFetchError(err: Throwable): PlayerErrorState {
        val detail = when {
            err is SSLHandshakeException || err.cause is CertPathValidatorException || err is SSLException ->
                "Sertifikat keamanan (TLS/SSL) portal tidak valid atau kedaluwarsa."
            else -> err.message ?: "Gagal memuat frame gambar CCTV."
        }
        return PlayerErrorState(title = "Gagal memuat pratinjau langsung", detail = detail)
    }

    companion object {
        private const val TAG = "SnapshotStreamSession"
        private const val POLL_INTERVAL_MS = 3_500L

        fun isStillProtocol(camera: Camera): Boolean =
            camera.protocol == StreamProtocol.SNAPSHOT || camera.protocol == StreamProtocol.MJPEG

        fun stillQualitySnapshot(camera: Camera, resolution: String?): StreamQualitySnapshot {
            val label = if (resolution != null) {
                "${camera.protocol.name} $resolution · Auto-Refresh"
            } else {
                "${camera.protocol.name} · Auto-Refresh"
            }
            return StreamQualitySnapshot(
                selectedTier = QualityTier.AUTO,
                options = listOf(QualityOptionUi(QualityTier.AUTO, label, "Refresh hemat daya tiap 3.5 detik", true, true)),
                activeResolutionLabel = label,
                isSingleBitrate = true
            )
        }
    }
}
