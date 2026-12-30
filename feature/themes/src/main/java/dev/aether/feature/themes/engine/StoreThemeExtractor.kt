package dev.aether.feature.themes.engine

import dev.aether.core.shizuku.ShizukuBridge
import dev.aether.feature.themes.model.ThemeEngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class StoreThemeModule(
    val resourceCode: String,
    val localId: String,
    val sourcePath: String
)

data class StoreThemeEntry(
    val localId: String,
    val onlineId: String,
    val title: String,
    val author: String,
    val designer: String,
    val description: String,
    val version: String,
    val uiVersion: Int,
    val totalSizeBytes: Long,
    val modules: List<StoreThemeModule>,
    val previewSourcePaths: List<String>
)

data class StoreExtractReport(
    val includedModules: List<String>,
    val skippedModules: List<String>,
    val previewCount: Int
)

object StoreThemeExtractor {

    private const val DEFAULT_DATA_ROOT =
        "/storage/emulated/0/Android/data/com.android.thememanager/files/MIUI/theme/.data"

    private const val MAX_EXTRACTED_MODULE_BYTES = 200L * 1024L * 1024L

    fun resolveDataRoot(config: ThemeEngineConfig): String {
        val custom = config.targetStagingPath.trim().trimEnd('/')
        return custom.ifBlank { DEFAULT_DATA_ROOT }
    }

    /** Scans downloaded Xiaomi Theme Store themes (`onlineId != null`) via Shizuku. */
    suspend fun scanStoreThemes(
        shizuku: ShizukuBridge,
        config: ThemeEngineConfig
    ): Result<List<StoreThemeEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val dataRoot = resolveDataRoot(config)
            val metaDir = "$dataRoot/meta/theme"
            val mrmFiles = shizuku.listFiles(metaDir)
                .filter { it.endsWith(".mrm", ignoreCase = true) }

