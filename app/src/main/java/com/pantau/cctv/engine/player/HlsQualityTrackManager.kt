package com.pantau.cctv.engine.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

data class TrackSelectionPlan(
    val isSingleBitrate: Boolean,
    val selectedGroupIndex: Int?,
    val targetTrackIndices: List<Int>,
    val snapshot: StreamQualitySnapshot
)

/**
 * Pure Kotlin track analyzer and Media3 TrackSelectionOverride builder with Anti-Black-Screen guards.
 */
object HlsQualityTrackManager {

    fun buildSelectionPlan(
        videoTracks: List<VideoTrackInfo>,
        requestedTier: QualityTier,
        fallbackHeightHint: Int = 0
    ): TrackSelectionPlan {
        val supported = videoTracks.filter { it.isSupported && it.height > 0 }
        val distinctHeights = supported.map { it.height }.distinct().sorted()
        val selectedTrack = supported.firstOrNull { it.isSelected }
        val activeHeight = selectedTrack?.height
            ?: distinctHeights.lastOrNull()
            ?: fallbackHeightHint.takeIf { it > 0 }

        if (distinctHeights.size <= 1) {
            val singleHeight = distinctHeights.firstOrNull() ?: activeHeight
            val badge = singleHeight?.let { "${it}p · Tunggal" } ?: "Tunggal"
            val options = listOf(
                QualityOptionUi(
                    tier = QualityTier.AUTO,
                    title = QualityTier.AUTO.displayLabel,
                    subtitle = singleHeight?.let { "Mengikuti sumber tunggal (${it}p)" } ?: "Mengikuti sumber",
                    isAvailable = true,
                    isSelected = requestedTier == QualityTier.AUTO
                ),
                QualityOptionUi(
                    tier = QualityTier.HD_720,
                    title = QualityTier.HD_720.displayLabel,
                    subtitle = if (singleHeight != null && singleHeight in 720..1079) {
                        "Aktif (${singleHeight}p tunggal)"
                    } else {
                        "Tidak ada varian terpisah · tetap putar sumber"
                    },
                    isAvailable = singleHeight != null && singleHeight in 720..1079,
                    isSelected = requestedTier == QualityTier.HD_720
                ),
                QualityOptionUi(
                    tier = QualityTier.FULL_HD_1080,
                    title = QualityTier.FULL_HD_1080.displayLabel,
                    subtitle = if (singleHeight != null && singleHeight >= 1080) {
                        "Aktif (${singleHeight}p tunggal)"
                    } else {
                        "Tidak ada varian terpisah · tetap putar sumber"
                    },
                    isAvailable = singleHeight != null && singleHeight >= 1080,
                    isSelected = requestedTier == QualityTier.FULL_HD_1080
                ),
                QualityOptionUi(
                    tier = QualityTier.MAX,
                    title = QualityTier.MAX.displayLabel,
                    subtitle = singleHeight?.let { "Satu varian (${it}p)" } ?: "Varian sumber",
                    isAvailable = true,
                    isSelected = requestedTier == QualityTier.MAX
                )
            )
            return TrackSelectionPlan(
                isSingleBitrate = true,
                selectedGroupIndex = null,
                targetTrackIndices = emptyList(),
                snapshot = StreamQualitySnapshot(
                    selectedTier = requestedTier,
                    options = options,
                    activeResolutionLabel = badge,
                    isSingleBitrate = true
                )
            )
        }

        val minH = distinctHeights.first()
        val maxH = distinctHeights.last()
        val hdHeight = distinctHeights.firstOrNull { it in 720..1079 }
        val fhdHeight = distinctHeights.firstOrNull { it >= 1080 }

        val targetHeight: Int? = when (requestedTier) {
            QualityTier.AUTO -> null
            QualityTier.HD_720 -> hdHeight ?: distinctHeights.firstOrNull { it >= 720 } ?: maxH
            QualityTier.FULL_HD_1080 -> fhdHeight ?: maxH
            QualityTier.MAX -> maxH
        }

        val matchingTracks = if (targetHeight != null) {
            val sameHeight = supported.filter { it.height == targetHeight }
            val chosenGroup = sameHeight.maxByOrNull { it.bitrateBps }?.groupIndex
            if (chosenGroup != null) {
                sameHeight.filter { it.groupIndex == chosenGroup }
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        val badgeLabel = when {
            activeHeight != null && requestedTier == QualityTier.AUTO -> "${activeHeight}p · Auto"
            activeHeight != null -> "${activeHeight}p"
            else -> requestedTier.badgeText
        }

        val options = listOf(
            QualityOptionUi(
                tier = QualityTier.AUTO,
                title = QualityTier.AUTO.displayLabel,
                subtitle = "Adaptif (${minH}p–${maxH}p)",
                isAvailable = true,
                isSelected = requestedTier == QualityTier.AUTO
            ),
            QualityOptionUi(
                tier = QualityTier.HD_720,
                title = QualityTier.HD_720.displayLabel,
                subtitle = if (hdHeight != null) {
                    "Varian ${hdHeight}p tersedia"
                } else {
                    "Dipetakan aman ke ${maxH}p"
                },
                isAvailable = distinctHeights.any { it >= 720 },
                isSelected = requestedTier == QualityTier.HD_720
            ),
            QualityOptionUi(
                tier = QualityTier.FULL_HD_1080,
                title = QualityTier.FULL_HD_1080.displayLabel,
                subtitle = if (fhdHeight != null) {
                    "Varian ${fhdHeight}p tersedia"
                } else {
                    "Maksimal sumber ${maxH}p"
                },
                isAvailable = fhdHeight != null,
                isSelected = requestedTier == QualityTier.FULL_HD_1080
            ),
            QualityOptionUi(
                tier = QualityTier.MAX,
                title = QualityTier.MAX.displayLabel,
                subtitle = "Kunci ke resolusi tertinggi (${maxH}p)",
                isAvailable = true,
                isSelected = requestedTier == QualityTier.MAX
            )
        )

        return TrackSelectionPlan(
            isSingleBitrate = false,
            selectedGroupIndex = matchingTracks.firstOrNull()?.groupIndex,
            targetTrackIndices = matchingTracks.map { it.trackIndex }.distinct(),
            snapshot = StreamQualitySnapshot(
                selectedTier = requestedTier,
                options = options,
                activeResolutionLabel = badgeLabel,
                isSingleBitrate = false
            )
        )
    }

    @OptIn(UnstableApi::class)
    fun extractVideoTracks(tracks: Tracks): List<VideoTrackInfo> {
        val result = mutableListOf<VideoTrackInfo>()
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == C.TRACK_TYPE_VIDEO) {
                for (trackIndex in 0 until group.length) {
                    val format = group.getTrackFormat(trackIndex)
                    result.add(
                        VideoTrackInfo(
                            groupIndex = groupIndex,
                            trackIndex = trackIndex,
                            width = format.width,
                            height = format.height,
                            bitrateBps = format.bitrate,
                            mimeType = format.sampleMimeType,
                            isSupported = group.isTrackSupported(trackIndex),
                            isSelected = group.isTrackSelected(trackIndex)
                        )
                    )
                }
            }
        }
        return result
    }

