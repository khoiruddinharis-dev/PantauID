package com.pantau.cctv.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pantau.cctv.domain.settings.AppThemeMode
import com.pantau.cctv.domain.settings.DefaultVideoQuality
import com.pantau.cctv.domain.settings.ThumbnailIntervalOption

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonitoringPowerSettingsCard(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit
) {
    SettingsGroupCard(title = "Pemantauan & Daya", icon = Icons.Rounded.BatterySaver) {
        Text(
            text = "Interval Pembaruan Thumbnail",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ThumbnailIntervalOption.entries.forEach { option ->
                FilterChip(
                    selected = state.settings.thumbnailInterval == option,
                    onClick = { onEvent(SettingsEvent.SelectThumbnailInterval(option)) },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("settings_interval_${option.minutes}")
                )
            }
        }
        SwitchSettingRow(
            title = "Jeda otomatis saat baterai < 20%",
            subtitle = "Menghentikan harvester thumbnail demi menghemat baterai tablet",
            checked = state.settings.pauseOnLowBattery,
            onCheckedChange = { onEvent(SettingsEvent.SetPauseOnLowBattery(it)) },
            tag = "switch_low_battery_guard"
        )
        SwitchSettingRow(
            title = "Hemat kuota pada jaringan metered",
            subtitle = "Menggandakan interval refresh thumbnail (2x) di hotspot/seluler",
            checked = state.settings.conserveOnMeteredNetwork,
            onCheckedChange = { onEvent(SettingsEvent.SetConserveOnMetered(it)) },
            tag = "switch_metered_guard"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerAndCorridorSettingsCard(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit
) {
    SettingsGroupCard(title = "Pemutar Video & Peta Koridor", icon = Icons.Rounded.HighQuality) {
        Text(
            text = "Preferensi Kualitas Video Default",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DefaultVideoQuality.entries.forEach { quality ->
                FilterChip(
                    selected = state.settings.defaultQuality == quality,
                    onClick = { onEvent(SettingsEvent.SelectDefaultQuality(quality)) },
                    label = { Text(quality.label) },
                    modifier = Modifier.testTag("settings_quality_${quality.name}")
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Route, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = "Radius Koridor Rute Default",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(100, 200, 500).forEach { radius ->
                FilterChip(
                    selected = state.settings.defaultCorridorRadiusMeters == radius,
                    onClick = { onEvent(SettingsEvent.SelectDefaultCorridorRadius(radius)) },
                    label = { Text("${radius}m") },
                    modifier = Modifier.testTag("settings_radius_$radius")
                )
            }
        }
    }
}

@Composable
internal fun CatalogManagementCard(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit
) {
    SettingsGroupCard(title = "Katalog Sumber CCTV", icon = Icons.Rounded.Sync) {
        OutlinedTextField(
            value = state.remoteUrlInput,
            onValueChange = { onEvent(SettingsEvent.UpdateRemoteCatalogUrl(it)) },
            label = { Text("URL Katalog JSON Eksternal") },
            placeholder = { Text("https://contoh.go.id/cctv_catalog.json") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_remote_catalog_input")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onEvent(SettingsEvent.SyncRemoteCatalog) },
                enabled = !state.isSyncingCatalog,
                modifier = Modifier
                    .weight(1f)
                    .testTag("btn_sync_remote_catalog")
            ) {
                if (state.isSyncingCatalog) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sinkronkan Katalog")
            }
            OutlinedButton(
                onClick = { onEvent(SettingsEvent.OpenManualCameraDialog) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("btn_open_manual_camera_dialog")
            ) {
                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tambah Manual")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceStorageCard(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit
) {
    SettingsGroupCard(title = "Tampilan & Penyimpanan", icon = Icons.Rounded.Palette) {
        Text(
            text = "Tema Aplikasi",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.settings.themeMode == mode,
                    onClick = { onEvent(SettingsEvent.SelectThemeMode(mode)) },
                    label = { Text(mode.label) },
                    modifier = Modifier.testTag("settings_theme_${mode.name}")
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cache Thumbnail WebP Lokal",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Terpakai: ${state.formattedCacheSize}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("settings_cache_size")
                )
            }
            OutlinedButton(
                onClick = { onEvent(SettingsEvent.ClearThumbnailCache) },
                modifier = Modifier.testTag("btn_clear_cache")
            ) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Bersihkan Cache")
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
