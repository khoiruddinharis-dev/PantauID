package com.pantau.cctv.engine.thumbnail

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.engine.player.MjpegFrameDecoder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.coroutines.coroutineContext

/**
 * Memory-safe 1-frame extractor supporting Snapshot URLs and HLS (.m3u8) lowest-bandwidth variants.
 */
class SingleFrameExtractor(
    okHttpClient: OkHttpClient,
    private val tempDir: File,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : FrameExtractor {

    private val client: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    override suspend fun extractToWebp(
        camera: Camera,
        targetFile: File
    ): AppResult<ThumbnailExtractionOutcome> = withContext(dispatcherProvider.io) {
        coroutineContext.ensureActive()
        val snapshotSource = camera.snapshotUrl?.takeIf { it.isNotBlank() }
        return@withContext if (camera.protocol == StreamProtocol.SNAPSHOT ||
            camera.protocol == StreamProtocol.MJPEG ||
            snapshotSource != null
        ) {
            extractSnapshot(camera, snapshotSource ?: camera.streamUrl, targetFile)
        } else {
            extractHlsKeyframe(camera, targetFile)
        }
    }

    private suspend fun extractSnapshot(
        camera: Camera,
        url: String,
        targetFile: File
    ): AppResult<ThumbnailExtractionOutcome> {
        val bytes = when (val downloaded = downloadBytes(url, camera)) {
            is AppResult.Failure -> return downloaded
            is AppResult.Success -> downloaded.value
        }
        coroutineContext.ensureActive()

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return AppResult.Failure(AppError.Parse("Invalid image bytes from snapshot URL"))
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, MAX_WIDTH_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            ?: return AppResult.Failure(AppError.Parse("Failed decoding snapshot bitmap"))

        return try {
            writeScaledWebp(decoded, targetFile)
        } finally {
            decoded.recycle()
        }
    }

    private suspend fun extractHlsKeyframe(
        camera: Camera,
        targetFile: File
    ): AppResult<ThumbnailExtractionOutcome> {
        val segmentUrl = when (val resolved = resolveHlsSegmentUrl(camera)) {
            is AppResult.Failure -> return resolved
            is AppResult.Success -> resolved.value
        }
        coroutineContext.ensureActive()

        tempDir.mkdirs()
        val tempSegment = File.createTempFile("hls_seg_", ".ts", tempDir)
        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null

        return try {
            val downloadResult = downloadToFile(segmentUrl, camera, tempSegment)
            if (downloadResult is AppResult.Failure) {
                return downloadResult
            }
            coroutineContext.ensureActive()

            retriever.setDataSource(tempSegment.absolutePath)
            frame = retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            val bitmap = frame
                ?: return AppResult.Failure(AppError.Parse("No video keyframe decoded from HLS segment"))

            writeScaledWebp(bitmap, targetFile)
        } catch (e: Exception) {
            logger.warn(TAG, "HLS keyframe extraction failed for ${camera.id}: ${e.message}", e)
            AppResult.Failure(AppError.Parse("Keyframe extraction failed: ${e.message}", e))
        } finally {
            try {
                frame?.recycle()
            } catch (e: Exception) {
                logger.warn(TAG, "Bitmap recycle warning for ${camera.id}", e)
            }
            try {
                retriever.release()
            } catch (e: Exception) {
                logger.warn(TAG, "MediaMetadataRetriever release warning for ${camera.id}", e)
            }
            if (tempSegment.exists() && !tempSegment.delete()) {
                logger.warn(TAG, "Failed deleting temp HLS segment ${tempSegment.name}")
            }
        }
    }

    private suspend fun resolveHlsSegmentUrl(camera: Camera): AppResult<String> {
        var currentUrl = camera.streamUrl
        repeat(MAX_PLAYLIST_HOPS) {
            coroutineContext.ensureActive()
            val playlistBody = when (val resp = downloadText(currentUrl, camera)) {
                is AppResult.Failure -> return resp
                is AppResult.Success -> resp.value
            }
            when (val parsed = HlsPlaylistResolver.resolve(currentUrl, playlistBody)) {
                is AppResult.Failure -> return parsed
                is AppResult.Success -> when (val outcome = parsed.value) {
                    is HlsResolveOutcome.MediaSegment -> return AppResult.Success(outcome.segmentUrl)
                    is HlsResolveOutcome.MasterVariant -> currentUrl = outcome.variantUrl
                }
            }
        }
        return AppResult.Failure(AppError.Parse("Exceeded max HLS playlist redirect hops"))
    }

    private fun downloadText(url: String, camera: Camera): AppResult<String> {
        val req = buildRequest(url, camera)
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return AppResult.Failure(AppError.Network("HTTP ${resp.code}", resp.code))
                }
                AppResult.Success(resp.body?.string().orEmpty())
            }
        } catch (e: IOException) {
            AppResult.Failure(AppError.Network("Playlist fetch failed: ${e.message}", null, e))
        }
    }

    private fun downloadBytes(url: String, camera: Camera): AppResult<ByteArray> {
        val req = buildRequest(url, camera)
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return AppResult.Failure(AppError.Network("HTTP ${resp.code}", resp.code))
                }
                val body = resp.body ?: return AppResult.Failure(AppError.Parse("Empty image body"))
                val ct = resp.header("Content-Type").orEmpty().lowercase()
                val data = if (camera.protocol == StreamProtocol.MJPEG || ct.contains("multipart")) {
                    body.byteStream().use { MjpegFrameDecoder.readSingleJpegFrame(it) } ?: ByteArray(0)
                } else {
                    body.bytes()
                }
                if (data.isEmpty()) AppResult.Failure(AppError.Parse("Empty image body"))
                else AppResult.Success(data)
            }
        } catch (e: IOException) {
            AppResult.Failure(AppError.Network("Snapshot download failed: ${e.message}", null, e))
        }
    }

    private fun downloadToFile(url: String, camera: Camera, destination: File): AppResult<Unit> {
        val req = buildRequest(url, camera)
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return AppResult.Failure(AppError.Network("Segment HTTP ${resp.code}", resp.code))
                }
                val stream = resp.body?.byteStream()
                    ?: return AppResult.Failure(AppError.Parse("Missing segment response body"))
                FileOutputStream(destination).use { out ->
                    stream.copyTo(out, bufferSize = 8192)
                }
                AppResult.Success(Unit)
            }
        } catch (e: IOException) {
            AppResult.Failure(AppError.Network("Segment download failed: ${e.message}", null, e))
        }
    }

    private fun buildRequest(url: String, camera: Camera): Request {
        val builder = Request.Builder().url(url).get()
        val ua = camera.userAgentHeader?.takeIf { it.isNotBlank() } ?: CameraHealthChecker.DEFAULT_USER_AGENT
        builder.header("User-Agent", ua)
        camera.refererHeader?.takeIf { it.isNotBlank() }?.let { builder.header("Referer", it) }
        return builder.build()
    }

    private fun writeScaledWebp(bitmap: Bitmap, targetFile: File): AppResult<ThumbnailExtractionOutcome> {
        val scaled = scaleToMaxWidth(bitmap, MAX_WIDTH_PX)
        return try {
            val outBytes = ByteArrayOutputStream()
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            if (!scaled.compress(format, WEBP_QUALITY, outBytes)) {
                return AppResult.Failure(AppError.Parse("Failed compressing bitmap to WebP"))
            }
            val bytes = outBytes.toByteArray()
            targetFile.parentFile?.mkdirs()
            val tmpTarget = File(targetFile.parentFile, "${targetFile.name}.tmp")
            tmpTarget.writeBytes(bytes)
            if (targetFile.exists()) targetFile.delete()
            if (!tmpTarget.renameTo(targetFile)) {
                tmpTarget.copyTo(targetFile, overwrite = true)
                tmpTarget.delete()
            }
            AppResult.Success(
                ThumbnailExtractionOutcome(
                    filePath = targetFile.absolutePath,
                    updatedAtEpochMs = clockMs(),
                    byteCount = targetFile.length()
                )
            )
        } finally {
            if (scaled !== bitmap) {
                scaled.recycle()
            }
        }
    }

    companion object {
        private const val TAG = "SingleFrameExtractor"
        const val MAX_WIDTH_PX = 480
        private const val WEBP_QUALITY = 80
        private const val MAX_PLAYLIST_HOPS = 2

        fun computeInSampleSize(actualWidth: Int, maxWidth: Int): Int {
            var sampleSize = 1
            while (actualWidth / (sampleSize * 2) >= maxWidth) {
                sampleSize *= 2
            }
            return sampleSize
        }

        fun scaleToMaxWidth(source: Bitmap, maxWidth: Int): Bitmap {
            if (source.width <= maxWidth || source.width <= 0 || source.height <= 0) return source
            val targetHeight = ((source.height.toFloat() / source.width.toFloat()) * maxWidth)
                .toInt()
                .coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, maxWidth, targetHeight, true)
        }
    }
}
