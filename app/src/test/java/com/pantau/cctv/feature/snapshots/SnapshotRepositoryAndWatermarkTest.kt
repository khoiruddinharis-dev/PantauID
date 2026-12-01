package com.pantau.cctv.feature.snapshots

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.data.local.dao.SnapshotRecordDao
import com.pantau.cctv.data.local.entity.SnapshotRecordEntity
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotRepositoryAndWatermarkTest {

    @Test
    fun watermarkFormatterGeneratesTimestampedMetadataAndSafeFilenames() {
        val epoch = Instant.parse("2026-12-01T07:30:15Z").toEpochMilli()
        val meta = WatermarkFormatter.formatMetadata(
            cameraName = "  Simpang APMD (PTZ)  ",
            city = "Yogyakarta",
            capturedAtMs = epoch,
            zoneId = ZoneId.of("Asia/Jakarta")
        )
        assertEquals("PantauID · LIVE", meta.headerLabel)
        assertEquals("Simpang APMD (PTZ)", meta.titleLine)
        assertTrue(meta.subtitleLine.startsWith("Yogyakarta · "))
        assertTrue(meta.subtitleLine.contains("14:30:15"))

        val fileName = WatermarkFormatter.formatFileName(
            cameraId = "jogja-1/ptz test",
            capturedAtMs = epoch,
            zoneId = ZoneId.of("Asia/Jakarta")
        )
        assertEquals("PantauID_jogja-1_ptz_test_20261201_143015.jpg", fileName)
    }

    @Test
    fun saveAndDeleteSnapshotCoordinatesStorageAndRoomDao() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val logger = object : AppLogger {
            override fun info(tag: String, message: String) = Unit
            override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        }
        val fakeDao = FakeSnapshotRecordDao()
        val fakeStorage = FakeMediaImageStorage()
        var nextId = 1
        val repo = RoomMediaStoreSnapshotRepository(
            snapshotRecordDao = fakeDao,
            imageStorage = fakeStorage,
            dispatcherProvider = TestDispatcherProvider(dispatcher),
            logger = logger,
            idGenerator = { "snap-${nextId++}" }
        )

        val cam = Camera(
            id = "qa-mux-bbb",
            name = "Mux Multi-Bitrate",
            city = "Jakarta",
            province = "DKI Jakarta",
            streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            snapshotUrl = null,
            protocol = StreamProtocol.HLS,
            latitude = -6.1754,
            longitude = 106.8272,
            refererHeader = null,
            userAgentHeader = null,
            isFavorite = false,
            isOnline = true,
            lastCheckedAt = null,
            lastWatchedAt = null,
            nativeResolution = "1920x1080",
            isCustom = false
        )

        val sampleJpegPayload = byteArrayOf(-1, -40, 1, 2, 3)
        val saveRes = repo.saveCapturedImage(cam, 1_700_000_000_000L) { out ->
            out.write(sampleJpegPayload)
            true
        }
        assertTrue(saveRes is AppResult.Success)
        val record = (saveRes as AppResult.Success).value
        assertEquals("Pictures/PantauID", fakeStorage.lastDirectory)
        assertTrue(fakeStorage.lastWrittenSize == sampleJpegPayload.size)
        assertEquals(listOf(record), repo.observeSnapshots().first())

        // Storage write failure does not insert orphan DB record
        fakeStorage.failNextSave = true
        val failRes = repo.saveCapturedImage(cam, 1_700_000_005_000L) { true }
        assertTrue(failRes is AppResult.Failure)
        assertEquals(1, repo.observeSnapshots().first().size)

        // Delete removes both MediaStore URI and Room row
        val deleteRes = repo.deleteSnapshot(record)
        assertTrue(deleteRes is AppResult.Success)
        assertEquals(listOf(record.contentUri), fakeStorage.deletedUris)
        assertTrue(repo.observeSnapshots().first().isEmpty())
    }

    private class FakeSnapshotRecordDao : SnapshotRecordDao {
        private val items = MutableStateFlow<Map<String, SnapshotRecordEntity>>(emptyMap())

        override fun observeAll(): Flow<List<SnapshotRecordEntity>> =
            items.map { it.values.sortedByDescending { row -> row.capturedAt } }

        override suspend fun upsert(record: SnapshotRecordEntity) {
            val next = items.value.toMutableMap()
            next[record.id] = record
            items.value = next
        }

        override suspend fun deleteById(id: String) {
            val next = items.value.toMutableMap()
            next.remove(id)
            items.value = next
        }
    }

    private class FakeMediaImageStorage : MediaImageStorage {
        var lastDirectory: String? = null
        var lastWrittenSize: Int = 0
        var failNextSave: Boolean = false
        val deletedUris = mutableListOf<String>()
        private var counter = 100

        override suspend fun saveJpeg(
            displayName: String,
            relativeDirectory: String,
            writer: (OutputStream) -> Boolean
        ): AppResult<String> {
            if (failNextSave) {
                failNextSave = false
                return AppResult.Failure(AppError.Database("Simulated MediaStore write failure"))
            }
            val buffer = ByteArrayOutputStream()
            if (!writer(buffer)) {
                return AppResult.Failure(AppError.Database("Writer returned false"))
            }
            lastDirectory = relativeDirectory
            lastWrittenSize = buffer.size()
            return AppResult.Success("content://media/external/images/media/${counter++}")
        }

        override suspend fun deleteUri(contentUri: String): AppResult<Unit> {
            deletedUris.add(contentUri)
            return AppResult.Success(Unit)
        }
    }
}
