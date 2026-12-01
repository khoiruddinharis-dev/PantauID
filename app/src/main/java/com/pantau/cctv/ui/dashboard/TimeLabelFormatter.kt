package com.pantau.cctv.ui.dashboard

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Pure formatting helpers for thumbnail age, clock greetings, and watch-history timestamps.
 */
object TimeLabelFormatter {

    private val shortTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun formatGreetingUpper(hour: Int): String = when (hour) {
        in 4..10 -> "SELAMAT PAGI"
        in 11..14 -> "SELAMAT SIANG"
        in 15..17 -> "SELAMAT SORE"
        else -> "SELAMAT MALAM"
    }

    fun formatRelativeAge(updatedAtEpochMs: Long, nowMs: Long): String {
        if (updatedAtEpochMs <= 0L) return "Menunggu"
        val diffSeconds = ((nowMs - updatedAtEpochMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 45L -> "Baru saja"
            diffSeconds < 3600L -> "${(diffSeconds / 60L).coerceAtLeast(1L)} mnt lalu"
            else -> "${diffSeconds / 3600L} jam lalu"
        }
    }

    fun formatClockFromEpoch(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).format(shortTimeFormatter)
    }

    fun formatCompactResolution(nativeResolution: String?): String? {
        val raw = nativeResolution?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("Unknown", ignoreCase = true)) return null
        val height = raw.substringAfter('x', missingDelimiterValue = "").toIntOrNull()
        return if (height != null && height > 0) "${height}p" else raw
    }
}
