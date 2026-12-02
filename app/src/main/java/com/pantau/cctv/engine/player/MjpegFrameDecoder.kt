package com.pantau.cctv.engine.player

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Extracts a single bounded JPEG frame (SOI 0xFF 0xD8 .. EOI 0xFF 0xD9) from SNAPSHOT or MJPEG multipart streams.
 */
object MjpegFrameDecoder {

    private const val MAX_FRAME_BYTES = 2 * 1024 * 1024
    private const val MAX_SCAN_BYTES = 3 * 1024 * 1024

    fun readSingleJpegFrame(input: InputStream): ByteArray? {
        val frameBuffer = ByteArrayOutputStream(32 * 1024)
        var foundStart = false
        var prevByte = -1
        var totalScanned = 0

        val chunk = ByteArray(8192)
        while (totalScanned < MAX_SCAN_BYTES) {
            val read = input.read(chunk)
            if (read <= 0) break
            totalScanned += read

            for (i in 0 until read) {
                val curr = chunk[i].toInt() and 0xFF
                if (!foundStart) {
                    if (prevByte == 0xFF && curr == 0xD8) {
                        foundStart = true
                        frameBuffer.write(0xFF)
                        frameBuffer.write(0xD8)
                    }
                } else {
                    frameBuffer.write(curr)
                    if (frameBuffer.size() > MAX_FRAME_BYTES) {
                        return null
                    }
                    if (prevByte == 0xFF && curr == 0xD9) {
                        return frameBuffer.toByteArray()
                    }
                }
                prevByte = curr
            }
        }
        return null
    }
}
