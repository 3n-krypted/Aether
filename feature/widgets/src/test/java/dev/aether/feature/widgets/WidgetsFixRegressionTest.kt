package dev.aether.feature.widgets

import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.ui.WidgetBuilderState
import dev.aether.feature.widgets.ui.pruneConfirmedGroupOverrides
import dev.aether.feature.widgets.ui.remapHiddenChildCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetsFixRegressionTest {

    @Test
    fun updateJsonTitleField_handlesEscapedQuotesAndBackslashes() {
        val raw = """{"schemaVersion":2,"name":"My \"Cool\" \\ Widget","layers":[]}"""
        val updated = WidgetRepository.updateJsonTitleField(raw, """Clean "V2" \ Card""")
        assertEquals(
            """{"schemaVersion":2,"name":"Clean \"V2\" \\ Card","layers":[]}""",
            updated
        )
    }

    @Test
    fun pruneConfirmedGroupOverrides_keepsPendingSiblingToggle() {
        val overlay = mapOf("GroupA" to true, "GroupB" to false)
        val persistedAfterA = mapOf("GroupA" to true, "GroupB" to true)

        val pruned = pruneConfirmedGroupOverrides(overlay, persistedAfterA)
        assertEquals(mapOf("GroupB" to false), pruned)

        val settled = mapOf("GroupA" to true, "GroupB" to false)
        assertTrue(pruneConfirmedGroupOverrides(pruned, settled).isEmpty())

        val unchanged = pruneConfirmedGroupOverrides(emptyMap(), settled)
        assertTrue(unchanged.isEmpty())

        val stillPending = mapOf("GroupB" to false)
        assertSame(stillPending, pruneConfirmedGroupOverrides(stillPending, mapOf("GroupB" to true)))
    }

    @Test
    fun remapHiddenChildCache_remapsPathsAndDropsInvalidOrRemoved() {
        val entries = mapOf(
            "0.1" to 0.4f,
            "1.0" to 0.7f,
            "1.2" to 0.8f,
            "2.0.1" to 0.6f,
            "bad.key" to 0.5f,
            "3" to 0.9f
        )

        val swappedRoots = remapHiddenChildCache(entries) { p ->
            when (p[0]) {
                0 -> listOf(1) + p.drop(1)
                1 -> listOf(0) + p.drop(1)
                else -> p
            }
        }
        assertEquals(
            mapOf(
                "1.1" to 0.4f,
                "0.0" to 0.7f,
                "0.2" to 0.8f,
                "2.0.1" to 0.6f
            ),
            swappedRoots
        )

        val droppedChild = remapHiddenChildCache(entries) { p ->
            if (p.size > 1 && p[0] == 1) {
                when {
                    p[1] == 0 -> null
                    p[1] > 0 -> listOf(1, p[1] - 1) + p.drop(2)
                    else -> p
                }
            } else {
                p
            }
        }
        assertEquals(
            mapOf(
                "0.1" to 0.4f,
                "1.1" to 0.8f,
                "2.0.1" to 0.6f
            ),
            droppedChild
        )
    }

    @Test
    fun builderState_hiddenChildAlphaFollowsRootAndSiblingReorders() {
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "p_hidden_child",
                name = "Hidden Child",
                canvas = CanvasSpec(width = 200f, height = 100f),
                layers = listOf(
                    ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 20f, height = 20f),
                    GroupLayer(
                        name = "Grp",
                        x = 10f,
                        y = 10f,
                        width = 100f,
                        height = 50f,
                        children = listOf(
                            TextLayer(x = 0f, y = 0f, width = 40f, height = 20f, text = "A", alpha = 0.42f),
                            TextLayer(x = 50f, y = 0f, width = 40f, height = 20f, text = "B", alpha = 0.85f)
                        )
                    )
                )
            )
        )

        // Hide child A (alpha 0.42 -> 0.0), then move root group down (1 -> 0) and swap child A up (0 -> 1).
        state.toggleVisibilityAtPath(listOf(1, 0))
        assertTrue(state.isPathHidden(listOf(1, 0)))

        state.moveLayerDown(1)
        assertTrue(state.isPathHidden(listOf(0, 0)))

        state.selectPath(listOf(0, 0))
        state.moveLayerUp(0)
        assertTrue(state.isPathHidden(listOf(0, 1)))

        // Restoring visibility at the new path must restore child A's original 0.42 alpha, not default 1.0.
        state.toggleVisibilityAtPath(listOf(0, 1))
        val grp = state.preset.layers[0] as GroupLayer
        val childA = grp.children[1] as TextLayer
        assertEquals(0.42f, childA.alpha, 0.001f)
    }
}
