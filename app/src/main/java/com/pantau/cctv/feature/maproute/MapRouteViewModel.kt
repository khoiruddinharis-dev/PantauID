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
import com.pantau.cctv.engine.player.ActivePlayerController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UDF ViewModel powering MapRouteScreen: Nominatim geocoding, OSRM routing,
 * 200m corridor matching, inline single-player map pin live preview, and SavedRoutes.
 */
class MapRouteViewModel(
    private val cameraRepository: CameraRepository,
    private val routingRepository: RoutingRepository,
    private val locationRegionProvider: LocationRegionProvider,
    private val dispatcherProvider: DispatcherProvider,
    logger: AppLogger,
    private val settingsFlow: Flow<AppSettings>? = null,
    private val playerController: ActivePlayerController? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapRouteUiState())
    val uiState: StateFlow<MapRouteUiState> = _uiState.asStateFlow()

    private val routingCoordinator = ScopedMapRoutingCoordinator(
        routingRepository = routingRepository,
        locationRegionProvider = locationRegionProvider,
        dispatcherProvider = dispatcherProvider,
        logger = logger,
        scope = viewModelScope,
        uiState = _uiState
    )

    private var defaultRadiusMeters: Int = 200
    private var userOverrodeRadius: Boolean = false
    private var userSetCustomOrigin: Boolean = false
    private var pendingActiveCityHint: String? = null
    private var pendingPreviewCameraId: String? = null
    private var observedActiveInlineEngine: Boolean = false

    init {
        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.observeCameras().collect { cameras ->
                _uiState.update { state ->
                    val rematched = state.activeRoute?.let { route ->
                        RouteCorridorMatcher.matchCamerasAlongRoute(cameras, route.points, state.corridorRadiusMeters.toDouble())
                    } ?: state.corridorCameras
                    val visible = filterMapCamerasByCategory(cameras, state.selectedCategory)
                    applyDynamicOriginIfEligible(
                        state.copy(allCameras = cameras, visibleMapCameras = visible, corridorCameras = rematched)
                    )
                }
                pendingPreviewCameraId?.takeIf { cameras.isNotEmpty() }?.let { camId ->
                    pendingPreviewCameraId = null
                    openPreviewByCameraId(camId)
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
        playerController?.let { controller ->
            viewModelScope.launch(dispatcherProvider.main) {
                controller.state.collect { engine ->
                    val currentPreview = _uiState.value.previewState ?: return@collect
                    if (engine.isSessionActive && engine.isInlinePreview) observedActiveInlineEngine = true
                    if (!engine.isSessionActive && !observedActiveInlineEngine) return@collect
                    val synced = MapRoutePreviewCoordinator.syncEngineState(currentPreview, engine)
                    if (synced == null) observedActiveInlineEngine = false
                    _uiState.update { it.copy(previewState = synced) }
                }
            }
        }
    }

    fun onEvent(event: MapRouteEvent) {
        when (event) {
            MapRouteEvent.OpenScreen -> openMapScreen(activeCityHint = null)
            is MapRouteEvent.OpenScreenForCity -> openMapScreen(activeCityHint = event.activeCity)
            MapRouteEvent.CloseScreen -> {
                userOverrodeRadius = false
                dismissPreviewInternal(releasePlayer = true)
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
            is MapRouteEvent.SelectMapPin -> handleMapPinSelection(event.resolution)
            is MapRouteEvent.OpenInitialMapPreviewCamera -> openPreviewByCameraId(event.cameraId)
            MapRouteEvent.NextStackedPreview -> stepStackedPreview(1)
            MapRouteEvent.PreviousStackedPreview -> stepStackedPreview(-1)
            MapRouteEvent.TogglePreviewMute -> playerController?.toggleMute()
            MapRouteEvent.RetryPreviewStream -> playerController?.retry()
            MapRouteEvent.DismissCameraPreview -> dismissPreviewInternal(releasePlayer = true)
            MapRouteEvent.PrepareOpenFullPlayer -> dismissPreviewInternal(releasePlayer = false)
            is MapRouteEvent.RunPresetRoute -> {
                userSetCustomOrigin = true
                dismissPreviewInternal(releasePlayer = true)
                _uiState.update {
                    buildRouteEndpointsState(it, event.preset.origin, event.preset.originLabel, event.preset.destinationLabel, event.preset.destination)
                }
                routingCoordinator.fetchRouteAndMatch(event.preset.origin, event.preset.destination, event.preset.originLabel, event.preset.destinationLabel)
            }
            is MapRouteEvent.OpenSavedRoute -> openSavedRoute(event.route)
            is MapRouteEvent.DeleteSavedRoute -> viewModelScope.launch(dispatcherProvider.io) {
                when (val res = routingRepository.deleteSavedRoute(event.routeId)) {
                    is AppResult.Success -> _uiState.update { it.copy(statusMessage = "Rute tersimpan dihapus") }
                    is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.message) }
                }
            }
            MapRouteEvent.UseMyLocationAsOrigin -> {
                userSetCustomOrigin = true
                routingCoordinator.resolveOriginFromDeviceLocation()
            }
            is MapRouteEvent.SetOriginFromMap -> {
                userSetCustomOrigin = true
                val label = "Titik Peta (${"%.4f".format(event.point.latitude)}, ${"%.4f".format(event.point.longitude)})"
                _uiState.update {
                    it.copy(originPoint = event.point, originLabel = label, mapFocusPoint = event.point, mapFocusSequence = it.mapFocusSequence + 1, statusMessage = "Titik asal diatur ke $label")
                }
            }
            is MapRouteEvent.UpdateDestinationQuery -> _uiState.update { it.copy(destinationQuery = event.query, errorMessage = null) }
            MapRouteEvent.SearchDestination -> routingCoordinator.searchPlaces()
            is MapRouteEvent.SelectDestinationPlace -> _uiState.update {
                it.copy(selectedDestination = event.place, destinationQuery = event.place.displayName, searchSuggestions = emptyList(), errorMessage = null)
            }
            is MapRouteEvent.SelectRadius -> updateRadius(event.radiusMeters)
            MapRouteEvent.CalculateRoute -> calculateSelectedRoute()
            MapRouteEvent.SaveCurrentRoute -> routingCoordinator.saveCurrentRoute()
            MapRouteEvent.DismissStatusMessage -> _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
        }
    }

    fun buildPlaylistIdsForSelection(selectedCamera: Camera): List<String> =
        buildContextPlaylistIds(selectedCamera, _uiState.value.corridorCameras, _uiState.value.allCameras)

    private fun openMapScreen(activeCityHint: String?) {
        if (!activeCityHint.isNullOrBlank()) pendingActiveCityHint = activeCityHint
        _uiState.update { state ->
            val radius = if (!userOverrodeRadius && state.activeRoute == null) defaultRadiusMeters else state.corridorRadiusMeters
            applyDynamicOriginIfEligible(state.copy(isVisible = true, corridorRadiusMeters = radius, errorMessage = null))
        }
    }

    private fun applyDynamicOriginIfEligible(state: MapRouteUiState): MapRouteUiState {
        if (userSetCustomOrigin || state.activeRoute != null || state.allCameras.isEmpty()) return state
        val nearby = locationRegionProvider.state.value
        val resolved = resolveDynamicCityOrigin(
            cameras = state.allCameras,
            nearbyCity = if (nearby.isNearbyFilterActive) nearby.selectedCity else null,
            nearbyLat = if (nearby.isNearbyFilterActive) nearby.userLat else null,
            nearbyLon = if (nearby.isNearbyFilterActive) nearby.userLon else null,
            dashboardCity = pendingActiveCityHint
        ) ?: return state
        val (pt, label) = resolved
        return if (pt == state.originPoint && label == state.originLabel) state
        else state.copy(originPoint = pt, originLabel = label, mapFocusPoint = pt, mapFocusZoom = 12.8, mapFocusSequence = state.mapFocusSequence + 1)
    }

    private fun handleMapPinSelection(resolution: MapCameraTapResolution?) {
        if (resolution == null) return dismissPreviewInternal(releasePlayer = true)
        observedActiveInlineEngine = false
        val preview = MapRoutePreviewCoordinator.openPreview(resolution, _uiState.value, playerController)
        _uiState.update { it.copy(previewState = preview) }
    }

    private fun openPreviewByCameraId(cameraId: String) {
        val cameras = _uiState.value.allCameras
        if (cameras.isEmpty()) {
            pendingPreviewCameraId = cameraId
            return
        }
        val resolution = MapRoutePreviewCoordinator.resolveCameraTargetForPreview(cameraId, cameras) ?: return
        val cam = resolution.primaryCamera
        _uiState.update {
            it.copy(mapFocusPoint = GeoPoint(cam.latitude, cam.longitude), mapFocusZoom = 14.8, mapFocusSequence = it.mapFocusSequence + 1)
        }
        handleMapPinSelection(resolution)
    }

    private fun stepStackedPreview(delta: Int) {
        val current = _uiState.value.previewState ?: return
        val next = MapRoutePreviewCoordinator.stepStacked(current, delta, playerController)
        _uiState.update { it.copy(previewState = next) }
    }

    private fun dismissPreviewInternal(releasePlayer: Boolean) {
        val hadPreview = _uiState.value.previewState != null
        observedActiveInlineEngine = false
        _uiState.update { it.copy(previewState = null) }
        if (releasePlayer && hadPreview) playerController?.closeSession()
    }

    private fun updateRadius(radiusMeters: Int) {
        userOverrodeRadius = true
        _uiState.update { state ->
            val updatedMatches = state.activeRoute?.let { route ->
                RouteCorridorMatcher.matchCamerasAlongRoute(state.allCameras, route.points, radiusMeters.toDouble())
            } ?: state.corridorCameras
            state.copy(corridorRadiusMeters = radiusMeters, corridorCameras = updatedMatches)
        }
    }

    private fun openSavedRoute(saved: SavedRoute) {
        userSetCustomOrigin = true
        val (originName, destName) = parseSavedRouteLabels(saved)
        val origin = GeoPoint(saved.originLat, saved.originLon)
        val destination = GeoPoint(saved.destLat, saved.destLon)
        userOverrodeRadius = true
        _uiState.update {
            buildRouteEndpointsState(it, origin, originName, destName, destination, saved.corridorRadiusMeters, openScreen = true)
        }
        routingCoordinator.fetchRouteAndMatch(origin, destination, originName, destName)
    }

    private fun calculateSelectedRoute() {
        val current = _uiState.value
        val dest = current.selectedDestination ?: return routingCoordinator.searchPlaces()
        routingCoordinator.fetchRouteAndMatch(current.originPoint, GeoPoint(dest.latitude, dest.longitude), current.originLabel, dest.displayName)
    }
}
