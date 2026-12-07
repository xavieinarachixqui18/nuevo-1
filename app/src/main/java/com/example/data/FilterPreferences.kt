package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

data class SavedFilterSelection(
    val year: Int? = null,
    val monthCode: String? = null,
    val prototypeCode: String? = null,
    val cliente: String? = null,
    val musicEnabled: Boolean = true,
)

interface FilterPreferences {
    suspend fun loadSelection(): SavedFilterSelection
    suspend fun saveSelection(
        year: Int?,
        monthCode: String?,
        prototypeCode: String?,
        cliente: String? = null,
    )
    suspend fun saveMusicEnabled(enabled: Boolean)
}

class InMemoryFilterPreferences(
    initial: SavedFilterSelection = SavedFilterSelection(),
) : FilterPreferences {
    private var current: SavedFilterSelection = initial

    override suspend fun loadSelection(): SavedFilterSelection = current

    override suspend fun saveSelection(
        year: Int?,
        monthCode: String?,
        prototypeCode: String?,
        cliente: String?,
    ) {
        current = current.copy(
            year = year,
            monthCode = monthCode,
            prototypeCode = prototypeCode,
            cliente = cliente,
        )
    }

    override suspend fun saveMusicEnabled(enabled: Boolean) {
        current = current.copy(musicEnabled = enabled)
    }
}

private val Context.filterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "prototype_filter_preferences",
)

class DataStoreFilterPreferences(
    context: Context,
) : FilterPreferences {

    private val appContext = context.applicationContext

    override suspend fun loadSelection(): SavedFilterSelection {
        val prefs = appContext.filterDataStore.data.first()
        return SavedFilterSelection(
            year = prefs[KEY_YEAR],
            monthCode = prefs[KEY_MONTH_CODE],
            prototypeCode = prefs[KEY_PROTOTYPE_CODE],
            cliente = prefs[KEY_CLIENTE],
            musicEnabled = prefs[KEY_MUSIC_ENABLED] ?: true,
        )
    }

    override suspend fun saveSelection(
        year: Int?,
        monthCode: String?,
        prototypeCode: String?,
        cliente: String?,
    ) {
        appContext.filterDataStore.edit { prefs ->
            if (year != null) {
                prefs[KEY_YEAR] = year
            } else {
                prefs.remove(KEY_YEAR)
            }

            if (!monthCode.isNullOrBlank()) {
                prefs[KEY_MONTH_CODE] = monthCode
            } else {
                prefs.remove(KEY_MONTH_CODE)
            }

            if (!prototypeCode.isNullOrBlank()) {
                prefs[KEY_PROTOTYPE_CODE] = prototypeCode
            } else {
                prefs.remove(KEY_PROTOTYPE_CODE)
            }

            if (!cliente.isNullOrBlank()) {
                prefs[KEY_CLIENTE] = cliente
            } else {
                prefs.remove(KEY_CLIENTE)
            }
        }
    }

    override suspend fun saveMusicEnabled(enabled: Boolean) {
        appContext.filterDataStore.edit { prefs ->
            prefs[KEY_MUSIC_ENABLED] = enabled
        }
    }

    private companion object {
        val KEY_YEAR = intPreferencesKey("selected_year")
        val KEY_MONTH_CODE = stringPreferencesKey("selected_month_code")
        val KEY_PROTOTYPE_CODE = stringPreferencesKey("selected_prototype_code")
        val KEY_CLIENTE = stringPreferencesKey("selected_cliente")
        val KEY_MUSIC_ENABLED = booleanPreferencesKey("music_enabled")
    }
}
