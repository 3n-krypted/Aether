package dev.aether.feature.widgets

import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.model.REMOVED_BUNDLE_ID
import dev.aether.feature.widgets.model.WidgetAnchor
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetFontPreset
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.model.WidgetTapOverride
import dev.aether.feature.widgets.model.WidgetTextCasePreset
import dev.aether.feature.widgets.model.WidgetTextShadowPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeWidgetSwapTest {

    private fun bundle(
        id: String,
        name: String,
        w: Float,
        h: Float,
        sourceThemeId: String?
    ) = WidgetBundleRecord(
        id = id,
        name = name,
        author = "MTZ-Engine",
        bundleDirPath = "/tmp/$id",
        canvasWidth = w,
        canvasHeight = h,
        addedAtEpochMs = 0L,
        sourceThemeId = sourceThemeId
    )

    @Test
    fun extractCanonicalPresetKey_stripsArbitraryThemePrefix() {
        assertEquals("4x2-media-player", WidgetRepository.extractCanonicalPresetKey("mm-4x2-media-player"))
        assertEquals("2x2-month-calendar", WidgetRepository.extractCanonicalPresetKey("my-sage-2x2-month-calendar"))
        assertEquals("4x1-search-bar", WidgetRepository.extractCanonicalPresetKey("4x1-search-bar"))
        assertEquals("4x4-control-center", WidgetRepository.extractCanonicalPresetKey("OCEAN-4X4-CONTROL-CENTER"))
        assertNull(WidgetRepository.extractCanonicalPresetKey("550e8400-e29b-41d4-a716-446655440000"))
        assertNull(WidgetRepository.extractCanonicalPresetKey("custom-clock"))
        assertNull(WidgetRepository.extractCanonicalPresetKey(null))
    }

    @Test
    fun planThemeWidgetSwaps_matchesBySuffixThenNameFallbackAndLeavesUnmatched() {
        val bundles = listOf(
            bundle("old-media", "Media Player Old", 400f, 200f, "theme-a"),
            bundle("old-clock", "Minimal Clock", 200f, 200f, "theme-a"),
            bundle("custom-note", "Sticky Note", 200f, 200f, null),
            bundle("new-media", "Scallop Media Deck", 400f, 200f, "theme-b"),
            bundle("new-clock", "Minimal Clock", 200f, 200f, "theme-b"),
            bundle("new-clock-wrong-slot", "Minimal Clock", 400f, 200f, "theme-b")
        )
        val presetIds = mapOf(
            "old-media" to "mm-4x2-media-player",
            "new-media" to "sage-4x2-media-player",
            "old-clock" to "custom-clock-a",
            "new-clock" to "custom-clock-b",
            "new-clock-wrong-slot" to "sage-4x2-minimal-clock"
        )
        val active = listOf(
            Triple(101, WidgetSlot.SLOT_4X2, "old-media"),
            Triple(102, WidgetSlot.SLOT_2X2, "old-clock"),
            Triple(103, WidgetSlot.SLOT_2X2, "custom-note"),
            Triple(104, WidgetSlot.SLOT_2X2, "new-clock"),
            Triple(105, WidgetSlot.SLOT_2X1, REMOVED_BUNDLE_ID)
        )

        val (candidates, result) = WidgetRepository.planThemeWidgetSwaps(
            activeInstances = active,
            bundles = bundles,
            targetThemeId = "theme-b",
            presetIdByBundleId = presetIds
        )

        assertEquals(2, candidates.size)
        assertEquals(101, candidates[0].appWidgetId)
        assertEquals("new-media", candidates[0].targetBundleId)
        assertEquals(102, candidates[1].appWidgetId)
        assertEquals("new-clock", candidates[1].targetBundleId)

        assertEquals(2, result.swappedCount)
        assertEquals(1, result.alreadyMatchedCount)
        assertEquals(2, result.unmatchedCount)
        assertEquals(5, result.totalPinnedCount)
    }

    @Test
    fun planThemeWidgetSwaps_returnsEmptyWhenTargetThemeHasNoWidgets() {
        val bundles = listOf(bundle("old-media", "Media Deck", 400f, 200f, "theme-a"))
        val (candidates, result) = WidgetRepository.planThemeWidgetSwaps(
            activeInstances = listOf(Triple(1, WidgetSlot.SLOT_4X2, "old-media")),
            bundles = bundles,
            targetThemeId = "theme-empty",
            presetIdByBundleId = emptyMap()
        )
        assertEquals(0, candidates.size)
        assertEquals(0, result.swappedCount)
        assertEquals(1, result.totalPinnedCount)
    }

    @Test
    fun mergeNonVisualOverrides_resetsVisualsAndKeepsLayoutTapAndClockFormat() {
        val oldOverride = WidgetStyleOverride(
            surfacePreset = WidgetSurfacePreset.AMOLED,
            surfaceTintHex = "#123456",
            backgroundOpacity = 0.7f,
            accentHex = "#FF00FF",
            cornerRadius = 12f,
            borderWidthDp = 2f,
            borderColorHex = "#FFFFFF",
            borderOpacity = 0.5f,
            fontPreset = WidgetFontPreset.MONO,
            textColorHex = "#AABBCC",
            textOpacity = 0.8f,
            secondaryTextDim = 0.6f,
            textShadowPreset = WidgetTextShadowPreset.CRISP,
            letterSpacingDelta = 0.05f,
            textCasePreset = WidgetTextCasePreset.UPPER,
            use12HourClock = true,
            contentScale = 1.15f,
            anchor = WidgetAnchor.BOTTOM_RIGHT,
            offsetX = 4f,
            offsetY = -6f,
            tapOverride = WidgetTapOverride.CUSTOM_APP,
            customTapPackage = "com.spotify.music",
            customTapLabel = "Spotify"
        )
        val merged = WidgetRepository.mergeNonVisualOverrides(oldOverride)
        assertNotNull(merged)
        assertEquals(WidgetSurfacePreset.DEFAULT, merged!!.surfacePreset)
        assertNull(merged.surfaceTintHex)
        assertEquals(1f, merged.backgroundOpacity, 0.001f)
        assertNull(merged.accentHex)
        assertNull(merged.textColorHex)
        assertEquals(WidgetFontPreset.DEFAULT, merged.fontPreset)
        assertEquals(1f, merged.secondaryTextDim, 0.001f)
        assertEquals(true, merged.use12HourClock)
        assertEquals(1.15f, merged.contentScale, 0.001f)
        assertEquals(WidgetAnchor.BOTTOM_RIGHT, merged.anchor)
        assertEquals(4f, merged.offsetX, 0.001f)
        assertEquals(-6f, merged.offsetY, 0.001f)
        assertEquals(WidgetTapOverride.CUSTOM_APP, merged.tapOverride)
        assertEquals("com.spotify.music", merged.customTapPackage)
        assertEquals("Spotify", merged.customTapLabel)

        assertNull(WidgetRepository.mergeNonVisualOverrides(WidgetStyleOverride(accentHex = "#FF0000")))
        assertNull(WidgetRepository.mergeNonVisualOverrides(null))
    }
}
