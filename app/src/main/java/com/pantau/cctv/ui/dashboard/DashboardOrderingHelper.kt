package com.pantau.cctv.ui.dashboard

import com.pantau.cctv.core.location.ActiveRegionState
import com.pantau.cctv.core.location.NearbyRegionResolver
import com.pantau.cctv.core.power.PowerPolicyState
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SavedRoute
import com.pantau.cctv.engine.thumbnail.ThumbnailEntry

internal data class DashboardFilterCriteria(
    val city: String? = null,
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

internal fun orderFilteredByNearby(
    filtered: List<Camera>,
    nearby: ActiveRegionState,
    allCameras: List<Camera>
): Triple<List<Camera>, Map<String, Double>, ActiveRegionState> {
    if (!nearby.isNearbyFilterActive) {
        return Triple(filtered, emptyMap(), nearby)
    }
    val ref = NearbyRegionResolver.resolveReferenceCoordinate(nearby, allCameras)
    val distances = NearbyRegionResolver.computeDistancesMeters(ref, filtered)
    val sorted = filtered.sortedWith(
        compareBy<Camera> { distances[it.id] ?: Double.MAX_VALUE }
            .thenBy { it.name }
    )
    return Triple(sorted, distances, nearby)
}
