package com.pantau.cctv.ui.dashboard

import com.pantau.cctv.core.power.PowerPolicyState
import com.pantau.cctv.domain.grid.GridDensityMode
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.engine.thumbnail.ThumbnailEntry
import com.pantau.cctv.ui.navigation.PantauNavTab

enum class ActiveTopSheet {
    NONE,
    HISTORY,
    HEALTH,
    ROUTE_MAP_HOOK,
    NEARBY_HOOK
}

data class DashboardUiState(
    val selectedTab: PantauNavTab = PantauNavTab.MONITOR,
    val densityMode: GridDensityMode = GridDensityMode.AUTO,
    val greetingText: String = "SELAMAT SIANG",
    val formattedClock: String = "00:00:00",
    val cameras: List<Camera> = emptyList(),
    val allCamerasCount: Int = 0,
    val totalOnlineCount: Int = 0,
    val regions: List<RegionSummary> = emptyList(),
    val selectedCity: String? = null,
    val searchQuery: String = "",
    val hideOffline: Boolean = false,
    val thumbnails: Map<String, ThumbnailEntry> = emptyMap(),
    val watchHistory: List<Camera> = emptyList(),
    val favoriteCameras: List<Camera> = emptyList(),
    val powerPolicy: PowerPolicyState = PowerPolicyState(),
    val activeSheet: ActiveTopSheet = ActiveTopSheet.NONE,
    val selectedCameraPreview: Camera? = null,
    val isCheckingHealth: Boolean = false,
    val lastHealthSummary: HealthRefreshSummary? = null,
    val statusMessage: String? = null
)

sealed interface DashboardEvent {
    data class SelectTab(val tab: PantauNavTab) : DashboardEvent
    data class SelectDensityMode(val mode: GridDensityMode) : DashboardEvent
    data class SelectCity(val city: String?) : DashboardEvent
    data class OpenCityInMonitor(val city: String) : DashboardEvent
    data class UpdateSearchQuery(val query: String) : DashboardEvent
    data object ToggleHideOffline : DashboardEvent
    data class ToggleFavorite(val cameraId: String) : DashboardEvent
    data class OnVisibleCamerasChanged(val cameraIds: List<String>) : DashboardEvent
    data class OnCameraSelected(val camera: Camera) : DashboardEvent
    data object DismissCameraPreview : DashboardEvent
    data class OpenTopSheet(val sheet: ActiveTopSheet) : DashboardEvent
    data object DismissTopSheet : DashboardEvent
    data object TriggerHealthCheckAll : DashboardEvent
    data object ClearWatchHistory : DashboardEvent
    data object DismissStatusMessage : DashboardEvent
}
