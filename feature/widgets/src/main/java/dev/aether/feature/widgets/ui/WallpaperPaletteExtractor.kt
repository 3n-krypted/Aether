package dev.aether.feature.widgets.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.compose.ui.graphics.Color
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class ColorSwatch(
    val label: String,
    val hex: String?,
    val color: Color?
)

internal enum class WallpaperPaletteSource {
    SAMPLED,
    SYSTEM_FALLBACK
}

internal enum class WallpaperPaletteTone {
    MONOCHROME,
    NEUTRAL_ACCENT,
    COLORFUL
}

internal data class WallpaperColorPalette(
    val surfaceTints: List<ColorSwatch> = emptyList(),
    val accents: List<ColorSwatch> = emptyList(),
    val textColors: List<ColorSwatch> = emptyList(),
    val borderColors: List<ColorSwatch> = emptyList(),
    val source: WallpaperPaletteSource = WallpaperPaletteSource.SAMPLED,
    val tone: WallpaperPaletteTone = WallpaperPaletteTone.MONOCHROME
) {
    val isEmpty: Boolean
        get() = surfaceTints.isEmpty() && accents.isEmpty() && textColors.isEmpty()
}

private data class SeedSample(
    val seeds: List<Int>,
    val vibrant: Int?,
    val colorfulRatio: Float
)

internal object WallpaperPaletteExtractor {

    private const val TAG = "AetherWpPalette"
    private const val SYSTEM_BACKDROP_KEY = "__system_wallpaper__"

    private val backdropLock = Any()
    private var cachedBackdropKey: String? = null
    private var cachedBackdropBitmap: Bitmap? = null
    private var cachedBackdropLoaded: Boolean = false

    fun computeBackdropCacheKey(activeWallpaperPath: String?, activeWallpaperIsVideo: Boolean): String {
        if (activeWallpaperPath.isNullOrBlank()) return SYSTEM_BACKDROP_KEY
        val file = File(activeWallpaperPath)
        val stamp = if (file.exists()) "${file.lastModified()}:${file.length()}" else "missing"
        return "$activeWallpaperPath|$activeWallpaperIsVideo|$stamp"
    }

    /** Returns (hasCachedEntry, cachedBitmap). Safe to call from main thread (no disk stat if [key] matches). */
    fun peekCachedBackdrop(activeWallpaperPath: String?, activeWallpaperIsVideo: Boolean): Pair<Boolean, Bitmap?> {
        val targetPrefix = if (activeWallpaperPath.isNullOrBlank()) {
            SYSTEM_BACKDROP_KEY
        } else {
            "$activeWallpaperPath|$activeWallpaperIsVideo|"
        }
        return synchronized(backdropLock) {
            val k = cachedBackdropKey
            if (cachedBackdropLoaded && k != null && (k == targetPrefix || k.startsWith(targetPrefix))) {
                val bmp = cachedBackdropBitmap?.takeUnless { it.isRecycled }
                true to bmp
            } else {
                false to null
            }
        }
    }

    fun storeCachedBackdrop(key: String, bitmap: Bitmap?) {
        synchronized(backdropLock) {
            cachedBackdropKey = key
            cachedBackdropBitmap = bitmap?.takeUnless { it.isRecycled }
            cachedBackdropLoaded = true
        }
    }

    val XIAOMI_HOME_WALLPAPER_CANDIDATES = listOf(
        "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.jpg",
        "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.png",
        "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.jpeg",
        "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.webp",
        "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper",
        "/data/system/theme_magic/users/0/wallpaper/home_wallpaper.jpg",
        "/data/system/theme_magic/users/0/wallpaper/home_wallpaper.png",
        "/data/system/users/0/wallpaper_orig",
        "/data/system/users/0/wallpaper"
    )

