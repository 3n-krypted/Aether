package dev.aether.feature.widgets

import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.model.WidgetBundleRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetThemeLinkBackfillTest {

    private fun bundle(id: String, groupName: String?, sourceThemeId: String? = null) =
        WidgetBundleRecord(
            id = id,
            name = "Widget $id",
            author = "Aether",
            bundleDirPath = "/tmp/$id",
            canvasWidth = 340f,
            canvasHeight = 160f,
            addedAtEpochMs = 1L,
            groupName = groupName,
            sourceThemeId = sourceThemeId
        )

    @Test
    fun backfillLinksUniqueTitleMatchesAndSkipsDuplicates() {
        val bundles = listOf(
            bundle("w1", groupName = "Midnight OS"),
            bundle("w2", groupName = "Dup Theme"),
            bundle("w3", groupName = "Orphan Group"),
            bundle("w4", groupName = "Midnight OS", sourceThemeId = "custom-id"),
            bundle("w5", groupName = null)
        )
        val themes = listOf(
            "t1" to "Midnight OS",
            "t2" to "Dup Theme",
            "t3" to "dup theme"
        )

        val (updated, count) = WidgetRepository.applyThemeLinkBackfill(bundles, themes)
        assertEquals(1, count)
        assertEquals("t1", updated.first { it.id == "w1" }.sourceThemeId)
        assertNull(updated.first { it.id == "w2" }.sourceThemeId)
        assertNull(updated.first { it.id == "w3" }.sourceThemeId)
        assertEquals("custom-id", updated.first { it.id == "w4" }.sourceThemeId)
        assertNull(updated.first { it.id == "w5" }.sourceThemeId)
    }
}
