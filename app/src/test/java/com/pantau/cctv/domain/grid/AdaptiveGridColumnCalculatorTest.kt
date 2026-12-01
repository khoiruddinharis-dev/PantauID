package com.pantau.cctv.domain.grid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AdaptiveGridColumnCalculatorTest {

    @Test
    fun resolveWidthTierMatchesWindowSizeClassBreakpoints() {
        assertEquals(ScreenWidthTier.COMPACT, AdaptiveGridColumnCalculator.resolveWidthTier(0))
        assertEquals(ScreenWidthTier.COMPACT, AdaptiveGridColumnCalculator.resolveWidthTier(360))
        assertEquals(ScreenWidthTier.COMPACT, AdaptiveGridColumnCalculator.resolveWidthTier(599))

        assertEquals(ScreenWidthTier.MEDIUM, AdaptiveGridColumnCalculator.resolveWidthTier(600))
        assertEquals(ScreenWidthTier.MEDIUM, AdaptiveGridColumnCalculator.resolveWidthTier(768))
        assertEquals(ScreenWidthTier.MEDIUM, AdaptiveGridColumnCalculator.resolveWidthTier(839))

        assertEquals(ScreenWidthTier.EXPANDED, AdaptiveGridColumnCalculator.resolveWidthTier(840))
        assertEquals(ScreenWidthTier.EXPANDED, AdaptiveGridColumnCalculator.resolveWidthTier(1160))
        assertEquals(ScreenWidthTier.EXPANDED, AdaptiveGridColumnCalculator.resolveWidthTier(1199))

        assertEquals(ScreenWidthTier.LARGE_EXPANDED, AdaptiveGridColumnCalculator.resolveWidthTier(1200))
        assertEquals(ScreenWidthTier.LARGE_EXPANDED, AdaptiveGridColumnCalculator.resolveWidthTier(1440))
    }

    @Test
    fun autoDensityReturnsExpectedColumnsForPhoneAndRedmiPad2() {
        // Phone portrait (< 600 dp) -> 2 columns
        assertEquals(2, AdaptiveGridColumnCalculator.calculateColumns(390, GridDensityMode.AUTO))
        // Redmi Pad 2 portrait (600 - 839 dp) -> 3 columns
        assertEquals(3, AdaptiveGridColumnCalculator.calculateColumns(768, GridDensityMode.AUTO))
        // Redmi Pad 2 landscape (840 - 1199 dp) -> 4 columns
        assertEquals(4, AdaptiveGridColumnCalculator.calculateColumns(1160, GridDensityMode.AUTO))
        // Wide landscape (>= 1200 dp) -> 5 columns
        assertEquals(5, AdaptiveGridColumnCalculator.calculateColumns(1280, GridDensityMode.AUTO))
    }

    @Test
    fun manualDensityAdjustsColumnsAcrossAllWidthTiers() {
        assertEquals(1, AdaptiveGridColumnCalculator.calculateColumns(411, GridDensityMode.COMFORTABLE))
        assertEquals(3, AdaptiveGridColumnCalculator.calculateColumns(411, GridDensityMode.COMPACT))

        assertEquals(2, AdaptiveGridColumnCalculator.calculateColumns(768, GridDensityMode.COMFORTABLE))
        assertEquals(4, AdaptiveGridColumnCalculator.calculateColumns(768, GridDensityMode.COMPACT))

        assertEquals(3, AdaptiveGridColumnCalculator.calculateColumns(1100, GridDensityMode.COMFORTABLE))
        assertEquals(5, AdaptiveGridColumnCalculator.calculateColumns(1100, GridDensityMode.COMPACT))

        assertEquals(4, AdaptiveGridColumnCalculator.calculateColumns(1280, GridDensityMode.COMFORTABLE))
        assertEquals(6, AdaptiveGridColumnCalculator.calculateColumns(1280, GridDensityMode.COMPACT))
    }

    @Test
    fun negativeWidthThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException::class.java) {
            AdaptiveGridColumnCalculator.calculateColumns(-1, GridDensityMode.AUTO)
        }
    }
}
