package com.pantau.cctv.core.location

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pantauSettingsStore by preferencesDataStore(name = "pantau_settings")

interface ManualCityPreferences {
    val manualCityFlow: Flow<String?>
    suspend fun saveManualCity(city: String?)
}

/**
 * DataStore-backed fallback region persistence when GPS permission is denied or unavailable.
 */
class DataStoreManualCityPreferences(
    context: Context
) : ManualCityPreferences {

    private val dataStore = context.applicationContext.pantauSettingsStore

    override val manualCityFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[KEY_MANUAL_CITY_OVERRIDE]
    }

    override suspend fun saveManualCity(city: String?) {
        dataStore.edit { prefs ->
            val clean = city?.trim()?.takeIf { it.isNotEmpty() }
            if (clean == null) {
                prefs.remove(KEY_MANUAL_CITY_OVERRIDE)
            } else {
                prefs[KEY_MANUAL_CITY_OVERRIDE] = clean
            }
        }
    }

    companion object {
        private val KEY_MANUAL_CITY_OVERRIDE = stringPreferencesKey("manual_city_override")
    }
}
