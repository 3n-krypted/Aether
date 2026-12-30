package dev.aether.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AetherFileScannerTest {

    @Test
    fun parseStatOutputParsesValidRowsAndSkipsHiddenPaths() {
        val stdout = """
            1700000000	2048	/storage/emulated/0/Download/sample.aether
            1700000010	512	/storage/emulated/0/Download/.hidden/secret.aether
            1700000020	1024	/storage/emulated/0/Download/ignore.txt
            not_enough_columns
        """.trimIndent()

        val items = AetherFileScanner.parseStatOutput(stdout, setOf("aether"))
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("sample.aether", item.name)
        assertEquals("Download", item.parentLabel)
        assertEquals(2048L, item.sizeBytes)
        assertEquals(1700000000L * 1000L, item.lastModifiedMs)
        assertEquals("aether", item.extension)
    }

    @Test
    fun sanitizeStagedFileNameRemovesUnsafeCharsLeadingDotsAndCapsLength() {
        assertEquals("my_theme_1.mtz", AetherFileScanner.sanitizeStagedFileName("my:theme/1.mtz", "mtz"))
        assertEquals("hidden.mtz", AetherFileScanner.sanitizeStagedFileName("..hidden.mtz", ".mtz"))
        assertEquals("import.aether", AetherFileScanner.sanitizeStagedFileName("...", "aether"))
        val veryLong = "a".repeat(200) + ".aether"
        val sanitized = AetherFileScanner.sanitizeStagedFileName(veryLong, "aether")
        assertTrue(sanitized.length <= 120)
        assertTrue(sanitized.endsWith(".aether"))
    }

    @Test
    fun shouldSkipPathAndParentLabelHandleRootAndNestedPaths() {
        assertTrue(AetherFileScanner.shouldSkipPath("/storage/emulated/0/.Trash/a.mtz"))
        assertFalse(AetherFileScanner.shouldSkipPath("/storage/emulated/0/Download/a.mtz"))
        assertEquals("Internal Storage", AetherFileScanner.toParentLabel("/storage/emulated/0/foo.mtz"))
        assertEquals("Download/Aether", AetherFileScanner.toParentLabel("/storage/emulated/0/Download/Aether/foo.mtz"))
    }
}
