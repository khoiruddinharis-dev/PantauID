package com.pantau.cctv.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Adaptive Settings tab ("Lainnya") adapting cleanly between 1 column (Portrait) and
 * structured 2-column layout on Redmi Pad 2 Landscape.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    widthSizeClass: WindowWidthSizeClass,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onEvent(SettingsEvent.RefreshCacheSize)
    }

    val isExpanded = widthSizeClass == WindowWidthSizeClass.Expanded

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Pengaturan",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.testTag("settings_title")
                )
                Text(
                    text = "Kelola efisiensi daya, preferensi kualitas stream, koridor peta, sumber katalog, dan penyimpanan.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val statusMsg = state.statusMessage
        if (statusMsg != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().testTag("settings_status_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = statusMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onEvent(SettingsEvent.DismissStatusMessage) }) {
                            Text("Tutup")
                        }
                    }
                }
            }
        }

        if (isExpanded) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().testTag("settings_layout_twocol"),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        MonitoringPowerSettingsCard(state = state, onEvent = onEvent)
                        PlayerAndCorridorSettingsCard(state = state, onEvent = onEvent)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CatalogManagementCard(state = state, onEvent = onEvent)
                        AppearanceStorageCard(state = state, onEvent = onEvent)
                    }
                }
            }
        } else {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().testTag("settings_layout_single"),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    MonitoringPowerSettingsCard(state = state, onEvent = onEvent)
                    PlayerAndCorridorSettingsCard(state = state, onEvent = onEvent)
                    CatalogManagementCard(state = state, onEvent = onEvent)
                    AppearanceStorageCard(state = state, onEvent = onEvent)
                }
            }
        }
    }

    if (state.isManualDialogOpen) {
        ManualCameraDialog(state = state, onEvent = onEvent)
    }
}
