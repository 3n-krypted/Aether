package dev.aether.feature.wallpapers.render

import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WallpaperColorMathTest {

    @Test
    fun defaultAdjustmentsProduceIdentityMatrixAndNullFilters() {
        val adj = WallpaperAdjustments()
        assertTrue(adj.isDefault)
        val matrix = WallpaperColorMath.buildColorMatrixValues(adj)
        val expected = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        assertArrayEquals(expected, matrix, 1e-6f)

        val gl = WallpaperColorMath.toGlUniforms(adj)
        assertArrayEquals(
            floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f),
            gl.matrix3x3ColMajor,
            1e-6f
        )
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), gl.offsetRgb, 1e-6f)
        assertNull(WallpaperColorMath.toAndroidColorFilter(adj))
        assertNull(WallpaperColorMath.toComposeColorFilter(adj))
    }

    @Test
    fun negativeBrightnessDimsMultiplicativelyPreservingAmoledBlack() {
        val adj = WallpaperAdjustments(brightness = -0.5f)
        val m = WallpaperColorMath.buildColorMatrixValues(adj)
        val expectedScale = 1f - 0.5f * 0.85f

        assertEquals(expectedScale, m[0], 1e-5f)
        assertEquals(expectedScale, m[6], 1e-5f)
        assertEquals(expectedScale, m[12], 1e-5f)
        assertEquals(0f, m[4], 1e-6f)
        assertEquals(0f, m[9], 1e-6f)
        assertEquals(0f, m[14], 1e-6f)
    }

    @Test
    fun positiveBrightnessAppliesScaleAndNormalizedGlOffset() {
        val adj = WallpaperAdjustments(brightness = 0.5f)
        val m = WallpaperColorMath.buildColorMatrixValues(adj)
        val expectedScale = 1f + 0.5f * 0.75f
        val expectedOffset = 0.5f * 0.12f * 255f

        assertEquals(expectedScale, m[0], 1e-5f)
        assertEquals(expectedOffset, m[4], 1e-4f)
        assertEquals(expectedOffset, m[9], 1e-4f)
        assertEquals(expectedOffset, m[14], 1e-4f)

        val gl = WallpaperColorMath.toGlUniforms(adj)
        assertEquals(0.06f, gl.offsetRgb[0], 1e-5f)
        assertEquals(0.06f, gl.offsetRgb[1], 1e-5f)
        assertEquals(0.06f, gl.offsetRgb[2], 1e-5f)
    }

    @Test
    fun saturationMinusOneProducesGrayscaleLumaRows() {
        val m = WallpaperColorMath.buildColorMatrixValues(WallpaperAdjustments(saturation = -1f))
        assertEquals(0.213f, m[0], 1e-5f)
        assertEquals(0.715f, m[1], 1e-5f)
        assertEquals(0.072f, m[2], 1e-5f)
        assertEquals(0.213f, m[5], 1e-5f)
        assertEquals(0.715f, m[6], 1e-5f)
        assertEquals(0.072f, m[7], 1e-5f)
        assertEquals(0.213f, m[10], 1e-5f)
        assertEquals(0.715f, m[11], 1e-5f)
        assertEquals(0.072f, m[12], 1e-5f)
    }

    @Test
    fun contrastKeepsMidGrayInvariantForPositiveAndNegativeValues() {
        val high = WallpaperColorMath.buildColorMatrixValues(WallpaperAdjustments(contrast = 1f))
        assertEquals(2f, high[0], 1e-5f)
        assertEquals(-127.5f, high[4], 1e-4f)
        assertEquals(127.5f, high[0] * 127.5f + high[4], 1e-3f)

        val low = WallpaperColorMath.buildColorMatrixValues(WallpaperAdjustments(contrast = -1f))
        assertEquals(0.25f, low[0], 1e-5f)
        assertEquals(95.625f, low[4], 1e-4f)
        assertEquals(127.5f, low[0] * 127.5f + low[4], 1e-3f)
    }

    @Test
    fun hueShiftPreservesRowSumsAndIgnoresTinyDeadzone() {
        val tiny = WallpaperColorMath.buildColorMatrixValues(WallpaperAdjustments(hueShift = 0.4f))
        assertEquals(1f, tiny[0], 1e-6f)
        assertEquals(0f, tiny[1], 1e-6f)

        val rotated = WallpaperColorMath.buildColorMatrixValues(WallpaperAdjustments(hueShift = 180f))
        val rSum = rotated[0] + rotated[1] + rotated[2]
        val gSum = rotated[5] + rotated[6] + rotated[7]
        val bSum = rotated[10] + rotated[11] + rotated[12]
        assertTrue(abs(rSum - 1f) < 1e-4f)
        assertTrue(abs(gSum - 1f) < 1e-4f)
        assertTrue(abs(bSum - 1f) < 1e-4f)
    }

    @Test
    fun outOfRangeAdjustmentsAreClampedAndGlMatrixIsColumnMajor() {
        val clamped = WallpaperColorMath.buildColorMatrixValues(
            WallpaperAdjustments(brightness = 9f, contrast = -9f, saturation = 9f, hueShift = 999f)
        )
        val exactMax = WallpaperColorMath.buildColorMatrixValues(
            WallpaperAdjustments(brightness = 1f, contrast = -1f, saturation = 1f, hueShift = 180f)
        )
        assertArrayEquals(exactMax, clamped, 1e-5f)

        val adj = WallpaperAdjustments(hueShift = 60f, saturation = 0.3f)
        val m = WallpaperColorMath.buildColorMatrixValues(adj)
        val gl = WallpaperColorMath.toGlUniforms(adj)
        // Column 0 = [m[0], m[5], m[10]], Column 1 = [m[1], m[6], m[11]], Column 2 = [m[2], m[7], m[12]]
        assertArrayEquals(
            floatArrayOf(m[0], m[5], m[10], m[1], m[6], m[11], m[2], m[7], m[12]),
            gl.matrix3x3ColMajor,
            1e-6f
        )
    }

    @Test
    fun nonFiniteAdjustmentsAreSanitizedToIdentityAndNullFilters() {
        val corrupt = WallpaperAdjustments(
            brightness = Float.NaN,
            contrast = Float.POSITIVE_INFINITY,
            saturation = Float.NEGATIVE_INFINITY,
            hueShift = Float.NaN
        )
        val coerced = corrupt.coerced()
        assertTrue(coerced.isDefault)
        assertEquals(0f, coerced.brightness, 1e-6f)
        assertEquals(0f, coerced.contrast, 1e-6f)
        assertEquals(0f, coerced.saturation, 1e-6f)
        assertEquals(0f, coerced.hueShift, 1e-6f)

        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        assertArrayEquals(identity, WallpaperColorMath.buildColorMatrixValues(corrupt), 1e-6f)
        assertNull(WallpaperColorMath.toAndroidColorFilter(corrupt))
        assertNull(WallpaperColorMath.toComposeColorFilter(corrupt))
    }

    @Test
    fun blurDefaultCoercionAndRadiusMappingMatchThirtyPercentPreset() {
        assertEquals(0.30f, WallpaperAdjustments.DEFAULT_BLUR_AMOUNT, 1e-6f)
        assertEquals(30f, WallpaperBlurHelper.blurRadiusPx(WallpaperAdjustments.DEFAULT_BLUR_AMOUNT), 1e-4f)
        assertTrue(!WallpaperAdjustments(blur = WallpaperAdjustments.DEFAULT_BLUR_AMOUNT).isDefault)
        assertTrue(WallpaperAdjustments(blur = WallpaperAdjustments.DEFAULT_BLUR_AMOUNT).isBlurEnabled)
        assertEquals(0f, WallpaperAdjustments(blur = -0.5f).coerced().blur, 1e-6f)
        assertEquals(1f, WallpaperAdjustments(blur = 2.0f).coerced().blur, 1e-6f)
        assertEquals(0f, WallpaperAdjustments(blur = Float.NaN).coerced().blur, 1e-6f)
        assertTrue(WallpaperAdjustments(blur = Float.NaN).coerced().isDefault)
    }
}
