package com.pantau.cctv.feature.maproute

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pantau.cctv.core.geo.CorridorMatchedCamera
import com.pantau.cctv.core.location.DistanceFormatter
import com.pantau.cctv.domain.model.CameraCategory
import com.pantau.cctv.ui.theme.LocalPantauStatusColors

@Composable
internal fun CorridorCameraItemCard(
    matched: CorridorMatchedCamera,
    onClick: () -> Unit
) {
    val statusColors = LocalPantauStatusColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("corridor_item_${matched.orderIndex}_${matched.camera.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(statusColors.online),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = matched.orderIndex.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = matched.camera.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val distAlong = DistanceFormatter.formatBadge(matched.distanceAlongRouteMeters)
                val distFrom = matched.distanceFromRouteMeters.toInt()
                Text(
                    text = "KM rute $distAlong · ${distFrom}m dari jalur",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (matched.camera.category == CameraCategory.TOLL) {
                    val kmLabel = matched.camera.formattedKmBadge() ?: matched.camera.tollRoadName ?: "Tol Jawa"
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusColors.tollBadgeContainer,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .testTag("corridor_toll_badge_${matched.camera.id}")
                    ) {
                        Text(
                            text = "TOL · $kmLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColors.tollBadgeContent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Rounded.PlayCircle,
                contentDescription = "Putar CCTV",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
