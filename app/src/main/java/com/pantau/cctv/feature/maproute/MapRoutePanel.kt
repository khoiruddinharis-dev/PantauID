package com.pantau.cctv.feature.maproute

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pantau.cctv.core.location.DistanceFormatter
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.ui.theme.PantauComponentDefaults

@Composable
internal fun MapRouteControlPanel(
    state: MapRouteUiState,
    onEvent: (MapRouteEvent) -> Unit,
    onOpenCorridorCamera: (Camera) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.testTag("map_route_panel"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            MapCategoryFilterRow(
                selectedCategory = state.selectedCategory,
                allCount = state.allCameras.size,
                streetCount = state.allCameras.count { it.category == CameraCategory.STREET },
                tollCount = state.allCameras.count { it.category == CameraCategory.TOLL },
                onSelectCategory = { onEvent(MapRouteEvent.SelectCategory(it)) }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Rute Cepat Kota",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.presets, key = { it.id }) { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { onEvent(MapRouteEvent.RunPresetRoute(preset)) },
                        colors = PantauComponentDefaults.filterChipColors(),
                        border = PantauComponentDefaults.filterChipBorder(selected = false),
                        label = { Text(preset.title) },
                        modifier = Modifier.testTag(preset.id)
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Asal",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = state.originLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { onEvent(MapRouteEvent.UseMyLocationAsOrigin) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("btn_origin_my_location")
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Lokasi Saya")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = state.destinationQuery,
                onValueChange = { onEvent(MapRouteEvent.UpdateDestinationQuery(it)) },
                placeholder = { Text("Cari tujuan (mis. Malioboro, Dago)...") },
                trailingIcon = {
                    IconButton(onClick = { onEvent(MapRouteEvent.SearchDestination) }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Cari Alamat")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = PantauComponentDefaults.outlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("map_destination_input")
            )

            if (state.searchSuggestions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.searchSuggestions.forEach { place ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onEvent(MapRouteEvent.SelectDestinationPlace(place)) }
                        ) {
                            Text(
                                text = place.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(100, 200, 500).forEach { radius ->
                    val selected = state.corridorRadiusMeters == radius
                    FilterChip(
                        selected = selected,
                        onClick = { onEvent(MapRouteEvent.SelectRadius(radius)) },
                        colors = PantauComponentDefaults.filterChipColors(),
                        border = PantauComponentDefaults.filterChipBorder(selected),
                        label = { Text("${radius}m") },
                        modifier = Modifier.testTag("radius_chip_$radius")
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = { onEvent(MapRouteEvent.CalculateRoute) },
                    enabled = !state.isCalculatingRoute,
                    modifier = Modifier.testTag("btn_find_route")
                ) {
                    if (state.isCalculatingRoute) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Rounded.Route, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cari Rute")
                }
            }
        }

        if (state.errorMessage != null || state.statusMessage != null) {
            item {
                val isError = state.errorMessage != null
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_route_status_banner")
                ) {
                    Text(
                        text = state.errorMessage ?: state.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        val route = state.activeRoute
        if (route != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val distText = DistanceFormatter.formatBadge(route.totalDistanceMeters)
                    val mins = (route.durationSeconds / 60.0).toInt().coerceAtLeast(1)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CCTV Sepanjang Rute (${state.corridorCameras.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("corridor_list_header")
                        )
                        Text(
                            text = "Jarak rute $distText · ~$mins mnt · radius ${state.corridorRadiusMeters}m",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { onEvent(MapRouteEvent.SaveCurrentRoute) },
                        modifier = Modifier.testTag("btn_save_route")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Simpan Rute")
                    }
                }
            }
        }

        if (route != null && state.corridorCameras.isEmpty()) {
            item {
                Text(
                    text = "Belum ada titik CCTV dalam radius ${state.corridorRadiusMeters}m dari rute ini. Coba perluas ke 500m.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(state.corridorCameras, key = { "cor_${it.camera.id}" }) { matched ->
                CorridorCameraItemCard(
                    matched = matched,
                    onClick = { onOpenCorridorCamera(matched.camera) }
                )
            }
        }

        if (state.savedRoutes.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Rute Harian Tersimpan (${state.savedRoutes.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("map_saved_routes_header")
                )
            }
            items(state.savedRoutes, key = { "saved_${it.id}" }) { saved ->
                SavedRouteCardRow(
                    route = saved,
                    tagPrefix = "map_saved_route",
                    onOpen = { onEvent(MapRouteEvent.OpenSavedRoute(saved)) },
                    onDelete = { onEvent(MapRouteEvent.DeleteSavedRoute(saved.id)) }
                )
            }
        }
    }
}
