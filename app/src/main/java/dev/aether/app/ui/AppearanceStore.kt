package dev.aether.app.ui

import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aether.core.designsystem.theme.AetherAppearanceConfig
import dev.aether.core.designsystem.theme.AetherColorSource
import dev.aether.core.designsystem.theme.AetherThemeMode
import dev.aether.core.storage.PreferencesStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AppearanceStore(
    private val preferences: PreferencesStore
) {
    val appearance: Flow<AetherAppearanceConfig> = preferences.dataStore.data.map { prefs ->
        AetherAppearanceConfig(
            themeMode = AetherThemeMode.fromKey(prefs[KEY_THEME_MODE]),
            colorSource = AetherColorSource.fromKey(prefs[KEY_COLOR_SOURCE])
        )
    }

    suspend fun setThemeMode(mode: AetherThemeMode) {
        preferences.set(KEY_THEME_MODE, mode.storageKey)
    }

    suspend fun setColorSource(source: AetherColorSource) {
        preferences.set(KEY_COLOR_SOURCE, source.storageKey)
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("aether_theme_mode")
        val KEY_COLOR_SOURCE = stringPreferencesKey("aether_color_source")
    }
}
