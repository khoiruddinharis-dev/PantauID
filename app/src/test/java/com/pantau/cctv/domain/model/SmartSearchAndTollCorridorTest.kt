package com.pantau.cctv.domain.model

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.core.geo.RouteCorridorMatcher
import com.pantau.cctv.data.remote.CameraCatalogParser
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private object QuietLogger : AppLogger {
    override fun info(tag: String, message: String) = Unit
    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}

class SmartSearchAndTollCorridorTest {

    @Test
    fun kmMarkerCodecParsesTollFormatsAndFormatsBadges() {
        assertEquals(10.4, KmMarkerCodec.parse("KM 10+400")!!, 0.001)
        assertEquals(111.8, KmMarkerCodec.parse("KM 111+800 B")!!, 0.001)
        assertEquals(0.1, KmMarkerCodec.parse("KM 0+100")!!, 0.001)
        assertEquals(4.5, KmMarkerCodec.parse(null, "JAGORAWI KM 04+500 | B")!!, 0.001)
        assertEquals("KM 10+400", KmMarkerCodec.formatBadge(10.4))
        assertEquals("KM 47", KmMarkerCodec.formatBadge(47.0))
    }

    @Test
    fun smartSearchMatchesCitiesTollRoadsKmAndMultiTokenQueries() {
        val sample = listOf(
            cam(
                id = "bgr-1",
                name = "Simpang Baranangsiang",
                city = "Kota Bogor",
                province = "Jawa Barat",
                category = CameraCategory.STREET,
                aliases = "bogor kota bsw"
            ),
            cam(
                id = "tol-jgw-21",
                name = "JAGORAWI KM 21+000",
                city = "Bogor",
                province = "Jawa Barat",
                category = CameraCategory.TOLL,
                tollRoadName = "Tol Jagorawi",
                kmMarker = 21.0,
                aliases = "tol jagorawi bogor"
            ),
            cam(
                id = "tol-japek-47",
                name = "CIKAMPEK KM 47+000",
                city = "Karawang",
                province = "Jawa Barat",
                category = CameraCategory.TOLL,
                tollRoadName = "Tol Jakarta–Cikampek",
                kmMarker = 47.0,
                aliases = "tol jakarta cikampek karawang"
            ),
            cam(
                id = "tol-cipali-86",
                name = "KM 86+500 Cipali",
                city = "Subang",
                province = "Jawa Barat",
                category = CameraCategory.TOLL,
                tollRoadName = "Tol Cikopo–Palimanan (Cipali)",
                kmMarker = 86.5,
                aliases = "cipali subang tol"
            )
        )

        val bogorMatches = SmartCameraSearchEngine.filterCameras(sample, "bogor").map { it.id }
        assertEquals(listOf("bgr-1", "tol-jgw-21"), bogorMatches)

        val cipaliMatches = SmartCameraSearchEngine.filterCameras(sample, "cipali").map { it.id }
        assertEquals(listOf("tol-cipali-86"), cipaliMatches)

        val multiWordTollMatches = SmartCameraSearchEngine.filterCameras(sample, "tol jawa").map { it.id }
        assertEquals(listOf("tol-jgw-21", "tol-japek-47", "tol-cipali-86"), multiWordTollMatches)

        val km47Matches = SmartCameraSearchEngine.filterCameras(sample, "km 47").map { it.id }
        assertEquals(listOf("tol-japek-47"), km47Matches)
    }

    @Test
    fun javaTollCorridorsOrderGeographicallyWestToEastAndKmAscending() {
        val shuffledTolls = listOf(
            cam("paspro-1", "Paspro KM 835", "Probolinggo", "Jawa Timur", CameraCategory.TOLL, "Tol Pasuruan–Probolinggo (Paspro)", 835.0),
            cam("japek-47", "Japek KM 47", "Karawang", "Jawa Barat", CameraCategory.TOLL, "Tol Jakarta–Cikampek", 47.0),
            cam("japek-11", "Japek KM 11", "Bekasi", "Jawa Barat", CameraCategory.TOLL, "Tol Jakarta–Cikampek", 11.0),
            cam("merak-95", "Merak KM 95", "Serang", "Banten", CameraCategory.TOLL, "Tol Tangerang–Merak", 95.0)
        )

        val summaries = JavaTollCorridorCatalog.buildOrderedSummaries(shuffledTolls)
        assertEquals(
            listOf(
                "Tol Tangerang–Merak",
                "Tol Jakarta–Cikampek",
                "Tol Pasuruan–Probolinggo (Paspro)"
            ),
            summaries.map { it.tollRoadName }
        )

        val sortedCams = JavaTollCorridorCatalog.sortTollCamerasChronologically(shuffledTolls)
        assertEquals(listOf("merak-95", "japek-11", "japek-47", "paspro-1"), sortedCams.map { it.id })
    }

    @Test
    fun routeCorridorMatcherScalesOnFullBundled1298SeedCatalog() {
        val seedFile = listOf(
            File("src/main/assets/catalog_seed.json"),
            File("app/src/main/assets/catalog_seed.json")
        ).firstOrNull { it.exists() } ?: error("catalog_seed.json missing")

        val parsed = CameraCatalogParser(QuietLogger).parse(seedFile.readText(Charsets.UTF_8))
        assertTrue(parsed is AppResult.Success)
        val cameras = (parsed as AppResult.Success).value.cameras
        assertTrue(cameras.size >= 1000)

        // Real Jagorawi -> Bekasi corridor points around Tol Jakarta-Cikampek early KM
        val tollCameras = cameras.filter { it.tollRoadName == "Tol Jakarta–Cikampek" }
        assertTrue("Expected live Tol Jakarta-Cikampek cameras in seed", tollCameras.size >= 2)
        val firstTwo = tollCameras.sortedBy { it.kmMarker ?: 9999.0 }.take(2)
        val polyline = listOf(
            GeoPoint(firstTwo[0].latitude, firstTwo[0].longitude),
            GeoPoint(firstTwo[1].latitude, firstTwo[1].longitude)
        )

        val startMs = System.currentTimeMillis()
        val matched = RouteCorridorMatcher.matchCamerasAlongRoute(cameras, polyline, corridorRadiusMeters = 300.0)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertTrue("Expected matched cameras >= 2 along corridor, got ${matched.size}", matched.size >= 2)
        assertNotNull(matched.firstOrNull { it.camera.category == CameraCategory.TOLL })
        assertEquals((1..matched.size).toList(), matched.map { it.orderIndex })
        assertTrue("Corridor matching 1298 cameras took ${elapsedMs}ms (>1000ms)", elapsedMs < 1000L)
    }

    private fun cam(
        id: String,
        name: String,
        city: String,
        province: String,
        category: CameraCategory,
        tollRoadName: String? = null,
        kmMarker: Double? = null,
        aliases: String = ""
    ) = Camera(
        id = id,
        name = name,
        city = city,
        province = province,
        streamUrl = "https://example.org/$id.m3u8",
        snapshotUrl = null,
        protocol = StreamProtocol.HLS,
        latitude = -6.2,
        longitude = 106.8,
        refererHeader = null,
        userAgentHeader = null,
        isFavorite = false,
        isOnline = true,
        lastCheckedAt = null,
        lastWatchedAt = null,
        nativeResolution = null,
        isCustom = false,
        category = category,
        tollRoadName = tollRoadName,
        kmMarker = kmMarker,
        searchAliases = aliases,
        sourcePortal = "Test"
    )
}
