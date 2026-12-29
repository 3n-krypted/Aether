package dev.aether.feature.wallpapers.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperBundledImportTest {

    @Test
    fun normalizeArchiveEntryPathRejectsTraversalAndWindowsSeparators() {
        assertEquals(
            "aether_wallpapers/wallpaper_live.mp4",
            WallpaperRepository.normalizeArchiveEntryPath("aether_wallpapers/wallpaper_live.mp4")
        )
        assertNull(WallpaperRepository.normalizeArchiveEntryPath("../aether_wallpapers/wallpaper_live.mp4"))
        assertNull(WallpaperRepository.normalizeArchiveEntryPath("/aether_wallpapers/wallpaper_live.mp4"))
        assertNull(WallpaperRepository.normalizeArchiveEntryPath("aether_wallpapers\\wallpaper_live.mp4"))
        assertNull(WallpaperRepository.normalizeArchiveEntryPath("C:/evil.mp4"))
    }

    @Test
    fun isMtzBundledLiveWallpaperEntryFiltersJunkAndExtensions() {
        assertTrue(WallpaperRepository.isMtzBundledLiveWallpaperEntry("aether_wallpapers/wallpaper_live.mp4"))
        assertTrue(WallpaperRepository.isMtzBundledLiveWallpaperEntry("aether_wallpapers/lock.webm"))
        assertTrue(WallpaperRepository.isMtzBundledLiveWallpaperEntry("aether_wallpapers/sub/loop.mkv"))
        assertFalse(WallpaperRepository.isMtzBundledLiveWallpaperEntry("wallpaper/default_wallpaper.jpg"))
        assertFalse(WallpaperRepository.isMtzBundledLiveWallpaperEntry("aether_wallpapers/._wallpaper_live.mp4"))
        assertFalse(WallpaperRepository.isMtzBundledLiveWallpaperEntry("aether_wallpapers/.DS_Store"))
        assertFalse(WallpaperRepository.isMtzBundledLiveWallpaperEntry("aether_wallpapers/readme.txt"))
    }

    @Test
    fun hasValidLiveVideoMagicChecksMp4AndWebmContainers() {
        val validMp4 = byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 0)
        val validWebm = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01)
        val garbage = "not a video".toByteArray()

        assertTrue(WallpaperRepository.hasValidLiveVideoMagic(validMp4, "mp4"))
        assertTrue(WallpaperRepository.hasValidLiveVideoMagic(validMp4, "mov"))
        assertFalse(WallpaperRepository.hasValidLiveVideoMagic(validMp4, "webm"))

        assertTrue(WallpaperRepository.hasValidLiveVideoMagic(validWebm, "webm"))
        assertTrue(WallpaperRepository.hasValidLiveVideoMagic(validWebm, "mkv"))
        assertFalse(WallpaperRepository.hasValidLiveVideoMagic(validWebm, "mp4"))

        assertFalse(WallpaperRepository.hasValidLiveVideoMagic(garbage, "mp4"))
        assertFalse(WallpaperRepository.hasValidLiveVideoMagic(byteArrayOf(0, 1), "mp4"))
    }

    @Test
    fun formatBundledLiveWallpaperNameLabelsHomeLockAndSingle() {
        assertEquals(
            "Sanctum Depths (Home).mp4",
            WallpaperRepository.formatBundledLiveWallpaperName("Sanctum Depths", "wallpaper_live.mp4", totalCount = 2)
        )
        assertEquals(
            "Sanctum Depths (Lock).mp4",
            WallpaperRepository.formatBundledLiveWallpaperName("Sanctum Depths", "wallpaper_lock_live.mp4", totalCount = 2)
        )
        assertEquals(
            "Sanctum Depths (Live).mp4",
            WallpaperRepository.formatBundledLiveWallpaperName("Sanctum Depths", "wallpaper_live.mp4", totalCount = 1)
        )
        assertEquals(
            "My Theme (cave ambient).webm",
            WallpaperRepository.formatBundledLiveWallpaperName("My Theme", "cave_ambient.webm", totalCount = 1)
        )
    }
}
