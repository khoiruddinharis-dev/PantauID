package com.pantau.cctv.engine.thumbnail

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DefaultDispatcherProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThumbnailHarvesterStressTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var testRoot: File
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testRoot = File(context.cacheDir, "harvester_stress_test").apply {
            deleteRecursively()
            mkdirs()
        }
        tempDir = File(testRoot, "hls_temp").apply { mkdirs() }
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        testRoot.deleteRecursively()
    }

    @Test
    fun stressSixteenItemsSequentialWebpEncodingLeavesZeroTempFilesAndMaxConcurrencyOne() = runBlocking {
        val samplePngBytes = createSamplePngBytes(800, 450)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/snap/") -> {
                        MockResponse()
                            .setResponseCode(200)
                            .setHeader("Content-Type", "image/png")
                            .setBody(Buffer().write(samplePngBytes))
                    }
                    path == "/bad.m3u8" -> MockResponse().setResponseCode(404)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val logger = AndroidAppLogger()
        val diskCache = ThumbnailDiskCache(testRoot, logger)
        val realExtractor = SingleFrameExtractor(
            okHttpClient = OkHttpClient(),
            tempDir = tempDir,
            dispatcherProvider = DefaultDispatcherProvider(),
            logger = logger
        )

        val activeCount = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)
        val instrumentedExtractor = object : FrameExtractor {
            override suspend fun extractToWebp(
                camera: Camera,
                targetFile: File
            ): AppResult<ThumbnailExtractionOutcome> {
                val running = activeCount.incrementAndGet()
                maxConcurrent.accumulateAndGet(running, Math::max)
                return try {
                    realExtractor.extractToWebp(camera, targetFile)
                } finally {
                    activeCount.decrementAndGet()
                }
            }
        }

        val harvester = StaggeredSequentialHarvester(
            diskCache = diskCache,
            frameExtractor = instrumentedExtractor,
            powerGuard = DevicePowerGuard(logger),
            dispatcherProvider = DefaultDispatcherProvider(),
            logger = logger,
            cooldownMs = 50L
        )

        try {
            val cameras = (1..16).map { idx ->
                Camera(
                    id = "stress-$idx",
                    name = "Simpang Stress $idx",
                    city = "Yogyakarta",
                    province = "DI Yogyakarta",
                    streamUrl = server.url("/snap/$idx.png").toString(),
                    snapshotUrl = server.url("/snap/$idx.png").toString(),
                    protocol = StreamProtocol.SNAPSHOT,
                    latitude = -7.8,
                    longitude = 110.36,
                    refererHeader = "https://cctv.jogjakota.go.id/",
                    userAgentHeader = null,
                    isFavorite = false,
                    isOnline = true,
                    lastCheckedAt = null,
                    lastWatchedAt = null,
                    nativeResolution = null,
                    isCustom = false
                )
            }

            harvester.enqueueCameras(cameras, visibleCameraIds = listOf("stress-1", "stress-2"))

            val completedMap = withTimeout(25_000L) {
                harvester.thumbnails.first { map ->
                    val failed = map.values.firstOrNull { it.status == ThumbnailStatus.ERROR }
                    if (failed != null) {
                        throw AssertionError("Extraction failed for ${failed.cameraId}: ${failed.errorMessage}")
                    }
                    cameras.all { cam -> map[cam.id]?.status == ThumbnailStatus.READY }
                }
            }

            assertEquals(1, maxConcurrent.get())
            assertEquals(16, completedMap.size)
            assertTrue(diskCache.getCacheSizeBytes() > 0L)

            val firstPath = completedMap.getValue("stress-1").filePath!!
            val decoded = BitmapFactory.decodeFile(firstPath)
            assertTrue(decoded != null && decoded.width <= SingleFrameExtractor.MAX_WIDTH_PX)
            decoded?.recycle()

            // Verify HLS failure path cleans up temp files deterministically
            val badHlsCam = cameras.first().copy(
                id = "bad-hls",
                streamUrl = server.url("/bad.m3u8").toString(),
                snapshotUrl = null,
                protocol = StreamProtocol.HLS
            )
            val failOutcome = realExtractor.extractToWebp(badHlsCam, diskCache.getTargetFile("bad-hls"))
            assertTrue(failOutcome is AppResult.Failure)

            val leftoverTempFiles = tempDir.listFiles().orEmpty()
            assertEquals(0, leftoverTempFiles.size)
        } finally {
            harvester.shutdown()
        }
    }

    private fun createSamplePngBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(24, 96, 180))
        return try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
