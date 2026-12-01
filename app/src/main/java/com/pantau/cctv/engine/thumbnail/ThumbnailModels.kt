package com.pantau.cctv.engine.thumbnail

import com.pantau.cctv.core.AppResult
import com.pantau.cctv.domain.model.Camera
import java.io.File

enum class ThumbnailStatus {
    IDLE,
    REFRESHING,
    READY,
    ERROR
}

data class ThumbnailEntry(
    val cameraId: String,
    val filePath: String? = null,
    val updatedAtEpochMs: Long = 0L,
    val status: ThumbnailStatus = ThumbnailStatus.IDLE,
    val errorMessage: String? = null
)

data class ThumbnailExtractionOutcome(
    val filePath: String,
    val updatedAtEpochMs: Long,
    val byteCount: Long
)

interface FrameExtractor {
    suspend fun extractToWebp(camera: Camera, targetFile: File): AppResult<ThumbnailExtractionOutcome>
}
