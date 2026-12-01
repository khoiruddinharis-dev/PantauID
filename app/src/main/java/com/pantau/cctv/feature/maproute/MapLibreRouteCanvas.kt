package com.pantau.cctv.feature.maproute

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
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
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * Pure UI AndroidView wrapper rendering OpenStreetMap raster tiles + vector route polyline
 * + numbered corridor pins via MapLibre without API tokens and with deterministic Lifecycle release.
 */
@Composable
internal fun MapLibreRouteCanvas(
    allCameras: List<Camera>,
    activeRoute: RoutePathResult?,
    corridorCameras: List<CorridorMatchedCamera>,
    originPoint: GeoPoint,
    onCorridorMarkerClick: (String) -> Unit,
    onMapLongClick: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapHolder = remember { MapStateHolder() }

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
        MapView(context, options).apply {
            onCreate(null)
            getMapAsync { map ->
                mapHolder.map = map
                map.setStyle(Style.Builder().fromJson(OSM_RASTER_STYLE_JSON)) { style ->
                    setupVectorLayers(style)
                    mapHolder.styleReady = true
                    renderOverlayData(map, style, allCameras, activeRoute, corridorCameras, originPoint)
                }
                map.addOnMapClickListener { latLng ->
                    val screenPt = map.projection.toScreenLocation(latLng)
                    val hits = map.queryRenderedFeatures(screenPt, CORRIDOR_LAYER_ID)
                    val cameraId = hits.firstOrNull()?.getStringProperty("cameraId")
                    if (!cameraId.isNullOrBlank()) {
                        onCorridorMarkerClick(cameraId)
                        true
                    } else {
                        false
                    }
                }
                map.addOnMapLongClickListener { latLng ->
                    onMapLongClick(GeoPoint(latLng.latitude, latLng.longitude))
                    true
                }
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
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
            mapHolder.clear()
        }
    }

    AndroidView(
        factory = { mapView },
        update = {
            val map = mapHolder.map
            val style = map?.style
            if (map != null && mapHolder.styleReady && style != null && style.isFullyLoaded) {
                renderOverlayData(map, style, allCameras, activeRoute, corridorCameras, originPoint)
            }
        },
        modifier = modifier.testTag("maplibre_route_view")
    )
}

private class MapStateHolder {
    var map: MapLibreMap? = null
    var styleReady: Boolean = false
    fun clear() {
        map = null
        styleReady = false
    }
}

private fun setupVectorLayers(style: Style) {
    style.addSource(GeoJsonSource(CAMERAS_SOURCE_ID))
    style.addLayer(
        CircleLayer(CAMERAS_LAYER_ID, CAMERAS_SOURCE_ID).withProperties(
            PropertyFactory.circleRadius(5.5f),
            PropertyFactory.circleColor("#64748B"),
            PropertyFactory.circleStrokeWidth(1.5f),
            PropertyFactory.circleStrokeColor("#FFFFFF")
        )
    )

    style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
    style.addLayer(
        LineLayer(ROUTE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
            PropertyFactory.lineColor("#2563EB"),
            PropertyFactory.lineWidth(5.5f),
            PropertyFactory.lineOpacity(0.92f)
        )
    )

    style.addSource(GeoJsonSource(CORRIDOR_SOURCE_ID))
    style.addLayer(
        SymbolLayer(CORRIDOR_LAYER_ID, CORRIDOR_SOURCE_ID).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true)
        )
    )
}

private fun renderOverlayData(
    map: MapLibreMap,
    style: Style,
    allCameras: List<Camera>,
    activeRoute: RoutePathResult?,
    corridorCameras: List<CorridorMatchedCamera>,
    originPoint: GeoPoint
) {
    val camFeatures = allCameras.map { cam ->
        Feature.fromGeometry(Point.fromLngLat(cam.longitude, cam.latitude))
    }
    style.getSourceAs<GeoJsonSource>(CAMERAS_SOURCE_ID)
        ?.setGeoJson(FeatureCollection.fromFeatures(camFeatures))

    val routePoints = activeRoute?.points.orEmpty()
    if (routePoints.size >= 2) {
        val lineCoords = routePoints.map { Point.fromLngLat(it.longitude, it.latitude) }
        val lineFeature = Feature.fromGeometry(LineString.fromLngLats(lineCoords))
        style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)?.setGeoJson(lineFeature)

        val boundsBuilder = LatLngBounds.Builder()
        routePoints.forEach { boundsBuilder.include(LatLng(it.latitude, it.longitude)) }
        corridorCameras.forEach { boundsBuilder.include(LatLng(it.camera.latitude, it.camera.longitude)) }
        val distinctCoords = (routePoints.map { it.latitude to it.longitude } +
            corridorCameras.map { it.camera.latitude to it.camera.longitude }).toSet()
        if (distinctCoords.size >= 2) {
            map.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 96))
        }
    } else {
        style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)
            ?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        map.moveCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(originPoint.latitude, originPoint.longitude))
                    .zoom(13.2)
                    .build()
            )
        )
    }

    val corridorFeatures = corridorCameras.map { matched ->
        val iconId = "corridor-pin-${matched.orderIndex}"
        if (style.getImage(iconId) == null) {
            style.addImage(iconId, createNumberedPinBitmap(matched.orderIndex))
        }
        Feature.fromGeometry(Point.fromLngLat(matched.camera.longitude, matched.camera.latitude)).apply {
            addStringProperty("icon", iconId)
            addStringProperty("cameraId", matched.camera.id)
        }
    }
    style.getSourceAs<GeoJsonSource>(CORRIDOR_SOURCE_ID)
        ?.setGeoJson(FeatureCollection.fromFeatures(corridorFeatures))
}

private fun createNumberedPinBitmap(orderIndex: Int): Bitmap {
    val size = 76
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(22, 163, 74)
        style = Paint.Style.FILL
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 30f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawCircle(cx, cy, 34f, strokePaint)
    canvas.drawCircle(cx, cy, 29f, fillPaint)
    val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(orderIndex.toString(), cx, baseline, textPaint)
    return bmp
}

private const val CAMERAS_SOURCE_ID = "pantau-all-cameras-src"
private const val CAMERAS_LAYER_ID = "pantau-all-cameras-layer"
private const val ROUTE_SOURCE_ID = "pantau-route-src"
private const val ROUTE_LAYER_ID = "pantau-route-layer"
private const val CORRIDOR_SOURCE_ID = "pantau-corridor-src"
private const val CORRIDOR_LAYER_ID = "pantau-corridor-layer"

private const val OSM_RASTER_STYLE_JSON = """
{
  "version": 8,
  "sources": {
    "osm-raster": {
      "type": "raster",
      "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
      "tileSize": 256,
      "maxzoom": 19,
      "attribution": "© OpenStreetMap contributors"
    }
  },
  "layers": [
    {
      "id": "osm-layer",
      "type": "raster",
      "source": "osm-raster"
    }
  ]
}
"""
