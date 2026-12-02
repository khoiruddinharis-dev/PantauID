package com.pantau.cctv.data.repository

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.common.RegionMatcher
import com.pantau.cctv.data.local.dao.CameraDao
import com.pantau.cctv.data.local.entity.CameraEntity
import com.pantau.cctv.data.remote.BatchHealthCheckRunner
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.JavaTollCorridorCatalog
import com.pantau.cctv.domain.model.RegionSummary
import com.pantau.cctv.domain.model.SmartCameraSearchEngine
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.repository.HealthRefreshSummary
import com.pantau.cctv.domain.repository.ManualCameraInput
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Room-backed repository handling transactional v2 catalog seeding/upgrades,
 * smart multi-token search, toll corridor ordering, manual cameras, and batched health probes.
 */
class CatalogSyncRepository(
    private val cameraDao: CameraDao,
    private val catalogParser: CameraCatalogParser,
    private val healthChecker: CameraHealthChecker,
    private val okHttpClient: OkHttpClient,
    private val seedJsonProvider: () -> String,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val batchHealthRunner: BatchHealthCheckRunner = BatchHealthCheckRunner(healthChecker),
    private val seedSignatureStore: CatalogSeedSignatureStore? = null
) : CameraRepository {

    override fun observeCameras(
        cityFilter: String?,
        searchQuery: String,
        hideOffline: Boolean
    ): Flow<List<Camera>> = observeCamerasFiltered(
        cityFilter = cityFilter,
        categoryFilter = null,
        tollRoadFilter = null,
        searchQuery = searchQuery,
        hideOffline = hideOffline
    )

    override fun observeCamerasFiltered(
        cityFilter: String?,
        categoryFilter: CameraCategory?,
        tollRoadFilter: String?,
        searchQuery: String,
        hideOffline: Boolean
    ): Flow<List<Camera>> {
        val normalizedCity = cityFilter?.trim()?.takeIf { it.isNotEmpty() }
        val sqlCityToken = RegionMatcher.sqlCandidateToken(normalizedCity)
        val normalizedToll = tollRoadFilter?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedQuery = searchQuery.trim()
        val sqlToken = SmartCameraSearchEngine.primarySqlFilterToken(normalizedQuery)
        return cameraDao.observeFiltered(
            cityFilter = sqlCityToken,
            searchQuery = sqlToken,
            hideOffline = hideOffline,
            categoryFilter = categoryFilter?.name,
            tollRoadFilter = normalizedToll
        ).map { entities ->
            val domain = entities.map { it.toDomain() }
                .let { list ->
                    if (normalizedCity == null) list
                    else list.filter { RegionMatcher.matchesRegion(it, normalizedCity) }
                }
            val matched = if (normalizedQuery.isEmpty() || sqlToken.isNotEmpty()) {
                if (normalizedQuery.isEmpty()) domain else SmartCameraSearchEngine.filterCameras(domain, normalizedQuery)
            } else {
                SmartCameraSearchEngine.filterCameras(domain, normalizedQuery)
            }
            if (categoryFilter == CameraCategory.TOLL) {
                JavaTollCorridorCatalog.sortTollCamerasChronologically(matched)
            } else {
                matched
            }
        }.flowOn(dispatcherProvider.io)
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
            val totalExisting = cameraDao.countAll()
            val v2Existing = cameraDao.countV2Entries()
            val legacyTangerang = cameraDao.countLegacyCityEntries()
            val rawJson = seedJsonProvider()
            val signature = computeCatalogSha256(rawJson)
            val savedSignature = seedSignatureStore?.getLastAppliedSignature()
            val seedChanged = seedSignatureStore != null && savedSignature != signature
            if (totalExisting > 0 && v2Existing > 0 && legacyTangerang == 0 && !seedChanged) {
                return@withContext AppResult.Success(0)
            }
            when (val parsed = catalogParser.parse(rawJson)) {
                is AppResult.Failure -> parsed
                is AppResult.Success -> {
                    val hasV2Payload = parsed.value.cameras.any {
                        it.sourcePortal.isNotBlank() || it.tollRoadName != null
                    }
                    // On clean install (totalExisting == 0) always seed; on v1->v2 upgrade only upgrade if asset has v2 fields
                    if (totalExisting > 0 && v2Existing == 0 && !hasV2Payload) {
                        return@withContext AppResult.Success(0)
                    }
                    val entities = parsed.value.cameras.map { CameraEntity.fromDomain(it) }
                    cameraDao.mergeCatalogPreservingUserState(
                        incoming = entities,
                        pruneNonUserMissing = totalExisting > 0 && entities.size >= 100
                    )
                    seedSignatureStore?.saveAppliedSignature(signature)
                    logger.info(TAG, "Transactionally merged ${entities.size} cameras into Room v2")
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
                if (parsed.value.cameras.isEmpty()) {
                    return@withContext AppResult.Failure(AppError.Parse("Katalog jarak jauh kosong (0 kamera)"))
                }
                try {
                    val incoming = parsed.value.cameras.map { CameraEntity.fromDomain(it) }
                    cameraDao.mergeCatalogPreservingUserState(
                        incoming = incoming,
                        pruneNonUserMissing = true,
                        checkedAtMs = clockMs()
                    )
                    logger.info(TAG, "Transactionally synced ${incoming.size} cameras from $trimmedUrl")
                    AppResult.Success(incoming.size)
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
                snapshotUrl = input.snapshotUrl?.trim()?.takeIf { CameraCatalogParser.isValidHttpUrl(it) },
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
                isCustom = true,
                category = CameraCategory.STREET,
                searchAliases = "manual kustom $city ${input.province}".trim().lowercase(),
                sourcePortal = "Input Manual Pengguna"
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
        refreshHealthScoped(cameraIds = null)

    override suspend fun refreshHealthScoped(
        cameraIds: List<String>?,
        onProgress: (checkedCount: Int, totalCount: Int) -> Unit
    ): AppResult<HealthRefreshSummary> = withContext(dispatcherProvider.io) {
        try {
            val all = cameraDao.getAllOnce().map { it.toDomain() }
            val targetCameras = if (cameraIds == null) {
                all
            } else {
                val idSet = cameraIds.toHashSet()
                all.filter { it.id in idSet }
            }
            if (targetCameras.isEmpty()) {
                return@withContext AppResult.Success(HealthRefreshSummary(0, 0, 0))
            }
            val results = batchHealthRunner.checkInBatches(targetCameras) { batchResults, checked, total ->
                cameraDao.updateHealthBatch(
                    batchResults.map { Triple(it.cameraId, it.isOnline, it.checkedAtMs) }
                )
                onProgress(checked, total)
            }
            val onlineCount = results.count { it.isOnline }
            AppResult.Success(
                HealthRefreshSummary(
                    totalChecked = results.size,
                    onlineCount = onlineCount,
                    offlineCount = results.size - onlineCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "Scoped health refresh failed", e)
            AppResult.Failure(AppError.Network("Health refresh failed: ${e.message}", null, e))
        }
    }

    companion object {
        private const val TAG = "CatalogSyncRepository"
    }
}
