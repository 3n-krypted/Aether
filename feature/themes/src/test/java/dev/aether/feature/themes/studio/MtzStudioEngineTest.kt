package dev.aether.feature.themes.studio

import android.graphics.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class MtzStudioEngineTest {

    @Test
    fun squircleConstantsMatchLockedThemeGeometry() {
        assertEquals(0.265f, MtzStudioEngine.ICON_SQUIRCLE_RADIUS_RATIO, 0.0001f)
        assertEquals(0.75f, MtzStudioEngine.ICON_SQUIRCLE_SMOOTHING, 0.0001f)
        assertEquals(0.145f, MtzStudioEngine.FOLDER_SQUIRCLE_RADIUS_RATIO, 0.0001f)
        assertEquals(0.75f, MtzStudioEngine.FOLDER_SQUIRCLE_SMOOTHING, 0.0001f)
    }

    @Test
    fun buildAppleG2SquirclePathUsesContinuousCornersAndStaysInBounds() {
        val size = 512f
        val rRatio = MtzStudioEngine.ICON_SQUIRCLE_RADIUS_RATIO
        val smoothing = MtzStudioEngine.ICON_SQUIRCLE_SMOOTHING

        val path = MtzStudioEngine.buildAppleG2SquirclePath(size, rRatio, smoothing)

        assertTrue("Squircle path must be closed", path.closed)
        assertEquals(1, path.ops.count { it.kind == "moveTo" })
        assertEquals(4, path.ops.count { it.kind == "lineTo" })
        assertEquals(8, path.ops.count { it.kind == "cubicTo" })
        assertEquals(4, path.ops.count { it.kind == "arcTo" })

        val r = size * rRatio
        val phi = ((Math.PI / 4.0) * smoothing).toFloat()
        val phiDeg = Math.toDegrees(phi.toDouble()).toFloat()
        val sweepDeg = 90f - 2f * phiDeg
        val expectedP = (r * (1f + smoothing * 0.8811083f)).coerceAtMost(size * 0.5f)
        val expectedMove = path.ops.first()
        assertEquals(expectedP, expectedMove.args[0], 0.05f)
        assertEquals(0f, expectedMove.args[1], 0.0001f)

        // All 4 circular corner arcs share identical sweep and lie inside [0, size].
        val arcs = path.ops.filter { it.kind == "arcTo" }
        arcs.forEach { arc ->
            assertEquals(sweepDeg, arc.args[5], 0.05f)
            assertTrue(arc.args[0] >= -0.01f && arc.args[1] >= -0.01f)
            assertTrue(arc.args[2] <= size + 0.01f && arc.args[3] <= size + 0.01f)
        }

        // First cubic endpoint matches the corner arc entry point (C0 continuity).
        val dxArc = r * (1f - sin(phi.toDouble()).toFloat())
        val dyArc = r * (1f - cos(phi.toDouble()).toFloat())
        val firstCubic = path.ops.first { it.kind == "cubicTo" }
        assertEquals(size - dxArc, firstCubic.args[4], 0.05f)
        assertEquals(dyArc, firstCubic.args[5], 0.05f)

        // Control point c2 lies at tangent distance r * (1 - tan(phi / 2)).
        val expectedC2 = r * (1f - tan((phi * 0.5f).toDouble()).toFloat())
        assertEquals(size - expectedC2, firstCubic.args[2], 0.05f)
        assertEquals(0f, firstCubic.args[3], 0.0001f)
    }

    @Test
    fun folderSquirclePathMatchesFolderRatioAndZeroSmoothingFallsBackToRoundRect() {
        val folderPath = MtzStudioEngine.buildAppleG2SquirclePath(
            size = 900f,
            radiusRatio = MtzStudioEngine.FOLDER_SQUIRCLE_RADIUS_RATIO,
            smoothing = MtzStudioEngine.FOLDER_SQUIRCLE_SMOOTHING
        )
        assertTrue(folderPath.closed)
        assertEquals(8, folderPath.ops.count { it.kind == "cubicTo" })
        assertEquals(4, folderPath.ops.count { it.kind == "arcTo" })

        val rounded = MtzStudioEngine.buildAppleG2SquirclePath(
            size = 200f,
            radiusRatio = 0.25f,
            smoothing = 0f
        )
        assertEquals(1, rounded.ops.size)
        assertEquals("addRoundRect", rounded.ops.first().kind)
        assertEquals(50f, rounded.ops.first().args[4], 0.001f)
        assertEquals(50f, rounded.ops.first().args[5], 0.001f)
    }

    @Test
    fun normalizeArgbHexValidatesSixAndEightDigitHexAndFallsBackSafely() {
        assertEquals("#FF112233", MtzStudioEngine.normalizeArgbHex("112233"))
        assertEquals("#FFABCDEF", MtzStudioEngine.normalizeArgbHex(" #abcdef "))
        assertEquals("#80F2F4F4", MtzStudioEngine.normalizeArgbHex("#80f2f4f4"))
        assertEquals("#FFF2F4F4", MtzStudioEngine.normalizeArgbHex("not-hex"))
        assertEquals("#FFF2F4F4", MtzStudioEngine.normalizeArgbHex("#12345"))
    }

    @Test
    fun formatBytesAndModuleDisplayNamesCoverCoreCases() {
        assertEquals("New", MtzStudioEngine.formatBytes(0L))
        assertEquals("512 B", MtzStudioEngine.formatBytes(512L))
        assertEquals("2 KB", MtzStudioEngine.formatBytes(2048L))
        assertEquals("1.5 MB", MtzStudioEngine.formatBytes((1.5 * 1024 * 1024).toLong()))

        assertEquals("Icons", MtzStudioEngine.displayNameForModule("icons"))
        assertEquals("Aether Widgets", MtzStudioEngine.displayNameForModule("aether_widgets"))
        assertEquals("Aether Wallpapers", MtzStudioEngine.displayNameForModule("aether_wallpapers"))
        assertEquals("custom_mod", MtzStudioEngine.displayNameForModule("custom_mod"))
    }

    @Test
    fun isSafePathSegmentRejectsTraversalAndAcceptsPackageKeys() {
        assertTrue(MtzStudioEngine.isSafePathSegment("com.miui.home"))
        assertTrue(MtzStudioEngine.isSafePathSegment("fancy_icons"))
        assertTrue(!MtzStudioEngine.isSafePathSegment(""))
        assertTrue(!MtzStudioEngine.isSafePathSegment("."))
        assertTrue(!MtzStudioEngine.isSafePathSegment(".."))
        assertTrue(!MtzStudioEngine.isSafePathSegment("../evil"))
        assertTrue(!MtzStudioEngine.isSafePathSegment("a/b"))
        assertTrue(!MtzStudioEngine.isSafePathSegment("a\\b"))
        assertTrue(!MtzStudioEngine.isSafePathSegment("pkg\u0000name"))
    }
}
