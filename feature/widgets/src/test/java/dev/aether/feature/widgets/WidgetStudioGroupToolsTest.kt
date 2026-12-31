package dev.aether.feature.widgets

import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetPaletteSpec
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.ui.GroupRecolorScope
import dev.aether.feature.widgets.ui.WidgetStudioGroupTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStudioGroupToolsTest {

    private val samplePalette = WidgetPaletteSpec(
        name = "Test Light",
        active = mapOf(
            "low" to "#FFF5F5F5",
            "base" to "#FFEFEFEF",
            "ink" to "#FF1A1A1A",
            "muted" to "#FF5F5F5F",
            "primary" to "#FF1A1A1A",
            "on_pri" to "#FFFFFFFF"
        ),
        contrast = mapOf(
            "low" to "#FF161618",
            "base" to "#FF1E1E22",
            "ink" to "#FFF2F2F4",
            "muted" to "#FFA0A0A8",
            "primary" to "#FFF2F2F4",
            "on_pri" to "#FF161618"
        )
    )

    private fun presetWith(
        layers: List<dev.aether.feature.widgets.schema.WidgetLayer>,
        palette: WidgetPaletteSpec? = samplePalette
    ) = WidgetPreset(
        schemaVersion = 2,
        id = "test_widget",
        name = "Test Widget",
        canvas = CanvasSpec(width = 200f, height = 200f, cornerRadius = 24f),
        layers = layers,
        palette = palette
    )

    @Test
    fun resolveStudioPalette_metadataModeDedupsAndIncludesNeutrals() {
        val resolved = WidgetStudioGroupTools.resolveStudioPalette(presetWith(emptyList()))
        assertTrue(resolved.fromMetadata)
        assertTrue(resolved.theme.any { it.hex == "#1A1A1A" })
        assertTrue(resolved.contrast.any { it.hex == "#F2F2F4" })
        // White #FFFFFF is already in active.on_pri so neutrals must not duplicate it.
        assertFalse(resolved.neutrals.any { it.hex == "#FFFFFF" })
        assertTrue(resolved.neutrals.any { it.hex == "#989792" })
        assertTrue(resolved.neutrals.any { it.hex == "#000000" })
        assertTrue(resolved.secondary.isNotEmpty())
    }

    @Test
    fun resolveStudioPalette_legacyFallbackExtractsStaticLayerColors() {
        val legacy = presetWith(
            layers = listOf(
                ShapeLayer(x = 0f, y = 0f, width = 200f, height = 200f, fillColor = "#FF223344"),
                TextLayer(x = 10f, y = 10f, width = 100f, height = 30f, text = "Hi", color = "#FFEEDDCC"),
                ShapeLayer(x = 0f, y = 0f, width = 20f, height = 20f, fillColor = "\$if(nc(wifi)=1, #FF00FF00, #FF111111)\$")
            ),
            palette = null
        )
        val resolved = WidgetStudioGroupTools.resolveStudioPalette(legacy)
        assertFalse(resolved.fromMetadata)
        assertEquals(listOf("#223344", "#EEDDCC"), resolved.theme.map { it.hex })
        assertTrue(resolved.contrast.isEmpty())
        assertEquals(3, resolved.neutrals.size)
    }

    @Test
    fun recommendedRecolorScope_mixedGroupDefaultsToTextAndIcons() {
        val mixed = GroupLayer(
            name = "Card",
            x = 0f,
            y = 0f,
            width = 100f,
            height = 100f,
            children = listOf(
                ShapeLayer(x = 0f, y = 0f, width = 100f, height = 100f, fillColor = "#FF26262A"),
                TextLayer(x = 10f, y = 10f, width = 80f, height = 20f, text = "Wi-Fi", color = "#FFF2F2F4")
            )
        )
        assertEquals(GroupRecolorScope.TEXT_AND_ICONS, WidgetStudioGroupTools.recommendedRecolorScope(mixed))

        val pureIcons = GroupLayer(
            name = "Icons",
            x = 0f,
            y = 0f,
            width = 100f,
            height = 100f,
            children = listOf(
                PathLayer(x = 0f, y = 0f, width = 24f, height = 24f, pathData = "M0 0h10v10H0z", fillColor = "#FF1A1A1A"),
                TextLayer(x = 30f, y = 0f, width = 50f, height = 24f, text = "Label", color = "#FF1A1A1A")
            )
        )
        assertEquals(GroupRecolorScope.ALL, WidgetStudioGroupTools.recommendedRecolorScope(pureIcons))
    }

    @Test
    fun recolorGroupChildren_respectsScopeDynamicSkipAndRecursion() {
        val nested = GroupLayer(
            name = "Content",
            x = 0f,
            y = 0f,
            width = 200f,
            height = 200f,
            children = listOf(
                ShapeLayer(x = 0f, y = 0f, width = 90f, height = 90f, fillColor = "#FF222222", strokeColor = "#FF333333", strokeWidth = 2f),
                ShapeLayer(x = 100f, y = 0f, width = 90f, height = 90f, fillColor = "\$if(nc(wifi)=1, #FFF2F2F4, #FF26262A)\$"),
                GroupLayer(
                    name = "Icons",
                    x = 0f,
                    y = 0f,
                    width = 200f,
                    height = 200f,
                    children = listOf(
                        TextLayer(x = 10f, y = 10f, width = 80f, height = 20f, text = "Hello", color = "#FF111111"),
                        ImageLayer(x = 10f, y = 40f, width = 24f, height = 24f, src = "icon.png", tint = "#FF111111"),
                        TextLayer(x = 10f, y = 70f, width = 80f, height = 20f, text = "Hollow", color = "#00000000")
                    )
                )
            )
        )

        val textOnly = WidgetStudioGroupTools.recolorGroupChildren(
            group = nested,
            targetHex = "#FFABCDEF",
            strokeMode = false,
            scope = GroupRecolorScope.TEXT_AND_ICONS,
            skipDynamicFormulas = true
        )
        assertEquals(2, textOnly.updatedCount)
        assertEquals(0, textOnly.skippedDynamicCount)
        assertEquals("#FF222222", (textOnly.updatedGroup.children[0] as ShapeLayer).fillColor)
        val inner = textOnly.updatedGroup.children[2] as GroupLayer
        assertEquals("#FFABCDEF", (inner.children[0] as TextLayer).color)
        assertEquals("#FFABCDEF", (inner.children[1] as ImageLayer).tint)
        assertEquals("#00000000", (inner.children[2] as TextLayer).color)

        val allSkipDynamic = WidgetStudioGroupTools.recolorGroupChildren(
            group = nested,
            targetHex = "#FF999999",
            strokeMode = false,
            scope = GroupRecolorScope.SHAPES,
            skipDynamicFormulas = true
        )
        assertEquals(1, allSkipDynamic.updatedCount)
        assertEquals(1, allSkipDynamic.skippedDynamicCount)
        assertTrue((allSkipDynamic.updatedGroup.children[1] as ShapeLayer).fillColor!!.contains("nc(wifi)"))

        val allForceDynamic = WidgetStudioGroupTools.recolorGroupChildren(
            group = nested,
            targetHex = "#FF999999",
            strokeMode = false,
            scope = GroupRecolorScope.SHAPES,
            skipDynamicFormulas = false
        )
        assertEquals(2, allForceDynamic.updatedCount)
        assertEquals(0, allForceDynamic.skippedDynamicCount)
        assertEquals("#FF999999", (allForceDynamic.updatedGroup.children[1] as ShapeLayer).fillColor)

        val strokeOnly = WidgetStudioGroupTools.recolorGroupChildren(
            group = nested,
            targetHex = "#FFFFFFFF",
            strokeMode = true,
            scope = GroupRecolorScope.SHAPES,
            skipDynamicFormulas = true
        )
        assertEquals(1, strokeOnly.updatedCount)
        assertEquals("#FFFFFFFF", (strokeOnly.updatedGroup.children[0] as ShapeLayer).strokeColor)
    }

    @Test
    fun swapContrastOnPreset_flipsStaticAndFormulaHexesAndPaletteRoles() {
        val preset = presetWith(
            layers = listOf(
                ShapeLayer(x = 0f, y = 0f, width = 200f, height = 200f, fillColor = "#FFF5F5F5"),
                GroupLayer(
                    name = "Content",
                    x = 0f,
                    y = 0f,
                    width = 200f,
                    height = 200f,
                    children = listOf(
                        TextLayer(x = 10f, y = 10f, width = 100f, height = 20f, text = "Time", color = "#FF1A1A1A"),
                        ShapeLayer(
                            x = 10f,
                            y = 40f,
                            width = 60f,
                            height = 60f,
                            fillColor = "\$if(nc(wifi)=1, #FF1A1A1A, #FFEFEFEF)\$"
                        )
                    )
                )
            )
        )
        val (swapped, changes) = WidgetStudioGroupTools.swapContrastOnPreset(preset)
        assertEquals(3, changes)
        assertEquals("#FF161618", (swapped.layers[0] as ShapeLayer).fillColor)
        val content = swapped.layers[1] as GroupLayer
        assertEquals("#FFF2F2F4", (content.children[0] as TextLayer).color)
        assertEquals("\$if(nc(wifi)=1, #FFF2F2F4, #FF1E1E22)\$", (content.children[1] as ShapeLayer).fillColor)
        assertEquals("#FF161618", swapped.palette?.active?.get("low"))
        assertEquals("#FFF5F5F5", swapped.palette?.contrast?.get("low"))
    }

    @Test
    fun defaultExpandedGroupPaths_expandsContainerGroupsOneLevelOnly() {
        val layers = listOf(
            ShapeLayer(x = 0f, y = 0f, width = 200f, height = 200f, fillColor = "#FF161618"),
            GroupLayer(
                name = "Content",
                x = 0f,
                y = 0f,
                width = 200f,
                height = 200f,
                children = listOf(
                    GroupLayer(
                        name = "Clock Digits",
                        x = 0f,
                        y = 0f,
                        width = 200f,
                        height = 200f,
                        children = listOf(TextLayer(x = 0f, y = 0f, width = 50f, height = 20f, text = "12"))
                    )
                )
            )
        )
        assertEquals(setOf(listOf(1)), WidgetStudioGroupTools.defaultExpandedGroupPaths(layers))
        assertNull(WidgetStudioGroupTools.uniformGroupFillHex(GroupLayer("Empty", 0f, 0f, 10f, 10f)))
    }
}
