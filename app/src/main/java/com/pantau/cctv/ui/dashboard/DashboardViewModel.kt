package com.pantau.cctv.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.feature.maproute.RoutingRepository
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * UDF ViewModel powering Beranda, Pantau, Daftar, Top Bar sheets, Smart Search, and Java Toll mode.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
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
    private val rawSearchInput = MutableStateFlow("")
    private var lastVisibleIds: List<String> = emptyList()
    private var allCamerasSnapshot: List<Camera> = emptyList()

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val healthCoordinator = ScopedHealthCheckCoordinator(
        cameraRepository = cameraRepository,
        dispatcherProvider = dispatcherProvider,
        logger = logger,
        scope = viewModelScope,
        uiState = _uiState
    )

    init {
        startClockTicker()
        observeDebouncedSearch()
        seedCatalogAndObserve()
    }

    fun onEvent(event: DashboardEvent) {
        when (event) {
            is DashboardEvent.SelectTab -> _uiState.update { it.copy(selectedTab = event.tab) }
            is DashboardEvent.SelectDensityMode -> _uiState.update { it.copy(densityMode = event.mode) }
            is DashboardEvent.SelectCategory -> applyCategorySelection(event.category, locationRegionProvider, filterCriteria, _uiState, allCamerasSnapshot)
            is DashboardEvent.SelectCity -> applyCitySelection(event.city, false, locationRegionProvider, rawSearchInput, filterCriteria, _uiState, allCamerasSnapshot)
            is DashboardEvent.OpenCityInMonitor -> applyCitySelection(event.city, true, locationRegionProvider, rawSearchInput, filterCriteria, _uiState, allCamerasSnapshot)
            is DashboardEvent.SelectTollRoad -> applyTollRoadSelection(event.tollRoadName, locationRegionProvider, filterCriteria, _uiState)
            is DashboardEvent.UpdateSearchQuery -> updateSearchSuggestionsState(event.query, rawSearchInput, filterCriteria, _uiState)
            is DashboardEvent.ApplySearchSuggestion -> applySearchSuggestionSelection(event.target, locationRegionProvider, rawSearchInput, filterCriteria, _uiState, allCamerasSnapshot)
            DashboardEvent.ToggleHideOffline -> {
                val nextValue = !_uiState.value.hideOffline
                filterCriteria.update { it.copy(hideOffline = nextValue) }
                val synced = computeSyncedMonitorRegions(allCamerasSnapshot, _uiState.value.regions, _uiState.value.selectedCategory, nextValue)
                _uiState.update { it.copy(hideOffline = nextValue, filterBarRegions = synced) }
            }
            is DashboardEvent.ApplyEmptyStateFallback -> applyEmptyStateFallbackSelection(
                event.targetCategory, locationRegionProvider, filterCriteria, _uiState, allCamerasSnapshot
            )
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
            is DashboardEvent.OpenTopSheet -> _uiState.update {
                it.copy(activeSheet = event.sheet, healthCheckScopeLabel = resolveHealthScopeLabel(it))
            }
            DashboardEvent.DismissTopSheet -> _uiState.update { it.copy(activeSheet = ActiveTopSheet.NONE) }
            DashboardEvent.TriggerHealthCheckAll -> healthCoordinator.startCheck()
            DashboardEvent.StopHealthCheck -> healthCoordinator.stop()
            DashboardEvent.ClearWatchHistory -> viewModelScope.launch(dispatcherProvider.io) {
                cameraRepository.clearWatchHistory()
                _uiState.update { it.copy(statusMessage = "Riwayat tontonan dibersihkan") }
            }
            is DashboardEvent.DeleteSavedRoute -> viewModelScope.launch(dispatcherProvider.io) {
                routingRepository?.deleteSavedRoute(event.routeId)
                _uiState.update { it.copy(statusMessage = "Rute tersimpan dihapus") }
            }
            is DashboardEvent.OpenSavedRoute,
            DashboardEvent.RequestCatalogSyncFromEmpty,
            DashboardEvent.RequestManualCameraFromEmpty -> Unit
            DashboardEvent.DismissStatusMessage -> _uiState.update { it.copy(statusMessage = null) }
        }
    }

    private fun observeDebouncedSearch() {
        viewModelScope.launch(dispatcherProvider.main) {
            rawSearchInput
                .debounce(SEARCH_DEBOUNCE_MS)
                .distinctUntilChanged()
                .collect { debounced ->
                    filterCriteria.update { it.copy(query = debounced) }
                }
        }
    }

    private fun handleNearbyChipClick() {
        if (_uiState.value.isNearbyActive) {
            locationRegionProvider.deactivateNearby()
            filterCriteria.update { it.copy(city = null) }
            _uiState.update {
                it.copy(isNearbyActive = false, nearbyCity = null, selectedCity = null, distanceMetersByCameraId = emptyMap())
            }
            return
        }
        if (locationRegionProvider.hasLocationPermission()) activateNearbyWithBalancedLocation()
        else _uiState.update { it.copy(activeSheet = ActiveTopSheet.NEARBY_CHOOSER) }
    }

    private fun activateNearbyWithBalancedLocation() {
        _uiState.update { it.copy(isResolvingLocation = true, activeSheet = ActiveTopSheet.NONE) }
        viewModelScope.launch(dispatcherProvider.io) {
            val resolved = locationRegionProvider.activateNearby(allCamerasSnapshot)
            filterCriteria.update { it.copy(category = DashboardFilterCategory.ALL, city = resolved.selectedCity, tollRoadName = null) }
            _uiState.update {
                it.copy(
                    isResolvingLocation = false,
                    selectedCategory = DashboardFilterCategory.ALL,
                    selectedCity = resolved.selectedCity,
                    selectedTollRoad = null,
                    statusMessage = resolved.statusNote
                )
            }
        }
    }

    private fun activateManualFallbackCity(city: String) {
        _uiState.update { it.copy(activeSheet = ActiveTopSheet.NONE) }
        rawSearchInput.value = ""
        viewModelScope.launch(dispatcherProvider.io) {
            val resolved = locationRegionProvider.selectManualFallbackCity(city)
            filterCriteria.update { it.copy(category = DashboardFilterCategory.ALL, city = resolved.selectedCity, tollRoadName = null, query = "") }
            _uiState.update {
                val synced = computeSyncedMonitorRegions(allCamerasSnapshot, it.regions, DashboardFilterCategory.ALL, it.hideOffline)
                it.copy(
                    selectedCategory = DashboardFilterCategory.ALL,
                    selectedCity = resolved.selectedCity,
                    selectedTollRoad = null,
                    searchQuery = "",
                    searchSuggestions = emptyList(),
                    filterBarRegions = synced,
                    statusMessage = resolved.statusNote
                )
            }
        }
    }

    private fun seedCatalogAndObserve() {
        viewModelScope.launch(dispatcherProvider.io) {
            val seedResult = cameraRepository.seedIfEmpty()
            if (seedResult is AppResult.Failure) {
                logger.warn(TAG, "Seed error: ${seedResult.error.message}", seedResult.error.cause)
                _uiState.update { it.copy(statusMessage = seedResult.error.message) }
            }
        }
        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.observeCameras().collect { allCameras ->
                allCamerasSnapshot = allCameras
                harvester.enqueueCameras(allCameras, lastVisibleIds)
                val (streetCount, tollCount, corridors) = buildCatalogTotals(allCameras)
                _uiState.update { state ->
                    val synced = computeSyncedMonitorRegions(allCameras, state.regions, state.selectedCategory, state.hideOffline)
                    state.copy(
                        allCamerasCount = allCameras.size,
                        streetCamerasCount = streetCount,
                        tollCamerasCount = tollCount,
                        tollCorridors = corridors,
                        filterBarRegions = synced,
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
                cameraRepository.observeCamerasFiltered(
                    cityFilter = effectiveCity,
                    categoryFilter = criteria.category.toDomainCategoryOrNull(),
                    tollRoadFilter = criteria.tollRoadName,
                    searchQuery = criteria.query,
                    hideOffline = criteria.hideOffline
                ).combine(MutableStateFlow(nearby)) { filtered, nearbyState ->
                    val ordered = orderFilteredByNearby(filtered, nearbyState, allCamerasSnapshot, criteria.category)
                    val fallback = computeEmptyStateFallback(ordered.first, allCamerasSnapshot, criteria, effectiveCity)
                    ordered to fallback
                }
            }.collect { (triple, fallback) ->
                val (orderedCameras, distances, nearbyState) = triple
                _uiState.update { state ->
                    val synced = computeSyncedMonitorRegions(allCamerasSnapshot, state.regions, state.selectedCategory, state.hideOffline)
                    val next = state.copy(
                        cameras = orderedCameras,
                        selectedCity = if (nearbyState.isNearbyFilterActive) nearbyState.selectedCity else state.selectedCity,
                        isNearbyActive = nearbyState.isNearbyFilterActive,
                        nearbyCity = nearbyState.selectedCity,
                        nearbySourceMode = nearbyState.sourceMode,
                        distanceMetersByCameraId = distances,
                        filterBarRegions = synced,
                        emptyStateFallback = fallback
                    )
                    next.copy(healthCheckScopeLabel = resolveHealthScopeLabel(next))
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
                        filterBarRegions = if (allCamerasSnapshot.isEmpty()) combined.regions else state.filterBarRegions,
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
        return DashboardUiState(greetingText = TimeLabelFormatter.formatGreetingUpper(now.hour), formattedClock = now.format(clockFormatter))
    }

    private fun startClockTicker() {
        viewModelScope.launch(dispatcherProvider.default) {
            while (isActive) {
                val now = timeProvider()
                val formatted = now.format(clockFormatter)
                val greeting = TimeLabelFormatter.formatGreetingUpper(now.hour)
                _uiState.update { current ->
                    if (current.formattedClock == formatted && current.greetingText == greeting) current
                    else current.copy(formattedClock = formatted, greetingText = greeting)
                }
                delay(1_000L)
            }
        }
    }

    companion object {
        private const val TAG = "DashboardViewModel"
        private const val SEARCH_DEBOUNCE_MS = 220L
    }
}
