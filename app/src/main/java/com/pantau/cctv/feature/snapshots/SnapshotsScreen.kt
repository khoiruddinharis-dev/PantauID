package com.pantau.cctv.feature.snapshots

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.pantau.cctv.domain.model.SnapshotRecord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SnapshotsScreen(
    state: SnapshotsUiState,
    columns: Int,
    onEvent: (SnapshotsEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns.coerceAtLeast(1)),
        modifier = modifier
            .fillMaxSize()
            .testTag("snapshots_screen"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Jepretan",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.testTag("snapshots_title")
                )
                Text(
                    text = "${state.snapshots.size} tangkapan tersimpan di Pictures/PantauID",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("snapshots_count_label")
                )
                state.statusMessage?.let { msg ->
                    TextButton(onClick = { onEvent(SnapshotsEvent.DismissStatusMessage) }) {
                        Text(msg)
                    }
                }
            }
        }

        if (state.snapshots.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptySnapshotsCard()
            }
        } else {
            items(state.snapshots, key = { it.id }) { record ->
                SnapshotCard(
                    record = record,
                    onClick = { onEvent(SnapshotsEvent.OpenPreview(record)) },
                    onShare = { launchShareSnapshot(context, record) },
                    onDelete = { onEvent(SnapshotsEvent.DeleteSnapshot(record)) }
                )
            }
        }
    }

    val preview = state.selectedPreview
    if (preview != null) {
        SnapshotPreviewDialog(
            record = preview,
            onShare = { launchShareSnapshot(context, preview) },
            onDelete = { onEvent(SnapshotsEvent.DeleteSnapshot(preview)) },
            onDismiss = { onEvent(SnapshotsEvent.DismissPreview) }
        )
    }
}

@Composable
private fun SnapshotCard(
    record: SnapshotRecord,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("snapshot_card_${record.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(record.contentUri)
                        .crossfade(true)
                        .build(),
                    contentDescription = record.cameraName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.cameraName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${record.city} · ${formatSnapshotTime(record.capturedAt)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("snapshot_share_${record.id}")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Bagikan")
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("snapshot_delete_${record.id}")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus")
                }
            }
        }
    }
}

@Composable
private fun SnapshotPreviewDialog(
    record: SnapshotRecord,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(record.cameraName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                ) {
                    AsyncImage(
                        model = record.contentUri,
                        contentDescription = record.cameraName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text("${record.city} · ${formatSnapshotTime(record.capturedAt)}")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onShare) { Text("Bagikan") }
                TextButton(onClick = onDelete) { Text("Hapus") }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun EmptySnapshotsCard() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("snapshots_empty_card")
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.PhotoCamera,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Belum ada jepretan tersimpan.",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Buka pemutar video kamera mana saja lalu ketuk tombol Jepretan untuk menyimpan tangkapan ber-watermark.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatSnapshotTime(epochMs: Long): String {
    val fmt = DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.forLanguageTag("id-ID"))
    return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(fmt)
}

private fun launchShareSnapshot(context: Context, record: SnapshotRecord) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, Uri.parse(record.contentUri))
        putExtra(Intent.EXTRA_SUBJECT, "PantauID · ${record.cameraName}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Bagikan Jepretan"))
    } catch (_: ActivityNotFoundException) {
        android.widget.Toast.makeText(
            context,
            "Tidak ada aplikasi yang dapat membagikan gambar.",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }
}
