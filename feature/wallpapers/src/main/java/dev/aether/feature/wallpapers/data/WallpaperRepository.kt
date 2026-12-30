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
    val skippedCount: Int = 0,
    val importedVideoCount: Int = 0,
    val importedImageCount: Int = 0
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
        decodeItems(prefs[KEY_ITEMS])
            .filter { File(it.filePath).exists() }
    }
        .onEach { lastItems = it }
        .flowOn(Dispatchers.IO)

    @Volatile
    var lastConfig: WallpaperConfig? = null
        private set

    val config: Flow<WallpaperConfig> = preferences.dataStore.data.map { prefs ->
        decodeConfig(prefs[KEY_CONFIG])
    }
        .onEach { lastConfig = it }
        .flowOn(Dispatchers.IO)

    @Volatile
    var lastSystemActive: Boolean = false
        private set

    suspend fun importFromUri(uri: Uri): Result<WallpaperItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver
            val mime = resolver.getType(uri).orEmpty().lowercase(Locale.US)
            val displayName = queryDisplayName(uri)?.takeIf { it.isNotBlank() }
            val ext = resolveExtension(mime, displayName)
            val type = resolveType(mime, ext)
            val badge = ext.uppercase(Locale.US)

            val id = UUID.randomUUID().toString()
            val destFile = File(directories.wallpapers, "$id.$ext")
            val tempFile = File(directories.wallpapers, "$id.tmp")
            var committed = false

            try {
                directories.wallpapers.mkdirs()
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
                committed = true
                item
            } finally {
                if (tempFile.exists()) {
                    runCatching { tempFile.delete() }
                }
                if (!committed && destFile.exists()) {
                    runCatching { destFile.delete() }
                }
            }
        }
    }

    /**
     * Scans an imported `.mtz` archive strictly inside `aether_wallpapers/` without
     * touching HyperOS `wallpaper/` assets. Accepts both live video wallpapers
     * (`.mp4`/`.webm`/`.mov`/`.mkv`) and static image wallpapers (`.png`/`.jpg`/`.jpeg`/`.webp`),
     * flattening nested subfolders into one theme group. Streams entries to temp files while
     * checking container/image magic headers, size limits, and SHA-256 duplicates.
     */
    suspend fun importBundledWallpapersFromMtz(
        mtzFile: File,
        themeTitle: String,
        sourceThemeId: String? = null
    ): Result<BundledLiveWallpapersImportResult> = withContext(Dispatchers.IO) {
        if (!mtzFile.isFile) {
            return@withContext Result.success(BundledLiveWallpapersImportResult())
        }
        runCatching {
            val cleanGroup = themeTitle.trim().takeIf { it.isNotEmpty() }
            val cleanSourceId = sourceThemeId?.trim()?.takeIf { it.isNotEmpty() }
            val existingByHash = loadExistingHashIndex()
            val existingHashes = existingByHash.keys.toMutableSet()
            val linksToUpgrade = mutableMapOf<String, Pair<String?, String?>>()
            val newItems = mutableListOf<WallpaperItem>()
            val usedNamesLower = mutableSetOf<String>()
            var duplicateCount = 0
            var skippedCount = 0
            var importedVideoCount = 0
            var importedImageCount = 0
            var totalBytes = 0L

            ZipFile(mtzFile).use { zip ->
                val matchingEntries = zip.entries().asSequence()
                    .filter { entry ->
                        if (entry.isDirectory) return@filter false
                        val norm = normalizeArchiveEntryPath(entry.name) ?: return@filter false
                        isMtzBundledWallpaperEntry(norm)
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
                    val rawExt = fileNameInZip.substringAfterLast('.', "").lowercase(Locale.US)
                    if (rawExt !in SUPPORTED_BUNDLED_EXTENSIONS) {
                        skippedCount++
                        continue
                    }
                    val isVideo = rawExt in VIDEO_EXTENSIONS
                    val ext = normalizeBundledExt(rawExt)
                    val maxSingleBytes = maxSingleBytesForExt(rawExt)

                    val id = UUID.randomUUID().toString()
                    val tempFile = File(directories.wallpapers, "$id.bundled.tmp")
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
                                    if (entryBytes > maxSingleBytes || totalBytes > MAX_TOTAL_BUNDLED_BYTES) {
                                        exceeded = true
                                        break
                                    }
                                    digest.update(buffer, 0, read)
                                    output.write(buffer, 0, read)
                                }
                                output.flush()
                            }
                        }

                        if (exceeded || entryBytes <= 0L || !hasValidBundledMediaMagic(header.copyOf(headerLen), rawExt)) {
                            runCatching { tempFile.delete() }
                            if (exceeded) totalBytes = (totalBytes - entryBytes).coerceAtLeast(0L)
                            skippedCount++
                            continue
                        }

                        val sha256 = bytesToHex(digest.digest())
                        if (!existingHashes.add(sha256)) {
                            runCatching { tempFile.delete() }
                            val existingItem = existingByHash[sha256]
                            if (existingItem != null &&
                                existingItem.groupName.isNullOrBlank() &&
                                existingItem.sourceThemeId.isNullOrBlank() &&
                                (cleanGroup != null || cleanSourceId != null)
                            ) {
                                linksToUpgrade[existingItem.id] = cleanGroup to cleanSourceId
                            }
                            duplicateCount++
                            continue
                        }

                        if (!tempFile.renameTo(destFile)) {
                            tempFile.copyTo(destFile, overwrite = true)
                            tempFile.delete()
                        }

                        val desiredName = formatBundledWallpaperName(
                            themeTitle = themeTitle,
                            entryFileName = fileNameInZip,
                            totalCount = validCount,
                            isVideo = isVideo
                        )
                        val displayName = uniqueDisplayName(desiredName, usedNamesLower)
                        newItems.add(
                            WallpaperItem(
                                id = id,
                                fileName = displayName,
                                filePath = destFile.absolutePath,
                                type = if (isVideo) WallpaperType.VIDEO else WallpaperType.PHOTO,
                                badge = ext.uppercase(Locale.US),
                                addedAtEpochMs = now - index,
                                groupName = cleanGroup,
                                sourceThemeId = cleanSourceId
                            )
                        )
                        if (isVideo) importedVideoCount++ else importedImageCount++
                    } catch (_: Throwable) {
                        runCatching { tempFile.delete() }
                        runCatching { destFile.delete() }
                        skippedCount++
                    }
                }
            }

            if (newItems.isNotEmpty() || linksToUpgrade.isNotEmpty()) {
                try {
                    updateItems { current ->
                        val upgraded = if (linksToUpgrade.isEmpty()) {
                            current
                        } else {
                            current.map { item ->
                                val patch = linksToUpgrade[item.id] ?: return@map item
                                item.copy(
                                    groupName = item.groupName ?: patch.first,
                                    sourceThemeId = item.sourceThemeId ?: patch.second
                                )
                            }
                        }
                        newItems + upgraded
                    }
                } catch (t: Throwable) {
                    newItems.forEach { item -> runCatching { File(item.filePath).delete() } }
                    throw t
                }
            }

            BundledLiveWallpapersImportResult(
                importedCount = newItems.size,
                duplicateCount = duplicateCount,
                skippedCount = skippedCount,
                importedVideoCount = importedVideoCount,
                importedImageCount = importedImageCount
            )
        }
    }

    suspend fun importBundledLiveWallpapersFromMtz(
        mtzFile: File,
        themeTitle: String,
        sourceThemeId: String? = null
    ): Result<BundledLiveWallpapersImportResult> =
        importBundledWallpapersFromMtz(mtzFile, themeTitle, sourceThemeId)

    private suspend fun loadExistingHashIndex(): Map<String, WallpaperItem> {
        val current = items.first()
        val index = mutableMapOf<String, WallpaperItem>()
        val buf = ByteArray(32 * 1024)
        for (item in current) {
            val sha = computeFileSha256(File(item.filePath), buf) ?: continue
            index.putIfAbsent(sha, item)
        }
        return index
    }

    private fun computeFileSha256(file: File, buf: ByteArray): String? {
        if (!file.isFile) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    digest.update(buf, 0, read)
                }
            }
            bytesToHex(digest.digest())
        }.getOrNull()
    }

    suspend fun setGroupExpanded(groupName: String, expanded: Boolean) = withContext(Dispatchers.IO) {
        val clean = groupName.trim()
        if (clean.isEmpty()) return@withContext
        updateConfig { cfg ->
            cfg.copy(expandedGroups = cfg.expandedGroups + (clean to expanded))
        }
    }

    suspend fun renameWallpaperGroup(oldName: String, newName: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val from = oldName.trim()
            val to = newName.trim().take(48)
            require(from.isNotEmpty()) { "Current group name is empty" }
            require(to.isNotEmpty()) { "Group name cannot be empty" }
            if (from == to) return@runCatching 0

            var renamedCount = 0
            // Update items and expandedGroups atomically so the renamed group never collapses for a frame.
            preferences.dataStore.edit { prefs ->
                val currentItems = decodeItems(prefs[KEY_ITEMS])
                val (nextItems, count) = applyGroupRename(currentItems, from, to)
                renamedCount = count
                if (count > 0) {
                    prefs[KEY_ITEMS] = json.encodeToString(nextItems)
                    val currentCfg = decodeConfig(prefs[KEY_CONFIG])
                    prefs[KEY_CONFIG] = json.encodeToString(
                        currentCfg.copy(
                            expandedGroups = migrateExpandedGroupsOnRename(currentCfg.expandedGroups, from, to)
                        )
                    )
                }
            }
            renamedCount
        }
    }

    /**
     * Deterministically links legacy ungrouped wallpapers (video and static image) to installed
     * themes by exact SHA-256 match against `aether_wallpapers/` entries inside each `.mtz`.
     * Skips already-linked items and skips hashes shared across multiple installed themes.
     */
    suspend fun backfillThemeLinks(
        themes: List<Triple<String, String, File>>
    ): Int = withContext(Dispatchers.IO) {
        if (themes.isEmpty()) return@withContext 0
        val current = items.first()
        val unlinkedItems = current.filter {
            it.sourceThemeId.isNullOrBlank() &&
                it.groupName.isNullOrBlank()
        }
        if (unlinkedItems.isEmpty()) return@withContext 0

        val buf = ByteArray(32 * 1024)
        val unlinkedByHash = mutableMapOf<String, MutableList<WallpaperItem>>()
        for (item in unlinkedItems) {
            val sha = computeFileSha256(File(item.filePath), buf) ?: continue
            unlinkedByHash.getOrPut(sha) { mutableListOf() }.add(item)
        }
        if (unlinkedByHash.isEmpty()) return@withContext 0

        val matchesByHash = mutableMapOf<String, Pair<String, String>>()
        val ambiguousHashes = mutableSetOf<String>()
        for ((themeId, themeTitle, mtzFile) in themes) {
            if (!mtzFile.isFile) continue
            val cleanTitle = themeTitle.trim().takeIf { it.isNotEmpty() } ?: continue
            runCatching {
                ZipFile(mtzFile).use { zip ->
                    for (entry in zip.entries().asSequence()) {
                        if (entry.isDirectory) continue
                        val norm = normalizeArchiveEntryPath(entry.name) ?: continue
                        if (!isMtzBundledWallpaperEntry(norm)) continue
                        val ext = norm.substringAfterLast('.', "").lowercase(Locale.US)
                        val maxSingleBytes = maxSingleBytesForExt(ext)
                        val digest = MessageDigest.getInstance("SHA-256")
                        var entryBytes = 0L
                        var exceeded = false
                        zip.getInputStream(entry).use { input ->
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                entryBytes += read
                                if (entryBytes > maxSingleBytes) {
                                    exceeded = true
                                    break
                                }
                                digest.update(buf, 0, read)
                            }
                        }
                        if (exceeded || entryBytes <= 0L) continue
                        val sha = bytesToHex(digest.digest())
                        if (sha !in unlinkedByHash) continue
                        val prev = matchesByHash[sha]
                        if (prev == null) {
                            matchesByHash[sha] = themeId to cleanTitle
                        } else if (prev.first != themeId) {
                            ambiguousHashes.add(sha)
                        }
                    }
                }
            }
        }

        val patches = mutableMapOf<String, Pair<String, String>>()
        for ((sha, itemList) in unlinkedByHash) {
            if (sha in ambiguousHashes) continue
            val owner = matchesByHash[sha] ?: continue
            for (item in itemList) {
                patches[item.id] = owner
            }
        }
        if (patches.isEmpty()) return@withContext 0

        updateItems { list ->
            list.map { item ->
                val owner = patches[item.id] ?: return@map item
                if (!item.sourceThemeId.isNullOrBlank() || !item.groupName.isNullOrBlank()) {
                    item
                } else {
                    item.copy(sourceThemeId = owner.first, groupName = owner.second)
                }
            }
        }
        patches.size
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
        val filesToDelete = mutableListOf<String>()
        // Commit items and config together so live observers never see dangling activeWallpaperId.
        preferences.dataStore.edit { prefs ->
            val currentItems = decodeItems(prefs[KEY_ITEMS])
            currentItems.filter { it.id in idSet }.forEach { filesToDelete.add(it.filePath) }
            prefs[KEY_ITEMS] = json.encodeToString(currentItems.filterNot { it.id in idSet })
            val currentCfg = decodeConfig(prefs[KEY_CONFIG])
            prefs[KEY_CONFIG] = json.encodeToString(
                currentCfg.copy(
                    activeWallpaperId = currentCfg.activeWallpaperId.takeUnless { it in idSet },
                    pendingWallpaperId = currentCfg.pendingWallpaperId.takeUnless { it in idSet },
                    adjustmentsByWallpaperId = currentCfg.adjustmentsByWallpaperId.filterKeys { it !in idSet }
                )
            )
        }
        filesToDelete.forEach { path ->
            runCatching { File(path).delete() }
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
        val active = if (wm != null) {
            val infoResult = runCatching { wm.wallpaperInfo }
            if (infoResult.isSuccess) {
                val expected = ComponentName(appContext, AetherWallpaperService::class.java)
                infoResult.getOrNull()?.component == expected
            } else {
                AetherWallpaperService.isLiveEngineActive()
            }
        } else {
            AetherWallpaperService.isLiveEngineActive()
        }
        lastSystemActive = active
        return active
    }

    suspend fun checkSystemAetherWallpaperActive(): Boolean = withContext(Dispatchers.IO) {
        isSystemAetherWallpaperActive()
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

    private fun decodeItems(raw: String?): List<WallpaperItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<WallpaperItem>>(raw) }.getOrDefault(emptyList())
    }

    private fun decodeConfig(raw: String?): WallpaperConfig {
        if (raw.isNullOrBlank()) return WallpaperConfig()
        return runCatching { json.decodeFromString<WallpaperConfig>(raw) }.getOrDefault(WallpaperConfig())
    }

    private suspend fun updateItems(transform: (List<WallpaperItem>) -> List<WallpaperItem>) {
        preferences.dataStore.edit { prefs ->
            prefs[KEY_ITEMS] = json.encodeToString(transform(decodeItems(prefs[KEY_ITEMS])))
        }
    }

    private suspend fun updateConfig(transform: (WallpaperConfig) -> WallpaperConfig) {
        preferences.dataStore.edit { prefs ->
            prefs[KEY_CONFIG] = json.encodeToString(transform(decodeConfig(prefs[KEY_CONFIG])))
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
        val fromName = displayName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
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
        const val MAX_SINGLE_IMAGE_BYTES = 20L * 1024L * 1024L
        const val MAX_TOTAL_BUNDLED_BYTES = 150L * 1024L * 1024L
        const val MAX_TOTAL_LIVE_BYTES = MAX_TOTAL_BUNDLED_BYTES
        internal val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "mkv")
        internal val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")
        internal val SUPPORTED_BUNDLED_EXTENSIONS = VIDEO_EXTENSIONS + IMAGE_EXTENSIONS
        private val JUNK_ENTRY_NAMES = setOf(".ds_store", "__macosx", "thumbs.db", "desktop.ini")
        private val AUTO_HOME_STEMS = setOf("wallpaper_live", "live_wallpaper", "home_live")
        private val WINDOWS_DRIVE_RE = Regex("^[A-Za-z]:")
        private val ROLE_LABEL_RE = Regex("\\(([^)]+)\\)\\.[^.]+$")
        private val STEM_SPLIT_RE = Regex("[_\\-\\s]+")
        private val HEX_CHARS = "0123456789abcdef".toCharArray()
        private val KEY_ITEMS = stringPreferencesKey("wallpapers_items_v1")
        private val KEY_CONFIG = stringPreferencesKey("wallpapers_config_v1")

        private fun bytesToHex(bytes: ByteArray): String {
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = HEX_CHARS[v ushr 4]
                out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            return String(out)
        }

        internal fun normalizeBundledExt(ext: String): String =
            ext.lowercase(Locale.US).let { if (it == "jpeg") "jpg" else it }

        internal fun maxSingleBytesForExt(ext: String): Long =
            if (ext.lowercase(Locale.US) in VIDEO_EXTENSIONS) MAX_SINGLE_LIVE_BYTES else MAX_SINGLE_IMAGE_BYTES

        internal fun normalizeArchiveEntryPath(raw: String): String? {
            if (raw.isBlank() || raw.contains('\\')) return null
            if (raw.startsWith("/") || WINDOWS_DRIVE_RE.containsMatchIn(raw)) return null
            val parts = mutableListOf<String>()
            for (part in raw.split('/')) {
                if (part.isEmpty() || part == ".") continue
                if (part == "..") return null
                parts.add(part)
            }
            return if (parts.isEmpty()) null else parts.joinToString("/")
        }

        internal fun isMtzBundledWallpaperEntry(normalizedPath: String): Boolean {
            val lower = normalizedPath.lowercase(Locale.US)
            if (!lower.startsWith(AETHER_WALLPAPERS_PREFIX)) return false
            val rel = normalizedPath.substring(AETHER_WALLPAPERS_PREFIX.length).trimStart('/')
            if (rel.isEmpty()) return false
            val parts = rel.split('/')
            if (parts.any { p -> p.lowercase(Locale.US).let { it.startsWith("._") || it in JUNK_ENTRY_NAMES } }) {
                return false
            }
            val ext = rel.substringAfterLast('.', "").lowercase(Locale.US)
            return ext in SUPPORTED_BUNDLED_EXTENSIONS
        }

        internal fun isMtzBundledLiveWallpaperEntry(normalizedPath: String): Boolean =
            isMtzBundledWallpaperEntry(normalizedPath)

        internal fun hasValidBundledMediaMagic(header: ByteArray, ext: String): Boolean {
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
                "png" -> header.size >= 8 &&
                    header[0] == 0x89.toByte() &&
                    header[1] == 0x50.toByte() &&
                    header[2] == 0x4E.toByte() &&
                    header[3] == 0x47.toByte() &&
                    header[4] == 0x0D.toByte() &&
                    header[5] == 0x0A.toByte() &&
                    header[6] == 0x1A.toByte() &&
                    header[7] == 0x0A.toByte()
                "jpg", "jpeg" -> header.size >= 3 &&
                    header[0] == 0xFF.toByte() &&
                    header[1] == 0xD8.toByte() &&
                    header[2] == 0xFF.toByte()
                "webp" -> header.size >= 12 &&
                    header[0] == 'R'.code.toByte() &&
                    header[1] == 'I'.code.toByte() &&
                    header[2] == 'F'.code.toByte() &&
                    header[3] == 'F'.code.toByte() &&
                    header[8] == 'W'.code.toByte() &&
                    header[9] == 'E'.code.toByte() &&
                    header[10] == 'B'.code.toByte() &&
                    header[11] == 'P'.code.toByte()
                else -> false
            }
        }

        internal fun hasValidLiveVideoMagic(header: ByteArray, ext: String): Boolean =
            ext.lowercase(Locale.US) in VIDEO_EXTENSIONS && hasValidBundledMediaMagic(header, ext)

        internal fun applyGroupRename(
            items: List<WallpaperItem>,
            oldName: String,
            newName: String
        ): Pair<List<WallpaperItem>, Int> {
            val from = oldName.trim()
            val to = newName.trim().take(48)
            if (from.isEmpty() || to.isEmpty() || from == to) return items to 0
            var count = 0
            val next = items.map { item ->
                if (item.groupName?.trim() == from) {
                    count++
                    item.copy(groupName = to)
                } else {
                    item
                }
            }
            return next to count
        }

        internal fun migrateExpandedGroupsOnRename(
            expandedGroups: Map<String, Boolean>,
            oldName: String,
            newName: String
        ): Map<String, Boolean> {
            val oldState = expandedGroups[oldName]
            val nextMap = expandedGroups.toMutableMap()
            nextMap.remove(oldName)
            if (oldState != null && newName !in nextMap) {
                nextMap[newName] = oldState
            }
            return nextMap
        }

        internal fun formatDisplayLabel(item: WallpaperItem): String {
            val base = item.fileName.substringBeforeLast('.').trim()
            return base.ifBlank { item.badge }
        }

        internal fun formatRoleLabel(fileName: String): String? {
            val match = ROLE_LABEL_RE.find(fileName.trim()) ?: return null
            return match.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        }

        internal fun titleCaseStem(stem: String): String {
            val tokens = stem.split(STEM_SPLIT_RE).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return ""
            return tokens.joinToString(" ") { token ->
                val isAcronym = token.length >= 2 &&
                    token.all { it.isDigit() || (it.isLetter() && it.isUpperCase()) } &&
                    token.any { it.isLetter() }
                if (isAcronym) token
                else token.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        }

        internal fun formatBundledWallpaperName(
            themeTitle: String,
            entryFileName: String,
            totalCount: Int,
            isVideo: Boolean
        ): String {
            val safeTitle = themeTitle.trim().ifBlank { "Theme" }
            val ext = normalizeBundledExt(entryFileName.substringAfterLast('.', if (isVideo) "mp4" else "png"))
            val stem = entryFileName.substringBeforeLast('.').trim()
            val stemLower = stem.lowercase(Locale.US)
            val suffix = when {
                stemLower.contains("lock") -> "(Lock)"
                stemLower.contains("home") || stemLower in AUTO_HOME_STEMS ->
                    if (isVideo && totalCount == 1) "(Live)" else "(Home)"
                else -> {
                    val pretty = titleCaseStem(stem).ifBlank { if (isVideo) "Live" else "Wallpaper" }
                    "($pretty)"
                }
            }
            return "$safeTitle $suffix.$ext"
        }

        internal fun formatBundledLiveWallpaperName(
            themeTitle: String,
            entryFileName: String,
            totalCount: Int
        ): String {
            val rawExt = entryFileName.substringAfterLast('.', "mp4").lowercase(Locale.US)
            return formatBundledWallpaperName(
                themeTitle = themeTitle,
                entryFileName = entryFileName,
                totalCount = totalCount,
                isVideo = rawExt in VIDEO_EXTENSIONS
            )
        }
    }
}
