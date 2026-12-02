package com.pantau.cctv.feature.snapshots

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.SnapshotRecord
import com.pantau.cctv.engine.player.SingleActivePlayerController
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Testable contract for capturing the active live video frame into a persisted [SnapshotRecord].
 */
fun interface ActiveFrameSnapshotCapturer {
    suspend fun captureActiveFrame(camera: Camera): AppResult<SnapshotRecord>
}

/**
 * Captures frames from an active Media3 SurfaceView via PixelCopy, applies the PantauID watermark,
 * and saves the resulting image to MediaStore + Room without touching any @Composable layer.
 */
class SnapshotCaptureEngine(
    private val playerController: SingleActivePlayerController,
    private val snapshotRepository: SnapshotRepository,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ActiveFrameSnapshotCapturer {
    private val mainHandler = Handler(Looper.getMainLooper())

    override suspend fun captureActiveFrame(camera: Camera): AppResult<SnapshotRecord> {
        val capturedAt = clockMs()
        val rawBitmap = captureStillBitmapOrSurface()
        if (rawBitmap is AppResult.Failure) {
            return rawBitmap
        }
        val source = (rawBitmap as AppResult.Success).value

        val watermarked = try {
            withContext(dispatcherProvider.default) {
                WatermarkBitmapRenderer.renderWatermark(
                    source = source,
                    cameraName = camera.name,
                    city = camera.city,
                    capturedAtMs = capturedAt
                )
            }
        } catch (e: Exception) {
            logger.error(TAG, "Watermark rendering failed", e)
            return AppResult.Failure(AppError.Database("Gagal memberi watermark pada jepretan", e))
        } finally {
            source.recycle()
        }

        return try {
            snapshotRepository.saveCapturedImage(
                camera = camera,
                capturedAtMs = capturedAt
            ) { output ->
                watermarked.compress(Bitmap.CompressFormat.JPEG, 92, output)
            }
        } finally {
            watermarked.recycle()
        }
    }

    private suspend fun captureStillBitmapOrSurface(): AppResult<Bitmap> {
        val still = playerController.currentStillBitmap()
        if (still != null && !still.isRecycled) {
            val copy = still.copy(Bitmap.Config.ARGB_8888, true)
            if (copy != null) {
                return AppResult.Success(copy)
            }
        }
        return captureSurfaceBitmap()
    }

    private suspend fun captureSurfaceBitmap(): AppResult<Bitmap> =
        withContext(dispatcherProvider.main) {
            val surfaceView = playerController.currentSurfaceView()
            if (surfaceView == null ||
                !surfaceView.isAttachedToWindow ||
                !surfaceView.holder.surface.isValid ||
                surfaceView.width <= 0 ||
                surfaceView.height <= 0
            ) {
                return@withContext AppResult.Failure(
                    AppError.Validation("Layar video belum siap dijepret. Tunggu hingga frame live tampil.")
                )
            }

            requestPixelCopy(surfaceView)
        }

    private suspend fun requestPixelCopy(surfaceView: SurfaceView): AppResult<Bitmap> {
        val width = surfaceView.width
        val height = surfaceView.height
        val targetBitmap = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            logger.error(TAG, "OOM allocating snapshot bitmap (${width}x$height)", e)
            return AppResult.Failure(AppError.Database("Memori tidak cukup untuk mengambil jepretan.", e))
        }

        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation {
                if (!targetBitmap.isRecycled) {
                    targetBitmap.recycle()
                }
            }

            try {
                PixelCopy.request(
                    surfaceView,
                    targetBitmap,
                    { copyResult ->
                        if (!continuation.isActive) {
                            if (!targetBitmap.isRecycled) targetBitmap.recycle()
                            return@request
                        }
                        if (copyResult == PixelCopy.SUCCESS) {
                            continuation.resume(AppResult.Success(targetBitmap))
                        } else {
                            if (!targetBitmap.isRecycled) targetBitmap.recycle()
                            logger.warn(TAG, "PixelCopy failed with code=$copyResult")
                            continuation.resume(
                                AppResult.Failure(
                                    AppError.Validation(
                                        "Frame video belum tersedia untuk dijepret (kode $copyResult)."
                                    )
                                )
                            )
                        }
                    },
                    mainHandler
                )
            } catch (e: Exception) {
                if (!targetBitmap.isRecycled) targetBitmap.recycle()
                logger.error(TAG, "PixelCopy threw exception", e)
                if (continuation.isActive) {
                    continuation.resume(
                        AppResult.Failure(AppError.Validation("Surface video tidak siap: ${e.message}", e))
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "SnapshotCaptureEngine"
    }
}
