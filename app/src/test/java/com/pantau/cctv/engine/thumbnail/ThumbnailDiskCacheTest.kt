package com.pantau.cctv.engine.thumbnail

import com.pantau.cctv.core.AppLogger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private class CacheTestLogger : AppLogger {
    override fun info(tag: String, message: String) = Unit
    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}

class ThumbnailDiskCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun freshCacheHitsWithinTtlAndMissesAfterExpiration() {
        var nowMs = 1_000_000L
        val cache = ThumbnailDiskCache(
            baseCacheDir = tempFolder.root,
            logger = CacheTestLogger(),
            clockMs = { nowMs }
        )
        cache.setTtlMinutes(4)
        cache.putBytes("cam-1", ByteArray(128) { 1 }, updatedAtEpochMs = nowMs)

        nowMs += 3 * 60_000L
        assertNotNull(cache.getIfFresh("cam-1"))

        nowMs += 2 * 60_000L // Total age = 5 min > 4 min TTL
        assertNull(cache.getIfFresh("cam-1"))
    }

    @Test
    fun lruEvictionKeepsCacheUnderMaxSizeAndClearResetsSize() {
        var nowMs = 1_000L
        val cache = ThumbnailDiskCache(
            baseCacheDir = tempFolder.root,
            logger = CacheTestLogger(),
            maxCacheBytes = 250L,
            clockMs = { nowMs }
        )

        cache.putBytes("cam-1", ByteArray(100) { 1 }, updatedAtEpochMs = 1_000L)
        cache.putBytes("cam-2", ByteArray(100) { 2 }, updatedAtEpochMs = 2_000L)

        // Touch cam-1 so cam-2 becomes the least recently used entry
        nowMs = 3_000L
        assertNotNull(cache.getIfFresh("cam-1"))

        nowMs = 4_000L
        cache.putBytes("cam-3", ByteArray(100) { 3 }, updatedAtEpochMs = 4_000L)

        assertTrue(cache.getCacheSizeBytes() <= 250L)
        assertNull(cache.getAnyExisting("cam-2"))
        assertNotNull(cache.getAnyExisting("cam-1"))
        assertNotNull(cache.getAnyExisting("cam-3"))

        cache.clearCache()
        assertEquals(0L, cache.getCacheSizeBytes())
    }
}
