package com.pantau.cctv.feature.maproute

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import org.maplibre.android.style.expressions.Expression

internal object MapLibreStyleHelper {
    const val STREET_CAMERAS_SOURCE_ID = "pantau-street-cameras-src"
    const val STREET_CAMERAS_LAYER_ID = "pantau-street-cameras-layer"
    const val STREET_CLUSTER_LAYER_ID = "pantau-street-cluster-layer"
    const val STREET_CLUSTER_COUNT_LAYER_ID = "pantau-street-cluster-count-layer"
    const val TOLL_CAMERAS_SOURCE_ID = "pantau-toll-cameras-src"
    const val TOLL_CAMERAS_LAYER_ID = "pantau-toll-cameras-layer"
    const val TOLL_CLUSTER_LAYER_ID = "pantau-toll-cluster-layer"
    const val TOLL_CLUSTER_COUNT_LAYER_ID = "pantau-toll-cluster-count-layer"
    const val SELECTED_CAMERA_SOURCE_ID = "pantau-selected-camera-src"
    const val SELECTED_CAMERA_LAYER_ID = "pantau-selected-camera-layer"
    const val ROUTE_SOURCE_ID = "pantau-route-src"
    const val ROUTE_LAYER_ID = "pantau-route-layer"
    const val CORRIDOR_SOURCE_ID = "pantau-corridor-src"
    const val CORRIDOR_LAYER_ID = "pantau-corridor-layer"

    fun zoomScaledCircleRadiusExpression(): Expression = Expression.interpolate(
        Expression.linear(),
        Expression.zoom(),
        Expression.stop(8, 4.0f),
        Expression.stop(11, 6.0f),
        Expression.stop(14, 9.0f),
        Expression.stop(16, 12.0f)
    )

    fun zoomScaledStrokeWidthExpression(): Expression = Expression.interpolate(
        Expression.linear(),
        Expression.zoom(),
        Expression.stop(8, 1.2f),
        Expression.stop(11, 1.5f),
        Expression.stop(14, 2.0f),
        Expression.stop(16, 2.6f)
    )

    fun zoomScaledHighlightRadiusExpression(): Expression = Expression.interpolate(
        Expression.linear(),
        Expression.zoom(),
        Expression.stop(8, 8.5f),
        Expression.stop(11, 11.5f),
        Expression.stop(14, 15.5f),
        Expression.stop(16, 19.5f)
    )

    fun createNumberedPinBitmap(orderIndex: Int): Bitmap {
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
            color = Color.rgb(16, 185, 129)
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

    const val OSM_RASTER_STYLE_JSON = """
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
}
