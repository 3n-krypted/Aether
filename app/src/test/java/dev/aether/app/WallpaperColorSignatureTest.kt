package dev.aether.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WallpaperColorSignatureTest {

    @Test
    fun signatureIsDeterministicAndSensitiveToColorAndHintChanges() {
        val base = MainActivity.computeWallpaperColorSignature(0xFF112233.toInt(), 0xFF445566.toInt(), null, 1)
        val same = MainActivity.computeWallpaperColorSignature(0xFF112233.toInt(), 0xFF445566.toInt(), null, 1)
        val diffSecondary = MainActivity.computeWallpaperColorSignature(0xFF112233.toInt(), 0xFF445577.toInt(), null, 1)
        val diffTertiary = MainActivity.computeWallpaperColorSignature(0xFF112233.toInt(), 0xFF445566.toInt(), 0xFF000000.toInt(), 1)
        val diffHints = MainActivity.computeWallpaperColorSignature(0xFF112233.toInt(), 0xFF445566.toInt(), null, 2)

        assertEquals(base, same)
        assertNotEquals(base, diffSecondary)
        assertNotEquals(base, diffTertiary)
        assertNotEquals(base, diffHints)
    }
}
