package com.pantau.cctv.feature.maproute

import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pantau.cctv.core.geo.CorridorMatchedCamera
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.feature.maproute.MapLibreOverlayRenderer.collectLayerHits
import com.pantau.cctv.feature.maproute.MapLibreOverlayRenderer.renderCameraLayers
import com.pantau.cctv.feature.maproute.MapLibreOverlayRenderer.renderCorridorLayer
import com.pantau.cctv.feature.maproute.MapLibreOverlayRenderer.renderRouteAndCamera
import com.pantau.cctv.feature.maproute.MapLibreOverlayRenderer.setupVectorLayers
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.CORRIDOR_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.OSM_RASTER_STYLE_JSON
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.STREET_CAMERAS_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.TOLL_CAMERAS_LAYER_ID
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * Pure UI AndroidView wrapper rendering OpenStreetMap tiles, zoom-scaled Toll/Street layers,
 * contrast selected-pin ring, corridor numbered pins, and proportional ±18dp hit detection.
 */
@Composable
internal fun MapLibreRouteCanvas(
    allCameras: List<Camera>,
    cameraCatalogLookup: Map<String, Camera>,
    activeRoute: RoutePathResult?,
    corridorCameras: List<CorridorMatchedCamera>,
    selectedPreviewCamera: Camera?,
    focusTarget: GeoPoint,
    focusZoom: Double,
    focusSequence: Int,
    onMapCameraTap: (MapCameraTapResolution?) -> Unit,
    onMapLongClick: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapHolder = remember { MapStateHolder() }
    val currentLookup by rememberUpdatedState(cameraCatalogLookup)
    val currentCameras by rememberUpdatedState(allCameras)
    val currentActiveRoute by rememberUpdatedState(activeRoute)
    val currentCorridor by rememberUpdatedState(corridorCameras)
    val currentSelectedPreview by rememberUpdatedState(selectedPreviewCamera)
    val currentFocusTarget by rememberUpdatedState(focusTarget)
    val currentFocusZoom by rememberUpdatedState(focusZoom)
    val currentFocusSequence by rememberUpdatedState(focusSequence)
    val currentOnTap by rememberUpdatedState(onMapCameraTap)
    val currentOnLongClick by rememberUpdatedState(onMapLongClick)
    val currentHasPreview by rememberUpdatedState(selectedPreviewCamera != null)
    val density = context.resources.displayMetrics.density

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true)
        MapView(context, options).apply {
            onCreate(null)
            getMapAsync { map ->
                mapHolder.map = map
                map.setStyle(Style.Builder().fromJson(OSM_RASTER_STYLE_JSON)) { style ->
                    setupVectorLayers(style)
                    mapHolder.styleReady = true
                    val cams = currentCameras
                    val route = currentActiveRoute
                    val cor = currentCorridor
                    val sel = currentSelectedPreview
                    val target = currentFocusTarget
                    val zoom = currentFocusZoom
                    val seq = currentFocusSequence
                    renderCameraLayers(style, cams, sel)
                    renderCorridorLayer(style, cor)
                    renderRouteAndCamera(map, style, route, cor, target, zoom, moveViewport = true)
                    mapHolder.markAll(cams, route, cor, sel?.id, seq)
                }
                mapHolder.clickListener = MapLibreMap.OnMapClickListener { latLng ->
                    val tapPt = map.projection.toScreenLocation(latLng)
                    val bounds = MapCameraSelectionResolver.computeTouchRectBounds(tapPt.x, tapPt.y, density)
                    val touchRect = RectF(bounds.left, bounds.top, bounds.right, bounds.bottom)
                    val lookup = currentLookup
                    val hits = ArrayList<MapRenderedCameraHit>()
                    collectLayerHits(map, touchRect, CORRIDOR_LAYER_ID, MapPinLayerPriority.CORRIDOR, lookup, hits)
                    collectLayerHits(map, touchRect, TOLL_CAMERAS_LAYER_ID, MapPinLayerPriority.TOLL, lookup, hits)
                    collectLayerHits(map, touchRect, STREET_CAMERAS_LAYER_ID, MapPinLayerPriority.STREET, lookup, hits)
                    val resolved = MapCameraSelectionResolver.resolveSelection(hits, tapPt.x, tapPt.y, density)
                    if (resolved != null) {
                        currentOnTap(resolved)
                        true
                    } else {
                        val clusterTarget = MapLibreClusterHelper.resolveClusterTapLatLng(map, touchRect)
                        if (clusterTarget != null) {
                            val nextZoom = MapLibreClusterHelper.computeClusterTapTargetZoom(map.cameraPosition.zoom)
                            map.animateCamera(CameraUpdateFactory.newLatLngZoom(clusterTarget, nextZoom), 300)
                            true
                        } else {
                            currentOnTap(null)
                            currentHasPreview
                        }
                    }
                }.also { map.addOnMapClickListener(it) }
                mapHolder.longClickListener = MapLibreMap.OnMapLongClickListener { latLng ->
                    currentOnLongClick(GeoPoint(latLng.latitude, latLng.longitude))
                    true
                }.also { map.addOnMapLongClickListener(it) }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapHolder.clickListener?.let { mapHolder.map?.removeOnMapClickListener(it) }
            mapHolder.longClickListener?.let { mapHolder.map?.removeOnMapLongClickListener(it) }
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
            mapHolder.clear()
        }
    }

    AndroidView(
        factory = { mapView },
        update = {
            val map = mapHolder.map ?: return@AndroidView
            val style = map.style ?: return@AndroidView
            if (!mapHolder.styleReady || !style.isFullyLoaded) return@AndroidView
            if (mapHolder.camerasChanged(allCameras, selectedPreviewCamera?.id)) {
                renderCameraLayers(style, allCameras, selectedPreviewCamera)
            }
            if (mapHolder.corridorChanged(corridorCameras)) {
                renderCorridorLayer(style, corridorCameras)
            }
            if (mapHolder.viewportChanged(activeRoute, focusSequence)) {
                renderRouteAndCamera(map, style, activeRoute, corridorCameras, focusTarget, focusZoom, moveViewport = true)
            }
            mapHolder.markAll(allCameras, activeRoute, corridorCameras, selectedPreviewCamera?.id, focusSequence)
        },
        modifier = modifier.testTag("maplibre_route_view")
    )
}

