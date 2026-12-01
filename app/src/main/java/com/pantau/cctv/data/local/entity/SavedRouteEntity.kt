package com.pantau.cctv.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pantau.cctv.domain.model.SavedRoute

@Entity(tableName = "saved_routes")
data class SavedRouteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val originLat: Double,
    val originLon: Double,
    val destLat: Double,
    val destLon: Double,
    val corridorRadiusMeters: Int,
    val createdAt: Long
) {
    fun toDomain(): SavedRoute = SavedRoute(
        id = id,
        title = title,
        originLat = originLat,
        originLon = originLon,
        destLat = destLat,
        destLon = destLon,
        corridorRadiusMeters = corridorRadiusMeters,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(route: SavedRoute): SavedRouteEntity = SavedRouteEntity(
            id = route.id,
            title = route.title,
            originLat = route.originLat,
            originLon = route.originLon,
            destLat = route.destLat,
            destLon = route.destLon,
            corridorRadiusMeters = route.corridorRadiusMeters,
            createdAt = route.createdAt
        )
    }
}
