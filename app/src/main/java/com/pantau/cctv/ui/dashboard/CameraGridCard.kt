package com.pantau.cctv.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.pantau.cctv.core.location.DistanceFormatter
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.engine.thumbnail.ThumbnailEntry
import com.pantau.cctv.engine.thumbnail.ThumbnailStatus
import com.pantau.cctv.ui.theme.LocalPantauStatusColors

/**
 * 16:9 static-thumbnail camera card powered strictly by cached WebP files via Coil.
 */
@Composable
fun CameraGridCard(
    camera: Camera,
    thumbnail: ThumbnailEntry?,
    onCardClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    distanceMeters: Double? = null
) {
    val statusColors = LocalPantauStatusColors.current
    val compactRes = TimeLabelFormatter.formatCompactResolution(camera.nativeResolution)
    val kmBadge = if (camera.category == CameraCategory.TOLL) camera.formattedKmBadge() else null
    val freshnessLabel = when (thumbnail?.status) {
        ThumbnailStatus.READY -> TimeLabelFormatter.formatRelativeAge(
            updatedAtEpochMs = thumbnail.updatedAtEpochMs,
            nowMs = System.currentTimeMillis()
        )
        ThumbnailStatus.REFRESHING -> "Memperbarui..."
        ThumbnailStatus.ERROR -> "Pratinjau tertunda"
        else -> "Dalam antrean"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onCardClick)
            .testTag("camera_card_${camera.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(statusColors.cardCanvas)
            ) {
                val imagePath = thumbnail?.filePath
                if (imagePath != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data("file://$imagePath")
                            .crossfade(true)
                            .build(),
                        contentDescription = camera.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    ThumbnailShimmerPlaceholder(isError = thumbnail?.status == ThumbnailStatus.ERROR)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.42f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.52f)
                                )
                            )
                        )
                )

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (camera.isOnline) statusColors.online else statusColors.offline)
                        )
                        Text(
                            text = if (camera.isOnline) "Online" else "Offline",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("favorite_btn_${camera.id}")
                    ) {
                        Icon(
                            imageVector = if (camera.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Favorit ${camera.name}",
                            tint = if (camera.isFavorite) statusColors.starGold else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onCardClick,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("expand_btn_${camera.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Perbesar ${camera.name}",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = freshnessLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                if (kmBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColors.tollAccent.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .testTag("km_badge_${camera.id}")
                    ) {
                        Text(
                            text = kmBadge,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    text = camera.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val regionText = if (camera.category == CameraCategory.TOLL && !camera.tollRoadName.isNullOrBlank()) {
                        "${camera.tollRoadName} · ${camera.city}"
                    } else {
                        camera.city
                    }
                    Text(
                        text = regionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (distanceMeters != null) {
                            MetaBadge(
                                text = DistanceFormatter.formatBadge(distanceMeters),
                                modifier = Modifier.testTag("distance_badge_${camera.id}")
                            )
                        }
                        if (camera.category == CameraCategory.TOLL) {
                            MetaBadge(
                                text = "TOL",
                                containerColor = statusColors.tollBadgeContainer,
                                contentColor = statusColors.tollBadgeContent
                            )
                        }
                        MetaBadge(text = camera.protocol.name)
                        if (compactRes != null) {
                            MetaBadge(text = compactRes)
                        }
                    }
                }
            }
        }
    }
}
