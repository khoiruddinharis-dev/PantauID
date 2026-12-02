package com.pantau.cctv.ui.dashboard

import com.pantau.cctv.core.location.LocationSourceMode
import com.pantau.cctv.core.power.PowerPolicyState
import com.pantau.cctv.domain.grid.GridDensityMode
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.domain.model.SearchSuggestionChip
import com.pantau.cctv.domain.model.SearchSuggestionTarget
import com.pantau.cctv.domain.model.TollCorridorSummary
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.engine.thumbnail.ThumbnailEntry
import com.pantau.cctv.ui.navigation.PantauNavTab

enum class ActiveTopSheet {
    NONE,
    HISTORY,
    HEALTH,
    NEARBY_CHOOSER
}

enum class DashboardFilterCategory(val label: String, val tagSuffix: String) {
    ALL("Semua", "all"),
    STREET("🏙️ Jalan Kota", "street"),
    TOLL("🛣️ Jalan Tol Jawa", "toll")
}

data class CategoryFallbackInfo(
    val targetLabel: String,
    val tollCount: Int,
    val streetCount: Int,
    val allCount: Int,
    val offlineHiddenCount: Int = 0
)

data class DashboardUiState(
    val selectedTab: PantauNavTab = PantauNavTab.MONITOR,
    val densityMode: GridDensityMode = GridDensityMode.AUTO,
    val greetingText: String = "SELAMAT SIANG",
    val formattedClock: String = "00:00:00",
    val cameras: List<Camera> = emptyList(),
    val allCamerasCount: Int = 0,
    val streetCamerasCount: Int = 0,
    val tollCamerasCount: Int = 0,
    val totalOnlineCount: Int = 0,
    val regions: List<RegionSummary> = emptyList(),
    val filterBarRegions: List<RegionSummary> = emptyList(),
    val tollCorridors: List<TollCorridorSummary> = emptyList(),
    val emptyStateFallback: CategoryFallbackInfo? = null,
    val selectedCategory: DashboardFilterCategory = DashboardFilterCategory.ALL,
    val selectedCity: String? = null,
    val selectedTollRoad: String? = null,
    val searchQuery: String = "",
    val searchSuggestions: List<SearchSuggestionChip> = emptyList(),
    val hideOffline: Boolean = false,
    val isNearbyActive: Boolean = false,
    val nearbyCity: String? = null,
    val nearbySourceMode: LocationSourceMode = LocationSourceMode.MANUAL_FALLBACK,
    val distanceMetersByCameraId: Map<String, Double> = emptyMap(),
    val isResolvingLocation: Boolean = false,
    val thumbnails: Map<String, ThumbnailEntry> = emptyMap(),
    val watchHistory: List<Camera> = emptyList(),
    val favoriteCameras: List<Camera> = emptyList(),
    val savedRoutes: List<SavedRoute> = emptyList(),
    val powerPolicy: PowerPolicyState = PowerPolicyState(),
    val activeSheet: ActiveTopSheet = ActiveTopSheet.NONE,
    val isCheckingHealth: Boolean = false,
    val healthCheckProgress: Pair<Int, Int>? = null,
    val healthCheckScopeLabel: String = "Semua Kamera",
    val lastHealthSummary: HealthRefreshSummary? = null,
    val statusMessage: String? = null
)

sealed interface DashboardEvent {
    data class SelectTab(val tab: PantauNavTab) : DashboardEvent
    data class SelectDensityMode(val mode: GridDensityMode) : DashboardEvent
    data class SelectCategory(val category: DashboardFilterCategory) : DashboardEvent
    data class SelectCity(val city: String?) : DashboardEvent
    data class SelectTollRoad(val tollRoadName: String?) : DashboardEvent
    data class OpenCityInMonitor(val city: String) : DashboardEvent
    data class UpdateSearchQuery(val query: String) : DashboardEvent
    data class ApplySearchSuggestion(val target: SearchSuggestionTarget) : DashboardEvent
    data object ToggleHideOffline : DashboardEvent
    data object OnNearbyChipClicked : DashboardEvent
    data object ActivateNearbyWithGps : DashboardEvent
    data class SelectManualNearbyCity(val city: String) : DashboardEvent
    data object DismissNearbyPrompt : DashboardEvent
    data class ToggleFavorite(val cameraId: String) : DashboardEvent
    data class OnVisibleCamerasChanged(val cameraIds: List<String>) : DashboardEvent
    data class OnCameraSelected(val camera: Camera) : DashboardEvent
    data class OpenTopSheet(val sheet: ActiveTopSheet) : DashboardEvent
    data object DismissTopSheet : DashboardEvent
    data object TriggerHealthCheckAll : DashboardEvent
    data object StopHealthCheck : DashboardEvent
    data object ClearWatchHistory : DashboardEvent
    data class OpenSavedRoute(val route: SavedRoute) : DashboardEvent
    data class DeleteSavedRoute(val routeId: String) : DashboardEvent
    data class ApplyEmptyStateFallback(val targetCategory: DashboardFilterCategory) : DashboardEvent
    data object RequestCatalogSyncFromEmpty : DashboardEvent
    data object RequestManualCameraFromEmpty : DashboardEvent
    data object DismissStatusMessage : DashboardEvent
}
