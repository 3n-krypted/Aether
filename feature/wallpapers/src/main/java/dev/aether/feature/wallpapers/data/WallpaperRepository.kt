package dev.aether.feature.wallpapers.data

import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.flowOn
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.wallpapers.model.ScaleMode
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import dev.aether.feature.wallpapers.model.WallpaperConfig
import dev.aether.feature.wallpapers.model.WallpaperItem
import dev.aether.feature.wallpapers.model.WallpaperType
import dev.aether.feature.wallpapers.service.AetherWallpaperService
import dev.aether.feature.wallpapers.service.WallpaperPauseTileService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class WallpaperRepository(
    context: Context,
    private val directories: AppDirectories,
    private val preferences: PreferencesStore
) {
    private val appContext = context.applicationContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Volatile
    var lastItems: List<WallpaperItem> = emptyList()
        private set

    val items: Flow<List<WallpaperItem>> = preferences.dataStore.data.map { prefs ->
        val raw = prefs[KEY_ITEMS].orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<WallpaperItem>>(raw) }
                .getOrDefault(emptyList())
                .filter { File(it.filePath).exists() }
        }
    }
        .onEach { lastItems = it }
        .flowOn(Dispatchers.IO)

    @Volatile
    var lastConfig: WallpaperConfig? = null
        private set

    val config: Flow<WallpaperConfig> = preferences.dataStore.data.map { prefs ->
        val raw = prefs[KEY_CONFIG].orEmpty()
        if (raw.isBlank()) {
            WallpaperConfig()
        } else {
            runCatching { json.decodeFromString<WallpaperConfig>(raw) }
                .getOrDefault(WallpaperConfig())
        }
    }
        .onEach { lastConfig = it }
        .flowOn(Dispatchers.IO)

    suspend fun importFromUri(uri: Uri): Result<WallpaperItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver
            val mime = resolver.getType(uri).orEmpty().lowercase()
            val displayName = queryDisplayName(uri)
            val ext = resolveExtension(mime, displayName)
            val type = resolveType(mime, ext)
            val badge = ext.uppercase()

            val id = UUID.randomUUID().toString()
            val destFile = File(directories.wallpapers, "$id.$ext")
            val tempFile = File(directories.wallpapers, "$id.tmp")

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("Cannot open selected file")

            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }

            val item = WallpaperItem(
                id = id,
                fileName = displayName ?: destFile.name,
                filePath = destFile.absolutePath,
                type = type,
                badge = badge,
                addedAtEpochMs = System.currentTimeMillis()
            )

            updateItems { listOf(item) + it }
            item
        }
    }

    suspend fun delete(itemId: String) {
        deleteMany(listOf(itemId))
    }

    suspend fun deleteMany(itemIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (itemIds.isEmpty()) return@withContext
        val idSet = itemIds.toSet()
        val current = items.first()
        current.filter { it.id in idSet }.forEach { item ->
            runCatching { File(item.filePath).delete() }
        }
        updateItems { list -> list.filterNot { it.id in idSet } }
        updateConfig { cfg ->
            cfg.copy(
                activeWallpaperId = cfg.activeWallpaperId.takeUnless { it in idSet },
                pendingWallpaperId = cfg.pendingWallpaperId.takeUnless { it in idSet },
                adjustmentsByWallpaperId = cfg.adjustmentsByWallpaperId.filterKeys { it !in idSet }
            )
        }
        WallpaperPauseTileService.requestSync(appContext)
    }

    suspend fun setPendingWallpaper(itemId: String?) {
        updateConfig { it.copy(pendingWallpaperId = itemId) }
    }

    suspend fun commitActiveWallpaper(itemId: String) {
        updateConfig {
            it.copy(
                activeWallpaperId = itemId,
                pendingWallpaperId = null,
                manuallyPaused = false
            )
        }
        WallpaperPauseTileService.requestSync(appContext)
    }

    suspend fun setScaleMode(mode: ScaleMode) {
        updateConfig { it.copy(scaleMode = mode) }
    }

    suspend fun setMuted(muted: Boolean) {
        updateConfig { it.copy(muted = muted) }
    }

    suspend fun setAutoPause(autoPause: Boolean) {
        updateConfig { it.copy(autoPause = autoPause) }
    }

    suspend fun setAdjustments(wallpaperId: String, adjustments: WallpaperAdjustments) {
        val clean = adjustments.coerced()
        updateConfig { cfg ->
            val nextMap = if (clean.isDefault) {
                cfg.adjustmentsByWallpaperId - wallpaperId
            } else {
                cfg.adjustmentsByWallpaperId + (wallpaperId to clean)
            }
            cfg.copy(adjustmentsByWallpaperId = nextMap)
        }
    }

    suspend fun resetAdjustments(wallpaperId: String) {
        setAdjustments(wallpaperId, WallpaperAdjustments())
    }

    suspend fun setManuallyPaused(paused: Boolean) {
        updateConfig { it.copy(manuallyPaused = paused) }
        WallpaperPauseTileService.requestSync(appContext)
    }

    suspend fun toggleManualPause(): Boolean {
        var nextPaused = false
        updateConfig { cfg ->
            nextPaused = !cfg.manuallyPaused
            cfg.copy(manuallyPaused = nextPaused)
        }
        WallpaperPauseTileService.requestSync(appContext)
        return nextPaused
    }

    fun isSystemAetherWallpaperActive(): Boolean {
        val wm = runCatching { WallpaperManager.getInstance(appContext) }.getOrNull()
        if (wm != null) {
            val infoResult = runCatching { wm.wallpaperInfo }
            if (infoResult.isSuccess) {
                val expected = ComponentName(appContext, AetherWallpaperService::class.java)
                return infoResult.getOrNull()?.component == expected
            }
        }
        return AetherWallpaperService.isLiveEngineActive()
    }

    suspend fun syncActiveStateWithSystem(): Boolean = withContext(Dispatchers.IO) {
        val isActive = isSystemAetherWallpaperActive()
        if (!isActive) {
            val current = config.first()
            if (current.activeWallpaperId != null || current.manuallyPaused) {
                updateConfig {
                    it.copy(
                        activeWallpaperId = null,
                        manuallyPaused = false
                    )
                }
                WallpaperPauseTileService.requestSync(appContext)
            }
        }
        isActive
    }

    private suspend fun updateItems(transform: (List<WallpaperItem>) -> List<WallpaperItem>) {
        preferences.dataStore.edit { prefs ->
            val current = prefs[KEY_ITEMS]?.takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<List<WallpaperItem>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[KEY_ITEMS] = json.encodeToString(transform(current))
        }
    }

    private suspend fun updateConfig(transform: (WallpaperConfig) -> WallpaperConfig) {
        preferences.dataStore.edit { prefs ->
            val current = prefs[KEY_CONFIG]?.takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<WallpaperConfig>(it) }.getOrDefault(WallpaperConfig())
            } ?: WallpaperConfig()
            prefs[KEY_CONFIG] = json.encodeToString(transform(current))
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun resolveExtension(mime: String, displayName: String?): String {
        val fromName = displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return when {
            mime.contains("mp4") || fromName == "mp4" -> "mp4"
            mime.contains("webm") || fromName == "webm" -> "webm"
            mime.contains("quicktime") || fromName == "mov" -> "mov"
            mime.contains("matroska") || fromName == "mkv" -> "mkv"
            mime.contains("png") || fromName == "png" -> "png"
            mime.contains("webp") || fromName == "webp" -> "webp"
            mime.contains("jpeg") || mime.contains("jpg") || fromName == "jpg" || fromName == "jpeg" -> "jpg"
            mime.startsWith("video/") -> "mp4"
            else -> "jpg"
        }
    }

    private fun resolveType(mime: String, ext: String): WallpaperType {
        return if (mime.startsWith("video/") || ext in VIDEO_EXTENSIONS) {
            WallpaperType.VIDEO
        } else {
            WallpaperType.PHOTO
        }
    }

    companion object {
        private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "mkv")
        private val KEY_ITEMS = stringPreferencesKey("wallpapers_items_v1")
        private val KEY_CONFIG = stringPreferencesKey("wallpapers_config_v1")
    }
}
