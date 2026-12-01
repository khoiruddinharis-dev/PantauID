package com.pantau.cctv.feature.maproute

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.data.local.dao.SavedRouteDao
import com.pantau.cctv.data.local.entity.SavedRouteEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RoutingRepositoryTest {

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
    fun searchPlacesParsesNominatimResponseAndSendsValidOsmUserAgent() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      {"display_name": "Jalan Malioboro, Yogyakarta", "lat": "-7.7926", "lon": "110.3658"},
                      {"display_name": "Titik Nol Kilometer Yogyakarta", "lat": -7.8011, "lon": 110.3647}
                    ]
                    """.trimIndent()
                )
        )
        val repo = createRepository(StandardTestDispatcher(testScheduler))
        val res = repo.searchPlaces("Malioboro")

        assertTrue(res is AppResult.Success)
        val places = (res as AppResult.Success).value
        assertEquals(2, places.size)
        assertEquals("Jalan Malioboro, Yogyakarta", places[0].displayName)
        assertEquals(-7.7926, places[0].latitude, 0.0001)

        val req = server.takeRequest()
        assertEquals(OsmRoutingRepository.APP_USER_AGENT, req.getHeader("User-Agent"))
        assertTrue(req.path?.contains("countrycodes=id") == true)
    }

    @Test
    fun fetchDrivingRouteParsesOsrmGeoJsonCoordinatesDistanceAndDuration() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "code": "Ok",
                      "routes": [
                        {
                          "distance": 1245.5,
                          "duration": 195.2,
                          "geometry": {
                            "type": "LineString",
                            "coordinates": [
                              [110.362061, -7.801283],
                              [110.364752, -7.801076],
                              [110.373073, -7.801544]
                            ]
                          }
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )
        val repo = createRepository(StandardTestDispatcher(testScheduler))
        val res = repo.fetchDrivingRoute(
            origin = GeoPoint(-7.801283, 110.362061),
            destination = GeoPoint(-7.801544, 110.373073),
            originLabel = "PKU",
            destinationLabel = "Permata"
        )

        assertTrue(res is AppResult.Success)
        val route = (res as AppResult.Success).value
        assertEquals(3, route.points.size)
        assertEquals(-7.801283, route.points[0].latitude, 0.00001)
        assertEquals(110.362061, route.points[0].longitude, 0.00001)
        assertEquals(1245.5, route.totalDistanceMeters, 0.1)
        assertEquals(195.2, route.durationSeconds, 0.1)
    }

    @Test
    fun handlesNoRouteHttp429AndMalformedJsonGracefully() = runTest {
        val repo = createRepository(StandardTestDispatcher(testScheduler))

        server.enqueue(MockResponse().setResponseCode(429).setBody("Too Many Requests"))
        val rateLimited = repo.searchPlaces("Bandung")
        assertTrue(rateLimited is AppResult.Failure)
        assertTrue((rateLimited as AppResult.Failure).error.message.contains("429"))

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"code": "NoRoute", "routes": []}"""))
        val noRoute = repo.fetchDrivingRoute(GeoPoint(-7.8, 110.3), GeoPoint(-7.9, 110.4), "A", "B")
        assertTrue(noRoute is AppResult.Failure)

        server.enqueue(MockResponse().setResponseCode(200).setBody("{corrupt_json"))
        val parseFail = repo.searchPlaces("Jakarta")
        assertTrue(parseFail is AppResult.Failure)
    }

    @Test
    fun saveAndDeleteRoutePersistsThroughSavedRouteDao() = runTest {
        val dao = FakeSavedRouteDao()
        val repo = createRepository(StandardTestDispatcher(testScheduler), dao)

        val saveRes = repo.saveRoute(
            title = "PKU → Permata",
            origin = GeoPoint(-7.801283, 110.362061),
            destination = GeoPoint(-7.801544, 110.373073),
            corridorRadiusMeters = 200
        )
        assertTrue(saveRes is AppResult.Success)
        val saved = (saveRes as AppResult.Success).value
        assertEquals(listOf(saved), repo.observeSavedRoutes().first())

        val delRes = repo.deleteSavedRoute(saved.id)
        assertTrue(delRes is AppResult.Success)
        assertTrue(repo.observeSavedRoutes().first().isEmpty())
    }

    private fun createRepository(
        dispatcher: kotlinx.coroutines.test.TestDispatcher,
        dao: SavedRouteDao = FakeSavedRouteDao()
    ): OsmRoutingRepository {
        val logger = object : AppLogger {
            override fun info(tag: String, message: String) = Unit
            override fun warn(tag: String, message: String, throwable: Throwable?) = Unit
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        }
        val baseUrl = server.url("/").toString()
        return OsmRoutingRepository(
            okHttpClient = OkHttpClient(),
            savedRouteDao = dao,
            dispatcherProvider = TestDispatcherProvider(dispatcher),
            logger = logger,
            nominatimBaseUrl = baseUrl,
            osrmBaseUrl = baseUrl,
            clockMs = { 1_700_000_000_000L },
            idGenerator = { "route-1" }
        )
    }

    private class FakeSavedRouteDao : SavedRouteDao {
        private val items = MutableStateFlow<Map<String, SavedRouteEntity>>(emptyMap())

        override fun observeAll(): Flow<List<SavedRouteEntity>> =
            items.map { it.values.sortedByDescending { r -> r.createdAt } }

        override suspend fun upsert(route: SavedRouteEntity) {
            items.value = items.value.toMutableMap().apply { put(route.id, route) }
        }

        override suspend fun deleteById(id: String) {
            items.value = items.value.toMutableMap().apply { remove(id) }
        }
    }
}
