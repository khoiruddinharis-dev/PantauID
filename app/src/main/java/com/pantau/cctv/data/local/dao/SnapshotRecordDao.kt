package com.pantau.cctv.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.pantau.cctv.data.local.entity.SnapshotRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SnapshotRecordDao {
    @Query("SELECT * FROM snapshot_records ORDER BY capturedAt DESC")
    fun observeAll(): Flow<List<SnapshotRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: SnapshotRecordEntity)

    @Query("DELETE FROM snapshot_records WHERE id = :id")
    suspend fun deleteById(id: String)
}