    private val WARM_OBSIDIAN_SURFACES = listOf(
        0xFF161616.toInt(),
        0xFF1F1E1C.toInt(),
        0xFF111111.toInt(),
        0xFF262522.toInt()
    )
    private val CRISP_STONE_ACCENTS = listOf(
        0xFFC4C2BD.toInt(),
        0xFFE1E0DC.toInt(),
        0xFF9A9893.toInt(),
        0xFF7A7874.toInt()
    )
    private val WARM_IVORY_INKS = listOf(
        0xFFE1E0DC.toInt(),
        0xFFF2F1ED.toInt(),
        0xFFCBC9C3.toInt()
    )
    private val SOFT_STONE_BORDERS = listOf(
        0xFFB5B3AE.toInt(),
        0xFFE1E0DC.toInt(),
        0xFF8A8883.toInt()
    )

    // Near-monochrome threshold: <2% colorful pixels = strict Warm Ivory/Obsidian neutral.
    // 2%–14% colorful pixels with a coherent vibrant bucket = Neutral base + real accent pop.
    internal const val MIN_ACCENT_COLORFUL_RATIO = 0.02f
    private const val FULL_COLOR_RATIO = 0.14f

    fun extract(
        context: Context,
        wallpaperBitmap: Bitmap?,
        colorMatrixValues: FloatArray?,
        allowSystemColorsFallback: Boolean = true
    ): WallpaperColorPalette {
        val seedColors = mutableListOf<Int>()
        var vibrantSeed: Int? = null
        var colorfulRatio = 0f
        var source = WallpaperPaletteSource.SAMPLED

        if (wallpaperBitmap != null && !wallpaperBitmap.isRecycled) {
            val sample = extractSeedsFromBitmap(wallpaperBitmap, colorMatrixValues)
            seedColors.addAll(sample.seeds)
            vibrantSeed = sample.vibrant
            colorfulRatio = sample.colorfulRatio
        }

        if (seedColors.isEmpty() && allowSystemColorsFallback) {
            val fallback = extractSeedsFromSystemWallpaperColors(context)
            if (fallback.isNotEmpty()) {
                val wm = runCatching { WallpaperManager.getInstance(context.applicationContext) }.getOrNull()
                if (wm != null && isHyperOsImageWallpaper(wm)) {
                    Log.w(TAG, "Pixel sampling unavailable on HyperOS ImageWallpaper; using WallpaperColors fallback")
                } else {
                    Log.d(TAG, "Using WallpaperManager.getWallpaperColors fallback")
                }
                seedColors.addAll(fallback)
                source = WallpaperPaletteSource.SYSTEM_FALLBACK
            }
        }

        if (seedColors.isEmpty()) {
            Log.w(TAG, "No wallpaper seeds extracted (bitmap=${wallpaperBitmap != null}, fallbackAllowed=$allowSystemColorsFallback)")
            return WallpaperColorPalette()
        }

        val monochromeSeeds = isMonochromePalette(seedColors)
        val tone = when {
            source == WallpaperPaletteSource.SYSTEM_FALLBACK -> {
                if (monochromeSeeds) {
                    WallpaperPaletteTone.MONOCHROME
                } else {
                    WallpaperPaletteTone.COLORFUL
                }
            }
            colorfulRatio < MIN_ACCENT_COLORFUL_RATIO || monochromeSeeds -> {
                WallpaperPaletteTone.MONOCHROME
            }
            colorfulRatio < FULL_COLOR_RATIO && vibrantSeed != null -> {
                WallpaperPaletteTone.NEUTRAL_ACCENT
            }
            else -> WallpaperPaletteTone.COLORFUL
        }

        Log.d(
            TAG,
            "Extracted palette: source=$source tone=$tone colorfulRatio=${"%.3f".format(Locale.US, colorfulRatio)} " +
                "monochromeSeeds=$monochromeSeeds seeds=${seedColors.joinToString { toHexRgb(it) }} " +
                "vibrant=${vibrantSeed?.let { toHexRgb(it) }}"
        )

        return when (tone) {
            WallpaperPaletteTone.MONOCHROME -> {
                WallpaperColorPalette(
                    surfaceTints = buildFixedSwatches(WARM_OBSIDIAN_SURFACES, "Obsidian"),
                    accents = buildFixedSwatches(CRISP_STONE_ACCENTS, "Stone"),
                    textColors = buildFixedSwatches(WARM_IVORY_INKS, "Ivory"),
                    borderColors = buildFixedSwatches(SOFT_STONE_BORDERS, "Border"),
                    source = source,
                    tone = tone
                )
            }
            WallpaperPaletteTone.NEUTRAL_ACCENT -> {
                val accentPop = vibrantSeed?.let { deriveAccent(it, isMonochrome = false) }
                val accentList = buildList {
                    if (accentPop != null) add(accentPop)
                    addAll(CRISP_STONE_ACCENTS)
                }.distinct()
                WallpaperColorPalette(
                    surfaceTints = buildFixedSwatches(WARM_OBSIDIAN_SURFACES, "Obsidian"),
                    accents = buildFixedSwatches(accentList, "WP Accent"),
                    textColors = buildFixedSwatches(WARM_IVORY_INKS, "Ivory"),
                    borderColors = buildFixedSwatches(SOFT_STONE_BORDERS, "Border"),
                    source = source,
                    tone = tone
                )
            }
            WallpaperPaletteTone.COLORFUL -> {
                val surfaceTints = buildRoleSwatches(seedColors, "WP Tint") { deriveSurfaceTint(it, false) }
                val accentSeeds = if (vibrantSeed != null && !isVibrant(seedColors.first())) {
                    listOf(vibrantSeed) + seedColors.filter { it != vibrantSeed }
                } else {
                    seedColors
                }
                val accents = buildRoleSwatches(accentSeeds, "WP Accent") { deriveAccent(it, false) }
                val textColors = buildRoleSwatches(seedColors, "WP Ink") { deriveReadableInk(it, false) }
                val borderColors = buildRoleSwatches(seedColors, "WP Border") { deriveBorderColor(it, false) }
                WallpaperColorPalette(
                    surfaceTints = surfaceTints,
                    accents = accents,
                    textColors = textColors,
                    borderColors = borderColors,
                    source = source,
                    tone = tone
                )
            }
        }
    }

