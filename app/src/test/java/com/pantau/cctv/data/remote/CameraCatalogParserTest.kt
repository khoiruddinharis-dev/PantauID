package com.pantau.cctv.data.remote

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.domain.model.StreamProtocol
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class TestLogger : AppLogger {
    val warnings = mutableListOf<String>()
    override fun info(tag: String, message: String) = Unit
    override fun warn(tag: String, message: String, throwable: Throwable?) {
        warnings.add(message)
    }
    override fun error(tag: String, message: String, throwable: Throwable?) {
        warnings.add(message)
    }
}

class CameraCatalogParserTest {

    private val logger = TestLogger()
    private val parser = CameraCatalogParser(logger)

    @Test
    fun parseValidArrayAndOptionalFieldsSucceeds() {
        val json = """
            [
              {
                "id": "jogja-kmnol",
                "name": "Simpang KM Nol",
                "city": "Yogyakarta",
                "province": "DI Yogyakarta",
                "streamUrl": "https://cctvjss.jogjakota.go.id/atcs/ATCS_kmnol.stream/playlist.m3u8",
                "protocol": "HLS",
                "latitude": -7.801,
                "longitude": 110.364,
                "refererHeader": "https://cctv.jogjakota.go.id/",
                "nativeResolution": "1280x960"
              },
              {
                "id": "bdg-snap",
                "name": "Alun-Alun Snap",
                "streamUrl": "https://example.org/snap.jpg",
                "protocol": "SNAPSHOT",
                "snapshotUrl": ""
              }
            ]
        """.trimIndent()

        val result = parser.parse(json)
        assertTrue(result is AppResult.Success)
        val parsed = (result as AppResult.Success).value
        assertEquals(0, parsed.skippedCount)
        assertEquals(2, parsed.cameras.size)

        val first = parsed.cameras[0]
        assertEquals("jogja-kmnol", first.id)
        assertEquals(StreamProtocol.HLS, first.protocol)
        assertEquals("https://cctv.jogjakota.go.id/", first.refererHeader)

        val second = parsed.cameras[1]
        assertEquals("Lainnya", second.city)
        assertEquals(StreamProtocol.SNAPSHOT, second.protocol)
        assertNull(second.snapshotUrl)
        assertNull(second.refererHeader)
    }

    @Test
    fun parsePartialValidAndInvalidRowsSkipsCorruptEntriesWithoutFailing() {
        val json = """
            {
              "cameras": [
                {
                  "id": "valid-1",
                  "name": "Simpang Permata",
                  "city": "Yogyakarta",
                  "streamUrl": "https://cctvjss.jogjakota.go.id/atcs/ATCS_permata.stream/playlist.m3u8"
                },
                {
                  "id": "bad-scheme",
                  "name": "Broken Camera",
                  "streamUrl": "rtsp://invalid-scheme/live"
                },
                {
                  "id": "missing-url",
                  "name": "No Url"
                }
              ]
            }
        """.trimIndent()

        val result = parser.parse(json)
        assertTrue(result is AppResult.Success)
        val parsed = (result as AppResult.Success).value
        assertEquals(1, parsed.cameras.size)
        assertEquals(2, parsed.skippedCount)
        assertEquals("valid-1", parsed.cameras.first().id)
    }

    @Test
    fun parseCorruptOrEmptyJsonReturnsParseFailure() {
        val emptyResult = parser.parse("   ")
        assertTrue(emptyResult is AppResult.Failure)
        assertTrue((emptyResult as AppResult.Failure).error is AppError.Parse)

        val corruptResult = parser.parse("{ invalid json :::")
        assertTrue(corruptResult is AppResult.Failure)
        assertTrue((corruptResult as AppResult.Failure).error is AppError.Parse)
    }

    @Test
    fun parseBundledV2SeedCatalogAcceptsAllEntriesWithoutSkipping() {
        val candidates = listOf(
            File("src/main/assets/catalog_seed.json"),
            File("app/src/main/assets/catalog_seed.json")
        )
        val seedFile = candidates.firstOrNull { it.exists() }
            ?: error("catalog_seed.json not found from ${File(".").absolutePath}")

        val result = parser.parse(seedFile.readText(Charsets.UTF_8))
        assertTrue(result is AppResult.Success)
        val parsed = (result as AppResult.Success).value
        assertEquals(0, parsed.skippedCount)
        assertTrue("Expected hundreds of live cameras, got ${parsed.cameras.size}", parsed.cameras.size >= 500)
        val ids = parsed.cameras.map { it.id }.toSet()
        assertTrue(ids.contains("qa-mux-bbb"))
        assertTrue(ids.contains("jogja-1"))
        assertTrue(ids.contains("jogja-17"))
        assertTrue(parsed.cameras.any { it.city == "Bandung" })
        assertTrue(parsed.cameras.all { it.streamUrl.startsWith("https://") })
    }
}
