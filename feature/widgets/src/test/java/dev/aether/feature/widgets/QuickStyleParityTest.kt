package dev.aether.feature.widgets

import android.graphics.Color
import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.engine.WidgetRenderTransform
import dev.aether.feature.widgets.engine.WidgetStyleApplier
import dev.aether.feature.widgets.model.WidgetAnchor
import dev.aether.feature.widgets.model.WidgetFontPreset
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.model.WidgetTextCasePreset
import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.GradientSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class QuickStyleParityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun hollowStrokeOnlyText_respectsTextColorOverride_standaloneAndInsideGroup() {
        val bundleDir = tempFolder.newFolder("hollow_bundle")
        val hollowStandalone = TextLayer(
            x = 10f, y = 10f, width = 120f, height = 40f,
            text = "HOLLOW",
            color = "#00000000",
            strokeColor = "#FFFFFFFF",
            strokeWidth = 2f
        )
        val groupWithSharedStroke = GroupLayer(
            name = "StrokeGroup",
            x = 0f, y = 50f, width = 150f, height = 50f,
            sharedStrokeColor = "#FFCCCCCC",
            sharedStrokeWidth = 2f,
            children = listOf(
                TextLayer(
                    x = 0f, y = 0f, width = 120f, height = 40f,
                    text = "OUTLINE",
                    color = "#00000000",
                    strokeColor = null,
                    strokeWidth = 2f
                ),
                ShapeLayer(
                    shape = "rect",
                    x = 125f, y = 0f, width = 20f, height = 20f,
                    fillColor = "#FF222222",
                    strokeColor = null,
                    strokeWidth = 2f
                )
            )
        )
        val preset = WidgetPreset(
            id = "p_hollow",
            name = "Hollow",
            canvas = CanvasSpec(width = 200f, height = 120f, backgroundColor = "#141416"),
            layers = listOf(hollowStandalone, groupWithSharedStroke)
        )
        val override = WidgetStyleOverride(textColorHex = "#30D158")

        val resolved = WidgetStyleApplier.resolveTextStyle(
            baseFillColor = Color.TRANSPARENT,
            hasFill = false,
            baseStrokeColor = Color.WHITE,
            hasStroke = true,
            layerAlpha = 1f,
            styleOverride = override,
            accentOverride = null,
            textColorOverride = Color.parseColor("#30D158")
        )
        assertNull(resolved.fillColor)
        assertEquals(Color.parseColor("#FF30D158"), resolved.strokeColor)

        val baked = QuickStyleBaker.bake(preset, override, bundleDir, stageCustomFont = false)
        val bakedStandalone = baked.preset.layers[0] as TextLayer
        assertEquals("#00000000", bakedStandalone.color)
        assertEquals("#30D158", bakedStandalone.strokeColor)

        val bakedGroup = baked.preset.layers[1] as GroupLayer
        assertNull("sharedStrokeColor should be pushed down", bakedGroup.sharedStrokeColor)
        val bakedChildText = bakedGroup.children[0] as TextLayer
        val bakedChildShape = bakedGroup.children[1] as ShapeLayer
        assertEquals("#30D158", bakedChildText.strokeColor)
        assertEquals("#FFCCCCCC", bakedChildShape.strokeColor)
    }

    @Test
    fun neutralProgressTokenRingAndBar_receiveAccentWithMinAlpha() {
        val bundleDir = tempFolder.newFolder("progress_bundle")
        val neutralArc = ShapeLayer(
            shape = "arc", x = 10f, y = 10f, width = 80f, height = 80f,
            strokeColor = "#80CCCCCC", strokeWidth = 8f, progressToken = "{{battery_pct}}"
        )
        val neutralBar = ShapeLayer(
            shape = "bar", x = 10f, y = 100f, width = 120f, height = 10f,
            fillColor = "#70DDDDDD", progressToken = "{{storage_pct}}"
        )
        val plainRect = ShapeLayer(
            shape = "rect", x = 10f, y = 120f, width = 120f, height = 20f,
            fillColor = "#80CCCCCC"
        )
        val preset = WidgetPreset(
            id = "p_prog", name = "Progress",
            canvas = CanvasSpec(width = 160f, height = 160f, backgroundColor = "#141416"),
            layers = listOf(neutralArc, neutralBar, plainRect)
        )
        val accent = "#FF6A2B"
        val baked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(accentHex = accent),
            bundleDir,
            stageCustomFont = false
        )
        val arcCol = WidgetStyleApplier.parseColorOrNull((baked.preset.layers[0] as ShapeLayer).strokeColor)!!
        val barCol = WidgetStyleApplier.parseColorOrNull((baked.preset.layers[1] as ShapeLayer).fillColor)!!
        val rectCol = WidgetStyleApplier.parseColorOrNull((baked.preset.layers[2] as ShapeLayer).fillColor)!!

        assertEquals(215, Color.alpha(arcCol))
        assertEquals(0xFF, Color.red(arcCol))
        assertEquals(0x6A, Color.green(arcCol))
        assertEquals(0x2B, Color.blue(arcCol))

        assertEquals(225, Color.alpha(barCol))
        assertEquals(0xFF, Color.red(barCol))

        // Neutral non-progress rect stays neutral
        assertEquals(Color.parseColor("#80CCCCCC"), rectCol)
    }

    @Test
    fun groupMixedChildren_withTextColorOverride_preservesShapeTintAndProtectsDarkGlyph() {
        val bundleDir = tempFolder.newFolder("group_mixed")
        val group = GroupLayer(
            name = "Mixed",
            x = 0f, y = 0f, width = 200f, height = 80f,
            tintColor = "#5AC8FA",
            children = listOf(
                ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 40f, height = 40f, fillColor = "#FF222222"),
                TextLayer(x = 50f, y = 0f, width = 80f, height = 24f, text = "Title", color = "#FFFFFFFF"),
                TextLayer(x = 50f, y = 30f, width = 80f, height = 20f, text = "Btn", color = "#FF111111")
            )
        )
        val preset = WidgetPreset(
            id = "p_mixed", name = "Mixed",
            canvas = CanvasSpec(width = 200f, height = 80f, backgroundColor = "#141416"),
            layers = listOf(group)
        )
        val baked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(textColorHex = "#E5B567", accentHex = "#30D158"),
            bundleDir,
            stageCustomFont = false
        )
        val bakedGroup = baked.preset.layers[0] as GroupLayer
        assertNull(bakedGroup.tintColor)
        assertEquals("#30D158", (bakedGroup.children[0] as ShapeLayer).fillColor)
        assertEquals("#E5B567", (bakedGroup.children[1] as TextLayer).color)
        assertEquals("#FF111111", (bakedGroup.children[2] as TextLayer).color)
    }

    @Test
    fun outerBackdropAndBorderPredicates_handleTransparentShorthandAndRgba() {
        val transparentBorder = ShapeLayer(
            shape = "rect", x = 1f, y = 1f, width = 198f, height = 98f,
            fillColor = "transparent", strokeColor = "rgba(255,255,255,0.4)", strokeWidth = 2f
        )
        val shortArgbBorder = ShapeLayer(
            shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f,
            fillColor = "#0FFF", strokeColor = "#8FFF", strokeWidth = 1.5f
        )
        val solidBackdrop = ShapeLayer(
            shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f,
            fillColor = "#F112"
        )
        val circleBackdrop = ShapeLayer(
            shape = "circle", x = 0f, y = 0f, width = 180f, height = 180f,
            fillColor = "#FF18181A"
        )

        assertTrue(WidgetStyleApplier.isOuterFrameBorder(transparentBorder, 200f, 100f))
        assertTrue(WidgetStyleApplier.isOuterFrameBorder(shortArgbBorder, 200f, 100f))
        assertFalse(WidgetStyleApplier.isOuterFrameBorder(solidBackdrop, 200f, 100f))
        assertTrue(WidgetStyleApplier.isOuterBackdrop(solidBackdrop, 200f, 100f))
        assertTrue(WidgetStyleApplier.isFullCircleBackdrop(circleBackdrop, 200f, 200f))

        // Scrim over media (after non-backdrop content) must NOT be treated as backdrop during bake
        val bundleDir = tempFolder.newFolder("scrim_bundle")
        val preset = WidgetPreset(
            id = "p_scrim", name = "Scrim",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#141416"),
            layers = listOf(
                ImageLayer(x = 0f, y = 0f, width = 200f, height = 100f, src = "photos/cover.jpg"),
                ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f, fillColor = "#66000000")
            )
        )
        val baked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(surfacePreset = WidgetSurfacePreset.AMOLED, backgroundOpacity = 1f),
            bundleDir,
            stageCustomFont = false
        )
        assertEquals("#66000000", (baked.preset.layers[1] as ShapeLayer).fillColor)
    }

    @Test
    fun amoledPlusTint_bakesTwoStopGradientMatchingStyleApplier() {
        val bundleDir = tempFolder.newFolder("amoled_tint")
        val tintHex = "#161B22"
        val tintInt = Color.parseColor(tintHex)
        val expected = WidgetStyleApplier.resolveEffectiveCanvasSurface(
            presetBgColor = Color.parseColor("#141416"),
            presetBgGradient = null,
            surfacePreset = WidgetSurfacePreset.AMOLED,
            surfaceTint = tintInt,
            bgOpacity = 1f
        )!!
        assertNotNull(expected.backgroundGradient)
        assertEquals(2, expected.backgroundGradient!!.colors.size)

        val preset = WidgetPreset(
            id = "p_amoled", name = "AMOLED",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#141416"),
            layers = emptyList()
        )
        val baked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(surfacePreset = WidgetSurfacePreset.AMOLED, surfaceTintHex = tintHex),
            bundleDir,
            stageCustomFont = false
        )
        assertEquals(expected.backgroundGradient, baked.preset.canvas.backgroundGradient)
        assertEquals("#00000000", baked.preset.canvas.backgroundColor)
    }

    @Test
    fun backgroundOpacityZero_clearsGradientAndRemovesOuterBorder() {
        val bundleDir = tempFolder.newFolder("bg_zero")
        val preset = WidgetPreset(
            id = "p_bg0", name = "Clear",
            canvas = CanvasSpec(
                width = 200f, height = 100f,
                backgroundColor = "#FF141416",
                backgroundGradient = GradientSpec(colors = listOf("#FF222222", "#FF000000"))
            ),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f, fillColor = "#FF141416"),
                TextLayer(x = 10f, y = 10f, width = 80f, height = 24f, text = "Hello", color = "#FFFFFFFF"),
                ShapeLayer(shape = "rect", x = 0.75f, y = 0.75f, width = 198.5f, height = 98.5f, strokeColor = "#55FFFFFF", strokeWidth = 1.5f)
            )
        )
        val baked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(backgroundOpacity = 0f),
            bundleDir,
            stageCustomFont = false
        )
        assertEquals("#00000000", baked.preset.canvas.backgroundColor)
        assertNull(baked.preset.canvas.backgroundGradient)
        assertEquals(2, baked.preset.layers.size)
        val bakedBackdrop = baked.preset.layers[0] as ShapeLayer
        assertEquals("#00000000", bakedBackdrop.fillColor)
        assertNull(bakedBackdrop.fillGradient)
        assertEquals(0f, bakedBackdrop.alpha, 0.001f)
        assertEquals(1, baked.layerIndexMap[1])
        assertNull(baked.layerIndexMap[2])
    }

    @Test
    fun fontPresets_monoToSans_light_andCustomBoldPreserved() {
        val bundleDir = tempFolder.newFolder("fonts_bundle")
        val fontSrc = File(tempFolder.newFolder("src_fonts"), "InterBold.ttf").apply {
            writeBytes(byteArrayOf(0, 1, 2, 3, 4))
        }
        val preset = WidgetPreset(
            id = "p_font", name = "Fonts",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#141416"),
            layers = listOf(
                TextLayer(x = 0f, y = 0f, width = 100f, height = 30f, text = "A", fontWeight = "bold"),
                TextLayer(x = 0f, y = 30f, width = 100f, height = 30f, text = "B", fontWeight = "normal")
            )
        )

        val monoBaked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(fontPreset = WidgetFontPreset.MONO),
            bundleDir,
            stageCustomFont = false
        )
        assertEquals("mono-bold", (monoBaked.preset.layers[0] as TextLayer).fontWeight)
        assertEquals("mono", (monoBaked.preset.layers[1] as TextLayer).fontWeight)

        val sansFromMono = QuickStyleBaker.bake(
            monoBaked.preset,
            WidgetStyleOverride(fontPreset = WidgetFontPreset.SANS),
            bundleDir,
            stageCustomFont = false
        )
        assertEquals("bold", (sansFromMono.preset.layers[0] as TextLayer).fontWeight)
        assertEquals("normal", (sansFromMono.preset.layers[1] as TextLayer).fontWeight)

        val lightBaked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(fontPreset = WidgetFontPreset.LIGHT),
            bundleDir,
            stageCustomFont = false
        )
        assertEquals("light", (lightBaked.preset.layers[0] as TextLayer).fontWeight)
        assertEquals("thin", (lightBaked.preset.layers[1] as TextLayer).fontWeight)

        val customBaked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(
                fontPreset = WidgetFontPreset.CUSTOM,
                customFontPath = fontSrc.absolutePath,
                customFontName = "Inter Bold",
                textCasePreset = WidgetTextCasePreset.UPPER
            ),
            bundleDir,
            stageCustomFont = true
        )
        assertTrue(customBaked.bakedCustomFont)
        assertNotNull(customBaked.stagedFontRelPath)
        assertNotNull(customBaked.stagedFontFinalRelPath)
        val customBoldLayer = customBaked.preset.layers[0] as TextLayer
        assertEquals("bold", customBoldLayer.fontWeight)
        assertEquals(customBaked.stagedFontRelPath, customBoldLayer.font)
        assertTrue(customBoldLayer.uppercase)
    }

    @Test
    fun borderInset_hoistAndDelete_updatesGeometryAndLayerIndexMap() {
        val bundleDir = tempFolder.newFolder("border_bundle")
        val preset = WidgetPreset(
            id = "p_border", name = "Border",
            canvas = CanvasSpec(width = 200f, height = 100f, cornerRadius = 24f, backgroundColor = "#141416"),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f, strokeColor = "#44FFFFFF", strokeWidth = 1f),
                TextLayer(x = 10f, y = 10f, width = 80f, height = 24f, text = "Card", color = "#FFFFFFFF")
            )
        )
        val baked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(borderWidthDp = 3f, borderColorHex = "#E5B567", borderOpacity = 0.5f),
            bundleDir,
            stageCustomFont = false
        )
        assertEquals(2, baked.preset.layers.size)
        // Old index 1 (text) moves to 0; old index 0 (border) hoisted to 1.
        assertEquals(1, baked.layerIndexMap[0])
        assertEquals(0, baked.layerIndexMap[1])
        val topBorder = baked.preset.layers[1] as ShapeLayer
        assertEquals(1.5f, topBorder.x, 0.001f)
        assertEquals(1.5f, topBorder.y, 0.001f)
        assertEquals(197f, topBorder.width, 0.001f)
        assertEquals(97f, topBorder.height, 0.001f)
        assertEquals(22.5f, topBorder.cornerRadius, 0.001f)
        assertEquals(3f, topBorder.strokeWidth, 0.001f)

        val deleted = QuickStyleBaker.bake(
            baked.preset,
            WidgetStyleOverride(borderWidthDp = 0f),
            bundleDir,
            stageCustomFont = false
        )
        assertEquals(1, deleted.preset.layers.size)
        assertTrue(deleted.preset.layers[0] is TextLayer)
        assertEquals(0, deleted.layerIndexMap[0])
        assertNull(deleted.layerIndexMap[1])
    }

    @Test
    fun albumArtAndPhotos_protectedFromTextOpacity_whileDynamicGlyphDimsAndTints() {
        val bundleDir = tempFolder.newFolder("media_bundle")
        val preset = WidgetPreset(
            id = "p_media", name = "Media",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#141416"),
            layers = listOf(
                ImageLayer(x = 8f, y = 8f, width = 64f, height = 64f, src = "{{media_art}}", alpha = 1f),
                ImageLayer(x = 80f, y = 8f, width = 64f, height = 64f, src = "images/photo.jpg", alpha = 1f),
                ImageLayer(x = 152f, y = 8f, width = 32f, height = 32f, src = "{{weather_icon}}", alpha = 1f)
            )
        )
        val baked = QuickStyleBaker.bake(
            preset,
            WidgetStyleOverride(textOpacity = 0.4f, textColorHex = "#5AC8FA"),
            bundleDir,
            stageCustomFont = false
        )
        val art = baked.preset.layers[0] as ImageLayer
        val photo = baked.preset.layers[1] as ImageLayer
        val glyph = baked.preset.layers[2] as ImageLayer
        assertEquals(1f, art.alpha, 0.001f)
        assertNull(art.tint)
        assertEquals(1f, photo.alpha, 0.001f)
        assertNull(photo.tint)
        assertEquals(0.4f, glyph.alpha, 0.001f)
        assertEquals("#5AC8FA", glyph.tint)
    }

    @Test
    fun renderTransform_roundTripsVirtualAndOutputCoords() {
        val preset = WidgetPreset(
            id = "p_rt", name = "RT",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#00000000"),
            layers = listOf(TextLayer(x = 20f, y = 20f, width = 100f, height = 40f, text = "Freeform"))
        )
        val ov = WidgetStyleOverride(
            contentScale = 1.25f,
            anchor = WidgetAnchor.BOTTOM_RIGHT,
            offsetX = -0.05f,
            offsetY = 0.04f
        )
        val rt = WidgetRenderTransform.compute(preset, 800, 400, ov, fillTargetBounds = true)
        val (ox, oy) = rt.virtualToOutput(42f, 37f)
        val (vx, vy) = rt.outputToVirtual(ox, oy)
        assertEquals(42f, vx, 0.01f)
        assertEquals(37f, vy, 0.01f)

        // Framed inner-zoom widget
        val framed = preset.copy(canvas = preset.canvas.copy(backgroundColor = "#FF141416"))
        val rtFramed = WidgetRenderTransform.compute(framed, 800, 400, ov.copy(contentScale = 1.4f), fillTargetBounds = false)
        assertTrue(rtFramed.innerZoom > 1.3f)
        val (fx, fy) = rtFramed.virtualToOutput(100f, 50f)
        val (rvx, rvy) = rtFramed.outputToVirtual(fx, fy)
        assertEquals(100f, rvx, 0.01f)
        assertEquals(50f, rvy, 0.01f)
    }

    @Test
    fun overrideFlags_ignoreDeprecatedTextContrast_andKeepClockPreferenceQuickStyleOnly() {
        val contrastOnly = WidgetStyleOverride(textContrast = 1.6f)
        assertFalse(contrastOnly.hasBakeableVisualOverride())
        assertFalse(contrastOnly.hasAnyVisualOverride())

        val clockOnly = WidgetStyleOverride(use12HourClock = true)
        assertFalse(clockOnly.hasBakeableVisualOverride())
        assertTrue(clockOnly.hasAnyVisualOverride())
    }

    @Test
    fun resolveExpandedCardBounds_expandsRectCardsAndPreservesFullPill() {
        val cardLayer = ShapeLayer(
            shape = "rect", x = 0f, y = 0f, width = 200f, height = 200f,
            cornerRadius = 28f, fillColor = "#FF1B1B1B"
        )
        val cardPreset = WidgetPreset(
            id = "mm_2x2", name = "Battery",
            canvas = CanvasSpec(width = 200f, height = 200f, cornerRadius = 28f, backgroundColor = "#00000000"),
            layers = listOf(cardLayer)
        )
        val ov = WidgetStyleOverride()
        val rt2x2 = WidgetRenderTransform.compute(cardPreset, 357, 390, ov, fillTargetBounds = true)
        val expanded2x2 = WidgetStyleApplier.resolveExpandedCardBounds(
            preset = cardPreset,
            firstVisibleLayer = cardLayer,
            transform = rt2x2,
            styleOverride = ov,
            fillTargetBounds = true,
            effectiveCornerRadius = 28f,
            hasVisibleFirstRectFill = true
        )
        assertNotNull(expanded2x2)
        expanded2x2!!
        assertEquals(0f, rt2x2.drawLeft + expanded2x2.left * rt2x2.boxScale, 0.05f)
        assertEquals(0f, rt2x2.drawTop + expanded2x2.top * rt2x2.boxScale, 0.05f)
        assertEquals(357f, rt2x2.drawLeft + expanded2x2.right * rt2x2.boxScale, 0.05f)
        assertEquals(390f, rt2x2.drawTop + expanded2x2.bottom * rt2x2.boxScale, 0.05f)
        assertEquals(28f, expanded2x2.cornerRadius, 0.05f)

        val pillLayer = ShapeLayer(
            shape = "rect", x = 0f, y = 0f, width = 460f, height = 100f,
            cornerRadius = 50f, fillColor = "#FF1B1B1B"
        )
        val pillPreset = WidgetPreset(
            id = "mm_4x1_pill", name = "Media",
            canvas = CanvasSpec(width = 460f, height = 100f, cornerRadius = 50f, backgroundColor = "#00000000"),
            layers = listOf(pillLayer)
        )
        val rt4x1 = WidgetRenderTransform.compute(pillPreset, 776, 176, ov, fillTargetBounds = true)
        val expandedPill = WidgetStyleApplier.resolveExpandedCardBounds(
            preset = pillPreset,
            firstVisibleLayer = pillLayer,
            transform = rt4x1,
            styleOverride = ov,
            fillTargetBounds = true,
            effectiveCornerRadius = 50f,
            hasVisibleFirstRectFill = true
        )
        assertNotNull(expandedPill)
        expandedPill!!
        val expectedHalf = (expandedPill.bottom - expandedPill.top) * 0.5f
        assertEquals(expectedHalf, expandedPill.cornerRadius, 0.05f)
    }

    @Test
    fun resolveExpandedCardBounds_skipsExpressivePathsAndManualPlacementOverrides() {
        val expressiveLayer = PathLayer(
            x = 0f, y = 0f, width = 200f, height = 200f,
            viewportWidth = 200f, viewportHeight = 200f,
            pathData = "M0,0 L200,0 L200,200 Z", fillColor = "#FF1F1F1F"
        )
        val expressivePreset = WidgetPreset(
            id = "mm_clover", name = "Clover",
            canvas = CanvasSpec(width = 200f, height = 200f, cornerRadius = 28f, backgroundColor = "#00000000"),
            layers = listOf(expressiveLayer)
        )
        val ov = WidgetStyleOverride()
        val rtClover = WidgetRenderTransform.compute(expressivePreset, 357, 390, ov, fillTargetBounds = true)
        assertNull(
            WidgetStyleApplier.resolveExpandedCardBounds(
                preset = expressivePreset,
                firstVisibleLayer = expressiveLayer,
                transform = rtClover,
                styleOverride = ov,
                fillTargetBounds = true,
                effectiveCornerRadius = 28f,
                hasVisibleFirstRectFill = true
            )
        )

        val cardLayer = ShapeLayer(
            shape = "rect", x = 0f, y = 0f, width = 200f, height = 200f,
            cornerRadius = 28f, fillColor = "#FF1B1B1B"
        )
        val cardPreset = WidgetPreset(
            id = "mm_card", name = "Card",
            canvas = CanvasSpec(width = 200f, height = 200f, cornerRadius = 28f, backgroundColor = "#00000000"),
            layers = listOf(cardLayer)
        )
        val rtZoom = WidgetRenderTransform.compute(cardPreset, 357, 390, ov.copy(contentScale = 0.9f), fillTargetBounds = true)
        assertNull(
            WidgetStyleApplier.resolveExpandedCardBounds(
                cardPreset, cardLayer, rtZoom, ov.copy(contentScale = 0.9f),
                fillTargetBounds = true, effectiveCornerRadius = 28f, hasVisibleFirstRectFill = true
            )
        )
        val rtAnchor = WidgetRenderTransform.compute(cardPreset, 357, 390, ov.copy(anchor = WidgetAnchor.TOP_LEFT), fillTargetBounds = true)
        assertNull(
            WidgetStyleApplier.resolveExpandedCardBounds(
                cardPreset, cardLayer, rtAnchor, ov.copy(anchor = WidgetAnchor.TOP_LEFT),
                fillTargetBounds = true, effectiveCornerRadius = 28f, hasVisibleFirstRectFill = true
            )
        )
        val rtBase = WidgetRenderTransform.compute(cardPreset, 357, 390, ov, fillTargetBounds = true)
        assertNull(
            WidgetStyleApplier.resolveExpandedCardBounds(
                cardPreset, cardLayer, rtBase, ov,
                fillTargetBounds = false, effectiveCornerRadius = 28f, hasVisibleFirstRectFill = true
            )
        )
        assertNull(
            WidgetStyleApplier.resolveExpandedCardBounds(
                cardPreset, cardLayer, rtBase, ov,
                fillTargetBounds = true, effectiveCornerRadius = 28f, firstLayerRotationDeg = 5f, hasVisibleFirstRectFill = true
            )
        )
        assertNull(
            WidgetStyleApplier.resolveExpandedCardBounds(
                cardPreset, cardLayer.copy(fillImage = "bg.png"), rtBase, ov,
                fillTargetBounds = true, effectiveCornerRadius = 28f, hasVisibleFirstRectFill = true
            )
        )
        assertNull(
            WidgetStyleApplier.resolveExpandedCardBounds(
                cardPreset, cardLayer, rtBase, ov,
                fillTargetBounds = true, effectiveCornerRadius = 28f, hasVisibleFirstRectFill = false
            )
        )
    }
}
