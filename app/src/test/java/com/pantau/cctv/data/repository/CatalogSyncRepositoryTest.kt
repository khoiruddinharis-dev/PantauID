package com.pantau.cctv.data.repository

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.data.local.dao.CameraDao
import com.pantau.cctv.data.local.dao.RegionSummaryTuple
import com.pantau.cctv.data.local.entity.CameraEntity
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.domain.repository.ManualCameraInput
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class InMemoryFakeCameraDao : CameraDao {
    private val items = MutableStateFlow<Map<String, CameraEntity>>(emptyMap())

    override fun observeAll(): Flow<List<CameraEntity>> =
        items.map { it.values.sortedWith(compareByDescending<CameraEntity> { c -> c.isFavorite }.thenBy { c -> c.city }.thenBy { c -> c.name }) }

    override fun observeFiltered(
        cityFilter: String?,
        searchQuery: String,
        hideOffline: Boolean
    ): Flow<List<CameraEntity>> = items.map { map ->
        map.values.filter { cam ->
            (cityFilter == null || cam.city == cityFilter) &&
                (!hideOffline || cam.isOnline) &&
                (searchQuery.isEmpty() ||
                    cam.name.contains(searchQuery, ignoreCase = true) ||
                    cam.city.contains(searchQuery, ignoreCase = true))
        }.sortedWith(
            compareByDescending<CameraEntity> { it.isFavorite }
                .thenBy { it.city }
                .thenBy { it.name }
        )
    }

    override fun observeRegionSummaries(): Flow<List<RegionSummaryTuple>> = items.map { map ->
        map.values.groupBy { it.city to it.province }
            .map { (key, list) ->
                RegionSummaryTuple(
                    city = key.first,
                    province = key.second,
                    totalCameras = list.size,
                    onlineCameras = list.count { it.isOnline }
                )
            }
            .sortedWith(compareByDescending<RegionSummaryTuple> { it.totalCameras }.thenBy { it.city })
    }

    override fun observeWatchHistory(limit: Int): Flow<List<CameraEntity>> = items.map { map ->
        map.values.filter { it.lastWatchedAt != null }
            .sortedByDescending { it.lastWatchedAt }
            .take(limit)
    }

    override suspend fun getAllOnce(): List<CameraEntity> = items.value.values.toList()
    override suspend fun getById(cameraId: String): CameraEntity? = items.value[cameraId]
    override suspend fun countAll(): Int = items.value.size

    override suspend fun upsertAll(cameras: List<CameraEntity>) {
        val next = items.value.toMutableMap()
        cameras.forEach { next[it.id] = it }
        items.value = next
    }

    override suspend fun upsert(camera: CameraEntity) {
        val next = items.value.toMutableMap()
        next[camera.id] = camera
        items.value = next
    }

    override suspend fun updateHealth(cameraId: String, isOnline: Boolean, checkedAt: Long) {
        val existing = items.value[cameraId] ?: return
        upsert(existing.copy(isOnline = isOnline, lastCheckedAt = checkedAt))
    }

    override suspend fun markWatched(cameraId: String, timestamp: Long) {
        val existing = items.value[cameraId] ?: return
        upsert(existing.copy(lastWatchedAt = timestamp))
    }

    override suspend fun clearWatchHistory() {
        val next = items.value.mapValues { (_, v) -> v.copy(lastWatchedAt = null) }
        items.value = next
    }

    override suspend fun toggleFavorite(cameraId: String) {
        val existing = items.value[cameraId] ?: return
        upsert(existing.copy(isFavorite = !existing.isFavorite))
    }

    override suspend fun deleteById(cameraId: String) {
        val next = items.value.toMutableMap()
        next.remove(cameraId)
        items.value = next
    }
}

