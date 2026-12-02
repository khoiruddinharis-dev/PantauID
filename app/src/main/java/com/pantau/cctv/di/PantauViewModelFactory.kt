package com.pantau.cctv.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.pantau.cctv.feature.maproute.MapRouteViewModel
import com.pantau.cctv.feature.player.PlayerViewModel
import com.pantau.cctv.feature.settings.SettingsViewModel
import com.pantau.cctv.feature.snapshots.SnapshotsViewModel
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import com.pantau.cctv.ui.shell.AdaptiveShellViewModel

/**
 * ViewModel factory wired through [AppContainer] for deterministic testability.
 */
class PantauViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(AdaptiveShellViewModel::class.java) -> AdaptiveShellViewModel(
                dispatcherProvider = container.dispatcherProvider,
                logger = container.logger,
                cameraRepository = container.cameraRepository
            ) as T
            modelClass.isAssignableFrom(DashboardViewModel::class.java) -> DashboardViewModel(
                cameraRepository = container.cameraRepository,
                harvester = container.thumbnailHarvester,
                powerGuard = container.devicePowerGuard,
                locationRegionProvider = container.locationRegionProvider,
                dispatcherProvider = container.dispatcherProvider,
                logger = container.logger,
                routingRepository = container.routingRepository
            ) as T
            modelClass.isAssignableFrom(PlayerViewModel::class.java) -> PlayerViewModel(
                playerController = container.playerController,
                cameraRepository = container.cameraRepository,
                snapshotCapturer = container.snapshotCapturer,
                harvesterSuspendedFlow = container.thumbnailHarvester.playerSuspended,
                dispatcherProvider = container.dispatcherProvider,
                logger = container.logger,
                defaultQualityProvider = { container.settingsCoordinator.currentDefaultQualityTier() }
            ) as T
            modelClass.isAssignableFrom(SnapshotsViewModel::class.java) -> SnapshotsViewModel(
                snapshotRepository = container.snapshotRepository,
                dispatcherProvider = container.dispatcherProvider,
                logger = container.logger
            ) as T
            modelClass.isAssignableFrom(MapRouteViewModel::class.java) -> MapRouteViewModel(
                cameraRepository = container.cameraRepository,
                routingRepository = container.routingRepository,
                locationRegionProvider = container.locationRegionProvider,
                dispatcherProvider = container.dispatcherProvider,
                logger = container.logger,
                settingsFlow = container.appSettingsRepository.settings,
                playerController = container.playerController
            ) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                settingsRepository = container.appSettingsRepository,
                cameraRepository = container.cameraRepository,
                healthChecker = container.healthChecker,
                thumbnailDiskCache = container.thumbnailDiskCache,
                thumbnailHarvester = container.thumbnailHarvester,
                dispatcherProvider = container.dispatcherProvider,
                logger = container.logger,
                catalogSyncScheduler = container.catalogSyncScheduler
            ) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
