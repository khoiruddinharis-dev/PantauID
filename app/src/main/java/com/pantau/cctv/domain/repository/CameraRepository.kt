package com.pantau.cctv.domain.repository

import com.pantau.cctv.core.AppResult
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.StreamProtocol
import kotlinx.coroutines.flow.Flow

data class ManualCameraInput(
    val name: String,
    val city: String,
    val province: String,
    val streamUrl: String,
    val snapshotUrl: String? = null,
    val protocol: StreamProtocol = StreamProtocol.HLS,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val refererHeader: String? = null,
    val userAgentHeader: String? = null
)

data class HealthRefreshSummary(
    val totalChecked: Int,
    val onlineCount: Int,
    val offlineCount: Int
)

interface CameraRepository {
    fun observeCameras(
        cityFilter: String? = null,
        searchQuery: String = "",
        hideOffline: Boolean = false
    ): Flow<List<Camera>>

    fun observeCamerasFiltered(
        cityFilter: String? = null,
        categoryFilter: CameraCategory? = null,
        tollRoadFilter: String? = null,
        searchQuery: String = "",
        hideOffline: Boolean = false
    ): Flow<List<Camera>> = observeCameras(cityFilter, searchQuery, hideOffline)

    fun observeRegions(): Flow<List<RegionSummary>>

    fun observeWatchHistory(limit: Int = 50): Flow<List<Camera>>

    suspend fun seedIfEmpty(): AppResult<Int>

    suspend fun syncFromRemoteUrl(url: String): AppResult<Int>

    suspend fun addCustomCamera(input: ManualCameraInput): AppResult<Camera>

    suspend fun toggleFavorite(cameraId: String)

    suspend fun markWatched(cameraId: String, watchedAtMs: Long)

    suspend fun clearWatchHistory()

    suspend fun refreshHealthAll(): AppResult<HealthRefreshSummary>

    suspend fun refreshHealthScoped(
        cameraIds: List<String>?,
        onProgress: (checkedCount: Int, totalCount: Int) -> Unit = { _, _ -> }
    ): AppResult<HealthRefreshSummary> = refreshHealthAll()
}
