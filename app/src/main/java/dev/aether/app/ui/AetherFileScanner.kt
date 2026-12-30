package dev.aether.app.ui

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import dev.aether.core.designsystem.components.AetherFilePickerBackend
import dev.aether.core.designsystem.components.AetherPickerFileItem
import dev.aether.core.shizuku.ShizukuBridge
import dev.aether.core.shizuku.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.Locale

internal object AetherFileScanner {

    private const val STORAGE_ROOT = "/storage/emulated/0"
    private const val MAX_DIRECT_DIRS = 500
    private val SCAN_SUBDIRS = listOf(
        "Download",
        "Documents",
        "Aether",
        "Fonts",
        "MIUI",
        "Telegram"
    )
    private val SAFE_EXT_REGEX = Regex("^[a-z0-9]{1,12}$")

    fun createBackend(
        context: Context,
        shizuku: ShizukuBridge,
        isShizukuConnected: Boolean
    ): AetherFilePickerBackend {
        val appContext = context.applicationContext
        return AetherFilePickerBackend(
            isShizukuConnected = isShizukuConnected,
            scanFiles = { extensions ->
                scanMatchingFiles(appContext, shizuku, extensions)
            },
            stageToUri = { item ->
                stageFileToReadableUri(appContext, shizuku, item)
            }
        )
    }

    private suspend fun scanMatchingFiles(
        context: Context,
        shizuku: ShizukuBridge,
        rawExtensions: Set<String>
    ): List<AetherPickerFileItem> = withContext(Dispatchers.IO) {
        val exts = rawExtensions
            .map { it.trim().trimStart('.').lowercase(Locale.US) }
            .filter { SAFE_EXT_REGEX.matches(it) }
            .toSet()
        if (exts.isEmpty()) return@withContext emptyList()

        val found = LinkedHashMap<String, AetherPickerFileItem>()

        // 1. Shizuku privileged scan (sees every file in Download, Documents, MIUI, etc.)
        if (shizuku.state.value is ShizukuState.Connected) {
            scanViaShizuku(shizuku, exts).forEach { item ->
                found[item.absolutePath] = item
            }
        }

        // 2. Direct Java File scan (works when MANAGE_EXTERNAL_STORAGE is allowed or for app-owned files)
        scanViaDirectFiles(exts).forEach { item ->
            val existing = found[item.absolutePath]
            if (existing == null || (existing.sizeBytes == 0L && item.sizeBytes > 0L)) {
                found[item.absolutePath] = item
            }
        }

        // 3. MediaStore Downloads fallback (finds Aether-exported .aether / files even when Shizuku is offline)
        scanViaMediaStoreDownloads(context, exts).forEach { item ->
            val existing = found[item.absolutePath]
            if (existing == null) {
                found[item.absolutePath] = item
            } else if (existing.contentUri == null && item.contentUri != null) {
                found[item.absolutePath] = existing.copy(contentUri = item.contentUri)
            }
        }

        found.values.sortedWith(
            compareByDescending<AetherPickerFileItem> { it.lastModifiedMs }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    }

    private suspend fun scanViaShizuku(
        shizuku: ShizukuBridge,
        exts: Set<String>
    ): List<AetherPickerFileItem> {
        val nameClause = exts.joinToString(" -o ") { "-iname '*.$it'" }
        val subdirList = SCAN_SUBDIRS.joinToString(" ") { "'$STORAGE_ROOT/$it'" }
        val statScript = buildString {
            append("find '$STORAGE_ROOT' -maxdepth 1 -type f \\( ")
            append(nameClause)
            append(" \\) -exec stat -c '%Y\t%s\t%n' {} + 2>/dev/null; ")
            append("for d in ")
            append(subdirList)
            append("; do [ -d \"\$d\" ] && find \"\$d\" -maxdepth 4 -type f \\( ")
            append(nameClause)
            append(" \\) -exec stat -c '%Y\t%s\t%n' {} + 2>/dev/null; done")
        }

        val statRes = shizuku.execShell(statScript)
        val parsedStat = parseStatOutput(statRes.stdout, exts)
        if (parsedStat.isNotEmpty()) return parsedStat

        // Fallback if toybox stat syntax differs on a device: plain find paths
        val plainScript = buildString {
            append("find '$STORAGE_ROOT' -maxdepth 1 -type f \\( ")
            append(nameClause)
            append(" \\) 2>/dev/null; ")
            append("for d in ")
            append(subdirList)
            append("; do [ -d \"\$d\" ] && find \"\$d\" -maxdepth 4 -type f \\( ")
            append(nameClause)
            append(" \\) 2>/dev/null; done")
        }
        val plainRes = shizuku.execShell(plainScript)
        return parsePlainPaths(plainRes.stdout, exts)
    }

    internal fun parseStatOutput(stdout: String, exts: Set<String>): List<AetherPickerFileItem> {
        if (stdout.isBlank()) return emptyList()
        val items = mutableListOf<AetherPickerFileItem>()
        stdout.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val parts = line.split('\t', limit = 3)
            if (parts.size < 3) return@forEach
            val modSec = parts[0].trim().toLongOrNull() ?: 0L
            val size = parts[1].trim().toLongOrNull() ?: 0L
            val path = parts[2].trim()
            if (shouldSkipPath(path)) return@forEach
            val name = path.substringAfterLast('/')
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            if (ext !in exts) return@forEach
            items += AetherPickerFileItem(
                name = name,
                absolutePath = path,
                parentLabel = toParentLabel(path),
                sizeBytes = size,
                lastModifiedMs = if (modSec > 0L) modSec * 1000L else 0L,
                extension = ext
            )
        }
        return items
    }

