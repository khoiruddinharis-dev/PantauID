package com.pantau.cctv.feature.maproute

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.core.geo.RouteCorridorMatcher
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.settings.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UDF ViewModel powering MapRouteScreen: Nominatim geocoding, OSRM routing,
 * 200m corridor matching sorted Origin -> Destination, and SavedRoute persistence.
 */
class MapRouteViewModel(
    private val cameraRepository: CameraRepository,
    private val routingRepository: RoutingRepository,
    private val locationRegionProvider: LocationRegionProvider,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val settingsFlow: Flow<AppSettings>? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapRouteUiState())
    val uiState: StateFlow<MapRouteUiState> = _uiState.asStateFlow()
    private var defaultRadiusMeters: Int = 200
    private var userOverrodeRadius: Boolean = false

    init {
        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.observeCameras().collect { cameras ->
                _uiState.update { state ->
                    val rematched = state.activeRoute?.let { route ->
                        RouteCorridorMatcher.matchCamerasAlongRoute(
                            cameras = cameras,
                            polyline = route.points,
                            corridorRadiusMeters = state.corridorRadiusMeters.toDouble()
                        )
                    } ?: state.corridorCameras
                    val visible = filterMapCamerasByCategory(cameras, state.selectedCategory)
                    state.copy(
                        allCameras = cameras,
                        visibleMapCameras = visible,
                        corridorCameras = rematched
                    )
                }
            }
        }

        viewModelScope.launch(dispatcherProvider.io) {
            routingRepository.observeSavedRoutes().collect { saved ->
                _uiState.update { it.copy(savedRoutes = saved, savedRoutesCount = saved.size) }
            }
        }

        settingsFlow?.let { flow ->
            viewModelScope.launch(dispatcherProvider.io) {
                flow.collect { settings ->
                    defaultRadiusMeters = settings.defaultCorridorRadiusMeters
                    if (!userOverrodeRadius && _uiState.value.activeRoute == null) {
                        _uiState.update { it.copy(corridorRadiusMeters = defaultRadiusMeters) }
                    }
                }
            }
        }
    }

    fun onEvent(event: MapRouteEvent) {
        when (event) {
            MapRouteEvent.OpenScreen -> {
                _uiState.update {
                    val radius = if (!userOverrodeRadius && it.activeRoute == null) defaultRadiusMeters else it.corridorRadiusMeters
                    it.copy(isVisible = true, corridorRadiusMeters = radius, errorMessage = null)
                }
            }
            MapRouteEvent.CloseScreen -> {
                userOverrodeRadius = false
                _uiState.update { it.copy(isVisible = false, searchSuggestions = emptyList()) }
            }
            is MapRouteEvent.SelectCategory -> {
                _uiState.update { state ->
                    state.copy(
                        selectedCategory = event.category,
                        visibleMapCameras = filterMapCamerasByCategory(state.allCameras, event.category)
                    )
                }
            }
            is MapRouteEvent.RunPresetRoute -> {
                _uiState.update {
                    buildRouteEndpointsState(it, event.preset.origin, event.preset.originLabel, event.preset.destinationLabel, event.preset.destination)
                }
                fetchRouteAndMatch(event.preset.origin, event.preset.destination, event.preset.originLabel, event.preset.destinationLabel)
            }
            is MapRouteEvent.OpenSavedRoute -> openSavedRoute(event.route)
            is MapRouteEvent.DeleteSavedRoute -> viewModelScope.launch(dispatcherProvider.io) {
                when (val res = routingRepository.deleteSavedRoute(event.routeId)) {
                    is AppResult.Success -> _uiState.update { it.copy(statusMessage = "Rute tersimpan dihapus") }
                    is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.message) }
                }
            }
            MapRouteEvent.UseMyLocationAsOrigin -> resolveOriginFromDeviceLocation()
            is MapRouteEvent.SetOriginFromMap -> {
                val label = "Titik Peta (${"%.4f".format(event.point.latitude)}, ${"%.4f".format(event.point.longitude)})"
                _uiState.update { it.copy(originPoint = event.point, originLabel = label, statusMessage = "Titik asal diatur ke $label") }
            }
            is MapRouteEvent.UpdateDestinationQuery -> _uiState.update { it.copy(destinationQuery = event.query, errorMessage = null) }
            MapRouteEvent.SearchDestination -> searchPlaces()
            is MapRouteEvent.SelectDestinationPlace -> _uiState.update {
                it.copy(selectedDestination = event.place, destinationQuery = event.place.displayName, searchSuggestions = emptyList(), errorMessage = null)
            }
            is MapRouteEvent.SelectRadius -> updateRadius(event.radiusMeters)
            MapRouteEvent.CalculateRoute -> calculateSelectedRoute()
            MapRouteEvent.SaveCurrentRoute -> saveCurrentRoute()
            MapRouteEvent.DismissStatusMessage -> _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
        }
    }

    fun buildPlaylistIdsForSelection(selectedCamera: Camera): List<String> {
        val ordered = _uiState.value.corridorCameras.map { it.camera.id }
        return if (ordered.contains(selectedCamera.id)) ordered else listOf(selectedCamera.id) + ordered
    }

    private fun resolveOriginFromDeviceLocation() {
        viewModelScope.launch(dispatcherProvider.io) {
            val state = locationRegionProvider.activateNearby(_uiState.value.allCameras)
            val lat = state.userLat
            val lon = state.userLon
            if (lat != null && lon != null) {
                val citySuffix = state.selectedCity?.let { " ($it)" }.orEmpty()
                _uiState.update {
                    it.copy(
                        originPoint = GeoPoint(lat, lon),
                        originLabel = "Lokasi Saya$citySuffix",
                        statusMessage = "Titik asal memakai lokasi perangkat$citySuffix"
                    )
                }
            } else {
                fallbackOriginFromCameras(_uiState.value.allCameras, state.selectedCity)?.let { (pt, lbl) ->
                    _uiState.update {
                        it.copy(
                            originPoint = pt,
                            originLabel = lbl,
                            statusMessage = "GPS tidak tersedia, memakai $lbl"
                        )
                    }
                }
            }
        }
    }

    private fun searchPlaces() {
        val query = _uiState.value.destinationQuery
        if (_uiState.value.isSearchingPlaces) return
        _uiState.update { it.copy(isSearchingPlaces = true, errorMessage = null) }
        viewModelScope.launch(dispatcherProvider.io) {
            when (val res = routingRepository.searchPlaces(query)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isSearchingPlaces = false,
                        searchSuggestions = res.value,
                        selectedDestination = res.value.firstOrNull() ?: it.selectedDestination,
                        statusMessage = if (res.value.isEmpty()) "Alamat tujuan tidak ditemukan" else null
                    )
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "Geocoding error: ${res.error.message}", res.error.cause)
                    _uiState.update { it.copy(isSearchingPlaces = false, errorMessage = res.error.message) }
                }
            }
        }
    }

    private fun updateRadius(radiusMeters: Int) {
        userOverrodeRadius = true
        _uiState.update { state ->
            val updatedMatches = state.activeRoute?.let { route ->
                RouteCorridorMatcher.matchCamerasAlongRoute(
                    cameras = state.allCameras,
                    polyline = route.points,
                    corridorRadiusMeters = radiusMeters.toDouble()
                )
            } ?: state.corridorCameras
            state.copy(corridorRadiusMeters = radiusMeters, corridorCameras = updatedMatches)
        }
    }

    private fun openSavedRoute(saved: SavedRoute) {
        val (originName, destName) = parseSavedRouteLabels(saved)
        val origin = GeoPoint(saved.originLat, saved.originLon)
        val destination = GeoPoint(saved.destLat, saved.destLon)
        userOverrodeRadius = true
        _uiState.update {
            buildRouteEndpointsState(
                state = it,
                origin = origin,
                originLabel = originName,
                destLabel = destName,
                destination = destination,
                corridorRadiusMeters = saved.corridorRadiusMeters,
                openScreen = true
            )
        }
        fetchRouteAndMatch(origin, destination, originName, destName)
    }

    private fun calculateSelectedRoute() {
        val current = _uiState.value
        val dest = current.selectedDestination ?: return searchPlaces()
        fetchRouteAndMatch(
            origin = current.originPoint,
            destination = GeoPoint(dest.latitude, dest.longitude),
            originLabel = current.originLabel,
            destinationLabel = dest.displayName
        )
    }

    private fun fetchRouteAndMatch(
        origin: GeoPoint,
        destination: GeoPoint,
        originLabel: String,
        destinationLabel: String
    ) {
        if (_uiState.value.isCalculatingRoute) return
        _uiState.update { it.copy(isCalculatingRoute = true, errorMessage = null) }
        viewModelScope.launch(dispatcherProvider.io) {
            when (val res = routingRepository.fetchDrivingRoute(origin, destination, originLabel, destinationLabel)) {
                is AppResult.Success -> {
                    val route = res.value
                    val matched = RouteCorridorMatcher.matchCamerasAlongRoute(
                        cameras = _uiState.value.allCameras,
                        polyline = route.points,
                        corridorRadiusMeters = _uiState.value.corridorRadiusMeters.toDouble()
                    )
                    _uiState.update {
                        it.copy(
                            isCalculatingRoute = false,
                            activeRoute = route,
                            corridorCameras = matched,
                            statusMessage = "Ditemukan ${matched.size} CCTV dalam koridor ${it.corridorRadiusMeters}m"
                        )
                    }
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "OSRM route calculation failed: ${res.error.message}", res.error.cause)
                    _uiState.update { it.copy(isCalculatingRoute = false, errorMessage = res.error.message) }
                }
            }
        }
    }

    private fun saveCurrentRoute() {
        val state = _uiState.value
        val route = state.activeRoute
        val dest = state.selectedDestination
        if (route == null || dest == null) {
            _uiState.update { it.copy(statusMessage = "Hitung rute terlebih dahulu sebelum menyimpan.") }
            return
        }
        viewModelScope.launch(dispatcherProvider.io) {
            val title = "${route.originLabel} → ${route.destinationLabel.substringBefore(',')}"
            when (val res = routingRepository.saveRoute(
                title = title,
                origin = state.originPoint,
                destination = GeoPoint(dest.latitude, dest.longitude),
                corridorRadiusMeters = state.corridorRadiusMeters
            )) {
                is AppResult.Success -> _uiState.update { it.copy(statusMessage = "Rute '${res.value.title}' tersimpan") }
                is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.message) }
            }
        }
    }

    companion object {
        private const val TAG = "MapRouteViewModel"
    }
}
