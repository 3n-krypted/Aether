package dev.aether.core.designsystem.theme

import androidx.compose.runtime.Immutable

enum class AetherThemeMode(val storageKey: String, val label: String) {
    SYSTEM("system", "System"),
    DARK("dark", "Dark"),
    LIGHT("light", "Light");

    companion object {
        fun fromKey(key: String?): AetherThemeMode =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AetherColorSource(val storageKey: String, val label: String) {
    DYNAMIC("dynamic", "Dynamic"),
    MATERIAL_MONO("mono", "Mono");

    companion object {
        fun fromKey(key: String?): AetherColorSource =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: DYNAMIC
    }
}

@Immutable
data class AetherAppearanceConfig(
    val themeMode: AetherThemeMode = AetherThemeMode.SYSTEM,
    val colorSource: AetherColorSource = AetherColorSource.DYNAMIC
)