    internal fun parsePlainPaths(stdout: String, exts: Set<String>): List<AetherPickerFileItem> {
        if (stdout.isBlank()) return emptyList()
        val items = mutableListOf<AetherPickerFileItem>()
        stdout.lineSequence().forEach { rawLine ->
            val path = rawLine.trim()
            if (path.isEmpty() || !path.startsWith("/") || shouldSkipPath(path)) return@forEach
            val name = path.substringAfterLast('/')
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            if (ext !in exts) return@forEach
            val f = File(path)
            val size = runCatching { if (f.exists()) f.length() else 0L }.getOrDefault(0L)
            val mod = runCatching { if (f.exists()) f.lastModified() else 0L }.getOrDefault(0L)
            items += AetherPickerFileItem(
                name = name,
                absolutePath = path,
                parentLabel = toParentLabel(path),
                sizeBytes = size,
                lastModifiedMs = mod,
                extension = ext
            )
        }
        return items
    }

    private fun scanViaDirectFiles(exts: Set<String>): List<AetherPickerFileItem> {
        val rootDir = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            ?: File(STORAGE_ROOT)
        if (!rootDir.exists()) return emptyList()

        val items = mutableListOf<AetherPickerFileItem>()
        var visitedDirs = 0

        fun visit(dir: File, depth: Int, maxDepth: Int) {
            if (depth > maxDepth || visitedDirs >= MAX_DIRECT_DIRS) return
            visitedDirs++
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            for (child in children) {
                val name = child.name
                if (name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (depth < maxDepth) visit(child, depth + 1, maxDepth)
                } else if (child.isFile) {
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    if (ext in exts) {
                        val abs = child.absolutePath
                        if (!shouldSkipPath(abs)) {
                            items += AetherPickerFileItem(
                                name = name,
                                absolutePath = abs,
                                parentLabel = toParentLabel(abs),
                                sizeBytes = child.length(),
                                lastModifiedMs = child.lastModified(),
                                extension = ext
                            )
                        }
                    }
                }
            }
        }

        // Root files only (depth 0)
        runCatching { rootDir.listFiles() }.getOrNull()?.forEach { child ->
            if (child.isFile && !child.name.startsWith(".")) {
                val ext = child.name.substringAfterLast('.', "").lowercase(Locale.US)
                if (ext in exts) {
                    val abs = child.absolutePath
                    items += AetherPickerFileItem(
                        name = child.name,
                        absolutePath = abs,
                        parentLabel = toParentLabel(abs),
                        sizeBytes = child.length(),
                        lastModifiedMs = child.lastModified(),
                        extension = ext
                    )
                }
            }
        }

        // Common subdirectories (depth 4)
        for (sub in SCAN_SUBDIRS) {
            val dir = File(rootDir, sub)
            if (dir.exists() && dir.isDirectory) {
                visit(dir, 0, 4)
            }
        }

        return items
    }

