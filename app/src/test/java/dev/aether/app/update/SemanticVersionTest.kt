package dev.aether.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SemanticVersionTest {

    @Test
    fun normalizeStripsPrefixesWhitespaceAndBuildMetadata() {
        assertEquals("1.2.3", SemanticVersion.normalize("v1.2.3"))
        assertEquals("1.2.3", SemanticVersion.normalize("  V1.2.3+build.42  "))
        assertEquals("1.2.3-beta.1", SemanticVersion.normalize("v1.2.3-beta.1+sha.abc"))
    }

    @Test
    fun compareOrdersCoreSegmentsAndZeroPadsMissingParts() {
        assertEquals(0, SemanticVersion.compare("1.0", "1.0.0"))
        assertEquals(0, SemanticVersion.compare("v1.2.0", "1.2"))
        assertTrue(SemanticVersion.compare("1.0.19", "1.0.18") > 0)
        assertTrue(SemanticVersion.compare("1.0.9", "1.0.10") < 0)
        assertTrue(SemanticVersion.compare("2.0.0", "1.99.99") > 0)
    }

    @Test
    fun compareHandlesPrereleasePrecedenceProperly() {
        assertTrue(SemanticVersion.compare("1.0.0", "1.0.0-beta.1") > 0)
        assertTrue(SemanticVersion.compare("1.0.0-alpha.1", "1.0.0-beta.1") < 0)
        assertTrue(SemanticVersion.compare("1.0.0-beta.2", "1.0.0-beta.10") < 0)
        assertTrue(SemanticVersion.compare("1.0.0-beta.1", "1.0.0-beta.alpha") < 0)
        assertTrue(SemanticVersion.compare("1.0.0-beta", "1.0.0-beta.1") < 0)
        assertEquals(0, SemanticVersion.compare("1.0.0-RC.1", "1.0.0-rc.1"))
    }

    @Test
    fun compareHandlesInvalidOrBlankStringsSafely() {
        assertEquals(0, SemanticVersion.compare("", "   "))
        assertEquals(0, SemanticVersion.compare("invalid", "also-bad"))
        assertTrue(SemanticVersion.compare("invalid", "1.0.0") < 0)
        assertTrue(SemanticVersion.compare("1.0.0", "invalid") > 0)
    }

    @Test
    fun isNewerMatchesStrictGreaterThan() {
        assertTrue(SemanticVersion.isNewer("v1.0.19", "1.0.18"))
        assertFalse(SemanticVersion.isNewer("v1.0.18", "1.0.18"))
        assertFalse(SemanticVersion.isNewer("v1.0.17", "1.0.18"))
        assertFalse(SemanticVersion.isNewer("1.0.19-rc.1", "1.0.19"))
    }
}
