package com.pantau.cctv.data.repository

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal suspend fun fetchRemoteCatalogBody(
    client: OkHttpClient,
    url: String,
    logger: AppLogger,
    tag: String
): AppResult<String> = suspendCancellableCoroutine { cont ->
    val call = client.newCall(Request.Builder().url(url).get().build())
    cont.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            logger.error(tag, "Network error syncing remote catalog from $url", e)
            if (cont.isActive) cont.resume(AppResult.Failure(AppError.Network("Network error: ${e.message}", null, e)))
        }

        override fun onResponse(call: Call, response: Response) {
            response.use { res ->
                val result = if (!res.isSuccessful) {
                    val msg = "Remote catalog HTTP ${res.code}"
                    logger.warn(tag, msg)
                    AppResult.Failure(AppError.Network(msg, res.code))
                } else {
                    AppResult.Success(res.body?.string().orEmpty())
                }
                if (cont.isActive) cont.resume(result)
            }
        }
    })
}
