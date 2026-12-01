package com.pantau.cctv.core.geo

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin spherical and local-tangent-plane geometry helpers for Haversine distances
 * and point-to-segment corridor projections.
 */
object GeoMath {

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val METERS_PER_LAT_DEGREE = 111_132.954

    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val sinLat = sin(dLat * 0.5)
        val sinLon = sin(dLon * 0.5)
        val a = sinLat * sinLat + cos(rLat1) * cos(rLat2) * sinLon * sinLon
        val c = 2.0 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1.0 - a).coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun haversineMeters(a: GeoPoint, b: GeoPoint): Double =
        haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)

    fun projectPointOntoSegment(
        point: GeoPoint,
        segStart: GeoPoint,
        segEnd: GeoPoint
    ): SegmentProjection {
        val midLatRad = Math.toRadians((segStart.latitude + segEnd.latitude) * 0.5)
        val lonScale = cos(midLatRad).coerceAtLeast(0.05)

        val ax = segStart.longitude * lonScale
        val ay = segStart.latitude
        val bx = segEnd.longitude * lonScale
        val by = segEnd.latitude
        val px = point.longitude * lonScale
        val py = point.latitude

        val abX = bx - ax
        val abY = by - ay
        val abLenSq = abX * abX + abY * abY
        if (abLenSq <= 1e-18) {
            return SegmentProjection(
                projectedPoint = segStart,
                fractionT = 0.0,
                distanceMeters = haversineMeters(point, segStart)
            )
        }

        val apX = px - ax
        val apY = py - ay
        val t = ((apX * abX + apY * abY) / abLenSq).coerceIn(0.0, 1.0)
        val projLat = segStart.latitude + t * (segEnd.latitude - segStart.latitude)
        val projLon = segStart.longitude + t * (segEnd.longitude - segStart.longitude)
        val projected = GeoPoint(projLat, projLon)
        return SegmentProjection(
            projectedPoint = projected,
            fractionT = t,
            distanceMeters = haversineMeters(point, projected)
        )
    }

    fun computeCumulativeDistances(polyline: List<GeoPoint>): DoubleArray {
        if (polyline.isEmpty()) return DoubleArray(0)
        val cumulative = DoubleArray(polyline.size)
        var acc = 0.0
        for (i in 1 until polyline.size) {
            acc += haversineMeters(polyline[i - 1], polyline[i])
            cumulative[i] = acc
        }
        return cumulative
    }

    fun computeExpandedBoundingBox(
        polyline: List<GeoPoint>,
        marginMeters: Double
    ): BoundingBox {
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        polyline.forEach { pt ->
            if (pt.latitude < minLat) minLat = pt.latitude
            if (pt.latitude > maxLat) maxLat = pt.latitude
            if (pt.longitude < minLon) minLon = pt.longitude
            if (pt.longitude > maxLon) maxLon = pt.longitude
        }
        val midLatRad = Math.toRadians((minLat + maxLat) * 0.5)
        val safeMargin = marginMeters.coerceAtLeast(0.0)
        val latMarginDeg = safeMargin / METERS_PER_LAT_DEGREE
        val lonScale = (METERS_PER_LAT_DEGREE * cos(midLatRad)).coerceAtLeast(1_000.0)
        val lonMarginDeg = safeMargin / lonScale
        return BoundingBox(
            minLat = minLat - latMarginDeg,
            maxLat = maxLat + latMarginDeg,
            minLon = minLon - lonMarginDeg,
            maxLon = maxLon + lonMarginDeg
        )
    }
}
