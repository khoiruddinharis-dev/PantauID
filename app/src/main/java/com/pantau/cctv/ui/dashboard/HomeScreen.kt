package com.pantau.cctv.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pantau.cctv.feature.maproute.SavedRouteCardRow
import com.pantau.cctv.ui.theme.LocalPantauStatusColors
import com.pantau.cctv.ui.theme.PantauComponentDefaults

/**
 * Beranda tab summarizing online/offline metrics, favorites, watch history, and clickable regions.
 */
@Composable
fun HomeScreen(
    state: DashboardUiState,
    onEvent: (DashboardEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalPantauStatusColors.current
    val offlineCount = (state.allCamerasCount - state.totalOnlineCount).coerceAtLeast(0)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = state.greetingText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Beranda",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.testTag("home_title")
                )
                val nearbyLabel = if (state.isNearbyActive && state.nearbyCity != null) {
                    "Sekitar Saya (${state.nearbyCity})"
                } else {
                    "Sekitar Saya"
                }
                FilterChip(
                    selected = state.isNearbyActive,
                    onClick = { onEvent(DashboardEvent.OnNearbyChipClicked) },
                    colors = PantauComponentDefaults.filterChipColors(),
                    border = PantauComponentDefaults.filterChipBorder(state.isNearbyActive),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null
                        )
                    },
                    label = { Text(nearbyLabel) },
                    modifier = Modifier.testTag("home_chip_nearby")
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatPillCard(
                    title = "Total CCTV",
                    value = state.allCamerasCount.toString(),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatPillCard(
                    title = "Online",
                    value = state.totalOnlineCount.toString(),
                    accent = statusColors.online,
                    modifier = Modifier.weight(1f)
                )
                StatPillCard(
                    title = "Offline",
                    value = offlineCount.toString(),
                    accent = statusColors.offline,
                    modifier = Modifier.weight(1f)
                )
                StatPillCard(
                    title = "Daerah",
                    value = state.regions.size.toString(),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SectionHeader(title = "Rute Harian Tersimpan", icon = Icons.Rounded.Route)
            Spacer(modifier = Modifier.height(8.dp))
            if (state.savedRoutes.isEmpty()) {
                EmptySectionCard("Simpan rute koridor dari peta untuk membuka pantauan jalur harian dengan 1 ketukan.")
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("home_saved_commutes_list")
                ) {
                    state.savedRoutes.forEach { route ->
                        SavedRouteCardRow(
                            route = route,
                            tagPrefix = "home_saved_route",
                            onOpen = { onEvent(DashboardEvent.OpenSavedRoute(route)) },
                            onDelete = { onEvent(DashboardEvent.DeleteSavedRoute(route.id)) }
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Kamera Favorit", icon = Icons.Rounded.Star)
            Spacer(modifier = Modifier.height(8.dp))
            if (state.favoriteCameras.isEmpty()) {
                EmptySectionCard("Ketuk ikon bintang pada kartu kamera di Pantau atau Daftar untuk menyematkan favorit.")
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.favoriteCameras, key = { it.id }) { cam ->
                        CameraGridCard(
                            camera = cam,
                            thumbnail = state.thumbnails[cam.id],
                            onCardClick = { onEvent(DashboardEvent.OnCameraSelected(cam)) },
                            onToggleFavorite = { onEvent(DashboardEvent.ToggleFavorite(cam.id)) },
                            modifier = Modifier.width(260.dp),
                            distanceMeters = state.distanceMetersByCameraId[cam.id]
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Terakhir Dipantau", icon = Icons.Rounded.History)
            Spacer(modifier = Modifier.height(8.dp))
            if (state.watchHistory.isEmpty()) {
                EmptySectionCard("Belum ada riwayat tontonan. Ketuk kartu kamera mana saja untuk memulai.")
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.watchHistory.take(10), key = { it.id }) { cam ->
                        RecentWatchTile(
                            camera = cam,
                            onClick = { onEvent(DashboardEvent.OnCameraSelected(cam)) }
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Wilayah Pantauan", icon = Icons.Rounded.LocationCity)
        }

        items(state.regions, key = { "${it.city}-${it.province}" }) { region ->
            RegionJumpRow(
                region = region,
                onClick = { onEvent(DashboardEvent.OpenCityInMonitor(region.city)) }
            )
        }
    }
}
