package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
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
    val fallbackCam = cameras.firstOrNull { it.city == city } ?: cameras.firstOrNull() ?: return null
    return GeoPoint(fallbackCam.latitude, fallbackCam.longitude) to "Fallback: ${fallbackCam.city}"
}

internal fun filterMapCamerasByCategory(
    cameras: List<Camera>,
    category: DashboardFilterCategory
): List<Camera> = when (category) {
    DashboardFilterCategory.ALL -> cameras
    DashboardFilterCategory.STREET -> cameras.filter { it.category == CameraCategory.STREET }
    DashboardFilterCategory.TOLL -> cameras.filter { it.category == CameraCategory.TOLL }
}