    /** Share of pixels that carry real color, ignoring gray and near-black compression noise. */
    fun colorfulRatio(source: Bitmap, colorMatrixValues: FloatArray?): Float =
        extractSeedsFromBitmap(source, colorMatrixValues).colorfulRatio

    fun isStaticImageWallpaper(wm: WallpaperManager): Boolean {
        val info = runCatching { wm.wallpaperInfo }.getOrNull() ?: return true
        val className = info.component?.className.orEmpty()
        return className.endsWith("ImageWallpaper", ignoreCase = true)
    }

    fun isHyperOsImageWallpaper(wm: WallpaperManager): Boolean {
        val info = runCatching { wm.wallpaperInfo }.getOrNull() ?: return false
        val pkg = info.packageName.orEmpty()
        val className = info.component?.className.orEmpty()
        val isXiaomiPkg = pkg.contains("miui", ignoreCase = true) || pkg.contains("xiaomi", ignoreCase = true)
        return isXiaomiPkg && className.endsWith("ImageWallpaper", ignoreCase = true)
    }

    private fun isHyperOsStaticCandidate(wm: WallpaperManager): Boolean {
        if (isStaticImageWallpaper(wm)) return true
        val info = runCatching { wm.wallpaperInfo }.getOrNull() ?: return true
        val pkg = info.packageName.orEmpty().lowercase(Locale.US)
        val cls = info.component?.className.orEmpty().lowercase(Locale.US)
        val isXiaomiPkg = pkg.contains("miui") || pkg.contains("xiaomi")
        val isDynamicClass = cls.contains("video") || cls.contains("super") || cls.contains("live") || cls.contains("aether")
        return isXiaomiPkg && !isDynamicClass
    }

