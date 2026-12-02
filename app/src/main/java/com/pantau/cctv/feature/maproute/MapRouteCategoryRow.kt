package com.pantau.cctv.feature.maproute

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pantau.cctv.ui.dashboard.DashboardFilterCategory

/**
 * Horizontally scrollable category chips tailored for [MapRouteControlPanel] so "Jalan Tol Jawa"
 * never truncates along the right edge of the Landscape control pane.
 */
@Composable
internal fun MapCategoryFilterRow(
    selectedCategory: DashboardFilterCategory,
    allCount: Int,
    streetCount: Int,
    tollCount: Int,
    onSelectCategory: (DashboardFilterCategory) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("category_segmented_row"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val entries = listOf(
            Triple(DashboardFilterCategory.ALL, "Semua", allCount),
            Triple(DashboardFilterCategory.STREET, "Jalan Kota", streetCount),
            Triple(DashboardFilterCategory.TOLL, "Jalan Tol Jawa", tollCount)
        )
        entries.forEach { (category, baseTitle, count) ->
            val labelText = if (count > 0) "$baseTitle ($count)" else baseTitle
            FilterChip(
                selected = selectedCategory == category,
                onClick = { onSelectCategory(category) },
                label = { Text(labelText, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("chip_category_${category.tagSuffix}")
            )
        }
    }
}
