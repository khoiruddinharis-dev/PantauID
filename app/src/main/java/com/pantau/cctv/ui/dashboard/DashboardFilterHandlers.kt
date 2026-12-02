package com.pantau.cctv.ui.dashboard

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.SearchSuggestionTarget
import com.pantau.cctv.domain.model.SmartCameraSearchEngine
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.ui.navigation.PantauNavTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun applyCategorySelection(
    category: DashboardFilterCategory,
    locationRegionProvider: LocationRegionProvider,
    filterCriteria: MutableStateFlow<DashboardFilterCriteria>,
    uiState: MutableStateFlow<DashboardUiState>,
    allCamerasSnapshot: List<Camera> = emptyList()
) {
    locationRegionProvider.deactivateNearby()
    val nextToll = if (category == DashboardFilterCategory.TOLL) uiState.value.selectedTollRoad else null
    filterCriteria.update { it.copy(category = category, tollRoadName = nextToll) }
    uiState.update {
        val synced = computeSyncedMonitorRegions(allCamerasSnapshot, it.regions, category, it.hideOffline)
        it.copy(
            selectedCategory = category,
            selectedTollRoad = nextToll,
            filterBarRegions = synced,
            isNearbyActive = false
        )
    }
}

internal fun applyCitySelection(
    city: String?,
    openMonitorTab: Boolean,
    locationRegionProvider: LocationRegionProvider,
    rawSearchInput: MutableStateFlow<String>,
    filterCriteria: MutableStateFlow<DashboardFilterCriteria>,
    uiState: MutableStateFlow<DashboardUiState>,
    allCamerasSnapshot: List<Camera> = emptyList()
) {
    locationRegionProvider.deactivateNearby()
    val nextCategory = if (openMonitorTab) DashboardFilterCategory.ALL else uiState.value.selectedCategory
    val nextQuery = if (openMonitorTab) "" else filterCriteria.value.query
    if (openMonitorTab) rawSearchInput.value = ""
    filterCriteria.update { it.copy(category = nextCategory, city = city, tollRoadName = null, query = nextQuery) }
    uiState.update {
        val synced = computeSyncedMonitorRegions(allCamerasSnapshot, it.regions, nextCategory, it.hideOffline)
        it.copy(
            selectedTab = if (openMonitorTab) PantauNavTab.MONITOR else it.selectedTab,
            selectedCategory = nextCategory,
            selectedCity = city,
            selectedTollRoad = null,
            searchQuery = if (openMonitorTab) "" else it.searchQuery,
            searchSuggestions = if (openMonitorTab) emptyList() else it.searchSuggestions,
            filterBarRegions = synced,
            isNearbyActive = false
        )
    }
}

internal fun applyEmptyStateFallbackSelection(
    targetCategory: DashboardFilterCategory,
    locationRegionProvider: LocationRegionProvider,
    filterCriteria: MutableStateFlow<DashboardFilterCriteria>,
    uiState: MutableStateFlow<DashboardUiState>,
    allCamerasSnapshot: List<Camera> = emptyList()
) {
    locationRegionProvider.deactivateNearby()
    val clearHideOffline = filterCriteria.value.hideOffline && targetCategory == filterCriteria.value.category
    val nextHideOffline = if (clearHideOffline) false else filterCriteria.value.hideOffline
    filterCriteria.update {
        it.copy(category = targetCategory, tollRoadName = null, hideOffline = nextHideOffline)
    }
    uiState.update {
        val synced = computeSyncedMonitorRegions(allCamerasSnapshot, it.regions, targetCategory, nextHideOffline)
        it.copy(
            selectedCategory = targetCategory,
            selectedTollRoad = null,
            hideOffline = nextHideOffline,
            filterBarRegions = synced,
            isNearbyActive = false
        )
    }
}

internal fun applyTollRoadSelection(
    roadName: String?,
    locationRegionProvider: LocationRegionProvider,
    filterCriteria: MutableStateFlow<DashboardFilterCriteria>,
    uiState: MutableStateFlow<DashboardUiState>
) {
    locationRegionProvider.deactivateNearby()
    filterCriteria.update { it.copy(category = DashboardFilterCategory.TOLL, city = null, tollRoadName = roadName) }
    uiState.update {
        it.copy(
            selectedCategory = DashboardFilterCategory.TOLL,
            selectedCity = null,
            selectedTollRoad = roadName,
            isNearbyActive = false
        )
    }
}

