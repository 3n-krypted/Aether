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

internal data class WallpaperColorPalette(
    val surfaceTints: List<ColorSwatch> = emptyList(),
    val accents: List<ColorSwatch> = emptyList(),
    val textColors: List<ColorSwatch> = emptyList(),
    val borderColors: List<ColorSwatch> = emptyList()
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

    fun extract(
        context: Context,
        wallpaperBitmap: Bitmap?,
        colorMatrixValues: FloatArray?
    ): WallpaperColorPalette {
        val seedColors = mutableListOf<Int>()
        var vibrantSeed: Int? = null

        if (wallpaperBitmap != null && !wallpaperBitmap.isRecycled) {
            val sample = extractSeedsFromBitmap(wallpaperBitmap, colorMatrixValues)
            seedColors.addAll(sample.seeds)
            vibrantSeed = sample.vibrant
        }

        if (seedColors.isEmpty()) {
            seedColors.addAll(extractSeedsFromSystemWallpaperColors(context))
        }

        if (seedColors.isEmpty()) return WallpaperColorPalette()

        val isMonochrome = isMonochromePalette(seedColors)
        val surfaceTints = buildRoleSwatches(seedColors, "WP Tint") { deriveSurfaceTint(it, isMonochrome) }
        // When the dominant color is neutral, lead with the real vibrant color of the image
        val vibrant = vibrantSeed
        val accentSeeds = if (vibrant != null && !isVibrant(seedColors.first())) {
            listOf(vibrant) + seedColors.filter { it != vibrant }
        } else {
            seedColors
        }
        val accents = buildRoleSwatches(accentSeeds, "WP Accent") { deriveAccent(it, isMonochrome) }
        val textColors = buildRoleSwatches(seedColors, "WP Ink") { deriveReadableInk(it, isMonochrome) }
        val borderColors = buildRoleSwatches(seedColors, "WP Border") { deriveBorderColor(it, isMonochrome) }

        return WallpaperColorPalette(
            surfaceTints = surfaceTints,
            accents = accents,
            textColors = textColors,
            borderColors = borderColors
        )
    }

    /** Share of pixels that carry real color, ignoring gray and near-black compression noise. */
    fun colorfulRatio(source: Bitmap, colorMatrixValues: FloatArray?): Float =
        extractSeedsFromBitmap(source, colorMatrixValues).colorfulRatio

    private fun isNeutralSeed(rgb: Int): Boolean {
        val r = AndroidColor.red(rgb)
        val g = AndroidColor.green(rgb)
        val b = AndroidColor.blue(rgb)
        val high = maxOf(r, g, b)
        // 40/255 is roughly HSV value 0.16
        return high - minOf(r, g, b) <= 18 || high <= 40
    }

    private fun isVibrant(rgb: Int): Boolean {
        if (isNeutralSeed(rgb)) return false
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(rgb, hsv)
        return hsv[1] >= 0.24f && hsv[2] >= 0.25f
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
            var colorful = 0
            for (px in pixels) {
                val a = AndroidColor.alpha(px)
                if (a < 180) continue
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

            val total = pixels.size.coerceAtLeast(1).toFloat()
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

            // 2) Pick a distinct vibrant accent only if it represents a meaningful part of the image
            val vibrant = candidates.firstOrNull { c ->
                c.count / total >= 0.025f &&
                    isVibrant(c.rgb) &&
                    picked.all { colorDistance(it, c.rgb) >= 48f }
            }?.rgb
            vibrant?.let { picked.add(it) }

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
            SeedSample(picked, vibrant, colorful / total)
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

    private fun isMonochromePalette(seeds: List<Int>): Boolean {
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
            if (spread <= 18) continue
            if (hsv[2] >= 0.16f && hsv[1] > maxMeaningfulSat) {
                maxMeaningfulSat = hsv[1]
            }
        }
        return maxMeaningfulSat < 0.22f
    }

    private fun deriveSurfaceTint(seedRgb: Int, isMonochrome: Boolean): Int {
        val neutral = isMonochrome || isNeutralSeed(seedRgb)
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(seedRgb, hsv)
        val sat = if (neutral || hsv[1] < 0.14f) 0f else hsv[1].coerceAtMost(0.32f)
        val value = (0.09f + hsv[2] * 0.08f).coerceIn(0.09f, 0.18f)
        return AndroidColor.HSVToColor(floatArrayOf(hsv[0], sat, value))
    }

    private fun deriveAccent(seedRgb: Int, isMonochrome: Boolean): Int {
        val neutral = isMonochrome || isNeutralSeed(seedRgb)
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(seedRgb, hsv)
        return if (neutral || hsv[1] < 0.18f) {
            // Monochrome wallpaper: craft crisp neutral stone/ivory highlight (zero fake blue tint)
            val value = (0.76f + hsv[2] * 0.18f).coerceIn(0.74f, 0.94f)
            AndroidColor.HSVToColor(floatArrayOf(0f, 0f, value))
        } else {
            val sat = (hsv[1] * 1.10f).coerceIn(0.32f, 0.80f)
            val value = (hsv[2] * 1.12f).coerceIn(0.72f, 0.94f)
            AndroidColor.HSVToColor(floatArrayOf(hsv[0], sat, value))
        }
    }

    private fun deriveReadableInk(seedRgb: Int, isMonochrome: Boolean): Int {
        val neutral = isMonochrome || isNeutralSeed(seedRgb)
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(seedRgb, hsv)
        val sat = if (neutral || hsv[1] < 0.14f) 0f else (hsv[1] * 0.22f).coerceIn(0f, 0.12f)
        val value = (0.89f + hsv[2] * 0.08f).coerceIn(0.88f, 0.97f)
        return AndroidColor.HSVToColor(floatArrayOf(hsv[0], sat, value))
    }

    private fun deriveBorderColor(seedRgb: Int, isMonochrome: Boolean): Int {
        val neutral = isMonochrome || isNeutralSeed(seedRgb)
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(seedRgb, hsv)
        val sat = if (neutral || hsv[1] < 0.14f) 0f else (hsv[1] * 0.36f).coerceIn(0f, 0.24f)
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

    fun loadBackdropBitmap(
        context: Context,
        activeWallpaperPath: String?,
        activeWallpaperIsVideo: Boolean
    ): Bitmap? {
        if (!activeWallpaperPath.isNullOrBlank()) {
            val file = File(activeWallpaperPath)
            if (file.exists()) {
                return if (activeWallpaperIsVideo) {
                    loadVideoFrame(file)
                } else {
                    loadPhoto(file)
                }
            }
        }
        return loadSystemWallpaper(context)
    }

    private fun loadSystemWallpaper(context: Context): Bitmap? {
        return runCatching {
            val wm = WallpaperManager.getInstance(context.applicationContext)
            if (wm.wallpaperInfo != null) return@runCatching null
            val drawable = wm.drawable ?: return@runCatching null
            val maxDim = 1080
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
        }.getOrNull()
    }

    private fun loadPhoto(file: File): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxDim = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxDim / sample > 1280) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun loadVideoFrame(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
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
