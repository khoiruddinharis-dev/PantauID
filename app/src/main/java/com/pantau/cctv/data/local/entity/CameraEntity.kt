package com.pantau.cctv.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.StreamProtocol

@Entity(
    tableName = "cameras",
    indices = [
        Index(value = ["city"]),
        Index(value = ["province"]),
        Index(value = ["category"]),
        Index(value = ["tollRoadName"]),
        Index(value = ["lastWatchedAt"]),
        Index(value = ["isOnline"])
    ]
)
data class CameraEntity(
    @PrimaryKey val id: String,
    val name: String,
    val city: String,
    val province: String,
    val streamUrl: String,
    val snapshotUrl: String?,
    val protocol: String,
    val latitude: Double,
    val longitude: Double,
    val refererHeader: String?,
    val userAgentHeader: String?,
    val isFavorite: Boolean,
    val isOnline: Boolean,
    val lastCheckedAt: Long?,
    val lastWatchedAt: Long?,
    val nativeResolution: String?,
    val isCustom: Boolean,
    @ColumnInfo(defaultValue = "'STREET'")
    val category: String = CameraCategory.STREET.name,
    val tollRoadName: String? = null,
    val kmMarker: Double? = null,
    @ColumnInfo(defaultValue = "''")
    val searchAliases: String = "",
    @ColumnInfo(defaultValue = "''")
    val sourcePortal: String = ""
) {
    fun toDomain(): Camera = Camera(
        id = id,
        name = name,
        city = city,
        province = province,
        streamUrl = streamUrl,
        snapshotUrl = snapshotUrl,
        protocol = StreamProtocol.fromRaw(protocol),
        latitude = latitude,
        longitude = longitude,
        refererHeader = refererHeader,
        userAgentHeader = userAgentHeader,
        isFavorite = isFavorite,
        isOnline = isOnline,
        lastCheckedAt = lastCheckedAt,
        lastWatchedAt = lastWatchedAt,
        nativeResolution = nativeResolution,
        isCustom = isCustom,
        category = CameraCategory.fromRaw(category),
        tollRoadName = tollRoadName,
        kmMarker = kmMarker,
        searchAliases = searchAliases,
        sourcePortal = sourcePortal
    )

    companion object {
        fun fromDomain(camera: Camera): CameraEntity = CameraEntity(
            id = camera.id,
            name = camera.name,
            city = camera.city,
            province = camera.province,
            streamUrl = camera.streamUrl,
            snapshotUrl = camera.snapshotUrl,
            protocol = camera.protocol.name,
            latitude = camera.latitude,
            longitude = camera.longitude,
            refererHeader = camera.refererHeader,
            userAgentHeader = camera.userAgentHeader,
            isFavorite = camera.isFavorite,
            isOnline = camera.isOnline,
            lastCheckedAt = camera.lastCheckedAt,
            lastWatchedAt = camera.lastWatchedAt,
            nativeResolution = camera.nativeResolution,
            isCustom = camera.isCustom,
            category = camera.category.name,
            tollRoadName = camera.tollRoadName,
            kmMarker = camera.kmMarker,
            searchAliases = camera.searchAliases,
            sourcePortal = camera.sourcePortal
        )
    }
}
