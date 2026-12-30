package dev.aether.feature.wallpapers.render

import android.graphics.ColorMatrixColorFilter
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class GlColorUniforms(
    val matrix3x3ColMajor: FloatArray,
    val offsetRgb: FloatArray
)

object WallpaperColorMath {

    private const val LUMA_R = 0.213f
    private const val LUMA_G = 0.715f
    private const val LUMA_B = 0.072f

    /**
     * Computes a 4x5 row-major Android/Compose ColorMatrix float array (20 floats)
     * in order: Hue Shift -> Saturation -> Contrast -> Brightness.
     *
     * Negative brightness dims multiplicatively so AMOLED blacks (#000000) remain true black.
     */
    fun buildColorMatrixValues(adjustments: WallpaperAdjustments): FloatArray {
        val adj = adjustments.coerced()
        var m = identity4x5()

        if (abs(adj.hueShift) >= 0.5f) {
            m = multiply4x5(hueMatrix(adj.hueShift), m)
        }
        if (abs(adj.saturation) >= 0.005f) {
            m = multiply4x5(saturationMatrix(adj.saturation), m)
        }
        if (abs(adj.contrast) >= 0.005f) {
            m = multiply4x5(contrastMatrix(adj.contrast), m)
        }
        if (abs(adj.brightness) >= 0.005f) {
            m = multiply4x5(brightnessMatrix(adj.brightness), m)
        }
        return m
    }

    fun toGlUniforms(adjustments: WallpaperAdjustments): GlColorUniforms {
        val m = buildColorMatrixValues(adjustments)
        // GLSL mat3 is column-major (transpose = false in OpenGL ES 2.0)
        val colMajor = floatArrayOf(
            m[0], m[5], m[10],
            m[1], m[6], m[11],
            m[2], m[7], m[12]
        )
        val offset = floatArrayOf(
            m[4] / 255f,
            m[9] / 255f,
            m[14] / 255f
        )
        return GlColorUniforms(colMajor, offset)
    }

    fun toAndroidColorFilter(adjustments: WallpaperAdjustments): ColorMatrixColorFilter? {
        val clean = adjustments.coerced()
        if (clean.isDefault) return null
        return ColorMatrixColorFilter(buildColorMatrixValues(clean))
    }

    fun toComposeColorFilter(adjustments: WallpaperAdjustments): ColorFilter? {
        val clean = adjustments.coerced()
        if (clean.isDefault) return null
        return ColorFilter.colorMatrix(ColorMatrix(buildColorMatrixValues(clean)))
    }

    private fun identity4x5(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )

    private fun hueMatrix(degrees: Float): FloatArray {
        val rad = Math.toRadians(degrees.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return floatArrayOf(
            LUMA_R + c * (1f - LUMA_R) - s * LUMA_R,
            LUMA_G - c * LUMA_G - s * LUMA_G,
            LUMA_B - c * LUMA_B + s * (1f - LUMA_B),
            0f, 0f,

            LUMA_R - c * LUMA_R + 0.143f * s,
            LUMA_G + c * (1f - LUMA_G) + 0.140f * s,
            LUMA_B - c * LUMA_B - 0.283f * s,
            0f, 0f,

            LUMA_R - c * LUMA_R - s * (1f - LUMA_R),
            LUMA_G - c * LUMA_G + s * LUMA_G,
            LUMA_B + c * (1f - LUMA_B) + s * LUMA_B,
            0f, 0f,

            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun saturationMatrix(saturationNorm: Float): FloatArray {
        val sat = (1f + saturationNorm).coerceIn(0f, 2f)
        val inv = 1f - sat
        val r = LUMA_R * inv
        val g = LUMA_G * inv
        val b = LUMA_B * inv
        return floatArrayOf(
            r + sat, g, b, 0f, 0f,
            r, g + sat, b, 0f, 0f,
            r, g, b + sat, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun contrastMatrix(contrastNorm: Float): FloatArray {
        val factor = if (contrastNorm >= 0f) {
            1f + contrastNorm
        } else {
            1f + contrastNorm * 0.75f
        }
        val translate = 127.5f * (1f - factor)
        return floatArrayOf(
            factor, 0f, 0f, 0f, translate,
            0f, factor, 0f, 0f, translate,
            0f, 0f, factor, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun brightnessMatrix(brightnessNorm: Float): FloatArray {
        val scale: Float
        val offset: Float
        if (brightnessNorm < 0f) {
            scale = 1f + brightnessNorm * 0.85f
            offset = 0f
        } else {
            scale = 1f + brightnessNorm * 0.75f
            offset = brightnessNorm * 0.12f * 255f
        }
        return floatArrayOf(
            scale, 0f, 0f, 0f, offset,
            0f, scale, 0f, 0f, offset,
            0f, 0f, scale, 0f, offset,
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun multiply4x5(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            val r5 = row * 5
            for (col in 0 until 4) {
                var sum = 0f
                for (k in 0 until 4) {
                    sum += a[r5 + k] * b[k * 5 + col]
                }
                out[r5 + col] = sum
            }
            var t = a[r5 + 4]
            for (k in 0 until 4) {
                t += a[r5 + k] * b[k * 5 + 4]
            }
            out[r5 + 4] = t
        }
        return out
    }
}
