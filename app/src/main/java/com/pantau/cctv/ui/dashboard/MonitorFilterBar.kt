package com.pantau.cctv.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pantau.cctv.core.power.PowerPauseReason
import com.pantau.cctv.ui.theme.LocalPantauStatusColors
import com.pantau.cctv.ui.theme.PantauComponentDefaults

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterAndSearchBar(
    state: DashboardUiState,
    onEvent: (DashboardEvent) -> Unit
) {
    val statusColors = LocalPantauStatusColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!state.powerPolicy.canHarvest || state.powerPolicy.isMeteredNetwork) {
            val bannerText = when {
                state.powerPolicy.pauseReason == PowerPauseReason.MANUAL_ONLY ->
                    "Mode thumbnail Manual saja aktif: pembaruan otomatis dijeda."
                state.powerPolicy.pauseReason == PowerPauseReason.WIFI_ONLY_REQUIRED ->
                    "Pratinjau grid dijeda — mode Khusus Wi-Fi aktif."
                state.powerPolicy.pauseReason == PowerPauseReason.LOW_BATTERY ->
                    "Hemat daya aktif (baterai < 20%): pembaruan pratinjau dijeda."
                !state.powerPolicy.canHarvest ->
                    "Harvester pratinjau dijeda sementara oleh Device Power Guard."
                else ->
                    "Jaringan metered terdeteksi: interval refresh pratinjau diperpanjang 2x."
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusColors.warning.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, statusColors.warning.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("power_guard_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatteryAlert,
                        contentDescription = null,
                        tint = statusColors.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        CategorySegmentedRow(
            selectedCategory = state.selectedCategory,
            allCount = state.allCamerasCount,
            streetCount = state.streetCamerasCount,
            tollCount = state.tollCamerasCount,
            onSelectCategory = { onEvent(DashboardEvent.SelectCategory(it)) }
        )

        if (state.selectedCategory == DashboardFilterCategory.TOLL && state.tollCorridors.isNotEmpty()) {
            TollCorridorChipsRow(
                corridors = state.tollCorridors,
                selectedTollRoad = state.selectedTollRoad,
                totalTollCount = state.tollCamerasCount,
                onSelectTollRoad = { onEvent(DashboardEvent.SelectTollRoad(it)) }
            )
        } else {
            LazyRow(
                modifier = Modifier.testTag("city_filter_bar"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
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
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(nearbyLabel) },
                        modifier = Modifier.testTag("chip_nearby_hook")
                    )
                }
                item {
                    val allSelected = !state.isNearbyActive && state.selectedCity == null
                    FilterChip(
                        selected = allSelected,
                        onClick = { onEvent(DashboardEvent.SelectCity(null)) },
                        colors = PantauComponentDefaults.filterChipColors(),
                        border = PantauComponentDefaults.filterChipBorder(allSelected),
                        label = { Text("Semua (${state.allCamerasCount})") },
                        modifier = Modifier.testTag("chip_city_all")
                    )
                }
                items(state.filterBarRegions, key = { "${it.city}-${it.province}" }) { region ->
                    val regionSelected = !state.isNearbyActive && state.selectedCity == region.city
                    FilterChip(
                        selected = regionSelected,
                        onClick = { onEvent(DashboardEvent.SelectCity(region.city)) },
                        colors = PantauComponentDefaults.filterChipColors(),
                        border = PantauComponentDefaults.filterChipBorder(regionSelected),
                        label = { Text("${region.city} (${region.totalCameras})") },
                        modifier = Modifier.testTag("chip_city_${region.city.lowercase()}")
                    )
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { onEvent(DashboardEvent.UpdateSearchQuery(it)) },
                placeholder = { Text("Cari simpang, kota, kab., atau ruas tol (mis. bogor, cipali, km 47)...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onEvent(DashboardEvent.UpdateSearchQuery("")) }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = PantauComponentDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .weight(1f, fill = true)
                    .testTag("search_camera_input")
            )

            FilterChip(
                selected = state.hideOffline,
                onClick = { onEvent(DashboardEvent.ToggleHideOffline) },
                colors = PantauComponentDefaults.filterChipColors(),
                border = PantauComponentDefaults.filterChipBorder(state.hideOffline),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Sembunyikan Offline") },
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .testTag("chip_hide_offline")
            )
        }

        if (state.searchQuery.isNotBlank() && state.searchSuggestions.isNotEmpty()) {
            SearchSuggestionsRow(
                suggestions = state.searchSuggestions,
                onApplySuggestion = { onEvent(DashboardEvent.ApplySearchSuggestion(it)) }
            )
        }
    }
}
