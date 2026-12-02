package com.pantau.cctv.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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

    fun observeFiltered(
        cityFilter: String?,
        searchQuery: String,
        hideOffline: Boolean
    ): Flow<List<CameraEntity>> = observeFiltered(
        cityFilter = cityFilter,
        searchQuery = searchQuery,
        hideOffline = hideOffline,
        categoryFilter = null,
        tollRoadFilter = null
    )

    @Query(
        """
        SELECT * FROM cameras
        WHERE (
            :cityFilter IS NULL OR
            city LIKE '%' || :cityFilter || '%' OR
            province LIKE '%' || :cityFilter || '%' OR
            searchAliases LIKE '%' || :cityFilter || '%'
          )
          AND (:categoryFilter IS NULL OR category = :categoryFilter)
          AND (:tollRoadFilter IS NULL OR tollRoadName = :tollRoadFilter)
          AND (:hideOffline = 0 OR isOnline = 1)
          AND (
            :searchQuery = '' OR
            name LIKE '%' || :searchQuery || '%' OR
            city LIKE '%' || :searchQuery || '%' OR
            province LIKE '%' || :searchQuery || '%' OR
            COALESCE(tollRoadName, '') LIKE '%' || :searchQuery || '%' OR
            sourcePortal LIKE '%' || :searchQuery || '%' OR
            searchAliases LIKE '%' || :searchQuery || '%'
          )
        ORDER BY
          isFavorite DESC,
          CASE WHEN :categoryFilter = 'TOLL' THEN COALESCE(kmMarker, 99999.0) ELSE 0.0 END ASC,
          city ASC,
          name ASC
        """
    )
    fun observeFiltered(
        cityFilter: String?,
        searchQuery: String,
        hideOffline: Boolean,
        categoryFilter: String?,
        tollRoadFilter: String?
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

    @Query("SELECT COUNT(*) FROM cameras WHERE sourcePortal != '' OR tollRoadName IS NOT NULL")
    suspend fun countV2Entries(): Int

    @Query("SELECT COUNT(*) FROM cameras WHERE LOWER(TRIM(city)) = 'tangerang'")
    suspend fun countLegacyCityEntries(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cameras: List<CameraEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(camera: CameraEntity)

    @Transaction
    suspend fun mergeCatalogPreservingUserState(
        incoming: List<CameraEntity>,
        pruneNonUserMissing: Boolean = false,
        checkedAtMs: Long = 0L
    ) {
        val existingAll = getAllOnce()
        val existingById = existingAll.associateBy { it.id }
        val incomingIds = incoming.mapTo(HashSet(incoming.size)) { it.id }
        val merged = incoming.map { cam ->
            val prev = existingById[cam.id]
            if (prev == null) {
                cam
            } else {
                cam.copy(
                    isFavorite = prev.isFavorite,
                    isOnline = cam.isOnline,
                    lastCheckedAt = if (checkedAtMs > 0L) checkedAtMs else prev.lastCheckedAt,
                    lastWatchedAt = prev.lastWatchedAt,
                    isCustom = prev.isCustom
                )
            }
        }
        upsertAll(merged)
        if (pruneNonUserMissing && incoming.isNotEmpty()) {
            existingAll.forEach { prev ->
                if (prev.id !in incomingIds && !prev.isCustom) {
                    if (prev.isFavorite || prev.lastWatchedAt != null) {
                        if (prev.isOnline) {
                            updateHealth(prev.id, isOnline = false, checkedAt = checkedAtMs)
                        }
                    } else {
                        deleteById(prev.id)
                    }
                }
            }
        }
    }

    @Query("UPDATE cameras SET isOnline = :isOnline, lastCheckedAt = :checkedAt WHERE id = :cameraId")
    suspend fun updateHealth(cameraId: String, isOnline: Boolean, checkedAt: Long)

    @Transaction
    suspend fun updateHealthBatch(updates: List<Triple<String, Boolean, Long>>) {
        updates.forEach { (cameraId, isOnline, checkedAt) ->
            updateHealth(cameraId, isOnline, checkedAt)
        }
    }

    @Query("UPDATE cameras SET lastWatchedAt = :timestamp WHERE id = :cameraId")
    suspend fun markWatched(cameraId: String, timestamp: Long)

    @Query("UPDATE cameras SET lastWatchedAt = NULL WHERE lastWatchedAt IS NOT NULL")
    suspend fun clearWatchHistory()

    @Query("UPDATE cameras SET isFavorite = NOT isFavorite WHERE id = :cameraId")
    suspend fun toggleFavorite(cameraId: String)

    @Query("DELETE FROM cameras WHERE id = :cameraId")
    suspend fun deleteById(cameraId: String)
}
