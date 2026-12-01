package com.pantau.cctv.engine.thumbnail

import com.pantau.cctv.core.AppLogger
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ThumbnailCacheRecord(
    val cameraId: String,
    val fileName: String,
    val updatedAtEpochMs: Long,
    val lastAccessedEpochMs: Long,
    val sizeBytes: Long
)

data class CachedThumbnail(
    val cameraId: String,
    val file: File,
    val updatedAtEpochMs: Long
)

/**
 * Local WebP thumbnail disk cache with configurable TTL (default 4 min) and LRU eviction.
 */
class ThumbnailDiskCache(
    baseCacheDir: File,
    private val logger: AppLogger,
    private val maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val cacheDir = File(baseCacheDir, THUMBNAIL_DIR_NAME).apply { mkdirs() }
    private val indexFile = File(cacheDir, INDEX_FILE_NAME)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    @Volatile
    private var defaultTtlMs: Long = DEFAULT_TTL_MINUTES * 60_000L

    private val records = LinkedHashMap<String, ThumbnailCacheRecord>()

    init {
        loadIndexLocked()
    }

    fun setTtlMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_TTL_MINUTES, MAX_TTL_MINUTES)
        defaultTtlMs = clamped * 60_000L
    }

    fun getDefaultTtlMs(): Long = defaultTtlMs

    fun getTargetFile(cameraId: String): File {
        cacheDir.mkdirs()
        return File(cacheDir, fileNameFor(cameraId))
    }

    fun getIfFresh(
        cameraId: String,
        effectiveTtlMs: Long = defaultTtlMs,
        nowMs: Long = clockMs()
    ): CachedThumbnail? = synchronized(lock) {
        val record = records[cameraId] ?: return null
        val file = File(cacheDir, record.fileName)
        if (!file.exists() || file.length() <= 0L) {
            records.remove(cameraId)
            saveIndexLocked()
            return null
        }
        val ageMs = nowMs - record.updatedAtEpochMs
        if (ageMs < 0L || ageMs >= effectiveTtlMs) {
            return null
        }
        records[cameraId] = record.copy(lastAccessedEpochMs = nowMs)
        saveIndexLocked()
        CachedThumbnail(cameraId = cameraId, file = file, updatedAtEpochMs = record.updatedAtEpochMs)
    }

    fun getAnyExisting(cameraId: String): CachedThumbnail? = synchronized(lock) {
        val record = records[cameraId] ?: return null
        val file = File(cacheDir, record.fileName)
        if (!file.exists() || file.length() <= 0L) return null
        CachedThumbnail(cameraId = cameraId, file = file, updatedAtEpochMs = record.updatedAtEpochMs)
    }

    fun putBytes(
        cameraId: String,
        webpBytes: ByteArray,
        updatedAtEpochMs: Long = clockMs()
    ): File = synchronized(lock) {
        cacheDir.mkdirs()
        val target = getTargetFile(cameraId)
        val tmp = File(cacheDir, "${target.name}.tmp")
        tmp.writeBytes(webpBytes)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        recordCommitLocked(cameraId, target, updatedAtEpochMs)
        target
    }

    fun commitFile(
        cameraId: String,
        file: File,
        updatedAtEpochMs: Long = clockMs()
    ) = synchronized(lock) {
        if (!file.exists() || file.length() <= 0L) return@synchronized
        recordCommitLocked(cameraId, file, updatedAtEpochMs)
    }

    fun getCacheSizeBytes(): Long = synchronized(lock) {
        records.values.sumOf { it.sizeBytes }
    }

    fun clearCache() = synchronized(lock) {
        records.clear()
        cacheDir.listFiles()?.forEach { child ->
            if (!child.delete()) {
                logger.warn(TAG, "Failed deleting cache file ${child.name}")
            }
        }
    }

    private fun recordCommitLocked(cameraId: String, file: File, updatedAtEpochMs: Long) {
        records[cameraId] = ThumbnailCacheRecord(
            cameraId = cameraId,
            fileName = file.name,
            updatedAtEpochMs = updatedAtEpochMs,
            lastAccessedEpochMs = updatedAtEpochMs,
            sizeBytes = file.length()
        )
        evictLruIfNeededLocked()
        saveIndexLocked()
    }

    private fun evictLruIfNeededLocked() {
        var total = records.values.sumOf { it.sizeBytes }
        if (total <= maxCacheBytes) return

        val orderedOldest = records.values.sortedBy { it.lastAccessedEpochMs }
        for (entry in orderedOldest) {
            if (total <= maxCacheBytes) break
            val victim = File(cacheDir, entry.fileName)
            if (victim.exists() && !victim.delete()) {
                logger.warn(TAG, "Failed evicting LRU thumbnail ${victim.name}")
            }
            records.remove(entry.cameraId)
            total -= entry.sizeBytes
        }
    }

    private fun loadIndexLocked() {
        if (!indexFile.exists()) return
        try {
            val loaded = json.decodeFromString<List<ThumbnailCacheRecord>>(indexFile.readText(Charsets.UTF_8))
            records.clear()
            loaded.forEach { rec ->
                if (File(cacheDir, rec.fileName).exists()) {
                    records[rec.cameraId] = rec
                }
            }
        } catch (e: Exception) {
            logger.warn(TAG, "Corrupt thumbnail cache index, resetting", e)
            records.clear()
        }
    }

    private fun saveIndexLocked() {
        try {
            cacheDir.mkdirs()
            indexFile.writeText(json.encodeToString(records.values.toList()), Charsets.UTF_8)
        } catch (e: Exception) {
            logger.warn(TAG, "Failed persisting thumbnail cache index", e)
        }
    }

    private fun fileNameFor(cameraId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(cameraId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return "thumb_$digest.webp"
    }

    companion object {
        private const val TAG = "ThumbnailDiskCache"
        private const val THUMBNAIL_DIR_NAME = "thumbnails"
        private const val INDEX_FILE_NAME = "_index.json"
        const val MIN_TTL_MINUTES = 3
        const val DEFAULT_TTL_MINUTES = 4
        const val MAX_TTL_MINUTES = 5
        const val DEFAULT_MAX_CACHE_BYTES = 50L * 1024L * 1024L
    }
}
