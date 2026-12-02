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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.pantau.cctv.domain.settings.DefaultVideoQuality
import com.pantau.cctv.domain.settings.ThumbnailIntervalOption
import com.pantau.cctv.ui.theme.PantauComponentDefaults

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
                val selected = state.settings.thumbnailInterval == option
                FilterChip(
                    selected = selected,
                    onClick = { onEvent(SettingsEvent.SelectThumbnailInterval(option)) },
                    colors = PantauComponentDefaults.filterChipColors(),
                    border = PantauComponentDefaults.filterChipBorder(selected),
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("settings_interval_${option.minutes}")
                )
            }
        }
        SwitchSettingRow(
            title = "Hanya Muat Thumbnail saat Wi-Fi",
            subtitle = "Jeda otomatis pratinjau grid saat memakai paket data seluler atau tethering hotspot.",
            checked = state.settings.wifiOnlyThumbnails,
            onCheckedChange = { onEvent(SettingsEvent.SetWifiOnlyThumbnails(it)) },
            tag = "switch_wifi_only_thumbnails"
        )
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
                val selected = state.settings.defaultQuality == quality
                FilterChip(
                    selected = selected,
                    onClick = { onEvent(SettingsEvent.SelectDefaultQuality(quality)) },
                    colors = PantauComponentDefaults.filterChipColors(),
                    border = PantauComponentDefaults.filterChipBorder(selected),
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
                val selected = state.settings.defaultCorridorRadiusMeters == radius
                FilterChip(
                    selected = selected,
                    onClick = { onEvent(SettingsEvent.SelectDefaultCorridorRadius(radius)) },
                    colors = PantauComponentDefaults.filterChipColors(),
                    border = PantauComponentDefaults.filterChipBorder(selected),
                    label = { Text("${radius}m") },
                    modifier = Modifier.testTag("settings_radius_$radius")
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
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
internal fun SwitchSettingRow(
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
            colors = PantauComponentDefaults.switchColors(),
            modifier = Modifier.testTag(tag)
        )
    }
}
