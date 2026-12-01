package com.pantau.cctv.engine.thumbnail

import com.pantau.cctv.core.AppError
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private class HarvesterTestLogger : AppLogger {
    override fun info(tag: String, message: String) = Unit
    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class StaggeredSequentialHarvesterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun concurrencyNeverExceedsOneAcrossTwentyQueuedCameras() = runTest {
        val activeCount = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)
        val extractedOrder = mutableListOf<String>()
        var fakeClock = 1_000_000L

        val extractor = object : FrameExtractor {
            override suspend fun extractToWebp(
                camera: Camera,
                targetFile: File
            ): AppResult<ThumbnailExtractionOutcome> {
                val running = activeCount.incrementAndGet()
                maxConcurrent.accumulateAndGet(running, Math::max)
                try {
                    delay(25L)
                    targetFile.parentFile?.mkdirs()
                    targetFile.writeBytes(byteArrayOf(1, 2, 3, 4))
                    extractedOrder.add(camera.id)
                    return AppResult.Success(
                        ThumbnailExtractionOutcome(
                            filePath = targetFile.absolutePath,
                            updatedAtEpochMs = fakeClock,
                            byteCount = 4L
                        )
                    )
                } finally {
                    activeCount.decrementAndGet()
                }
            }
        }

        val logger = HarvesterTestLogger()
        val diskCache = ThumbnailDiskCache(tempFolder.root, logger, clockMs = { fakeClock })
        val powerGuard = DevicePowerGuard(logger)
        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = extractor,
            powerGuard = powerGuard,
            dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
            logger = logger,
            cooldownMs = 1_000L,
            clockMs = { fakeClock }
        )

        try {
            val cameras = (1..20).map { idx -> sampleCamera("cam-$idx") }
            // Repeated concurrent-like enqueue calls with prioritized viewport IDs
            harvester.enqueueCameras(cameras, visibleCameraIds = listOf("cam-15", "cam-16"))
            harvester.updateVisiblePriorities(listOf("cam-18", "cam-15"))

            advanceUntilIdle()

            assertEquals(1, maxConcurrent.get())
            assertEquals(20, extractedOrder.size)
            // Viewport priority cam-18 & cam-15 should be processed ahead of tail items
            assertTrue(extractedOrder.indexOf("cam-18") <= 2)
            assertTrue(extractedOrder.indexOf("cam-15") <= 2)
        } finally {
            harvester.shutdown()
        }
    }

    @Test
    fun freshCacheItemsAreSkippedAndExpiredItemsAreRefreshed() = runTest {
        var fakeClock = 1_000_000L
        val extractedIds = mutableListOf<String>()
        val logger = HarvesterTestLogger()
        val diskCache = ThumbnailDiskCache(tempFolder.root, logger, clockMs = { fakeClock })
        diskCache.setTtlMinutes(4)

        // cam-fresh updated 1 min ago, cam-expired updated 10 min ago
        diskCache.putBytes("cam-fresh", byteArrayOf(7, 8, 9), updatedAtEpochMs = fakeClock - 60_000L)
        diskCache.putBytes("cam-expired", byteArrayOf(7, 8, 9), updatedAtEpochMs = fakeClock - 600_000L)

        val extractor = object : FrameExtractor {
            override suspend fun extractToWebp(
                camera: Camera,
                targetFile: File
            ): AppResult<ThumbnailExtractionOutcome> {
                extractedIds.add(camera.id)
                targetFile.writeBytes(byteArrayOf(1, 2, 3))
                return AppResult.Success(ThumbnailExtractionOutcome(targetFile.absolutePath, fakeClock, 3L))
            }
        }

        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = extractor,
            powerGuard = DevicePowerGuard(logger),
            dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
            logger = logger,
            cooldownMs = 100L,
            clockMs = { fakeClock }
        )

        try {
            harvester.enqueueCameras(listOf(sampleCamera("cam-fresh"), sampleCamera("cam-expired")))
            advanceUntilIdle()

            assertEquals(listOf("cam-expired"), extractedIds)
            assertEquals(ThumbnailStatus.READY, harvester.thumbnails.value["cam-fresh"]?.status)
            assertEquals(ThumbnailStatus.READY, harvester.thumbnails.value["cam-expired"]?.status)
        } finally {
            harvester.shutdown()
        }
    }

    @Test
    fun suspendForPlayerCancelsActiveExtractionAndResumeContinuesQueue() = runTest {
        val startedFirst = CompletableDeferred<Unit>()
        val cancelledFirst = AtomicBoolean(false)
        val completedIds = mutableListOf<String>()
        val fakeClock = 1_000_000L
        val logger = HarvesterTestLogger()
        val diskCache = ThumbnailDiskCache(tempFolder.root, logger, clockMs = { fakeClock })

        val extractor = object : FrameExtractor {
            override suspend fun extractToWebp(
                camera: Camera,
                targetFile: File
            ): AppResult<ThumbnailExtractionOutcome> {
                if (camera.id == "cam-1" && !cancelledFirst.get()) {
                    startedFirst.complete(Unit)
                    try {
                        delay(5_000L)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        cancelledFirst.set(true)
                        throw e
                    }
                }
                targetFile.writeBytes(byteArrayOf(1, 2))
                completedIds.add(camera.id)
                return AppResult.Success(ThumbnailExtractionOutcome(targetFile.absolutePath, fakeClock, 2L))
            }
        }

        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = extractor,
            powerGuard = DevicePowerGuard(logger),
            dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
            logger = logger,
            cooldownMs = 50L,
            clockMs = { fakeClock }
        )

        try {
            harvester.enqueueCameras(listOf(sampleCamera("cam-1"), sampleCamera("cam-2")))
            runCurrent()
            startedFirst.await()

            harvester.suspendForPlayer()
            runCurrent()

            assertTrue(cancelledFirst.get())
            assertTrue(completedIds.isEmpty())

            // Advancing time while player is active must NOT extract anything
            advanceTimeBy(10_000L)
            assertTrue(completedIds.isEmpty())

            harvester.resumeAfterPlayer()
            advanceUntilIdle()

            assertEquals(listOf("cam-1", "cam-2"), completedIds)
        } finally {
            harvester.shutdown()
        }
    }

    @Test
    fun errorOnOneCameraDoesNotStopQueueAndLowBatteryPausesHarvester() = runTest {
        val attemptedIds = mutableListOf<String>()
        val fakeClock = 1_000_000L
        val logger = HarvesterTestLogger()
        val diskCache = ThumbnailDiskCache(tempFolder.root, logger, clockMs = { fakeClock })
        val powerGuard = DevicePowerGuard(logger)

        val extractor = object : FrameExtractor {
            override suspend fun extractToWebp(
                camera: Camera,
                targetFile: File
            ): AppResult<ThumbnailExtractionOutcome> {
                attemptedIds.add(camera.id)
                return if (camera.id == "cam-fail") {
                    AppResult.Failure(AppError.Network("HTTP 404", 404))
                } else {
                    targetFile.writeBytes(byteArrayOf(9, 9))
                    AppResult.Success(ThumbnailExtractionOutcome(targetFile.absolutePath, fakeClock, 2L))
                }
            }
        }

        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = extractor,
            powerGuard = powerGuard,
            dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
            logger = logger,
            cooldownMs = 100L,
            clockMs = { fakeClock }
        )

        try {
            powerGuard.updateBattery(percent = 15, isCharging = false)
            harvester.enqueueCameras(listOf(sampleCamera("cam-fail"), sampleCamera("cam-ok")))
            advanceTimeBy(2_000L)
            assertTrue(attemptedIds.isEmpty())

            powerGuard.updateBattery(percent = 50, isCharging = false)
            advanceUntilIdle()

            assertEquals(listOf("cam-fail", "cam-ok"), attemptedIds)
            assertEquals(ThumbnailStatus.ERROR, harvester.thumbnails.value["cam-fail"]?.status)
            assertEquals(ThumbnailStatus.READY, harvester.thumbnails.value["cam-ok"]?.status)
        } finally {
            harvester.shutdown()
        }
    }

    private fun sampleCamera(id: String) = Camera(
        id = id,
        name = "Kamera $id",
        city = "Yogyakarta",
        province = "DI Yogyakarta",
        streamUrl = "https://example.org/$id.m3u8",
        snapshotUrl = null,
        protocol = StreamProtocol.HLS,
        latitude = -7.8,
        longitude = 110.36,
        refererHeader = null,
        userAgentHeader = null,
        isFavorite = false,
        isOnline = true,
        lastCheckedAt = null,
        lastWatchedAt = null,
        nativeResolution = null,
        isCustom = false
    )
}
