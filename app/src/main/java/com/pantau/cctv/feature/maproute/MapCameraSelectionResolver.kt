package com.pantau.cctv.feature.maproute

import com.pantau.cctv.domain.model.Camera
import kotlin.math.hypot

/**
 * Layer priority order for interactive map pin hit resolution:
 * 1) Active corridor pins, 2) Java toll pins (orange), 3) Municipal street pins (blue-slate).
 */
enum class MapPinLayerPriority(val rank: Int) {
    CORRIDOR(3),
    TOLL(2),
    STREET(1)
}

data class MapRenderedCameraHit(
    val camera: Camera,
    val layerPriority: MapPinLayerPriority,
    val screenX: Float,
    val screenY: Float
)

data class MapCameraTapResolution(
    val primaryCamera: Camera,
    val stackedCameras: List<Camera>
)

data class TouchScreenBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Pure-Kotlin screen-space hit-testing resolver for map pins.
 */
object MapCameraSelectionResolver {

    const val DEFAULT_TOUCH_TOLERANCE_DP = 18f
    const val DEFAULT_STACK_THRESHOLD_DP = 8f

    fun computeTouchRectBounds(
        tapX: Float,
        tapY: Float,
        density: Float,
        toleranceDp: Float = DEFAULT_TOUCH_TOLERANCE_DP
    ): TouchScreenBounds {
        val safeDensity = density.coerceAtLeast(1f)
        val halfPx = toleranceDp * safeDensity
        return TouchScreenBounds(
            left = tapX - halfPx,
            top = tapY - halfPx,
            right = tapX + halfPx,
            bottom = tapY + halfPx
        )
    }

    fun resolveSelection(
        hits: List<MapRenderedCameraHit>,
        tapX: Float,
        tapY: Float,
        density: Float,
        stackThresholdDp: Float = DEFAULT_STACK_THRESHOLD_DP
    ): MapCameraTapResolution? {
        if (hits.isEmpty()) return null
        val safeDensity = density.coerceAtLeast(1f)

        // Deduplicate by camera ID, keeping the highest layer rank (e.g. corridor pin over toll dot)
        val dedupedById = LinkedHashMap<String, MapRenderedCameraHit>()
        hits.forEach { hit ->
            val existing = dedupedById[hit.camera.id]
            if (existing == null || hit.layerPriority.rank > existing.layerPriority.rank) {
                dedupedById[hit.camera.id] = hit
            }
        }

        val uniqueHits = dedupedById.values.toList()
        if (uniqueHits.isEmpty()) return null

        val highestRank = uniqueHits.maxOf { it.layerPriority.rank }
        val topLayerHits = uniqueHits.filter { it.layerPriority.rank == highestRank }

        val bestHit = topLayerHits.minWithOrNull(
            compareBy<MapRenderedCameraHit> { hypot(it.screenX - tapX, it.screenY - tapY) }
                .thenBy { it.camera.name }
        ) ?: return null

        val stackRadiusPx = stackThresholdDp * safeDensity
        val stacked = uniqueHits
            .filter { hit ->
                hypot(hit.screenX - bestHit.screenX, hit.screenY - bestHit.screenY) < stackRadiusPx
            }
            .sortedWith(
                compareBy<MapRenderedCameraHit> { it.camera.id != bestHit.camera.id }
                    .thenBy { hypot(it.screenX - bestHit.screenX, it.screenY - bestHit.screenY) }
                    .thenByDescending { it.layerPriority.rank }
                    .thenBy { it.camera.name }
            )
            .map { it.camera }

        val finalStacked = if (stacked.isEmpty()) listOf(bestHit.camera) else stacked
        return MapCameraTapResolution(
            primaryCamera = bestHit.camera,
            stackedCameras = finalStacked
        )
    }
}