    internal fun isNeutralSeed(rgb: Int): Boolean {
        val r = AndroidColor.red(rgb)
        val g = AndroidColor.green(rgb)
        val b = AndroidColor.blue(rgb)
        val high = maxOf(r, g, b)
        // 24/255 (~0.094) and spread <= 14 ignore near-black/gray compression tint without dropping dark moody hues
        return high - minOf(r, g, b) <= 14 || high <= 24
    }

    private fun isVibrant(rgb: Int): Boolean {
        if (isNeutralSeed(rgb)) return false
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(rgb, hsv)
        return hsv[1] >= 0.20f && hsv[2] >= 0.18f
    }

    private fun extractSeedsFromBitmap(source: Bitmap, colorMatrixValues: FloatArray?): SeedSample {
        val sampleSize = 48
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)
        val scale = sampleSize.toFloat() / max(srcW, srcH).toFloat()
        val dstW = (srcW * scale).toInt().coerceIn(8, sampleSize)
        val dstH = (srcH * scale).toInt().coerceIn(8, sampleSize)

        val sampled = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(sampled)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            if (colorMatrixValues != null && colorMatrixValues.size == 20) {
                paint.colorFilter = ColorMatrixColorFilter(colorMatrixValues)
            }
            canvas.drawBitmap(source, null, Rect(0, 0, dstW, dstH), paint)

            val pixels = IntArray(dstW * dstH)
            sampled.getPixels(pixels, 0, dstW, 0, 0, dstW, dstH)

            class Bucket {
                var count = 0
                var sumR = 0L
                var sumG = 0L
                var sumB = 0L
            }

            val buckets = HashMap<Int, Bucket>(256)
            var validPixels = 0
            var colorful = 0
            for (px in pixels) {
                val a = AndroidColor.alpha(px)
                if (a < 180) continue
                validPixels++
                val r = AndroidColor.red(px)
                val g = AndroidColor.green(px)
                val b = AndroidColor.blue(px)
                if (!isNeutralSeed(px)) colorful++
                val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
                val bucket = buckets.getOrPut(key) { Bucket() }
                bucket.count++
                bucket.sumR += r
                bucket.sumG += g
                bucket.sumB += b
            }

            if (buckets.isEmpty()) return SeedSample(emptyList(), null, 0f)

            val hsv = FloatArray(3)
            data class Candidate(val rgb: Int, val count: Int, val sat: Float, val value: Float, val score: Float)

            val total = validPixels.coerceAtLeast(1).toFloat()
            val colorfulRatio = colorful / total
            val candidates = buckets.values.map { b ->
                val r = (b.sumR / b.count).toInt().coerceIn(0, 255)
                val g = (b.sumG / b.count).toInt().coerceIn(0, 255)
                val bl = (b.sumB / b.count).toInt().coerceIn(0, 255)
                val rgb = AndroidColor.rgb(r, g, bl)
                AndroidColor.colorToHSV(rgb, hsv)
                val pop = b.count / total
                val midLumaBonus = 1f - abs(hsv[2] - 0.52f)
                // Only reward saturation when a bucket has meaningful luminance & population
                // (prevents dark JPEG/compression tint artifacts from looking like blue accents)
                val effectiveSat = if (hsv[2] < 0.20f || pop < 0.015f) 0f else hsv[1]
                val chromaBonus = 0.55f + effectiveSat * 1.15f
                val score = (sqrt(pop) * 1.6f) * chromaBonus * (0.60f + midLumaBonus * 0.40f)
                Candidate(rgb, b.count, hsv[1], hsv[2], score)
            }.sortedByDescending { it.score }

            val picked = mutableListOf<Int>()
            // 1) Pick top visually representative candidate
            candidates.firstOrNull()?.let { picked.add(it.rgb) }