    @OptIn(UnstableApi::class)
    fun applyTierToPlayer(
        player: ExoPlayer,
        requestedTier: QualityTier,
        fallbackHeightHint: Int = 0
    ): StreamQualitySnapshot {
        val currentTracks = player.currentTracks
        val videoTracks = extractVideoTracks(currentTracks)
        val plan = buildSelectionPlan(
            videoTracks = videoTracks,
            requestedTier = requestedTier,
            fallbackHeightHint = fallbackHeightHint
        )

        val paramsBuilder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setMinVideoSize(0, 0)
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)

        val groupIndex = plan.selectedGroupIndex
        if (!plan.isSingleBitrate &&
            groupIndex != null &&
            plan.targetTrackIndices.isNotEmpty() &&
            groupIndex in currentTracks.groups.indices
        ) {
            val targetMediaGroup = currentTracks.groups[groupIndex].mediaTrackGroup
            paramsBuilder.setOverrideForType(
                TrackSelectionOverride(targetMediaGroup, plan.targetTrackIndices)
            )
        }

        player.trackSelectionParameters = paramsBuilder.build()
        return plan.snapshot
    }

    fun inspectCurrentTracks(
        player: ExoPlayer,
        requestedTier: QualityTier,
        fallbackHeightHint: Int = 0
    ): StreamQualitySnapshot {
        val videoTracks = extractVideoTracks(player.currentTracks)
        return buildSelectionPlan(
            videoTracks = videoTracks,
            requestedTier = requestedTier,
            fallbackHeightHint = fallbackHeightHint
        ).snapshot
    }
}
