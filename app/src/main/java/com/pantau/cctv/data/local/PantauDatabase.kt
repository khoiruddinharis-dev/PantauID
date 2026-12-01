package com.pantau.cctv.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.pantau.cctv.data.local.dao.CameraDao
import com.pantau.cctv.data.local.dao.SavedRouteDao
import com.pantau.cctv.data.local.dao.SnapshotRecordDao
import com.pantau.cctv.data.local.entity.CameraEntity
import com.pantau.cctv.data.local.entity.SavedRouteEntity
import com.pantau.cctv.data.local.entity.SnapshotRecordEntity

@Database(
    entities = [
        CameraEntity::class,
        SavedRouteEntity::class,
        SnapshotRecordEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class PantauDatabase : RoomDatabase() {
    abstract fun cameraDao(): CameraDao
    abstract fun savedRouteDao(): SavedRouteDao
    abstract fun snapshotRecordDao(): SnapshotRecordDao

    companion object {
        const val DATABASE_NAME = "pantau_cctv.db"
    }
}
