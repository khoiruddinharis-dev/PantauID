package com.pantau.cctv.data.remote

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.domain.model.Camera
import java.io.IOException
import java.security.cert.CertPathValidatorException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class HealthCheckResult(
    val cameraId: String,
    val isOnline: Boolean,
    val httpCode: Int?,
    val checkedAtMs: Long,
    val failureReason: String? = null
)

/**
 * Lightweight OkHttp camera reachability probe executing on [DispatcherProvider.io].
 * Keeps standard Android TLS validation intact and reports certificate issues transparently.
 */
class CameraHealthChecker(
    okHttpClient: OkHttpClient,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val probeClient: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun check(camera: Camera): HealthCheckResult = withContext(dispatcherProvider.io) {
        val targetUrl = camera.streamUrl.ifBlank { camera.snapshotUrl.orEmpty() }
        val checkedAt = clockMs()
        if (!CameraCatalogParser.isValidHttpUrl(targetUrl)) {
            val reason = "Invalid URL: $targetUrl"
            logger.warn(TAG, "Camera ${camera.id} health skipped: $reason")
            return@withContext HealthCheckResult(camera.id, false, null, checkedAt, reason)
        }

        val headOutcome = executeProbe(url = targetUrl, camera = camera, useHead = true)
        if (headOutcome.httpCode == 405 || headOutcome.httpCode == 501) {
            return@withContext executeProbe(url = targetUrl, camera = camera, useHead = false)
        }
        return@withContext headOutcome
    }

    private fun executeProbe(
        url: String,
        camera: Camera,
        useHead: Boolean
    ): HealthCheckResult {
        val checkedAt = clockMs()
        val requestBuilder = Request.Builder().url(url)
        val userAgent = camera.userAgentHeader?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT
        requestBuilder.header("User-Agent", userAgent)
        camera.refererHeader?.takeIf { it.isNotBlank() }?.let { referer ->
            requestBuilder.header("Referer", referer)
        }

        if (useHead) {
            requestBuilder.head()
        } else {
            requestBuilder.get().header("Range", "bytes=0-511")
        }

        return try {
            probeClient.newCall(requestBuilder.build()).execute().use { response ->
                val code = response.code
                val online = response.isSuccessful
                if (!online) {
                    logger.warn(TAG, "Camera ${camera.id} returned HTTP $code for $url")
                }
                HealthCheckResult(
                    cameraId = camera.id,
                    isOnline = online,
                    httpCode = code,
                    checkedAtMs = checkedAt,
                    failureReason = if (online) null else "HTTP $code"
                )
            }
        } catch (e: SSLException) {
            val reason = if (e is SSLHandshakeException || e.cause is CertPathValidatorException) {
                "Sertifikat TLS/SSL bermasalah atau kedaluwarsa"
            } else {
                "Kegagalan TLS: ${e.message}"
            }
            logger.warn(TAG, "Camera ${camera.id} TLS error for $url: $reason", e)
            HealthCheckResult(
                cameraId = camera.id,
                isOnline = false,
                httpCode = null,
                checkedAtMs = checkedAt,
                failureReason = reason
            )
        } catch (e: IOException) {
            logger.warn(TAG, "Camera ${camera.id} probe failed for $url: ${e.message}", e)
            HealthCheckResult(
                cameraId = camera.id,
                isOnline = false,
                httpCode = null,
                checkedAtMs = checkedAt,
                failureReason = e.message ?: "IO failure"
            )
        }
    }

    companion object {
        private const val TAG = "CameraHealthChecker"
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Redmi Pad 2) AppleWebKit/537.36"
    }
}
