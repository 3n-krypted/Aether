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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile

data class BundledLiveWallpapersImportResult(
    val importedCount: Int = 0,
    val duplicateCount: Int = 0,
    val skippedCount: Int = 0
)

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

    /**
     * Scans an imported `.mtz` archive strictly inside `aether_wallpapers/` without
     * touching HyperOS `wallpaper/` assets. Streams entries to temp files while
     * checking container headers, size limits, and SHA-256 duplicates.
     */
    suspend fun importBundledLiveWallpapersFromMtz(
        mtzFile: File,
        themeTitle: String
    ): Result<BundledLiveWallpapersImportResult> = withContext(Dispatchers.IO) {
        if (!mtzFile.isFile) {
            return@withContext Result.success(BundledLiveWallpapersImportResult())
        }
        runCatching {
            val existingHashes = loadExistingVideoHashes()
            val newItems = mutableListOf<WallpaperItem>()
            val usedNamesLower = mutableSetOf<String>()
            var duplicateCount = 0
            var skippedCount = 0
            var totalBytes = 0L

            ZipFile(mtzFile).use { zip ->
                val matchingEntries = zip.entries().asSequence()
                    .filter { entry ->
                        if (entry.isDirectory) return@filter false
                        val norm = normalizeArchiveEntryPath(entry.name) ?: return@filter false
                        isMtzBundledLiveWallpaperEntry(norm)
                    }
                    .sortedBy { it.name.lowercase(Locale.US) }
                    .toList()

                if (matchingEntries.isEmpty()) {
                    return@use
                }

                val buffer = ByteArray(32 * 1024)
                val now = System.currentTimeMillis()
                val validCount = matchingEntries.size

                for ((index, entry) in matchingEntries.withIndex()) {
                    val norm = normalizeArchiveEntryPath(entry.name) ?: continue
                    val fileNameInZip = norm.substringAfterLast('/')
                    val ext = fileNameInZip.substringAfterLast('.', "").lowercase(Locale.US)
                    if (ext !in VIDEO_EXTENSIONS) {
                        skippedCount++
                        continue
                    }

                    val id = UUID.randomUUID().toString()
                    val tempFile = File(directories.wallpapers, "$id.live.tmp")
                    val destFile = File(directories.wallpapers, "$id.$ext")
                    var entryBytes = 0L
                    var exceeded = false
                    val digest = MessageDigest.getInstance("SHA-256")
                    val header = ByteArray(16)
                    var headerLen = 0

                    try {
                        directories.wallpapers.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(tempFile).use { output ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    if (headerLen < header.size) {
                                        val copyLen = minOf(read, header.size - headerLen)
                                        System.arraycopy(buffer, 0, header, headerLen, copyLen)
                                        headerLen += copyLen
                                    }
                                    entryBytes += read
                                    totalBytes += read
                                    if (entryBytes > MAX_SINGLE_LIVE_BYTES || totalBytes > MAX_TOTAL_LIVE_BYTES) {
                                        exceeded = true
                                        break
                                    }
                                    digest.update(buffer, 0, read)
                                    output.write(buffer, 0, read)
                                }
                                output.flush()
                            }
                        }

                        if (exceeded || entryBytes <= 0L || !hasValidLiveVideoMagic(header.copyOf(headerLen), ext)) {
                            runCatching { tempFile.delete() }
                            if (exceeded) totalBytes = (totalBytes - entryBytes).coerceAtLeast(0L)
                            skippedCount++
                            continue
                        }

                        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
                        if (!existingHashes.add(sha256)) {
                            runCatching { tempFile.delete() }
                            duplicateCount++
                            continue
                        }

                        if (!tempFile.renameTo(destFile)) {
                            tempFile.copyTo(destFile, overwrite = true)
                            tempFile.delete()
                        }

                        val desiredName = formatBundledLiveWallpaperName(themeTitle, fileNameInZip, validCount)
                        val displayName = uniqueDisplayName(desiredName, usedNamesLower)
                        newItems.add(
                            WallpaperItem(
                                id = id,
                                fileName = displayName,
                                filePath = destFile.absolutePath,
                                type = WallpaperType.VIDEO,
                                badge = ext.uppercase(Locale.US),
                                addedAtEpochMs = now - index
                            )
                        )
                    } catch (_: Throwable) {
                        runCatching { tempFile.delete() }
                        runCatching { destFile.delete() }
                        skippedCount++
                    }
                }
            }

            if (newItems.isNotEmpty()) {
                updateItems { newItems + it }
            }

            BundledLiveWallpapersImportResult(
                importedCount = newItems.size,
                duplicateCount = duplicateCount,
                skippedCount = skippedCount
            )
        }
    }

    private suspend fun loadExistingVideoHashes(): MutableSet<String> {
        val current = items.first()
        val hashes = mutableSetOf<String>()
        val buf = ByteArray(32 * 1024)
        for (item in current) {
            if (item.type != WallpaperType.VIDEO) continue
            val file = File(item.filePath)
            if (!file.isFile) continue
            val sha = runCatching {
                val digest = MessageDigest.getInstance("SHA-256")
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        digest.update(buf, 0, read)
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }.getOrNull()
            if (sha != null) hashes.add(sha)
        }
        return hashes
    }

    private fun uniqueDisplayName(desired: String, usedLower: MutableSet<String>): String {
        if (usedLower.add(desired.lowercase(Locale.US))) return desired
        val stem = desired.substringBeforeLast('.')
        val ext = desired.substringAfterLast('.', "")
        var idx = 2
        while (true) {
            val candidate = if (ext.isNotEmpty()) "$stem $idx.$ext" else "$stem $idx"
            if (usedLower.add(candidate.lowercase(Locale.US))) return candidate
            idx++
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
        const val AETHER_WALLPAPERS_PREFIX = "aether_wallpapers/"
        const val MAX_SINGLE_LIVE_BYTES = 50L * 1024L * 1024L
        const val MAX_TOTAL_LIVE_BYTES = 100L * 1024L * 1024L
        private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "mkv")
        private val JUNK_ENTRY_NAMES = setOf(".ds_store", "__macosx", "thumbs.db", "desktop.ini")
        private val AUTO_HOME_STEMS = setOf("wallpaper_live", "live_wallpaper", "home_live")
        private val KEY_ITEMS = stringPreferencesKey("wallpapers_items_v1")
        private val KEY_CONFIG = stringPreferencesKey("wallpapers_config_v1")

        internal fun normalizeArchiveEntryPath(raw: String): String? {
            if (raw.isBlank() || raw.contains('\\')) return null
            if (raw.startsWith("/") || Regex("^[A-Za-z]:").containsMatchIn(raw)) return null
            val parts = mutableListOf<String>()
            for (part in raw.split('/')) {
                if (part.isEmpty() || part == ".") continue
                if (part == "..") return null
                parts.add(part)
            }
            return if (parts.isEmpty()) null else parts.joinToString("/")
        }

        internal fun isMtzBundledLiveWallpaperEntry(normalizedPath: String): Boolean {
            val lower = normalizedPath.lowercase(Locale.US)
            if (!lower.startsWith(AETHER_WALLPAPERS_PREFIX)) return false
            val rel = normalizedPath.substring(AETHER_WALLPAPERS_PREFIX.length).trimStart('/')
            if (rel.isEmpty()) return false
            val parts = rel.split('/')
            if (parts.any { p -> p.lowercase(Locale.US).let { it.startsWith("._") || it in JUNK_ENTRY_NAMES } }) {
                return false
            }
            val ext = rel.substringAfterLast('.', "").lowercase(Locale.US)
            return ext in VIDEO_EXTENSIONS
        }

        internal fun hasValidLiveVideoMagic(header: ByteArray, ext: String): Boolean {
            return when (ext.lowercase(Locale.US)) {
                "mp4", "mov" -> header.size >= 8 &&
                    header[4] == 'f'.code.toByte() &&
                    header[5] == 't'.code.toByte() &&
                    header[6] == 'y'.code.toByte() &&
                    header[7] == 'p'.code.toByte()
                "webm", "mkv" -> header.size >= 4 &&
                    header[0] == 0x1A.toByte() &&
                    header[1] == 0x45.toByte() &&
                    header[2] == 0xDF.toByte() &&
                    header[3] == 0xA3.toByte()
                else -> false
            }
        }

        internal fun formatBundledLiveWallpaperName(
            themeTitle: String,
            entryFileName: String,
            totalCount: Int
        ): String {
            val safeTitle = themeTitle.trim().ifBlank { "Theme" }
            val ext = entryFileName.substringAfterLast('.', "mp4").lowercase(Locale.US)
            val stem = entryFileName.substringBeforeLast('.').trim()
            val stemLower = stem.lowercase(Locale.US)
            val suffix = when {
                stemLower.contains("lock") -> "(Lock)"
                stemLower.contains("home") || stemLower in AUTO_HOME_STEMS ->
                    if (totalCount > 1) "(Home)" else "(Live)"
                else -> {
                    val pretty = stem.replace(Regex("[_-]+"), " ").trim().ifBlank { "Live" }
                    "($pretty)"
                }
            }
            return "$safeTitle $suffix.$ext"
        }
    }
}
