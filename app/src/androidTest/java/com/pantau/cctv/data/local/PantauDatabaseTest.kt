package com.pantau.cctv.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.data.local.entity.CameraEntity
import com.pantau.cctv.data.local.entity.SavedRouteEntity
import com.pantau.cctv.data.local.entity.SnapshotRecordEntity
import com.pantau.cctv.data.remote.CameraCatalogParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PantauDatabaseTest {

    private lateinit var context: Context
    private lateinit var db: PantauDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PantauDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun seedsAssetCatalogQueriesRegionsHealthAndWatchHistoryInSqlite() = runBlocking {
        val rawSeed = context.assets.open("catalog_seed.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val parsed = CameraCatalogParser(AndroidAppLogger()).parse(rawSeed)
        assertTrue(parsed is AppResult.Success)
        val cameras = (parsed as AppResult.Success).value.cameras
        assertTrue(cameras.size >= 10)

        db.cameraDao().upsertAll(cameras.map { CameraEntity.fromDomain(it) })

        val regions = db.cameraDao().observeRegionSummaries().first()
        assertTrue(regions.any { it.city == "Yogyakarta" && it.totalCameras >= 5 })
        assertTrue(regions.any { it.city == "Bandung" && it.totalCameras >= 5 })

        val firstYogya = db.cameraDao().observeFiltered(
            cityFilter = "Yogyakarta",
            searchQuery = "",
            hideOffline = false
        ).first().first()

        // Mark one Yogyakarta camera offline and verify hideOffline excludes it
        db.cameraDao().updateHealth(firstYogya.id, isOnline = false, checkedAt = 1000L)
        val onlineYogya = db.cameraDao().observeFiltered(
            cityFilter = "Yogyakarta",
            searchQuery = "",
            hideOffline = true
        ).first()
        assertTrue(onlineYogya.none { it.id == firstYogya.id })

        // Verify watch history ordering & clearing
        val secondYogya = onlineYogya.first()
        db.cameraDao().markWatched(firstYogya.id, 100L)
        db.cameraDao().markWatched(secondYogya.id, 250L)

        val history = db.cameraDao().observeWatchHistory(limit = 10).first()
        assertEquals(listOf(secondYogya.id, firstYogya.id), history.map { it.id })

        db.cameraDao().clearWatchHistory()
        assertTrue(db.cameraDao().observeWatchHistory().first().isEmpty())
    }

    @Test
    fun savedRouteAndSnapshotRecordCrudWorks() = runBlocking {
        val route = SavedRouteEntity(
            id = "route-1",
            title = "Rumah -> Kantor",
            originLat = -7.78,
            originLon = 110.36,
            destLat = -7.80,
            destLon = 110.37,
            corridorRadiusMeters = 200,
            createdAt = 1700000000L
        )
        db.savedRouteDao().upsert(route)
        assertEquals(1, db.savedRouteDao().observeAll().first().size)
        db.savedRouteDao().deleteById("route-1")
        assertTrue(db.savedRouteDao().observeAll().first().isEmpty())

        val snap = SnapshotRecordEntity(
            id = "snap-1",
            cameraId = "jogja-6",
            cameraName = "Simpang KM Nol",
            city = "Yogyakarta",
            contentUri = "content://media/external/images/media/123",
            capturedAt = 1700000500L
        )
        db.snapshotRecordDao().upsert(snap)
        assertEquals(1, db.snapshotRecordDao().observeAll().first().size)
        db.snapshotRecordDao().deleteById("snap-1")
        assertTrue(db.snapshotRecordDao().observeAll().first().isEmpty())
    }
}
