package com.pantau.cctv.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.pantau.cctv.data.local.entity.CameraEntity
import com.pantau.cctv.domain.model.RegionSummary
import kotlinx.coroutines.flow.Flow

data class RegionSummaryTuple(
    val city: String,
    val province: String,
    val totalCameras: Int,
    val onlineCameras: Int
) {
    fun toDomain(): RegionSummary = RegionSummary(
        city = city,
        province = province,
        totalCameras = totalCameras,
        onlineCameras = onlineCameras
    )
}

@Dao
interface CameraDao {
    @Query("SELECT * FROM cameras ORDER BY isFavorite DESC, city ASC, name ASC")
    fun observeAll(): Flow<List<CameraEntity>>

    @Query(
        """
        SELECT * FROM cameras
        WHERE (:cityFilter IS NULL OR city = :cityFilter)
          AND (:hideOffline = 0 OR isOnline = 1)
          AND (:searchQuery = '' OR name LIKE '%' || :searchQuery || '%' OR city LIKE '%' || :searchQuery || '%')
        ORDER BY isFavorite DESC, city ASC, name ASC
        """
    )
    fun observeFiltered(
        cityFilter: String?,
        searchQuery: String,
        hideOffline: Boolean
    ): Flow<List<CameraEntity>>

    @Query(
        """
        SELECT city, province, COUNT(*) AS totalCameras,
               SUM(CASE WHEN isOnline = 1 THEN 1 ELSE 0 END) AS onlineCameras
        FROM cameras
        GROUP BY city, province
        ORDER BY totalCameras DESC, city ASC
        """
    )
    fun observeRegionSummaries(): Flow<List<RegionSummaryTuple>>

    @Query(
        """
        SELECT * FROM cameras
        WHERE lastWatchedAt IS NOT NULL
        ORDER BY lastWatchedAt DESC
        LIMIT :limit
        """
    )
    fun observeWatchHistory(limit: Int = 50): Flow<List<CameraEntity>>

    @Query("SELECT * FROM cameras")
    suspend fun getAllOnce(): List<CameraEntity>

    @Query("SELECT * FROM cameras WHERE id = :cameraId LIMIT 1")
    suspend fun getById(cameraId: String): CameraEntity?

    @Query("SELECT COUNT(*) FROM cameras")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cameras: List<CameraEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(camera: CameraEntity)

    @Query("UPDATE cameras SET isOnline = :isOnline, lastCheckedAt = :checkedAt WHERE id = :cameraId")
    suspend fun updateHealth(cameraId: String, isOnline: Boolean, checkedAt: Long)

    @Query("UPDATE cameras SET lastWatchedAt = :timestamp WHERE id = :cameraId")
    suspend fun markWatched(cameraId: String, timestamp: Long)

    @Query("UPDATE cameras SET lastWatchedAt = NULL WHERE lastWatchedAt IS NOT NULL")
    suspend fun clearWatchHistory()

    @Query("UPDATE cameras SET isFavorite = NOT isFavorite WHERE id = :cameraId")
    suspend fun toggleFavorite(cameraId: String)

    @Query("DELETE FROM cameras WHERE id = :cameraId")
    suspend fun deleteById(cameraId: String)
}
