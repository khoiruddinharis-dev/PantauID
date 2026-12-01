package com.pantau.cctv.engine.thumbnail

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsPlaylistResolverTest {

    @Test
    fun masterPlaylistSelectsLowestBandwidthAndResolvesRelativeUrl() {
        val masterPlaylist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-STREAM-INF:BANDWIDTH=2400000,RESOLUTION=1280x720
            hd/chunklist.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=450000,RESOLUTION=480x270
            low/chunklist.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5200000,RESOLUTION=1920x1080
            fhd/chunklist.m3u8
        """.trimIndent()

        val result = HlsPlaylistResolver.resolve(
            playlistUrl = "https://cctvjss.jogjakota.go.id/atcs/ATCS_kmnol.stream/playlist.m3u8",
            body = masterPlaylist
        )

        assertTrue(result is AppResult.Success)
        val variant = (result as AppResult.Success).value as HlsResolveOutcome.MasterVariant
        assertEquals(450_000L, variant.bandwidthBps)
        assertEquals(
            "https://cctvjss.jogjakota.go.id/atcs/ATCS_kmnol.stream/low/chunklist.m3u8",
            variant.variantUrl
        )
    }

    @Test
    fun mediaPlaylistResolvesRootRelativeAndPicksLatestSegment() {
        val mediaPlaylist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:4
            #EXTINF:4.0,
            /streams/cam1/media_101.ts
            #EXTINF:4.0,
            /streams/cam1/media_102.ts
            #EXTINF:4.0,
            media_103.ts?token=abc
        """.trimIndent()

        val result = HlsPlaylistResolver.resolve(
            playlistUrl = "https://pelindung.bandung.go.id:3443/video/DAHUA/chunklist.m3u8",
            body = mediaPlaylist
        )

        assertTrue(result is AppResult.Success)
        val segment = (result as AppResult.Success).value as HlsResolveOutcome.MediaSegment
        assertEquals(
            "https://pelindung.bandung.go.id:3443/video/DAHUA/media_103.ts?token=abc",
            segment.segmentUrl
        )
    }

    @Test
    fun invalidOrEmptyPlaylistReturnsParseFailure() {
        val notM3u8 = HlsPlaylistResolver.resolve("https://example.org/a.m3u8", "<html>404</html>")
        assertTrue(notM3u8 is AppResult.Failure)
        assertTrue((notM3u8 as AppResult.Failure).error is AppError.Parse)

        val emptySegments = HlsPlaylistResolver.resolve("https://example.org/a.m3u8", "#EXTM3U\n#EXT-X-VERSION:3")
        assertTrue(emptySegments is AppResult.Failure)
        assertTrue((emptySegments as AppResult.Failure).error is AppError.Parse)
    }
}
