package com.pantau.cctv.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pantau.cctv.domain.settings.AppThemeMode
import com.pantau.cctv.ui.theme.PantauComponentDefaults
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SyncTimestampFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.forLanguageTag("id-ID"))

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
            placeholder = { Text("https://raw.githubusercontent.com/.../pantauid_catalog_v2.json") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = PantauComponentDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_remote_catalog_input")
        )
        SwitchSettingRow(
            title = "Sinkronisasi Otomatis Harian (Wi-Fi)",
            subtitle = "Perbarui katalog otomatis tiap 24 jam saat terhubung Wi-Fi non-metered dan baterai sehat.",
            checked = state.settings.autoSyncCatalogEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetAutoSyncCatalog(it)) },
            tag = "switch_auto_sync_catalog"
        )
        val lastEpoch = state.settings.lastCatalogSyncEpochMs
        val lastSummary = state.settings.lastCatalogSyncSummary
        val statusText = when {
            lastEpoch != null && !lastSummary.isNullOrBlank() -> {
                val formattedDate = SyncTimestampFormatter.format(
                    Instant.ofEpochMilli(lastEpoch).atZone(ZoneId.systemDefault())
                )
                "Terakhir disinkronkan: $formattedDate — $lastSummary"
            }
            !lastSummary.isNullOrBlank() -> "Terakhir disinkronkan: $lastSummary"
            else -> "Terakhir disinkronkan: Belum pernah disinkronkan dari URL eksternal"
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("settings_last_sync_status")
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
                Text("Sinkronkan Sekarang")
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
                val selected = state.settings.themeMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onEvent(SettingsEvent.SelectThemeMode(mode)) },
                    colors = PantauComponentDefaults.filterChipColors(),
                    border = PantauComponentDefaults.filterChipBorder(selected),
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
