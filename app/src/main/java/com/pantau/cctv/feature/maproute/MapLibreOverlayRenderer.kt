package com.pantau.cctv.feature.maproute

import android.graphics.RectF
import com.pantau.cctv.core.geo.CorridorMatchedCamera
import com.pantau.cctv.core.geo.GeoPoint
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.CORRIDOR_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.CORRIDOR_SOURCE_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.ROUTE_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.ROUTE_SOURCE_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.SELECTED_CAMERA_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.SELECTED_CAMERA_SOURCE_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.STREET_CAMERAS_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.STREET_CAMERAS_SOURCE_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.TOLL_CAMERAS_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.TOLL_CAMERAS_SOURCE_ID
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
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

internal object MapLibreOverlayRenderer {

    fun collectLayerHits(
        map: MapLibreMap,
        touchRect: RectF,
        layerId: String,
        priority: MapPinLayerPriority,
        lookup: Map<String, Camera>,
        out: MutableList<MapRenderedCameraHit>
    ) {
        map.queryRenderedFeatures(touchRect, layerId).forEach { feature ->
            val camId = feature.getStringProperty("cameraId") ?: return@forEach
            val cam = lookup[camId] ?: return@forEach
            val screenPt = map.projection.toScreenLocation(LatLng(cam.latitude, cam.longitude))
            out.add(MapRenderedCameraHit(cam, priority, screenPt.x, screenPt.y))
        }
    }

    fun setupVectorLayers(style: Style) {
        val radiusExpr = MapLibreStyleHelper.zoomScaledCircleRadiusExpression()
        val strokeExpr = MapLibreStyleHelper.zoomScaledStrokeWidthExpression()
        val clusterOpts = MapLibreClusterHelper.createClusterGeoJsonOptions()
        val unclusteredFilter = MapLibreClusterHelper.unclusteredPointFilter()

        style.addSource(GeoJsonSource(STREET_CAMERAS_SOURCE_ID, clusterOpts))
        style.addLayer(
            CircleLayer(STREET_CAMERAS_LAYER_ID, STREET_CAMERAS_SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(radiusExpr),
                PropertyFactory.circleColor("#4F6D8A"),
                PropertyFactory.circleStrokeWidth(strokeExpr),
                PropertyFactory.circleStrokeColor("#FFFFFF")
            ).withFilter(unclusteredFilter)
        )

        style.addSource(GeoJsonSource(TOLL_CAMERAS_SOURCE_ID, clusterOpts))
        style.addLayer(
            CircleLayer(TOLL_CAMERAS_LAYER_ID, TOLL_CAMERAS_SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(radiusExpr),
                PropertyFactory.circleColor("#EA580C"),
                PropertyFactory.circleStrokeWidth(strokeExpr),
                PropertyFactory.circleStrokeColor("#FFFFFF")
            ).withFilter(unclusteredFilter)
        )

        MapLibreClusterHelper.setupClusterLayers(style)

        style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
        style.addLayer(
            LineLayer(ROUTE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor("#0891B2"),
                PropertyFactory.lineWidth(5.5f),
                PropertyFactory.lineOpacity(0.94f)
            )
        )

        style.addSource(GeoJsonSource(SELECTED_CAMERA_SOURCE_ID))
        style.addLayer(
            CircleLayer(SELECTED_CAMERA_LAYER_ID, SELECTED_CAMERA_SOURCE_ID).withProperties(
                PropertyFactory.circleRadius(MapLibreStyleHelper.zoomScaledHighlightRadiusExpression()),
                PropertyFactory.circleColor("rgba(34, 211, 238, 0.28)"),
                PropertyFactory.circleStrokeWidth(3.2f),
                PropertyFactory.circleStrokeColor("#06B6D4")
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

    fun renderCameraLayers(style: Style, allCameras: List<Camera>, selectedCamera: Camera?) {
        val streetFeatures = ArrayList<Feature>()
        val tollFeatures = ArrayList<Feature>()
        allCameras.forEach { cam ->
            val feat = Feature.fromGeometry(Point.fromLngLat(cam.longitude, cam.latitude)).apply {
                addStringProperty("cameraId", cam.id)
            }
            if (cam.category == CameraCategory.TOLL) tollFeatures.add(feat) else streetFeatures.add(feat)
        }
        style.getSourceAs<GeoJsonSource>(STREET_CAMERAS_SOURCE_ID)?.setGeoJson(FeatureCollection.fromFeatures(streetFeatures))
        style.getSourceAs<GeoJsonSource>(TOLL_CAMERAS_SOURCE_ID)?.setGeoJson(FeatureCollection.fromFeatures(tollFeatures))

        val selectedFeatures = if (selectedCamera != null) {
            listOf(Feature.fromGeometry(Point.fromLngLat(selectedCamera.longitude, selectedCamera.latitude)))
        } else emptyList()
        style.getSourceAs<GeoJsonSource>(SELECTED_CAMERA_SOURCE_ID)?.setGeoJson(FeatureCollection.fromFeatures(selectedFeatures))
    }

    fun renderCorridorLayer(style: Style, corridorCameras: List<CorridorMatchedCamera>) {
        val corridorFeatures = corridorCameras.map { matched ->
            val iconId = "corridor-pin-${matched.orderIndex}"
            if (style.getImage(iconId) == null) style.addImage(iconId, MapLibreStyleHelper.createNumberedPinBitmap(matched.orderIndex))
            Feature.fromGeometry(Point.fromLngLat(matched.camera.longitude, matched.camera.latitude)).apply {
                addStringProperty("icon", iconId)
                addStringProperty("cameraId", matched.camera.id)
            }
        }
        style.getSourceAs<GeoJsonSource>(CORRIDOR_SOURCE_ID)?.setGeoJson(FeatureCollection.fromFeatures(corridorFeatures))
    }

    fun renderRouteAndCamera(
        map: MapLibreMap,
        style: Style,
        activeRoute: RoutePathResult?,
        corridorCameras: List<CorridorMatchedCamera>,
        focusTarget: GeoPoint,
        focusZoom: Double,
        moveViewport: Boolean
    ) {
        val routePoints = activeRoute?.points.orEmpty()
        if (routePoints.size >= 2) {
            val lineCoords = routePoints.map { Point.fromLngLat(it.longitude, it.latitude) }
            style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)?.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(lineCoords)))
            if (moveViewport) {
                val boundsBuilder = LatLngBounds.Builder()
                routePoints.forEach { boundsBuilder.include(LatLng(it.latitude, it.longitude)) }
                corridorCameras.forEach { boundsBuilder.include(LatLng(it.camera.latitude, it.camera.longitude)) }
                val distinctCoords = (routePoints.map { it.latitude to it.longitude } +
                    corridorCameras.map { it.camera.latitude to it.camera.longitude }).toSet()
                if (distinctCoords.size >= 2) map.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 96))
            }
        } else {
            style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            if (moveViewport) {
                map.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder().target(LatLng(focusTarget.latitude, focusTarget.longitude)).zoom(focusZoom).build()
                    )
                )
            }
        }
    }
}
