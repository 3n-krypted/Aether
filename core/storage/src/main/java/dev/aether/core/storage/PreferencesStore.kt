package dev.aether.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aetherDataStore: DataStore<Preferences> by preferencesDataStore(name = "aether_prefs")

class PreferencesStore(context: Context) {

    val dataStore: DataStore<Preferences> = context.applicationContext.aetherDataStore

    fun <T> observe(key: Preferences.Key<T>, defaultValue: T): Flow<T> =
        dataStore.data.map { prefs -> prefs[key] ?: defaultValue }

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        dataStore.edit { prefs -> prefs[key] = value }
    }

    suspend fun <T> remove(key: Preferences.Key<T>) {
        dataStore.edit { prefs -> prefs.remove(key) }
    }
}