    private fun scanViaMediaStoreDownloads(
        context: Context,
        exts: Set<String>
    ): List<AetherPickerFileItem> {
        val items = mutableListOf<AetherPickerFileItem>()
        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.DATE_MODIFIED,
            MediaStore.Downloads.RELATIVE_PATH
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Downloads.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Downloads._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Downloads.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.Downloads.DATE_MODIFIED)
                val relCol = cursor.getColumnIndex(MediaStore.Downloads.RELATIVE_PATH)
                if (idCol < 0 || nameCol < 0) return@use
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    if (ext !in exts) continue
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val modSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty().trim('/') else ""
                    val abs = if (rel.isNotEmpty()) "$STORAGE_ROOT/$rel/$name" else "$STORAGE_ROOT/Download/$name"
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    items += AetherPickerFileItem(
                        name = name,
                        absolutePath = abs,
                        parentLabel = rel.ifBlank { "Download" },
                        sizeBytes = size,
                        lastModifiedMs = if (modSec > 0L) modSec * 1000L else 0L,
                        extension = ext,
                        contentUri = uri
                    )
                }
            }
        }
        return items
    }

    private suspend fun stageFileToReadableUri(
        context: Context,
        shizuku: ShizukuBridge,
        item: AetherPickerFileItem
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            // 1. MediaStore content URI is already directly readable
            val existingUri = item.contentUri
            if (existingUri != null) {
                return@runCatching existingUri
            }

            // 2. Direct local File read test (zero-copy when permitted)
            val directFile = File(item.absolutePath)
            val directlyReadable = runCatching {
                directFile.exists() && directFile.isFile && directFile.length() > 0L &&
                    FileInputStream(directFile).use { true }
            }.getOrDefault(false)
            if (directlyReadable) {
                return@runCatching Uri.fromFile(directFile)
            }

            // 3. Stage via Shizuku into app's externalCacheDir (preserving original filename & extension)
            if (shizuku.state.value !is ShizukuState.Connected) {
                error("Cannot read '${item.name}' without Shizuku. Use Browse System Picker.")
            }
            val cacheRoot = context.externalCacheDir
                ?: error("External cache unavailable")
            val stageDir = File(cacheRoot, "picker_stage").apply {
                if (exists()) {
                    // Only prune stale staged files so concurrent imports are never deleted mid-read.
                    val cutoffMs = System.currentTimeMillis() - STALE_STAGE_MAX_AGE_MS
                    listFiles()?.forEach { existing ->
                        if (existing.isFile && existing.lastModified() < cutoffMs) {
                            runCatching { existing.delete() }
                        }
                    }
                } else {
                    mkdirs()
                }
            }
            val safeName = sanitizeStagedFileName(item.name, item.extension)
            val stagedFile = File(stageDir, safeName)
            val copyRes = shizuku.copyFile(item.absolutePath, stagedFile.absolutePath)
            if (!copyRes.isSuccess || !stagedFile.exists() || stagedFile.length() <= 0L) {
                error(copyRes.stderr.ifBlank { "Could not stage '${item.name}'" })
            }
            Uri.fromFile(stagedFile)
        }
    }

    private const val STALE_STAGE_MAX_AGE_MS = 10L * 60L * 1000L

    internal fun sanitizeStagedFileName(rawName: String, extension: String): String {
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]"), "")
            .ifBlank { "bin" }
        val fallback = "import.$cleanExt"
        val replaced = rawName
            .replace(Regex("[\\\\/:*?\"<>|\\u0000]"), "_")
            .trim()
            .trimStart('.')
        if (replaced.isBlank()) return fallback
        if (replaced.length <= 120) return replaced
        val suffix = ".$cleanExt"
        val stemMax = (120 - suffix.length).coerceAtLeast(1)
        return replaced.substringBeforeLast('.').take(stemMax).trimEnd('.') + suffix
    }

    internal fun shouldSkipPath(path: String): Boolean {
        val segments = path.split('/')
        return segments.any { it.startsWith(".") && it.length > 1 }
    }

    internal fun toParentLabel(absolutePath: String): String {
        val parent = absolutePath.substringBeforeLast('/', "")
        val trimmed = parent.removePrefix(STORAGE_ROOT).trim('/')
        return trimmed.ifBlank { "Internal Storage" }
    }
}
