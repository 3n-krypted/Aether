package dev.aether.feature.themes.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreThemeExtractorTest {

    @Test
    fun isSafePathSegmentRejectsTraversalAndSeparators() {
        assertTrue(StoreThemeExtractor.isSafePathSegment("icons"))
        assertTrue(StoreThemeExtractor.isSafePathSegment("com.android.systemui"))
        assertTrue(StoreThemeExtractor.isSafePathSegment("abc123-def_456"))

        assertFalse(StoreThemeExtractor.isSafePathSegment(""))
        assertFalse(StoreThemeExtractor.isSafePathSegment("   "))
        assertFalse(StoreThemeExtractor.isSafePathSegment("."))
        assertFalse(StoreThemeExtractor.isSafePathSegment(".."))
        assertFalse(StoreThemeExtractor.isSafePathSegment("../secret"))
        assertFalse(StoreThemeExtractor.isSafePathSegment("icons/sub"))
        assertFalse(StoreThemeExtractor.isSafePathSegment("icons\\sub"))
        assertFalse(StoreThemeExtractor.isSafePathSegment("icons\u0000bad"))
    }

    @Test
    fun isSafeRelativePathAllowsNestedPreviewsAndBlocksTraversal() {
        assertTrue(StoreThemeExtractor.isSafeRelativePath("preview_launcher_0.jpg"))
        assertTrue(StoreThemeExtractor.isSafeRelativePath("sub/preview_0.png"))
        assertTrue(StoreThemeExtractor.isSafeRelativePath("/sub/preview_0.png"))

        assertFalse(StoreThemeExtractor.isSafeRelativePath(""))
        assertFalse(StoreThemeExtractor.isSafeRelativePath(".."))
        assertFalse(StoreThemeExtractor.isSafeRelativePath("../etc/passwd"))
        assertFalse(StoreThemeExtractor.isSafeRelativePath("sub/../../secret"))
        assertFalse(StoreThemeExtractor.isSafeRelativePath("sub\\..\\secret"))
        assertFalse(StoreThemeExtractor.isSafeRelativePath("sub//preview.png"))
        assertFalse(StoreThemeExtractor.isSafeRelativePath("preview\u0000.png"))
    }
}