private class RepoTestLogger : AppLogger {
    override fun info(tag: String, message: String) = Unit
    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogSyncRepositoryTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun filtersByRegionSearchHideOfflineAndWatchHistoryOrder() = runTest {
        val dao = InMemoryFakeCameraDao()
        val dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        val logger = RepoTestLogger()
        val repo = CatalogSyncRepository(
            cameraDao = dao,
            catalogParser = CameraCatalogParser(logger),
            healthChecker = CameraHealthChecker(OkHttpClient(), dispatcherProvider, logger),
            okHttpClient = OkHttpClient(),
            seedJsonProvider = {
                """
                [
                  {"id":"y1","name":"Simpang KM Nol","city":"Yogyakarta","streamUrl":"https://example.org/y1.m3u8"},
                  {"id":"y2","name":"Simpang Permata","city":"Yogyakarta","streamUrl":"https://example.org/y2.m3u8"},
                  {"id":"b1","name":"Alun-Alun Bandung","city":"Bandung","streamUrl":"https://example.org/b1.m3u8"}
                ]
                """.trimIndent()
            },
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )

        val seeded = repo.seedIfEmpty()
        assertEquals(AppResult.Success(3), seeded)

        // Mark y2 offline and verify hideOffline filters it out
        dao.updateHealth("y2", isOnline = false, checkedAt = 500L)
        val onlyOnlineYogya = repo.observeCameras(cityFilter = "Yogyakarta", hideOffline = true).first()
        assertEquals(listOf("y1"), onlyOnlineYogya.map { it.id })

        // Verify search query across all cities
        val searchBandung = repo.observeCameras(searchQuery = "Alun").first()
        assertEquals(listOf("b1"), searchBandung.map { it.id })

        // Verify watch history ordering descending by lastWatchedAt
        repo.markWatched("y1", 100L)
        repo.markWatched("b1", 300L)
        repo.markWatched("y2", 200L)
        assertEquals(listOf("b1", "y2", "y1"), repo.observeWatchHistory().first().map { it.id })

        repo.clearWatchHistory()
        assertTrue(repo.observeWatchHistory().first().isEmpty())
    }

    @Test
    fun addCustomCameraValidatesUrlAndPersistsCustomFlag() = runTest {
        val dao = InMemoryFakeCameraDao()
        val dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        val logger = RepoTestLogger()
        val repo = CatalogSyncRepository(
            cameraDao = dao,
            catalogParser = CameraCatalogParser(logger),
            healthChecker = CameraHealthChecker(OkHttpClient(), dispatcherProvider, logger),
            okHttpClient = OkHttpClient(),
            seedJsonProvider = { "[]" },
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )

        val bad = repo.addCustomCamera(
            ManualCameraInput(name = "Invalid", city = "Semarang", province = "Jateng", streamUrl = "ftp://bad")
        )
        assertTrue(bad is AppResult.Failure)
        assertTrue((bad as AppResult.Failure).error is AppError.Validation)

        val good = repo.addCustomCamera(
            ManualCameraInput(
                name = "Simpang Lima",
                city = "Semarang",
                province = "Jawa Tengah",
                streamUrl = "https://example.org/simpang5.m3u8",
                protocol = StreamProtocol.HLS
            )
        )
        assertTrue(good is AppResult.Success)
        val added = (good as AppResult.Success).value
        assertTrue(added.isCustom)
        assertEquals("Semarang", added.city)
    }

    @Test
    fun remoteSyncPreservesFavoritesAndReportsHttpErrors() = runTest {
        val dao = InMemoryFakeCameraDao()
        val dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        val logger = RepoTestLogger()
        val repo = CatalogSyncRepository(
            cameraDao = dao,
            catalogParser = CameraCatalogParser(logger),
            healthChecker = CameraHealthChecker(OkHttpClient(), dispatcherProvider, logger),
            okHttpClient = OkHttpClient(),
            seedJsonProvider = {
                """[{"id":"c1","name":"Old Name","city":"Bandung","streamUrl":"https://example.org/1.m3u8"}]"""
            },
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
        repo.seedIfEmpty()
        repo.toggleFavorite("c1")
        repo.markWatched("c1", 999L)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"id":"c1","name":"Updated Name","city":"Bandung","streamUrl":"https://example.org/1.m3u8"}]"""
            )
        )
        val syncOk = repo.syncFromRemoteUrl(server.url("/catalog.json").toString())
        assertEquals(AppResult.Success(1), syncOk)
        val updated = dao.getById("c1")!!
        assertEquals("Updated Name", updated.name)
        assertTrue(updated.isFavorite)
        assertEquals(999L, updated.lastWatchedAt)

        server.enqueue(MockResponse().setResponseCode(500))
        val syncErr = repo.syncFromRemoteUrl(server.url("/broken.json").toString())
        assertTrue(syncErr is AppResult.Failure)
        assertEquals(500, ((syncErr as AppResult.Failure).error as AppError.Network).httpCode)
    }
}
