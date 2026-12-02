package com.pantau.cctv.domain.settings

import kotlinx.coroutines.flow.Flow

enum class ThumbnailIntervalOption(
    val minutes: Int,
    val label: String
) {
    THREE_MINUTES(3, "3 menit"),
    FOUR_MINUTES(4, "4 menit"),
    FIVE_MINUTES(5, "5 menit"),
    MANUAL_ONLY(0, "Manual saja");

    companion object {
        fun fromMinutes(minutes: Int): ThumbnailIntervalOption {
            return entries.firstOrNull { it.minutes == minutes } ?: FOUR_MINUTES
        }
    }
}

enum class DefaultVideoQuality(val label: String) {
    AUTO("Auto"),
    HD_720("HD (720p)"),
    FULL_HD_1080("Full HD (1080p+)"),
    MAX("Tertinggi (Max)");

    companion object {
        fun fromStoredName(raw: String?): DefaultVideoQuality {
            return entries.firstOrNull { it.name == raw } ?: AUTO
        }
    }
}

enum class AppThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Terang"),
    DARK("Gelap");

    companion object {
        fun fromStoredName(raw: String?): AppThemeMode {
            return entries.firstOrNull { it.name == raw } ?: LIGHT
        }
    }
}

data class AppSettings(
    val thumbnailInterval: ThumbnailIntervalOption = ThumbnailIntervalOption.FOUR_MINUTES,
    val defaultQuality: DefaultVideoQuality = DefaultVideoQuality.AUTO,
    val pauseOnLowBattery: Boolean = true,
    val conserveOnMeteredNetwork: Boolean = true,
    val wifiOnlyThumbnails: Boolean = false,
    val defaultCorridorRadiusMeters: Int = 200,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val remoteCatalogUrl: String = DEFAULT_REMOTE_CATALOG_URL,
    val autoSyncCatalogEnabled: Boolean = true,
    val lastCatalogSyncEpochMs: Long? = null,
    val lastCatalogSyncSummary: String? = null
) {
    companion object {
        const val DEFAULT_REMOTE_CATALOG_URL =
            "https://raw.githubusercontent.com/khoiruddinharis-dev/PantauID/main/docs/catalog/pantauid_catalog_v2.json"
    }
}

interface AppSettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setThumbnailInterval(option: ThumbnailIntervalOption)
    suspend fun setDefaultQuality(quality: DefaultVideoQuality)
    suspend fun setPauseOnLowBattery(enabled: Boolean)
    suspend fun setConserveOnMeteredNetwork(enabled: Boolean)
    suspend fun setWifiOnlyThumbnails(enabled: Boolean)
    suspend fun setDefaultCorridorRadiusMeters(radiusMeters: Int)
    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setRemoteCatalogUrl(url: String)
    suspend fun setAutoSyncCatalogEnabled(enabled: Boolean)
    suspend fun recordCatalogSyncStatus(epochMs: Long, summary: String)
}
