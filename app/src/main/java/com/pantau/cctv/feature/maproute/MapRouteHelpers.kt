package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.common.RegionMatcher
import com.pantau.cctv.core.geo.CorridorMatchedCamera
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.JavaTollCorridorCatalog
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.ui.dashboard.DashboardFilterCategory

internal fun buildRouteEndpointsState(
    state: MapRouteUiState,
    origin: GeoPoint,
    originLabel: String,
    destLabel: String,
    destination: GeoPoint,
    corridorRadiusMeters: Int = state.corridorRadiusMeters,
    openScreen: Boolean = state.isVisible
): MapRouteUiState = state.copy(
    isVisible = openScreen,
    originPoint = origin,
    originLabel = originLabel,
    mapFocusPoint = origin,
    mapFocusZoom = 13.0,
    mapFocusSequence = state.mapFocusSequence + 1,
    selectedDestination = GeocodingPlace(destLabel, destination.latitude, destination.longitude),
    destinationQuery = destLabel,
    corridorRadiusMeters = corridorRadiusMeters,
    searchSuggestions = emptyList(),
    errorMessage = null
)

internal fun parseSavedRouteLabels(saved: SavedRoute): Pair<String, String> {
    val parts = saved.title.split("→").map { it.trim() }.filter { it.isNotEmpty() }
    val originName = parts.firstOrNull() ?: "Titik Awal"
    val destName = parts.getOrNull(1) ?: saved.title
    return originName to destName
}

internal fun fallbackOriginFromCameras(
    cameras: List<Camera>,
    city: String?
): Pair<GeoPoint, String>? {
    val cityMatches = if (city.isNullOrBlank()) emptyList()
    else cameras.filter { RegionMatcher.matchesRegion(it, city) && isValidCoord(it.latitude, it.longitude) }

    val representative = cityMatches.firstOrNull { it.category == CameraCategory.STREET }
        ?: cityMatches.firstOrNull()
        ?: if (city.isNullOrBlank()) cameras.firstOrNull { isValidCoord(it.latitude, it.longitude) } else null

    return representative?.let { cam ->
        val displayCity = city?.takeIf { it.isNotBlank() } ?: cam.city
        GeoPoint(cam.latitude, cam.longitude) to "${cam.name} ($displayCity)"
    }
}

internal fun resolveDynamicCityOrigin(
    cameras: List<Camera>,
    nearbyCity: String?,
    nearbyLat: Double?,
    nearbyLon: Double?,
    dashboardCity: String?
): Pair<GeoPoint, String>? {
    if (nearbyLat != null && nearbyLon != null) {
        val suffix = nearbyCity?.let { " ($it)" }.orEmpty()
        return GeoPoint(nearbyLat, nearbyLon) to "Lokasi Saya$suffix"
    }
    val preferredCity = nearbyCity?.takeIf { it.isNotBlank() } ?: dashboardCity?.takeIf { it.isNotBlank() }
    if (!preferredCity.isNullOrBlank()) {
        val regionMatches = cameras.filter {
            RegionMatcher.matchesRegion(it, preferredCity) && isValidCoord(it.latitude, it.longitude)
        }
        val street = regionMatches.filter { it.category == CameraCategory.STREET }
        val pool = if (street.isNotEmpty()) street else regionMatches
        if (pool.isNotEmpty()) {
            val avgLat = pool.map { it.latitude }.average()
            val avgLon = pool.map { it.longitude }.average()
            val label = "Pusat ${RegionMatcher.canonicalDisplayCity(preferredCity)}"
            return GeoPoint(avgLat, avgLon) to label
        }
    }
    return null
}

internal fun filterMapCamerasByCategory(
    cameras: List<Camera>,
    category: DashboardFilterCategory
): List<Camera> = when (category) {
    DashboardFilterCategory.ALL -> cameras
    DashboardFilterCategory.STREET -> cameras.filter { it.category == CameraCategory.STREET }
    DashboardFilterCategory.TOLL -> cameras.filter { it.category == CameraCategory.TOLL }
}

internal fun buildContextPlaylistIds(
    selectedCamera: Camera,
    corridorCameras: List<CorridorMatchedCamera>,
    allCameras: List<Camera>
): List<String> {
    val corridorIds = corridorCameras.map { it.camera.id }
    if (corridorIds.contains(selectedCamera.id)) return corridorIds

    val scoped = when {
        selectedCamera.category == CameraCategory.TOLL && !selectedCamera.tollRoadName.isNullOrBlank() -> {
            JavaTollCorridorCatalog.sortTollCamerasChronologically(
                allCameras.filter { it.tollRoadName == selectedCamera.tollRoadName }
            )
        }
        else -> {
            allCameras.filter { RegionMatcher.matchesRegion(it, selectedCamera.city) }
        }
    }.take(120).map { it.id }

    return (listOf(selectedCamera.id) + scoped + corridorIds).distinct()
}

private fun isValidCoord(lat: Double, lon: Double): Boolean =
    lat in -12.0..7.0 && lon in 94.0..142.0
