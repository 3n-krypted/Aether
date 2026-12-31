package dev.aether.feature.themes.model

import kotlinx.serialization.Serializable

@Serializable
data class ThemePackage(
    val id: String,
    val fileName: String,
    val filePath: String,
    val title: String,
    val author: String,
    val version: String,
    val uiVersion: String,
    val modules: List<String>,
    val previewPaths: List<String> = emptyList(),
    val fileSizeBytes: Long,
    val addedAtEpochMs: Long
)

@Serializable
data class ThemeEngineConfig(
    val targetStagingPath: String = "/storage/emulated/0/Android/data/com.android.thememanager/files/MIUI/theme/.data",
    val postStageCommand: String = "am force-stop com.android.thememanager",
    val createApplyMeClone: Boolean = true,
    val autoSwitchWidgetsWithTheme: Boolean = true,
    val dryRun: Boolean = false
)

enum class ConsoleLevel {
    INFO,
    COMMAND,
    SUCCESS,
    ERROR
}

data class ConsoleEntry(
    val id: Long,
    val text: String,
    val level: ConsoleLevel
)
