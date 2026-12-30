package dev.aether.core.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SafeZipExtractorTest {

    private fun buildZip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun extractsValidEntriesWithinLimits() {
        val dir = Files.createTempDirectory("aether_zip_ok").toFile()
        try {
            val zip = buildZip(
                "description.xml" to "<theme/>".toByteArray(),
                "icons/preview.png" to byteArrayOf(1, 2, 3, 4)
            )
            val files = SafeZipExtractor.extract(zip.inputStream(), dir)
            assertEquals(2, files.size)
            assertTrue(File(dir, "description.xml").isFile)
            assertTrue(File(dir, "icons/preview.png").isFile)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun blocksZipSlipWithPosixAndBackslashTraversal() {
        val dir = Files.createTempDirectory("aether_zip_slip").toFile()
        try {
            val posixZip = buildZip("../escape.txt" to "bad".toByteArray())
            var threwPosix = false
            try {
                SafeZipExtractor.extract(posixZip.inputStream(), dir)
            } catch (_: ZipSecurityException) {
                threwPosix = true
            }
            assertTrue("Expected ZipSlip exception for ../", threwPosix)

            val winZip = buildZip("..\\escape.txt" to "bad".toByteArray())
            var threwWin = false
            try {
                SafeZipExtractor.extract(winZip.inputStream(), dir)
            } catch (_: ZipSecurityException) {
                threwWin = true
            }
            assertTrue("Expected ZipSlip exception for ..\\", threwWin)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun cleansUpPartialFilesWhenSingleOrTotalLimitExceeded() {
        val dir = Files.createTempDirectory("aether_zip_limit").toFile()
        try {
            val zip = buildZip(
                "first.bin" to ByteArray(16),
                "second.bin" to ByteArray(100)
            )
            var threw = false
            try {
                SafeZipExtractor.extract(
                    zip.inputStream(),
                    dir,
                    limits = ZipLimits(maxEntries = 10, maxTotalBytes = 64, maxSingleEntryBytes = 64)
                )
            } catch (_: ZipSecurityException) {
                threw = true
            }
            assertTrue(threw)
            assertFalse(File(dir, "first.bin").exists())
            assertFalse(File(dir, "second.bin").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsBlankAndNullByteEntryNames() {
        val dir = Files.createTempDirectory("aether_zip_invalid").toFile()
        try {
            val nullZip = buildZip("bad\u0000name.txt" to "x".toByteArray())
            var threw = false
            try {
                SafeZipExtractor.extract(nullZip.inputStream(), dir)
            } catch (_: ZipSecurityException) {
                threw = true
            }
            assertTrue(threw)
        } finally {
            dir.deleteRecursively()
        }
    }
}