private class MapStateHolder {
    var map: MapLibreMap? = null
    var styleReady: Boolean = false
    var clickListener: MapLibreMap.OnMapClickListener? = null
    var longClickListener: MapLibreMap.OnMapLongClickListener? = null
    private var lastCameras: List<Camera>? = null
    private var lastRoute: RoutePathResult? = null
    private var lastCorridor: List<CorridorMatchedCamera>? = null
    private var lastSelectedId: String? = null
    private var lastFocusSeq: Int = -1

    fun camerasChanged(cameras: List<Camera>, selectedId: String?): Boolean =
        lastCameras !== cameras || lastSelectedId != selectedId

    fun corridorChanged(corridor: List<CorridorMatchedCamera>): Boolean = lastCorridor !== corridor

    fun viewportChanged(route: RoutePathResult?, focusSeq: Int): Boolean =
        lastRoute !== route || (route == null && lastFocusSeq != focusSeq)

    fun markAll(cameras: List<Camera>, route: RoutePathResult?, corridor: List<CorridorMatchedCamera>, selectedId: String?, focusSeq: Int) {
        lastCameras = cameras
        lastRoute = route
        lastCorridor = corridor
        lastSelectedId = selectedId
        lastFocusSeq = focusSeq
    }

    fun clear() {
        map = null
        styleReady = false
        clickListener = null
        longClickListener = null
        lastCameras = null
        lastRoute = null
        lastCorridor = null
        lastSelectedId = null
        lastFocusSeq = -1
    }
}
