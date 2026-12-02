package com.pantau.cctv.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PantauDatabaseMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PantauDatabase::class.java
    )

    @Test
    fun migrate1To2PreservesFavoritesWatchHistorySavedRoutesSnapshotsAndCustomCameras() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                """
                INSERT INTO cameras (
                    id, name, city, province, streamUrl, snapshotUrl, protocol,
                    latitude, longitude, refererHeader, userAgentHeader,
                    isFavorite, isOnline, lastCheckedAt, lastWatchedAt, nativeResolution, isCustom
                ) VALUES (
                    'jogja-6', 'Simpang Gondomanan', 'Yogyakarta', 'DI Yogyakarta',
                    'https://cctvjss.jogjakota.go.id/atcs/gondomanan.m3u8', NULL, 'HLS',
                    -7.801683, 110.369172, 'https://cctv.jogjakota.go.id/', NULL,
                    1, 1, 1700000000, 1700000999, '1280x720', 0
                )
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO cameras (
                    id, name, city, province, streamUrl, snapshotUrl, protocol,
                    latitude, longitude, refererHeader, userAgentHeader,
                    isFavorite, isOnline, lastCheckedAt, lastWatchedAt, nativeResolution, isCustom
                ) VALUES (
                    'custom-user-1', 'Simpang Rumah', 'Depok', 'Jawa Barat',
                    'https://example.org/custom.m3u8', NULL, 'HLS',
                    -6.402, 106.794, NULL, NULL,
                    1, 1, 1700000100, 1700001234, NULL, 1
                )
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO saved_routes (
                    id, title, originLat, originLon, destLat, destLon, corridorRadiusMeters, createdAt
                ) VALUES ('route-1', 'Kantor -> Rumah', -7.80, 110.36, -7.78, 110.37, 200, 1700000500)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO snapshot_records (id, cameraId, cameraName, city, contentUri, capturedAt)
                VALUES ('snap-1', 'jogja-6', 'Simpang Gondomanan', 'Yogyakarta', 'content://media/1', 1700000888)
                """.trimIndent()
            )
            close()
        }

        helper.runMigrationsAndValidate(TEST_DB, 2, true, PantauDatabaseMigrations.MIGRATION_1_2)

        val migratedDb = Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            PantauDatabase::class.java,
            TEST_DB
        ).addMigrations(PantauDatabaseMigrations.MIGRATION_1_2).build()

        runBlocking {
            val jogja = migratedDb.cameraDao().getById("jogja-6")!!
            assertTrue(jogja.isFavorite)
            assertEquals(1700000999L, jogja.lastWatchedAt)
            assertEquals("STREET", jogja.category)
            assertNull(jogja.tollRoadName)
            assertNull(jogja.kmMarker)
            assertEquals("", jogja.searchAliases)
            assertEquals("", jogja.sourcePortal)

            val custom = migratedDb.cameraDao().getById("custom-user-1")!!
            assertTrue(custom.isCustom)
            assertTrue(custom.isFavorite)
            assertEquals(1700001234L, custom.lastWatchedAt)

            assertEquals(1, migratedDb.savedRouteDao().observeAll().first().size)
            assertEquals(1, migratedDb.snapshotRecordDao().observeAll().first().size)
        }
        migratedDb.close()
    }

    companion object {
        private const val TEST_DB = "pantau-migration-test.db"
    }
}
