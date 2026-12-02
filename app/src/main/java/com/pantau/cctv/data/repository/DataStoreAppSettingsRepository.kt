package com.pantau.cctv.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.pantau.cctv.data.local.pantauSettingsDataStore
import com.pantau.cctv.domain.settings.AppSettings
import com.pantau.cctv.domain.settings.AppSettingsRepository
import com.pantau.cctv.domain.settings.AppThemeMode
import com.pantau.cctv.domain.settings.DefaultVideoQuality
import com.pantau.cctv.domain.settings.ThumbnailIntervalOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Persistent Preferences DataStore implementation of [AppSettingsRepository].
 */
class DataStoreAppSettingsRepository(
    context: Context
) : AppSettingsRepository {

    private val dataStore = context.applicationContext.pantauSettingsDataStore

    override val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        val storedUrl = prefs[KEY_REMOTE_CATALOG_URL]
        val remoteUrl = if (storedUrl.isNullOrBlank()) {
            AppSettings.DEFAULT_REMOTE_CATALOG_URL
        } else {
            storedUrl
        }
        AppSettings(
            thumbnailInterval = ThumbnailIntervalOption.fromMinutes(
                prefs[KEY_HARVESTER_INTERVAL_MIN] ?: ThumbnailIntervalOption.FOUR_MINUTES.minutes
            ),
            defaultQuality = DefaultVideoQuality.fromStoredName(prefs[KEY_DEFAULT_QUALITY]),
            pauseOnLowBattery = prefs[KEY_PAUSE_LOW_BATTERY] ?: true,
            conserveOnMeteredNetwork = prefs[KEY_CONSERVE_METERED] ?: true,
            wifiOnlyThumbnails = prefs[KEY_WIFI_ONLY_THUMBNAILS] ?: false,
            defaultCorridorRadiusMeters = normalizeRadius(
                prefs[KEY_DEFAULT_CORRIDOR_RADIUS] ?: DEFAULT_RADIUS_METERS
            ),
            themeMode = AppThemeMode.fromStoredName(prefs[KEY_THEME_MODE]),
            remoteCatalogUrl = remoteUrl,
            autoSyncCatalogEnabled = prefs[KEY_AUTO_SYNC_ENABLED] ?: true,
            lastCatalogSyncEpochMs = prefs[KEY_LAST_SYNC_EPOCH_MS],
            lastCatalogSyncSummary = prefs[KEY_LAST_SYNC_SUMMARY]
        )
    }

    override suspend fun setThumbnailInterval(option: ThumbnailIntervalOption) {
        dataStore.edit { it[KEY_HARVESTER_INTERVAL_MIN] = option.minutes }
    }

    override suspend fun setDefaultQuality(quality: DefaultVideoQuality) {
        dataStore.edit { it[KEY_DEFAULT_QUALITY] = quality.name }
    }

    override suspend fun setPauseOnLowBattery(enabled: Boolean) {
        dataStore.edit { it[KEY_PAUSE_LOW_BATTERY] = enabled }
    }

    override suspend fun setConserveOnMeteredNetwork(enabled: Boolean) {
        dataStore.edit { it[KEY_CONSERVE_METERED] = enabled }
    }

    override suspend fun setWifiOnlyThumbnails(enabled: Boolean) {
        dataStore.edit { it[KEY_WIFI_ONLY_THUMBNAILS] = enabled }
    }

    override suspend fun setDefaultCorridorRadiusMeters(radiusMeters: Int) {
        dataStore.edit { it[KEY_DEFAULT_CORRIDOR_RADIUS] = normalizeRadius(radiusMeters) }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    override suspend fun setRemoteCatalogUrl(url: String) {
        val trimmed = url.trim()
        dataStore.edit { prefs ->
            prefs[KEY_REMOTE_CATALOG_URL] = trimmed
            if (trimmed.isNotBlank() && KEY_AUTO_SYNC_ENABLED !in prefs) {
                prefs[KEY_AUTO_SYNC_ENABLED] = true
            }
        }
    }

    override suspend fun setAutoSyncCatalogEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_SYNC_ENABLED] = enabled }
    }

    override suspend fun recordCatalogSyncStatus(epochMs: Long, summary: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_SYNC_EPOCH_MS] = epochMs
            prefs[KEY_LAST_SYNC_SUMMARY] = summary
        }
    }

    private fun normalizeRadius(value: Int): Int =
        if (value in ALLOWED_RADII) value else DEFAULT_RADIUS_METERS

    companion object {
        private const val DEFAULT_RADIUS_METERS = 200
        private val ALLOWED_RADII = setOf(100, 200, 500)

        private val KEY_HARVESTER_INTERVAL_MIN = intPreferencesKey("harvester_interval_minutes")
        private val KEY_DEFAULT_QUALITY = stringPreferencesKey("default_video_quality")
        private val KEY_PAUSE_LOW_BATTERY = booleanPreferencesKey("pause_on_low_battery")
        private val KEY_CONSERVE_METERED = booleanPreferencesKey("conserve_on_metered_network")
        private val KEY_WIFI_ONLY_THUMBNAILS = booleanPreferencesKey("wifi_only_thumbnails")
        private val KEY_DEFAULT_CORRIDOR_RADIUS = intPreferencesKey("default_corridor_radius_meters")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_REMOTE_CATALOG_URL = stringPreferencesKey("remote_catalog_url")
        private val KEY_AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_catalog_enabled")
        private val KEY_LAST_SYNC_EPOCH_MS = longPreferencesKey("last_catalog_sync_epoch_ms")
        private val KEY_LAST_SYNC_SUMMARY = stringPreferencesKey("last_catalog_sync_summary")
    }
}

