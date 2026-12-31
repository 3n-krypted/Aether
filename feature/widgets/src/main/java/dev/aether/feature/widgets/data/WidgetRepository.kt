package dev.aether.feature.widgets.data

import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.flowOn
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.core.storage.SafeZipExtractor
import dev.aether.core.storage.ZipLimits
import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import dev.aether.feature.widgets.engine.SystemSnapshot
import dev.aether.feature.widgets.engine.TokenResolver
import dev.aether.feature.widgets.engine.WeatherStateStore
import dev.aether.feature.widgets.engine.WidgetCanvasRenderer
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.provider.WidgetActionReceiver
import dev.aether.feature.widgets.provider.WidgetUpdateScheduler
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PresetDecodeReport
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

sealed interface PinWidgetResult {
    data class Requested(val slot: WidgetSlot) : PinWidgetResult
    data class Unsupported(val reason: String) : PinWidgetResult
}

data class ThemeWidgetSwapCandidate(
    val appWidgetId: Int,
    val slot: WidgetSlot,
    val currentBundleId: String,
    val targetBundleId: String
)

data class ThemeWidgetSwapResult(
    val swappedCount: Int = 0,
    val alreadyMatchedCount: Int = 0,
    val unmatchedCount: Int = 0,
    val totalPinnedCount: Int = 0
)

data class WidgetImportOutcome(
    val record: WidgetBundleRecord,
    val summaryMessage: String,
    val records: List<WidgetBundleRecord> = listOf(record),
    val skippedCount: Int = 0,
    val duplicateCount: Int = 0
)

data class BundledWidgetsImportResult(
    val importedRecords: List<WidgetBundleRecord> = emptyList(),
    val skippedCount: Int = 0,
    val duplicateCount: Int = 0
) {
    val importedCount: Int get() = importedRecords.size
}

data class ImportedImageAsset(
    val relativePath: String,
    val width: Int,
    val height: Int
)

