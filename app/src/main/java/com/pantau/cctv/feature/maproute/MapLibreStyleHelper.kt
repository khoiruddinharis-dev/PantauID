package com.pantau.cctv.feature.maproute

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

internal object MapLibreStyleHelper {
    const val CAMERAS_SOURCE_ID = "pantau-all-cameras-src"
    const val CAMERAS_LAYER_ID = "pantau-all-cameras-layer"
    const val ROUTE_SOURCE_ID = "pantau-route-src"
    const val ROUTE_LAYER_ID = "pantau-route-layer"
    const val CORRIDOR_SOURCE_ID = "pantau-corridor-src"
    const val CORRIDOR_LAYER_ID = "pantau-corridor-layer"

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
