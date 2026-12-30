package dev.aether.feature.themes.parser

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.StringReader
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import kotlin.math.max
import kotlin.math.roundToInt

data class MtzInspectionResult(
    val title: String,
    val author: String,
    val version: String,
    val uiVersion: String,
    val modules: List<String>
)

object MtzInspector {

    private const val MAX_DESCRIPTION_BYTES = 256 * 1024
    private const val MAX_PREVIEW_ENTRY_BYTES = 12L * 1024L * 1024L
    private const val TARGET_PREVIEW_MAX_DIM = 640
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "mkv")
    private val BUNDLED_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")
    private val JUNK_ENTRY_NAMES = setOf(".ds_store", "__macosx", "thumbs.db", "desktop.ini")

    internal val MODULE_ORDER = listOf(
        "Icons",
        "Wallpapers",
        "Wallpaper",
        "Lockscreen",
        "Live",
        "Widgets",
        "Clock",
        "SystemUI",
        "Launcher",
        "Fonts",
        "Settings",
        "Dialer",
        "Messages",
        "Framework",
        "Boot"
    )

    internal fun sortModules(modules: Iterable<String>): List<String> = modules.sortedWith(
        compareBy<String> {
            val idx = MODULE_ORDER.indexOf(it)
            if (idx >= 0) idx else MODULE_ORDER.size
        }.thenBy { it }
    )

    fun inspect(mtzFile: File, fallbackName: String): MtzInspectionResult {
        if (!mtzFile.exists()) {
            throw FileNotFoundException(mtzFile.absolutePath)
        }
        var descriptionXml: String? = null
        val detectedModules = linkedSetOf<String>()
        var hasNativeWallpaper = false
        var hasBundledVideo = false
        var hasBundledImage = false

        try {
            ZipFile(mtzFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val normalized = entry.name.replace('\\', '/').trimStart('/').lowercase(Locale.US)
                    val topLevel = normalized.substringBefore('/')

                    when {
                        normalized == "description.xml" && !entry.isDirectory -> {
                            descriptionXml = readLimitedUtf8(zip, entry, MAX_DESCRIPTION_BYTES)
                        }
                        topLevel == "wallpaper" && !entry.isDirectory -> {
                            hasNativeWallpaper = true
                        }
                        topLevel == "aether_wallpapers" && !entry.isDirectory -> {
                            val rel = normalized.substringAfter("aether_wallpapers/", "")
                            val parts = rel.split('/').filter { it.isNotEmpty() }
                            val isJunk = parts.any { it.startsWith("._") || it in JUNK_ENTRY_NAMES }
                            if (!isJunk && parts.isNotEmpty()) {
                                val ext = rel.substringAfterLast('.', "")
                                when (ext) {
                                    in VIDEO_EXTENSIONS -> hasBundledVideo = true
                                    in BUNDLED_IMAGE_EXTENSIONS -> hasBundledImage = true
                                }
                            }
                        }
                        else -> {
                            detectModuleChip(topLevel, normalized)?.let { detectedModules.add(it) }
                        }
                    }
                }
            }
        } catch (_: ZipException) {
            // Non-zip / corrupt archives fall back cleanly to metadata defaults.
        }

        if (hasBundledImage) {
            detectedModules.add("Wallpapers")
        } else if (hasNativeWallpaper) {
            detectedModules.add("Wallpaper")
        }
        if (hasBundledVideo) {
            detectedModules.add("Live")
        }

        val parsed = descriptionXml?.let { parseDescriptionXml(it) }
        val cleanFallback = if (fallbackName.endsWith(".mtz", ignoreCase = true)) {
            fallbackName.dropLast(4)
        } else {
            fallbackName
        }.ifBlank { "Theme" }

        return MtzInspectionResult(
            title = parsed?.title?.takeIf { it.isNotBlank() } ?: cleanFallback,
            author = parsed?.author?.takeIf { it.isNotBlank() } ?: "Unknown",
            version = parsed?.version.orEmpty(),
            uiVersion = parsed?.uiVersion.orEmpty(),
            modules = sortModules(detectedModules)
        )
    }

    fun extractPreviews(
        mtzFile: File,
        outputDir: File,
        maxPreviews: Int = 5
    ): List<String> {
        if (!mtzFile.exists()) return emptyList()
        return runCatching {
            val savedPaths = mutableListOf<String>()
            ZipFile(mtzFile).use { zip ->
                val allEntries = zip.entries().asSequence()
                    .filter { !it.isDirectory && isImageEntry(it) }
                    .toList()

                val previewCandidates = allEntries
                    .mapNotNull { entry ->
                        val norm = entry.name.trimStart('/').lowercase(Locale.US)
                        val rank = previewRank(norm)
                        if (rank != null) rank to entry else null
                    }
                    .sortedWith(compareBy<Pair<Int, ZipEntry>>({ it.first }, { it.second.name.lowercase(Locale.US) }))
                    .map { it.second }

                val selected = mutableListOf<ZipEntry>()
                selected.addAll(previewCandidates.take(maxPreviews))

                if (selected.size < 2) {
                    val existingNames = selected.mapTo(mutableSetOf()) { it.name }
                    val wallpaperFallbacks = allEntries
                        .filter { it.name !in existingNames }
                        .filter { entry ->
                            val norm = entry.name.trimStart('/').lowercase(Locale.US)
                            norm.startsWith("wallpaper/") || norm.contains("default_wallpaper") || norm.contains("default_lock_wallpaper")
                        }
                        .sortedBy { it.name.lowercase(Locale.US) }
                        .take(maxPreviews - selected.size)
                    selected.addAll(wallpaperFallbacks)
                }

                if (selected.isEmpty()) return@use
                if (!outputDir.exists()) outputDir.mkdirs()

                val seenFingerprints = hashSetOf<String>()
                var savedIdx = 0
                for (entry in selected) {
                    val rawBytes = readEntryBytesLimited(zip, entry) ?: continue
                    val crc = CRC32().apply { update(rawBytes) }.value
                    val fingerprint = "${rawBytes.size}:$crc"
                    if (!seenFingerprints.add(fingerprint)) continue

                    val decoded = decodeDownsampled(rawBytes, TARGET_PREVIEW_MAX_DIM) ?: continue
                    try {
                        val outFile = File(outputDir, "preview_$savedIdx.jpg")
                        FileOutputStream(outFile).use { fos ->
                            decoded.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                        }
                        if (outFile.exists() && outFile.length() > 0L) {
                            savedPaths.add(outFile.absolutePath)
                            savedIdx++
                        }
                    } finally {
                        decoded.recycle()
                    }
                }
                if (savedIdx > 0) {
                    val validNames = savedPaths.mapTo(hashSetOf()) { File(it).name }
                    outputDir.listFiles { f ->
                        f.isFile && f.name.startsWith("preview_") && f.name.endsWith(".jpg") && f.name !in validNames
                    }?.forEach { stale -> runCatching { stale.delete() } }
                }
            }
            savedPaths
        }.getOrDefault(emptyList())
    }

    private fun isImageEntry(entry: ZipEntry): Boolean {
        val norm = entry.name.trimStart('/').lowercase(Locale.US)
        if (norm.contains("__macosx") || norm.substringAfterLast('/').startsWith(".")) return false
        val ext = norm.substringAfterLast('.', "")
        if (ext !in IMAGE_EXTENSIONS) return false
        if (entry.size > MAX_PREVIEW_ENTRY_BYTES) return false
        return true
    }

    private fun previewRank(normPath: String): Int? {
        val fileName = normPath.substringAfterLast('/')
        val inPreviewDir = normPath.startsWith("preview/")
        val isPreviewFile = inPreviewDir || fileName.startsWith("preview_")
        if (!isPreviewFile) return null
        // Skip tiny thumbnail duplicates if full preview exists (still keep as low priority)
        val penalty = if (fileName.contains("small") || fileName.contains("thumb")) 20 else 0
        val base = when {
            fileName.contains("launcher") -> 0
            fileName.contains("icon") -> 1
            fileName.contains("lockscreen") || fileName.contains("lock") -> 2
            fileName.contains("statusbar") || fileName.contains("control") -> 3
            fileName.contains("home") -> 4
            fileName.contains("mms") -> 5
            fileName.contains("contact") || fileName.contains("dial") -> 6
            fileName.contains("setting") -> 7
            else -> 10
        }
        return base + penalty
    }

    private fun readEntryBytesLimited(zip: ZipFile, entry: ZipEntry): ByteArray? {
        return runCatching {
            zip.getInputStream(entry).use { input ->
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_PREVIEW_ENTRY_BYTES) return null
                    baos.write(buf, 0, read)
                }
                baos.toByteArray().takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    private fun decodeDownsampled(bytes: ByteArray, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sample = 1
            val longest = max(srcW, srcH)
            while (longest / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            val curMax = max(raw.width, raw.height)
            if (curMax <= maxDim) return raw

            val scale = maxDim.toFloat() / curMax.toFloat()
            val scaledW = (raw.width * scale).roundToInt().coerceAtLeast(1)
            val scaledH = (raw.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(raw, scaledW, scaledH, true)
            if (scaled !== raw) raw.recycle()
            scaled
        }.getOrNull()
    }

    private fun detectModuleChip(topLevel: String, fullPath: String): String? = when {
        topLevel == "icons" -> "Icons"
        topLevel == "lockscreen" -> "Lockscreen"
        topLevel.startsWith("clock") || topLevel == "com.android.deskclock" -> "Clock"
        topLevel == "com.android.systemui" -> "SystemUI"
        topLevel == "fonts" -> "Fonts"
        topLevel == "wallpaper" -> "Wallpaper"
        topLevel == "boots" || topLevel == "bootanimation" || fullPath.contains("bootanimation") -> "Boot"
        topLevel == "com.miui.home" -> "Launcher"
        topLevel == "framework-res" || topLevel == "framework-miui-res" -> "Framework"
        topLevel == "com.android.settings" -> "Settings"
        topLevel == "com.android.contacts" -> "Dialer"
        topLevel == "com.android.mms" -> "Messages"
        topLevel == "aether_widgets" -> "Widgets"
        else -> null
    }

    private data class ParsedXml(
        val title: String = "",
        val author: String = "",
        val version: String = "",
        val uiVersion: String = ""
    )

    private fun parseDescriptionXml(xml: String): ParsedXml {
        var title = ""
        var enTitle = ""
        var author = ""
        var designer = ""
        var version = ""
        var uiVersion = ""

        runCatching {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var inTitlesBlock = false
            var currentTag = ""
            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty().lowercase(Locale.US)
                        currentTag = tag
                        if (tag == "titles") inTitlesBlock = true
                    }

                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when {
                                inTitlesBlock && currentTag == "en_us" -> enTitle = text
                                inTitlesBlock && title.isEmpty() -> title = text
                                currentTag == "title" && title.isEmpty() -> title = text
                                currentTag == "author" -> author = text
                                currentTag == "designer" -> designer = text
                                currentTag == "version" -> version = text
                                currentTag == "uiversion" -> uiVersion = text
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("titles", ignoreCase = true)) {
                            inTitlesBlock = false
                        }
                        currentTag = ""
                    }
                }
                event = parser.next()
            }
        }

        return ParsedXml(
            title = enTitle.ifBlank { title },
            author = author.ifBlank { designer },
            version = version,
            uiVersion = uiVersion
        )
    }

    private fun readLimitedUtf8(zip: ZipFile, entry: ZipEntry, maxBytes: Int): String {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        zip.getInputStream(entry).use { input ->
            while (total < maxBytes) {
                val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
                if (read == -1) break
                baos.write(buf, 0, read)
                total += read
            }
        }
        return baos.toString(Charsets.UTF_8.name())
    }
}