/**
 * Deterministic in-memory [AppSettingsRepository] for JVM unit tests and UI test harnesses.
 */
class InMemoryAppSettingsRepository(
    initial: AppSettings = AppSettings()
) : AppSettingsRepository {

    private val state = MutableStateFlow(initial)
    private var autoSyncExplicitlySet = false
    override val settings: Flow<AppSettings> = state.asStateFlow()

    override suspend fun setThumbnailInterval(option: ThumbnailIntervalOption) {
        state.update { it.copy(thumbnailInterval = option) }
    }

    override suspend fun setDefaultQuality(quality: DefaultVideoQuality) {
        state.update { it.copy(defaultQuality = quality) }
    }

    override suspend fun setPauseOnLowBattery(enabled: Boolean) {
        state.update { it.copy(pauseOnLowBattery = enabled) }
    }

    override suspend fun setConserveOnMeteredNetwork(enabled: Boolean) {
        state.update { it.copy(conserveOnMeteredNetwork = enabled) }
    }

    override suspend fun setWifiOnlyThumbnails(enabled: Boolean) {
        state.update { it.copy(wifiOnlyThumbnails = enabled) }
    }

    override suspend fun setDefaultCorridorRadiusMeters(radiusMeters: Int) {
        val valid = if (radiusMeters in setOf(100, 200, 500)) radiusMeters else 200
        state.update { it.copy(defaultCorridorRadiusMeters = valid) }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        state.update { it.copy(themeMode = mode) }
    }

    override suspend fun setRemoteCatalogUrl(url: String) {
        val trimmed = url.trim()
        state.update { cur ->
            val nextAuto = if (autoSyncExplicitlySet) cur.autoSyncCatalogEnabled else trimmed.isNotBlank()
            cur.copy(remoteCatalogUrl = trimmed, autoSyncCatalogEnabled = nextAuto)
        }
    }

    override suspend fun setAutoSyncCatalogEnabled(enabled: Boolean) {
        autoSyncExplicitlySet = true
        state.update { it.copy(autoSyncCatalogEnabled = enabled) }
    }

    override suspend fun recordCatalogSyncStatus(epochMs: Long, summary: String) {
        state.update { it.copy(lastCatalogSyncEpochMs = epochMs, lastCatalogSyncSummary = summary) }
    }
}
