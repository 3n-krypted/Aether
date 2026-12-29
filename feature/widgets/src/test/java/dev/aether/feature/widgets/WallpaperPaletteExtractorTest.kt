package dev.aether.feature.widgets

import dev.aether.feature.widgets.ui.WallpaperPaletteExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperPaletteExtractorTest {

    @Test
    fun isNeutralSeed_filtersTrueNeutralsAndCompressionNoise() {
        assertTrue(WallpaperPaletteExtractor.isNeutralSeed(0xFF000000.toInt()))
        assertTrue(WallpaperPaletteExtractor.isNeutralSeed(0xFF808080.toInt()))
        assertTrue(WallpaperPaletteExtractor.isNeutralSeed(0xFF101218.toInt()))
        assertTrue(WallpaperPaletteExtractor.isNeutralSeed(0xFF807C72.toInt()))
    }

    @Test
    fun isNeutralSeed_preservesDarkMoodyAndPastelHues() {
        // Dark emerald (#0A241A): spread=26, high=36
        assertFalse(WallpaperPaletteExtractor.isNeutralSeed(0xFF0A241A.toInt()))
        // Dark burgundy (#260D12): spread=25, high=38
        assertFalse(WallpaperPaletteExtractor.isNeutralSeed(0xFF260D12.toInt()))
        // Pastel blue (#B5C7DC): spread=39, sat~0.177
        assertFalse(WallpaperPaletteExtractor.isNeutralSeed(0xFFB5C7DC.toInt()))
    }

    @Test
    fun isMonochromePalette_detectsNeutralAndEmptySeeds() {
        assertTrue(WallpaperPaletteExtractor.isMonochromePalette(emptyList()))
        assertTrue(
            WallpaperPaletteExtractor.isMonochromePalette(
                listOf(
                    0xFF161616.toInt(),
                    0xFF555555.toInt(),
                    0xFF9A9893.toInt(),
                    0xFFE1E0DC.toInt()
                )
            )
        )
        assertTrue(
            WallpaperPaletteExtractor.isMonochromePalette(
                listOf(0xFF807C72.toInt(), 0xFF101218.toInt())
            )
        )
    }

    @Test
    fun isMonochromePalette_preservesPastelAndDarkMoodyPalettes() {
        // Pastel blue (#B5C7DC) has sat ~0.177 >= 0.16 and value ~0.863 >= 0.12
        assertFalse(
            WallpaperPaletteExtractor.isMonochromePalette(
                listOf(0xFF1E2228.toInt(), 0xFFB5C7DC.toInt())
            )
        )
        // Dark emerald (#0A241A) has sat ~0.722 >= 0.16 and value ~0.141 >= 0.12
        assertFalse(
            WallpaperPaletteExtractor.isMonochromePalette(
                listOf(0xFF121212.toInt(), 0xFF0A241A.toInt())
            )
        )
        // Dark burgundy (#260D12) has sat ~0.658 >= 0.16 and value ~0.149 >= 0.12
        assertFalse(
            WallpaperPaletteExtractor.isMonochromePalette(
                listOf(0xFF121212.toInt(), 0xFF260D12.toInt())
            )
        )
    }

    @Test
    fun minAccentColorfulRatio_isTwoPercent() {
        assertEquals(0.02f, WallpaperPaletteExtractor.MIN_ACCENT_COLORFUL_RATIO, 0.0001f)
    }
}
