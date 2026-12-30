package dev.aether.feature.wallpapers.data

import dev.aether.feature.wallpapers.model.WallpaperConfig
import dev.aether.feature.wallpapers.model.WallpaperItem
import dev.aether.feature.wallpapers.model.WallpaperType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperGroupingAndBackfillTest {

    @Test
    fun formatDisplayLabelAndRoleLabelExtractMetadataCleanly() {
        val home = WallpaperItem(
            id = "1",
            fileName = "Midnight OS (Home).mp4",
            filePath = "/tmp/1.mp4",
            type = WallpaperType.VIDEO,
            badge = "MP4",
            addedAtEpochMs = 1L,
            groupName = "Midnight OS",
            sourceThemeId = "theme-1"
        )
        assertEquals("Midnight OS (Home)", WallpaperRepository.formatDisplayLabel(home))
        assertEquals("Home", WallpaperRepository.formatRoleLabel(home.fileName))

        val photo = home.copy(id = "2", fileName = "sunset.jpg", type = WallpaperType.PHOTO, badge = "JPG")
        assertEquals("sunset", WallpaperRepository.formatDisplayLabel(photo))
        assertNull(WallpaperRepository.formatRoleLabel(photo.fileName))
    }

    @Test
    fun applyGroupRenamePreservesSourceThemeIdAndMigratesExpandedState() {
        val items = listOf(
            WallpaperItem("1", "A (Home).mp4", "/a.mp4", WallpaperType.VIDEO, "MP4", 1L, groupName = "Theme A", sourceThemeId = "t1"),
            WallpaperItem("2", "A (Lock).mp4", "/b.mp4", WallpaperType.VIDEO, "MP4", 2L, groupName = "Theme A", sourceThemeId = "t1"),
            WallpaperItem("3", "B.jpg", "/c.jpg", WallpaperType.PHOTO, "JPG", 3L, groupName = null, sourceThemeId = null)
        )
        val (renamed, count) = WallpaperRepository.applyGroupRename(items, "Theme A", "Renamed A")
        assertEquals(2, count)
        assertEquals("Renamed A", renamed[0].groupName)
        assertEquals("t1", renamed[0].sourceThemeId)
        assertEquals("Renamed A", renamed[1].groupName)
        assertEquals("t1", renamed[1].sourceThemeId)
        assertNull(renamed[2].groupName)

        val migrated = WallpaperRepository.migrateExpandedGroupsOnRename(
            expandedGroups = mapOf("Theme A" to false, "Other" to true),
            oldName = "Theme A",
            newName = "Renamed A"
        )
        assertEquals(mapOf("Other" to true, "Renamed A" to false), migrated)
    }

    @Test
    fun legacyWallpaperJsonDeserializesWithNullGroupAndEmptyExpandedMap() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacyItem = json.decodeFromString<WallpaperItem>(
            """{"id":"x","fileName":"wall.mp4","filePath":"/w.mp4","type":"VIDEO","badge":"MP4","addedAtEpochMs":10}"""
        )
        assertNull(legacyItem.groupName)
        assertNull(legacyItem.sourceThemeId)

        val legacyCfg = json.decodeFromString<WallpaperConfig>(
            """{"activeWallpaperId":"x"}"""
        )
        assertTrue(legacyCfg.expandedGroups.isEmpty())

        val roundTrip = json.decodeFromString<WallpaperItem>(json.encodeToString(legacyItem.copy(groupName = "G", sourceThemeId = "t")))
        assertEquals("G", roundTrip.groupName)
        assertEquals("t", roundTrip.sourceThemeId)
    }
}
