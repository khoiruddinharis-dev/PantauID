package com.pantau.cctv.data.repository

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.data.local.dao.CameraDao
import com.pantau.cctv.data.local.entity.CameraEntity
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.domain.repository.ManualCameraInput
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Room-backed repository handling catalog seeding, remote JSON sync, manual entry, and health probes.
 */
class CatalogSyncRepository(
    private val cameraDao: CameraDao,
    private val catalogParser: CameraCatalogParser,
    private val healthChecker: CameraHealthChecker,
    private val okHttpClient: OkHttpClient,
    private val seedJsonProvider: () -> String,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : CameraRepository {

    override fun observeCameras(
        cityFilter: String?,
        searchQuery: String,
        hideOffline: Boolean
    ): Flow<List<Camera>> {
        val normalizedCity = cityFilter?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedQuery = searchQuery.trim()
        return cameraDao.observeFiltered(
            cityFilter = normalizedCity,
            searchQuery = normalizedQuery,
            hideOffline = hideOffline
        )
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(dispatcherProvider.io)
    }

    override fun observeRegions(): Flow<List<RegionSummary>> {
        return cameraDao.observeRegionSummaries()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatcherProvider.io)
    }

    override fun observeWatchHistory(limit: Int): Flow<List<Camera>> {
        return cameraDao.observeWatchHistory(limit)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatcherProvider.io)
    }

    override suspend fun seedIfEmpty(): AppResult<Int> = withContext(dispatcherProvider.io) {
        try {
            if (cameraDao.countAll() > 0) {
                return@withContext AppResult.Success(0)
            }
            val rawJson = seedJsonProvider()
            when (val parsed = catalogParser.parse(rawJson)) {
                is AppResult.Failure -> parsed
                is AppResult.Success -> {
                    val entities = parsed.value.cameras.map { CameraEntity.fromDomain(it) }
                    cameraDao.upsertAll(entities)
                    logger.info(TAG, "Seeded ${entities.size} verified cameras into Room")
                    AppResult.Success(entities.size)
                }
            }
        } catch (e: Exception) {
            logger.error(TAG, "Failed seeding camera catalog", e)
            AppResult.Failure(AppError.Database("Failed seeding camera catalog", e))
        }
    }

    override suspend fun syncFromRemoteUrl(url: String): AppResult<Int> = withContext(dispatcherProvider.io) {
        val trimmedUrl = url.trim()
        if (!CameraCatalogParser.isValidHttpUrl(trimmedUrl)) {
            return@withContext AppResult.Failure(AppError.Validation("URL katalog tidak valid: $url"))
        }

        val payload = try {
            val request = Request.Builder().url(trimmedUrl).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = "Remote catalog HTTP ${response.code}"
                    logger.warn(TAG, msg)
                    return@withContext AppResult.Failure(AppError.Network(msg, response.code))
                }
                response.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            logger.error(TAG, "Network error syncing remote catalog from $trimmedUrl", e)
            return@withContext AppResult.Failure(AppError.Network("Network error: ${e.message}", null, e))
        }

        when (val parsed = catalogParser.parse(payload)) {
            is AppResult.Failure -> parsed
            is AppResult.Success -> {
                try {
                    val existingMap = cameraDao.getAllOnce().associateBy { it.id }
                    val merged = parsed.value.cameras.map { cam ->
                        val prev = existingMap[cam.id]
                        CameraEntity.fromDomain(
                            cam.copy(
                                isFavorite = prev?.isFavorite ?: false,
                                isOnline = prev?.isOnline ?: true,
                                lastCheckedAt = prev?.lastCheckedAt,
                                lastWatchedAt = prev?.lastWatchedAt,
                                isCustom = prev?.isCustom ?: false
                            )
                        )
                    }
                    cameraDao.upsertAll(merged)
                    logger.info(TAG, "Synced ${merged.size} cameras from $trimmedUrl")
                    AppResult.Success(merged.size)
                } catch (e: Exception) {
                    logger.error(TAG, "Database error saving remote catalog", e)
                    AppResult.Failure(AppError.Database("Failed saving remote catalog", e))
                }
            }
        }
    }

    override suspend fun addCustomCamera(input: ManualCameraInput): AppResult<Camera> =
        withContext(dispatcherProvider.io) {
            val name = input.name.trim()
            val city = input.city.trim()
            val streamUrl = input.streamUrl.trim()
            if (name.isEmpty() || city.isEmpty()) {
                return@withContext AppResult.Failure(
                    AppError.Validation("Nama kamera dan kota wajib diisi")
                )
            }
            if (!CameraCatalogParser.isValidHttpUrl(streamUrl)) {
                return@withContext AppResult.Failure(
                    AppError.Validation("URL stream harus diawali http:// atau https://")
                )
            }

            val camera = Camera(
                id = "custom-${UUID.randomUUID().toString().take(8)}",
                name = name,
                city = city,
                province = input.province.trim().ifEmpty { "Indonesia" },
                streamUrl = streamUrl,
                snapshotUrl = input.snapshotUrl?.trim()?.takeIf {
                    CameraCatalogParser.isValidHttpUrl(it)
                },
                protocol = input.protocol,
                latitude = input.latitude,
                longitude = input.longitude,
                refererHeader = input.refererHeader?.trim()?.takeIf { it.isNotEmpty() },
                userAgentHeader = input.userAgentHeader?.trim()?.takeIf { it.isNotEmpty() },
                isFavorite = false,
                isOnline = true,
                lastCheckedAt = clockMs(),
                lastWatchedAt = null,
                nativeResolution = null,
                isCustom = true
            )
            return@withContext try {
                cameraDao.upsert(CameraEntity.fromDomain(camera))
                AppResult.Success(camera)
            } catch (e: Exception) {
                logger.error(TAG, "Failed inserting custom camera", e)
                AppResult.Failure(AppError.Database("Failed inserting custom camera", e))
            }
        }

    override suspend fun toggleFavorite(cameraId: String) = withContext(dispatcherProvider.io) {
        cameraDao.toggleFavorite(cameraId)
    }

    override suspend fun markWatched(cameraId: String, watchedAtMs: Long) =
        withContext(dispatcherProvider.io) {
            cameraDao.markWatched(cameraId, watchedAtMs)
        }

    override suspend fun clearWatchHistory() = withContext(dispatcherProvider.io) {
        cameraDao.clearWatchHistory()
    }

    override suspend fun refreshHealthAll(): AppResult<HealthRefreshSummary> =
        withContext(dispatcherProvider.io) {
            try {
                val all = cameraDao.getAllOnce().map { it.toDomain() }
                if (all.isEmpty()) {
                    return@withContext AppResult.Success(HealthRefreshSummary(0, 0, 0))
                }
                val semaphore = Semaphore(HEALTH_CONCURRENCY)
                val results = coroutineScope {
                    all.map { camera ->
                        async {
                            semaphore.withPermit {
                                healthChecker.check(camera)
                            }
                        }
                    }.awaitAll()
                }
                results.forEach { result ->
                    cameraDao.updateHealth(
                        cameraId = result.cameraId,
                        isOnline = result.isOnline,
                        checkedAt = result.checkedAtMs
                    )
                }
                val onlineCount = results.count { it.isOnline }
                AppResult.Success(
                    HealthRefreshSummary(
                        totalChecked = results.size,
                        onlineCount = onlineCount,
                        offlineCount = results.size - onlineCount
                    )
                )
            } catch (e: Exception) {
                logger.error(TAG, "Health refresh failed", e)
                AppResult.Failure(AppError.Network("Health refresh failed: ${e.message}", null, e))
            }
        }

    companion object {
        private const val TAG = "CatalogSyncRepository"
        private const val HEALTH_CONCURRENCY = 4
    }
}
