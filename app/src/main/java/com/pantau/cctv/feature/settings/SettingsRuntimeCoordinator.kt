package com.pantau.cctv.feature.settings

import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.core.sync.CatalogSyncScheduler
import com.pantau.cctv.domain.settings.AppSettings
import com.pantau.cctv.domain.settings.AppSettingsRepository
import com.pantau.cctv.domain.settings.DefaultVideoQuality
import com.pantau.cctv.domain.settings.ThumbnailIntervalOption
import com.pantau.cctv.engine.player.QualityTier
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Synchronizes reactive [AppSettings] from DataStore with harvester TTL, power guard (including Wi-Fi-only),
 * default video quality, default corridor radius, app theme, and WorkManager daily catalog sync.
 */
class SettingsRuntimeCoordinator(
    private val settingsRepository: AppSettingsRepository,
    private val powerGuard: DevicePowerGuard,
    private val thumbnailDiskCache: ThumbnailDiskCache,
    private val thumbnailHarvester: StaggeredSequentialHarvester,
    private val dispatcherProvider: DispatcherProvider,
    private val catalogSyncScheduler: CatalogSyncScheduler? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.io)
    private var watcherJob: Job? = null
    private var lastSyncedScheduleConfig: Pair<Boolean, String>? = null

    private val _currentSettings = MutableStateFlow(AppSettings())
    val currentSettings: StateFlow<AppSettings> = _currentSettings.asStateFlow()

    fun start() {
        if (watcherJob != null) return
        watcherJob = scope.launch {
            settingsRepository.settings.collect { settings ->
                _currentSettings.value = settings
                applyToSubsystems(settings)
            }
        }
    }

    fun currentDefaultQualityTier(): QualityTier =
        mapQualityTier(_currentSettings.value.defaultQuality)

    fun currentDefaultCorridorRadius(): Int =
        _currentSettings.value.defaultCorridorRadiusMeters

    fun shutdown() {
        scope.cancel()
    }

    private fun applyToSubsystems(settings: AppSettings) {
        val manualOnly = settings.thumbnailInterval == ThumbnailIntervalOption.MANUAL_ONLY
        if (!manualOnly && settings.thumbnailInterval.minutes > 0) {
            thumbnailDiskCache.setTtlMinutes(settings.thumbnailInterval.minutes)
        }
        powerGuard.updateSettingsPolicy(
            pauseOnLowBattery = settings.pauseOnLowBattery,
            conserveOnMetered = settings.conserveOnMeteredNetwork,
            manualOnlyMode = manualOnly,
            wifiOnlyThumbnails = settings.wifiOnlyThumbnails
        )
        val nextScheduleKey = settings.autoSyncCatalogEnabled to settings.remoteCatalogUrl.trim()
        if (nextScheduleKey != lastSyncedScheduleConfig) {
            lastSyncedScheduleConfig = nextScheduleKey
            catalogSyncScheduler?.syncSchedule(settings.autoSyncCatalogEnabled, settings.remoteCatalogUrl)
        }
        if (!manualOnly) {
            thumbnailHarvester.requestWake()
        }
    }

    companion object {
        fun mapQualityTier(quality: DefaultVideoQuality): QualityTier = when (quality) {
            DefaultVideoQuality.AUTO -> QualityTier.AUTO
            DefaultVideoQuality.HD_720 -> QualityTier.HD_720
            DefaultVideoQuality.FULL_HD_1080 -> QualityTier.FULL_HD_1080
            DefaultVideoQuality.MAX -> QualityTier.MAX
        }
    }
}
