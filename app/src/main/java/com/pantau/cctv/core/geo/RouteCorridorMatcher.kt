package com.pantau.cctv.core.geo

import com.pantau.cctv.domain.model.Camera

/**
 * Matches catalog cameras within a configurable perpendicular corridor radius along a route polyline
 * and orders matches chronologically from Origin -> Destination.
 */
object RouteCorridorMatcher {

    const val DEFAULT_RADIUS_METERS = 200.0

    fun matchCamerasAlongRoute(
        cameras: List<Camera>,
        polyline: List<GeoPoint>,
        corridorRadiusMeters: Double = DEFAULT_RADIUS_METERS
    ): List<CorridorMatchedCamera> {
        if (polyline.size < 2 || corridorRadiusMeters < 0.0 || cameras.isEmpty()) {
            return emptyList()
        }

        val bbox = GeoMath.computeExpandedBoundingBox(polyline, corridorRadiusMeters + 25.0)
        val cumulative = GeoMath.computeCumulativeDistances(polyline)
        val candidates = mutableListOf<CorridorMatchedCamera>()

        cameras.forEach { camera ->
            if (!isValidCoordinate(camera.latitude, camera.longitude)) return@forEach
            if (!bbox.contains(camera.latitude, camera.longitude)) return@forEach

            val camPoint = GeoPoint(camera.latitude, camera.longitude)
            var bestDistance = Double.POSITIVE_INFINITY
            var bestAlongDistance = 0.0

            for (i in 0 until polyline.lastIndex) {
                val projection = GeoMath.projectPointOntoSegment(
                    point = camPoint,
                    segStart = polyline[i],
                    segEnd = polyline[i + 1]
                )
                val along = cumulative[i] + GeoMath.haversineMeters(polyline[i], projection.projectedPoint)
                if (projection.distanceMeters < bestDistance ||
                    (projection.distanceMeters == bestDistance && along < bestAlongDistance)
                ) {
                    bestDistance = projection.distanceMeters
                    bestAlongDistance = along
                }
            }

            if (bestDistance <= corridorRadiusMeters) {
                candidates.add(
                    CorridorMatchedCamera(
                        orderIndex = 0,
                        camera = camera,
                        distanceFromRouteMeters = bestDistance,
                        distanceAlongRouteMeters = bestAlongDistance
                    )
                )
            }
        }

        return candidates
            .sortedWith(
                compareBy<CorridorMatchedCamera> { it.distanceAlongRouteMeters }
                    .thenBy { it.distanceFromRouteMeters }
                    .thenBy { it.camera.name }
            )
            .mapIndexed { index, matched ->
                matched.copy(orderIndex = index + 1)
            }
    }

    private fun isValidCoordinate(lat: Double, lon: Double): Boolean {
        if (lat.isNaN() || lon.isNaN() || lat.isInfinite() || lon.isInfinite()) return false
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return false
        return !(lat == 0.0 && lon == 0.0)
    }
}
