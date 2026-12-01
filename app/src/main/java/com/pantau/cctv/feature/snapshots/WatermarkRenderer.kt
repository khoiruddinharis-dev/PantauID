package com.pantau.cctv.feature.snapshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class WatermarkMetadata(
    val headerLabel: String,
    val titleLine: String,
    val subtitleLine: String
)

/**
 * Pure Kotlin metadata formatter for snapshot watermarks and MediaStore display filenames.
 */
object WatermarkFormatter {

    private val idLocale: Locale = Locale.forLanguageTag("id-ID")
    private val displayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss", idLocale)
    private val fileStampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

    fun formatMetadata(
        cameraName: String,
        city: String,
        capturedAtMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WatermarkMetadata {
        val cleanName = cameraName.trim().ifEmpty { "Kamera PantauID" }
        val cleanCity = city.trim().ifEmpty { "Indonesia" }
        val timestamp = Instant.ofEpochMilli(capturedAtMs).atZone(zoneId).format(displayFormatter)
        return WatermarkMetadata(
            headerLabel = "PantauID · LIVE",
            titleLine = cleanName,
            subtitleLine = "$cleanCity · $timestamp"
        )
    }

    fun formatFileName(
        cameraId: String,
        capturedAtMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val sanitized = cameraId
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]"), "_")
            .take(28)
            .ifEmpty { "camera" }
        val stamp = Instant.ofEpochMilli(capturedAtMs).atZone(zoneId).format(fileStampFormatter)
        return "PantauID_${sanitized}_$stamp.jpg"
    }
}

/**
 * Renders the PantauID watermark footer cleanly onto captured video frame bitmaps.
 */
object WatermarkBitmapRenderer {

    private const val MAX_OUTPUT_WIDTH = 1920

    fun renderWatermark(
        source: Bitmap,
        cameraName: String,
        city: String,
        capturedAtMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Bitmap {
        val meta = WatermarkFormatter.formatMetadata(cameraName, city, capturedAtMs, zoneId)
        val working = createBoundedCopy(source)
        val canvas = Canvas(working)

        val width = working.width.toFloat()
        val height = working.height.toFloat()
        val margin = (height * 0.03f).coerceIn(14f, 36f)
        val barHeight = (height * 0.14f).coerceIn(66f, 132f)
        val barRect = RectF(
            margin,
            height - barHeight - margin,
            width - margin,
            height - margin
        )

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(188, 12, 18, 30)
            style = Paint.Style.FILL
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(59, 130, 246)
            style = Paint.Style.FILL
        }
        val titleSize = (barHeight * 0.29f).coerceIn(18f, 34f)
        val subtitleSize = (barHeight * 0.22f).coerceIn(14f, 26f)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 226, 232, 240)
            textSize = subtitleSize
        }

        val radius = (barHeight * 0.16f).coerceIn(10f, 20f)
        canvas.drawRoundRect(barRect, radius, radius, bgPaint)

        val pillRect = RectF(
            barRect.left + margin * 0.6f,
            barRect.top + margin * 0.45f,
            barRect.left + margin * 0.6f + 6f,
            barRect.bottom - margin * 0.45f
        )
        canvas.drawRoundRect(pillRect, 3f, 3f, accentPaint)

        val textStartX = pillRect.right + margin * 0.55f
        val titleY = barRect.top + (barHeight * 0.43f)
        val subtitleY = barRect.top + (barHeight * 0.77f)
        canvas.drawText(meta.titleLine, textStartX, titleY, titlePaint)
        canvas.drawText("${meta.headerLabel} · ${meta.subtitleLine}", textStartX, subtitleY, subtitlePaint)

        return working
    }

    private fun createBoundedCopy(source: Bitmap): Bitmap {
        if (source.width <= MAX_OUTPUT_WIDTH) {
            return source.copy(Bitmap.Config.ARGB_8888, true)
        }
        val ratio = MAX_OUTPUT_WIDTH.toFloat() / source.width.toFloat()
        val targetHeight = (source.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, MAX_OUTPUT_WIDTH, targetHeight, true)
        return if (scaled.isMutable && scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            val copy = scaled.copy(Bitmap.Config.ARGB_8888, true)
            if (scaled !== source && scaled !== copy) {
                scaled.recycle()
            }
            copy
        }
    }
}
