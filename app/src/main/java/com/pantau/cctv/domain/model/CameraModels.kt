package com.pantau.cctv.domain.model

import java.util.Locale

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

enum class CameraCategory(val displayLabel: String) {
    STREET("Jalan Kota"),
    TOLL("Jalan Tol Jawa"),
    PUBLIC_FACILITY("Fasilitas Publik");

    companion object {
        fun fromRaw(raw: String?): CameraCategory {
            return when (raw?.trim()?.uppercase()) {
                "TOLL" -> TOLL
                "PUBLIC_FACILITY" -> PUBLIC_FACILITY
                else -> STREET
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
    val isCustom: Boolean,
    val category: CameraCategory = CameraCategory.STREET,
    val tollRoadName: String? = null,
    val kmMarker: Double? = null,
    val searchAliases: String = "",
    val sourcePortal: String = ""
) {
    fun formattedKmBadge(): String? = KmMarkerCodec.formatBadge(kmMarker)
}

object KmMarkerCodec {
    private val KM_PATTERN = Regex("""(?:KM\s*)?0*(\d+)(?:\s*([+.])\s*(\d+))?""", RegexOption.IGNORE_CASE)

    fun parse(rawKm: String?, fallbackName: String? = null): Double? {
        val candidate = rawKm?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
            ?: extractKmFromName(fallbackName)
            ?: return null
        val match = KM_PATTERN.find(candidate) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val sep = match.groupValues.getOrNull(2).orEmpty()
        val minorStr = match.groupValues.getOrNull(3).orEmpty()
        val fraction = if (minorStr.isEmpty()) {
            0.0
        } else if (sep == "+") {
            minorStr.padEnd(3, '0').take(3).toDouble() / 1000.0
        } else {
            ("0.$minorStr").toDoubleOrNull() ?: 0.0
        }
        return major + fraction
    }

    private fun extractKmFromName(name: String?): String? {
        if (name.isNullOrBlank()) return null
        return Regex("""\bKM\s*0*\d+(?:\s*[+.]\s*\d+)?""", RegexOption.IGNORE_CASE)
            .find(name)
            ?.value
    }

    fun formatBadge(kmMarker: Double?): String? {
        if (kmMarker == null || kmMarker.isNaN() || kmMarker < 0.0) return null
        val whole = kmMarker.toInt()
        val meters = kotlin.math.round((kmMarker - whole) * 1000.0).toInt().coerceIn(0, 999)
        return if (meters == 0) {
            "KM $whole"
        } else {
            String.format(Locale.US, "KM %d+%03d", whole, meters)
        }
    }
}

data class RegionSummary(
    val city: String,
    val province: String,
    val totalCameras: Int,
    val onlineCameras: Int
)

data class TollCorridorSummary(
    val tollRoadName: String,
    val totalCameras: Int,
    val onlineCameras: Int,
    val geoOrderRank: Int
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
