package com.pantau.cctv.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.domain.model.JavaTollCorridorCatalog
import com.pantau.cctv.ui.theme.PantauComponentDefaults

/**
 * Daftar tab showing collapsible directories grouped by city or Java toll corridor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DirectoryListScreen(
    state: DashboardUiState,
    onEvent: (DashboardEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val groupMap = if (state.selectedCategory == DashboardFilterCategory.TOLL) {
        state.cameras
            .groupBy { cam -> cam.tollRoadName ?: cam.city }
            .entries
            .sortedBy { JavaTollCorridorCatalog.geoOrderRank(it.key) }
    } else {
        state.cameras
            .groupBy { cam ->
                if (cam.category == CameraCategory.TOLL && !cam.tollRoadName.isNullOrBlank()) {
                    "${cam.tollRoadName} (${cam.city})"
                } else {
                    cam.city
                }
            }
            .entries
            .toList()
    }

    val expansionOverrides = remember { mutableStateMapOf<String, Boolean>() }
    val autoExpandAll = groupMap.size <= 4 || state.searchQuery.isNotBlank() ||
        state.selectedCity != null || state.selectedTollRoad != null

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("directory_list_screen"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = "Daftar Kamera (${state.cameras.size})",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag("list_title")
            )
        }

        item {
            CategorySegmentedRow(
                selectedCategory = state.selectedCategory,
                allCount = state.allCamerasCount,
                streetCount = state.streetCamerasCount,
                tollCount = state.tollCamerasCount,
                onSelectCategory = { onEvent(DashboardEvent.SelectCategory(it)) }
            )
        }

        if (state.selectedCategory == DashboardFilterCategory.TOLL && state.tollCorridors.isNotEmpty()) {
            item {
                TollCorridorChipsRow(
                    corridors = state.tollCorridors,
                    selectedTollRoad = state.selectedTollRoad,
                    totalTollCount = state.tollCamerasCount,
                    onSelectTollRoad = { onEvent(DashboardEvent.SelectTollRoad(it)) }
                )
            }
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = { onEvent(DashboardEvent.UpdateSearchQuery(it)) },
                    placeholder = { Text("Cari nama simpang, kota, atau ruas tol...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onEvent(DashboardEvent.UpdateSearchQuery("")) }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Hapus")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = PantauComponentDefaults.outlinedTextFieldColors(),
                    modifier = Modifier.weight(1f, fill = true)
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
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }

        if (state.searchQuery.isNotBlank() && state.searchSuggestions.isNotEmpty()) {
            item {
                SearchSuggestionsRow(
                    suggestions = state.searchSuggestions,
                    onApplySuggestion = { onEvent(DashboardEvent.ApplySearchSuggestion(it)) }
                )
            }
        }

        if (groupMap.isEmpty()) {
            item {
                EmptyCameraFilterCard(
                    searchQuery = state.searchQuery,
                    emptyStateFallback = state.emptyStateFallback,
                    onShowFallback = { onEvent(DashboardEvent.ApplyEmptyStateFallback(it)) },
                    onReset = {
                        onEvent(DashboardEvent.SelectCategory(DashboardFilterCategory.ALL))
                        onEvent(DashboardEvent.SelectCity(null))
                        onEvent(DashboardEvent.UpdateSearchQuery(""))
                    },
                    onSyncCatalog = { onEvent(DashboardEvent.RequestCatalogSyncFromEmpty) },
                    onOpenManualAdd = { onEvent(DashboardEvent.RequestManualCameraFromEmpty) }
                )
            }
        } else {
            groupMap.forEachIndexed { groupIdx, (groupTitle, groupCameras) ->
                val isExpanded = expansionOverrides[groupTitle] ?: (autoExpandAll || groupIdx < 2)
                item(key = "header_$groupTitle") {
                    CollapsibleDirectoryGroupHeader(
                        groupTitle = groupTitle,
                        cameraCount = groupCameras.size,
                        onlineCount = groupCameras.count { it.isOnline },
                        isExpanded = isExpanded,
                        onToggle = { expansionOverrides[groupTitle] = !isExpanded }
                    )
                }

                if (isExpanded) {
                    items(groupCameras, key = { "list_${it.id}" }) { camera ->
                        DirectoryCameraRow(
                            camera = camera,
                            distanceMeters = state.distanceMetersByCameraId[camera.id],
                            onClick = { onEvent(DashboardEvent.OnCameraSelected(camera)) },
                            onToggleFavorite = { onEvent(DashboardEvent.ToggleFavorite(camera.id)) }
                        )
                    }
                }
            }
        }
    }
}
