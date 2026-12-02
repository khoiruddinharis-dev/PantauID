package com.pantau.cctv.feature.settings

import com.pantau.cctv.domain.model.StreamProtocol
import com.pantau.cctv.domain.settings.AppSettings
import com.pantau.cctv.domain.settings.AppThemeMode
import com.pantau.cctv.domain.settings.DefaultVideoQuality
import com.pantau.cctv.domain.settings.ThumbnailIntervalOption

data class ManualCameraFormState(
    val name: String = "",
    val city: String = "",
    val province: String = "",
    val streamUrl: String = "",
    val snapshotUrl: String = "",
    val protocol: StreamProtocol = StreamProtocol.HLS,
    val latitudeText: String = "",
    val longitudeText: String = "",
    val refererHeader: String = "",
    val userAgentHeader: String = ""
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val cacheSizeBytes: Long = 0L,
    val formattedCacheSize: String = "0 B",
    val remoteUrlInput: String = AppSettings.DEFAULT_REMOTE_CATALOG_URL,
    val isSyncingCatalog: Boolean = false,
    val isManualDialogOpen: Boolean = false,
    val manualForm: ManualCameraFormState = ManualCameraFormState(),
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestOk: Boolean? = null,
    val statusMessage: String? = null
)

sealed interface SettingsEvent {
    data class SelectThumbnailInterval(val option: ThumbnailIntervalOption) : SettingsEvent
    data class SelectDefaultQuality(val quality: DefaultVideoQuality) : SettingsEvent
    data class SetPauseOnLowBattery(val enabled: Boolean) : SettingsEvent
    data class SetConserveOnMetered(val enabled: Boolean) : SettingsEvent
    data class SetWifiOnlyThumbnails(val enabled: Boolean) : SettingsEvent
    data class SelectDefaultCorridorRadius(val radiusMeters: Int) : SettingsEvent
    data class SelectThemeMode(val mode: AppThemeMode) : SettingsEvent
    data class UpdateRemoteCatalogUrl(val url: String) : SettingsEvent
    data class SetAutoSyncCatalog(val enabled: Boolean) : SettingsEvent
    data object SyncRemoteCatalog : SettingsEvent
    data object OpenManualCameraDialog : SettingsEvent
    data object DismissManualCameraDialog : SettingsEvent
    data class UpdateManualForm(val form: ManualCameraFormState) : SettingsEvent
    data object TestManualCameraConnection : SettingsEvent
    data object SaveManualCamera : SettingsEvent
    data object RefreshCacheSize : SettingsEvent
    data object ClearThumbnailCache : SettingsEvent
    data object DismissStatusMessage : SettingsEvent
}
