package com.pantau.cctv.engine.thumbnail

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppResult
import java.net.URI

sealed interface HlsResolveOutcome {
    data class MasterVariant(val variantUrl: String, val bandwidthBps: Long) : HlsResolveOutcome
    data class MediaSegment(val segmentUrl: String) : HlsResolveOutcome
}

/**
 * Pure Kotlin HLS (.m3u8) parser resolving lowest-bandwidth variant and latest media segment.
 */
object HlsPlaylistResolver {

    private val bandwidthRegex = Regex("""BANDWIDTH=(\d+)""")

    fun resolve(playlistUrl: String, body: String): AppResult<HlsResolveOutcome> {
        val trimmed = body.removePrefix("\uFEFF").trim()
        if (!trimmed.startsWith("#EXTM3U")) {
            return AppResult.Failure(AppError.Parse("Playlist is missing #EXTM3U header"))
        }

        val baseUri = try {
            URI(playlistUrl)
        } catch (e: Exception) {
            return AppResult.Failure(AppError.Parse("Invalid playlist URL: $playlistUrl", e))
        }

        val lines = trimmed.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val variants = mutableListOf<Pair<Long, String>>()
        val segments = mutableListOf<String>()

        var pendingVariantBandwidth: Long? = null
        var expectingSegmentUri = false

        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val match = bandwidthRegex.find(line)
                pendingVariantBandwidth = match?.groupValues?.getOrNull(1)?.toLongOrNull() ?: Long.MAX_VALUE
                continue
            }
            if (line.startsWith("#EXTINF")) {
                expectingSegmentUri = true
                continue
            }
            if (line.startsWith("#")) {
                continue
            }

            val resolvedUrl = resolveUri(baseUri, line) ?: continue
            if (pendingVariantBandwidth != null) {
                variants.add(pendingVariantBandwidth to resolvedUrl)
                pendingVariantBandwidth = null
            } else if (expectingSegmentUri || isMediaSegmentPath(resolvedUrl)) {
                segments.add(resolvedUrl)
                expectingSegmentUri = false
            }
        }

        if (variants.isNotEmpty()) {
            val lowest = variants.minByOrNull { it.first }!!
            return AppResult.Success(HlsResolveOutcome.MasterVariant(lowest.second, lowest.first))
        }

        if (segments.isNotEmpty()) {
            return AppResult.Success(HlsResolveOutcome.MediaSegment(segments.last()))
        }

        return AppResult.Failure(AppError.Parse("No playable variants or segments found in playlist"))
    }

    private fun resolveUri(baseUri: URI, rawEntry: String): String? {
        return try {
            baseUri.resolve(rawEntry).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun isMediaSegmentPath(url: String): Boolean {
        val clean = url.substringBefore('?').lowercase()
        return clean.endsWith(".ts") || clean.endsWith(".m4s") || clean.endsWith(".mp4") || clean.endsWith(".aac")
    }
}
