package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.data.local.dao.SavedRouteDao
import com.pantau.cctv.data.local.entity.SavedRouteEntity
import com.pantau.cctv.domain.model.SavedRoute
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

interface RoutingRepository {
    suspend fun searchPlaces(query: String): AppResult<List<GeocodingPlace>>
    suspend fun fetchDrivingRoute(
        origin: GeoPoint,
        destination: GeoPoint,
        originLabel: String,
        destinationLabel: String
    ): AppResult<RoutePathResult>

    fun observeSavedRoutes(): Flow<List<SavedRoute>>
    suspend fun saveRoute(
        title: String,
        origin: GeoPoint,
        destination: GeoPoint,
        corridorRadiusMeters: Int
    ): AppResult<SavedRoute>

    suspend fun deleteSavedRoute(id: String): AppResult<Unit>
}

/**
 * Open-source Nominatim geocoding + OSRM public driving route client backed by [SavedRouteDao].
 */
class OsmRoutingRepository(
    private val okHttpClient: OkHttpClient,
    private val savedRouteDao: SavedRouteDao,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val nominatimBaseUrl: String = DEFAULT_NOMINATIM_URL,
    private val osrmBaseUrl: String = DEFAULT_OSRM_URL,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) : RoutingRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override suspend fun searchPlaces(query: String): AppResult<List<GeocodingPlace>> =
        withContext(dispatcherProvider.io) {
            val trimmed = query.trim()
            if (trimmed.length < 2) {
                return@withContext AppResult.Failure(
                    AppError.Validation("Masukkan minimal 2 karakter tujuan pencarian.")
                )
            }

            val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
            val url = "${nominatimBaseUrl.trimEnd('/')}/search?format=jsonv2&limit=5&countrycodes=id&q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext mapHttpFailure("Geocoding Nominatim", response.code)
                    }
                    val body = response.body?.string().orEmpty()
                    parseNominatimPlaces(body)
                }
            } catch (e: IOException) {
                logger.warn(TAG, "Nominatim network error for '$trimmed'", e)
                AppResult.Failure(AppError.Network("Gagal menghubungi pencarian alamat: ${e.message}", cause = e))
            } catch (e: Exception) {
                logger.error(TAG, "Unexpected Nominatim error", e)
                AppResult.Failure(AppError.Parse("Gagal memproses hasil alamat", e))
            }
        }

    override suspend fun fetchDrivingRoute(
        origin: GeoPoint,
        destination: GeoPoint,
        originLabel: String,
        destinationLabel: String
    ): AppResult<RoutePathResult> = withContext(dispatcherProvider.io) {
        val url = "${osrmBaseUrl.trimEnd('/')}/route/v1/driving/" +
            "${origin.longitude},${origin.latitude};${destination.longitude},${destination.latitude}" +
            "?overview=full&geometries=geojson"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "application/json")
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext mapHttpFailure("Routing OSRM", response.code)
                }
                val body = response.body?.string().orEmpty()
                parseOsrmRoute(body, originLabel, destinationLabel)
            }
        } catch (e: IOException) {
            logger.warn(TAG, "OSRM network error", e)
            AppResult.Failure(AppError.Network("Gagal menghitung rute jalan: ${e.message}", cause = e))
        } catch (e: Exception) {
            logger.error(TAG, "Unexpected OSRM parsing error", e)
            AppResult.Failure(AppError.Parse("Gagal membaca geometri rute OSRM", e))
        }
    }

    override fun observeSavedRoutes(): Flow<List<SavedRoute>> {
        return savedRouteDao.observeAll()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatcherProvider.io)
    }

    override suspend fun saveRoute(
        title: String,
        origin: GeoPoint,
        destination: GeoPoint,
        corridorRadiusMeters: Int
    ): AppResult<SavedRoute> = withContext(dispatcherProvider.io) {
        val cleanTitle = title.trim().ifEmpty { "Rute PantauID" }
        try {
            val route = SavedRoute(
                id = idGenerator(),
                title = cleanTitle,
                originLat = origin.latitude,
                originLon = origin.longitude,
                destLat = destination.latitude,
                destLon = destination.longitude,
                corridorRadiusMeters = corridorRadiusMeters,
                createdAt = clockMs()
            )
            savedRouteDao.upsert(SavedRouteEntity.fromDomain(route))
            AppResult.Success(route)
        } catch (e: Exception) {
            logger.error(TAG, "Failed persisting SavedRoute", e)
            AppResult.Failure(AppError.Database("Gagal menyimpan rute ke basis data", e))
        }
    }

    override suspend fun deleteSavedRoute(id: String): AppResult<Unit> = withContext(dispatcherProvider.io) {
        try {
            savedRouteDao.deleteById(id)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            logger.error(TAG, "Failed deleting SavedRoute $id", e)
            AppResult.Failure(AppError.Database("Gagal menghapus rute tersimpan", e))
        }
    }

    private fun parseNominatimPlaces(rawJson: String): AppResult<List<GeocodingPlace>> {
        return try {
            val array = json.parseToJsonElement(rawJson) as? JsonArray
                ?: return AppResult.Failure(AppError.Parse("Format respons geocoding tidak valid."))
            val places = array.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val name = obj["display_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val lat = obj["lat"]?.jsonPrimitive?.doubleOrNull
                    ?: obj["lat"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                val lon = obj["lon"]?.jsonPrimitive?.doubleOrNull
                    ?: obj["lon"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                if (name.isEmpty() || lat == null || lon == null) null else GeocodingPlace(name, lat, lon)
            }
            AppResult.Success(places)
        } catch (e: Exception) {
            AppResult.Failure(AppError.Parse("Gagal mem-parse lokasi Nominatim", e))
        }
    }

    private fun parseOsrmRoute(
        rawJson: String,
        originLabel: String,
        destinationLabel: String
    ): AppResult<RoutePathResult> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val code = root["code"]?.jsonPrimitive?.contentOrNull
            if (code != null && !code.equals("Ok", ignoreCase = true)) {
                return AppResult.Failure(AppError.Validation("Rute jalan tidak ditemukan ($code)."))
            }
            val routes = root["routes"]?.jsonArray
            if (routes.isNullOrEmpty()) {
                return AppResult.Failure(AppError.Validation("Rute jalan tidak tersedia untuk pasangan titik ini."))
            }
            val primary = routes[0].jsonObject
            val distance = primary["distance"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val duration = primary["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val coords = primary["geometry"]?.jsonObject?.get("coordinates")?.jsonArray
                ?: return AppResult.Failure(AppError.Parse("Geometri koordinat OSRM tidak tersedia."))

            val points = coords.mapNotNull { entry ->
                val pair = entry.jsonArray
                if (pair.size < 2) return@mapNotNull null
                val lon = pair[0].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                val lat = pair[1].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                GeoPoint(latitude = lat, longitude = lon)
            }
            if (points.size < 2) {
                return AppResult.Failure(AppError.Validation("Titik rute terlalu pendek untuk pencocokan koridor."))
            }
            AppResult.Success(
                RoutePathResult(
                    originLabel = originLabel,
                    destinationLabel = destinationLabel,
                    points = points,
                    totalDistanceMeters = distance,
                    durationSeconds = duration
                )
            )
        } catch (e: Exception) {
            AppResult.Failure(AppError.Parse("Gagal membaca geometri OSRM", e))
        }
    }

    private fun mapHttpFailure(serviceName: String, httpCode: Int): AppResult.Failure {
        val message = if (httpCode == 429) {
            "$serviceName sedang sibuk (HTTP 429). Coba lagi beberapa saat."
        } else {
            "$serviceName gagal merespons (HTTP $httpCode)."
        }
        return AppResult.Failure(AppError.Network(message, httpCode = httpCode))
    }

    companion object {
        private const val TAG = "OsmRoutingRepo"
        const val DEFAULT_NOMINATIM_URL = "https://nominatim.openstreetmap.org"
        const val DEFAULT_OSRM_URL = "https://router.project-osrm.org"
        const val APP_USER_AGENT = "PantauID/0.1.0 (Android CCTV Monitoring; https://github.com/pantau-id)"
    }
}
