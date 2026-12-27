package dev.aether.feature.widgets

import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.ui.BuilderHitTest
import dev.aether.feature.widgets.ui.WidgetBuilderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuilderHitTestAndSplitTest {

    @Test
    fun hitTest_passesThroughTransparentInterior_mask_visibleWhenFalse_andGroupGaps() {
        val baseCard = ShapeLayer(
            shape = "rect",
            x = 0f,
            y = 0f,
            width = 400f,
            height = 200f,
            fillColor = "#FF222226"
        )
        val hollowRing = ShapeLayer(
            shape = "circle",
            x = 120f,
            y = 20f,
            width = 160f,
            height = 160f,
            fillColor = "#00000000",
            strokeColor = "#FFFFFFFF",
            strokeWidth = 6f
        )
        val clipMask = ShapeLayer(
            shape = "rect",
            x = 0f,
            y = 0f,
            width = 400f,
            height = 200f,
            fillColor = "#FFFFFFFF",
            maskMode = "clip_next"
        )
        val hiddenCond = ShapeLayer(
            shape = "rect",
            x = 0f,
            y = 0f,
            width = 400f,
            height = 200f,
            fillColor = "#FFFF0000",
            visibleWhen = "\$if(cy(tab)=1, 1, 0)\$"
        )
        val sparseGroup = GroupLayer(
            name = "Sparse",
            x = 0f,
            y = 0f,
            width = 400f,
            height = 200f,
            children = listOf(
                ShapeLayer(shape = "rect", x = 10f, y = 10f, width = 40f, height = 40f, fillColor = "#FFFFFFFF"),
                ShapeLayer(shape = "rect", x = 350f, y = 150f, width = 40f, height = 40f, fillColor = "#FFFFFFFF")
            )
        )
        val diagonalLine = ShapeLayer(
            shape = "line",
            x = 50f,
            y = 50f,
            width = 100f,
            height = 100f,
            strokeColor = "#FFFFFFFF",
            strokeWidth = 3f
        )

        val state = WidgetBuilderState(
            WidgetPreset(
                id = "hit_test",
                name = "Hit Test",
                canvas = CanvasSpec(width = 400f, height = 200f, backgroundColor = "#00000000"),
                layers = listOf(baseCard, hollowRing, clipMask, hiddenCond, sparseGroup, diagonalLine)
            )
        )

        val vis: (String?) -> Boolean = { expr -> expr.isNullOrBlank() }

        // Center of hollow circle (200, 100) misses ring, clipMask, hiddenCond, sparseGroup gap, and passes diagonal line (midpoint 100,100)
        val centerHits = BuilderHitTest.hitTestCandidates(state, 200f, 100f, visibilityResolver = vis)
        assertEquals(listOf(0), centerHits)

        // Stroke perimeter of hollow circle (120, 100) hits ring (idx 1) and baseCard (idx 0)
        val ringHits = BuilderHitTest.hitTestCandidates(state, 120f, 100f, visibilityResolver = vis)
        assertEquals(listOf(1, 0), ringHits)

        // Sparse group child corner (25, 25) hits group (idx 4) over baseCard (idx 0)
        val groupChildHits = BuilderHitTest.hitTestCandidates(state, 25f, 25f, visibilityResolver = vis)
        assertEquals(listOf(4, 0), groupChildHits)

        // Diagonal line midpoint (100, 100) hits diagonalLine (idx 5), empty corner (145, 55) does NOT
        val lineHits = BuilderHitTest.hitTestCandidates(state, 100f, 100f, visibilityResolver = vis)
        assertEquals(listOf(5, 0), lineHits)
        val lineCornerHits = BuilderHitTest.hitTestCandidates(state, 145f, 55f, visibilityResolver = vis)
        assertEquals(listOf(0), lineCornerHits)
    }

    @Test
    fun hitTest_arcOnlyHitsSweptBand_andPickNextTapTargetCycles() {
        val arc = ShapeLayer(
            shape = "arc",
            x = 0f,
            y = 0f,
            width = 100f,
            height = 100f,
            strokeColor = "#FFFF6A2B",
            strokeWidth = 8f,
            startAngle = -90f,
            sweepAngle = 90f
        )
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "arc_test",
                name = "Arc",
                canvas = CanvasSpec(width = 100f, height = 100f, backgroundColor = "#00000000"),
                layers = listOf(arc)
            )
        )

        // Center misses arc
        assertTrue(BuilderHitTest.hitTestCandidates(state, 50f, 50f).isEmpty())
        // Top-right swept band (~45 deg from +x? Wait: -90 is top (50, 4), 0 is right (96, 50))
        assertEquals(listOf(0), BuilderHitTest.hitTestCandidates(state, 96f, 50f))
        // Unswept bottom-left (17, 83) misses arc
        assertTrue(BuilderHitTest.hitTestCandidates(state, 17f, 83f).isEmpty())

        // Repeat tap cycling
        val stack = listOf(3, 1, 0)
        assertEquals(3, BuilderHitTest.pickNextTapTarget(stack, currentSelectedRoot = null, sameSpotAsLastTap = false))
        assertEquals(3, BuilderHitTest.pickNextTapTarget(stack, currentSelectedRoot = 0, sameSpotAsLastTap = false))
        assertEquals(1, BuilderHitTest.pickNextTapTarget(stack, currentSelectedRoot = 3, sameSpotAsLastTap = true))
        assertEquals(0, BuilderHitTest.pickNextTapTarget(stack, currentSelectedRoot = 1, sameSpotAsLastTap = true))
        assertEquals(3, BuilderHitTest.pickNextTapTarget(stack, currentSelectedRoot = 0, sameSpotAsLastTap = true))
        assertNull(BuilderHitTest.pickNextTapTarget(emptyList(), currentSelectedRoot = 0, sameSpotAsLastTap = true))
    }

    @Test
    fun splitText_wordsTokensChars_areFlushLeftAlignedWithNoExtraGap() {
        // Multi-word text splits by word/token, preserving space advance
        val multiWordState = WidgetBuilderState(
            WidgetPreset(
                id = "split_words",
                name = "Split Words",
                canvas = CanvasSpec(width = 300f, height = 100f),
                layers = listOf(
                    TextLayer(x = 20f, y = 20f, width = 260f, height = 40f, text = "Good Morning", fontSize = 24f, align = "left")
                )
            )
        )
        multiWordState.selectLayer(0)
        assertTrue(multiWordState.splitSelectedTextIntoGroup())
        val wordGroup = multiWordState.preset.layers[0] as GroupLayer
        assertEquals(2, wordGroup.children.size)
        val good = wordGroup.children[0] as TextLayer
        val morning = wordGroup.children[1] as TextLayer
        assertEquals("Good", good.text)
        assertEquals("Morning", morning.text)
        assertEquals("left", good.align)
        assertEquals("left", morning.align)
        assertEquals(0f, good.x, 0.01f)
        // Stub measureText("Good ") = 5 * 24 * 0.55 = 66f
        assertEquals(66f, morning.x, 0.5f)

        // Single plain word splits per character with letterSpacing preserved without double-gap
        val wordState = WidgetBuilderState(
            WidgetPreset(
                id = "split_chars",
                name = "Split Chars",
                canvas = CanvasSpec(width = 300f, height = 100f),
                layers = listOf(
                    TextLayer(x = 10f, y = 10f, width = 200f, height = 40f, text = "TIME", fontSize = 20f, letterSpacing = 0.1f, align = "left")
                )
            )
        )
        wordState.selectLayer(0)
        assertTrue(wordState.splitSelectedTextIntoGroup())
        val charGroup = wordState.preset.layers[0] as GroupLayer
        assertEquals(4, charGroup.children.size)
        // Stub measureText("T") = 1 * 20 * (0.55 + 0.1) = 13f; cumulative advances: 0, 13, 26, 39
        assertEquals(0f, charGroup.children[0].x, 0.5f)
        assertEquals(13f, charGroup.children[1].x, 0.5f)
        assertEquals(26f, charGroup.children[2].x, 0.5f)
        assertEquals(39f, charGroup.children[3].x, 0.5f)

        // Time token splits cleanly and uses live resolved text when provided
        val clockState = WidgetBuilderState(
            WidgetPreset(
                id = "split_clock",
                name = "Split Clock",
                canvas = CanvasSpec(width = 300f, height = 100f),
                layers = listOf(
                    TextLayer(x = 10f, y = 10f, width = 200f, height = 60f, text = "{{time:HH:mm}}", fontSize = 40f, align = "center")
                )
            )
        )
        clockState.selectLayer(0)
        assertTrue(
            clockState.splitSelectedTextIntoGroup(
                resolvePartText = { part ->
                    when (part) {
                        "{{time:HH}}" -> "12"
                        "{{time:mm}}" -> "34"
                        else -> part
                    }
                }
            )
        )
        val clockGroup = clockState.preset.layers[0] as GroupLayer
        assertEquals(listOf("{{time:HH}}", ":", "{{time:mm}}"), clockGroup.children.map { (it as TextLayer).text })
        // Stub: "12" = 2*40*0.55 = 44f, ":" = 1*40*0.55 = 22f
        assertEquals(0f, clockGroup.children[0].x, 0.5f)
        assertEquals(44f, clockGroup.children[1].x, 0.5f)
        assertEquals(66f, clockGroup.children[2].x, 0.5f)
    }

    @Test
    fun toggleVisibilityAtPath_preservesNestedChildPartialAlpha_acrossUndoRedo() {
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "child_alpha",
                name = "Child Alpha",
                canvas = CanvasSpec(width = 200f, height = 200f),
                layers = listOf(
                    GroupLayer(
                        name = "G",
                        x = 0f,
                        y = 0f,
                        width = 100f,
                        height = 100f,
                        children = listOf(
                            ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 50f, height = 50f, fillColor = "#FFFFFFFF", alpha = 0.55f)
                        )
                    )
                )
            )
        )

        val childPath = listOf(0, 0)
        assertFalse(state.isPathHidden(childPath))

        state.toggleVisibilityAtPath(childPath)
        assertTrue(state.isPathHidden(childPath))

        state.toggleVisibilityAtPath(childPath)
        assertFalse(state.isPathHidden(childPath))
        val restored = (state.preset.layers[0] as GroupLayer).children[0] as ShapeLayer
        assertEquals(0.55f, restored.alpha, 0.001f)

        // Undo back to hidden, then back to original 0.55f
        state.undo()
        assertTrue(state.isPathHidden(childPath))
        state.undo()
        val orig = (state.preset.layers[0] as GroupLayer).children[0] as ShapeLayer
        assertEquals(0.55f, orig.alpha, 0.001f)
    }
}
