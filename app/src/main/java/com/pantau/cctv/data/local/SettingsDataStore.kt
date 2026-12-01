package com.pantau.cctv.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/**
 * Single process-wide DataStore delegate for PantauID settings and fallback location preferences.
 */
internal val Context.pantauSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pantau_settings"
)
