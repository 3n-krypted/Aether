package dev.aether.feature.themes.studio

import android.graphics.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class MtzStudioEngineTest {

    @Test
    fun squircleConstantsMatchLockedThemeGeometry() {
        assertEquals(0.265f, MtzStudioEngine.ICON_SQUIRCLE_RADIUS_RATIO, 0.0001f)
        assertEquals(0.75f, MtzStudioEngine.ICON_SQUIRCLE_SMOOTHING, 0.0001f)
        assertEquals(0.145f, MtzStudioEngine.FOLDER_SQUIRCLE_RADIUS_RATIO, 0.0001f)
        assertEquals(0.75f, MtzStudioEngine.FOLDER_SQUIRCLE_SMOOTHING, 0.0001f)
    }

    @Test
    fun buildAppleG2SquirclePathUsesContinuousCornersAndStaysInBounds() {
        val size = 512f
        val rRatio = MtzStudioEngine.ICON_SQUIRCLE_RADIUS_RATIO
        val smoothing = MtzStudioEngine.ICON_SQUIRCLE_SMOOTHING

        val path = MtzStudioEngine.buildAppleG2SquirclePath(size, rRatio, smoothing)

        assertTrue("Squircle path must be closed", path.closed)
        assertEquals(1, path.ops.count { it.kind == "moveTo" })
        assertEquals(4, path.ops.count { it.kind == "lineTo" })
        assertEquals(8, path.ops.count { it.kind == "cubicTo" })
        assertEquals(4, path.ops.count { it.kind == "arcTo" })

        val r = size * rRatio
        val phi = ((Math.PI / 4.0) * smoothing).toFloat()
        val phiDeg = Math.toDegrees(phi.toDouble()).toFloat()
        val sweepDeg = 90f - 2f * phiDeg
        val expectedP = (r * (1f + smoothing * 0.8811083f)).coerceAtMost(size * 0.5f)
        val expectedMove = path.ops.first()
        assertEquals(expectedP, expectedMove.args[0], 0.05f)
        assertEquals(0f, expectedMove.args[1], 0.0001f)

        // All 4 circular corner arcs share identical sweep and lie inside [0, size].
        val arcs = path.ops.filter { it.kind == "arcTo" }
        arcs.forEach { arc ->
            assertEquals(sweepDeg, arc.args[5], 0.05f)
            assertTrue(arc.args[0] >= -0.01f && arc.args[1] >= -0.01f)
            assertTrue(arc.args[2] <= size + 0.01f && arc.args[3] <= size + 0.01f)
        }

        // First cubic endpoint matches the corner arc entry point (C0 continuity).
        val dxArc = r * (1f - sin(phi.toDouble()).toFloat())
        val dyArc = r * (1f - cos(phi.toDouble()).toFloat())
        val firstCubic = path.ops.first { it.kind == "cubicTo" }
        assertEquals(size - dxArc, firstCubic.args[4], 0.05f)
        assertEquals(dyArc, firstCubic.args[5], 0.05f)

        // Control point c2 lies at tangent distance r * (1 - tan(phi / 2)).
        val expectedC2 = r * (1f - tan((phi * 0.5f).toDouble()).toFloat())
        assertEquals(size - expectedC2, firstCubic.args[2], 0.05f)
        assertEquals(0f, firstCubic.args[3], 0.0001f)
    }

    @Test
    fun folderSquirclePathMatchesFolderRatioAndZeroSmoothingFallsBackToRoundRect() {
        val folderPath = MtzStudioEngine.buildAppleG2SquirclePath(
            size = 900f,
            radiusRatio = MtzStudioEngine.FOLDER_SQUIRCLE_RADIUS_RATIO,
            smoothing = MtzStudioEngine.FOLDER_SQUIRCLE_SMOOTHING
        )
        assertTrue(folderPath.closed)
        assertEquals(8, folderPath.ops.count { it.kind == "cubicTo" })
        assertEquals(4, folderPath.ops.count { it.kind == "arcTo" })

        val rounded = MtzStudioEngine.buildAppleG2SquirclePath(
            size = 200f,
            radiusRatio = 0.25f,
            smoothing = 0f
        )
        assertEquals(1, rounded.ops.size)
        assertEquals("addRoundRect", rounded.ops.first().kind)
        assertEquals(50f, rounded.ops.first().args[4], 0.001f)
        assertEquals(50f, rounded.ops.first().args[5], 0.001f)
    }

    @Test
    fun normalizeArgbHexValidatesSixAndEightDigitHexAndFallsBackSafely() {
        assertEquals("#FF112233", MtzStudioEngine.normalizeArgbHex("112233"))
        assertEquals("#FFABCDEF", MtzStudioEngine.normalizeArgbHex(" #abcdef "))
        assertEquals("#80F2F4F4", MtzStudioEngine.normalizeArgbHex("#80f2f4f4"))
        assertEquals("#FFF2F4F4", MtzStudioEngine.normalizeArgbHex("not-hex"))
        assertEquals("#FFF2F4F4", MtzStudioEngine.normalizeArgbHex("#12345"))
    }

    @Test
    fun formatBytesAndModuleDisplayNamesCoverCoreCases() {
        assertEquals("New", MtzStudioEngine.formatBytes(0L))
        assertEquals("512 B", MtzStudioEngine.formatBytes(512L))
        assertEquals("2 KB", MtzStudioEngine.formatBytes(2048L))
        assertEquals("1.5 MB", MtzStudioEngine.formatBytes((1.5 * 1024 * 1024).toLong()))

        assertEquals("Icons", MtzStudioEngine.displayNameForModule("icons"))
        assertEquals("Aether Widgets", MtzStudioEngine.displayNameForModule("aether_widgets"))
        assertEquals("Aether Wallpapers", MtzStudioEngine.displayNameForModule("aether_wallpapers"))
        assertEquals("custom_mod", MtzStudioEngine.displayNameForModule("custom_mod"))
    }

    @Test
    fun isSafePathSegmentRejectsTraversalAndAcceptsPackageKeys() {
        assertTrue(MtzStudioEngine.isSafePathSegment("com.miui.home"))
        assertTrue(MtzStudioEngine.isSafePathSegment("fancy_icons"))
        assertTrue(!MtzStudioEngine.isSafePathSegment(""))
        assertTrue(!MtzStudioEngine.isSafePathSegment("."))
        assertTrue(!MtzStudioEngine.isSafePathSegment(".."))
        assertTrue(!MtzStudioEngine.isSafePathSegment("../evil"))
        assertTrue(!MtzStudioEngine.isSafePathSegment("a/b"))
        assertTrue(!MtzStudioEngine.isSafePathSegment("a\\b"))
        assertTrue(!MtzStudioEngine.isSafePathSegment("pkg\u0000name"))
    }

    @Test
    fun bundledWallpaperFileNamesAndMagicValidationMatchContract() {
        assertEquals(
            "wallpaper_live.mp4",
            MtzStudioEngine.resolveReplacedWallpaperFileName("wallpaper_live.jpg", "mp4", setOf("wallpaper_live.jpg"))
        )
        assertEquals(
            "sunset.jpg",
            MtzStudioEngine.resolveReplacedWallpaperFileName("sunset.png", "jpeg", setOf("sunset.png"))
        )
        assertEquals(
            "sunset_2.jpg",
            MtzStudioEngine.resolveReplacedWallpaperFileName(
                "sunset.png",
                "jpg",
                setOf("sunset.png", "sunset.jpg")
            )
        )
        assertEquals(
            "ocean_2.mp4",
            MtzStudioEngine.resolveNewWallpaperFileName("dir/ocean.mp4", "mp4", setOf("ocean.mp4"))
        )
        assertEquals("video/mp4", MtzStudioEngine.mimeTypeForWallpaperFileName("a.mp4"))
        assertEquals("video/webm", MtzStudioEngine.mimeTypeForWallpaperFileName("a.webm"))
        assertEquals("image/jpeg", MtzStudioEngine.mimeTypeForWallpaperFileName("a.jpg"))
        assertEquals("image/webp", MtzStudioEngine.mimeTypeForWallpaperFileName("a.webp"))

        val mp4Hdr = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 0, 0, 0, 0)
        val webmHdr = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
        val pngHdr = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val jpgHdr = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val webpHdr = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            0, 0, 0, 0,
            'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte()
        )
        assertTrue(MtzStudioEngine.isValidBundledWallpaperMagic(mp4Hdr, "mp4"))
        assertTrue(MtzStudioEngine.isValidBundledWallpaperMagic(mp4Hdr, "mov"))
        assertTrue(MtzStudioEngine.isValidBundledWallpaperMagic(webmHdr, "webm"))
        assertTrue(MtzStudioEngine.isValidBundledWallpaperMagic(webmHdr, "mkv"))
        assertTrue(MtzStudioEngine.isValidBundledWallpaperMagic(pngHdr, "png"))
        assertTrue(MtzStudioEngine.isValidBundledWallpaperMagic(jpgHdr, "jpg"))
        assertTrue(MtzStudioEngine.isValidBundledWallpaperMagic(webpHdr, "webp"))
        assertTrue(!MtzStudioEngine.isValidBundledWallpaperMagic(jpgHdr, "mp4"))
        assertTrue(!MtzStudioEngine.isValidBundledWallpaperMagic(pngHdr, "webp"))
        assertTrue(!MtzStudioEngine.isValidBundledWallpaperMagic(byteArrayOf(1, 2, 3), "png"))
    }

    @Test
    fun bundledWallpapersLoadFlattenSyncAndExportRoundTrip() {
        val tempRoot = java.nio.file.Files.createTempDirectory("aether_wp_test").toFile()
        try {
            val mp4Bytes = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 1, 2, 3, 4)
            val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 5, 6, 7, 8)
            val replacementBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 9, 9, 9, 9)

            val srcMtz = java.io.File(tempRoot, "source.mtz")
            java.util.zip.ZipOutputStream(java.io.FileOutputStream(srcMtz)).use { zos ->
                fun put(name: String, data: ByteArray) {
                    zos.putNextEntry(java.util.zip.ZipEntry(name))
                    zos.write(data)
                    zos.closeEntry()
                }
                put("description.xml", "<MIUI-Theme><title>Demo</title></MIUI-Theme>".toByteArray())
                put("aether_wallpapers/nested/hero.mp4", mp4Bytes)
                put("aether_wallpapers/sub/still.png", pngBytes)
                put("aether_wallpapers/._junk.png", pngBytes)
                put("aether_wallpapers/.DS_Store", byteArrayOf(1, 2))
                put("aether_wallpapers/ignore.txt", byteArrayOf(65))
            }

            val loaded = MtzStudioEngine.loadBundledWallpapersFromMtz(srcMtz)
            assertEquals(2, loaded.size)
            assertEquals(listOf("hero.mp4", "still.png"), loaded.map { it.fileName })
            assertEquals(listOf(true, false), loaded.map { it.isVideo })

            val replacementFile = java.io.File(tempRoot, "still.jpg").apply { writeBytes(replacementBytes) }
            val addedFile = java.io.File(tempRoot, "bonus.png").apply { writeBytes(pngBytes) }

            val edited = listOf(
                loaded[0].copy(deleted = true),
                loaded[1].copy(
                    fileName = "still.jpg",
                    isVideo = false,
                    sizeBytes = replacementFile.length(),
                    overrideFilePath = replacementFile.absolutePath
                ),
                MtzBundledWallpaperEntry(
                    fileName = "bonus.png",
                    isVideo = false,
                    sizeBytes = addedFile.length(),
                    overrideFilePath = addedFile.absolutePath,
                    isNew = true
                )
            )
            val syncedMods = MtzStudioEngine.syncBundledWallpapersModule(emptyList(), edited)
            assertEquals(1, syncedMods.size)
            assertEquals("aether_wallpapers", syncedMods[0].key)
            assertEquals("AETHER", syncedMods[0].badgeLabel)
            assertTrue(syncedMods[0].subtitleOverride!!.contains("2 wallpapers"))

            val emptyMods = MtzStudioEngine.syncBundledWallpapersModule(syncedMods, edited.map { it.copy(deleted = true) })
            assertTrue(emptyMods.isEmpty())

            val ws = MtzStudioWorkspace(
                sourceTheme = dev.aether.feature.themes.model.ThemePackage(
                    id = "t1",
                    fileName = "source.mtz",
                    filePath = srcMtz.absolutePath,
                    title = "Demo",
                    author = "Aether",
                    version = "1.0",
                    uiVersion = "17",
                    modules = listOf("Aether Wallpapers"),
                    previewPaths = emptyList(),
                    fileSizeBytes = srcMtz.length(),
                    addedAtEpochMs = 0L
                ),
                workDir = java.io.File(tempRoot, "work").apply { mkdirs() },
                sourceIconsZipFile = null,
                drawableDir = "res/drawable-xxhdpi",
                metadata = MtzMetadata(title = "Demo"),
                transformConfig = MtzTransformConfig(enabled = false),
                modules = syncedMods,
                icons = emptyList(),
                iconPatternFilePath = null,
                iconPatternModified = false,
                folderBgFilePath = null,
                folderBgModified = false,
                previewFilePath = null,
                previewModified = false,
                previewCleared = false,
                homeWallpaperFilePath = null,
                homeWallpaperModified = false,
                homeWallpaperCleared = false,
                lockWallpaperFilePath = null,
                lockWallpaperModified = false,
                lockWallpaperCleared = false,
                animatedPackages = emptySet(),
                bundledWallpapers = edited,
                bundledWallpapersModified = true
            )

            // Verify ZIP download helper
            val zipOut = java.io.ByteArrayOutputStream()
            val zipCount = MtzStudioEngine.writeBundledWallpapersZip(ws, zipOut)
            assertEquals(2, zipCount)
            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(zipOut.toByteArray())).use { zis ->
                val names = mutableListOf<String>()
                while (true) {
                    val e = zis.nextEntry ?: break
                    names.add(e.name)
                    zis.closeEntry()
                }
                assertEquals(listOf("still.jpg", "bonus.png"), names)
            }

            // Verify MTZ build writes exact active wallpapers (deleted removed, replaced & added present)
            val builtMtz = java.io.File(tempRoot, "built.mtz")
            val buildRes = kotlinx.coroutines.runBlocking {
                MtzStudioEngine.buildMtzArchive(ws, builtMtz)
            }
            assertTrue("Expected build success: ${buildRes.exceptionOrNull()}", buildRes.isSuccess)
            java.util.zip.ZipFile(builtMtz).use { zf ->
                val wpEntries = zf.entries().asSequence()
                    .map { it.name }
                    .filter { it.startsWith("aether_wallpapers/") }
                    .sorted()
                    .toList()
                assertEquals(listOf("aether_wallpapers/bonus.png", "aether_wallpapers/still.jpg"), wpEntries)
                val stillBytes = zf.getInputStream(zf.getEntry("aether_wallpapers/still.jpg")).readBytes()
                assertTrue(replacementBytes.contentEquals(stillBytes))
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
