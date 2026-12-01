package com.pantau.cctv.domain.grid

/**
 * User-selectable camera grid layout density.
 */
enum class GridDensityMode(val displayLabel: String) {
    AUTO("Auto"),
    COMFORTABLE("Nyaman"),
    COMPACT("Padat")
}

/**
 * Breakpoint categories aligned with WindowSizeClass and Xiaomi Redmi Pad 2 metrics.
 */
enum class ScreenWidthTier(val displayLabel: String) {
    COMPACT("Compact"),
    MEDIUM("Medium"),
    EXPANDED("Expanded"),
    LARGE_EXPANDED("Large Expanded")
}

/**
 * Calculates responsive camera grid column counts without Android UI dependencies.
 */
object AdaptiveGridColumnCalculator {
    const val MEDIUM_BREAKPOINT_DP: Int = 600
    const val EXPANDED_BREAKPOINT_DP: Int = 840
    const val LARGE_EXPANDED_BREAKPOINT_DP: Int = 1200

    /**
     * Maps available container width in dp to a [ScreenWidthTier].
     */
    fun resolveWidthTier(widthDp: Int): ScreenWidthTier {
        require(widthDp >= 0) { "widthDp must be non-negative, got $widthDp" }
        return when {
            widthDp < MEDIUM_BREAKPOINT_DP -> ScreenWidthTier.COMPACT
            widthDp < EXPANDED_BREAKPOINT_DP -> ScreenWidthTier.MEDIUM
            widthDp < LARGE_EXPANDED_BREAKPOINT_DP -> ScreenWidthTier.EXPANDED
            else -> ScreenWidthTier.LARGE_EXPANDED
        }
    }

    /**
     * Computes grid column count for the given [widthDp] and [densityMode].
     */
    fun calculateColumns(
        widthDp: Int,
        densityMode: GridDensityMode
    ): Int {
        val autoColumns = when (resolveWidthTier(widthDp)) {
            ScreenWidthTier.COMPACT -> 2
            ScreenWidthTier.MEDIUM -> 3
            ScreenWidthTier.EXPANDED -> 4
            ScreenWidthTier.LARGE_EXPANDED -> 5
        }
        return when (densityMode) {
            GridDensityMode.AUTO -> autoColumns
            GridDensityMode.COMFORTABLE -> (autoColumns - 1).coerceAtLeast(1)
            GridDensityMode.COMPACT -> autoColumns + 1
        }
    }
}
