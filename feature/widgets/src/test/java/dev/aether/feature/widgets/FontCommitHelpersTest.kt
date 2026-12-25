package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.ui.replaceJsonFontPath
import dev.aether.feature.widgets.ui.resolveBundleChildSafe
import dev.aether.feature.widgets.ui.rollbackCommittedFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FontCommitHelpersTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun replaceJsonFontPath_handlesPlainAndEscapedSlashesOnlyInFontField() {
        val raw = """{"font":"fonts/.staged_a.ttf","note":"fonts/.staged_a.ttf","child":{"font": "fonts\/.staged_a.ttf"}}"""
        val out = replaceJsonFontPath(raw, "fonts/.staged_a.ttf", "fonts/baked_a.ttf")
        assertTrue(out.contains(""""font":"fonts/baked_a.ttf""""))
        assertTrue(out.contains(""""note":"fonts/.staged_a.ttf""""))
        assertTrue(out.contains(""""font": "fonts\/baked_a.ttf""""))
    }

    @Test
    fun resolveBundleChildSafe_blocksTraversalAndEmptyPaths() {
        val bundleDir = tempFolder.newFolder("bundle_safe")
        assertNull(resolveBundleChildSafe(bundleDir, ""))
        assertNull(resolveBundleChildSafe(bundleDir, "../outside.ttf"))
        assertNull(resolveBundleChildSafe(bundleDir, "fonts/../../outside.ttf"))
        assertNotNull(resolveBundleChildSafe(bundleDir, "fonts/baked_a.ttf"))
    }

    @Test
    fun rollbackCommittedFont_restoresStagedAndBackup_andHandlesMissingOrPartialFailure() {
        val bundleDir = tempFolder.newFolder("rollback_bundle")
        val fontsDir = File(bundleDir, "fonts").apply { mkdirs() }
        val stagedRel = "fonts/.staged_baked.ttf"
        val finalRel = "fonts/baked.ttf"

        // Case 1: commit without previous finalFile, then rollback
        val staged = File(bundleDir, stagedRel).apply { writeText("NEW_FONT") }
        assertTrue(QuickStyleBaker.commitStagedFont(bundleDir, stagedRel, finalRel))
        assertFalse(staged.exists())
        val finalFile = File(bundleDir, finalRel)
        assertEquals("NEW_FONT", finalFile.readText())
        assertTrue(rollbackCommittedFont(bundleDir, stagedRel, finalRel, backupFile = null))
        assertTrue(staged.exists())
        assertEquals("NEW_FONT", staged.readText())
        assertFalse(finalFile.exists())

        // Case 2: commit overwriting existing finalFile with backup, then rollback restores both
        finalFile.writeText("OLD_FONT")
        val backup = File(fontsDir, ".bak_old.ttf").apply { writeText("OLD_FONT") }
        staged.writeText("NEW_FONT_V2")
        assertTrue(QuickStyleBaker.commitStagedFont(bundleDir, stagedRel, finalRel))
        assertEquals("NEW_FONT_V2", finalFile.readText())
        assertTrue(rollbackCommittedFont(bundleDir, stagedRel, finalRel, backupFile = backup))
        assertEquals("NEW_FONT_V2", staged.readText())
        assertEquals("OLD_FONT", finalFile.readText())
        assertFalse(backup.exists())

        // Case 3: missing finalFile & missing stagedFile
        assertFalse(rollbackCommittedFont(bundleDir, "fonts/.missing_staged.ttf", "fonts/missing_final.ttf", null))
        assertFalse(QuickStyleBaker.commitStagedFont(bundleDir, "fonts/.missing_staged.ttf", "fonts/missing_final.ttf"))

        // Case 4: duplicate finalRel already committed (staged missing, final exists -> commit returns true)
        assertTrue(QuickStyleBaker.commitStagedFont(bundleDir, "fonts/.missing_staged.ttf", finalRel))

        // Case 5: partial restore failure (backup cannot be moved or copied -> committed finalFile is restored back!)
        staged.writeText("COMMITTED_NEW")
        assertTrue(QuickStyleBaker.commitStagedFont(bundleDir, stagedRel, finalRel))
        val badBackupDir = File(fontsDir, ".bak_bad_dir").apply { mkdirs() }
        File(badBackupDir, "blocker").writeText("x")
        val unmovableBackup = object : File(badBackupDir.absolutePath) {
            override fun renameTo(dest: File): Boolean = false
        }
        assertFalse(rollbackCommittedFont(bundleDir, stagedRel, finalRel, backupFile = unmovableBackup))
        assertTrue(finalFile.isFile)
        assertEquals("COMMITTED_NEW", finalFile.readText())
        assertFalse(staged.exists())
        // Backup must be preserved when restore failed so caller never loses user data.
        assertTrue(badBackupDir.exists())
    }

    @Test
    fun collectAndReplaceFontPath_walksNestedGroups() {
        val preset = WidgetPreset(
            id = "p_fp", name = "FontPath",
            layers = listOf(
                TextLayer(text = "A", font = "fonts/.staged_1.ttf"),
                GroupLayer(
                    name = "G",
                    children = listOf(TextLayer(text = "B", font = "fonts/.staged_1.ttf"))
                )
            )
        )
        assertEquals(setOf("fonts/.staged_1.ttf"), QuickStyleBaker.collectReferencedFonts(preset))
        val replaced = QuickStyleBaker.replaceFontPath(preset, "fonts/.staged_1.ttf", "fonts/baked_1.ttf")
        assertEquals(setOf("fonts/baked_1.ttf"), QuickStyleBaker.collectReferencedFonts(replaced))
    }
}
