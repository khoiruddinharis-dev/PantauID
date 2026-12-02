package com.pantau.cctv.data.repository

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.core.common.RegionMatcher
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        hideOffline: Boolean,
        categoryFilter: String?,
        tollRoadFilter: String?
    ): Flow<List<CameraEntity>> = items.map { map ->
        map.values.filter { cam ->
            (cityFilter == null ||
                cam.city.contains(cityFilter, ignoreCase = true) ||
                cam.province.contains(cityFilter, ignoreCase = true) ||
                cam.searchAliases.contains(cityFilter, ignoreCase = true)) &&
                (categoryFilter == null || cam.category == categoryFilter) &&
                (tollRoadFilter == null || cam.tollRoadName == tollRoadFilter) &&
                (!hideOffline || cam.isOnline) &&
                (searchQuery.isEmpty() ||
                    cam.name.contains(searchQuery, ignoreCase = true) ||
                    cam.city.contains(searchQuery, ignoreCase = true) ||
                    cam.province.contains(searchQuery, ignoreCase = true) ||
                    (cam.tollRoadName ?: "").contains(searchQuery, ignoreCase = true) ||
                    cam.sourcePortal.contains(searchQuery, ignoreCase = true) ||
                    cam.searchAliases.contains(searchQuery, ignoreCase = true))
        }.sortedWith(
            compareByDescending<CameraEntity> { it.isFavorite }
                .thenBy { if (categoryFilter == "TOLL") it.kmMarker ?: 99999.0 else 0.0 }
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
    override suspend fun countV2Entries(): Int =
        items.value.values.count { it.sourcePortal.isNotEmpty() || it.tollRoadName != null }

    override suspend fun countLegacyCityEntries(): Int =
        items.value.values.count { it.city.trim().equals("tangerang", ignoreCase = true) }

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

    @Test
    fun upgradeFromV1ToV2InSingleTransactionPreservesFavoritesHistoryAndCustomCameras() = runTest {
        val dao = InMemoryFakeCameraDao()
        val dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        val logger = RepoTestLogger()

        // Pre-populate DB with legacy v1 rows (sourcePortal == "") and user custom camera + favorite + history
        dao.upsertAll(
            listOf(
                CameraEntity(
                    id = "jogja-1",
                    name = "Old Jogja",
                    city = "Yogyakarta",
                    province = "DI Yogyakarta",
                    streamUrl = "https://example.org/old.m3u8",
                    snapshotUrl = null,
                    protocol = "HLS",
                    latitude = -7.8,
                    longitude = 110.36,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = true,
                    isOnline = true,
                    lastCheckedAt = 100L,
                    lastWatchedAt = 555_000L,
                    nativeResolution = null,
                    isCustom = false
                ),
                CameraEntity(
                    id = "custom-99",
                    name = "Kamera RT Saya",
                    city = "Depok",
                    province = "Jawa Barat",
                    streamUrl = "https://example.org/rt.m3u8",
                    snapshotUrl = null,
                    protocol = "HLS",
                    latitude = -6.4,
                    longitude = 106.8,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = true,
                    isOnline = true,
                    lastCheckedAt = 200L,
                    lastWatchedAt = 666_000L,
                    nativeResolution = null,
                    isCustom = true
                )
            )
        )

        val repo = CatalogSyncRepository(
            cameraDao = dao,
            catalogParser = CameraCatalogParser(logger),
            healthChecker = CameraHealthChecker(OkHttpClient(), dispatcherProvider, logger),
            okHttpClient = OkHttpClient(),
            seedJsonProvider = {
                """
                [
                  {
                    "id": "jogja-1",
                    "name": "Simpang APMD v2",
                    "city": "Yogyakarta",
                    "province": "DI Yogyakarta",
                    "category": "STREET",
                    "sourcePortal": "CCTV JogjaKota",
                    "protocol": "HLS",
                    "streamUrl": "https://cctvjss.jogjakota.go.id/atcs/apmd.m3u8",
                    "latitude": -7.79,
                    "longitude": 110.38
                  },
                  {
                    "id": "tol-jgw-21",
                    "name": "JAGORAWI KM 21+000",
                    "city": "Bogor",
                    "province": "Jawa Barat",
                    "category": "TOLL",
                    "tollRoadName": "Tol Jagorawi",
                    "kmMarker": "KM 21+000",
                    "sourcePortal": "BPJT / Bina Marga",
                    "protocol": "HLS",
                    "streamUrl": "https://jmlive.jasamarga.com/hls/1/km21/index.m3u8",
                    "latitude": -6.5,
                    "longitude": 106.86
                  }
                ]
                """.trimIndent()
            },
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )

        val result = repo.seedIfEmpty()
        assertEquals(AppResult.Success(2), result)

        val upgradedJogja = dao.getById("jogja-1")!!
        assertEquals("Simpang APMD v2", upgradedJogja.name)
        assertTrue(upgradedJogja.isFavorite)
        assertEquals(555_000L, upgradedJogja.lastWatchedAt)
        assertEquals("CCTV JogjaKota", upgradedJogja.sourcePortal)

        val preservedCustom = dao.getById("custom-99")!!
        assertTrue(preservedCustom.isCustom)
        assertTrue(preservedCustom.isFavorite)
        assertEquals(666_000L, preservedCustom.lastWatchedAt)

        val addedToll = dao.getById("tol-jgw-21")!!
        assertEquals("TOLL", addedToll.category)
        assertEquals("Tol Jagorawi", addedToll.tollRoadName)
        assertEquals(21.0, addedToll.kmMarker!!, 0.001)
    }

    @Test
    fun upgradeFromV2LegacyTangerangRefreshesCityAndAliasesWhenSeedSignatureChangesWithoutWipingUserState() = runTest {
        val dao = InMemoryFakeCameraDao()
        val dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        val logger = RepoTestLogger()
        val fakeSigStore = object : CatalogSeedSignatureStore {
            var sig: String? = "old-phase-7b-sig"
            override fun getLastAppliedSignature(): String? = sig
            override fun saveAppliedSignature(signature: String) { sig = signature }
        }

        dao.upsertAll(
            listOf(
                CameraEntity(
                    id = "tol-janger-km-15",
                    name = "JANGER KM 15+500",
                    city = "Tangerang",
                    province = "Banten",
                    streamUrl = "https://example.org/janger15.m3u8",
                    snapshotUrl = null,
                    protocol = "HLS",
                    latitude = -6.2182,
                    longitude = 106.6652,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = true,
                    isOnline = true,
                    lastCheckedAt = 1000L,
                    lastWatchedAt = 999_000L,
                    nativeResolution = null,
                    isCustom = false,
                    category = "TOLL",
                    tollRoadName = "Tol Jakarta–Tangerang",
                    kmMarker = 15.5,
                    searchAliases = "tangerang banten",
                    sourcePortal = "BPJT"
                ),
                CameraEntity(
                    id = "custom-home",
                    name = "CCTV Rumah",
                    city = "Tangerang Selatan",
                    province = "Banten",
                    streamUrl = "https://example.org/home.m3u8",
                    snapshotUrl = null,
                    protocol = "HLS",
                    latitude = -6.30,
                    longitude = 106.66,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = true,
                    isOnline = true,
                    lastCheckedAt = 1000L,
                    lastWatchedAt = 888_000L,
                    nativeResolution = null,
                    isCustom = true,
                    category = "STREET",
                    sourcePortal = "Input Manual Pengguna"
                )
            )
        )

        val repo = CatalogSyncRepository(
            cameraDao = dao,
            catalogParser = CameraCatalogParser(logger),
            healthChecker = CameraHealthChecker(OkHttpClient(), dispatcherProvider, logger),
            okHttpClient = OkHttpClient(),
            seedJsonProvider = {
                """
                [
                  {
                    "id": "tol-janger-km-15",
                    "name": "JANGER KM 15+500",
                    "city": "Kota Tangerang",
                    "province": "Banten",
                    "category": "TOLL",
                    "tollRoadName": "Tol Jakarta–Tangerang",
                    "kmMarker": "KM 15+500",
                    "searchAliases": "kota tangerang tangerang karang tengah kunciran",
                    "sourcePortal": "BPJT",
                    "protocol": "HLS",
                    "streamUrl": "https://example.org/janger15.m3u8",
                    "latitude": -6.2182,
                    "longitude": 106.6652
                  }
                ]
                """.trimIndent()
            },
            dispatcherProvider = dispatcherProvider,
            logger = logger,
            seedSignatureStore = fakeSigStore
        )

        val result = repo.seedIfEmpty()
        assertEquals(AppResult.Success(1), result)

        val upgraded = dao.getById("tol-janger-km-15")!!
        assertEquals("Kota Tangerang", upgraded.city)
        assertTrue(upgraded.searchAliases.contains("kota tangerang"))
        assertTrue(upgraded.isFavorite)
        assertEquals(999_000L, upgraded.lastWatchedAt)

        val matchedByKotaTangerang = repo.observeCamerasFiltered(cityFilter = "Kota Tangerang").first()
        assertEquals(listOf("tol-janger-km-15"), matchedByKotaTangerang.map { it.id })

        val preservedCustom = dao.getById("custom-home")!!
        assertTrue(preservedCustom.isCustom)
        assertTrue(preservedCustom.isFavorite)
    }

    @Test
    fun remoteSyncUpdatesChangedUrlsAddsNewPrunesStaleNonUserAndMarksMissingFavoritesOfflineWhileKeepingCustom() = runTest {
        val dao = InMemoryFakeCameraDao()
        val dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        val logger = RepoTestLogger()
        dao.upsertAll(
            listOf(
                CameraEntity(
                    id = "cam-updated",
                    name = "Simpang Lama",
                    city = "Bandung",
                    province = "Jawa Barat",
                    streamUrl = "https://old.example.org/cam.m3u8",
                    snapshotUrl = null,
                    protocol = "HLS",
                    latitude = -6.91,
                    longitude = 107.61,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = true,
                    isOnline = true,
                    lastCheckedAt = 10L,
                    lastWatchedAt = 100_000L,
                    nativeResolution = null,
                    isCustom = false
                ),
                CameraEntity(
                    id = "cam-stale-plain",
                    name = "Kamera Mati",
                    city = "Bandung",
                    province = "Jawa Barat",
                    streamUrl = "https://old.example.org/dead.m3u8",
                    snapshotUrl = null,
                    protocol = "HLS",
                    latitude = -6.92,
                    longitude = 107.62,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = false,
                    isOnline = true,
                    lastCheckedAt = 10L,
                    lastWatchedAt = null,
                    nativeResolution = null,
                    isCustom = false
                ),
                CameraEntity(
                    id = "cam-stale-fav",
                    name = "Favorit Hilang dari Feed",
                    city = "Bandung",
                    province = "Jawa Barat",
                    streamUrl = "https://old.example.org/favdead.m3u8",
                    snapshotUrl = null,
                    protocol = "HLS",
                    latitude = -6.93,
                    longitude = 107.63,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = true,
                    isOnline = true,
                    lastCheckedAt = 10L,
                    lastWatchedAt = 200_000L,
                    nativeResolution = null,
                    isCustom = false
                ),
                CameraEntity(
                    id = "custom-user",
                    name = "Kamera RT Manual",
                    city = "Bekasi",
                    province = "Jawa Barat",
                    streamUrl = "https://user.example.org/rt.m3u8",
                    snapshotUrl = null,
                    protocol = "HLS",
                    latitude = -6.24,
                    longitude = 106.99,
                    refererHeader = null,
                    userAgentHeader = null,
                    isFavorite = false,
                    isOnline = true,
                    lastCheckedAt = 10L,
                    lastWatchedAt = null,
                    nativeResolution = null,
                    isCustom = true
                )
            )
        )

        val repo = CatalogSyncRepository(
            cameraDao = dao,
            catalogParser = CameraCatalogParser(logger),
            healthChecker = CameraHealthChecker(OkHttpClient(), dispatcherProvider, logger),
            okHttpClient = OkHttpClient(),
            seedJsonProvider = { "[]" },
            dispatcherProvider = dispatcherProvider,
            logger = logger,
            clockMs = { 777_000L }
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                [
                  {"id":"cam-updated","name":"Simpang Baru","city":"Bandung","province":"Jawa Barat","streamUrl":"https://new.example.org/v2.m3u8"},
                  {"id":"cam-new","name":"Simpang Tambahan","city":"Kota Bogor","province":"Jawa Barat","streamUrl":"https://new.example.org/bogor.m3u8"}
                ]
                """.trimIndent()
            )
        )

        val syncRes = repo.syncFromRemoteUrl(server.url("/pantauid_catalog_v2.json").toString())
        assertEquals(AppResult.Success(2), syncRes)

        val updated = dao.getById("cam-updated")!!
        assertEquals("https://new.example.org/v2.m3u8", updated.streamUrl)
        assertEquals("Simpang Baru", updated.name)
        assertTrue(updated.isFavorite)
        assertEquals(100_000L, updated.lastWatchedAt)

        assertNotNull(dao.getById("cam-new"))
        assertNull(dao.getById("cam-stale-plain"))

        val staleFav = dao.getById("cam-stale-fav")!!
        assertFalse(staleFav.isOnline)
        assertTrue(staleFav.isFavorite)
        assertEquals(200_000L, staleFav.lastWatchedAt)

        val custom = dao.getById("custom-user")!!
        assertTrue(custom.isCustom)
        assertTrue(custom.isOnline)
    }
}
