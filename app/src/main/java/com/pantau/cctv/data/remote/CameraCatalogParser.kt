package com.pantau.cctv.data.remote

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.KmMarkerCodec
import com.pantau.cctv.domain.model.StreamProtocol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

data class ParsedCatalog(
    val cameras: List<Camera>,
    val skippedCount: Int
)

/**
 * Defensive JSON catalog parser that tolerates missing optional fields or individual malformed rows.
 */
class CameraCatalogParser(
    private val logger: AppLogger,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
) {
    fun parse(rawJson: String): AppResult<ParsedCatalog> {
        val trimmed = rawJson.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) {
            val msg = "Catalog JSON is empty"
            logger.warn(TAG, msg)
            return AppResult.Failure(AppError.Parse(msg))
        }

        val rootElement = try {
            json.parseToJsonElement(trimmed)
        } catch (e: Exception) {
            logger.error(TAG, "Failed to parse catalog JSON syntax", e)
            return AppResult.Failure(AppError.Parse("Invalid catalog JSON format", e))
        }

        val itemsArray: JsonArray = when (rootElement) {
            is JsonArray -> rootElement
            is JsonObject -> {
                val nested = rootElement["cameras"] as? JsonArray
                if (nested == null) {
                    val msg = "Catalog JSON object missing 'cameras' array"
                    logger.warn(TAG, msg)
                    return AppResult.Failure(AppError.Parse(msg))
                }
                nested
            }
            else -> {
                val msg = "Catalog JSON root must be an array or object with 'cameras'"
                logger.warn(TAG, msg)
                return AppResult.Failure(AppError.Parse(msg))
            }
        }

        val cameras = mutableListOf<Camera>()
        var skippedCount = 0

        itemsArray.forEachIndexed { index, element ->
            val obj = element as? JsonObject
            if (obj == null) {
                skippedCount++
                logger.warn(TAG, "Skipping non-object catalog item at index $index")
                return@forEachIndexed
            }
            val parsed = parseCameraObject(obj, index)
            if (parsed != null) {
                cameras.add(parsed)
            } else {
                skippedCount++
            }
        }

        if (itemsArray.isNotEmpty() && cameras.isEmpty()) {
            val msg = "All ${itemsArray.size} catalog entries were invalid"
            logger.warn(TAG, msg)
            return AppResult.Failure(AppError.Parse(msg))
        }

        return AppResult.Success(ParsedCatalog(cameras = cameras, skippedCount = skippedCount))
    }

    private fun parseCameraObject(obj: JsonObject, index: Int): Camera? {
        val id = obj.optionalString("id")
        val name = obj.optionalString("name")
        val streamUrl = obj.optionalString("streamUrl")

        if (id == null || name == null || streamUrl == null || !isValidHttpUrl(streamUrl)) {
            logger.warn(TAG, "Skipping invalid camera entry at index $index (id=$id, name=$name)")
            return null
        }

        val city = obj.optionalString("city") ?: "Lainnya"
        val province = obj.optionalString("province") ?: "Indonesia"
        val snapshotUrl = obj.optionalString("snapshotUrl")?.takeIf { isValidHttpUrl(it) }
        val protocol = StreamProtocol.fromRaw(obj.optionalString("protocol"))
        val latitude = obj.optionalDouble("latitude") ?: 0.0
        val longitude = obj.optionalDouble("longitude") ?: 0.0
        val category = CameraCategory.fromRaw(obj.optionalString("category"))
        val tollRoadName = obj.optionalString("tollRoadName")
        val rawKm = obj.optionalDouble("kmMarker")?.toString() ?: obj.optionalString("kmMarker")
        val kmMarker = KmMarkerCodec.parse(
            rawKm = rawKm,
            fallbackName = if (category == CameraCategory.TOLL || tollRoadName != null) name else null
        )
        val searchAliases = obj.optionalString("searchAliases").orEmpty()
        val sourcePortal = obj.optionalString("sourcePortal").orEmpty()

        return Camera(
            id = id,
            name = name,
            city = city,
            province = province,
            streamUrl = streamUrl,
            snapshotUrl = snapshotUrl,
            protocol = protocol,
            latitude = latitude,
            longitude = longitude,
            refererHeader = obj.optionalString("refererHeader"),
            userAgentHeader = obj.optionalString("userAgentHeader"),
            isFavorite = false,
            isOnline = true,
            lastCheckedAt = null,
            lastWatchedAt = null,
            nativeResolution = obj.optionalString("nativeResolution"),
            isCustom = false,
            category = category,
            tollRoadName = tollRoadName,
            kmMarker = kmMarker,
            searchAliases = searchAliases,
            sourcePortal = sourcePortal
        )
    }

    private fun JsonObject.optionalString(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun JsonObject.optionalDouble(key: String): Double? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.doubleOrNull ?: primitive.contentOrNull?.toDoubleOrNull()
    }

    companion object {
        private const val TAG = "CameraCatalogParser"

        fun isValidHttpUrl(url: String): Boolean {
            val lower = url.trim().lowercase()
            return lower.startsWith("http://") || lower.startsWith("https://")
        }
    }
}
