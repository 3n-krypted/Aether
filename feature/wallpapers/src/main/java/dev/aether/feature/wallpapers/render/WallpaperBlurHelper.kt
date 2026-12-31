package dev.aether.feature.wallpapers.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Software downsampled 3-pass box/Gaussian blur helper used by [AetherWallpaperService]
 * static photo Canvas rendering (where GPU RenderEffect is unavailable) and API 29-30 fallbacks.
 */
object WallpaperBlurHelper {

    private const val MAX_BLUR_DIM_PX = 720
    private const val SCALE_FACTOR = 4f

    fun blurRadiusPx(blur: Float): Float =
        blur.coerceIn(0f, 1f) * WallpaperAdjustments.MAX_BLUR_RADIUS_PX

    fun computeDownsampledRadius(blur: Float, scaleRatio: Float = 1f / SCALE_FACTOR): Int {
        val raw = blurRadiusPx(blur) * scaleRatio
        return raw.roundToInt().coerceIn(0, 28)
    }

    /** Returns a newly allocated blurred copy scaled down for fast Canvas drawing, or null on invalid input. */
    fun createBlurredBitmap(source: Bitmap, blur: Float): Bitmap? {
        if (source.isRecycled || blur < 0.005f) return null
        val srcW = source.width
        val srcH = source.height
        if (srcW <= 1 || srcH <= 1) return null

        val targetScale = minOf(
            1f / SCALE_FACTOR,
            MAX_BLUR_DIM_PX.toFloat() / max(srcW, srcH).toFloat()
        ).coerceIn(0.05f, 1f)
        val w = max(2, (srcW * targetScale).roundToInt())
        val h = max(2, (srcH * targetScale).roundToInt())
        val radius = computeDownsampledRadius(blur, targetScale)
        if (radius <= 0) return null

        val scaled = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(scaled)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(source, Rect(0, 0, srcW, srcH), Rect(0, 0, w, h), paint)

        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        boxBlur3Pass(pixels, w, h, radius)
        scaled.setPixels(pixels, 0, w, 0, 0, w, h)
        return scaled
    }

    /** Three separable box blur passes approximate a smooth Gaussian blur with edge clamping. */
    private fun boxBlur3Pass(pixels: IntArray, width: Int, height: Int, radius: Int) {
        val r = radius.coerceIn(1, 28)
        val temp = IntArray(pixels.size)
        repeat(3) {
            boxPass(pixels, temp, height, width, width, 1, r)
            boxPass(temp, pixels, width, height, 1, width, r)
        }
    }

    private fun boxPass(
        src: IntArray,
        dst: IntArray,
        lines: Int,
        length: Int,
        lineStride: Int,
        step: Int,
        radius: Int
    ) {
        val window = radius * 2 + 1
        val half = window / 2
        for (line in 0 until lines) {
            val base = line * lineStride
            var red = 0
            var green = 0
            var blue = 0
            for (i in -radius..radius) {
                val p = src[base + i.coerceIn(0, length - 1) * step]
                red += (p shr 16) and 0xFF
                green += (p shr 8) and 0xFF
                blue += p and 0xFF
            }
            for (i in 0 until length) {
                dst[base + i * step] = (0xFF shl 24) or
                    (((red + half) / window) shl 16) or
                    (((green + half) / window) shl 8) or
                    ((blue + half) / window)
                val add = src[base + (i + radius + 1).coerceAtMost(length - 1) * step]
                val drop = src[base + (i - radius).coerceAtLeast(0) * step]
                red += ((add shr 16) and 0xFF) - ((drop shr 16) and 0xFF)
                green += ((add shr 8) and 0xFF) - ((drop shr 8) and 0xFF)
                blue += (add and 0xFF) - (drop and 0xFF)
            }
        }
    }
}
