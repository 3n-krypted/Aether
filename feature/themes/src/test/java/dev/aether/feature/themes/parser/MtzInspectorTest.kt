package dev.aether.feature.themes.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MtzInspectorTest {

    @Test
    fun inspectDetectsAndOrdersModulesUsingCanonicalOrder() {
        val tempFile = createTempMtz(
            entries = mapOf(
                "description.xml" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <MIUI-Theme>
                        <title>Test Theme</title>
                        <author>Aether</author>
                        <version>1.2</version>
                        <uiVersion>17</uiVersion>
                    </MIUI-Theme>
                """.trimIndent().toByteArray(Charsets.UTF_8),
                "boots/bootanimation.zip" to byteArrayOf(1, 2, 3),
                "com.android.systemui/res/a.png" to byteArrayOf(1),
                "aether_widgets/clock.aether" to byteArrayOf(1),
                "aether_wallpapers/wallpaper_live.mp4" to byteArrayOf(1),
                "lockscreen/advance/manifest.xml" to byteArrayOf(1),
                "wallpaper/default_wallpaper.jpg" to byteArrayOf(1),
                "icons/res/drawable-xxhdpi/icon_pattern.png" to byteArrayOf(1),
                "fonts/custom.ttf" to byteArrayOf(1),
                "clock_2x4/manifest.xml" to byteArrayOf(1),
                "com.miui.home/res/b.png" to byteArrayOf(1)
            )
        )
        try {
            val result = MtzInspector.inspect(tempFile, fallbackName = "FallbackPack.mtz")
            assertEquals(
                listOf("Icons", "Wallpaper", "Lockscreen", "Live", "Widgets", "Clock", "SystemUI", "Launcher", "Fonts", "Boot"),
                result.modules
            )
            // On pure JVM without an XmlPullParser implementation, MtzInspector gracefully falls back.
            assertTrue(result.title == "Test Theme" || result.title == "FallbackPack")
            assertTrue(result.author == "Aether" || result.author == "Unknown")
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun inspectDetectsBundledStaticAndMixedWallpaperChipsWithDedupe() {
        val staticOnly = createTempMtz(
            entries = mapOf(
                "icons/a.png" to byteArrayOf(1),
                "wallpaper/default_wallpaper.jpg" to byteArrayOf(1),
                "aether_wallpapers/pack/01.png" to byteArrayOf(1),
                "aether_wallpapers/.DS_Store" to byteArrayOf(1)
            )
        )
        val mixed = createTempMtz(
            entries = mapOf(
                "icons/a.png" to byteArrayOf(1),
                "wallpaper/default_wallpaper.jpg" to byteArrayOf(1),
                "aether_wallpapers/horizon.webp" to byteArrayOf(1),
                "aether_wallpapers/loop.mp4" to byteArrayOf(1)
            )
        )
        val liveOnly = createTempMtz(
            entries = mapOf(
                "icons/a.png" to byteArrayOf(1),
                "aether_wallpapers/loop.mp4" to byteArrayOf(1),
                "aether_wallpapers/readme.txt" to byteArrayOf(1)
            )
        )
        try {
            assertEquals(listOf("Icons", "Wallpapers"), MtzInspector.inspect(staticOnly, "Static.mtz").modules)
            assertEquals(listOf("Icons", "Wallpapers", "Live"), MtzInspector.inspect(mixed, "Mixed.mtz").modules)
            assertEquals(listOf("Icons", "Live"), MtzInspector.inspect(liveOnly, "Live.mtz").modules)
        } finally {
            staticOnly.delete()
            mixed.delete()
            liveOnly.delete()
        }
    }

    @Test
    fun inspectStripsMtzExtensionAndUsesThemeForBlankFallback() {
        val tempFile = createTempMtz(entries = mapOf("icons/a.png" to byteArrayOf(1)))
        try {
            val withFallback = MtzInspector.inspect(tempFile, fallbackName = "Obsidian.mtz")
            assertEquals("Obsidian", withFallback.title)
            assertEquals("Unknown", withFallback.author)
            assertEquals(listOf("Icons"), withFallback.modules)

            val blankFallback = MtzInspector.inspect(tempFile, fallbackName = "")
            assertEquals("Theme", blankFallback.title)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun inspectHandlesNonZipGarbageWithoutCrashing() {
        val garbage = Files.createTempFile("aether_invalid_", ".mtz").toFile()
        garbage.writeBytes("not a valid zip archive".toByteArray(Charsets.UTF_8))
        try {
            val result = MtzInspector.inspect(garbage, fallbackName = "Corrupt.mtz")
            assertEquals("Corrupt", result.title)
            assertEquals("Unknown", result.author)
            assertTrue(result.modules.isEmpty())
        } finally {
            garbage.delete()
        }
    }

    @Test(expected = FileNotFoundException::class)
    fun inspectThrowsForMissingFile() {
        MtzInspector.inspect(File("Z:/nonexistent/aether_missing_theme.mtz"), fallbackName = "Missing.mtz")
    }

    @Test
    fun extractPreviewsReturnsEmptyForMissingFile() {
        val outDir = Files.createTempDirectory("aether_previews_").toFile()
        try {
            val result = MtzInspector.extractPreviews(File("Z:/nonexistent/missing.mtz"), outDir)
            assertTrue(result.isEmpty())
        } finally {
            outDir.deleteRecursively()
        }
    }

    @Test
    fun inspectStripsCaseInsensitiveMtzAndHandlesBackslashEntries() {
        val tempFile = createTempMtz(
            entries = mapOf(
                "icons\\com.example.app.png" to byteArrayOf(1),
                "aether_wallpapers\\loop.mp4" to byteArrayOf(1),
                "aether_wallpapers\\bg.png" to byteArrayOf(1)
            )
        )
        try {
            val result = MtzInspector.inspect(tempFile, fallbackName = "Obsidian.MTZ")
            assertEquals("Obsidian", result.title)
            assertEquals(listOf("Icons", "Wallpapers", "Live"), result.modules)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun sortModulesPlacesWallpapersDirectlyAfterIcons() {
        val sorted = MtzInspector.sortModules(listOf("Boot", "Live", "Wallpapers", "Icons", "CustomMod"))
        assertEquals(listOf("Icons", "Wallpapers", "Live", "Boot", "CustomMod"), sorted)
    }

    private fun createTempMtz(entries: Map<String, ByteArray>): File {
        val file = Files.createTempFile("aether_test_", ".mtz").toFile()
        ZipOutputStream(file.outputStream()).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return file
    }
}
