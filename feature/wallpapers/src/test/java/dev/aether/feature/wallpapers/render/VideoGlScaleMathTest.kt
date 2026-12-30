package dev.aether.feature.wallpapers.render

import dev.aether.feature.wallpapers.model.ScaleMode
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoGlScaleMathTest {

    @Test
    fun zeroOrNegativeDimensionsFallbackToUnitScale() {
        assertEquals(1f to 1f, VideoGlSurfaceRenderer.computeScaleFactors(0, 100, 1080, 1920, ScaleMode.CROP))
        assertEquals(1f to 1f, VideoGlSurfaceRenderer.computeScaleFactors(1080, 2400, 0, 1920, ScaleMode.FIT))
        assertEquals(1f to 1f, VideoGlSurfaceRenderer.computeScaleFactors(-1, 100, 1080, -1, ScaleMode.CROP))
    }

    @Test
    fun landscapeVideoInPortraitViewportScalesCorrectlyForCropAndFit() {
        val (cropX, cropY) = VideoGlSurfaceRenderer.computeScaleFactors(
            viewW = 900,
            viewH = 1800,
            vidW = 1920,
            vidH = 1080,
            mode = ScaleMode.CROP
        )
        assertEquals((1920f / 1080f) / 0.5f, cropX, 1e-4f)
        assertEquals(1f, cropY, 1e-6f)

        val (fitX, fitY) = VideoGlSurfaceRenderer.computeScaleFactors(
            viewW = 900,
            viewH = 1800,
            vidW = 1920,
            vidH = 1080,
            mode = ScaleMode.FIT
        )
        assertEquals(1f, fitX, 1e-6f)
        assertEquals(0.5f / (1920f / 1080f), fitY, 1e-4f)
    }

    @Test
    fun tallPortraitVideoInStandardPortraitViewportScalesCorrectlyForCropAndFit() {
        val (cropX, cropY) = VideoGlSurfaceRenderer.computeScaleFactors(
            viewW = 1080,
            viewH = 1920,
            vidW = 1080,
            vidH = 2400,
            mode = ScaleMode.CROP
        )
        assertEquals(1f, cropX, 1e-6f)
        assertEquals((1080f / 1920f) / (1080f / 2400f), cropY, 1e-4f)

        val (fitX, fitY) = VideoGlSurfaceRenderer.computeScaleFactors(
            viewW = 1080,
            viewH = 1920,
            vidW = 1080,
            vidH = 2400,
            mode = ScaleMode.FIT
        )
        assertEquals((1080f / 2400f) / (1080f / 1920f), fitX, 1e-4f)
        assertEquals(1f, fitY, 1e-6f)
    }
}
