package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.alKamelSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "alkamel_mokhtasar_settings"
)

data class AppSettings(
    val useCustomTabs: Boolean = false,
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun getCurrentSettings(): AppSettings
    suspend fun setUseCustomTabs(enabled: Boolean)
    suspend fun updateSettings(newSettings: AppSettings)
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    constructor(context: Context) : this(context.applicationContext.alKamelSettingsDataStore)

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AppSettings(
                useCustomTabs = prefs[KEY_USE_CUSTOM_TABS] ?: false,
            )
        }

    override suspend fun getCurrentSettings(): AppSettings = settings.first()

    override suspend fun setUseCustomTabs(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_USE_CUSTOM_TABS] = enabled
        }
    }

    override suspend fun updateSettings(newSettings: AppSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_USE_CUSTOM_TABS] = newSettings.useCustomTabs
        }
    }

    private companion object {
        val KEY_USE_CUSTOM_TABS = booleanPreferencesKey("use_custom_tabs")
    }
}
