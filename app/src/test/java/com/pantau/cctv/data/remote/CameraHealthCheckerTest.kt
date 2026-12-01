package com.pantau.cctv.data.remote

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class HealthTestLogger : AppLogger {
    override fun info(tag: String, message: String) = Unit
    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class CameraHealthCheckerTest {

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
    fun head200ReturnsOnline() = runTest {
        server.enqueue(MockResponse().setResponseCode(200))
        val checker = createChecker(StandardTestDispatcher(testScheduler))
        val result = checker.check(sampleCamera(server.url("/stream.m3u8").toString()))

        assertTrue(result.isOnline)
        assertEquals(200, result.httpCode)
        assertEquals("HEAD", server.takeRequest().method)
    }

    @Test
    fun refererHeaderControls403Vs200Status() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val referer = request.getHeader("Referer")
                return if (referer == "https://cctv.jogjakota.go.id/") {
                    MockResponse().setResponseCode(200)
                } else {
                    MockResponse().setResponseCode(403)
                }
            }
        }
        val checker = createChecker(StandardTestDispatcher(testScheduler))
        val url = server.url("/protected.m3u8").toString()

        val withoutReferer = checker.check(sampleCamera(url, referer = null))
        assertFalse(withoutReferer.isOnline)
        assertEquals(403, withoutReferer.httpCode)

        val withReferer = checker.check(sampleCamera(url, referer = "https://cctv.jogjakota.go.id/"))
        assertTrue(withReferer.isOnline)
        assertEquals(200, withReferer.httpCode)
    }

    @Test
    fun head405FallsBackToRangeGet() = runTest {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(MockResponse().setResponseCode(206).setBody("#EXTM3U"))
        val checker = createChecker(StandardTestDispatcher(testScheduler))

        val result = checker.check(sampleCamera(server.url("/fallback.m3u8").toString()))
        assertTrue(result.isOnline)
        assertEquals(206, result.httpCode)
        assertEquals("HEAD", server.takeRequest().method)
        val second = server.takeRequest()
        assertEquals("GET", second.method)
        assertEquals("bytes=0-511", second.getHeader("Range"))
    }

    @Test
    fun notFoundAndSocketTimeoutReturnOfflineGracefully() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        val shortTimeoutClient = OkHttpClient.Builder()
            .connectTimeout(500, TimeUnit.MILLISECONDS)
            .readTimeout(500, TimeUnit.MILLISECONDS)
            .callTimeout(600, TimeUnit.MILLISECONDS)
            .build()
        val checker = CameraHealthChecker(
            okHttpClient = shortTimeoutClient,
            dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
            logger = HealthTestLogger(),
            clockMs = { 123456L }
        )

        val notFound = checker.check(sampleCamera(server.url("/missing.m3u8").toString()))
        assertFalse(notFound.isOnline)
        assertEquals(404, notFound.httpCode)

        val timedOut = checker.check(sampleCamera(server.url("/timeout.m3u8").toString()))
        assertFalse(timedOut.isOnline)
        assertEquals(123456L, timedOut.checkedAtMs)
    }

    private fun createChecker(testDispatcher: kotlinx.coroutines.test.TestDispatcher): CameraHealthChecker {
        return CameraHealthChecker(
            okHttpClient = OkHttpClient(),
            dispatcherProvider = TestDispatcherProvider(testDispatcher),
            logger = HealthTestLogger(),
            clockMs = { 1000L }
        )
    }

    private fun sampleCamera(url: String, referer: String? = null) = Camera(
        id = "cam-1",
        name = "Test Cam",
        city = "Yogyakarta",
        province = "DI Yogyakarta",
        streamUrl = url,
        snapshotUrl = null,
        protocol = StreamProtocol.HLS,
        latitude = -7.8,
        longitude = 110.36,
        refererHeader = referer,
        userAgentHeader = null,
        isFavorite = false,
        isOnline = false,
        lastCheckedAt = null,
        lastWatchedAt = null,
        nativeResolution = null,
        isCustom = false
    )
}
