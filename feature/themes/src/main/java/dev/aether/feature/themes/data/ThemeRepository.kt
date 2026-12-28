package dev.aether.feature.themes.data

import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.flowOn
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aether.core.shizuku.ShizukuBridge
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.themes.engine.ThemeStagingEngine
import dev.aether.feature.themes.guard.ThemeGuardState
import dev.aether.feature.themes.guard.ThemeGuardToggleResult
import dev.aether.feature.themes.model.ThemeEngineConfig
import dev.aether.feature.themes.model.ThemePackage
import dev.aether.feature.themes.parser.MtzInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

class ThemeRepository(
    context: Context,
    private val directories: AppDirectories,
    private val preferences: PreferencesStore,
    private val shizuku: ShizukuBridge
) {
    private val appContext = context.applicationContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val stagingEngine = ThemeStagingEngine(appContext, directories, shizuku)

    @Volatile
    var lastThemes: List<ThemePackage> = emptyList()
        private set

    val themes: Flow<List<ThemePackage>> = preferences.dataStore.data.map { prefs ->
        val raw = prefs[KEY_THEMES].orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<ThemePackage>>(raw) }
                .getOrDefault(emptyList())
                .filter { File(it.filePath).exists() }
        }
    }
        .onEach { lastThemes = it }
        .flowOn(Dispatchers.IO)

    @Volatile
    var lastConfig: ThemeEngineConfig = ThemeEngineConfig()
        private set

    val config: Flow<ThemeEngineConfig> = preferences.dataStore.data.map { prefs ->
        val raw = prefs[KEY_CONFIG].orEmpty()
        val parsed = if (raw.isBlank()) {
            ThemeEngineConfig()
        } else {
            runCatching { json.decodeFromString<ThemeEngineConfig>(raw) }
                .getOrDefault(ThemeEngineConfig())
        }
        if (parsed.dryRun) parsed.copy(dryRun = false) else parsed
    }
        .onEach { lastConfig = it }
        .flowOn(Dispatchers.IO)

    suspend fun importMtz(uri: Uri): Result<ThemePackage> = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val destFile = File(directories.themes, "$id.mtz")
        val tempFile = File(directories.themes, "$id.tmp")
        val previewDir = File(directories.themePreviews, id)
        try {
            val displayName = queryDisplayName(uri) ?: "$id.mtz"
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > MAX_MTZ_BYTES) {
                            error("Theme file exceeds 250 MB limit")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: error("Cannot open selected .mtz file")

            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }

            val inspected = MtzInspector.inspect(destFile, displayName)
            val previews = MtzInspector.extractPreviews(destFile, previewDir)
            if (previews.isEmpty()) {
                previewDir.mkdirs()
                File(previewDir, NO_PREVIEW_MARKER).createNewFile()
            }

            val pkg = ThemePackage(
                id = id,
                fileName = displayName,
                filePath = destFile.absolutePath,
                title = inspected.title,
                author = inspected.author,
                version = inspected.version,
                uiVersion = inspected.uiVersion,
                modules = inspected.modules,
                previewPaths = previews,
                fileSizeBytes = destFile.length(),
                addedAtEpochMs = System.currentTimeMillis()
            )
            updateThemes { listOf(pkg) + it }
            Result.success(pkg)
        } catch (t: Throwable) {
            tempFile.delete()
            destFile.delete()
            previewDir.deleteRecursively()
            Result.failure(t)
        }
    }

    suspend fun scanStoreThemes(config: ThemeEngineConfig) =
        dev.aether.feature.themes.engine.StoreThemeExtractor.scanStoreThemes(shizuku, config)

    suspend fun extractAndImportStoreTheme(
        entry: dev.aether.feature.themes.engine.StoreThemeEntry,
        onProgress: (String) -> Unit = {}
    ): Result<Pair<ThemePackage, dev.aether.feature.themes.engine.StoreExtractReport>> = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val destFile = File(directories.themes, "$id.mtz")
        val previewDir = File(directories.themePreviews, id)
        val bridgeRoot = (appContext.getExternalFilesDir("mtz_stage") ?: directories.themesStaging).apply {
            if (!exists()) mkdirs()
        }
        val tempWorkDir = File(bridgeRoot, "store_extract_$id")
        try {
            val report = dev.aether.feature.themes.engine.StoreThemeExtractor.extractToMtz(
                shizuku = shizuku,
                entry = entry,
                destMtzFile = destFile,
                tempWorkDir = tempWorkDir,
                onProgress = onProgress
            ).getOrThrow()

            val safeName = entry.title.trim()
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace(Regex("\\s+"), "_")
                .ifBlank { "Store_Theme" } + ".mtz"

            val inspected = MtzInspector.inspect(destFile, safeName)
            val previews = MtzInspector.extractPreviews(destFile, previewDir)
            if (previews.isEmpty()) {
                previewDir.mkdirs()
                File(previewDir, NO_PREVIEW_MARKER).createNewFile()
            }

            val pkg = ThemePackage(
                id = id,
                fileName = safeName,
                filePath = destFile.absolutePath,
                title = inspected.title.ifBlank { entry.title },
                author = inspected.author.ifBlank { entry.author },
                version = inspected.version.ifBlank { entry.version },
                uiVersion = inspected.uiVersion,
                modules = inspected.modules,
                previewPaths = previews,
                fileSizeBytes = destFile.length(),
                addedAtEpochMs = System.currentTimeMillis()
            )
            updateThemes { listOf(pkg) + it }
            Result.success(pkg to report)
        } catch (t: Throwable) {
            tempWorkDir.deleteRecursively()
            destFile.delete()
            previewDir.deleteRecursively()
            Result.failure(t)
        }
    }

    suspend fun backfillMissingPreviews() = withContext(Dispatchers.IO) {
        val current = themes.first()
        val extractedMap = mutableMapOf<String, List<String>>()

        for (pkg in current) {
            val previewDir = File(directories.themePreviews, pkg.id)
            val validExisting = pkg.previewPaths.filter { File(it).exists() }
            val hasV2Marker = File(previewDir, PREVIEW_QUALITY_MARKER).exists()
            val mtzFile = File(pkg.filePath)
            if (validExisting.isNotEmpty() && (hasV2Marker || !mtzFile.exists())) continue

            if (File(previewDir, NO_PREVIEW_MARKER).exists()) continue

            if (hasV2Marker) {
                val existingOnDisk = previewDir.listFiles { f ->
                    f.isFile && f.name.startsWith("preview_") && f.name.endsWith(".jpg")
                }?.sortedBy { it.name }?.map { it.absolutePath }.orEmpty()

                if (existingOnDisk.isNotEmpty()) {
                    extractedMap[pkg.id] = existingOnDisk
                    continue
                }
            }

            if (!mtzFile.exists()) continue

            val extracted = MtzInspector.extractPreviews(mtzFile, previewDir)
            if (extracted.isNotEmpty()) {
                runCatching { File(previewDir, PREVIEW_QUALITY_MARKER).createNewFile() }
                extractedMap[pkg.id] = extracted
            } else if (validExisting.isEmpty()) {
                previewDir.mkdirs()
                runCatching { File(previewDir, NO_PREVIEW_MARKER).createNewFile() }
            }
        }

        if (extractedMap.isNotEmpty()) {
            updateThemes { list ->
                list.map { pkg ->
                    val found = extractedMap[pkg.id]
                    if (found != null) pkg.copy(previewPaths = found) else pkg
                }
            }
        }
    }

    suspend fun delete(themeId: String) {
        deleteMany(listOf(themeId))
    }

    suspend fun deleteMany(themeIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (themeIds.isEmpty()) return@withContext
        val idSet = themeIds.toSet()
        val current = themes.first()
        val studioRoot = File(appContext.cacheDir, "mtz_studio_work")
        val extStageRoot = appContext.getExternalFilesDir("mtz_stage")
        val stageRoots = listOfNotNull(directories.themesStaging, extStageRoot).distinctBy { it.absolutePath }
        val cleanTags = idSet.map { sanitizeStudioTag(it) }.toSet()

        current.filter { it.id in idSet }.forEach { pkg ->
            runCatching { File(pkg.filePath).delete() }
        }
        idSet.forEach { id ->
            runCatching { File(directories.themes, "$id.mtz").delete() }
            runCatching { File(directories.themes, "$id.tmp").delete() }
            runCatching { File(directories.themes, "$id.save.tmp").delete() }
            runCatching { File(directories.themePreviews, id).deleteRecursively() }
            stageRoots.forEach { root ->
                runCatching { File(root, id).deleteRecursively() }
                runCatching { File(root, "store_extract_$id").deleteRecursively() }
            }
        }
        if (studioRoot.isDirectory) {
            runCatching {
                studioRoot.listFiles()?.forEach { child ->
                    if (cleanTags.any { tag -> child.name.startsWith("${tag}_") }) {
                        child.deleteRecursively()
                    }
                }
            }
        }
        runCatching { dev.aether.feature.themes.studio.MtzIconThumbCache.clear() }
        runCatching { dev.aether.feature.themes.ui.ThemePreviewBitmapCache.invalidateAll() }
        updateThemes { list -> list.filterNot { it.id in idSet } }
    }

    suspend fun setCreateApplyMeClone(enabled: Boolean) {
        updateConfig { it.copy(createApplyMeClone = enabled) }
    }

    suspend fun setThemeGuardEnabled(enabled: Boolean): ThemeGuardToggleResult =
        ThemeGuardState.setEnabled(appContext, shizuku, enabled)

    suspend fun cleanupLegacyAccessibilityGuard(): Boolean =
        ThemeGuardState.cleanupLegacyAccessibilityEntry(appContext, shizuku)

    fun createStudioWorkDir(tag: String): File {
        val root = File(appContext.cacheDir, "mtz_studio_work")
        val now = System.currentTimeMillis()
        val staleCutoffMs = 24L * 60L * 60L * 1000L
        if (root.isDirectory) {
            runCatching {
                root.listFiles()?.forEach { child ->
                    if (now - child.lastModified() > staleCutoffMs) {
                        child.deleteRecursively()
                    }
                }
            }
        }
        val cleanTag = sanitizeStudioTag(tag)
        val dir = File(root, "${cleanTag}_$now")
        dir.mkdirs()
        return dir
    }

    private fun sanitizeStudioTag(tag: String): String =
        tag.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)

    suspend fun saveStudioMtz(
        sourceThemeId: String?,
        builtFile: File,
        titleHint: String,
        saveAsNew: Boolean
    ): Result<ThemePackage> = withContext(Dispatchers.IO) {
        runCatching {
            require(builtFile.isFile && builtFile.length() > 0L) { "Built .mtz file is missing or empty" }
            val safeBase = titleHint.trim()
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace(Regex("\\s+"), "_")
                .ifBlank { "Aether_Theme" }
            val displayName = "$safeBase.mtz"

            val targetId = if (!saveAsNew && !sourceThemeId.isNullOrBlank()) {
                sourceThemeId
            } else {
                UUID.randomUUID().toString()
            }
            val destFile = File(directories.themes, "$targetId.mtz")
            val tempFile = File(directories.themes, "$targetId.save.tmp")
            val previewDir = File(directories.themePreviews, targetId)

            builtFile.copyTo(tempFile, overwrite = true)
            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }

            if (previewDir.exists()) previewDir.deleteRecursively()
            val inspected = MtzInspector.inspect(destFile, displayName)
            val previews = MtzInspector.extractPreviews(destFile, previewDir)
            if (previews.isEmpty()) {
                previewDir.mkdirs()
                File(previewDir, NO_PREVIEW_MARKER).createNewFile()
            }

            val updatedPkg = ThemePackage(
                id = targetId,
                fileName = displayName,
                filePath = destFile.absolutePath,
                title = inspected.title,
                author = inspected.author,
                version = inspected.version,
                uiVersion = inspected.uiVersion,
                modules = inspected.modules,
                previewPaths = previews,
                fileSizeBytes = destFile.length(),
                addedAtEpochMs = System.currentTimeMillis()
            )

            updateThemes { list ->
                if (list.any { it.id == targetId }) {
                    list.map { if (it.id == targetId) updatedPkg else it }
                } else {
                    listOf(updatedPkg) + list
                }
            }
            updatedPkg
        }
    }

    suspend fun downloadMtzFile(mtzFile: File, titleHint: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(mtzFile.isFile && mtzFile.length() > 0L) { "MTZ file not found" }
            val safeBase = titleHint.trim()
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace(Regex("\\s+"), "_")
                .ifBlank { "Aether_Theme" }
            val fileName = if (safeBase.endsWith(".mtz", ignoreCase = true)) safeBase else "$safeBase.mtz"
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/Aether/"
            val resolver = appContext.contentResolver

            runCatching {
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND (${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} = ?)"
                resolver.delete(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    selection,
                    arrayOf(fileName, relPath, relPath.trimEnd('/'))
                )
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not save $fileName to Downloads")

            try {
                resolver.openOutputStream(uri, "w")?.use { output ->
                    FileInputStream(mtzFile).use { input ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                    output.flush()
                } ?: error("Could not write $fileName to Downloads")

                val done = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }

            val savedName = queryDisplayName(uri) ?: fileName
            "Downloads/Aether/$savedName"
        }
    }

    suspend fun downloadPngToDownloads(
        themeTitle: String,
        fileName: String,
        writeBytes: (OutputStream) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeTheme = themeTitle.trim()
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace(Regex("\\s+"), "_")
                .trim('_', '.')
                .ifBlank { "Aether_Theme" }
            val safeBase = fileName.trim()
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace(Regex("\\s+"), "_")
                .ifBlank { "icon.png" }
            val safeFileName = if (safeBase.endsWith(".png", ignoreCase = true)) safeBase else "$safeBase.png"
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/Aether/$safeTheme/"
            val resolver = appContext.contentResolver

            runCatching {
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND (${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} = ?)"
                resolver.delete(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    selection,
                    arrayOf(safeFileName, relPath, relPath.trimEnd('/'))
                )
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeFileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not save $safeFileName to Downloads")

            try {
                resolver.openOutputStream(uri, "w")?.use { output ->
                    writeBytes(output)
                    output.flush()
                } ?: error("Could not write $safeFileName to Downloads")

                val done = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }

            val savedName = queryDisplayName(uri) ?: safeFileName
            "Downloads/Aether/$safeTheme/$savedName"
        }
    }

    private suspend fun updateThemes(transform: (List<ThemePackage>) -> List<ThemePackage>) {
        preferences.dataStore.edit { prefs ->
            val current = prefs[KEY_THEMES]?.takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<List<ThemePackage>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[KEY_THEMES] = json.encodeToString(transform(current))
        }
    }

    private suspend fun updateConfig(transform: (ThemeEngineConfig) -> ThemeEngineConfig) {
        preferences.dataStore.edit { prefs ->
            val current = prefs[KEY_CONFIG]?.takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<ThemeEngineConfig>(it) }.getOrDefault(ThemeEngineConfig())
            } ?: ThemeEngineConfig()
            prefs[KEY_CONFIG] = json.encodeToString(transform(current))
        }
    }

    fun isLikelyMtzUri(uri: Uri): Boolean {
        val name = queryDisplayName(uri).orEmpty()
        if (name.endsWith(".mtz", ignoreCase = true)) return true
        val seg = uri.lastPathSegment.orEmpty()
        if (seg.endsWith(".mtz", ignoreCase = true)) return true

        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(BufferedInputStream(raw)).use { zis ->
                    var count = 0
                    while (count < 250) {
                        val entry = zis.nextEntry ?: break
                        val norm = entry.name.trimStart('/').lowercase(Locale.US)
                        if (norm == "description.xml") return@use true
                        zis.closeEntry()
                        count++
                    }
                    false
                }
            } ?: false
        }.getOrDefault(false)
    }

    private fun queryDisplayName(uri: Uri): String? {
        val fromResolver = runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
        return fromResolver?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    companion object {
        private const val NO_PREVIEW_MARKER = ".no_preview"
        private const val PREVIEW_QUALITY_MARKER = ".preview_v2"
        private const val MAX_MTZ_BYTES = 250L * 1024L * 1024L
        private val KEY_THEMES = stringPreferencesKey("themes_packages_v1")
        private val KEY_CONFIG = stringPreferencesKey("themes_config_v1")
    }
}