            // 2) Pick a distinct vibrant accent only when the image actually has >=3% colorful pixels
            val vibrant = if (colorfulRatio >= MIN_ACCENT_COLORFUL_RATIO) {
                candidates.firstOrNull { c ->
                    c.count / total >= 0.015f &&
                        isVibrant(c.rgb) &&
                        picked.all { colorDistance(it, c.rgb) >= 48f }
                }?.rgb ?: candidates.firstOrNull { c ->
                    c.count / total >= 0.015f && isVibrant(c.rgb)
                }?.rgb
            } else {
                null
            }
            vibrant?.let { if (picked.none { p -> p == it }) picked.add(it) }

            // 3) Fill remaining up to 4 with maximally distinct well-populated candidates
            for (c in candidates) {
                if (picked.size >= 4) break
                if (picked.all { colorDistance(it, c.rgb) >= 42f }) {
                    picked.add(c.rgb)
                }
            }
            for (c in candidates) {
                if (picked.size >= 4) break
                if (picked.all { colorDistance(it, c.rgb) >= 22f }) {
                    picked.add(c.rgb)
                }
            }
            SeedSample(picked, vibrant, colorfulRatio)
        } finally {
            sampled.recycle()
        }
    }

    private fun extractSeedsFromSystemWallpaperColors(context: Context): List<Int> {
        return runCatching {
            val wm = WallpaperManager.getInstance(context.applicationContext)
            val wc = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return@runCatching emptyList()
            listOfNotNull(
                wc.primaryColor.toArgb(),
                wc.secondaryColor?.toArgb(),
                wc.tertiaryColor?.toArgb()
            ).distinct()
        }.getOrDefault(emptyList())
    }

    private fun buildFixedSwatches(argbs: List<Int>, labelPrefix: String): List<ColorSwatch> {
        val result = mutableListOf<ColorSwatch>()
        val seenHex = HashSet<String>()
        argbs.forEachIndexed { idx, argb ->
            val hex = toHexRgb(argb)
            if (seenHex.add(hex)) {
                result.add(
                    ColorSwatch(
                        label = "$labelPrefix ${idx + 1}",
                        hex = hex,
                        color = Color(argb)
                    )
                )
            }
        }
        return result.take(4)
    }

    private fun buildRoleSwatches(
        seeds: List<Int>,
        labelPrefix: String,
        transform: (Int) -> Int
    ): List<ColorSwatch> {
        val result = mutableListOf<ColorSwatch>()
        val seenHex = HashSet<String>()
        seeds.forEachIndexed { idx, seed ->
            val argb = transform(seed)
            val hex = toHexRgb(argb)
            if (seenHex.add(hex)) {
                result.add(
                    ColorSwatch(
                        label = "$labelPrefix ${idx + 1}",
                        hex = hex,
                        color = Color(argb)
                    )
                )
            }
        }
        return result.take(4)
    }

    internal fun isMonochromePalette(seeds: List<Int>): Boolean {
        if (seeds.isEmpty()) return true
        val hsv = FloatArray(3)
        var maxMeaningfulSat = 0f
        for (seed in seeds) {
            AndroidColor.colorToHSV(seed, hsv)
            val r = AndroidColor.red(seed)
            val g = AndroidColor.green(seed)
            val b = AndroidColor.blue(seed)
            val spread = maxOf(r, g, b) - minOf(r, g, b)
            // Ignore tiny RGB channel noise in dark/gray pixels (e.g. compression blue cast)
            if (spread <= 14) continue
            if (hsv[2] >= 0.12f && hsv[1] > maxMeaningfulSat) {
                maxMeaningfulSat = hsv[1]
            }
        }
        return maxMeaningfulSat < 0.16f
    }

    private fun deriveSurfaceTint(seedRgb: Int, isMonochrome: Boolean): Int {
        if (isMonochrome || isNeutralSeed(seedRgb)) return 0xFF161616.toInt()
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(seedRgb, hsv)
        val sat = if (hsv[1] < 0.12f) 0f else hsv[1].coerceAtMost(0.32f)
        val value = (0.09f + hsv[2] * 0.08f).coerceIn(0.09f, 0.18f)
        return AndroidColor.HSVToColor(floatArrayOf(hsv[0], sat, value))
    }

    private fun deriveAccent(seedRgb: Int, isMonochrome: Boolean): Int {
        if (isMonochrome || isNeutralSeed(seedRgb)) return 0xFFC4C2BD.toInt()
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(seedRgb, hsv)
        if (hsv[1] < 0.14f) return 0xFFC4C2BD.toInt()
        val sat = (hsv[1] * 1.10f).coerceIn(0.32f, 0.80f)
        val value = (hsv[2] * 1.12f).coerceIn(0.72f, 0.94f)
        return AndroidColor.HSVToColor(floatArrayOf(hsv[0], sat, value))
    }

    private fun deriveReadableInk(seedRgb: Int, isMonochrome: Boolean): Int {
        if (isMonochrome || isNeutralSeed(seedRgb)) return 0xFFE1E0DC.toInt()
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(seedRgb, hsv)
        val sat = if (hsv[1] < 0.12f) 0f else (hsv[1] * 0.22f).coerceIn(0f, 0.12f)
        val value = (0.89f + hsv[2] * 0.08f).coerceIn(0.88f, 0.97f)
        return AndroidColor.HSVToColor(floatArrayOf(hsv[0], sat, value))
    }

    private fun deriveBorderColor(seedRgb: Int, isMonochrome: Boolean): Int {
        if (isMonochrome || isNeutralSeed(seedRgb)) return 0xFFB5B3AE.toInt()
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(seedRgb, hsv)
        val sat = if (hsv[1] < 0.12f) 0f else (hsv[1] * 0.36f).coerceIn(0f, 0.24f)
        val value = (0.68f + hsv[2] * 0.22f).coerceIn(0.66f, 0.92f)
        return AndroidColor.HSVToColor(floatArrayOf(hsv[0], sat, value))
    }

    private fun colorDistance(c1: Int, c2: Int): Float {
        val dr = (AndroidColor.red(c1) - AndroidColor.red(c2)).toFloat()
        val dg = (AndroidColor.green(c1) - AndroidColor.green(c2)).toFloat()
        val db = (AndroidColor.blue(c1) - AndroidColor.blue(c2)).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    fun formatSummary(palette: WallpaperColorPalette): String? {
        if (palette.isEmpty) return null
        return buildList {
            palette.surfaceTints.mapNotNull { it.hex }.take(3)
                .takeIf { it.isNotEmpty() }
                ?.let { add("Surfaces: ${it.joinToString(", ")}") }
            palette.textColors.mapNotNull { it.hex }.take(3)
                .takeIf { it.isNotEmpty() }
                ?.let { add("Text: ${it.joinToString(", ")}") }
            palette.accents.mapNotNull { it.hex }.take(3)
                .takeIf { it.isNotEmpty() }
                ?.let { add("Accents: ${it.joinToString(", ")}") }
        }.joinToString(" | ").ifBlank { null }
    }

    /**
     * Loads the bitmap used for the Studio preview backdrop (up to 1080 px).
     * Supports active Aether wallpapers, standard WallpaperManager access, HyperOS static
     * wallpaper files, and optional Shizuku copy fallback. Returns null for true live/video
     * wallpaper services so the settled FLAG_SHOW_WALLPAPER fallback can show them live.
     */
    suspend fun loadBackdropBitmap(
        context: Context,
        activeWallpaperPath: String?,
        activeWallpaperIsVideo: Boolean,
        onFetchSystemWallpaperFile: (suspend () -> File?)? = null
    ): Bitmap? {
        if (!activeWallpaperPath.isNullOrBlank()) {
            val file = File(activeWallpaperPath)
            if (file.exists()) {
                return if (activeWallpaperIsVideo) {
                    decodeVideoFrame(file)
                } else {
                    decodePhoto(file)
                }
            }
        }
        return loadSystemWallpaperBitmap(
            context = context,
            maxDim = 1080,
            onFetchSystemWallpaperFile = onFetchSystemWallpaperFile,
            purpose = "backdrop"
        )
    }

    /**
     * Multi-layer pixel sampling for Auto Match:
     * 1) Active Aether wallpaper (photo or video frame)
     * 2) WallpaperManager.drawable / peekDrawable / getWallpaperFile (even if wrapped in ImageWallpaper)
     * 3) Xiaomi/HyperOS static home_wallpaper file (direct read)
     * 4) Optional Shizuku copy fallback for firmware builds that block direct app read
     */
    suspend fun loadPaletteBitmap(
        context: Context,
        activeWallpaperPath: String?,
        activeWallpaperIsVideo: Boolean,
        onFetchSystemWallpaperFile: (suspend () -> File?)? = null
    ): Bitmap? {
        if (!activeWallpaperPath.isNullOrBlank()) {
            val file = File(activeWallpaperPath)
            if (file.exists()) {
                val decoded = if (activeWallpaperIsVideo) decodeVideoFrame(file) else decodePhoto(file, maxDim = 512)
                if (decoded != null) {
                    Log.d(TAG, "Loaded active wallpaper bitmap (${if (activeWallpaperIsVideo) "video" else "photo"}): ${file.name} ${decoded.width}x${decoded.height}")
                    return decoded
                }
                Log.w(TAG, "Active wallpaper decode returned null: ${file.absolutePath}")
            } else {
                Log.w(TAG, "Active wallpaper path does not exist: ${file.absolutePath}")
            }
        }
        return loadSystemWallpaperBitmap(
            context = context,
            maxDim = 512,
            onFetchSystemWallpaperFile = onFetchSystemWallpaperFile,
            purpose = "palette"
        )
    }

    private suspend fun loadSystemWallpaperBitmap(
        context: Context,
        maxDim: Int,
        onFetchSystemWallpaperFile: (suspend () -> File?)?,
        purpose: String
    ): Bitmap? {
        val wm = runCatching { WallpaperManager.getInstance(context.applicationContext) }
            .onFailure { Log.w(TAG, "WallpaperManager unavailable: ${it.message}") }
            .getOrNull()
            ?: return null

        val info = runCatching { wm.wallpaperInfo }.getOrNull()
        val staticCandidate = isHyperOsStaticCandidate(wm)
        Log.d(
            TAG,
            "Resolving system wallpaper ($purpose, maxDim=$maxDim): component=${info?.component?.flattenToShortString() ?: "null"} " +
                "staticImage=${isStaticImageWallpaper(wm)} hyperOsStaticCandidate=$staticCandidate"
        )

        loadSystemWallpaperDrawableBitmap(wm, maxDim = maxDim)?.let {
            Log.d(TAG, "Loaded $purpose bitmap via WallpaperManager.drawable (${it.width}x${it.height})")
            return it
        }
        loadSystemWallpaperFileBitmap(wm, maxDim = maxDim)?.let {
            Log.d(TAG, "Loaded $purpose bitmap via WallpaperManager.getWallpaperFile (${it.width}x${it.height})")
            return it
        }

        // Do not read static home_wallpaper files when a real live/video wallpaper is running.
        if (!staticCandidate) {
            Log.d(TAG, "Skipping static wallpaper file fallback ($purpose) for live/dynamic wallpaper component")
            return null
        }

        for (candidate in XIAOMI_HOME_WALLPAPER_CANDIDATES) {
            val file = File(candidate)
            if (file.exists() && file.canRead()) {
                val decoded = decodePhoto(file, maxDim = maxDim)
                if (decoded != null) {
                    Log.d(TAG, "Loaded $purpose bitmap via direct read: $candidate (${decoded.width}x${decoded.height})")
                    return decoded
                }
                Log.w(TAG, "Direct read candidate existed and was readable, but decode returned null: $candidate")
            }
        }
        Log.d(TAG, "No directly readable static wallpaper candidate found ($purpose); invoking Shizuku fallback")

        val fetchedFile = runCatching { onFetchSystemWallpaperFile?.invoke() }
            .onFailure { Log.w(TAG, "Shizuku wallpaper fetch threw ($purpose): ${it.message}") }
            .getOrNull()
        if (fetchedFile != null) {
            return try {
                if (fetchedFile.exists()) {
                    val decoded = decodePhoto(fetchedFile, maxDim = maxDim)
                    if (decoded != null) {
                        Log.d(TAG, "Loaded $purpose bitmap via Shizuku copy (${decoded.width}x${decoded.height}, bytes=${fetchedFile.length()})")
                    } else {
                        Log.w(TAG, "Shizuku copied wallpaper file failed to decode ($purpose, bytes=${fetchedFile.length()}): ${fetchedFile.absolutePath}")
                    }
                    decoded
                } else {
                    Log.w(TAG, "Shizuku wallpaper fetch returned non-existent file ($purpose): ${fetchedFile.absolutePath}")
                    null
                }
            } finally {
                runCatching { fetchedFile.delete() }
            }
        }

        Log.w(TAG, "All static wallpaper bitmap loaders returned null ($purpose)")
        return null
    }

    private fun loadSystemWallpaperDrawableBitmap(wm: WallpaperManager, maxDim: Int): Bitmap? {
        val drawable = runCatching { wm.drawable }
            .onFailure { Log.w(TAG, "wm.drawable failed: ${it.javaClass.simpleName}: ${it.message}") }
            .getOrNull()
            ?: runCatching { wm.peekDrawable() }
                .onFailure { Log.w(TAG, "wm.peekDrawable failed: ${it.javaClass.simpleName}: ${it.message}") }
                .getOrNull()
            ?: return null
        return runCatching {
            if (drawable is BitmapDrawable) {
                val src = drawable.bitmap ?: return@runCatching null
                if (src.isRecycled) return@runCatching null
                val w = src.width.coerceAtLeast(1)
                val h = src.height.coerceAtLeast(1)
                val scale = if (max(w, h) > maxDim) maxDim.toFloat() / max(w, h).toFloat() else 1f
                val outW = (w * scale).roundToInt().coerceAtLeast(1)
                val outH = (h * scale).roundToInt().coerceAtLeast(1)
                if (outW == w && outH == h) {
                    src.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    Bitmap.createScaledBitmap(src, outW, outH, true)
                }
            } else {
                val rawW = drawable.intrinsicWidth.takeIf { it > 0 } ?: 720
                val rawH = drawable.intrinsicHeight.takeIf { it > 0 } ?: 1280
                val scale = if (max(rawW, rawH) > maxDim) maxDim.toFloat() / max(rawW, rawH).toFloat() else 1f
                val outW = (rawW * scale).roundToInt().coerceAtLeast(1)
                val outH = (rawH * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { created ->
                    val canvas = Canvas(created)
                    drawable.setBounds(0, 0, outW, outH)
                    drawable.draw(canvas)
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed converting wallpaper drawable to bitmap: ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
    }

    private fun loadSystemWallpaperFileBitmap(wm: WallpaperManager, maxDim: Int): Bitmap? {
        return runCatching {
            val pfd = wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM) ?: return@runCatching null
            pfd.use {
                val fd = it.fileDescriptor ?: return@use null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFileDescriptor(fd, null, bounds)
                val largest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sample = 1
                while (largest / sample > maxDim) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFileDescriptor(fd, null, opts)
            }
        }.onFailure {
            Log.w(TAG, "wm.getWallpaperFile failed: ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
    }

    fun decodePhoto(file: File, maxDim: Int = 1280): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val largest = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (largest / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun decodeVideoFrame(file: File, maxDim: Int = 1280): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.getScaledFrameAtTime(
                500_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxDim,
                maxDim
            ) ?: retriever.getScaledFrameAtTime(
                0L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxDim,
                maxDim
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun toHexRgb(argb: Int): String {
        val rgb = argb and 0x00FFFFFF
        return String.format(Locale.US, "#%06X", rgb)
    }
}