            val results = mutableListOf<StoreThemeEntry>()
            for (name in mrmFiles) {
                val fullPath = if (name.startsWith("/")) name else "$metaDir/$name"
                val shellRes = shizuku.execShell("cat ${shellQuote(fullPath)}")
                if (!shellRes.isSuccess || shellRes.stdout.isBlank()) continue

                val entry = parseThemeMrm(
                    jsonText = shellRes.stdout,
                    dataRoot = dataRoot,
                    fallbackId = fullPath.substringAfterLast('/').removeSuffix(".mrm")
                ) ?: continue

                results.add(entry)
            }
            results.sortedBy { it.title.lowercase(Locale.US) }
        }
    }

    /** Repacks unencrypted `.mrc` modules from a Store theme into a standard `.mtz` file.
     *  Encrypted/DRM modules are never decrypted — they are cleanly skipped and reported. */
    suspend fun extractToMtz(
        shizuku: ShizukuBridge,
        entry: StoreThemeEntry,
        destMtzFile: File,
        tempWorkDir: File,
        onProgress: (String) -> Unit = {}
    ): Result<StoreExtractReport> = withContext(Dispatchers.IO) {
        runCatching {
            if (tempWorkDir.exists()) tempWorkDir.deleteRecursively()
            tempWorkDir.mkdirs()

            val included = mutableListOf<String>()
            val skipped = mutableListOf<String>()
            val stagedEntries = mutableListOf<Pair<String, File>>()

            // Track modules by resourceCode so duplicates never collide inside the MTZ
            val seenZipPaths = mutableSetOf<String>()

            for ((idx, mod) in entry.modules.withIndex()) {
                val code = mod.resourceCode.trim()
                if (code.isBlank()) continue
                onProgress("Reading $code (${idx + 1}/${entry.modules.size})…")

                val safeName = code.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val localCopy = File(tempWorkDir, "mod_${idx}_$safeName.mrc")
                val copied = copyViaShizuku(shizuku, mod.sourcePath, localCopy)
                if (!copied || !localCopy.isFile || localCopy.length() <= 0L) {
                    skipped.add(code)
                    continue
                }
                if (localCopy.length() > MAX_EXTRACTED_MODULE_BYTES) {
                    skipped.add(code)
                    continue
                }

                when (val kind = sniffFileKind(localCopy)) {
                    FileKind.ZIP -> {
                        if (seenZipPaths.add(code)) {
                            stagedEntries.add(code to localCopy)
                            included.add(code)
                        }
                    }
                    FileKind.JPEG, FileKind.PNG, FileKind.WEBP -> {
                        val ext = when (kind) {
                            FileKind.JPEG -> "jpg"
                            FileKind.PNG -> "png"
                            FileKind.WEBP -> "webp"
                            else -> "jpg"
                        }
                        val targetPath = when (code.lowercase(Locale.US)) {
                            "wallpaper" -> "wallpaper/default_wallpaper.$ext"
                            "lockscreen" -> "wallpaper/default_lock_wallpaper.$ext"
                            else -> null
                        }
                        if (targetPath != null && seenZipPaths.add(targetPath)) {
                            stagedEntries.add(targetPath to localCopy)
                            included.add(code)
                        } else {
                            skipped.add(code)
                        }
                    }
                    FileKind.UNKNOWN -> {
                        // Likely DRM/encrypted or unsupported format — never bypass
                        skipped.add(code)
                    }
                }
            }

            if (included.isEmpty()) {
                error(
                    if (skipped.isNotEmpty()) {
                        "All modules are protected or unreadable (${skipped.joinToString(", ")})"
                    } else {
                        "No extractable modules found for '${entry.title}'"
                    }
                )
            }

            // Copy preview thumbnails if available
            var previewCount = 0
            for ((idx, previewSrc) in entry.previewSourcePaths.take(6).withIndex()) {
                val localPreview = File(tempWorkDir, "preview_$idx.bin")
                if (copyViaShizuku(shizuku, previewSrc, localPreview) &&
                    localPreview.isFile &&
                    localPreview.length() > 0L
                ) {
                    val kind = sniffFileKind(localPreview)
                    if (kind == FileKind.JPEG || kind == FileKind.PNG || kind == FileKind.WEBP) {
                        val ext = when (kind) {
                            FileKind.PNG -> "png"
                            FileKind.WEBP -> "webp"
                            else -> "jpg"
                        }
                        val zipPath = "preview/preview_$previewCount.$ext"
                        if (seenZipPaths.add(zipPath)) {
                            stagedEntries.add(zipPath to localPreview)
                            previewCount++
                        }
                    }
                }
            }

            // Generate standard description.xml
            val descFile = File(tempWorkDir, "description.xml")
            descFile.writeText(buildDescriptionXml(entry), Charsets.UTF_8)
            stagedEntries.add(0, "description.xml" to descFile)

            onProgress("Packing .mtz (${included.size} modules)…")
            destMtzFile.parentFile?.mkdirs()
            val tmpMtz = File(destMtzFile.parentFile, "${destMtzFile.name}.tmp")
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpMtz), 64 * 1024)).use { zos ->
                for ((zipPath, file) in stagedEntries) {
                    val isInnerZip = zipPath != "description.xml" &&
                        !zipPath.startsWith("wallpaper/") &&
                        !zipPath.startsWith("preview/")
                    val zipEntry = ZipEntry(zipPath)
                    if (isInnerZip) {
                        // Store inner module ZIPs uncompressed for fast packing & exact MIUI compatibility
                        zipEntry.method = ZipEntry.STORED
                        zipEntry.size = file.length()
                        zipEntry.compressedSize = file.length()
                        zipEntry.crc = computeCrc32(file)
                    }
                    zos.putNextEntry(zipEntry)
                    FileInputStream(file).use { input ->
                        input.copyTo(zos, bufferSize = 64 * 1024)
                    }
                    zos.closeEntry()
                }
                zos.flush()
            }

            if (!tmpMtz.renameTo(destMtzFile)) {
                val backup = File(destMtzFile.parentFile, "${destMtzFile.name}.bak")
                if (destMtzFile.exists()) {
                    if (backup.exists()) backup.delete()
                    destMtzFile.renameTo(backup)
                }
                try {
                    tmpMtz.copyTo(destMtzFile, overwrite = true)
                    tmpMtz.delete()
                    backup.delete()
                } catch (t: Throwable) {
                    if (!destMtzFile.exists() && backup.exists()) {
                        backup.renameTo(destMtzFile)
                    }
                    tmpMtz.delete()
                    throw t
                }
            }

            StoreExtractReport(
                includedModules = included,
                skippedModules = skipped,
                previewCount = previewCount
            )
        }.also {
            runCatching { tempWorkDir.deleteRecursively() }
        }
    }

    private fun parseThemeMrm(
        jsonText: String,
        dataRoot: String,
        fallbackId: String
    ): StoreThemeEntry? = runCatching {
        val obj = JSONObject(jsonText)
        val onlineId = obj.optString("onlineId", "").takeIf {
            it.isNotBlank() && !it.equals("null", ignoreCase = true)
        } ?: return@runCatching null

        val localId = obj.optString("localId", fallbackId).ifBlank { fallbackId }
        if (!isSafePathSegment(localId)) return@runCatching null
        val title = pickLocalized(obj.optJSONObject("titles")).ifBlank { localId }
        val author = pickLocalized(obj.optJSONObject("authors")).ifBlank { "Theme Store" }
        val designer = pickLocalized(obj.optJSONObject("designers")).ifBlank { author }
        val description = pickLocalized(obj.optJSONObject("descriptions"))
        val version = obj.optString("version", "1.0").ifBlank { "1.0" }
        val uiVersion = obj.optInt("platform", 17).takeIf { it > 0 } ?: 17
        val sizeBytes = obj.optLong("size", 0L).coerceAtLeast(0L)

        val modules = mutableListOf<StoreThemeModule>()
        val subArr = obj.optJSONArray("subResources")
        if (subArr != null) {
            for (i in 0 until subArr.length()) {
                val sub = subArr.optJSONObject(i) ?: continue
                val resCode = sub.optString("resourceCode", "").trim()
                val subLocalId = sub.optString("localId", "").trim()
                if (!isSafePathSegment(resCode) || !isSafePathSegment(subLocalId)) continue
                modules.add(
                    StoreThemeModule(
                        resourceCode = resCode,
                        localId = subLocalId,
                        sourcePath = "$dataRoot/content/$resCode/$subLocalId.mrc"
                    )
                )
            }
        }
        if (modules.isEmpty()) return@runCatching null

        val previewPaths = mutableListOf<String>()
        val prevArr = obj.optJSONArray("previews")
        if (prevArr != null) {
            for (i in 0 until prevArr.length()) {
                val p = prevArr.optJSONObject(i) ?: continue
                val lp = p.optString("localPath", "").trim()
                if (lp.isNotBlank() && !lp.equals("null", ignoreCase = true) && isSafeRelativePath(lp)) {
                    previewPaths.add("$dataRoot/preview/theme/$localId/${lp.trimStart('/')}")
                }
            }
        }

        StoreThemeEntry(
            localId = localId,
            onlineId = onlineId,
            title = title,
            author = author,
            designer = designer,
            description = description,
            version = version,
            uiVersion = uiVersion,
            totalSizeBytes = sizeBytes,
            modules = modules,
            previewSourcePaths = previewPaths
        )
    }.getOrNull()

    private fun pickLocalized(obj: JSONObject?): String {
        if (obj == null) return ""
        val en = obj.optString("en_US", "").trim()
        if (en.isNotBlank() && !en.equals("null", ignoreCase = true)) return en
        val fb = obj.optString("fallback", "").trim()
        if (fb.isNotBlank() && !fb.equals("null", ignoreCase = true)) return fb
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optString(k, "").trim()
            if (v.isNotBlank() && !v.equals("null", ignoreCase = true)) return v
        }
        return ""
    }

    private suspend fun copyViaShizuku(
        shizuku: ShizukuBridge,
        sourcePath: String,
        destFile: File
    ): Boolean {
        destFile.parentFile?.mkdirs()
        if (destFile.exists()) destFile.delete()
        val direct = shizuku.copyFile(sourcePath, destFile.absolutePath)
        if (direct.isSuccess && destFile.isFile && destFile.length() > 0L) return true
        val fallback = shizuku.execShell(
            "cp -f ${shellQuote(sourcePath)} ${shellQuote(destFile.absolutePath)} && chmod 664 ${shellQuote(destFile.absolutePath)}"
        )
        return fallback.isSuccess && destFile.isFile && destFile.length() > 0L
    }

    private enum class FileKind { ZIP, JPEG, PNG, WEBP, UNKNOWN }

    private fun sniffFileKind(file: File): FileKind {
        val header = ByteArray(12)
        val read = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrDefault(0)
        if (read < 4) return FileKind.UNKNOWN
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        return when {
            b0 == 0x50 && b1 == 0x4B && (b2 == 0x03 || b2 == 0x05) -> FileKind.ZIP
            b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF -> FileKind.JPEG
            b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 -> FileKind.PNG
            read >= 12 && b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
                header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
                header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte() -> FileKind.WEBP
            else -> FileKind.UNKNOWN
        }
    }

    private fun computeCrc32(file: File): Long {
        val crc = CRC32()
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                crc.update(buf, 0, n)
            }
        }
        return crc.value
    }

    private fun buildDescriptionXml(entry: StoreThemeEntry): String = buildString {
        appendLine("<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"no\"?>")
        appendLine("<theme>")
        appendLine("  <version>${escapeXml(entry.version)}</version>")
        appendLine("  <uiVersion>${entry.uiVersion}</uiVersion>")
        appendLine("  <author>${escapeXml(entry.author)}</author>")
        appendLine("  <designer>${escapeXml(entry.designer)}</designer>")
        appendLine("  <title>${escapeXml(entry.title)}</title>")
        if (entry.description.isNotBlank()) {
            appendLine("  <description>${escapeXml(entry.description)}</description>")
        }
        appendLine("</theme>")
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    internal fun isSafePathSegment(value: String): Boolean =
        value.isNotBlank() &&
            !value.contains('/') &&
            !value.contains('\\') &&
            !value.contains("..") &&
            !value.contains('\u0000') &&
            value != "."

    internal fun isSafeRelativePath(value: String): Boolean {
        val norm = value.replace('\\', '/').trimStart('/')
        return norm.isNotBlank() &&
            !norm.contains('\u0000') &&
            norm.split('/').none { it == ".." || it.isEmpty() }
    }

    private fun shellQuote(path: String): String =
        "'${path.replace("'", "'\\''")}'"

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = (bytes / 1024.0).coerceAtLeast(1.0)
            String.format(Locale.US, "%.0f KB", kb)
        }
    }
}
