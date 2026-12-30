package dev.aether.feature.themes.studio

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

@Serializable
data class IconAnimEditorState(
    val lastPreset: IconAnimPreset? = null
)

/**
 * Local persistence for user-created icon animation presets and editor state in MTZ Studio.
 * Preset JSON format matches Aether-Engine's `theme.json` `iconAnimation.presets` entries.
 */
object IconAnimPresetStore {

    private const val FILE_NAME = "icon_anim_presets.json"
    private const val EDITOR_STATE_FILE_NAME = "icon_anim_editor_state.json"

    private val fileLock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun presetsFile(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    fun editorStateFile(context: Context): File = File(context.applicationContext.filesDir, EDITOR_STATE_FILE_NAME)

    fun loadEditorState(file: File): IconAnimEditorState {
        if (!file.isFile) return IconAnimEditorState()
        return runCatching {
            val decoded = json.decodeFromString<IconAnimEditorState>(file.readText(Charsets.UTF_8))
            decoded.copy(lastPreset = decoded.lastPreset?.sanitized())
        }.getOrDefault(IconAnimEditorState())
    }

    fun saveEditorState(file: File, state: IconAnimEditorState) {
        val cleaned = state.copy(lastPreset = state.lastPreset?.sanitized())
        synchronized(fileLock) {
            writeTextAtomically(file, json.encodeToString(cleaned))
        }
    }

    fun loadCustomPresets(file: File): List<IconAnimPreset> {
        if (!file.isFile) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            decodePresetsJson(raw)
        }.getOrDefault(emptyList())
    }

    fun loadAllPresets(file: File): List<IconAnimPreset> =
        BuiltInIconAnimPresets.ALL + loadCustomPresets(file)

    fun saveCustomPreset(file: File, preset: IconAnimPreset): List<IconAnimPreset> = synchronized(fileLock) {
        val cleaned = preset.sanitized().copy(isBuiltIn = false)
        val safeId = ensureUniqueCustomId(cleaned.id)
        val normalized = cleaned.copy(id = safeId)
        val existing = loadCustomPresets(file).filterNot { it.id == safeId }
        val updated = existing + normalized
        writePresets(file, updated)
        BuiltInIconAnimPresets.ALL + updated
    }

    fun deleteCustomPreset(file: File, presetId: String): List<IconAnimPreset> = synchronized(fileLock) {
        val updated = loadCustomPresets(file).filterNot { it.id == presetId }
        writePresets(file, updated)
        BuiltInIconAnimPresets.ALL + updated
    }

    fun encodePresetsJson(presets: List<IconAnimPreset>): String =
        json.encodeToString(presets.map { it.sanitized().copy(isBuiltIn = false) })

    fun decodePresetsJson(rawJson: String): List<IconAnimPreset> {
        val cleaned = rawJson.trim()
        if (cleaned.isEmpty()) return emptyList()
        return json.decodeFromString<List<IconAnimPreset>>(cleaned)
            .map { it.sanitized().copy(isBuiltIn = false) }
            .distinctBy { it.id }
    }

    fun slugifyName(name: String): String {
        val slug = name.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return if (slug.isBlank()) "custom-${System.currentTimeMillis() % 10_000}" else slug
    }

    private fun ensureUniqueCustomId(rawId: String): String {
        val builtInIds = BuiltInIconAnimPresets.ALL.mapTo(hashSetOf()) { it.id }
        val base = slugifyName(rawId)
        return if (base in builtInIds) "$base-custom" else base
    }

    private fun writePresets(file: File, presets: List<IconAnimPreset>) {
        writeTextAtomically(file, encodePresetsJson(presets))
    }

    private fun writeTextAtomically(file: File, text: String) {
        val parent = file.parentFile
        parent?.mkdirs()
        val tmp = File(parent, "${file.name}.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            val backup = if (file.exists()) File(parent, "${file.name}.bak") else null
            if (backup != null) {
                if (backup.exists()) backup.delete()
                file.renameTo(backup)
            }
            try {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
                backup?.delete()
            } catch (t: Throwable) {
                if (backup != null && !file.exists() && backup.exists()) {
                    backup.renameTo(file)
                }
                tmp.delete()
                throw t
            }
        }
    }
}
