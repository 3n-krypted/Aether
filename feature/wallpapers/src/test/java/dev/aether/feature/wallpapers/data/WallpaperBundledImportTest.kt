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
    fun isMtzBundledWallpaperEntryAcceptsMixedMediaAndFiltersJunk() {
        assertTrue(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/wallpaper_live.mp4"))
        assertTrue(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/lock.webm"))
        assertTrue(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/sub/loop.mkv"))
        assertTrue(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/pack/horizon.png"))
        assertTrue(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/01.jpg"))
        assertTrue(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/02.JPEG"))
        assertTrue(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/sub/03.webp"))
        assertFalse(WallpaperRepository.isMtzBundledWallpaperEntry("wallpaper/default_wallpaper.jpg"))
        assertFalse(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/._wallpaper_live.mp4"))
        assertFalse(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/.DS_Store"))
        assertFalse(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/Thumbs.db"))
        assertFalse(WallpaperRepository.isMtzBundledWallpaperEntry("aether_wallpapers/readme.txt"))
        assertEquals(50L * 1024L * 1024L, WallpaperRepository.MAX_SINGLE_LIVE_BYTES)
        assertEquals(20L * 1024L * 1024L, WallpaperRepository.MAX_SINGLE_IMAGE_BYTES)
        assertEquals(150L * 1024L * 1024L, WallpaperRepository.MAX_TOTAL_BUNDLED_BYTES)
        assertEquals("jpg", WallpaperRepository.normalizeBundledExt("JPEG"))
    }

    @Test
    fun hasValidBundledMediaMagicChecksVideoAndImageHeaders() {
        val validMp4 = byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 0)
        val validWebm = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01)
        val validPng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0)
        val validJpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val validWebp = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.ISO_8859_1)
        val garbage = "not a media file".toByteArray()

        assertTrue(WallpaperRepository.hasValidLiveVideoMagic(validMp4, "mp4"))
        assertTrue(WallpaperRepository.hasValidLiveVideoMagic(validMp4, "mov"))
        assertFalse(WallpaperRepository.hasValidLiveVideoMagic(validMp4, "webm"))

        assertTrue(WallpaperRepository.hasValidLiveVideoMagic(validWebm, "webm"))
        assertTrue(WallpaperRepository.hasValidLiveVideoMagic(validWebm, "mkv"))
        assertFalse(WallpaperRepository.hasValidLiveVideoMagic(validWebm, "mp4"))

        assertTrue(WallpaperRepository.hasValidBundledMediaMagic(validPng, "png"))
        assertFalse(WallpaperRepository.hasValidBundledMediaMagic(validJpg, "png"))
        assertFalse(WallpaperRepository.hasValidLiveVideoMagic(validPng, "png"))

        assertTrue(WallpaperRepository.hasValidBundledMediaMagic(validJpg, "jpg"))
        assertTrue(WallpaperRepository.hasValidBundledMediaMagic(validJpg, "jpeg"))
        assertFalse(WallpaperRepository.hasValidBundledMediaMagic(validPng, "jpg"))

        assertTrue(WallpaperRepository.hasValidBundledMediaMagic(validWebp, "webp"))
        assertFalse(WallpaperRepository.hasValidBundledMediaMagic("RIFF\u0000\u0000\u0000\u0000WAVE".toByteArray(Charsets.ISO_8859_1), "webp"))

        assertFalse(WallpaperRepository.hasValidBundledMediaMagic(garbage, "mp4"))
        assertFalse(WallpaperRepository.hasValidBundledMediaMagic(garbage, "png"))
        assertFalse(WallpaperRepository.hasValidBundledMediaMagic(byteArrayOf(0, 1), "jpg"))
    }

    @Test
    fun formatBundledWallpaperNameTitleCasesStemsAndLabelsRoles() {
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
            "Sanctum Depths (Dark Horizon).png",
            WallpaperRepository.formatBundledWallpaperName("Sanctum Depths", "dark_horizon.png", totalCount = 2, isVideo = false)
        )
        assertEquals(
            "Sanctum Depths (Home).jpg",
            WallpaperRepository.formatBundledWallpaperName("Sanctum Depths", "home_01.jpeg", totalCount = 1, isVideo = false)
        )
        assertEquals(
            "My Theme (Cave Ambient).webm",
            WallpaperRepository.formatBundledLiveWallpaperName("My Theme", "cave_ambient.webm", totalCount = 1)
        )
        assertEquals(
            "My Theme (4K Obsidian M3).webp",
            WallpaperRepository.formatBundledWallpaperName("My Theme", "4K_obsidian_M3.webp", totalCount = 3, isVideo = false)
        )
    }
}
