package com.pantau.cctv.feature.snapshots

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.data.local.dao.SnapshotRecordDao
import com.pantau.cctv.data.local.entity.SnapshotRecordEntity
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.SnapshotRecord
import java.io.File
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Abstraction for image gallery persistence so SnapshotRepository can be tested deterministically on JVM.
 */
interface MediaImageStorage {
    suspend fun saveJpeg(
        displayName: String,
        relativeDirectory: String,
        writer: (OutputStream) -> Boolean
    ): AppResult<String>

    suspend fun deleteUri(contentUri: String): AppResult<Unit>
}

interface SnapshotRepository {
    fun observeSnapshots(): Flow<List<SnapshotRecord>>
    suspend fun saveCapturedImage(
        camera: Camera,
        capturedAtMs: Long,
        jpegWriter: (OutputStream) -> Boolean
    ): AppResult<SnapshotRecord>

    suspend fun deleteSnapshot(record: SnapshotRecord): AppResult<Unit>
}

class MediaStoreImageStorage(
    private val contentResolver: ContentResolver,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger
) : MediaImageStorage {

    override suspend fun saveJpeg(
        displayName: String,
        relativeDirectory: String,
        writer: (OutputStream) -> Boolean
    ): AppResult<String> = withContext(dispatcherProvider.io) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, relativeDirectory)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "PantauID"
                ).apply { mkdirs() }
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, File(dir, displayName).absolutePath)
            }
        }

        var insertedUri: Uri? = null
        try {
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext AppResult.Failure(
                    AppError.Database("MediaStore menolak pembuatan entri gambar baru.")
                )
            insertedUri = uri

            val stream = contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Tidak dapat membuka output stream MediaStore")
            stream.use { out ->
                val ok = writer(out)
                if (!ok) {
                    throw IllegalStateException("Gagal mengompresi frame menjadi JPEG")
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publishValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                contentResolver.update(uri, publishValues, null, null)
            }

            AppResult.Success(uri.toString())
        } catch (e: Exception) {
            logger.error(TAG, "Failed writing snapshot into MediaStore", e)
            insertedUri?.let { orphan ->
                try {
                    contentResolver.delete(orphan, null, null)
                } catch (cleanupEx: Exception) {
                    logger.warn(TAG, "Failed cleaning orphan MediaStore URI: $orphan", cleanupEx)
                }
            }
            AppResult.Failure(AppError.Database("Gagal menyimpan jepretan ke galeri: ${e.message}", e))
        }
    }

    override suspend fun deleteUri(contentUri: String): AppResult<Unit> = withContext(dispatcherProvider.io) {
        try {
            val uri = Uri.parse(contentUri)
            contentResolver.delete(uri, null, null)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            logger.warn(TAG, "MediaStore delete failed for $contentUri (continuing DB cleanup)", e)
            AppResult.Failure(AppError.Database("Berkas galeri tidak dapat dihapus: ${e.message}", e))
        }
    }

    companion object {
        private const val TAG = "MediaStoreImageStorage"
    }
}

class RoomMediaStoreSnapshotRepository(
    private val snapshotRecordDao: SnapshotRecordDao,
    private val imageStorage: MediaImageStorage,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) : SnapshotRepository {

    override fun observeSnapshots(): Flow<List<SnapshotRecord>> {
        return snapshotRecordDao.observeAll()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatcherProvider.io)
    }

    override suspend fun saveCapturedImage(
        camera: Camera,
        capturedAtMs: Long,
        jpegWriter: (OutputStream) -> Boolean
    ): AppResult<SnapshotRecord> = withContext(dispatcherProvider.io) {
        val displayName = WatermarkFormatter.formatFileName(camera.id, capturedAtMs)
        when (val saved = imageStorage.saveJpeg(displayName, RELATIVE_PICTURES_DIR, jpegWriter)) {
            is AppResult.Failure -> saved
            is AppResult.Success -> {
                try {
                    val record = SnapshotRecord(
                        id = idGenerator(),
                        cameraId = camera.id,
                        cameraName = camera.name,
                        city = camera.city,
                        contentUri = saved.value,
                        capturedAt = capturedAtMs
                    )
                    snapshotRecordDao.upsert(SnapshotRecordEntity.fromDomain(record))
                    logger.info(TAG, "Saved snapshot ${record.id} -> ${record.contentUri}")
                    AppResult.Success(record)
                } catch (e: Exception) {
                    logger.error(TAG, "Failed persisting SnapshotRecord in Room", e)
                    AppResult.Failure(AppError.Database("Gagal mencatat metadata jepretan", e))
                }
            }
        }
    }

    override suspend fun deleteSnapshot(record: SnapshotRecord): AppResult<Unit> = withContext(dispatcherProvider.io) {
        val mediaDelete = imageStorage.deleteUri(record.contentUri)
        if (mediaDelete is AppResult.Failure) {
            logger.warn(TAG, "MediaStore removal warning: ${mediaDelete.error.message}", mediaDelete.error.cause)
        }
        return@withContext try {
            snapshotRecordDao.deleteById(record.id)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            logger.error(TAG, "Failed deleting snapshot row ${record.id}", e)
            AppResult.Failure(AppError.Database("Gagal menghapus catatan jepretan", e))
        }
    }

    companion object {
        private const val TAG = "SnapshotRepository"
        const val RELATIVE_PICTURES_DIR = "Pictures/PantauID"
    }
}
