package com.pantau.cctv.engine.player

import com.pantau.cctv.domain.model.Camera
import java.net.URI
import okhttp3.Interceptor
import okhttp3.Response

data class CameraHttpHeaders(
    val referer: String? = null,
    val origin: String? = null,
    val userAgent: String = DEFAULT_PLAYER_USER_AGENT
) {
    companion object {
        const val DEFAULT_PLAYER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 16; Redmi Pad 2) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}

/**
 * Resolves per-camera Referer, derived Origin, and User-Agent headers cleanly on JVM/Android.
 */
object CameraHttpHeadersResolver {

    fun resolve(camera: Camera): CameraHttpHeaders {
        val cleanReferer = camera.refererHeader?.trim()?.takeIf { it.isNotEmpty() }
        val derivedOrigin = cleanReferer?.let(::extractOrigin)
        val cleanUa = camera.userAgentHeader?.trim()?.takeIf { it.isNotEmpty() }
            ?: CameraHttpHeaders.DEFAULT_PLAYER_USER_AGENT
        return CameraHttpHeaders(
            referer = cleanReferer,
            origin = derivedOrigin,
            userAgent = cleanUa
        )
    }

    internal fun extractOrigin(url: String): String? {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase() ?: return null
            val host = uri.host ?: return null
            if (scheme != "http" && scheme != "https") return null
            val port = uri.port
            if (port != -1 && !((scheme == "http" && port == 80) || (scheme == "https" && port == 443))) {
                "$scheme://$host:$port"
            } else {
                "$scheme://$host"
            }
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Thread-safe OkHttp interceptor injecting dynamic per-camera headers into Media3 stream requests.
 */
class DynamicCameraHeaderInterceptor : Interceptor {

    @Volatile
    private var activeHeaders: CameraHttpHeaders = CameraHttpHeaders()

    fun updateHeaders(headers: CameraHttpHeaders) {
        activeHeaders = headers
    }

    fun clear() {
        activeHeaders = CameraHttpHeaders()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val headers = activeHeaders
        val original = chain.request()
        val builder = original.newBuilder()
            .header("User-Agent", headers.userAgent)

        if (!headers.referer.isNullOrBlank()) {
            builder.header("Referer", headers.referer)
        } else {
            builder.removeHeader("Referer")
        }

        if (!headers.origin.isNullOrBlank()) {
            builder.header("Origin", headers.origin)
        } else {
            builder.removeHeader("Origin")
        }

        return chain.proceed(builder.build())
    }
}
