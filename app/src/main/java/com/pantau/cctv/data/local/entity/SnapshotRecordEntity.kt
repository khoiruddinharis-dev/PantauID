package com.pantau.cctv.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pantau.cctv.domain.model.SnapshotRecord

@Entity(tableName = "snapshot_records")
data class SnapshotRecordEntity(
    @PrimaryKey val id: String,
    val cameraId: String,
    val cameraName: String,
    val city: String,
    val contentUri: String,
    val capturedAt: Long
) {
    fun toDomain(): SnapshotRecord = SnapshotRecord(
        id = id,
        cameraId = cameraId,
        cameraName = cameraName,
        city = city,
        contentUri = contentUri,
        capturedAt = capturedAt
    )

    companion object {
        fun fromDomain(record: SnapshotRecord): SnapshotRecordEntity = SnapshotRecordEntity(
            id = record.id,
            cameraId = record.cameraId,
            cameraName = record.cameraName,
            city = record.city,
            contentUri = record.contentUri,
            capturedAt = record.capturedAt
        )
    }
}
