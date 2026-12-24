package dev.aether.feature.widgets.engine

import kotlin.math.roundToInt

/** Software pixel effects. RenderEffect cannot be used because widgets render to a plain Bitmap. */
internal object ImageFx {

    const val MAX_BLUR = 32f

    /** Edits non-premultiplied ARGB pixels in place. */
    fun process(pixels: IntArray, width: Int, height: Int, radius: Int, dim: Float, grayscale: Boolean) {
        if (radius > 0) blur(pixels, width, height, radius)
        if (dim <= 0f && !grayscale) return

        val keep = 1f - dim.coerceIn(0f, 1f)
        for (i in pixels.indices) {
            val p = pixels[i]
            var r = (p shr 16) and 0xFF
            var g = (p shr 8) and 0xFF
            var b = p and 0xFF
            if (grayscale) {
                val l = (r * 299 + g * 587 + b * 114) / 1000
                r = l
                g = l
                b = l
            }
            pixels[i] = (p and (0xFF shl 24)) or
                ((r * keep).roundToInt() shl 16) or
                ((g * keep).roundToInt() shl 8) or
                (b * keep).roundToInt()
        }
    }

    /** Three box passes approximate a Gaussian blur. */
    private fun blur(pixels: IntArray, width: Int, height: Int, radius: Int) {
        premultiply(pixels)
        val temp = IntArray(pixels.size)
        repeat(3) {
            boxPass(pixels, temp, height, width, width, 1, radius)
            boxPass(temp, pixels, width, height, 1, width, radius)
        }
        unpremultiply(pixels)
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
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val p = src[base + i.coerceIn(0, length - 1) * step]
                a += p ushr 24
                r += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
            }
            for (i in 0 until length) {
                dst[base + i * step] = (((a + half) / window) shl 24) or
                    (((r + half) / window) shl 16) or
                    (((g + half) / window) shl 8) or
                    ((b + half) / window)
                val add = src[base + (i + radius + 1).coerceAtMost(length - 1) * step]
                val drop = src[base + (i - radius).coerceAtLeast(0) * step]
                a += (add ushr 24) - (drop ushr 24)
                r += ((add shr 16) and 0xFF) - ((drop shr 16) and 0xFF)
                g += ((add shr 8) and 0xFF) - ((drop shr 8) and 0xFF)
                b += (add and 0xFF) - (drop and 0xFF)
            }
        }
    }

    private fun premultiply(pixels: IntArray) {
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = p ushr 24
            if (a == 255) continue
            val r = ((p shr 16) and 0xFF) * a / 255
            val g = ((p shr 8) and 0xFF) * a / 255
            val b = (p and 0xFF) * a / 255
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    private fun unpremultiply(pixels: IntArray) {
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = p ushr 24
            if (a == 255 || a == 0) continue
            val r = (((p shr 16) and 0xFF) * 255 / a).coerceAtMost(255)
            val g = (((p shr 8) and 0xFF) * 255 / a).coerceAtMost(255)
            val b = ((p and 0xFF) * 255 / a).coerceAtMost(255)
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
}
