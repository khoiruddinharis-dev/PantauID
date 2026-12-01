package com.pantau.cctv.core.geo

import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathAndCorridorMatcherTest {

    @Test
    fun haversineDistanceMatchesKnownYogyakartaCenterDistance() {
        // Simpang PKU Muhammadiyah (-7.801283, 110.362061) to KM Nol (-7.801076, 110.364752)
        val distMeters = GeoMath.haversineMeters(
            lat1 = -7.801283,
            lon1 = 110.362061,
            lat2 = -7.801076,
            lon2 = 110.364752
        )
        assertTrue("Expected ~297m between PKU and KM Nol, got $distMeters", distMeters in 275.0..325.0)
    }

    @Test
    fun pointToSegmentCorridorIncludes80mAndExcludes450mCameraAcrossRadii() {
        val polyline = listOf(
            GeoPoint(-7.8010, 110.3600),
            GeoPoint(-7.8010, 110.3750)
        )
        // ~80m north of centerline (1 deg lat ~ 111,133m -> 80m ~ 0.00072 deg)
        val cam80m = sampleCam("cam-80m", "Kamera 80m", -7.80028, 110.3670)
        // ~450m north of centerline (450m ~ 0.00405 deg)
        val cam450m = sampleCam("cam-450m", "Kamera 450m", -7.79695, 110.3670)

        val matched100 = RouteCorridorMatcher.matchCamerasAlongRoute(
            cameras = listOf(cam450m, cam80m),
            polyline = polyline,
            corridorRadiusMeters = 100.0
        )
        assertEquals(listOf("cam-80m"), matched100.map { it.camera.id })
        assertEquals(1, matched100.first().orderIndex)
        assertTrue(matched100.first().distanceFromRouteMeters in 70.0..90.0)

        val matched200 = RouteCorridorMatcher.matchCamerasAlongRoute(
            cameras = listOf(cam450m, cam80m),
            polyline = polyline,
            corridorRadiusMeters = 200.0
        )
        assertEquals(listOf("cam-80m"), matched200.map { it.camera.id })

        val matched500 = RouteCorridorMatcher.matchCamerasAlongRoute(
            cameras = listOf(cam450m, cam80m),
            polyline = polyline,
            corridorRadiusMeters = 500.0
        )
        assertEquals(2, matched500.size)
        assertTrue(matched500.any { it.camera.id == "cam-450m" && it.distanceFromRouteMeters in 430.0..470.0 })
    }

    @Test
    fun chronologicalOriginToDestinationOrderingHoldsWhenInputShuffled() {
        val corridorPolyline = listOf(
            GeoPoint(-7.801283, 110.362061), // PKU Muh
            GeoPoint(-7.801076, 110.364752), // KM Nol
            GeoPoint(-7.801683, 110.369172), // Gondomanan
            GeoPoint(-7.801544, 110.373073)  // Permata
        )
        val pku = sampleCam("jogja-17", "PKU", -7.801283, 110.362061)
        val kmNol = sampleCam("jogja-14", "KM Nol", -7.801076, 110.364752)
        val gondomanan = sampleCam("jogja-6", "Gondomanan", -7.801683, 110.369172)
        val permata = sampleCam("jogja-16", "Permata", -7.801544, 110.373073)

        // Deliberately shuffled order (east-to-west/mixed)
        val shuffled = listOf(permata, gondomanan, pku, kmNol)
        val matched = RouteCorridorMatcher.matchCamerasAlongRoute(
            cameras = shuffled,
            polyline = corridorPolyline,
            corridorRadiusMeters = 200.0
        )

        assertEquals(listOf("jogja-17", "jogja-14", "jogja-6", "jogja-16"), matched.map { it.camera.id })
        assertEquals(listOf(1, 2, 3, 4), matched.map { it.orderIndex })
        for (i in 1 until matched.size) {
            assertTrue(matched[i].distanceAlongRouteMeters > matched[i - 1].distanceAlongRouteMeters)
        }
    }

    @Test
    fun edgeCasesEmptyShortPolylineAndInvalidCoordinatesAreHandledSafely() {
        val invalidCam = sampleCam("zero", "Invalid", 0.0, 0.0)
        assertTrue(RouteCorridorMatcher.matchCamerasAlongRoute(listOf(invalidCam), emptyList(), 200.0).isEmpty())
        assertTrue(
            RouteCorridorMatcher.matchCamerasAlongRoute(
                listOf(invalidCam),
                listOf(GeoPoint(-7.8, 110.3)),
                200.0
            ).isEmpty()
        )
        assertTrue(
            RouteCorridorMatcher.matchCamerasAlongRoute(
                listOf(invalidCam),
                listOf(GeoPoint(-7.8, 110.3), GeoPoint(-7.8, 110.4)),
                200.0
            ).isEmpty()
        )
    }

    private fun sampleCam(id: String, name: String, lat: Double, lon: Double) = Camera(
        id = id,
        name = name,
        city = "Yogyakarta",
        province = "DI Yogyakarta",
        streamUrl = "https://example.org/$id.m3u8",
        snapshotUrl = null,
        protocol = StreamProtocol.HLS,
        latitude = lat,
        longitude = lon,
        refererHeader = null,
        userAgentHeader = null,
        isFavorite = false,
        isOnline = true,
        lastCheckedAt = null,
        lastWatchedAt = null,
        nativeResolution = null,
        isCustom = false
    )
}
