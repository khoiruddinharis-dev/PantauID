package com.pantau.cctv.ui.shell

import com.pantau.cctv.domain.grid.GridDensityMode
import com.pantau.cctv.ui.navigation.PantauNavTab

/**
 * Quick action buttons in the floating top-bar capsule.
 */
enum class QuickShortcutAction(
    val title: String,
    val description: String
) {
    ROUTE_MAP(
        title = "Peta Rute",
        description = "Peta koridor rute open-source (MapLibre + OSRM) disiapkan pada Fase 5."
    ),
    HISTORY(
        title = "Riwayat",
        description = "Riwayat rute harian tersimpan (Saved Commutes) dan kamera terakhir aktif pada Fase 5."
    ),
    HEALTH(
        title = "Kesehatan Kamera",
        description = "Pemeriksaan status HTTP & Auto-Hide kamera offline aktif pada Fase 3."
    )
}

/**
 * Immutable UI state for the Phase 0 adaptive application shell.
 */
data class AdaptiveShellState(
    val selectedTab: PantauNavTab = PantauNavTab.MONITOR,
    val densityMode: GridDensityMode = GridDensityMode.AUTO,
    val activeShortcut: QuickShortcutAction? = null,
    val greetingText: String = "Selamat Pagi",
    val formattedClock: String = "00:00:00",
    val cameraCount: Int = 0,
    val regionCount: Int = 0
)

/**
 * User-driven events handled by [AdaptiveShellViewModel].
 */
sealed interface AdaptiveShellEvent {
    data class SelectTab(val tab: PantauNavTab) : AdaptiveShellEvent
    data class SelectDensityMode(val mode: GridDensityMode) : AdaptiveShellEvent
    data class OpenShortcut(val action: QuickShortcutAction) : AdaptiveShellEvent
    data object DismissShortcut : AdaptiveShellEvent
}
