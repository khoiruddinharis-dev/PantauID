package com.pantau.cctv.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pantau.cctv.domain.model.SearchSuggestionChip
import com.pantau.cctv.domain.model.SearchSuggestionTarget
import com.pantau.cctv.domain.model.TollCorridorSummary
import com.pantau.cctv.ui.theme.PantauComponentDefaults

@Composable
internal fun CategorySegmentedRow(
    selectedCategory: DashboardFilterCategory,
    allCount: Int,
    streetCount: Int,
    tollCount: Int,
    onSelectCategory: (DashboardFilterCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.testTag("category_segmented_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(DashboardFilterCategory.entries, key = { it.name }) { category ->
            val count = when (category) {
                DashboardFilterCategory.ALL -> allCount
                DashboardFilterCategory.STREET -> streetCount
                DashboardFilterCategory.TOLL -> tollCount
            }
            val labelText = if (count > 0) "${category.label} ($count)" else category.label
            val isSelected = selectedCategory == category
            FilterChip(
                selected = isSelected,
                onClick = { onSelectCategory(category) },
                colors = PantauComponentDefaults.filterChipColors(),
                border = PantauComponentDefaults.filterChipBorder(isSelected),
                label = { Text(labelText) },
                modifier = Modifier.testTag("chip_category_${category.tagSuffix}")
            )
        }
    }
}

@Composable
internal fun TollCorridorChipsRow(
    corridors: List<TollCorridorSummary>,
    selectedTollRoad: String?,
    totalTollCount: Int,
    onSelectTollRoad: (String?) -> Unit
) {
    LazyRow(
        modifier = Modifier.testTag("toll_corridor_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            val allTollSelected = selectedTollRoad == null
            FilterChip(
                selected = allTollSelected,
                onClick = { onSelectTollRoad(null) },
                colors = PantauComponentDefaults.filterChipColors(),
                border = PantauComponentDefaults.filterChipBorder(allTollSelected),
                label = { Text("Semua Ruas ($totalTollCount)") },
                modifier = Modifier.testTag("chip_toll_all")
            )
        }
        items(corridors, key = { it.tollRoadName }) { corridor ->
            val slug = corridor.tollRoadName.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
            val corridorSelected = selectedTollRoad == corridor.tollRoadName
            FilterChip(
                selected = corridorSelected,
                onClick = { onSelectTollRoad(corridor.tollRoadName) },
                colors = PantauComponentDefaults.filterChipColors(),
                border = PantauComponentDefaults.filterChipBorder(corridorSelected),
                label = { Text("${corridor.tollRoadName} (${corridor.totalCameras})") },
                modifier = Modifier.testTag("chip_toll_$slug")
            )
        }
    }
}

@Composable
internal fun SearchSuggestionsRow(
    suggestions: List<SearchSuggestionChip>,
    onApplySuggestion: (SearchSuggestionTarget) -> Unit
) {
    if (suggestions.isEmpty()) return
    LazyRow(
        modifier = Modifier.testTag("search_suggestions_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(suggestions, key = { "${it.target.hashCode()}_${it.label}" }) { chip ->
            val prefix = when (chip.target) {
                is SearchSuggestionTarget.City -> "📍"
                is SearchSuggestionTarget.TollRoad -> "🛣️"
            }
            FilterChip(
                selected = false,
                onClick = { onApplySuggestion(chip.target) },
                colors = PantauComponentDefaults.filterChipColors(),
                border = PantauComponentDefaults.filterChipBorder(selected = false),
                label = { Text("$prefix ${chip.label}") },
                modifier = Modifier.testTag("search_suggestion_chip")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EmptyCameraFilterCard(
    searchQuery: String,
    emptyStateFallback: CategoryFallbackInfo? = null,
    onShowFallback: (DashboardFilterCategory) -> Unit = {},
    onReset: () -> Unit,
    onSyncCatalog: () -> Unit,
    onOpenManualAdd: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_camera_filter_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val hasTollFallback = emptyStateFallback != null && emptyStateFallback.tollCount > 0
            val headline = when {
                hasTollFallback ->
                    "Tidak ada kamera Jalan Kota aktif untuk ${emptyStateFallback!!.targetLabel}, ditemukan ${emptyStateFallback.tollCount} kamera Jalan Tol di wilayah ini."
                emptyStateFallback != null && emptyStateFallback.allCount > 0 ->
                    "Tidak ada kamera pada filter ini untuk ${emptyStateFallback.targetLabel}, ditemukan ${emptyStateFallback.allCount} kamera di kategori Semua."
                searchQuery.isNotBlank() ->
                    "Belum ada kamera terbuka untuk '${searchQuery.trim()}'."
                else ->
                    "Tidak ada kamera cocok dengan filter saat ini."
            }
            Text(
                text = headline,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("empty_fallback_message")
            )
            Text(
                text = "Anda dapat menampilkan kamera Jalan Tol, menyinkronkan katalog JSON terbaru, atau menambahkan kamera secara manual.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasTollFallback) {
                    Button(
                        onClick = { onShowFallback(DashboardFilterCategory.TOLL) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("btn_empty_show_toll")
                    ) {
                        Text("Tampilkan Kamera Tol (${emptyStateFallback!!.tollCount})")
                    }
                } else if (emptyStateFallback != null && emptyStateFallback.allCount > 0) {
                    Button(
                        onClick = { onShowFallback(DashboardFilterCategory.ALL) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("btn_empty_show_all")
                    ) {
                        Text("Tampilkan Semua (${emptyStateFallback.allCount})")
                    }
                }
                Button(
                    onClick = onSyncCatalog,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("btn_empty_sync_catalog")
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sinkronkan Katalog")
                }
                OutlinedButton(
                    onClick = onOpenManualAdd,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("btn_empty_add_manual")
                ) {
                    Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah Kamera Manual")
                }
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("btn_empty_reset_filter")
                ) {
                    Text("Reset Filter")
                }
            }
        }
    }
}
