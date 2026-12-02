package com.pantau.cctv.ui.dashboard

import com.pantau.cctv.core.common.RegionMatcher
import com.pantau.cctv.core.location.ActiveRegionState
import com.pantau.cctv.core.location.NearbyRegionResolver
import com.pantau.cctv.core.power.PowerPolicyState
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.JavaTollCorridorCatalog
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.domain.model.SmartCameraSearchEngine
import com.pantau.cctv.domain.model.TollCorridorSummary
import com.pantau.cctv.engine.thumbnail.ThumbnailEntry

internal data class DashboardFilterCriteria(
    val category: DashboardFilterCategory = DashboardFilterCategory.ALL,
    val city: String? = null,
    val tollRoadName: String? = null,
    val query: String = "",
    val hideOffline: Boolean = false
)

internal data class DashboardQuadState(
    val regions: List<RegionSummary>,
    val history: List<Camera>,
    val thumbnails: Map<String, ThumbnailEntry>,
    val powerPolicy: PowerPolicyState,
    val savedRoutes: List<SavedRoute> = emptyList()
)

internal fun DashboardFilterCategory.toDomainCategoryOrNull(): CameraCategory? = when (this) {
    DashboardFilterCategory.ALL -> null
    DashboardFilterCategory.STREET -> CameraCategory.STREET
    DashboardFilterCategory.TOLL -> CameraCategory.TOLL
}

internal fun orderFilteredByNearby(
    filtered: List<Camera>,
    nearby: ActiveRegionState,
    allCameras: List<Camera>,
    selectedCategory: DashboardFilterCategory
): Triple<List<Camera>, Map<String, Double>, ActiveRegionState> {
    if (!nearby.isNearbyFilterActive) {
        val ordered = if (selectedCategory == DashboardFilterCategory.TOLL) {
            JavaTollCorridorCatalog.sortTollCamerasChronologically(filtered)
        } else {
            filtered
        }
        return Triple(ordered, emptyMap(), nearby)
    }
    val ref = NearbyRegionResolver.resolveReferenceCoordinate(nearby, allCameras)
    val distances = NearbyRegionResolver.computeDistancesMeters(ref, filtered)
    val sorted = filtered.sortedWith(
        compareBy<Camera> { distances[it.id] ?: Double.MAX_VALUE }
            .thenBy { it.name }
    )
    return Triple(sorted, distances, nearby)
}

internal fun buildCatalogTotals(allCameras: List<Camera>): Triple<Int, Int, List<TollCorridorSummary>> {
    val streetCount = allCameras.count { it.category == CameraCategory.STREET }
    val tollCount = allCameras.count { it.category == CameraCategory.TOLL }
    val corridors = JavaTollCorridorCatalog.buildOrderedSummaries(allCameras)
    return Triple(streetCount, tollCount, corridors)
}

internal fun computeSyncedMonitorRegions(
    allCameras: List<Camera>,
    fallbackRegions: List<RegionSummary>,
    category: DashboardFilterCategory,
    hideOffline: Boolean
): List<RegionSummary> {
    if (allCameras.isEmpty()) return fallbackRegions
    val catFilter = category.toDomainCategoryOrNull()
    val scoped = allCameras.filter { cam ->
        (catFilter == null || cam.category == catFilter) && (!hideOffline || cam.isOnline)
    }
    return scoped
        .groupBy { it.city to it.province }
        .map { (key, list) ->
            RegionSummary(
                city = key.first,
                province = key.second,
                totalCameras = list.size,
                onlineCameras = list.count { it.isOnline }
            )
        }
        .sortedWith(compareByDescending<RegionSummary> { it.totalCameras }.thenBy { it.city })
}

internal fun computeEmptyStateFallback(
    filteredCameras: List<Camera>,
    allCameras: List<Camera>,
    criteria: DashboardFilterCriteria,
    effectiveCity: String?
): CategoryFallbackInfo? {
    if (filteredCameras.isNotEmpty() || allCameras.isEmpty()) return null
    val hasRegionOrQuery = !effectiveCity.isNullOrBlank() || criteria.query.isNotBlank() || criteria.tollRoadName != null
    if (!hasRegionOrQuery) return null

    val regionAndQueryMatches = allCameras.filter { cam ->
        RegionMatcher.matchesRegion(cam, effectiveCity) &&
            (criteria.query.isBlank() || SmartCameraSearchEngine.matches(cam, criteria.query))
    }
    if (regionAndQueryMatches.isEmpty()) return null

    val tollMatches = regionAndQueryMatches.count { it.category == CameraCategory.TOLL && (!criteria.hideOffline || it.isOnline) }
    val streetMatches = regionAndQueryMatches.count { it.category == CameraCategory.STREET && (!criteria.hideOffline || it.isOnline) }
    val allMatches = regionAndQueryMatches.count { !criteria.hideOffline || it.isOnline }
    val offlineHidden = if (criteria.hideOffline) {
        val catFilter = criteria.category.toDomainCategoryOrNull()
        regionAndQueryMatches.count { catFilter == null || it.category == catFilter }
    } else {
        0
    }
    val label = effectiveCity?.takeIf { it.isNotBlank() }
        ?: criteria.tollRoadName
        ?: criteria.query.trim().takeIf { it.isNotEmpty() }
        ?: "wilayah ini"
    return CategoryFallbackInfo(
        targetLabel = label,
        tollCount = tollMatches,
        streetCount = streetMatches,
        allCount = allMatches,
        offlineHiddenCount = offlineHidden
    )
}

internal fun resolveHealthScopeLabel(state: DashboardUiState): String {
    return when {
        state.selectedTollRoad != null -> state.selectedTollRoad
        state.isNearbyActive && state.nearbyCity != null -> "Sekitar ${state.nearbyCity}"
        state.selectedCity != null -> state.selectedCity
        state.selectedCategory == DashboardFilterCategory.TOLL -> "Jalan Tol Pulau Jawa"
        state.selectedCategory == DashboardFilterCategory.STREET -> "Jalan Kota & Daerah"
        state.searchQuery.isNotBlank() -> "Hasil Cari '${state.searchQuery.trim()}'"
        else -> "Semua Kamera"
    }
}
