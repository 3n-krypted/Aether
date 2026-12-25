package dev.aether.feature.widgets

import dev.aether.feature.widgets.data.GoogleFontFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleFontFetcherTest {
    @Test
    fun buildCssUrlEncodesSpacesAndWeight() {
        assertEquals(
            "https://fonts.googleapis.com/css2?family=Plus+Jakarta+Sans:wght@600",
            GoogleFontFetcher.buildCssUrl("  Plus   Jakarta Sans  ", 600)
        )
        assertEquals(
            "https://fonts.googleapis.com/css2?family=Instrument+Serif",
            GoogleFontFetcher.buildCssUrl("Instrument Serif", null)
        )
    }

    @Test
    fun buildCssUrlClampsWeightRange() {
        assertEquals(
            "https://fonts.googleapis.com/css2?family=Inter:wght@100",
            GoogleFontFetcher.buildCssUrl("Inter", 50)
        )
        assertEquals(
            "https://fonts.googleapis.com/css2?family=Inter:wght@900",
            GoogleFontFetcher.buildCssUrl("Inter", 1200)
        )
    }

    @Test
    fun parseFontUrlFromCssMatchesTtfAndOtfOnly() {
        val ttfUnquoted = """
            @font-face {
              font-family: 'Inter';
              src: url(https://fonts.gstatic.com/s/inter/v18/abc.ttf) format('truetype');
            }
        """.trimIndent()
        assertEquals(
            "https://fonts.gstatic.com/s/inter/v18/abc.ttf",
            GoogleFontFetcher.parseFontUrlFromCss(ttfUnquoted)
        )

        val otfSingle = """src: url('https://fonts.gstatic.com/s/foo/v1/bar.otf') format('opentype');"""
        assertEquals(
            "https://fonts.gstatic.com/s/foo/v1/bar.otf",
            GoogleFontFetcher.parseFontUrlFromCss(otfSingle)
        )

        val ttfDoubleQuery = """src: url("https://fonts.gstatic.com/s/foo/v1/bar.ttf?v=2") format('truetype');"""
        assertEquals(
            "https://fonts.gstatic.com/s/foo/v1/bar.ttf?v=2",
            GoogleFontFetcher.parseFontUrlFromCss(ttfDoubleQuery)
        )

        val woff2Only = """src: url(https://fonts.gstatic.com/s/inter/v18/abc.woff2) format('woff2');"""
        assertNull(GoogleFontFetcher.parseFontUrlFromCss(woff2Only))
    }

    @Test
    fun buildCacheFileNameIsReadableAndSanitized() {
        assertEquals("Instrument Serif.ttf", GoogleFontFetcher.buildCacheFileName("Instrument Serif", 400))
        assertEquals("Space Grotesk Bold.ttf", GoogleFontFetcher.buildCacheFileName("Space  Grotesk", 700))
        assertEquals("MyFont Light.ttf", GoogleFontFetcher.buildCacheFileName("My/Font:*?", 300))
    }

    @Test
    fun magicBytesValidationMatchesFontHeaders() {
        assertTrue(GoogleFontFetcher.hasValidFontMagicBytes(byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x00)))
        assertTrue(GoogleFontFetcher.hasValidFontMagicBytes("OTTOabcd".toByteArray()))
        assertTrue(GoogleFontFetcher.hasValidFontMagicBytes("trueabcd".toByteArray()))
        assertFalse(GoogleFontFetcher.hasValidFontMagicBytes("wOF2abcd".toByteArray()))
        assertFalse(GoogleFontFetcher.hasValidFontMagicBytes(byteArrayOf(0x00, 0x01)))
    }

    @Test
    fun curatedListHasNoDuplicateFamilies() {
        val families = GoogleFontFetcher.CURATED_FONTS.map { it.family.lowercase() }
        assertEquals(families.size, families.toSet().size)
        assertNotNull(GoogleFontFetcher.CURATED_FONTS.firstOrNull { it.family == "Instrument Serif" })
    }

    @Test
    fun previewCssUrlSubsetsAndDeduplicatesCharacters() {
        val sample = GoogleFontFetcher.buildPreviewSampleText("Inter")
        assertTrue(sample.contains("A"))
        assertTrue(sample.contains("a"))
        assertTrue(sample.contains("1"))
        assertTrue(sample.contains("2"))
        assertTrue(sample.contains(":"))
        assertTrue(sample.contains("4"))
        assertTrue(sample.contains("7"))
        assertTrue(sample.contains("I"))
        assertEquals(sample.length, sample.toSet().size)

        val previewUrl = GoogleFontFetcher.buildPreviewCssUrl("Instrument Serif", 400)
        assertTrue(previewUrl.startsWith("https://fonts.googleapis.com/css2?family=Instrument+Serif:wght@400&text="))
    }
}
