package dev.aether.feature.widgets.data

import android.content.Context
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

internal enum class GoogleFontCategory(val label: String) {
    SANS("Sans"),
    SERIF("Serif"),
    MONO("Mono"),
    DISPLAY("Display"),
    PIXEL("Pixel")
}

internal data class GoogleFontEntry(
    val family: String,
    val category: GoogleFontCategory,
    val weights: List<Int> = listOf(400)
)

internal object GoogleFontFetcher {
    private const val CACHE_DIR_NAME = "google_fonts"
    private const val PREVIEW_CACHE_DIR_NAME = "google_fonts_preview"
    private const val USER_AGENT = "Aether-Android/1.0"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val PREVIEW_TIMEOUT_MS = 6_000
    private const val MAX_FONT_BYTES = 12 * 1024 * 1024
    private const val MAX_PREVIEW_BYTES = 512 * 1024

    private val previewSemaphore = Semaphore(3)
    private val previewMemoryCache = ConcurrentHashMap<String, Typeface>()

    val STANDARD_WEIGHTS: List<Int> = listOf(300, 400, 500, 600, 700)

    val CURATED_FONTS: List<GoogleFontEntry> = listOf(
        // Sans
        GoogleFontEntry("Inter", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Space Grotesk", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Plus Jakarta Sans", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("DM Sans", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Outfit", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Manrope", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Bricolage Grotesque", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Syne", GoogleFontCategory.SANS, listOf(400, 500, 600, 700)),
        GoogleFontEntry("Sora", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Urbanist", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Archivo", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Figtree", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Rubik", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Work Sans", GoogleFontCategory.SANS, listOf(300, 400, 500, 600, 700)),

        // Serif
        GoogleFontEntry("Instrument Serif", GoogleFontCategory.SERIF, listOf(400)),
        GoogleFontEntry("Playfair Display", GoogleFontCategory.SERIF, listOf(400, 500, 600, 700)),
        GoogleFontEntry("Cormorant Garamond", GoogleFontCategory.SERIF, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Fraunces", GoogleFontCategory.SERIF, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Newsreader", GoogleFontCategory.SERIF, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Lora", GoogleFontCategory.SERIF, listOf(400, 500, 600, 700)),
        GoogleFontEntry("Bodoni Moda", GoogleFontCategory.SERIF, listOf(400, 500, 600, 700)),
        GoogleFontEntry("DM Serif Display", GoogleFontCategory.SERIF, listOf(400)),
        GoogleFontEntry("Libre Baskerville", GoogleFontCategory.SERIF, listOf(400, 700)),
        GoogleFontEntry("Cinzel", GoogleFontCategory.SERIF, listOf(400, 500, 600, 700)),

        // Mono
        GoogleFontEntry("JetBrains Mono", GoogleFontCategory.MONO, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Space Mono", GoogleFontCategory.MONO, listOf(400, 700)),
        GoogleFontEntry("IBM Plex Mono", GoogleFontCategory.MONO, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Fira Code", GoogleFontCategory.MONO, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Roboto Mono", GoogleFontCategory.MONO, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Major Mono Display", GoogleFontCategory.MONO, listOf(400)),
        GoogleFontEntry("Azeret Mono", GoogleFontCategory.MONO, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Share Tech Mono", GoogleFontCategory.MONO, listOf(400)),
        GoogleFontEntry("Geist Mono", GoogleFontCategory.MONO, listOf(300, 400, 500, 600, 700)),

        // Display
        GoogleFontEntry("Bebas Neue", GoogleFontCategory.DISPLAY, listOf(400)),
        GoogleFontEntry("Oswald", GoogleFontCategory.DISPLAY, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Anton", GoogleFontCategory.DISPLAY, listOf(400)),
        GoogleFontEntry("Unbounded", GoogleFontCategory.DISPLAY, listOf(300, 400, 500, 600, 700)),
        GoogleFontEntry("Righteous", GoogleFontCategory.DISPLAY, listOf(400)),
        GoogleFontEntry("Orbitron", GoogleFontCategory.DISPLAY, listOf(400, 500, 600, 700)),
        GoogleFontEntry("Michroma", GoogleFontCategory.DISPLAY, listOf(400)),
        GoogleFontEntry("Cinzel Decorative", GoogleFontCategory.DISPLAY, listOf(400, 700)),

        // Pixel / Dot
        GoogleFontEntry("DotGothic16", GoogleFontCategory.PIXEL, listOf(400)),
        GoogleFontEntry("Silkscreen", GoogleFontCategory.PIXEL, listOf(400, 700)),
        GoogleFontEntry("Press Start 2P", GoogleFontCategory.PIXEL, listOf(400)),
        GoogleFontEntry("VT323", GoogleFontCategory.PIXEL, listOf(400)),
        GoogleFontEntry("Pixelify Sans", GoogleFontCategory.PIXEL, listOf(400, 500, 600, 700)),
        GoogleFontEntry("Doto", GoogleFontCategory.PIXEL, listOf(300, 400, 500, 600, 700))
    )

    internal fun normalizeFamily(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")

    internal fun weightLabel(weight: Int): String = when (weight) {
        100 -> "Thin"
        200 -> "ExtraLight"
        300 -> "Light"
        400 -> "Regular"
        500 -> "Medium"
        600 -> "SemiBold"
        700 -> "Bold"
        800 -> "ExtraBold"
        900 -> "Black"
        else -> weight.toString()
    }

    internal fun buildCacheFileName(family: String, weight: Int): String {
        val cleanFamily = normalizeFamily(family)
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]+"""), "")
            .trim()
            .ifBlank { "Google Font" }
        val clampedWeight = weight.coerceIn(100, 900)
        return if (clampedWeight == 400) {
            "$cleanFamily.ttf"
        } else {
            "$cleanFamily ${weightLabel(clampedWeight)}.ttf"
        }
    }

    internal fun buildCssUrl(family: String, weight: Int? = null): String {
        val normalized = normalizeFamily(family)
        val encoded = URLEncoder.encode(normalized, StandardCharsets.UTF_8.name())
        return if (weight != null) {
            val w = weight.coerceIn(100, 900)
            "https://fonts.googleapis.com/css2?family=$encoded:wght@$w"
        } else {
            "https://fonts.googleapis.com/css2?family=$encoded"
        }
    }

    internal fun buildPreviewSampleText(family: String): String {
        val base = "Aa12:47 ${normalizeFamily(family)}"
        return buildString {
            val seen = HashSet<Char>()
            for (ch in base) {
                if (seen.add(ch)) append(ch)
            }
        }
    }

    internal fun buildPreviewCssUrl(family: String, weight: Int? = null): String {
        val sample = URLEncoder.encode(buildPreviewSampleText(family), StandardCharsets.UTF_8.name())
        return "${buildCssUrl(family, weight)}&text=$sample"
    }

    private val CSS_URL_REGEX = Regex(
        """url\(\s*(['"]?)(https://fonts\.gstatic\.com/[^'")\s]+\.(?:ttf|otf)(?:\?[^'")\s]*)?)\1\s*\)""",
        RegexOption.IGNORE_CASE
    )

    internal fun parseFontUrlFromCss(css: String): String? {
        val match = CSS_URL_REGEX.find(css) ?: return null
        return match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
    }

    internal fun hasValidFontMagicBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        val isTrueType = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
        val isOtfCff = b0 == 0x4F && b1 == 0x54 && b2 == 0x54 && b3 == 0x4F // "OTTO"
        val isAppleTrue = b0 == 0x74 && b1 == 0x72 && b2 == 0x75 && b3 == 0x65 // "true"
        return isTrueType || isOtfCff || isAppleTrue
    }

    fun cacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, CACHE_DIR_NAME)

    fun cachedFile(context: Context, family: String, weight: Int): File =
        File(cacheDir(context), buildCacheFileName(family, weight))

    fun isCached(context: Context, family: String, weight: Int): Boolean {
        val file = cachedFile(context, family, weight)
        return file.exists() && file.length() > 0L
    }

    fun previewCacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, PREVIEW_CACHE_DIR_NAME)

    suspend fun fetchPreviewTypeface(
        context: Context,
        family: String,
        weight: Int = 400
    ): Typeface? = withContext(Dispatchers.IO) {
        val cleanFamily = normalizeFamily(family)
        if (cleanFamily.isBlank()) return@withContext null
        val clampedWeight = weight.coerceIn(100, 900)
        val memKey = "${cleanFamily.lowercase()}|$clampedWeight"
        previewMemoryCache[memKey]?.let { return@withContext it }

        // Reuse full downloaded font immediately if already cached offline.
        val fullFile = cachedFile(context, cleanFamily, clampedWeight)
        if (fullFile.exists() && fullFile.length() > 0L) {
            val loaded = runCatching { Typeface.createFromFile(fullFile) }.getOrNull()
            if (loaded != null) {
                previewMemoryCache[memKey] = loaded
                return@withContext loaded
            }
        }

        val pDir = previewCacheDir(context)
        val previewFile = File(pDir, buildCacheFileName(cleanFamily, clampedWeight))
        if (previewFile.exists() && previewFile.length() > 0L) {
            val loaded = runCatching { Typeface.createFromFile(previewFile) }.getOrNull()
            if (loaded != null) {
                previewMemoryCache[memKey] = loaded
                return@withContext loaded
            }
            previewFile.delete()
        }

        previewSemaphore.withPermit {
            previewMemoryCache[memKey]?.let { return@withPermit it }
            runCatching {
                pDir.mkdirs()
                val css = requestPreviewCssWithFallback(cleanFamily, clampedWeight)
                val fontUrl = parseFontUrlFromCss(css) ?: return@runCatching null
                val bytes = downloadBytes(fontUrl, MAX_PREVIEW_BYTES, PREVIEW_TIMEOUT_MS)
                if (!hasValidFontMagicBytes(bytes)) return@runCatching null
                val tmp = File(pDir, ".${previewFile.name}.${System.nanoTime()}.tmp")
                try {
                    FileOutputStream(tmp).use { it.write(bytes) }
                    if (!tmp.renameTo(previewFile)) {
                        tmp.copyTo(previewFile, overwrite = true)
                        tmp.delete()
                    }
                } catch (err: Throwable) {
                    tmp.delete()
                    throw err
                }
                val loaded = runCatching { Typeface.createFromFile(previewFile) }.getOrNull()
                if (loaded == null) {
                    previewFile.delete()
                    null
                } else {
                    previewMemoryCache[memKey] = loaded
                    loaded
                }
            }.getOrNull()
        }
    }

    suspend fun fetchFontFile(
        context: Context,
        family: String,
        weight: Int = 400
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanFamily = normalizeFamily(family)
            if (cleanFamily.isBlank()) error("Enter a Google Font family name")
            val clampedWeight = weight.coerceIn(100, 900)

            val dir = cacheDir(context).apply { mkdirs() }
            val destFile = File(dir, buildCacheFileName(cleanFamily, clampedWeight))
            if (destFile.exists() && destFile.length() > 0L) {
                val cachedOk = runCatching { Typeface.createFromFile(destFile) }.getOrNull() != null
                if (cachedOk) return@runCatching destFile
                destFile.delete()
            }

            val css = requestCssWithFallback(cleanFamily, clampedWeight)
            val fontUrl = parseFontUrlFromCss(css)
                ?: error("No downloadable .ttf/.otf font returned for '$cleanFamily'")

            val bytes = downloadBytes(fontUrl, MAX_FONT_BYTES)
            if (!hasValidFontMagicBytes(bytes)) {
                error("Downloaded file for '$cleanFamily' is not a valid TTF/OTF font")
            }

            val tmpFile = File(dir, ".${destFile.name}.${System.nanoTime()}.tmp")
            try {
                FileOutputStream(tmpFile).use { it.write(bytes) }
                if (!tmpFile.renameTo(destFile)) {
                    tmpFile.copyTo(destFile, overwrite = true)
                    tmpFile.delete()
                }
            } catch (err: Throwable) {
                tmpFile.delete()
                throw err
            }

            val loaded = runCatching { Typeface.createFromFile(destFile) }.getOrNull()
            if (loaded == null) {
                destFile.delete()
                error("Android could not load font '$cleanFamily'")
            }

            destFile
        }
    }

    private fun requestPreviewCssWithFallback(family: String, weight: Int): String {
        val primary = httpGetText(buildPreviewCssUrl(family, weight), PREVIEW_TIMEOUT_MS)
        if (primary.isSuccess) return primary.getOrThrow()
        val fallback = httpGetText(buildPreviewCssUrl(family, null), PREVIEW_TIMEOUT_MS)
        return fallback.getOrThrow()
    }

    private fun requestCssWithFallback(family: String, weight: Int): String {
        val primaryUrl = buildCssUrl(family, weight)
        val primary = httpGetText(primaryUrl)
        if (primary.isSuccess) return primary.getOrThrow()

        val primaryCode = (primary.exceptionOrNull() as? HttpStatusException)?.code
        // Single-weight fonts (Instrument Serif, DotGothic16, Bebas Neue) return HTTP 400 when :wght@ is specified.
        if (primaryCode == HttpURLConnection.HTTP_BAD_REQUEST || weight != 400) {
            val fallback = httpGetText(buildCssUrl(family, null))
            if (fallback.isSuccess) return fallback.getOrThrow()
            val fallbackErr = fallback.exceptionOrNull()
            if (fallbackErr is HttpStatusException &&
                (fallbackErr.code == HttpURLConnection.HTTP_BAD_REQUEST || fallbackErr.code == HttpURLConnection.HTTP_NOT_FOUND)
            ) {
                error("Font '$family' was not found on Google Fonts")
            }
            if (fallbackErr != null) throw fallbackErr
        }

        val err = primary.exceptionOrNull()
        if (err is HttpStatusException &&
            (err.code == HttpURLConnection.HTTP_BAD_REQUEST || err.code == HttpURLConnection.HTTP_NOT_FOUND)
        ) {
            error("Font '$family' was not found on Google Fonts")
        }
        throw (err ?: IllegalStateException("Failed to fetch Google Font CSS"))
    }

    private class HttpStatusException(val code: Int, message: String) : IllegalStateException(message)

    private fun httpGetText(urlStr: String, timeoutMs: Int = CONNECT_TIMEOUT_MS): Result<String> = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            // Minimal non-WOFF2 User-Agent so Google Fonts returns direct .ttf / .otf URLs.
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw HttpStatusException(code, "Google Fonts returned HTTP $code")
            }
            conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadBytes(urlStr: String, maxBytes: Int, timeoutMs: Int = CONNECT_TIMEOUT_MS): ByteArray {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw HttpStatusException(code, "Font download failed (HTTP $code)")
            }
            val declaredLen = conn.contentLengthLong
            if (declaredLen > maxBytes) {
                error("Font file exceeds ${maxBytes / (1024 * 1024)} MB limit")
            }
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) {
                        error("Font file exceeds ${maxBytes / (1024 * 1024)} MB limit")
                    }
                    out.write(buf, 0, read)
                }
                return out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }
}
