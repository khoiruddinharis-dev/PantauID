package com.pantau.cctv.engine.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsQualityTrackManagerTest {

    @Test
    fun multiBitrateStreamMapsAutoHd720FullHdAndMaxCorrectly() {
        val tracks = listOf(
            VideoTrackInfo(0, 0, 640, 360, 800_000, "video/avc", isSupported = true, isSelected = false),
            VideoTrackInfo(0, 1, 1280, 720, 2_400_000, "video/avc", isSupported = true, isSelected = true),
            VideoTrackInfo(0, 2, 1920, 1080, 5_000_000, "video/avc", isSupported = true, isSelected = false)
        )

        val autoPlan = HlsQualityTrackManager.buildSelectionPlan(tracks, QualityTier.AUTO)
        assertFalse(autoPlan.isSingleBitrate)
        assertNull(autoPlan.selectedGroupIndex)
        assertTrue(autoPlan.targetTrackIndices.isEmpty())
        assertEquals("720p · Auto", autoPlan.snapshot.activeResolutionLabel)
        assertTrue(autoPlan.snapshot.options.first { it.tier == QualityTier.HD_720 }.isAvailable)
        assertTrue(autoPlan.snapshot.options.first { it.tier == QualityTier.FULL_HD_1080 }.isAvailable)

        val hdPlan = HlsQualityTrackManager.buildSelectionPlan(tracks, QualityTier.HD_720)
        assertEquals(0, hdPlan.selectedGroupIndex)
        assertEquals(listOf(1), hdPlan.targetTrackIndices)
        assertTrue(hdPlan.snapshot.options.first { it.tier == QualityTier.HD_720 }.isSelected)

        val fhdPlan = HlsQualityTrackManager.buildSelectionPlan(tracks, QualityTier.FULL_HD_1080)
        assertEquals(listOf(2), fhdPlan.targetTrackIndices)
        assertTrue(fhdPlan.snapshot.options.first { it.tier == QualityTier.FULL_HD_1080 }.isSelected)

        val maxPlan = HlsQualityTrackManager.buildSelectionPlan(tracks, QualityTier.MAX)
        assertEquals(listOf(2), maxPlan.targetTrackIndices)
        assertEquals("Kunci ke resolusi tertinggi (1080p)", maxPlan.snapshot.options.first { it.tier == QualityTier.MAX }.subtitle)
    }

    @Test
    fun multiBitrateWithout1080pSafelyFallsBackToHighestWithoutBlocking() {
        val tracks = listOf(
            VideoTrackInfo(0, 0, 640, 360, 800_000, "video/avc", isSupported = true, isSelected = false),
            VideoTrackInfo(0, 1, 1280, 720, 2_400_000, "video/avc", isSupported = true, isSelected = true)
        )

        val fhdPlan = HlsQualityTrackManager.buildSelectionPlan(tracks, QualityTier.FULL_HD_1080)
        assertFalse(fhdPlan.isSingleBitrate)
        // Must fall back cleanly to 720p instead of returning empty or setting invalid minVideoHeight
        assertEquals(listOf(1), fhdPlan.targetTrackIndices)
        assertFalse(fhdPlan.snapshot.options.first { it.tier == QualityTier.FULL_HD_1080 }.isAvailable)
        assertEquals("Maksimal sumber 720p", fhdPlan.snapshot.options.first { it.tier == QualityTier.FULL_HD_1080 }.subtitle)
    }

    @Test
    fun singleBitrate480pDoesNotBlockPlaybackAndShowsTunggalLabel() {
        val single480Tracks = listOf(
            VideoTrackInfo(0, 0, 854, 480, 1_100_000, "video/avc", isSupported = true, isSelected = true)
        )

        QualityTier.entries.forEach { tier ->
            val plan = HlsQualityTrackManager.buildSelectionPlan(single480Tracks, tier)
            assertTrue("Expected single-bitrate flag for $tier", plan.isSingleBitrate)
            assertTrue("Never lock overrides on single-bitrate ($tier)", plan.targetTrackIndices.isEmpty())
            assertEquals("480p · Tunggal", plan.snapshot.activeResolutionLabel)
            assertFalse(plan.snapshot.options.first { it.tier == QualityTier.HD_720 }.isAvailable)
            assertFalse(plan.snapshot.options.first { it.tier == QualityTier.FULL_HD_1080 }.isAvailable)
        }
    }

    @Test
    fun singleBitrate720pWithZeroTrackHeightUsesFallbackHintTransparently() {
        val unparsedTracks = listOf(
            VideoTrackInfo(0, 0, -1, -1, -1, "video/avc", isSupported = true, isSelected = true)
        )
        val plan = HlsQualityTrackManager.buildSelectionPlan(
            videoTracks = unparsedTracks,
            requestedTier = QualityTier.AUTO,
            fallbackHeightHint = 720
        )
        assertTrue(plan.isSingleBitrate)
        assertTrue(plan.targetTrackIndices.isEmpty())
        assertEquals("720p · Tunggal", plan.snapshot.activeResolutionLabel)
    }
}
