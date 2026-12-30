package dev.aether.app.ui

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aether.core.designsystem.theme.AetherAppearanceConfig
import dev.aether.core.designsystem.theme.AetherColorSource
import dev.aether.core.designsystem.theme.AetherThemeMode
import dev.aether.core.storage.PreferencesStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

class AppearanceStore(
    context: Context,
    private val preferences: PreferencesStore
) {
    private val syncPrefs = context.applicationContext.getSharedPreferences(
        SYNC_PREFS_NAME,
        Context.MODE_PRIVATE
    )

    // Synchronous mirror prevents Light/Dark/Mono cold-start flashes before DataStore emits.
    val initialAppearance: AetherAppearanceConfig = resolveAppearanceFromKeys(
        themeKey = syncPrefs.getString(SYNC_KEY_THEME_MODE, null),
        colorSourceKey = syncPrefs.getString(SYNC_KEY_COLOR_SOURCE, null)
    )

    val appearance: Flow<AetherAppearanceConfig> = preferences.dataStore.data
        .map { prefs ->
            resolveAppearanceFromKeys(
                themeKey = prefs[KEY_THEME_MODE],
                colorSourceKey = prefs[KEY_COLOR_SOURCE]
            )
        }
        .distinctUntilChanged()
        .onEach { config ->
            persistSyncMirror(config)
        }

    suspend fun setThemeMode(mode: AetherThemeMode) {
        syncPrefs.edit().putString(SYNC_KEY_THEME_MODE, mode.storageKey).apply()
        preferences.set(KEY_THEME_MODE, mode.storageKey)
    }

    suspend fun setColorSource(source: AetherColorSource) {
        syncPrefs.edit().putString(SYNC_KEY_COLOR_SOURCE, source.storageKey).apply()
        preferences.set(KEY_COLOR_SOURCE, source.storageKey)
    }

    private fun persistSyncMirror(config: AetherAppearanceConfig) {
        val currentTheme = syncPrefs.getString(SYNC_KEY_THEME_MODE, null)
        val currentColor = syncPrefs.getString(SYNC_KEY_COLOR_SOURCE, null)
        if (currentTheme != config.themeMode.storageKey || currentColor != config.colorSource.storageKey) {
            syncPrefs.edit()
                .putString(SYNC_KEY_THEME_MODE, config.themeMode.storageKey)
                .putString(SYNC_KEY_COLOR_SOURCE, config.colorSource.storageKey)
                .apply()
        }
    }

    internal companion object {
        private const val SYNC_PREFS_NAME = "aether_appearance_sync"
        private const val SYNC_KEY_THEME_MODE = "aether_theme_mode"
        private const val SYNC_KEY_COLOR_SOURCE = "aether_color_source"
        private val KEY_THEME_MODE = stringPreferencesKey("aether_theme_mode")
        private val KEY_COLOR_SOURCE = stringPreferencesKey("aether_color_source")

        fun resolveAppearanceFromKeys(
            themeKey: String?,
            colorSourceKey: String?
        ): AetherAppearanceConfig = AetherAppearanceConfig(
            themeMode = AetherThemeMode.fromKey(themeKey),
            colorSource = AetherColorSource.fromKey(colorSourceKey)
        )
    }
}
