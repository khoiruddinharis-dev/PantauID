package com.pantau.cctv.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.ui.theme.PantauComponentDefaults

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManualCameraDialog(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit
) {
    val form = state.manualForm
    AlertDialog(
        onDismissRequest = { onEvent(SettingsEvent.DismissManualCameraDialog) },
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("dialog_manual_camera"),
        title = { Text("Tambah Kamera Publik Manual") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { onEvent(SettingsEvent.UpdateManualForm(form.copy(name = it))) },
                    label = { Text("Nama Titik / Simpang *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_cam_name")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = form.city,
                        onValueChange = { onEvent(SettingsEvent.UpdateManualForm(form.copy(city = it))) },
                        label = { Text("Kota *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("manual_cam_city")
                    )
                    OutlinedTextField(
                        value = form.province,
                        onValueChange = { onEvent(SettingsEvent.UpdateManualForm(form.copy(province = it))) },
                        label = { Text("Provinsi") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = form.streamUrl,
                    onValueChange = { onEvent(SettingsEvent.UpdateManualForm(form.copy(streamUrl = it))) },
                    label = { Text("URL Stream / HLS (.m3u8) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_cam_url")
                )
                OutlinedTextField(
                    value = form.snapshotUrl,
                    onValueChange = { onEvent(SettingsEvent.UpdateManualForm(form.copy(snapshotUrl = it))) },
                    label = { Text("URL Snapshot (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Protokol", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StreamProtocol.entries.forEach { proto ->
                        val selected = form.protocol == proto
                        FilterChip(
                            selected = selected,
                            onClick = { onEvent(SettingsEvent.UpdateManualForm(form.copy(protocol = proto))) },
                            colors = PantauComponentDefaults.filterChipColors(),
                            border = PantauComponentDefaults.filterChipBorder(selected),
                            label = { Text(proto.name) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = form.latitudeText,
                        onValueChange = { onEvent(SettingsEvent.UpdateManualForm(form.copy(latitudeText = it))) },
                        label = { Text("Latitude (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = form.longitudeText,
                        onValueChange = { onEvent(SettingsEvent.UpdateManualForm(form.copy(longitudeText = it))) },
                        label = { Text("Longitude (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = form.refererHeader,
                    onValueChange = { onEvent(SettingsEvent.UpdateManualForm(form.copy(refererHeader = it))) },
                    label = { Text("Header Referer (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onEvent(SettingsEvent.TestManualCameraConnection) },
                    enabled = !state.isTestingConnection,
                    modifier = Modifier.fillMaxWidth().testTag("btn_test_manual_connection")
                ) {
                    if (state.isTestingConnection) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Uji Koneksi")
                }
                val testMsg = state.connectionTestMessage
                if (testMsg != null) {
                    val container = if (state.connectionTestOk == true) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = container, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = testMsg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp).testTag("manual_cam_test_result")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onEvent(SettingsEvent.SaveManualCamera) },
                modifier = Modifier.testTag("btn_save_manual_camera")
            ) {
                Text("Simpan Kamera")
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(SettingsEvent.DismissManualCameraDialog) }) {
                Text("Batal")
            }
        }
    )
}
