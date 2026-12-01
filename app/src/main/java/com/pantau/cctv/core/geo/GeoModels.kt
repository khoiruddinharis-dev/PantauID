package com.pantau.cctv.core.geo

import com.pantau.cctv.domain.model.Camera

data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

data class SegmentProjection(
    val projectedPoint: GeoPoint,
    val fractionT: Double,
    val distanceMeters: Double
)

data class BoundingBox(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double
) {
    fun contains(lat: Double, lon: Double): Boolean {
        return lat in minLat..maxLat && lon in minLon..maxLon
    }
}

data class CorridorMatchedCamera(
    val orderIndex: Int,
    val camera: Camera,
    val distanceFromRouteMeters: Double,
    val distanceAlongRouteMeters: Double
)
