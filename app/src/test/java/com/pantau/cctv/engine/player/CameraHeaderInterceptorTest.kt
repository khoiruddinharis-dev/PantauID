package com.pantau.cctv.engine.player

import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.StreamProtocol
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class CameraHeaderInterceptorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun resolverDerivesOriginAndUsesCustomOrDefaultUserAgent() {
        val customCam = sampleCamera(
            referer = "https://pelindung.bandung.go.id:3443/live/view",
            userAgent = "CustomAgent/1.0"
        )
        val resolved = CameraHttpHeadersResolver.resolve(customCam)
        assertEquals("https://pelindung.bandung.go.id:3443/live/view", resolved.referer)
        assertEquals("https://pelindung.bandung.go.id:3443", resolved.origin)
        assertEquals("CustomAgent/1.0", resolved.userAgent)

        val defaultCam = sampleCamera(referer = "https://cctv.jogjakota.go.id/", userAgent = null)
        val defaultResolved = CameraHttpHeadersResolver.resolve(defaultCam)
        assertEquals("https://cctv.jogjakota.go.id", defaultResolved.origin)
        assertEquals(CameraHttpHeaders.DEFAULT_PLAYER_USER_AGENT, defaultResolved.userAgent)
    }

    @Test
    fun dynamicInterceptorInjectsAndClearsHeadersAcrossCameraSwitches() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return if (request.path == "/protected.m3u8") {
                    val ref = request.getHeader("Referer")
                    val orig = request.getHeader("Origin")
                    if (ref == "https://cctv.jogjakota.go.id/" && orig == "https://cctv.jogjakota.go.id") {
                        MockResponse().setResponseCode(200).setBody("#EXTM3U")
                    } else {
                        MockResponse().setResponseCode(403)
                    }
                } else {
                    MockResponse().setResponseCode(200).setBody("#EXTM3U")
                }
            }
        }

        val interceptor = DynamicCameraHeaderInterceptor()
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()

        // Without Referer -> 403
        client.newCall(Request.Builder().url(server.url("/protected.m3u8")).build()).execute().use { res ->
            assertEquals(403, res.code)
        }

        // Switch to Jogja headers -> 200
        interceptor.updateHeaders(
            CameraHttpHeadersResolver.resolve(
                sampleCamera(referer = "https://cctv.jogjakota.go.id/", userAgent = "JogjaTestAgent")
            )
        )
        client.newCall(Request.Builder().url(server.url("/protected.m3u8")).build()).execute().use { res ->
            assertEquals(200, res.code)
        }

        // Switch to Mux (no referer) -> old Referer/Origin headers are cleared cleanly
        interceptor.updateHeaders(
            CameraHttpHeadersResolver.resolve(sampleCamera(referer = null, userAgent = null))
        )
        client.newCall(Request.Builder().url(server.url("/open.m3u8")).build()).execute().use { res ->
            assertEquals(200, res.code)
        }
        val recorded = mutableListOf<RecordedRequest>()
        repeat(3) { recorded.add(server.takeRequest()) }
        val openReq = recorded.last()
        assertNull(openReq.getHeader("Referer"))
        assertNull(openReq.getHeader("Origin"))
        assertEquals(CameraHttpHeaders.DEFAULT_PLAYER_USER_AGENT, openReq.getHeader("User-Agent"))
    }

    private fun sampleCamera(referer: String?, userAgent: String?) = Camera(
        id = "cam-test",
        name = "Simpang Test",
        city = "Yogyakarta",
        province = "DI Yogyakarta",
        streamUrl = "https://example.org/playlist.m3u8",
        snapshotUrl = null,
        protocol = StreamProtocol.HLS,
        latitude = -7.8,
        longitude = 110.36,
        refererHeader = referer,
        userAgentHeader = userAgent,
        isFavorite = false,
        isOnline = true,
        lastCheckedAt = null,
        lastWatchedAt = null,
        nativeResolution = "1280x720",
        isCustom = false
    )
}
