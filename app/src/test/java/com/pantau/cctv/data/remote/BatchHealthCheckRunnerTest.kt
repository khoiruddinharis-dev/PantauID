package com.pantau.cctv.data.remote

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private object QuietHealthLogger : AppLogger {
    override fun info(tag: String, message: String) = Unit
    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}

class BatchHealthCheckRunnerTest {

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
    fun checkInBatchesCapsPerHostConcurrencyAndReportsProgress() = runTest {
        val currentActive = AtomicInteger(0)
        val peakActive = AtomicInteger(0)

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val active = currentActive.incrementAndGet()
                peakActive.updateAndGet { prev -> max(prev, active) }
                Thread.sleep(30)
                currentActive.decrementAndGet()
                return MockResponse().setResponseCode(200)
            }
        }

        val dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        val checker = CameraHealthChecker(OkHttpClient(), dispatcherProvider, QuietHealthLogger)
        val runner = BatchHealthCheckRunner(healthChecker = checker, globalConcurrency = 8, batchSize = 5)

        val cameras = (1..12).map { idx ->
            Camera(
                id = "cam-$idx",
                name = "Kamera $idx",
                city = "Semarang",
                province = "Jawa Tengah",
                streamUrl = server.url("/cam_$idx.m3u8").toString(),
                snapshotUrl = null,
                protocol = StreamProtocol.HLS,
                latitude = -6.97,
                longitude = 110.42,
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

        val progressEvents = mutableListOf<Pair<Int, Int>>()
        val results = runner.checkInBatches(cameras) { _, checked, total ->
            progressEvents.add(checked to total)
        }

        assertEquals(12, results.size)
        assertTrue(results.all { it.isOnline })
        assertTrue("Per-host peak concurrency ${peakActive.get()} exceeded <= 3", peakActive.get() <= 3)
        assertEquals(listOf(5 to 12, 10 to 12, 12 to 12), progressEvents)
    }
}
