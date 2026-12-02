package com.pantau.cctv.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.common.RegionMatcher
import com.pantau.cctv.core.geo.GeoMath
import com.pantau.cctv.domain.model.Camera
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

interface DeviceCoordinateFetcher {
    fun hasLocationPermission(): Boolean
    suspend fun fetchBalancedLocation(): CoordinateFix?
}

class FusedLocationCoordinateFetcher(
    context: Context,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger
) : DeviceCoordinateFetcher {

    private val appContext = context.applicationContext
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(appContext) }

    override fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    @SuppressLint("MissingPermission")
    override suspend fun fetchBalancedLocation(): CoordinateFix? = withContext(dispatcherProvider.io) {
        if (!hasLocationPermission()) return@withContext null
        val cts = CancellationTokenSource()
        return@withContext try {
            val request = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                .setDurationMillis(LOCATION_TIMEOUT_MS)
                .build()
            val location = withTimeoutOrNull(LOCATION_TIMEOUT_MS + 1_000L) {
                fusedClient.getCurrentLocation(request, cts.token).await()
                    ?: fusedClient.lastLocation.await()
            } ?: requestSingleBalancedUpdate()

            location?.let { CoordinateFix(it.latitude, it.longitude) }
        } catch (se: SecurityException) {
            logger.warn(TAG, "Location permission missing during balanced fetch", se)
            null
        } catch (e: Exception) {
            logger.warn(TAG, "Balanced location unavailable, will use manual city fallback", e)
            null
        } finally {
            cts.cancel()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleBalancedUpdate(): android.location.Location? {
        return withTimeoutOrNull(3_000L) {
            suspendCancellableCoroutine { continuation ->
                val req = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 1_000L)
                    .setMaxUpdates(1)
                    .build()
                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        fusedClient.removeLocationUpdates(this)
                        if (continuation.isActive) {
                            continuation.resume(result.lastLocation)
                        }
                    }
                }
                continuation.invokeOnCancellation {
                    fusedClient.removeLocationUpdates(callback)
                }
                try {
                    fusedClient.requestLocationUpdates(req, callback, Looper.getMainLooper())
                } catch (e: Exception) {
                    fusedClient.removeLocationUpdates(callback)
                    logger.warn(TAG, "Single location update request failed", e)
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        }
    }

    companion object {
        private const val TAG = "FusedLocationFetcher"
        private const val LOCATION_TIMEOUT_MS = 5_000L
    }
}

/**
 * Pure Kotlin helpers resolving nearest region & sorting cameras by Haversine distance.
 */
object NearbyRegionResolver {

    fun findNearestCity(
        userLat: Double,
        userLon: Double,
        cameras: List<Camera>
    ): String? {
        val valid = cameras.filter { isValidLatLon(it.latitude, it.longitude) }
        return valid.minByOrNull { cam ->
            GeoMath.haversineMeters(userLat, userLon, cam.latitude, cam.longitude)
        }?.city
    }

    fun resolveReferenceCoordinate(
        state: ActiveRegionState,
        cameras: List<Camera>
    ): CoordinateFix? {
        if (state.userLat != null && state.userLon != null) {
            return CoordinateFix(state.userLat, state.userLon)
        }
        val cityCams = cameras.filter {
            RegionMatcher.matchesRegion(it, state.selectedCity) &&
                isValidLatLon(it.latitude, it.longitude)
        }
        if (cityCams.isEmpty()) return null
        val avgLat = cityCams.map { it.latitude }.average()
        val avgLon = cityCams.map { it.longitude }.average()
        return CoordinateFix(avgLat, avgLon)
    }

    fun computeDistancesMeters(
        reference: CoordinateFix?,
        cameras: List<Camera>
    ): Map<String, Double> {
        if (reference == null) return emptyMap()
        return cameras.mapNotNull { cam ->
            if (!isValidLatLon(cam.latitude, cam.longitude)) {
                null
            } else {
                cam.id to GeoMath.haversineMeters(
                    reference.latitude,
                    reference.longitude,
                    cam.latitude,
                    cam.longitude
                )
            }
        }.toMap()
    }

    private fun isValidLatLon(lat: Double, lon: Double): Boolean {
        return !lat.isNaN() && !lon.isNaN() && !(lat == 0.0 && lon == 0.0)
    }
}

/**
 * Coordinates power-efficient location region resolution with persistent manual DataStore fallback.
 */
class LocationRegionProvider(
    private val coordinateFetcher: DeviceCoordinateFetcher,
    private val manualCityPreferences: ManualCityPreferences,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger
) {
    private val _state = MutableStateFlow(ActiveRegionState())
    val state: StateFlow<ActiveRegionState> = _state.asStateFlow()

    fun hasLocationPermission(): Boolean = coordinateFetcher.hasLocationPermission()

    suspend fun loadSavedFallbackCity(): String? = withContext(dispatcherProvider.io) {
        manualCityPreferences.manualCityFlow.first()
    }

    suspend fun activateNearby(cameras: List<Camera>): ActiveRegionState =
        withContext(dispatcherProvider.io) {
            val hasPermission = coordinateFetcher.hasLocationPermission()
            val fix = if (hasPermission) coordinateFetcher.fetchBalancedLocation() else null
            val savedManual = manualCityPreferences.manualCityFlow.first()

            val nextState = if (fix != null) {
                val nearestCity = NearbyRegionResolver.findNearestCity(fix.latitude, fix.longitude, cameras)
                    ?: savedManual
                    ?: cameras.firstOrNull()?.city
                logger.info(TAG, "Resolved GPS balanced region: $nearestCity (${fix.latitude}, ${fix.longitude})")
                ActiveRegionState(
                    selectedCity = nearestCity,
                    userLat = fix.latitude,
                    userLon = fix.longitude,
                    sourceMode = LocationSourceMode.GPS_BALANCED,
                    hasLocationPermission = true,
                    isNearbyFilterActive = nearestCity != null,
                    manualFallbackCity = savedManual,
                    statusNote = nearestCity?.let { "Lokasi aktif terdeteksi di $it" }
                )
            } else {
                val fallbackCity = savedManual ?: cameras.firstOrNull()?.city
                ActiveRegionState(
                    selectedCity = fallbackCity,
                    userLat = null,
                    userLon = null,
                    sourceMode = LocationSourceMode.MANUAL_FALLBACK,
                    hasLocationPermission = hasPermission,
                    isNearbyFilterActive = fallbackCity != null,
                    manualFallbackCity = fallbackCity,
                    statusNote = fallbackCity?.let { "Mode fallback kota manual: $it" }
                )
            }

            _state.value = nextState
            nextState
        }

    suspend fun selectManualFallbackCity(city: String): ActiveRegionState =
        withContext(dispatcherProvider.io) {
            val cleanCity = city.trim()
            manualCityPreferences.saveManualCity(cleanCity)
            val next = ActiveRegionState(
                selectedCity = cleanCity,
                userLat = null,
                userLon = null,
                sourceMode = LocationSourceMode.MANUAL_FALLBACK,
                hasLocationPermission = coordinateFetcher.hasLocationPermission(),
                isNearbyFilterActive = cleanCity.isNotEmpty(),
                manualFallbackCity = cleanCity,
                statusNote = "Kota sekitar ditetapkan ke $cleanCity"
            )
            _state.value = next
            next
        }

    fun deactivateNearby() {
        _state.update {
            it.copy(
                isNearbyFilterActive = false,
                statusNote = null
            )
        }
    }

    companion object {
        private const val TAG = "LocationRegionProvider"
    }
}
