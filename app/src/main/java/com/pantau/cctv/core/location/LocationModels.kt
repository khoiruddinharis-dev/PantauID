package com.pantau.cctv.core.location

import java.util.Locale

enum class LocationSourceMode {
    GPS_BALANCED,
    MANUAL_FALLBACK
}

data class CoordinateFix(
    val latitude: Double,
    val longitude: Double
)

data class ActiveRegionState(
    val selectedCity: String? = null,
    val userLat: Double? = null,
    val userLon: Double? = null,
    val sourceMode: LocationSourceMode = LocationSourceMode.MANUAL_FALLBACK,
    val hasLocationPermission: Boolean = false,
    val isNearbyFilterActive: Boolean = false,
    val manualFallbackCity: String? = null,
    val statusNote: String? = null
)

/**
 * Formats camera-to-user Haversine distances consistently in Indonesian units (m / km).
 */
object DistanceFormatter {

    private val idLocale = Locale.forLanguageTag("id-ID")

    fun formatBadge(distanceMeters: Double): String {
        val safe = distanceMeters.coerceAtLeast(0.0)
        return if (safe < 1_000.0) {
            "${safe.toInt()} m"
        } else {
            val km = safe / 1_000.0
            String.format(idLocale, "%.1f km", km)
        }
    }
}
