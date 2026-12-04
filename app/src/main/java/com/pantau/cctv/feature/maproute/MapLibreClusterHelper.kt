package com.pantau.cctv.feature.maproute

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.STREET_CAMERAS_SOURCE_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.STREET_CLUSTER_COUNT_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.STREET_CLUSTER_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.TOLL_CAMERAS_SOURCE_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.TOLL_CLUSTER_COUNT_LAYER_ID
import com.pantau.cctv.feature.maproute.MapLibreStyleHelper.TOLL_CLUSTER_LAYER_ID
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.geojson.Point

/**
 * Pure-logic and MapLibre helper for GeoJSON pin clustering (STREET & TOLL layers)
 * without requiring remote glyph PBFs (uses crisp bitmap count badges).
 */
internal object MapLibreClusterHelper {

    const val CLUSTER_MAX_ZOOM = 13
    const val CLUSTER_RADIUS_PX = 48
    const val MAX_CLUSTER_TAP_ZOOM = 15.0
    const val CLUSTER_TAP_ZOOM_STEP = 2.0

    private val CLUSTER_BUCKET_THRESHOLDS = intArrayOf(2, 10, 25, 50, 100, 250, 500)

    fun createClusterGeoJsonOptions(): GeoJsonOptions = GeoJsonOptions()
        .withCluster(true)
        .withClusterMaxZoom(CLUSTER_MAX_ZOOM)
        .withClusterRadius(CLUSTER_RADIUS_PX)

    fun unclusteredPointFilter(): Expression = Expression.not(Expression.has("point_count"))

    fun formatClusterCount(count: Int): String = when {
        count >= 1000 -> String.format(java.util.Locale.US, "%.1fk", count / 1000.0)
        else -> count.toString()
    }

    fun computeClusterTapTargetZoom(currentZoom: Double): Double =
        (currentZoom + CLUSTER_TAP_ZOOM_STEP).coerceAtMost(MAX_CLUSTER_TAP_ZOOM)

    fun setupClusterLayers(style: Style) {
        registerClusterBadges(style, prefix = "street")
        registerClusterBadges(style, prefix = "toll")

        addClusterPair(
            style = style,
            sourceId = STREET_CAMERAS_SOURCE_ID,
            circleLayerId = STREET_CLUSTER_LAYER_ID,
            countLayerId = STREET_CLUSTER_COUNT_LAYER_ID,
            fillHex = "#0891B2",
            badgePrefix = "street"
        )
        addClusterPair(
            style = style,
            sourceId = TOLL_CAMERAS_SOURCE_ID,
            circleLayerId = TOLL_CLUSTER_LAYER_ID,
            countLayerId = TOLL_CLUSTER_COUNT_LAYER_ID,
            fillHex = "#EA580C",
            badgePrefix = "toll"
        )
    }

    private fun addClusterPair(
        style: Style,
        sourceId: String,
        circleLayerId: String,
        countLayerId: String,
        fillHex: String,
        badgePrefix: String
    ) {
        val radiusExpr = Expression.step(
            Expression.get("point_count"),
            Expression.literal(15f),
            Expression.stop(10, 18f),
            Expression.stop(50, 21f),
            Expression.stop(100, 24f),
            Expression.stop(500, 28f)
        )

        style.addLayer(
            CircleLayer(circleLayerId, sourceId).withProperties(
                PropertyFactory.circleColor(fillHex),
                PropertyFactory.circleRadius(radiusExpr),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(2.5f)
            ).withFilter(Expression.has("point_count"))
        )

        val badgeExpr = Expression.step(
            Expression.get("point_count"),
            Expression.literal(badgeId(badgePrefix, 2)),
            Expression.stop(10, badgeId(badgePrefix, 10)),
            Expression.stop(25, badgeId(badgePrefix, 25)),
            Expression.stop(50, badgeId(badgePrefix, 50)),
            Expression.stop(100, badgeId(badgePrefix, 100)),
            Expression.stop(250, badgeId(badgePrefix, 250)),
            Expression.stop(500, badgeId(badgePrefix, 500))
        )

        style.addLayer(
            SymbolLayer(countLayerId, sourceId).withProperties(
                PropertyFactory.iconImage(badgeExpr),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true)
            ).withFilter(Expression.has("point_count"))
        )
    }

    fun resolveClusterTapLatLng(
        map: MapLibreMap,
        touchRect: RectF
    ): LatLng? {
        val clusterLayers = arrayOf(TOLL_CLUSTER_LAYER_ID, STREET_CLUSTER_LAYER_ID)
        val features = map.queryRenderedFeatures(touchRect, *clusterLayers)
        val firstCluster = features.firstOrNull() ?: return null
        val point = firstCluster.geometry() as? Point ?: return null
        return LatLng(point.latitude(), point.longitude())
    }

    private fun registerClusterBadges(style: Style, prefix: String) {
        for (threshold in CLUSTER_BUCKET_THRESHOLDS) {
            val id = badgeId(prefix, threshold)
            if (style.getImage(id) == null) {
                style.addImage(id, createCountLabelBitmap("${formatClusterCount(threshold)}+"))
            }
        }
    }

    private fun badgeId(prefix: String, threshold: Int): String = "pantau-cluster-$prefix-$threshold"

    private fun createCountLabelBitmap(label: String): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (label.length >= 4) 20f else 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cy = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(label, size / 2f, cy, paint)
        return bmp
    }
}