class WidgetRepository(
    context: Context,
    private val directories: AppDirectories,
    private val preferences: PreferencesStore
) {
    private val appContext = context.applicationContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Shared per process so image, font and path caches survive between widget broadcasts
    private val engine = sharedEngine(appContext)
    val tokenResolver = engine.first
    val renderer = engine.second
    val dispatcher = RemoteViewsDispatcher(appContext, directories, renderer)

    @Volatile
    var lastBundles: List<WidgetBundleRecord> = emptyList()
        private set

    val bundles: Flow<List<WidgetBundleRecord>> = preferences.dataStore.data
        .map { prefs -> prefs[KEY_BUNDLES].orEmpty() }
        .distinctUntilChanged()
        .map { raw ->
            if (raw.isBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<WidgetBundleRecord>>(raw) }
                    .getOrDefault(emptyList())
                    .filter { File(it.bundleDirPath, "preset.json").exists() }
            }
        }
        .onEach { lastBundles = it }
        .flowOn(Dispatchers.IO)

    @Volatile
    var lastConfig: WidgetEngineConfig = WidgetEngineConfig()
        private set

    val config: Flow<WidgetEngineConfig> = preferences.dataStore.data
        .map { prefs -> prefs[KEY_CONFIG].orEmpty() }
        .distinctUntilChanged()
        .map { raw ->
            if (raw.isBlank()) {
                WidgetEngineConfig()
            } else {
                runCatching { json.decodeFromString<WidgetEngineConfig>(raw) }
                    .getOrDefault(WidgetEngineConfig())
            }
        }
        .onEach { lastConfig = it }
        .flowOn(Dispatchers.IO)

    suspend fun importFromUri(uri: Uri): Result<WidgetBundleRecord> =
        importFromUriWithReport(uri).map { it.record }

    suspend fun importFromUriWithReport(uri: Uri): Result<WidgetImportOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri)
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                readBytesLimited(stream, MAX_IMPORT_BYTES)
            } ?: error("Cannot open selected widget file")

            if (bytes.isEmpty()) error("Selected file is empty")

            if (isZipHeader(bytes)) {
                importZipStreamWithReport(ByteArrayInputStream(bytes), displayName).getOrThrow()
            } else {
                val rawText = bytes.toString(Charsets.UTF_8)
                val extracted = extractWidgetJson(rawText)
                    ?: error("Unsupported file. Pick a .aether, .zip widget pack, or .json file.")
                importJsonStringWithReport(extracted).getOrThrow()
            }
        }
    }

    suspend fun importFontFromUri(uri: Uri): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri) ?: "Custom Font"
            val ext = displayName.substringAfterLast('.', "ttf").lowercase().let {
                if (it == "otf" || it == "ttf") it else "ttf"
            }
            val cleanName = displayName.substringBeforeLast('.').ifBlank { "Custom Font" }
            val destFile = File(directories.widgetFonts, "${UUID.randomUUID()}.$ext")
            val tmpFile = File(directories.widgetFonts, "${UUID.randomUUID()}.tmp")

            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: error("Cannot read selected font file")

            if (tmpFile.length() <= 0L || tmpFile.length() > MAX_FONT_BYTES) {
                tmpFile.delete()
                error("Invalid font file size")
            }

            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }

            // Validate the font actually loads in Android's Typeface parser
            val loaded = runCatching { Typeface.createFromFile(destFile) }.getOrNull()
            if (loaded == null) {
                destFile.delete()
                error("Unsupported font file. Pick a valid .ttf or .otf font.")
            }

            destFile.absolutePath to cleanName
        }
    }

    suspend fun saveStyleOverride(bundleId: String, styleOverride: WidgetStyleOverride) =
        withContext(Dispatchers.IO) {
            val updated = updateConfig { cfg ->
                val next = cfg.styleOverrides.toMutableMap()
                if (styleOverride.isDefault()) {
                    next.remove(bundleId)
                } else {
                    next[bundleId] = styleOverride
                }
                cfg.copy(styleOverrides = next)
            }
            refreshAllWidgets(updated)
            scheduleGeneratedPreviewsForBundle(bundleId, updated)
        }

    suspend fun resetStyleOverride(bundleId: String) = withContext(Dispatchers.IO) {
        val updated = updateConfig { cfg ->
            cfg.copy(styleOverrides = cfg.styleOverrides - bundleId)
        }
        refreshAllWidgets(updated)
        scheduleGeneratedPreviewsForBundle(bundleId, updated)
    }

    suspend fun importJsonString(rawJson: String): Result<WidgetBundleRecord> =
        importJsonStringWithReport(rawJson).map { it.record }

    suspend fun importJsonStringWithReport(rawJson: String): Result<WidgetImportOutcome> =
        withContext(Dispatchers.IO) {
            val cleaned = extractWidgetJson(rawJson)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("No valid widget JSON found in clipboard or file")
                )
            val id = UUID.randomUUID().toString()
            val bundleDir = File(directories.widgets, id)
            try {
                val report = PresetJson.decodeWithRepair(cleaned)
                val preset = report.preset
                bundleDir.mkdirs()
                val formatted = if (report.rootWasWrapped) {
                    PresetJson.prettySerializer.encodeToString(preset)
                } else {
                    runCatching { PresetJson.prettyPrint(cleaned) }
                        .getOrElse { PresetJson.prettySerializer.encodeToString(preset) }
                }
                writeTextAtomic(File(bundleDir, "preset.json"), formatted)

                val record = WidgetBundleRecord(
                    id = id,
                    name = preset.name.ifBlank { "Widget" },
                    author = preset.author,
                    bundleDirPath = bundleDir.absolutePath,
                    canvasWidth = preset.canvas.width,
                    canvasHeight = preset.canvas.height,
                    addedAtEpochMs = System.currentTimeMillis()
                )
                updateBundles { listOf(record) + it }

                val missingAssets = countMissingStaticAssets(preset, bundleDir)
                val summary = buildImportSummary(
                    name = record.name,
                    report = report,
                    missingAssets = missingAssets,
                    suggestZipForAssets = true
                )
                Result.success(WidgetImportOutcome(record = record, summaryMessage = summary))
            } catch (t: Throwable) {
                bundleDir.deleteRecursively()
                Result.failure(t)
            }
        }

    suspend fun createNewBundle(preset: WidgetPreset): Result<WidgetBundleRecord> =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val bundleDir = File(directories.widgets, id)
            try {
                bundleDir.mkdirs()
                val cleanName = preset.name.trim().ifBlank { "Untitled Widget" }
                val finalPreset = preset.copy(
                    schemaVersion = 2,
                    id = preset.id.trim().ifBlank { id.take(8) },
                    name = cleanName
                )
                val formatted = PresetJson.prettySerializer.encodeToString(finalPreset)
                writeTextAtomic(File(bundleDir, "preset.json"), formatted)

                val record = WidgetBundleRecord(
                    id = id,
                    name = cleanName,
                    author = finalPreset.author,
                    bundleDirPath = bundleDir.absolutePath,
                    canvasWidth = finalPreset.canvas.width,
                    canvasHeight = finalPreset.canvas.height,
                    addedAtEpochMs = System.currentTimeMillis()
                )
                updateBundles { listOf(record) + it }
                Result.success(record)
            } catch (t: Throwable) {
                bundleDir.deleteRecursively()
                Result.failure(t)
            }
        }

    suspend fun importBundleImageAsset(
        bundleId: String,
        uri: Uri
    ): Result<String> = importBundleImageAssetWithSize(bundleId, uri).map { it.relativePath }

    suspend fun importBundleImageAssetWithSize(
        bundleId: String,
        uri: Uri
    ): Result<ImportedImageAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val current = bundles.first()
            val target = current.firstOrNull { it.id == bundleId }
                ?: error("Widget not found")

            val decoded = decodeDownscaledImageFromUri(uri, MAX_IMAGE_ASSET_DIM_PX)
                ?: error("Could not decode selected image")

            val outW = decoded.width.coerceAtLeast(1)
            val outH = decoded.height.coerceAtLeast(1)
            val assetsDir = File(target.bundleDirPath, "assets").apply { mkdirs() }
            val fileName = "img_${System.currentTimeMillis()}.png"
            val destFile = File(assetsDir, fileName)
            try {
                FileOutputStream(destFile).use { out ->
                    if (!decoded.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        error("Could not encode image asset")
                    }
                    out.flush()
                }
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }

            ImportedImageAsset(
                relativePath = "assets/$fileName",
                width = outW,
                height = outH
            )
        }
    }

    suspend fun importBundleFontAsset(
        bundleId: String,
        uri: Uri
    ): Result<Pair<String, String>> =
        importBundleFontAssetInternal(bundleId, uri, staged = false)
            .map { (_, finalRel, cleanName) -> finalRel to cleanName }

    suspend fun stageBundleFontAsset(
        bundleId: String,
        uri: Uri
    ): Result<Triple<String, String, String>> =
        importBundleFontAssetInternal(bundleId, uri, staged = true)

    private suspend fun importBundleFontAssetInternal(
        bundleId: String,
        uri: Uri,
        staged: Boolean
    ): Result<Triple<String, String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val current = bundles.first()
            val target = current.firstOrNull { it.id == bundleId }
                ?: error("Widget not found")

            val displayName = queryDisplayName(uri) ?: "Custom Font"
            val ext = displayName.substringAfterLast('.', "ttf").lowercase().let {
                if (it == "otf" || it == "ttf") it else "ttf"
            }
            val cleanName = displayName.substringBeforeLast('.').ifBlank { "Custom Font" }
            val safeSlug = cleanName.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(28)
                .ifBlank { "font" }

            val fontsDir = File(target.bundleDirPath, "fonts").apply { mkdirs() }
            val finalFileName = "${safeSlug}_${System.currentTimeMillis()}.$ext"
            val writeFileName = if (staged) {
                ".staged_${safeSlug}_${System.nanoTime()}.$ext"
            } else {
                finalFileName
            }
            val destFile = File(fontsDir, writeFileName)
            val tmpFile = File(fontsDir, "${UUID.randomUUID()}.tmp")

            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: error("Cannot read selected font file")

            if (tmpFile.length() <= 0L || tmpFile.length() > MAX_FONT_BYTES) {
                tmpFile.delete()
                error("Invalid font file size")
            }

            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }

            val loaded = runCatching { Typeface.createFromFile(destFile) }.getOrNull()
            if (loaded == null) {
                destFile.delete()
                error("Unsupported font file. Pick a valid .ttf or .otf font.")
            }

            Triple("fonts/$writeFileName", "fonts/$finalFileName", cleanName)
        }
    }

    private fun decodeDownscaledImageFromUri(uri: Uri, maxDimPx: Int): Bitmap? {
        // Prefer ImageDecoder (API 28+, minSdk=29): single-pass, handles HEIC/AVIF/WebP + EXIF rotation.
        val viaDecoder = runCatching {
            val source = ImageDecoder.createSource(appContext.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val srcW = info.size.width
                val srcH = info.size.height
                val longEdge = max(srcW, srcH)
                if (longEdge > maxDimPx && srcW > 0 && srcH > 0) {
                    val scale = maxDimPx.toFloat() / longEdge.toFloat()
                    val dstW = (srcW * scale).roundToInt().coerceAtLeast(1)
                    val dstH = (srcH * scale).roundToInt().coerceAtLeast(1)
                    decoder.setTargetSize(dstW, dstH)
                }
            }
        }.getOrNull()
        if (viaDecoder != null && viaDecoder.width > 0 && viaDecoder.height > 0) {
            return viaDecoder
        }

        // Fallback: read stream ONCE into memory (capped) so single-use content providers never return empty on 2nd open.
        val bytes = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                readBytesLimited(stream, MAX_IMAGE_IMPORT_BYTES)
            }
        }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sample = 1
        while (max(srcW, srcH) / (sample * 2) >= maxDimPx) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null

        val longEdge = max(sampled.width, sampled.height)
        if (longEdge <= maxDimPx) return sampled

        val scale = maxDimPx.toFloat() / longEdge.toFloat()
        val dstW = (sampled.width * scale).roundToInt().coerceAtLeast(1)
        val dstH = (sampled.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(sampled, dstW, dstH, true)
        if (scaled !== sampled && !sampled.isRecycled) {
            sampled.recycle()
        }
        return scaled
    }

    suspend fun updateBundlePresetJson(
        bundleId: String,
        rawJson: String
    ): Result<Pair<WidgetBundleRecord, Int>> =
        writeBundlePresetJsonInternal(bundleId, rawJson, refreshAfter = true)

    suspend fun updatePresetAndClearLegacyOverride(
        bundleId: String,
        rawJson: String
    ): Result<Pair<WidgetBundleRecord, Int>> = withContext(Dispatchers.IO) {
        val res = writeBundlePresetJsonInternal(bundleId, rawJson, refreshAfter = false)
        if (res.isSuccess) {
            val bundleRecord = res.getOrNull()?.first
            if (bundleRecord != null) {
                runCatching {
                    val legacyFile = File(bundleRecord.bundleDirPath, "style_override.json")
                    if (legacyFile.exists()) legacyFile.delete()
                }
            }
            val updatedCfg = updateConfig { cfg ->
                if (bundleId in cfg.styleOverrides) {
                    cfg.copy(styleOverrides = cfg.styleOverrides - bundleId)
                } else {
                    cfg
                }
            }
            refreshAllWidgets(updatedCfg)
            if (bundleRecord != null) {
                scheduleGeneratedPreviewsForBundle(bundleRecord.id, updatedCfg, bundleOverride = bundleRecord)
            }
        }
        res
    }

    private suspend fun writeBundlePresetJsonInternal(
        bundleId: String,
        rawJson: String,
        refreshAfter: Boolean
    ): Result<Pair<WidgetBundleRecord, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val candidate = extractWidgetJson(rawJson) ?: rawJson
            val report = PresetJson.decodeWithRepair(candidate)
            val preset = report.preset

            val current = bundles.first()
            val target = current.firstOrNull { it.id == bundleId }
                ?: error("Widget not found")

            val presetFile = File(target.bundleDirPath, "preset.json")
            val toWrite = PresetJson.sanitizeJsonText(candidate)
            writeTextAtomic(presetFile, toWrite)
            presetCache.remove(presetFile.absolutePath)
            RemoteViewsDispatcher.invalidatePresetCache(presetFile.absolutePath)

            val updated = target.copy(
                name = preset.name.ifBlank { target.name },
                author = preset.author,
                canvasWidth = preset.canvas.width,
                canvasHeight = preset.canvas.height
            )
            updateBundles { list -> list.map { if (it.id == bundleId) updated else it } }
            if (refreshAfter) {
                val cfg = config.first()
                refreshAllWidgets(cfg)
                scheduleGeneratedPreviewsForBundle(bundleId, cfg, bundleOverride = updated)
            }
            updated to report.skippedLayers
        }
    }

    suspend fun downloadBundleArchive(bundleId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val archiveFile = exportBundleArchive(bundleId).getOrThrow()
            saveFileToDownloads(
                subFolder = "Aether/Widgets",
                fileName = archiveFile.name,
                sourceFile = archiveFile
            )
        }
    }

    suspend fun setGroupExpanded(groupName: String, expanded: Boolean) = withContext(Dispatchers.IO) {
        val clean = groupName.trim()
        if (clean.isEmpty()) return@withContext
        updateConfig { cfg ->
            cfg.copy(expandedGroups = cfg.expandedGroups + (clean to expanded))
        }
    }

    suspend fun renameWidgetGroup(oldName: String, newName: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val from = oldName.trim()
            val to = newName.trim().take(48)
            require(from.isNotEmpty()) { "Current group name is empty" }
            require(to.isNotEmpty()) { "Group name cannot be empty" }
            if (from == to) return@runCatching 0

            var renamedCount = 0
            updateBundles { current ->
                current.map { record ->
                    if (record.groupName?.trim() == from) {
                        renamedCount++
                        record.copy(groupName = to)
                    } else {
                        record
                    }
                }
            }
            if (renamedCount > 0) {
                updateConfig { cfg ->
                    val oldState = cfg.expandedGroups[from]
                    val nextMap = cfg.expandedGroups.toMutableMap()
                    nextMap.remove(from)
                    if (oldState != null && to !in nextMap) {
                        nextMap[to] = oldState
                    }
                    cfg.copy(expandedGroups = nextMap)
                }
            }
            renamedCount
        }
    }

    /**
     * Backfills `sourceThemeId` for legacy bundled widgets whose `groupName` matches a unique
     * installed theme title. Duplicate theme titles are skipped to avoid wrong delete links.
     */
    suspend fun backfillThemeLinks(
        themes: List<Pair<String, String>>
    ): Int = withContext(Dispatchers.IO) {
        var linkedCount = 0
        updateBundles { list ->
            val (next, count) = applyThemeLinkBackfill(list, themes)
            linkedCount = count
            next
        }
        linkedCount
    }

    suspend fun exportWidgetGroupPackToDownloads(groupName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanGroup = groupName.trim()
            val members = bundles.first().filter { it.groupName?.trim() == cleanGroup }
            require(members.isNotEmpty()) { "No widgets found in '$cleanGroup'" }

            val groupSlug = cleanGroup.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "aether_group" }
            val packFileName = "${groupSlug}_widgets.zip"
            val packTemp = File(directories.widgetExports, packFileName)
            if (packTemp.exists()) packTemp.delete()

            val usedEntryNames = mutableSetOf<String>()
            ZipOutputStream(FileOutputStream(packTemp).buffered()).use { zos ->
                for (member in members) {
                    val archive = exportBundleArchive(member.id).getOrThrow()
                    val entryName = uniqueArchiveSlug(archive.name, usedEntryNames)
                    zos.putNextEntry(ZipEntry(entryName))
                    archive.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }

            try {
                saveFileToDownloads(
                    subFolder = "Aether/Widgets",
                    fileName = packFileName,
                    sourceFile = packTemp
                )
            } finally {
                runCatching { packTemp.delete() }
            }
        }
    }

    suspend fun exportBundlesForMtzAttach(
        bundleIds: List<String>,
        stageDir: File
    ): Result<List<Pair<String, String>>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!stageDir.exists()) stageDir.mkdirs()
            val usedNames = mutableSetOf<String>()
            val results = mutableListOf<Pair<String, String>>()
            for (id in bundleIds.distinct()) {
                val archive = exportBundleArchive(id).getOrThrow()
                val uniqueName = uniqueArchiveSlug(archive.name, usedNames)
                val dest = File(stageDir, uniqueName)
                archive.copyTo(dest, overwrite = true)
                results.add(uniqueName to dest.absolutePath)
            }
            results
        }
    }

    private fun uniqueArchiveSlug(rawFileName: String, used: MutableSet<String>): String {
        val base = rawFileName.substringBeforeLast('.').ifBlank { "widget" }
        val ext = rawFileName.substringAfterLast('.', "aether")
        var candidate = "$base.$ext"
        var index = 2
        while (!used.add(candidate.lowercase(Locale.US))) {
            candidate = "${base}_$index.$ext"
            index++
        }
        return candidate
    }

    private fun saveFileToDownloads(
        subFolder: String,
        fileName: String,
        sourceFile: File
    ): String {
        val resolver = appContext.contentResolver
        val cleanSub = subFolder.trim('/')
        val relPath = if (cleanSub.isEmpty()) {
            "${Environment.DIRECTORY_DOWNLOADS}/"
        } else {
            "${Environment.DIRECTORY_DOWNLOADS}/$cleanSub/"
        }

        // Remove any prior app-owned copy so Android preserves the exact filename (e.g. .aether / .zip)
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
            // Keep application/octet-stream so MediaProvider never appends .txt/.bin to .aether or .zip exports
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not save $fileName to Downloads")

        try {
            resolver.openOutputStream(uri, "w")?.use { output ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(output, bufferSize = 32 * 1024)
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
        return if (cleanSub.isEmpty()) "Downloads/$savedName" else "Downloads/$cleanSub/$savedName"
    }

    fun extractWidgetJson(rawInput: String): String? {
        val text = rawInput.trimStart('\uFEFF').trim()
        if (text.isEmpty()) return null

        // 1. Check Markdown fenced code blocks first (common when copying directly from AI chats)
        val fenceRegex = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)```")
        val fencedCandidates = fenceRegex.findAll(text)
            .mapNotNull { extractBalancedJsonObject(it.groupValues[1]) }
            .toList()
        if (fencedCandidates.isNotEmpty()) {
            return fencedCandidates.firstOrNull { it.contains("\"layers\"") || it.contains("\"canvas\"") }
                ?: fencedCandidates.maxByOrNull { it.length }
        }

        // 2. Otherwise find the balanced top-level JSON object anywhere in the pasted text
        return extractBalancedJsonObject(text)
    }

    private fun extractBalancedJsonObject(input: String): String? {
        val trimmed = input.trim()
        val start = trimmed.indexOf('{')
        if (start < 0) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until trimmed.length) {
            val ch = trimmed[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return trimmed.substring(start, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    suspend fun importZipStream(inputStream: InputStream): Result<WidgetBundleRecord> =
        importZipStreamWithReport(inputStream, null).map { it.record }

    private data class PendingWidgetImport(
        val record: WidgetBundleRecord,
        val summaryMessage: String,
        val styleOverride: WidgetStyleOverride? = null,
        val copiedFontPaths: List<String> = emptyList()
    )

    private class PackImportAccumulator(
        val seenPresetHashes: MutableSet<String>? = null
    ) {
        val items = mutableListOf<PendingWidgetImport>()
        var skipped: Int = 0
        var duplicates: Int = 0
    }

    suspend fun importZipStreamWithReport(
        inputStream: InputStream,
        displayName: String? = null
    ): Result<WidgetImportOutcome> =
        withContext(Dispatchers.IO) {
            val stageDir = File(directories.widgets, ".import_stage_${UUID.randomUUID()}")
            var accumulator = PackImportAccumulator()
            try {
                SafeZipExtractor.extract(
                    inputStream = inputStream,
                    destinationDir = stageDir,
                    limits = WIDGET_PACK_ZIP_LIMITS
                )

                val isMultiWidgetPack = isMultiWidgetPackDirectory(stageDir)
                val seenHashes = if (isMultiWidgetPack) loadExistingPresetHashes() else null
                accumulator = PackImportAccumulator(seenPresetHashes = seenHashes)

                collectWidgetsFromDirectory(
                    rootDir = stageDir,
                    depth = 0,
                    accumulator = accumulator
                )

                if (accumulator.items.isEmpty()) {
                    if (accumulator.duplicates > 0 && accumulator.skipped == 0) {
                        val dupLabel = if (accumulator.duplicates == 1) "1 widget" else "${accumulator.duplicates} widgets"
                        error("Already in library ($dupLabel skipped)")
                    }
                    error("No widget bundles found in archive (expected .aether bundles or preset.json)")
                }

                val packGroupName = if (isMultiWidgetPack) {
                    displayName
                        ?.substringAfterLast('/')
                        ?.substringBeforeLast('.')
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                val finalItems = if (packGroupName != null) {
                    accumulator.items.map { it.copy(record = it.record.copy(groupName = packGroupName)) }
                } else {
                    accumulator.items
                }

                commitPendingImports(finalItems)

                val records = finalItems.map { it.record }
                val summaryMsg = if (finalItems.size == 1 && accumulator.skipped == 0 && accumulator.duplicates == 0) {
                    finalItems.first().summaryMessage
                } else {
                    buildPackImportSummary(
                        importedCount = records.size,
                        skippedCount = accumulator.skipped,
                        duplicateCount = accumulator.duplicates,
                        displayName = displayName
                    )
                }

                Result.success(
                    WidgetImportOutcome(
                        record = records.first(),
                        summaryMessage = summaryMsg,
                        records = records,
                        skippedCount = accumulator.skipped,
                        duplicateCount = accumulator.duplicates
                    )
                )
            } catch (t: Throwable) {
                accumulator.items.forEach { cleanupPendingImport(it) }
                Result.failure(t)
            } finally {
                runCatching { stageDir.deleteRecursively() }
            }
        }

    /**
     * Scans an imported .mtz archive strictly inside the canonical `aether_widgets/` folder
     * (single source of truth) without touching MIUI/HyperOS theme modules.
     * Inside `aether_widgets/`, supports .aether bundles, .zip packs, preset.json folders, or .json files.
     * Skips exact duplicates already present in the library by normalized preset.json SHA-256 hash.
     */
    suspend fun importBundledWidgetsFromMtz(
        mtzFile: File,
        groupName: String? = null,
        sourceThemeId: String? = null
    ): Result<BundledWidgetsImportResult> =
        withContext(Dispatchers.IO) {
            if (!mtzFile.isFile) {
                return@withContext Result.success(BundledWidgetsImportResult())
            }
            var stageDir: File? = null
            var accumulator = PackImportAccumulator()
            try {
                val extractedCount = ZipFile(mtzFile).use { zip ->
                    val matchingEntries = zip.entries().asSequence()
                        .filter { entry ->
                            if (entry.isDirectory) return@filter false
                            val norm = normalizeArchiveEntryPath(entry.name) ?: return@filter false
                            isMtzBundledWidgetEntry(norm)
                        }
                        .toList()

                    if (matchingEntries.isEmpty()) {
                        return@use 0
                    }

                    val dir = File(directories.widgets, ".mtz_widgets_stage_${UUID.randomUUID()}")
                    if (!dir.exists()) dir.mkdirs()
                    stageDir = dir
                    val canonicalRoot = dir.canonicalFile
                    val canonicalPrefix = canonicalRoot.path + File.separator
                    val buffer = ByteArray(16 * 1024)
                    var totalBytes = 0L
                    var entryCount = 0

                    for (entry in matchingEntries) {
                        val norm = normalizeArchiveEntryPath(entry.name) ?: continue
                        entryCount++
                        if (entryCount > WIDGET_PACK_ZIP_LIMITS.maxEntries) {
                            accumulator.skipped++
                            break
                        }

                        val target = File(canonicalRoot, norm).canonicalFile
                        if (!target.path.startsWith(canonicalPrefix)) continue
                        target.parentFile?.mkdirs()

                        var entryBytes = 0L
                        var exceeded = false
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(target).use { output ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    entryBytes += read
                                    totalBytes += read
                                    if (entryBytes > WIDGET_PACK_ZIP_LIMITS.maxSingleEntryBytes ||
                                        totalBytes > WIDGET_PACK_ZIP_LIMITS.maxTotalBytes
                                    ) {
                                        exceeded = true
                                        break
                                    }
                                    output.write(buffer, 0, read)
                                }
                            }
                        }
                        if (exceeded) {
                            runCatching { target.delete() }
                            accumulator.skipped++
                        }
                    }
                    entryCount
                }

                val targetStage = stageDir
                if (extractedCount == 0 || targetStage == null) {
                    return@withContext Result.success(BundledWidgetsImportResult())
                }

                val preSkipped = accumulator.skipped
                accumulator = PackImportAccumulator(seenPresetHashes = loadExistingPresetHashes()).apply {
                    skipped = preSkipped
                }

                collectWidgetsFromDirectory(
                    rootDir = targetStage,
                    depth = 0,
                    accumulator = accumulator
                )

                val normalizedGroup = groupName?.trim()?.takeIf { it.isNotEmpty() }
                val normalizedSourceId = sourceThemeId?.trim()?.takeIf { it.isNotEmpty() }
                val finalItems = if (normalizedGroup != null || normalizedSourceId != null) {
                    accumulator.items.map {
                        it.copy(
                            record = it.record.copy(
                                groupName = normalizedGroup ?: it.record.groupName,
                                sourceThemeId = normalizedSourceId ?: it.record.sourceThemeId
                            )
                        )
                    }
                } else {
                    accumulator.items
                }

                if (finalItems.isNotEmpty()) {
                    commitPendingImports(finalItems)
                }

                Result.success(
                    BundledWidgetsImportResult(
                        importedRecords = finalItems.map { it.record },
                        skippedCount = accumulator.skipped,
                        duplicateCount = accumulator.duplicates
                    )
                )
            } catch (t: Throwable) {
                accumulator.items.forEach { cleanupPendingImport(it) }
                Result.failure(t)
            } finally {
                stageDir?.let { runCatching { it.deleteRecursively() } }
            }
        }

    private suspend fun commitPendingImports(items: List<PendingWidgetImport>) {
        if (items.isEmpty()) return
        val overrideUpdates = items.mapNotNull { item ->
            item.styleOverride?.let { item.record.id to it }
        }
        if (overrideUpdates.isNotEmpty()) {
            updateConfig { cfg ->
                cfg.copy(styleOverrides = cfg.styleOverrides + overrideUpdates)
            }
        }
        val newRecords = items.map { it.record }
        updateBundles { existing -> newRecords + existing }
    }

    private fun collectWidgetsFromDirectory(
        rootDir: File,
        depth: Int,
        accumulator: PackImportAccumulator
    ) {
        if (!rootDir.isDirectory) return
        val allFiles = rootDir.walkTopDown()
            .maxDepth(4)
            .filter { file -> file.isFile && !isIgnoredPackFile(file) }
            .sortedBy { it.relativeTo(rootDir).path.lowercase(Locale.US) }
            .toList()

        // 1. Recursively unpack nested .aether or .zip widget archives
        val nestedArchives = allFiles.filter { file ->
            val ext = file.extension.lowercase(Locale.US)
            (ext == "aether" || ext == "zip") && isZipFile(file)
        }
        if (depth < MAX_PACK_NESTING_DEPTH) {
            for (archive in nestedArchives) {
                val nestedStage = File(directories.widgets, ".import_nested_${UUID.randomUUID()}")
                val beforeCount = accumulator.items.size
                val beforeDupCount = accumulator.duplicates
                try {
                    FileInputStream(archive).use { fis ->
                        SafeZipExtractor.extract(
                            inputStream = fis,
                            destinationDir = nestedStage,
                            limits = WIDGET_PACK_ZIP_LIMITS
                        )
                    }
                    collectWidgetsFromDirectory(
                        rootDir = nestedStage,
                        depth = depth + 1,
                        accumulator = accumulator
                    )
                    if (accumulator.items.size == beforeCount &&
                        accumulator.duplicates == beforeDupCount &&
                        archive.extension.equals("aether", ignoreCase = true)
                    ) {
                        accumulator.skipped++
                    }
                } catch (_: Throwable) {
                    accumulator.skipped++
                } finally {
                    runCatching { nestedStage.deleteRecursively() }
                }
            }
        }

        // 2. Import directories containing a canonical preset.json (including assets/fonts/style_override.json)
        val consumedCanonicalDirs = mutableSetOf<File>()
        val presetFiles = allFiles.filter { it.name.equals("preset.json", ignoreCase = true) }
        for (presetFile in presetFiles) {
            val bundleSrcDir = presetFile.parentFile ?: rootDir
            val canonicalDir = runCatching { bundleSrcDir.canonicalFile }.getOrElse { bundleSrcDir }
            if (canonicalDir in consumedCanonicalDirs) continue
            val seenHashes = accumulator.seenPresetHashes
            if (seenHashes != null) {
                val presetHash = runCatching {
                    normalizedPresetSha256(presetFile.readText(Charsets.UTF_8))
                }.getOrNull()
                if (presetHash != null && presetHash in seenHashes) {
                    consumedCanonicalDirs.add(canonicalDir)
                    accumulator.duplicates++
                    continue
                }
            }
            val pending = runCatching {
                importExtractedBundleDir(bundleSrcDir = bundleSrcDir, presetSourceFile = presetFile)
            }.getOrNull()
            if (pending != null) {
                consumedCanonicalDirs.add(canonicalDir)
                val outPresetHash = runCatching {
                    val canonicalPreset = File(pending.record.bundleDirPath, "preset.json")
                    normalizedPresetSha256(canonicalPreset.readText(Charsets.UTF_8))
                }.getOrNull()
                if (seenHashes != null && outPresetHash != null && !seenHashes.add(outPresetHash)) {
                    cleanupPendingImport(pending)
                    accumulator.duplicates++
                } else {
                    accumulator.items.add(pending)
                }
            } else {
                accumulator.skipped++
            }
        }

        // 3. Import standalone *.json widget presets
        val ignoredJsonNames = setOf(
            "preset.json",
            "style_override.json",
            "manifest.json",
            "pack.json",
            "package.json",
            "tsconfig.json"
        )
        val standaloneJsonCandidates = allFiles.filter { file ->
            if (!file.extension.equals("json", ignoreCase = true)) return@filter false
            if (file.name.lowercase(Locale.US) in ignoredJsonNames) return@filter false
            if (file.length() <= 0L || file.length() > MAX_CANDIDATE_JSON_BYTES) return@filter false
            val parentCanon = runCatching { (file.parentFile ?: rootDir).canonicalFile }.getOrNull()
            if (parentCanon != null && consumedCanonicalDirs.any { consumed ->
                    parentCanon == consumed || parentCanon.path.startsWith(consumed.path + File.separator)
                }
            ) {
                return@filter false
            }
            val txt = runCatching { file.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            txt.contains("\"layers\"")
        }

        val candidatesByParent = standaloneJsonCandidates.groupBy { file ->
            runCatching { (file.parentFile ?: rootDir).canonicalFile }.getOrElse { file.parentFile ?: rootDir }
        }

        for ((parentCanon, jsonFiles) in candidatesByParent) {
            val hasNestedInParent = nestedArchives.any { arch ->
                val archParent = runCatching { (arch.parentFile ?: rootDir).canonicalFile }.getOrNull()
                archParent == parentCanon
            }
            if (jsonFiles.size == 1 && !hasNestedInParent) {
                val singleJson = jsonFiles.first()
                val seenHashes = accumulator.seenPresetHashes
                if (seenHashes != null) {
                    val presetHash = runCatching {
                        normalizedPresetSha256(singleJson.readText(Charsets.UTF_8))
                    }.getOrNull()
                    if (presetHash != null && presetHash in seenHashes) {
                        consumedCanonicalDirs.add(parentCanon)
                        accumulator.duplicates++
                        continue
                    }
                }
                val pending = runCatching {
                    importExtractedBundleDir(
                        bundleSrcDir = singleJson.parentFile ?: rootDir,
                        presetSourceFile = singleJson
                    )
                }.getOrNull()
                if (pending != null) {
                    consumedCanonicalDirs.add(parentCanon)
                    val outPresetHash = runCatching {
                        val canonicalPreset = File(pending.record.bundleDirPath, "preset.json")
                        normalizedPresetSha256(canonicalPreset.readText(Charsets.UTF_8))
                    }.getOrNull()
                    if (seenHashes != null && outPresetHash != null && !seenHashes.add(outPresetHash)) {
                        cleanupPendingImport(pending)
                        accumulator.duplicates++
                    } else {
                        accumulator.items.add(pending)
                    }
                } else {
                    accumulator.skipped++
                }
            } else {
                for (jsonFile in jsonFiles) {
                    val seenHashes = accumulator.seenPresetHashes
                    val rawHash = if (seenHashes != null) {
                        runCatching {
                            val rawText = jsonFile.readText(Charsets.UTF_8)
                            normalizedPresetSha256(extractWidgetJson(rawText) ?: rawText)
                        }.getOrNull()
                    } else null
                    if (seenHashes != null && rawHash != null && rawHash in seenHashes) {
                        accumulator.duplicates++
                        continue
                    }
                    val pending = runCatching { importStandaloneJsonFile(jsonFile) }.getOrNull()
                    if (pending != null) {
                        val outPresetHash = runCatching {
                            val canonicalPreset = File(pending.record.bundleDirPath, "preset.json")
                            normalizedPresetSha256(canonicalPreset.readText(Charsets.UTF_8))
                        }.getOrNull()
                        if (seenHashes != null && outPresetHash != null && !seenHashes.add(outPresetHash)) {
                            cleanupPendingImport(pending)
                            accumulator.duplicates++
                        } else {
                            accumulator.items.add(pending)
                        }
                    } else {
                        accumulator.skipped++
                    }
                }
            }
        }
    }

    private fun importExtractedBundleDir(
        bundleSrcDir: File,
        presetSourceFile: File
    ): PendingWidgetImport {
        val rawPresetText = presetSourceFile.readText(Charsets.UTF_8)
        val report = PresetJson.decodeWithRepair(rawPresetText)
        val preset = report.preset

        val id = UUID.randomUUID().toString()
        val destDir = File(directories.widgets, id)
        val copiedFonts = mutableListOf<String>()
        try {
            if (!destDir.exists()) destDir.mkdirs()
            copyBundleTreeExcludingArchives(bundleSrcDir, destDir)

            val canonicalPresetFile = File(destDir, "preset.json")
            val outText = if (report.rootWasWrapped) {
                PresetJson.prettySerializer.encodeToString(preset)
            } else {
                rawPresetText
            }
            writeTextAtomic(canonicalPresetFile, outText)

            val missingAssets = countMissingStaticAssets(preset, destDir)
            val recordName = preset.name.ifBlank {
                presetSourceFile.nameWithoutExtension.takeUnless { it.equals("preset", ignoreCase = true) }
                    ?.ifBlank { null }
                    ?: "Widget"
            }
            val summaryMsg = buildImportSummary(
                name = recordName,
                report = report,
                missingAssets = missingAssets,
                suggestZipForAssets = false
            )

            val record = WidgetBundleRecord(
                id = id,
                name = recordName,
                author = preset.author,
                bundleDirPath = destDir.absolutePath,
                canvasWidth = preset.canvas.width,
                canvasHeight = preset.canvas.height,
                addedAtEpochMs = System.currentTimeMillis()
            )

            val (resolvedOverride, copiedFontPath) = loadStyleOverrideFromBundleDir(destDir)
            if (copiedFontPath != null) copiedFonts.add(copiedFontPath)
            return PendingWidgetImport(
                record = record,
                summaryMessage = summaryMsg,
                styleOverride = resolvedOverride,
                copiedFontPaths = copiedFonts
            )
        } catch (t: Throwable) {
            runCatching { destDir.deleteRecursively() }
            copiedFonts.forEach { path -> runCatching { File(path).delete() } }
            throw t
        }
    }

    private fun importStandaloneJsonFile(jsonFile: File): PendingWidgetImport {
        val rawText = jsonFile.readText(Charsets.UTF_8)
        val cleaned = extractWidgetJson(rawText) ?: rawText
        val report = PresetJson.decodeWithRepair(cleaned)
        val preset = report.preset

        val id = UUID.randomUUID().toString()
        val destDir = File(directories.widgets, id)
        try {
            if (!destDir.exists()) destDir.mkdirs()
            val formatted = runCatching {
                if (report.rootWasWrapped) {
                    PresetJson.prettySerializer.encodeToString(preset)
                } else {
                    PresetJson.prettyPrint(cleaned)
                }
            }.getOrDefault(cleaned)
            writeTextAtomic(File(destDir, "preset.json"), formatted)

            val missingAssets = countMissingStaticAssets(preset, destDir)
            val recordName = preset.name.ifBlank { jsonFile.nameWithoutExtension.ifBlank { "Widget" } }
            val summaryMsg = buildImportSummary(
                name = recordName,
                report = report,
                missingAssets = missingAssets,
                suggestZipForAssets = true
            )

            val record = WidgetBundleRecord(
                id = id,
                name = recordName,
                author = preset.author,
                bundleDirPath = destDir.absolutePath,
                canvasWidth = preset.canvas.width,
                canvasHeight = preset.canvas.height,
                addedAtEpochMs = System.currentTimeMillis()
            )
            return PendingWidgetImport(
                record = record,
                summaryMessage = summaryMsg,
                styleOverride = null
            )
        } catch (t: Throwable) {
            runCatching { destDir.deleteRecursively() }
            throw t
        }
    }

    private fun copyBundleTreeExcludingArchives(srcDir: File, destDir: File) {
        val srcRoot = srcDir.canonicalFile
        val srcPrefix = srcRoot.path + File.separator
        val destRoot = destDir.canonicalFile
        val destPrefix = destRoot.path + File.separator
        srcRoot.walkTopDown().forEach { src ->
            if (src == srcRoot) return@forEach
            if (isIgnoredPackFile(src)) return@forEach
            val canonSrc = runCatching { src.canonicalFile }.getOrNull() ?: return@forEach
            if (!canonSrc.path.startsWith(srcPrefix)) return@forEach
            val rel = canonSrc.relativeTo(srcRoot).path
            val dst = File(destRoot, rel).canonicalFile
            if (!dst.path.startsWith(destPrefix)) return@forEach
            if (canonSrc.isDirectory) {
                dst.mkdirs()
            } else {
                val ext = canonSrc.extension.lowercase(Locale.US)
                if (ext == "aether" || ext == "zip") return@forEach
                dst.parentFile?.mkdirs()
                canonSrc.copyTo(dst, overwrite = true)
            }
        }
    }

    private fun loadStyleOverrideFromBundleDir(bundleRoot: File): Pair<WidgetStyleOverride?, String?> {
        val overrideFile = File(bundleRoot, "style_override.json")
        if (!overrideFile.exists()) return null to null
        val decodedOverride = runCatching {
            json.decodeFromString<WidgetStyleOverride>(overrideFile.readText(Charsets.UTF_8))
        }.getOrNull() ?: return null to null

        val relFont = decodedOverride.customFontPath
        val copiedFontPath = if (!relFont.isNullOrBlank()) {
            runCatching {
                val canonicalRoot = bundleRoot.canonicalFile
                val bundledFont = File(canonicalRoot, relFont).canonicalFile
                if (bundledFont.path.startsWith(canonicalRoot.path + File.separator) && bundledFont.exists()) {
                    val dstFont = File(
                        directories.widgetFonts,
                        "${UUID.randomUUID()}.${bundledFont.extension.ifBlank { "ttf" }}"
                    )
                    bundledFont.copyTo(dstFont, overwrite = true)
                    dstFont.absolutePath
                } else {
                    null
                }
            }.getOrNull()
        } else {
            null
        }
        val resolved = if (copiedFontPath != null) {
            decodedOverride.copy(customFontPath = copiedFontPath)
        } else {
            decodedOverride
        }
        return resolved to copiedFontPath
    }

    private fun cleanupPendingImport(item: PendingWidgetImport) {
        runCatching { File(directories.widgets, item.record.id).deleteRecursively() }
        item.copiedFontPaths.forEach { path ->
            runCatching { File(path).delete() }
        }
    }

    private suspend fun loadExistingPresetHashes(): MutableSet<String> {
        val hashes = mutableSetOf<String>()
        val existing = runCatching { bundles.first() }.getOrDefault(emptyList())
        for (bundle in existing) {
            val presetFile = File(bundle.bundleDirPath, "preset.json")
            if (!presetFile.isFile || presetFile.length() > MAX_CANDIDATE_JSON_BYTES) continue
            runCatching {
                hashes.add(normalizedPresetSha256(presetFile.readText(Charsets.UTF_8)))
            }
        }
        return hashes
    }

    private fun isMultiWidgetPackDirectory(stageDir: File): Boolean {
        if (!stageDir.isDirectory) return false
        val allFiles = stageDir.walkTopDown()
            .maxDepth(4)
            .filter { file -> file.isFile && !isIgnoredPackFile(file) }
            .toList()
        if (allFiles.any { file ->
                val ext = file.extension.lowercase(Locale.US)
                (ext == "aether" || ext == "zip") && isZipFile(file)
            }
        ) {
            return true
        }
        val presetCount = allFiles.count { it.name.equals("preset.json", ignoreCase = true) }
        if (presetCount > 1) return true
        if (presetCount == 1) return false
        val ignoredJsonNames = setOf(
            "preset.json",
            "style_override.json",
            "manifest.json",
            "pack.json",
            "package.json",
            "tsconfig.json"
        )
        val jsonCount = allFiles.count { file ->
            file.extension.equals("json", ignoreCase = true) &&
                file.name.lowercase(Locale.US) !in ignoredJsonNames &&
                file.length() in 1L..MAX_CANDIDATE_JSON_BYTES &&
                runCatching { file.readText(Charsets.UTF_8).contains("\"layers\"") }.getOrDefault(false)
        }
        return jsonCount > 1
    }

    private fun normalizedPresetSha256(rawJson: String): String {
        val normalized = rawJson.replace("\r\n", "\n").replace("\r", "\n").trim()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                append(String.format(Locale.US, "%02x", b))
            }
        }
    }

    private fun isZipFile(file: File): Boolean {
        if (!file.isFile || file.length() < 4L) return false
        return runCatching {
            val header = ByteArray(4)
            FileInputStream(file).use { fis ->
                if (fis.read(header) < 4) return@use false
                isZipHeader(header)
            }
        }.getOrDefault(false)
    }

    private fun isIgnoredPackFile(file: File): Boolean {
        val pathNorm = file.path.replace('\\', '/')
        if (pathNorm.contains("/__MACOSX/") || pathNorm.endsWith("/__MACOSX")) return true
        val name = file.name
        return name.startsWith("._") || name.equals(".DS_Store", ignoreCase = true)
    }

    private fun normalizeArchiveEntryPath(rawName: String): String? {
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/')
        if (segments.any { it == ".." || it.isEmpty() }) return null
        val lower = normalized.lowercase(Locale.US)
        if (lower.startsWith("__macosx/") || lower.contains("/__macosx/")) return null
        val fileName = segments.last()
        if (fileName.startsWith("._") || fileName.equals(".DS_Store", ignoreCase = true)) return null
        return normalized
    }

    private fun isMtzBundledWidgetEntry(normalizedPath: String): Boolean {
        return normalizedPath.lowercase(Locale.US).startsWith(MTZ_AETHER_WIDGETS_PREFIX)
    }

    private fun buildPackImportSummary(
        importedCount: Int,
        skippedCount: Int,
        duplicateCount: Int = 0,
        displayName: String?
    ): String = buildString {
        val label = if (importedCount == 1) "1 widget" else "$importedCount widgets"
        append("Imported $label")
        val packName = displayName
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (packName != null) {
            append(" from '$packName'")
        }
        if (duplicateCount > 0) {
            append(" · $duplicateCount already in library")
        }
        if (skippedCount > 0) {
            append(" · $skippedCount skipped")
        }
    }

    private val presetCache = ConcurrentHashMap<String, Pair<String, WidgetPreset>>()

    fun loadPreset(record: WidgetBundleRecord): WidgetPreset? {
        val file = File(record.bundleDirPath, "preset.json")
        if (!file.exists()) return null
        val stamp = "${file.lastModified()}:${file.length()}"
        val key = file.absolutePath
        presetCache[key]?.let { (cachedStamp, cachedPreset) ->
            if (cachedStamp == stamp) return cachedPreset
        }
        return runCatching { PresetJson.decode(file.readText(Charsets.UTF_8)) }.getOrNull()?.also {
            presetCache[key] = stamp to it
        }
    }

    fun readPresetJson(record: WidgetBundleRecord): String? {
        val file = File(record.bundleDirPath, "preset.json")
        if (!file.exists()) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    suspend fun renameBundle(bundleId: String, newName: String): Result<WidgetBundleRecord> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = newName.trim().take(48)
                require(trimmed.isNotBlank()) { "Widget name cannot be empty" }

                val current = bundles.first()
                val target = current.firstOrNull { it.id == bundleId }
                    ?: error("Widget not found")

                val presetFile = File(target.bundleDirPath, "preset.json")
                if (presetFile.exists()) {
                    val raw = presetFile.readText(Charsets.UTF_8)
                    val updatedRaw = updateJsonTitleField(raw, trimmed)
                    writeTextAtomic(presetFile, updatedRaw)
                    presetCache.remove(presetFile.absolutePath)
                    RemoteViewsDispatcher.invalidatePresetCache(presetFile.absolutePath)
                }

                val updated = target.copy(name = trimmed)
                updateBundles { list -> list.map { if (it.id == bundleId) updated else it } }
                refreshAllWidgets()
                updated
            }
        }

    suspend fun duplicateBundle(bundleId: String): Result<WidgetBundleRecord> =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = bundles.first()
                val source = current.firstOrNull { it.id == bundleId }
                    ?: error("Widget not found")

                val newId = UUID.randomUUID().toString()
                val destDir = File(directories.widgets, newId)
                destDir.mkdirs()

                val srcDir = File(source.bundleDirPath)
                if (srcDir.exists()) {
                    srcDir.copyRecursively(destDir, overwrite = true)
                }

                val copyName = "${source.name} Copy".take(48)
                val presetFile = File(destDir, "preset.json")
                if (presetFile.exists()) {
                    val raw = presetFile.readText(Charsets.UTF_8)
                    writeTextAtomic(presetFile, updateJsonTitleField(raw, copyName))
                }

                val record = WidgetBundleRecord(
                    id = newId,
                    name = copyName,
                    author = source.author,
                    bundleDirPath = destDir.absolutePath,
                    canvasWidth = source.canvasWidth,
                    canvasHeight = source.canvasHeight,
                    addedAtEpochMs = System.currentTimeMillis()
                )

                val currentCfg = config.first()
                val sourceOverride = currentCfg.styleOverrides[bundleId]
                if (sourceOverride != null) {
                    var copiedFontPath = sourceOverride.customFontPath
                    if (!copiedFontPath.isNullOrBlank()) {
                        val srcFont = File(copiedFontPath)
                        if (srcFont.exists()) {
                            val dstFont = File(directories.widgetFonts, "${UUID.randomUUID()}.${srcFont.extension.ifBlank { "ttf" }}")
                            runCatching {
                                srcFont.copyTo(dstFont, overwrite = true)
                                copiedFontPath = dstFont.absolutePath
                            }
                        }
                    }
                    updateConfig { cfg ->
                        cfg.copy(
                            styleOverrides = cfg.styleOverrides + (
                                newId to sourceOverride.copy(customFontPath = copiedFontPath)
                            )
                        )
                    }
                }

                updateBundles { listOf(record) + it }
                record
            }
        }

    suspend fun exportBundleArchive(bundleId: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = bundles.first()
                val target = current.firstOrNull { it.id == bundleId }
                    ?: error("Widget not found")

                val cfg = config.first()
                val styleOverride = cfg.styleOverrides[bundleId] ?: WidgetStyleOverride()

                val safeSlug = target.name.lowercase()
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifBlank { "aether_widget" }
                val outFile = File(directories.widgetExports, "${safeSlug}.aether")
                if (outFile.exists()) outFile.delete()

                val srcDir = File(target.bundleDirPath)
                ZipOutputStream(FileOutputStream(outFile).buffered()).use { zos ->
                    if (srcDir.exists()) {
                        srcDir.walkTopDown().filter { it.isFile }.forEach { file ->
                            val rel = file.relativeTo(srcDir).path.replace('\\', '/')
                            zos.putNextEntry(ZipEntry(rel))
                            file.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }

                    var exportedOverride = styleOverride
                    val fontPath = styleOverride.customFontPath
                    if (!fontPath.isNullOrBlank()) {
                        val fontFile = File(fontPath)
                        if (fontFile.exists()) {
                            val fontEntry = "fonts/custom_override.${fontFile.extension.ifBlank { "ttf" }}"
                            zos.putNextEntry(ZipEntry(fontEntry))
                            fontFile.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                            exportedOverride = styleOverride.copy(customFontPath = fontEntry)
                        }
                    }

                    if (!exportedOverride.isDefault()) {
                        val overrideJson = json.encodeToString(exportedOverride)
                        zos.putNextEntry(ZipEntry("style_override.json"))
                        zos.write(overrideJson.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                    }
                }

                outFile
            }
        }

        // updateJsonTitleField moved to companion object for JVM testability

    suspend fun requestPinToHomeScreen(
        bundle: WidgetBundleRecord,
        preferredSlot: WidgetSlot? = null
    ): PinWidgetResult = withContext(Dispatchers.IO) {
        val manager = AppWidgetManager.getInstance(appContext)
        if (!manager.isRequestPinAppWidgetSupported) {
            return@withContext PinWidgetResult.Unsupported(
                "Your launcher does not support one-tap pinning. Add Aether widget from Home Screen -> Widgets."
            )
        }

        val currentCfg = config.first()
        val slot = preferredSlot
            ?: currentCfg.slotBindings.entries.firstOrNull { it.value == bundle.id }?.key
            ?: WidgetSlot.recommendForCanvas(bundle.canvasWidth, bundle.canvasHeight)

        updateConfig { cfg ->
            val updatedSlots = if (cfg.slotBindings[slot] == null) {
                cfg.slotBindings + (slot to bundle.id)
            } else {
                cfg.slotBindings
            }
            cfg.copy(
                slotBindings = updatedSlots,
                pendingPinBundleId = bundle.id,
                pendingPinSlot = slot,
                pendingPinEpochMs = System.currentTimeMillis()
            )
        }

        val provider = dispatcher.providerComponent(slot)
        val styleOverride = currentCfg.styleOverrides[bundle.id] ?: WidgetStyleOverride()
        val previewViews = runCatching {
            dispatcher.buildPinPreviewRemoteViews(bundle, slot, currentCfg.toggleStates, styleOverride)
        }.getOrNull()
        val extras = Bundle().apply {
            if (previewViews != null) {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, previewViews)
            }
        }

        val callbackIntent = Intent(appContext, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_PIN_SUCCESS
            putExtra(WidgetActionReceiver.EXTRA_BUNDLE_ID, bundle.id)
            putExtra(WidgetActionReceiver.EXTRA_SLOT_NAME, slot.name)
        }
        val reqCode = (bundle.id.hashCode() * 31) xor slot.ordinal
        val successCallback = PendingIntent.getBroadcast(
            appContext,
            reqCode,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val accepted = runCatching {
            manager.requestPinAppWidget(provider, extras, successCallback)
        }.getOrDefault(false)

        if (accepted) {
            PinWidgetResult.Requested(slot)
        } else {
            PinWidgetResult.Unsupported(
                "Launcher blocked pinning. Enable 'Home screen shortcuts' in Aether App Info -> Other permissions."
            )
        }
    }

    suspend fun bindInstance(appWidgetId: Int, bundleId: String, slot: WidgetSlot) =
        withContext(Dispatchers.IO) {
            val prevCfg = config.first()
            val alreadyBoundAndRendered =
                prevCfg.instanceBindings[appWidgetId] == bundleId &&
                    RemoteViewsDispatcher.hasRenderedBundle(appWidgetId, bundleId)
            val updatedCfg = updateConfig { cfg ->
                val clearPending = cfg.pendingPinBundleId == bundleId && cfg.pendingPinSlot == slot
                cfg.copy(
                    instanceBindings = cfg.instanceBindings + (appWidgetId to bundleId),
                    pendingPinBundleId = if (clearPending) null else cfg.pendingPinBundleId,
                    pendingPinSlot = if (clearPending) null else cfg.pendingPinSlot,
                    pendingPinEpochMs = if (clearPending) 0L else cfg.pendingPinEpochMs
                )
            }
            if (alreadyBoundAndRendered) {
                android.util.Log.d("AetherRemoteViews", "skipDuplicateBind id=$appWidgetId bundle=$bundleId slot=$slot")
                return@withContext
            }
            android.util.Log.d("AetherRemoteViews", "pinBind id=$appWidgetId bundle=$bundleId slot=$slot")
            val bundle = bundles.first().firstOrNull { it.id == bundleId }
            val styleOverride = updatedCfg.styleOverrides[bundleId] ?: WidgetStyleOverride()
            dispatcher.updateSingleWidget(appWidgetId, slot, bundle, updatedCfg.toggleStates, styleOverride)
            if (bundle != null) {
                scheduleGeneratedPreview(slot, bundle, updatedCfg)
            }
            WidgetUpdateScheduler.syncUpdateEngine(
                appContext,
                updatedCfg,
                dispatcher.hasAnyActiveWidgets()
            )
            dev.aether.feature.widgets.provider.WidgetLiveService.notifyConfigOrBundlesChanged()
        }

    suspend fun switchPinnedWidgetsForTheme(targetThemeId: String): ThemeWidgetSwapResult =
        withContext(Dispatchers.IO) {
            val cleanThemeId = targetThemeId.trim()
            if (cleanThemeId.isEmpty()) return@withContext ThemeWidgetSwapResult()

            val cfg = config.first()
            val allBundles = bundles.first()
            val activeInstances = mutableListOf<Triple<Int, WidgetSlot, String>>()
            for (slot in WidgetSlot.entries) {
                val ids = dispatcher.getActiveWidgetIds(slot)
                val fallbackId = cfg.slotBindings[slot]
                for (id in ids) {
                    val boundId = cfg.instanceBindings[id] ?: fallbackId ?: continue
                    activeInstances += Triple(id, slot, boundId)
                }
            }
            if (activeInstances.isEmpty()) return@withContext ThemeWidgetSwapResult()

            val targetBundles = allBundles.filter { it.sourceThemeId == cleanThemeId }
            if (targetBundles.isEmpty()) {
                return@withContext ThemeWidgetSwapResult(
                    swappedCount = 0,
                    alreadyMatchedCount = 0,
                    unmatchedCount = activeInstances.size,
                    totalPinnedCount = activeInstances.size
                )
            }

            val byId = allBundles.associateBy { it.id }
            val involvedBundleIds = buildSet {
                activeInstances.forEach { add(it.third) }
                targetBundles.forEach { add(it.id) }
            }
            val presetIdByBundleId = mutableMapOf<String, String>()
            for (bundleId in involvedBundleIds) {
                val rec = byId[bundleId] ?: continue
                val presetFile = File(rec.bundleDirPath, "preset.json")
                val rawId = runCatching {
                    if (presetFile.isFile) extractJsonIdField(presetFile.readText(Charsets.UTF_8)) else null
                }.getOrNull()
                if (!rawId.isNullOrBlank()) {
                    presetIdByBundleId[bundleId] = rawId
                }
            }

            val (candidates, result) = planThemeWidgetSwaps(
                activeInstances = activeInstances,
                bundles = allBundles,
                targetThemeId = cleanThemeId,
                presetIdByBundleId = presetIdByBundleId
            )
            if (candidates.isEmpty()) return@withContext result

            val updatedCfg = updateConfig { current ->
                val nextInstances = current.instanceBindings.toMutableMap()
                val nextOverrides = current.styleOverrides.toMutableMap()
                for (swap in candidates) {
                    nextInstances[swap.appWidgetId] = swap.targetBundleId
                    val merged = mergeNonVisualOverrides(current.styleOverrides[swap.currentBundleId])
                    if (merged != null) {
                        nextOverrides[swap.targetBundleId] = merged
                    } else {
                        nextOverrides.remove(swap.targetBundleId)
                    }
                }
                current.copy(
                    instanceBindings = nextInstances,
                    styleOverrides = nextOverrides
                )
            }

            for (swap in candidates) {
                val targetBundle = byId[swap.targetBundleId] ?: continue
                val styleOverride = updatedCfg.styleOverrides[swap.targetBundleId] ?: WidgetStyleOverride()
                dispatcher.updateSingleWidget(
                    swap.appWidgetId,
                    swap.slot,
                    targetBundle,
                    updatedCfg.toggleStates,
                    styleOverride
                )
            }
            WidgetUpdateScheduler.syncUpdateEngine(
                appContext,
                updatedCfg,
                dispatcher.hasAnyActiveWidgets()
            )
            dev.aether.feature.widgets.provider.WidgetLiveService.notifyConfigOrBundlesChanged()
            result
        }

    suspend fun onWidgetsUpdated(slot: WidgetSlot, appWidgetIds: IntArray) =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            var cfg = config.first()
            val pendingBundleId = cfg.pendingPinBundleId
            val pendingFresh = pendingBundleId != null &&
                cfg.pendingPinSlot == slot &&
                (now - cfg.pendingPinEpochMs) in 0L..PENDING_PIN_TTL_MS

            if (pendingFresh) {
                val unboundNewIds = appWidgetIds.filter { it !in cfg.instanceBindings }
                if (unboundNewIds.isNotEmpty()) {
                    android.util.Log.d("AetherRemoteViews", "onWidgetsUpdated pendingPinBind ids=$unboundNewIds bundle=$pendingBundleId slot=$slot")
                    cfg = updateConfig { current ->
                        val nextInstances = current.instanceBindings.toMutableMap()
                        for (id in unboundNewIds) {
                            nextInstances[id] = pendingBundleId
                        }
                        current.copy(
                            instanceBindings = nextInstances,
                            pendingPinBundleId = null,
                            pendingPinSlot = null,
                            pendingPinEpochMs = 0L
                        )
                    }
                }
            }

            val allBundles = bundles.first().associateBy { it.id }
            val fallbackId = cfg.slotBindings[slot]
            for (id in appWidgetIds) {
                val targetId = cfg.instanceBindings[id] ?: fallbackId
                val isRemoved = targetId == dev.aether.feature.widgets.model.REMOVED_BUNDLE_ID
                val bundle = if (isRemoved) null else targetId?.let { allBundles[it] }
                val styleOverride = bundle?.let { cfg.styleOverrides[it.id] } ?: WidgetStyleOverride()
                dispatcher.updateSingleWidget(id, slot, bundle, cfg.toggleStates, styleOverride, showRemovedPlaceholder = isRemoved)
            }
            WidgetUpdateScheduler.syncUpdateEngine(
                appContext,
                cfg,
                dispatcher.hasAnyActiveWidgets()
            )
        }

    suspend fun removeInstances(appWidgetIds: IntArray) = withContext(Dispatchers.IO) {
        if (appWidgetIds.isEmpty()) return@withContext
        val removedSet = appWidgetIds.toSet()
        val updated = updateConfig { cfg ->
            cfg.copy(instanceBindings = cfg.instanceBindings.filterKeys { it !in removedSet })
        }
        WidgetUpdateScheduler.syncUpdateEngine(
            appContext,
            updated,
            dispatcher.hasAnyActiveWidgets()
        )
        dev.aether.feature.widgets.provider.WidgetLiveService.notifyConfigOrBundlesChanged()
    }

    suspend fun bindSlot(bundleId: String, slot: WidgetSlot?) {
        val updatedConfig = updateConfig { cfg ->
            val mutable = cfg.slotBindings.toMutableMap()
            mutable.entries.removeIf { it.value == bundleId }
            if (slot != null) {
                mutable[slot] = bundleId
            }
            cfg.copy(slotBindings = mutable)
        }
        refreshAllWidgets(updatedConfig)
        if (slot != null) {
            scheduleGeneratedPreviewsForSlot(slot, bundleId, updatedConfig)
        }
    }

    suspend fun setLiveTickEnabled(enabled: Boolean) {
        setUpdateMode(if (enabled) dev.aether.feature.widgets.model.WidgetUpdateMode.STANDARD else dev.aether.feature.widgets.model.WidgetUpdateMode.OFF)
    }

    suspend fun setUpdateMode(mode: dev.aether.feature.widgets.model.WidgetUpdateMode) {
        val updated = updateConfig {
            it.copy(
                updateMode = mode,
                liveTickEnabled = mode != dev.aether.feature.widgets.model.WidgetUpdateMode.OFF
            )
        }
        if (mode == dev.aether.feature.widgets.model.WidgetUpdateMode.REAL_TIME) {
            runCatching {
                dev.aether.feature.widgets.engine.LiveEnginePrivilegedHook.whitelistBackground?.invoke(appContext)
            }
        }
        WidgetUpdateScheduler.syncUpdateEngine(
            appContext,
            updated,
            dispatcher.hasAnyActiveWidgets()
        )
        dev.aether.feature.widgets.provider.WidgetLiveService.notifyConfigOrBundlesChanged()
        if (mode != dev.aether.feature.widgets.model.WidgetUpdateMode.OFF) {
            refreshAllWidgets(updated)
        }
    }

    suspend fun setPauseLiveOnBatterySaver(pause: Boolean) {
        val updated = updateConfig { it.copy(pauseLiveOnBatterySaver = pause) }
        WidgetUpdateScheduler.syncUpdateEngine(
            appContext,
            updated,
            dispatcher.hasAnyActiveWidgets()
        )
        dev.aether.feature.widgets.provider.WidgetLiveService.notifyConfigOrBundlesChanged()
    }

    suspend fun setPauseInApps(pause: Boolean) {
        val updated = updateConfig { it.copy(pauseInApps = pause) }
        dev.aether.feature.widgets.engine.HomeScreenStateStore.setPauseInAppsEnabled(pause)
        WidgetUpdateScheduler.syncUpdateEngine(
            appContext,
            updated,
            dispatcher.hasAnyActiveWidgets()
        )
        dev.aether.feature.widgets.provider.WidgetLiveService.notifyConfigOrBundlesChanged()
    }

    suspend fun setTapAnimationsEnabled(enabled: Boolean) {
        updateConfig { it.copy(tapAnimationsEnabled = enabled) }
    }

    suspend fun toggleStateKey(
        key: String,
        refreshWidgets: Boolean = true
    ): dev.aether.feature.widgets.model.WidgetEngineConfig {
        val updated = updateConfig { cfg ->
            val map = cfg.toggleStates.toMutableMap()
            map[key] = !(map[key] ?: false)
            cfg.copy(toggleStates = map)
        }
        if (refreshWidgets) {
            refreshAllWidgets(updated)
        }
        return updated
    }

    suspend fun cycleStateKey(
        key: String,
        count: Int,
        refreshWidgets: Boolean = true
    ): dev.aether.feature.widgets.model.WidgetEngineConfig {
        val safeCount = count.coerceAtLeast(2)
        val updated = updateConfig { cfg ->
            val map = cfg.cycleStates.toMutableMap()
            val cur = map[key] ?: 0
            map[key] = (cur + 1) % safeCount
            cfg.copy(cycleStates = map)
        }
        if (refreshWidgets) {
            refreshAllWidgets(updated)
        }
        return updated
    }

    suspend fun refreshWeatherAndWidgets() = withContext(Dispatchers.IO) {
        runCatching { WeatherStateStore.refreshIfStale(appContext, force = true) }
        refreshAllWidgets()
    }

    suspend fun deleteBundle(bundleId: String) {
        deleteMany(listOf(bundleId))
    }

    suspend fun deleteMany(bundleIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (bundleIds.isEmpty()) return@withContext
        val idSet = bundleIds.toSet()
        val current = bundles.first()
        current.filter { it.id in idSet }.forEach { record ->
            val presetPath = File(record.bundleDirPath, "preset.json").absolutePath
            presetCache.remove(presetPath)
            RemoteViewsDispatcher.invalidatePresetCache(presetPath)
            runCatching { File(directories.widgets, record.id).deleteRecursively() }
        }
        updateBundles { list -> list.filterNot { it.id in idSet } }
        val updatedCfg = updateConfig { cfg ->
            val nextInstances = cfg.instanceBindings.mapValues { (_, boundId) ->
                if (boundId in idSet) dev.aether.feature.widgets.model.REMOVED_BUNDLE_ID else boundId
            }
            cfg.copy(
                slotBindings = cfg.slotBindings.filterValues { it !in idSet },
                instanceBindings = nextInstances,
                styleOverrides = cfg.styleOverrides.filterKeys { it !in idSet }
            )
        }
        refreshAllWidgets(updatedCfg)
        dev.aether.feature.widgets.provider.WidgetLiveService.notifyConfigOrBundlesChanged()
    }

    suspend fun refreshAllWidgets(overrideConfig: WidgetEngineConfig? = null) =
        withContext(Dispatchers.IO) {
            val allBundles = bundles.first()
            val cfg = overrideConfig ?: config.first()
            val needs = dispatcher.inspectActiveLiveNeeds(allBundles, cfg)
            if (needs.hasWeatherWidgets) {
                runCatching { WeatherStateStore.refreshIfStale(appContext) }
            }
            if (needs.hasPrivilegedVitalWidgets) {
                runCatching { dev.aether.feature.widgets.engine.PrivilegedStateStore.refreshIfStale(appContext) }
            }
            dispatcher.updateAllInstances(allBundles, cfg)
        }

    suspend fun refreshMinuteTickWidgets(overrideConfig: WidgetEngineConfig? = null) =
        withContext(Dispatchers.IO) {
            val allBundles = bundles.first()
            val cfg = overrideConfig ?: config.first()
            val needs = dispatcher.inspectActiveLiveNeeds(allBundles, cfg)
            if (!needs.hasMinuteWidgets) return@withContext
            if (needs.hasWeatherWidgets) {
                runCatching { WeatherStateStore.refreshIfStale(appContext) }
            }
            if (needs.hasPrivilegedVitalWidgets) {
                runCatching { dev.aether.feature.widgets.engine.PrivilegedStateStore.refreshIfStale(appContext) }
            }
            dispatcher.updateMinuteTickInstances(allBundles, cfg)
        }

    suspend fun refreshMediaWidgets(
        overrideConfig: WidgetEngineConfig? = null,
        bypassOptimisticHold: Boolean = true
    ) =
        withContext(Dispatchers.IO) {
            val allBundles = bundles.first()
            val cfg = overrideConfig ?: config.first()
            dispatcher.updateMediaInstances(allBundles, cfg, bypassOptimisticHold)
        }

    suspend fun refreshConnectivityWidgets(
        overrideConfig: WidgetEngineConfig? = null,
        bypassOptimisticHold: Boolean = false
    ) =
        withContext(Dispatchers.IO) {
            val allBundles = bundles.first()
            val cfg = overrideConfig ?: config.first()
            dispatcher.updateConnectivityInstances(allBundles, cfg, bypassOptimisticHold)
        }

    suspend fun refreshCategoryWidgets(
        category: RemoteViewsDispatcher.WidgetEventCategory,
        overrideConfig: WidgetEngineConfig? = null,
        bypassOptimisticHold: Boolean = false,
        snapshotOverride: SystemSnapshot? = null
    ) =
        withContext(Dispatchers.IO) {
            val allBundles = bundles.first()
            val cfg = overrideConfig ?: config.first()
            dispatcher.updateCategoryInstances(
                allBundles = allBundles,
                config = cfg,
                category = category,
                bypassOptimisticHold = bypassOptimisticHold,
                snapshotOverride = snapshotOverride
            )
        }

    suspend fun refreshSlotWidget(
        slot: WidgetSlot,
        appWidgetId: Int,
        overrideOptions: Bundle? = null,
        snapshotOverride: SystemSnapshot? = null
    ) =
        withContext(Dispatchers.IO) {
            val allBundles = bundles.first()
            val cfg = config.first()
            val boundId = cfg.instanceBindings[appWidgetId] ?: cfg.slotBindings[slot]
            val isRemoved = boundId == dev.aether.feature.widgets.model.REMOVED_BUNDLE_ID
            val bundle = if (isRemoved) null else allBundles.firstOrNull { it.id == boundId }
            val styleOverride = bundle?.let { cfg.styleOverrides[it.id] } ?: WidgetStyleOverride()
            dispatcher.updateSingleWidget(
                appWidgetId = appWidgetId,
                slot = slot,
                bundle = bundle,
                toggleStates = cfg.toggleStates,
                styleOverride = styleOverride,
                showRemovedPlaceholder = isRemoved,
                overrideOptions = overrideOptions,
                snapshotOverride = snapshotOverride,
                cycleStates = cfg.cycleStates
            )
        }

    suspend fun animateSlotWidgetTransition(
        slot: WidgetSlot,
        appWidgetId: Int,
        fromSnapshot: SystemSnapshot,
        toSnapshot: SystemSnapshot,
        pulseScale: Boolean = true,
        overrideConfig: WidgetEngineConfig? = null,
        tappedZoneVirtual: android.graphics.RectF? = null
    ) = withContext(Dispatchers.IO) {
        val allBundles = bundles.first()
        val cfg = overrideConfig ?: config.first()
        val boundId = cfg.instanceBindings[appWidgetId] ?: cfg.slotBindings[slot]
        val isRemoved = boundId == dev.aether.feature.widgets.model.REMOVED_BUNDLE_ID
        val bundle = if (isRemoved) null else allBundles.firstOrNull { it.id == boundId } ?: return@withContext
        if (bundle == null) return@withContext
        val styleOverride = cfg.styleOverrides[bundle.id] ?: WidgetStyleOverride()
        if (!cfg.tapAnimationsEnabled) {
            dispatcher.updateSingleWidget(
                appWidgetId = appWidgetId,
                slot = slot,
                bundle = bundle,
                toggleStates = cfg.toggleStates,
                styleOverride = styleOverride,
                snapshotOverride = toSnapshot,
                cycleStates = cfg.cycleStates
            )
            return@withContext
        }
        dispatcher.animateWidgetTransition(
            appWidgetId = appWidgetId,
            slot = slot,
            bundle = bundle,
            toggleStates = cfg.toggleStates,
            styleOverride = styleOverride,
            fromSnapshot = fromSnapshot,
            toSnapshot = toSnapshot,
            pulseScale = pulseScale,
            cycleStates = cfg.cycleStates,
            tappedZoneVirtual = tappedZoneVirtual
        )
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

    private fun readBytesLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                error("File exceeds ${maxBytes / (1024 * 1024)} MB limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun writeTextAtomic(target: File, content: String) {
        val parent = target.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent ?: File("."), ".${target.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(tmpFile).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
                runCatching { out.fd.sync() }
            }
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    private fun isZipHeader(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())
    }

    private fun findPresetFile(root: File): File? {
        val direct = File(root, "preset.json")
        if (direct.exists()) return direct

        val allFiles = root.walkTopDown()
            .maxDepth(3)
            .filter { file ->
                file.isFile && !file.path.replace('\\', '/').contains("/__MACOSX/")
            }
            .toList()

        val presetNamed = allFiles
            .filter { it.name.equals("preset.json", ignoreCase = true) }
            .minByOrNull { it.relativeTo(root).path.count { ch -> ch == File.separatorChar } }
        if (presetNamed != null) return presetNamed

        val ignoredNames = setOf("style_override.json", "manifest.json", "package.json", "tsconfig.json")
        val jsonCandidates = allFiles
            .filter { it.extension.equals("json", ignoreCase = true) && it.name.lowercase() !in ignoredNames }
            .sortedBy { it.relativeTo(root).path.count { ch -> ch == File.separatorChar } }

        return jsonCandidates.firstOrNull { file ->
            val txt = runCatching { file.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            txt.contains("\"layers\"") && txt.contains("\"canvas\"")
        } ?: jsonCandidates.firstOrNull { file ->
            val txt = runCatching { file.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            txt.contains("\"layers\"")
        }
    }

    private fun countMissingStaticAssets(preset: WidgetPreset, bundleRoot: File): Int {
        val missing = mutableSetOf<String>()
        val canonicalRoot = runCatching { bundleRoot.canonicalFile }.getOrNull() ?: return 0

        fun checkRelPath(raw: String?) {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return
            if (trimmed.contains("{{") || trimmed.contains('$')) return
            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) return
            var norm = trimmed.replace('\\', '/')
            while (norm.startsWith("/") || norm.startsWith("./")) {
                norm = norm.removePrefix("/").removePrefix("./")
            }
            if (norm.isEmpty()) return
            val target = runCatching { File(canonicalRoot, norm).canonicalFile }.getOrNull()
            val insideRoot = target != null && target.path.startsWith(canonicalRoot.path + File.separator)
            if (!insideRoot || !target.exists()) {
                missing.add(norm)
            }
        }

        fun visit(layers: List<WidgetLayer>) {
            for (layer in layers) {
                when (layer) {
                    is ImageLayer -> checkRelPath(layer.src)
                    is ShapeLayer -> checkRelPath(layer.fillImage)
                    is TextLayer -> checkRelPath(layer.font)
                    is GroupLayer -> visit(layer.children)
                    else -> Unit
                }
            }
        }

        visit(preset.layers)
        return missing.size
    }

    private fun buildImportSummary(
        name: String,
        report: PresetDecodeReport,
        missingAssets: Int,
        suggestZipForAssets: Boolean
    ): String = buildString {
        append("Imported '$name'")
        if (report.skippedLayers > 0) {
            append(" · ${report.skippedLayers} invalid layer skipped")
        } else if (report.repairedCount > 0) {
            append(" · auto-repaired")
        }
        if (report.skippedTouchZones > 0) {
            append(" · ${report.skippedTouchZones} touch zone skipped")
        }
        if (missingAssets > 0) {
            val suffix = if (missingAssets == 1) "asset" else "assets"
            append(" · $missingAssets missing $suffix")
            if (suggestZipForAssets) append(" (use .zip)")
        }
    }

    private suspend fun updateBundles(transform: (List<WidgetBundleRecord>) -> List<WidgetBundleRecord>) {
        preferences.dataStore.edit { prefs ->
            val current = prefs[KEY_BUNDLES]?.takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<List<WidgetBundleRecord>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[KEY_BUNDLES] = json.encodeToString(transform(current))
        }
    }

    private suspend fun updateConfig(transform: (WidgetEngineConfig) -> WidgetEngineConfig): WidgetEngineConfig {
        var result = WidgetEngineConfig()
        preferences.dataStore.edit { prefs ->
            val current = prefs[KEY_CONFIG]?.takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<WidgetEngineConfig>(it) }.getOrDefault(WidgetEngineConfig())
            } ?: WidgetEngineConfig()
            result = transform(current)
            prefs[KEY_CONFIG] = json.encodeToString(result)
        }
        return result
    }

    private fun scheduleGeneratedPreview(
        slot: WidgetSlot,
        bundle: WidgetBundleRecord,
        cfg: WidgetEngineConfig
    ) {
        previewScope.launch {
            val styleOverride = cfg.styleOverrides[bundle.id] ?: WidgetStyleOverride()
            dispatcher.publishGeneratedPreviewIfEligible(
                slot = slot,
                bundle = bundle,
                toggleStates = cfg.toggleStates,
                styleOverride = styleOverride,
                cycleStates = cfg.cycleStates
            )
        }
    }

    private fun scheduleGeneratedPreviewsForSlot(
        slot: WidgetSlot,
        bundleId: String,
        cfg: WidgetEngineConfig
    ) {
        previewScope.launch {
            val bundle = lastBundles.firstOrNull { it.id == bundleId }
                ?: runCatching { bundles.first().firstOrNull { it.id == bundleId } }.getOrNull()
                ?: return@launch
            val styleOverride = cfg.styleOverrides[bundle.id] ?: WidgetStyleOverride()
            dispatcher.publishGeneratedPreviewIfEligible(
                slot = slot,
                bundle = bundle,
                toggleStates = cfg.toggleStates,
                styleOverride = styleOverride,
                cycleStates = cfg.cycleStates
            )
        }
    }

    private fun scheduleGeneratedPreviewsForBundle(
        bundleId: String,
        cfg: WidgetEngineConfig,
        bundleOverride: WidgetBundleRecord? = null
    ) {
        val targetSlots = WidgetSlot.entries.filter { cfg.slotBindings[it] == bundleId }
        if (targetSlots.isEmpty()) return
        previewScope.launch {
            val bundle = bundleOverride
                ?: lastBundles.firstOrNull { it.id == bundleId }
                ?: runCatching { bundles.first().firstOrNull { it.id == bundleId } }.getOrNull()
                ?: return@launch
            val styleOverride = cfg.styleOverrides[bundle.id] ?: WidgetStyleOverride()
            for (slot in targetSlots) {
                dispatcher.publishGeneratedPreviewIfEligible(
                    slot = slot,
                    bundle = bundle,
                    toggleStates = cfg.toggleStates,
                    styleOverride = styleOverride,
                    cycleStates = cfg.cycleStates
                )
            }
        }
    }

    companion object {
        private val previewScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private const val MTZ_AETHER_WIDGETS_PREFIX = "aether_widgets/"

        internal fun applyThemeLinkBackfill(
            bundles: List<WidgetBundleRecord>,
            themes: List<Pair<String, String>>
        ): Pair<List<WidgetBundleRecord>, Int> {
            if (bundles.isEmpty() || themes.isEmpty()) return bundles to 0
            val titleCounts = mutableMapOf<String, Int>()
            val uniqueThemeIdByTitle = mutableMapOf<String, String>()
            for ((themeId, title) in themes) {
                val clean = title.trim()
                if (clean.isEmpty()) continue
                val key = clean.lowercase(Locale.US)
                val nextCount = (titleCounts[key] ?: 0) + 1
                titleCounts[key] = nextCount
                if (nextCount == 1) {
                    uniqueThemeIdByTitle[key] = themeId
                } else {
                    uniqueThemeIdByTitle.remove(key)
                }
            }
            if (uniqueThemeIdByTitle.isEmpty()) return bundles to 0

            var linkedCount = 0
            val updated = bundles.map { record ->
                if (!record.sourceThemeId.isNullOrBlank()) return@map record
                val groupKey = record.groupName?.trim()?.lowercase(Locale.US) ?: return@map record
                val matchedThemeId = uniqueThemeIdByTitle[groupKey] ?: return@map record
                linkedCount++
                record.copy(sourceThemeId = matchedThemeId)
            }
            return updated to linkedCount
        }
        internal fun extractCanonicalPresetKey(rawPresetId: String?): String? {
            val clean = rawPresetId?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            if (clean.startsWith("2x1-") || clean.startsWith("4x1-") || clean.startsWith("2x2-") ||
                clean.startsWith("4x2-") || clean.startsWith("4x4-")
            ) {
                return clean
            }
            return CANONICAL_SLOT_ID_REGEX.matchEntire(clean)?.groupValues?.get(1)
        }

        internal fun extractJsonIdField(rawJson: String): String? =
            JSON_ID_FIELD_REGEX.find(rawJson)?.groupValues?.get(1)

        internal fun planThemeWidgetSwaps(
            activeInstances: List<Triple<Int, WidgetSlot, String>>,
            bundles: List<WidgetBundleRecord>,
            targetThemeId: String,
            presetIdByBundleId: Map<String, String>
        ): Pair<List<ThemeWidgetSwapCandidate>, ThemeWidgetSwapResult> {
            val totalPinned = activeInstances.size
            val targetBundles = bundles.filter { it.sourceThemeId == targetThemeId }
            if (activeInstances.isEmpty() || targetBundles.isEmpty()) {
                return emptyList<ThemeWidgetSwapCandidate>() to ThemeWidgetSwapResult(
                    swappedCount = 0,
                    alreadyMatchedCount = 0,
                    unmatchedCount = totalPinned,
                    totalPinnedCount = totalPinned
                )
            }

            val byId = bundles.associateBy { it.id }
            val byCanonical = mutableMapOf<Pair<WidgetSlot, String>, WidgetBundleRecord>()
            val canonicalCounts = mutableMapOf<Pair<WidgetSlot, String>, Int>()
            val bySlotName = mutableMapOf<Pair<WidgetSlot, String>, WidgetBundleRecord>()
            val slotNameCounts = mutableMapOf<Pair<WidgetSlot, String>, Int>()

            for (record in targetBundles) {
                val slot = WidgetSlot.recommendForCanvas(record.canvasWidth, record.canvasHeight)
                extractCanonicalPresetKey(presetIdByBundleId[record.id])?.let { key ->
                    val pair = slot to key
                    val c = (canonicalCounts[pair] ?: 0) + 1
                    canonicalCounts[pair] = c
                    if (c == 1) byCanonical[pair] = record else byCanonical.remove(pair)
                }
                val normName = record.name.trim().lowercase(Locale.US)
                if (normName.isNotEmpty()) {
                    val pair = slot to normName
                    val c = (slotNameCounts[pair] ?: 0) + 1
                    slotNameCounts[pair] = c
                    if (c == 1) bySlotName[pair] = record else bySlotName.remove(pair)
                }
            }

            val candidates = mutableListOf<ThemeWidgetSwapCandidate>()
            var alreadyMatched = 0
            var unmatched = 0

            for ((appWidgetId, slot, currentBundleId) in activeInstances) {
                if (currentBundleId == dev.aether.feature.widgets.model.REMOVED_BUNDLE_ID) {
                    unmatched++
                    continue
                }
                val current = byId[currentBundleId]
                if (current == null) {
                    unmatched++
                    continue
                }
                if (current.sourceThemeId == targetThemeId) {
                    alreadyMatched++
                    continue
                }
                val canonicalKey = extractCanonicalPresetKey(presetIdByBundleId[currentBundleId])
                val byKeyMatch = canonicalKey?.let { byCanonical[slot to it] }
                val byNameMatch = current.name.trim().lowercase(Locale.US)
                    .takeIf { it.isNotEmpty() }
                    ?.let { bySlotName[slot to it] }
                val target = byKeyMatch ?: byNameMatch
                if (target != null) {
                    candidates += ThemeWidgetSwapCandidate(
                        appWidgetId = appWidgetId,
                        slot = slot,
                        currentBundleId = currentBundleId,
                        targetBundleId = target.id
                    )
                } else {
                    unmatched++
                }
            }

            return candidates to ThemeWidgetSwapResult(
                swappedCount = candidates.size,
                alreadyMatchedCount = alreadyMatched,
                unmatchedCount = unmatched,
                totalPinnedCount = totalPinned
            )
        }

        internal fun mergeNonVisualOverrides(oldOverride: WidgetStyleOverride?): WidgetStyleOverride? {
            if (oldOverride == null) return null
            val preserved = WidgetStyleOverride(
                use12HourClock = oldOverride.use12HourClock,
                contentScale = oldOverride.contentScale,
                anchor = oldOverride.anchor,
                offsetX = oldOverride.offsetX,
                offsetY = oldOverride.offsetY,
                tapOverride = oldOverride.tapOverride,
                customTapPackage = oldOverride.customTapPackage,
                customTapLabel = oldOverride.customTapLabel
            )
            return if (preserved.isDefault()) null else preserved
        }

        internal fun updateJsonTitleField(rawJson: String, newTitle: String): String {
            val escaped = newTitle.replace("\\", "\\\\").replace("\"", "\\\"")
            val match = JSON_NAME_FIELD_REGEX.find(rawJson) ?: return rawJson
            val replacement = "${match.groupValues[1]}$escaped${match.groupValues[3]}"
            return rawJson.replaceRange(match.range, replacement)
        }

        private val JSON_NAME_FIELD_REGEX = Regex("""("name"\s*:\s*")((?:\\.|[^"\\])*)(")""")
        private val JSON_ID_FIELD_REGEX = Regex(""""id"\s*:\s*"((?:\\.|[^"\\])*)"""")
        private val CANONICAL_SLOT_ID_REGEX = Regex("""^[a-z0-9-]+?-((?:2x1|4x1|2x2|4x2|4x4)-[a-z0-9-]+)$""")
        private const val MAX_IMPORT_BYTES = 100 * 1024 * 1024
        private const val MAX_IMAGE_IMPORT_BYTES = 20 * 1024 * 1024
        private const val MAX_CANDIDATE_JSON_BYTES = 2L * 1024L * 1024L
        private const val MAX_PACK_NESTING_DEPTH = 3
        private const val MAX_FONT_BYTES = 12 * 1024 * 1024
        private const val MAX_IMAGE_ASSET_DIM_PX = 1024
        private const val PENDING_PIN_TTL_MS = 45_000L
        private var cachedEngine: Pair<TokenResolver, WidgetCanvasRenderer>? = null

        @Synchronized
        private fun sharedEngine(context: Context): Pair<TokenResolver, WidgetCanvasRenderer> =
            cachedEngine ?: TokenResolver(context).let { it to WidgetCanvasRenderer(it) }
                .also { cachedEngine = it }

        private val KEY_BUNDLES = stringPreferencesKey("widgets_bundles_v1")
        private val KEY_CONFIG = stringPreferencesKey("widgets_config_v1")

        private val WIDGET_ZIP_LIMITS = ZipLimits(
            maxEntries = 300,
            maxTotalBytes = 40L * 1024L * 1024L,
            maxSingleEntryBytes = 12L * 1024L * 1024L
        )

        private val WIDGET_PACK_ZIP_LIMITS = ZipLimits(
            maxEntries = 1200,
            maxTotalBytes = 120L * 1024L * 1024L,
            maxSingleEntryBytes = 40L * 1024L * 1024L
        )
    }
}
