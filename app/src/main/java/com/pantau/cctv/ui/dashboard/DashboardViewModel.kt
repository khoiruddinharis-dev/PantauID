package com.pantau.cctv.ui.dashboard

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.feature.maproute.RoutingRepository
import com.pantau.cctv.ui.navigation.PantauNavTab
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

/**
 * UDF ViewModel powering Beranda, Pantau, Daftar, Top Bar action sheets, and Sekitar Saya location mode.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val cameraRepository: CameraRepository,
    private val harvester: StaggeredSequentialHarvester,
    private val powerGuard: DevicePowerGuard,
    private val locationRegionProvider: LocationRegionProvider,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val timeProvider: () -> LocalTime = { LocalTime.now() },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val routingRepository: RoutingRepository? = null
) : ViewModel() {

    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val filterCriteria = MutableStateFlow(DashboardFilterCriteria())
    private var lastVisibleIds: List<String> = emptyList()
    private var allCamerasSnapshot: List<Camera> = emptyList()

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        startClockTicker()
        seedCatalogAndObserve()
    }

    fun onEvent(event: DashboardEvent) {
        when (event) {
            is DashboardEvent.SelectTab -> _uiState.update { it.copy(selectedTab = event.tab) }
            is DashboardEvent.SelectDensityMode -> _uiState.update { it.copy(densityMode = event.mode) }
            is DashboardEvent.SelectCity -> {
                locationRegionProvider.deactivateNearby()
                filterCriteria.update { it.copy(city = event.city) }
                _uiState.update { it.copy(selectedCity = event.city) }
            }
            is DashboardEvent.OpenCityInMonitor -> {
                locationRegionProvider.deactivateNearby()
                filterCriteria.update { it.copy(city = event.city) }
                _uiState.update { it.copy(selectedTab = PantauNavTab.MONITOR, selectedCity = event.city) }
            }
            is DashboardEvent.UpdateSearchQuery -> {
                filterCriteria.update { it.copy(query = event.query) }
                _uiState.update { it.copy(searchQuery = event.query) }
            }
            DashboardEvent.ToggleHideOffline -> {
                val nextValue = !_uiState.value.hideOffline
                filterCriteria.update { it.copy(hideOffline = nextValue) }
                _uiState.update { it.copy(hideOffline = nextValue) }
            }
            DashboardEvent.OnNearbyChipClicked -> handleNearbyChipClick()
            DashboardEvent.ActivateNearbyWithGps -> activateNearbyWithBalancedLocation()
            is DashboardEvent.SelectManualNearbyCity -> activateManualFallbackCity(event.city)
            DashboardEvent.DismissNearbyPrompt -> _uiState.update { it.copy(activeSheet = ActiveTopSheet.NONE) }
            is DashboardEvent.ToggleFavorite -> viewModelScope.launch(dispatcherProvider.io) {
                cameraRepository.toggleFavorite(event.cameraId)
            }
            is DashboardEvent.OnVisibleCamerasChanged -> {
                if (event.cameraIds != lastVisibleIds) {
                    lastVisibleIds = event.cameraIds
                    harvester.updateVisiblePriorities(event.cameraIds)
                }
            }
            is DashboardEvent.OnCameraSelected -> viewModelScope.launch(dispatcherProvider.io) {
                cameraRepository.markWatched(event.camera.id, clockMs())
            }
            is DashboardEvent.OpenTopSheet -> _uiState.update { it.copy(activeSheet = event.sheet) }
            DashboardEvent.DismissTopSheet -> _uiState.update { it.copy(activeSheet = ActiveTopSheet.NONE) }
            DashboardEvent.TriggerHealthCheckAll -> runHealthCheckAll()
            DashboardEvent.ClearWatchHistory -> viewModelScope.launch(dispatcherProvider.io) {
                cameraRepository.clearWatchHistory()
                _uiState.update { it.copy(statusMessage = "Riwayat tontonan dibersihkan") }
            }
            is DashboardEvent.OpenSavedRoute -> Unit
            is DashboardEvent.DeleteSavedRoute -> viewModelScope.launch(dispatcherProvider.io) {
                routingRepository?.deleteSavedRoute(event.routeId)
                _uiState.update { it.copy(statusMessage = "Rute tersimpan dihapus") }
            }
            DashboardEvent.DismissStatusMessage -> _uiState.update { it.copy(statusMessage = null) }
        }
    }

    private fun handleNearbyChipClick() {
        if (_uiState.value.isNearbyActive) {
            locationRegionProvider.deactivateNearby()
            filterCriteria.update { it.copy(city = null) }
            _uiState.update {
                it.copy(
                    isNearbyActive = false,
                    nearbyCity = null,
                    selectedCity = null,
                    distanceMetersByCameraId = emptyMap()
                )
            }
            return
        }
        if (locationRegionProvider.hasLocationPermission()) {
            activateNearbyWithBalancedLocation()
        } else {
            _uiState.update { it.copy(activeSheet = ActiveTopSheet.NEARBY_CHOOSER) }
        }
    }

    private fun activateNearbyWithBalancedLocation() {
        _uiState.update { it.copy(isResolvingLocation = true, activeSheet = ActiveTopSheet.NONE) }
        viewModelScope.launch(dispatcherProvider.io) {
            val resolved = locationRegionProvider.activateNearby(allCamerasSnapshot)
            filterCriteria.update { it.copy(city = resolved.selectedCity) }
            _uiState.update {
                it.copy(
                    isResolvingLocation = false,
                    selectedCity = resolved.selectedCity,
                    statusMessage = resolved.statusNote
                )
            }
        }
    }

    private fun activateManualFallbackCity(city: String) {
        _uiState.update { it.copy(activeSheet = ActiveTopSheet.NONE) }
        viewModelScope.launch(dispatcherProvider.io) {
            val resolved = locationRegionProvider.selectManualFallbackCity(city)
            filterCriteria.update { it.copy(city = resolved.selectedCity) }
            _uiState.update {
                it.copy(
                    selectedCity = resolved.selectedCity,
                    statusMessage = resolved.statusNote
                )
            }
        }
    }

    private fun runHealthCheckAll() {
        if (_uiState.value.isCheckingHealth) return
        _uiState.update { it.copy(isCheckingHealth = true) }
        viewModelScope.launch(dispatcherProvider.io) {
            when (val result = cameraRepository.refreshHealthAll()) {
                is AppResult.Success -> {
                    val summary = result.value
                    _uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            lastHealthSummary = summary,
                            statusMessage = "Cek selesai: ${summary.onlineCount}/${summary.totalChecked} kamera online"
                        )
                    }
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "Health check failed: ${result.error.message}", result.error.cause)
                    _uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            statusMessage = "Gagal memeriksa server: ${result.error.message}"
                        )
                    }
                }
            }
        }
    }

    private fun seedCatalogAndObserve() {
        viewModelScope.launch(dispatcherProvider.io) {
            when (val seedResult = cameraRepository.seedIfEmpty()) {
                is AppResult.Failure -> {
                    logger.warn(TAG, "Seed error: ${seedResult.error.message}", seedResult.error.cause)
                    _uiState.update { it.copy(statusMessage = seedResult.error.message) }
                }
                is AppResult.Success -> Unit
            }
        }

        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.observeCameras().collect { allCameras ->
                allCamerasSnapshot = allCameras
                harvester.enqueueCameras(allCameras, lastVisibleIds)
                _uiState.update { state ->
                    state.copy(
                        allCamerasCount = allCameras.size,
                        totalOnlineCount = allCameras.count { it.isOnline },
                        favoriteCameras = allCameras.filter { it.isFavorite }
                    )
                }
            }
        }

        viewModelScope.launch(dispatcherProvider.io) {
            combine(filterCriteria, locationRegionProvider.state) { criteria, nearby ->
                criteria to nearby
            }.flatMapLatest { (criteria, nearby) ->
                val effectiveCity = if (nearby.isNearbyFilterActive) nearby.selectedCity else criteria.city
                cameraRepository.observeCameras(
                    cityFilter = effectiveCity,
                    searchQuery = criteria.query,
                    hideOffline = criteria.hideOffline
                ).combine(MutableStateFlow(nearby)) { filtered, nearbyState ->
                    orderFilteredByNearby(filtered, nearbyState, allCamerasSnapshot)
                }
            }.collect { (orderedCameras, distances, nearbyState) ->
                _uiState.update { state ->
                    state.copy(
                        cameras = orderedCameras,
                        selectedCity = if (nearbyState.isNearbyFilterActive) nearbyState.selectedCity else state.selectedCity,
                        isNearbyActive = nearbyState.isNearbyFilterActive,
                        nearbyCity = nearbyState.selectedCity,
                        nearbySourceMode = nearbyState.sourceMode,
                        distanceMetersByCameraId = distances
                    )
                }
            }
        }

        viewModelScope.launch(dispatcherProvider.io) {
            combine(
                cameraRepository.observeRegions(),
                cameraRepository.observeWatchHistory(),
                harvester.thumbnails,
                powerGuard.policyState,
                routingRepository?.observeSavedRoutes() ?: flowOf(emptyList())
            ) { regions, history, thumbs, power, saved ->
                DashboardQuadState(regions, history, thumbs, power, saved)
            }.collect { combined ->
                _uiState.update { state ->
                    state.copy(
                        regions = combined.regions,
                        watchHistory = combined.history,
                        thumbnails = combined.thumbnails,
                        powerPolicy = combined.powerPolicy,
                        savedRoutes = combined.savedRoutes
                    )
                }
            }
        }
    }

    private fun createInitialState(): DashboardUiState {
        val now = timeProvider()
        return DashboardUiState(
            greetingText = TimeLabelFormatter.formatGreetingUpper(now.hour),
            formattedClock = now.format(clockFormatter)
        )
    }

    private fun startClockTicker() {
        viewModelScope.launch(dispatcherProvider.default) {
            while (isActive) {
                val now = timeProvider()
                val formatted = now.format(clockFormatter)
                val greeting = TimeLabelFormatter.formatGreetingUpper(now.hour)
                _uiState.update { current ->
                    if (current.formattedClock == formatted && current.greetingText == greeting) {
                        current
                    } else {
                        current.copy(formattedClock = formatted, greetingText = greeting)
                    }
                }
                delay(1_000L)
            }
        }
    }

    companion object {
        private const val TAG = "DashboardViewModel"
    }
}
