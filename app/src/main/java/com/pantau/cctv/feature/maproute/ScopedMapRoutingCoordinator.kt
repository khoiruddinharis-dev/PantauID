package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.core.geo.RouteCorridorMatcher
import com.pantau.cctv.core.location.LocationRegionProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class ScopedMapRoutingCoordinator(
    private val routingRepository: RoutingRepository,
    private val locationRegionProvider: LocationRegionProvider,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<MapRouteUiState>
) {

    fun resolveOriginFromDeviceLocation() {
        scope.launch(dispatcherProvider.io) {
            val state = locationRegionProvider.activateNearby(uiState.value.allCameras)
            val lat = state.userLat
            val lon = state.userLon
            if (lat != null && lon != null) {
                val citySuffix = state.selectedCity?.let { " ($it)" }.orEmpty()
                val pt = GeoPoint(lat, lon)
                uiState.update {
                    it.copy(
                        originPoint = pt,
                        originLabel = "Lokasi Saya$citySuffix",
                        mapFocusPoint = pt,
                        mapFocusZoom = 13.2,
                        mapFocusSequence = it.mapFocusSequence + 1,
                        statusMessage = "Titik asal memakai lokasi perangkat$citySuffix"
                    )
                }
            } else {
                fallbackOriginFromCameras(uiState.value.allCameras, state.selectedCity)?.let { (pt, lbl) ->
                    uiState.update {
                        it.copy(
                            originPoint = pt,
                            originLabel = lbl,
                            mapFocusPoint = pt,
                            mapFocusZoom = 13.0,
                            mapFocusSequence = it.mapFocusSequence + 1,
                            statusMessage = "GPS tidak tersedia, memakai $lbl"
                        )
                    }
                }
            }
        }
    }

    fun searchPlaces() {
        val query = uiState.value.destinationQuery
        if (uiState.value.isSearchingPlaces) return
        uiState.update { it.copy(isSearchingPlaces = true, errorMessage = null) }
        scope.launch(dispatcherProvider.io) {
            when (val res = routingRepository.searchPlaces(query)) {
                is AppResult.Success -> uiState.update {
                    it.copy(
                        isSearchingPlaces = false,
                        searchSuggestions = res.value,
                        selectedDestination = res.value.firstOrNull() ?: it.selectedDestination,
                        statusMessage = if (res.value.isEmpty()) "Alamat tujuan tidak ditemukan" else null
                    )
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "Geocoding error: ${res.error.message}", res.error.cause)
                    uiState.update { it.copy(isSearchingPlaces = false, errorMessage = res.error.message) }
                }
            }
        }
    }

    fun fetchRouteAndMatch(
        origin: GeoPoint,
        destination: GeoPoint,
        originLabel: String,
        destinationLabel: String
    ) {
        if (uiState.value.isCalculatingRoute) return
        uiState.update { it.copy(isCalculatingRoute = true, errorMessage = null) }
        scope.launch(dispatcherProvider.io) {
            when (val res = routingRepository.fetchDrivingRoute(origin, destination, originLabel, destinationLabel)) {
                is AppResult.Success -> {
                    val route = res.value
                    val matched = RouteCorridorMatcher.matchCamerasAlongRoute(
                        cameras = uiState.value.allCameras,
                        polyline = route.points,
                        corridorRadiusMeters = uiState.value.corridorRadiusMeters.toDouble()
                    )
                    uiState.update {
                        it.copy(
                            isCalculatingRoute = false,
                            activeRoute = route,
                            corridorCameras = matched,
                            statusMessage = "Ditemukan ${matched.size} CCTV dalam koridor ${it.corridorRadiusMeters}m"
                        )
                    }
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "OSRM route failed: ${res.error.message}", res.error.cause)
                    uiState.update { it.copy(isCalculatingRoute = false, errorMessage = res.error.message) }
                }
            }
        }
    }

    fun saveCurrentRoute() {
        val state = uiState.value
        val route = state.activeRoute
        val dest = state.selectedDestination
        if (route == null || dest == null) {
            uiState.update { it.copy(statusMessage = "Hitung rute terlebih dahulu sebelum menyimpan.") }
            return
        }
        scope.launch(dispatcherProvider.io) {
            val title = "${route.originLabel} → ${route.destinationLabel.substringBefore(',')}"
            when (val res = routingRepository.saveRoute(
                title = title,
                origin = state.originPoint,
                destination = GeoPoint(dest.latitude, dest.longitude),
                corridorRadiusMeters = state.corridorRadiusMeters
            )) {
                is AppResult.Success -> uiState.update { it.copy(statusMessage = "Rute '${res.value.title}' tersimpan") }
                is AppResult.Failure -> uiState.update { it.copy(errorMessage = res.error.message) }
            }
        }
    }

    companion object {
        private const val TAG = "MapRoutingCoordinator"
    }
}