internal fun applySearchSuggestionSelection(
    target: SearchSuggestionTarget,
    locationRegionProvider: LocationRegionProvider,
    rawSearchInput: MutableStateFlow<String>,
    filterCriteria: MutableStateFlow<DashboardFilterCriteria>,
    uiState: MutableStateFlow<DashboardUiState>,
    allCamerasSnapshot: List<Camera> = emptyList()
) {
    rawSearchInput.value = ""
    locationRegionProvider.deactivateNearby()
    when (target) {
        is SearchSuggestionTarget.City -> {
            filterCriteria.update {
                it.copy(category = DashboardFilterCategory.ALL, city = target.cityName, tollRoadName = null, query = "")
            }
            uiState.update {
                val synced = computeSyncedMonitorRegions(allCamerasSnapshot, it.regions, DashboardFilterCategory.ALL, it.hideOffline)
                it.copy(
                    selectedCategory = DashboardFilterCategory.ALL,
                    selectedCity = target.cityName,
                    selectedTollRoad = null,
                    searchQuery = "",
                    searchSuggestions = emptyList(),
                    filterBarRegions = synced,
                    isNearbyActive = false
                )
            }
        }
        is SearchSuggestionTarget.TollRoad -> {
            filterCriteria.update {
                it.copy(category = DashboardFilterCategory.TOLL, city = null, tollRoadName = target.tollRoadName, query = "")
            }
            uiState.update {
                val synced = computeSyncedMonitorRegions(allCamerasSnapshot, it.regions, DashboardFilterCategory.TOLL, it.hideOffline)
                it.copy(
                    selectedCategory = DashboardFilterCategory.TOLL,
                    selectedCity = null,
                    selectedTollRoad = target.tollRoadName,
                    searchQuery = "",
                    searchSuggestions = emptyList(),
                    filterBarRegions = synced,
                    isNearbyActive = false
                )
            }
        }
    }
}

internal fun updateSearchSuggestionsState(
    query: String,
    rawSearchInput: MutableStateFlow<String>,
    filterCriteria: MutableStateFlow<DashboardFilterCriteria>,
    uiState: MutableStateFlow<DashboardUiState>
) {
    rawSearchInput.value = query
    if (query.isBlank()) {
        filterCriteria.update { it.copy(query = "") }
    }
    uiState.update { state ->
        val suggestions = SmartCameraSearchEngine.buildSuggestions(
            query = query,
            regions = state.regions,
            tollCorridors = state.tollCorridors
        )
        state.copy(searchQuery = query, searchSuggestions = suggestions)
    }
}

internal class ScopedHealthCheckCoordinator(
    private val cameraRepository: CameraRepository,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<DashboardUiState>
) {
    private var activeJob: Job? = null

    fun startCheck() {
        val snapshot = uiState.value
        if (snapshot.isCheckingHealth) return
        val targetIds = snapshot.cameras.map { it.id }
        val scopeLabel = resolveHealthScopeLabel(snapshot)
        uiState.update {
            it.copy(
                isCheckingHealth = true,
                healthCheckScopeLabel = scopeLabel,
                healthCheckProgress = 0 to targetIds.size
            )
        }
        activeJob = scope.launch(dispatcherProvider.io) {
            when (val result = cameraRepository.refreshHealthScoped(targetIds) { checked, total ->
                uiState.update { it.copy(healthCheckProgress = checked to total) }
            }) {
                is AppResult.Success -> {
                    val summary = result.value
                    uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            healthCheckProgress = null,
                            lastHealthSummary = summary,
                            statusMessage = "Cek selesai ($scopeLabel): ${summary.onlineCount}/${summary.totalChecked} kamera online"
                        )
                    }
                }
                is AppResult.Failure -> {
                    logger.warn("DashboardHealth", "Health check failed: ${result.error.message}", result.error.cause)
                    uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            healthCheckProgress = null,
                            statusMessage = "Gagal memeriksa server: ${result.error.message}"
                        )
                    }
                }
            }
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        uiState.update {
            it.copy(
                isCheckingHealth = false,
                healthCheckProgress = null,
                statusMessage = "Pemeriksaan server dihentikan"
            )
        }
    }
}
