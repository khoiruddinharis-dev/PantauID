package com.pantau.cctv.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.sync.CatalogSyncScheduler
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.repository.ManualCameraInput
import com.pantau.cctv.domain.settings.AppSettingsRepository
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UDF ViewModel managing persistent app settings, Wi-Fi-only guard, WorkManager daily catalog sync,
 * cache metrics, remote catalog sync, and manual public camera onboarding.
 */
class SettingsViewModel(
    private val settingsRepository: AppSettingsRepository,
    private val cameraRepository: CameraRepository,
    private val healthChecker: CameraHealthChecker,
    private val thumbnailDiskCache: ThumbnailDiskCache,
    private val thumbnailHarvester: StaggeredSequentialHarvester,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val catalogSyncScheduler: CatalogSyncScheduler? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private var initialUrlHydrated = false

    init {
        viewModelScope.launch(dispatcherProvider.io) {
            refreshCacheMetrics()
            settingsRepository.settings.collect { settings ->
                _uiState.update { current ->
                    val syncedUrl = if (!initialUrlHydrated) {
                        initialUrlHydrated = true
                        settings.remoteCatalogUrl
                    } else if (current.remoteUrlInput.isBlank() && settings.remoteCatalogUrl.isNotBlank()) {
                        settings.remoteCatalogUrl
                    } else {
                        current.remoteUrlInput
                    }
                    current.copy(settings = settings, remoteUrlInput = syncedUrl)
                }
            }
        }
    }

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SelectThumbnailInterval -> updatePref {
                settingsRepository.setThumbnailInterval(event.option)
                "Interval thumbnail: ${event.option.label}"
            }
            is SettingsEvent.SelectDefaultQuality -> updatePref {
                settingsRepository.setDefaultQuality(event.quality)
                "Kualitas default pemutar: ${event.quality.label}"
            }
            is SettingsEvent.SetPauseOnLowBattery -> updatePref {
                settingsRepository.setPauseOnLowBattery(event.enabled)
                if (event.enabled) "Jeda otomatis baterai < 20% aktif" else "Jeda baterai < 20% dimatikan"
            }
            is SettingsEvent.SetConserveOnMetered -> updatePref {
                settingsRepository.setConserveOnMeteredNetwork(event.enabled)
                if (event.enabled) "Mode hemat kuota jaringan metered aktif" else "Mode hemat kuota dimatikan"
            }
            is SettingsEvent.SetWifiOnlyThumbnails -> updatePref {
                settingsRepository.setWifiOnlyThumbnails(event.enabled)
                if (event.enabled) "Hanya muat thumbnail saat Wi-Fi aktif" else "Thumbnail diizinkan di semua jaringan"
            }
            is SettingsEvent.SelectDefaultCorridorRadius -> updatePref {
                settingsRepository.setDefaultCorridorRadiusMeters(event.radiusMeters)
                "Radius koridor default: ${event.radiusMeters}m"
            }
            is SettingsEvent.SelectThemeMode -> updatePref {
                settingsRepository.setThemeMode(event.mode)
                "Tema aplikasi: ${event.mode.label}"
            }
            is SettingsEvent.UpdateRemoteCatalogUrl -> persistRemoteUrlEdit(event.url)
            is SettingsEvent.SetAutoSyncCatalog -> toggleAutoSyncCatalog(event.enabled)
            SettingsEvent.SyncRemoteCatalog -> syncRemoteCatalog()
            SettingsEvent.OpenManualCameraDialog -> _uiState.update {
                it.copy(isManualDialogOpen = true, connectionTestMessage = null, connectionTestOk = null)
            }
            SettingsEvent.DismissManualCameraDialog -> _uiState.update {
                it.copy(isManualDialogOpen = false, connectionTestMessage = null, connectionTestOk = null)
            }
            is SettingsEvent.UpdateManualForm -> _uiState.update { it.copy(manualForm = event.form) }
            SettingsEvent.TestManualCameraConnection -> testManualCamera()
            SettingsEvent.SaveManualCamera -> saveManualCamera()
            SettingsEvent.RefreshCacheSize -> viewModelScope.launch(dispatcherProvider.io) { refreshCacheMetrics() }
            SettingsEvent.ClearThumbnailCache -> clearCache()
            SettingsEvent.DismissStatusMessage -> _uiState.update { it.copy(statusMessage = null) }
        }
    }

    private fun updatePref(action: suspend () -> String) {
        viewModelScope.launch(dispatcherProvider.io) {
            val message = action()
            _uiState.update { it.copy(statusMessage = message) }
        }
    }

    private fun persistRemoteUrlEdit(rawUrl: String) {
        initialUrlHydrated = true
        _uiState.update { it.copy(remoteUrlInput = rawUrl) }
        viewModelScope.launch(dispatcherProvider.io) {
            val trimmed = rawUrl.trim()
            settingsRepository.setRemoteCatalogUrl(trimmed)
            val autoEnabled = _uiState.value.settings.autoSyncCatalogEnabled
            catalogSyncScheduler?.syncSchedule(autoEnabled, trimmed)
        }
    }

    private fun toggleAutoSyncCatalog(enabled: Boolean) {
        val currentUrl = _uiState.value.remoteUrlInput.trim()
        viewModelScope.launch(dispatcherProvider.io) {
            settingsRepository.setRemoteCatalogUrl(currentUrl)
            settingsRepository.setAutoSyncCatalogEnabled(enabled)
            catalogSyncScheduler?.syncSchedule(enabled, currentUrl)
            val message = when {
                !enabled -> "Sinkronisasi otomatis harian dimatikan"
                CatalogSyncScheduler.isAutoSyncEligibleUrl(currentUrl) ->
                    "Sinkronisasi otomatis harian (Wi-Fi) dijadwalkan setiap 24 jam"
                else -> "Aktif: isi URL HTTPS valid agar sinkronisasi otomatis Wi-Fi berjalan"
            }
            _uiState.update { it.copy(statusMessage = message) }
        }
    }

    private fun syncRemoteCatalog() {
        val url = _uiState.value.remoteUrlInput.trim()
        if (_uiState.value.isSyncingCatalog) return
        _uiState.update { it.copy(isSyncingCatalog = true, statusMessage = null) }
        viewModelScope.launch(dispatcherProvider.io) {
            when (val res = cameraRepository.syncFromRemoteUrl(url)) {
                is AppResult.Success -> {
                    settingsRepository.setRemoteCatalogUrl(url)
                    val formattedCount = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(res.value)
                    val summary = "$formattedCount kamera aktif · Berhasil"
                    settingsRepository.recordCatalogSyncStatus(clockMs(), summary)
                    val autoEnabled = _uiState.value.settings.autoSyncCatalogEnabled
                    catalogSyncScheduler?.syncSchedule(autoEnabled, url)
                    _uiState.update {
                        it.copy(
                            isSyncingCatalog = false,
                            statusMessage = "Sinkronisasi katalog berhasil: ${res.value} kamera dimuat"
                        )
                    }
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "Catalog sync failed: ${res.error.message}", res.error.cause)
                    settingsRepository.recordCatalogSyncStatus(clockMs(), "Gagal: ${res.error.message}")
                    _uiState.update {
                        it.copy(isSyncingCatalog = false, statusMessage = res.error.message)
                    }
                }
            }
        }
    }

    private fun testManualCamera() {
        val form = _uiState.value.manualForm
        val url = form.streamUrl.trim().ifBlank { form.snapshotUrl.trim() }
        if (!CameraCatalogParser.isValidHttpUrl(url)) {
            _uiState.update {
                it.copy(connectionTestOk = false, connectionTestMessage = "Masukkan URL HTTP/HTTPS stream atau snapshot yang valid terlebih dahulu.")
            }
            return
        }
        _uiState.update { it.copy(isTestingConnection = true, connectionTestMessage = null) }
        viewModelScope.launch(dispatcherProvider.io) {
            val probeCam = Camera(
                id = "probe-manual",
                name = form.name.ifBlank { "Kamera Uji" },
                city = form.city.ifBlank { "Manual" },
                province = form.province.ifBlank { "Indonesia" },
                streamUrl = form.streamUrl.trim(),
                snapshotUrl = form.snapshotUrl.trim().takeIf { it.isNotEmpty() },
                protocol = form.protocol,
                latitude = 0.0,
                longitude = 0.0,
                refererHeader = form.refererHeader.trim().takeIf { it.isNotEmpty() },
                userAgentHeader = form.userAgentHeader.trim().takeIf { it.isNotEmpty() },
                isFavorite = false,
                isOnline = false,
                lastCheckedAt = null,
                lastWatchedAt = null,
                nativeResolution = null,
                isCustom = true
            )
            val result = healthChecker.check(probeCam)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestOk = result.isOnline,
                    connectionTestMessage = if (result.isOnline) "Koneksi berhasil (HTTP ${result.httpCode ?: 200})"
                    else "Koneksi gagal: ${result.failureReason ?: "Tidak merespons"}"
                )
            }
        }
    }

    private fun saveManualCamera() {
        val form = _uiState.value.manualForm
        val input = ManualCameraInput(
            name = form.name,
            city = form.city,
            province = form.province.ifBlank { form.city },
            streamUrl = form.streamUrl,
            snapshotUrl = form.snapshotUrl.trim().takeIf { it.isNotEmpty() },
            protocol = form.protocol,
            latitude = form.latitudeText.trim().toDoubleOrNull() ?: 0.0,
            longitude = form.longitudeText.trim().toDoubleOrNull() ?: 0.0,
            refererHeader = form.refererHeader.trim().takeIf { it.isNotEmpty() },
            userAgentHeader = form.userAgentHeader.trim().takeIf { it.isNotEmpty() }
        )
        viewModelScope.launch(dispatcherProvider.io) {
            when (val res = cameraRepository.addCustomCamera(input)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isManualDialogOpen = false,
                        manualForm = ManualCameraFormState(),
                        connectionTestMessage = null,
                        connectionTestOk = null,
                        statusMessage = "Kamera '${res.value.name}' ditambahkan ke katalog"
                    )
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(connectionTestOk = false, connectionTestMessage = res.error.message)
                }
            }
        }
    }

    private fun clearCache() {
        viewModelScope.launch(dispatcherProvider.io) {
            thumbnailHarvester.clearDiskCache()
            val updatedBytes = thumbnailDiskCache.getCacheSizeBytes()
            _uiState.update {
                it.copy(cacheSizeBytes = updatedBytes, formattedCacheSize = formatCacheBytes(updatedBytes), statusMessage = "Cache thumbnail berhasil dibersihkan")
            }
        }
    }

    private fun refreshCacheMetrics() {
        val bytes = thumbnailDiskCache.getCacheSizeBytes()
        _uiState.update { it.copy(cacheSizeBytes = bytes, formattedCacheSize = formatCacheBytes(bytes)) }
    }

    companion object {
        private const val TAG = "SettingsViewModel"

        fun formatCacheBytes(bytes: Long): String {
            val safe = bytes.coerceAtLeast(0L)
            return when {
                safe == 0L -> "0 B"
                safe < 1024L -> "$safe B"
                safe < 1024L * 1024L -> "${safe / 1024L} KB"
                else -> String.format(Locale.forLanguageTag("id-ID"), "%.1f MB", safe / (1024.0 * 1024.0))
            }
        }
    }
}
