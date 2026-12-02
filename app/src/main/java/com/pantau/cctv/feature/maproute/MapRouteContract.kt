package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.geo.CorridorMatchedCamera
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.engine.player.PlayerErrorState
import com.pantau.cctv.ui.dashboard.DashboardFilterCategory

data class MapCameraPreviewState(
    val activeCamera: Camera,
    val stackedCameras: List<Camera> = listOf(activeCamera),
    val activeIndex: Int = 0,
    val isStillStreamMode: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = true,
    val error: PlayerErrorState? = null
) {
    val hasStackedSiblings: Boolean get() = stackedCameras.size > 1
}

data class MapRouteUiState(
    val isVisible: Boolean = false,
    val allCameras: List<Camera> = emptyList(),
    val visibleMapCameras: List<Camera> = emptyList(),
    val selectedCategory: DashboardFilterCategory = DashboardFilterCategory.ALL,
    val originLabel: String = "Simpang PKU Muhammadiyah (Jogja)",
    val originPoint: GeoPoint = GeoPoint(-7.801283, 110.362061),
    val mapFocusPoint: GeoPoint = GeoPoint(-7.801283, 110.362061),
    val mapFocusZoom: Double = 13.0,
    val mapFocusSequence: Int = 0,
    val previewState: MapCameraPreviewState? = null,
    val destinationQuery: String = "",
    val searchSuggestions: List<GeocodingPlace> = emptyList(),
    val selectedDestination: GeocodingPlace? = null,
    val corridorRadiusMeters: Int = 200,
    val activeRoute: RoutePathResult? = null,
    val corridorCameras: List<CorridorMatchedCamera> = emptyList(),
    val savedRoutes: List<SavedRoute> = emptyList(),
    val savedRoutesCount: Int = 0,
    val isSearchingPlaces: Boolean = false,
    val isCalculatingRoute: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val presets: List<PresetCorridorRoute> = DefaultPresetCorridors.entries
)

sealed interface MapRouteEvent {
    data object OpenScreen : MapRouteEvent
    data class OpenScreenForCity(val activeCity: String?) : MapRouteEvent
    data object CloseScreen : MapRouteEvent
    data class SelectCategory(val category: DashboardFilterCategory) : MapRouteEvent
    data class SelectMapPin(val resolution: MapCameraTapResolution?) : MapRouteEvent
    data class OpenInitialMapPreviewCamera(val cameraId: String) : MapRouteEvent
    data object NextStackedPreview : MapRouteEvent
    data object PreviousStackedPreview : MapRouteEvent
    data object TogglePreviewMute : MapRouteEvent
    data object RetryPreviewStream : MapRouteEvent
    data object DismissCameraPreview : MapRouteEvent
    data object PrepareOpenFullPlayer : MapRouteEvent
    data class RunPresetRoute(val preset: PresetCorridorRoute) : MapRouteEvent
    data class OpenSavedRoute(val route: SavedRoute) : MapRouteEvent
    data class DeleteSavedRoute(val routeId: String) : MapRouteEvent
    data object UseMyLocationAsOrigin : MapRouteEvent
    data class SetOriginFromMap(val point: GeoPoint) : MapRouteEvent
    data class UpdateDestinationQuery(val query: String) : MapRouteEvent
    data object SearchDestination : MapRouteEvent
    data class SelectDestinationPlace(val place: GeocodingPlace) : MapRouteEvent
    data class SelectRadius(val radiusMeters: Int) : MapRouteEvent
    data object CalculateRoute : MapRouteEvent
    data object SaveCurrentRoute : MapRouteEvent
    data object DismissStatusMessage : MapRouteEvent
}
