package com.pantau.cctv.domain.model

enum class StreamProtocol {
    HLS,
    MJPEG,
    SNAPSHOT;

    companion object {
        fun fromRaw(raw: String?): StreamProtocol {
            return when (raw?.trim()?.uppercase()) {
                "MJPEG" -> MJPEG
                "SNAPSHOT" -> SNAPSHOT
                else -> HLS
            }
        }
    }
}

data class Camera(
    val id: String,
    val name: String,
    val city: String,
    val province: String,
    val streamUrl: String,
    val snapshotUrl: String?,
    val protocol: StreamProtocol,
    val latitude: Double,
    val longitude: Double,
    val refererHeader: String?,
    val userAgentHeader: String?,
    val isFavorite: Boolean,
    val isOnline: Boolean,
    val lastCheckedAt: Long?,
    val lastWatchedAt: Long?,
    val nativeResolution: String?,
    val isCustom: Boolean
)

data class RegionSummary(
    val city: String,
    val province: String,
    val totalCameras: Int,
    val onlineCameras: Int
)

data class SavedRoute(
    val id: String,
    val title: String,
    val originLat: Double,
    val originLon: Double,
    val destLat: Double,
    val destLon: Double,
    val corridorRadiusMeters: Int,
    val createdAt: Long
)

data class SnapshotRecord(
    val id: String,
    val cameraId: String,
    val cameraName: String,
    val city: String,
    val contentUri: String,
    val capturedAt: Long
)
