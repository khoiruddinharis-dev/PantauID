package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.geo.GeoPoint

data class GeocodingPlace(
    val displayName: String,
    val latitude: Double,
    val longitude: Double
)

data class RoutePathResult(
    val originLabel: String,
    val destinationLabel: String,
    val points: List<GeoPoint>,
    val totalDistanceMeters: Double,
    val durationSeconds: Double
)

data class PresetCorridorRoute(
    val id: String,
    val title: String,
    val city: String,
    val originLabel: String,
    val origin: GeoPoint,
    val destinationLabel: String,
    val destination: GeoPoint
)

object DefaultPresetCorridors {
    val entries: List<PresetCorridorRoute> = listOf(
        PresetCorridorRoute(
            id = "preset-jogja",
            title = "Koridor Jogja: PKU → KM Nol → Permata",
            city = "Yogyakarta",
            originLabel = "Simpang PKU Muhammadiyah",
            origin = GeoPoint(-7.801283, 110.362061),
            destinationLabel = "Simpang Permata Senopati",
            destination = GeoPoint(-7.801544, 110.373073)
        ),
        PresetCorridorRoute(
            id = "preset-bandung",
            title = "Koridor Bandung: Alun-Alun → BCH Laswi",
            city = "Bandung",
            originLabel = "Alun-Alun Banceuy",
            origin = GeoPoint(-6.921062, 107.606394),
            destinationLabel = "Simpang BCH Laswi",
            destination = GeoPoint(-6.918449, 107.631681)
        )
    )
}
