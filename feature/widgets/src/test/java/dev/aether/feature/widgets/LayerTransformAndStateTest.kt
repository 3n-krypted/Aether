package dev.aether.feature.widgets

import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.ShadowSpec
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.TouchZone
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.ui.BuilderAnchor9
import dev.aether.feature.widgets.ui.BuilderBlockKind
import dev.aether.feature.widgets.ui.LayerAlignMode
import dev.aether.feature.widgets.ui.LayerBounds
import dev.aether.feature.widgets.ui.LayerTransformEngine
import dev.aether.feature.widgets.ui.TransformTarget
import dev.aether.feature.widgets.ui.WidgetBuilderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class LayerTransformAndStateTest {

    @Test
    fun agendaCardPill_andAnalogClockHands_keepThinDimensionsOnResizeAndScale() {
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "p_thin",
                name = "Thin",
                canvas = CanvasSpec(width = 300f, height = 200f, backgroundColor = "#141416")
            )
        )

        state.addPresetBlock(BuilderBlockKind.AGENDA_CARD)
        val agendaBase = state.captureTransformBaseline(TransformTarget.Single(listOf(0)))!!
        val agendaInitialPill = (state.selectedLayer as GroupLayer).children[1] as ShapeLayer
        assertEquals(4f, agendaInitialPill.width, 0.001f)

        state.resizeTargetFromBaseline(
            baseline = agendaBase,
            newBounds = LayerBounds(agendaBase.bounds.x, agendaBase.bounds.y, agendaBase.bounds.width * 1.1f, agendaBase.bounds.height * 1.1f),
            aspectLocked = true
        )
        val agendaPillAfter = (state.selectedLayer as GroupLayer).children[1] as ShapeLayer
        assertTrue("AGENDA_CARD pill must stay thin (~4.5f), got ${agendaPillAfter.width}", agendaPillAfter.width <= 5f)

        state.addPresetBlock(BuilderBlockKind.ANALOG_CLOCK)
        val clockIdx = state.selectedLayerIndex!!
        val clockBase = state.captureTransformBaseline(TransformTarget.Single(listOf(clockIdx)))!!
        val initialHour = (state.selectedLayer as GroupLayer).children[1] as ShapeLayer
        val initialMin = (state.selectedLayer as GroupLayer).children[2] as ShapeLayer
        assertTrue(initialHour.width in 2f..5f)
        assertTrue(initialMin.width in 1.5f..4.5f)

        state.scaleTargetFromBaseline(clockBase, 1.0f)
        val scaledClockBase = state.captureTransformBaseline(TransformTarget.Single(listOf(clockIdx)))!!
        state.scaleTargetFromBaseline(scaledClockBase, 1.1f)
        val hourAfter = (state.selectedLayer as GroupLayer).children[1] as ShapeLayer
        val minAfter = (state.selectedLayer as GroupLayer).children[2] as ShapeLayer
        assertTrue("Hour hand inflated: ${hourAfter.width}", hourAfter.width < 6f)
        assertTrue("Min hand inflated: ${minAfter.width}", minAfter.width < 5.5f)
    }

    @Test
    fun zeroWidthVerticalLine_staysZeroWidthOnScaleAndResize() {
        val vLine = ShapeLayer(shape = "line", x = 50f, y = 20f, width = 0f, height = 80f, strokeColor = "#FFFFFFFF", strokeWidth = 2f)
        val preset = WidgetPreset(
            id = "p_vline", name = "VLine",
            canvas = CanvasSpec(width = 200f, height = 120f, backgroundColor = "#141416"),
            layers = listOf(vLine)
        )
        val base = LayerTransformEngine.captureBaseline(preset, TransformTarget.Single(listOf(0)))!!
        val scaled = LayerTransformEngine.scaleFromBaseline(base, 1.5f)
        val scaledLine = scaled.layers[0] as ShapeLayer
        assertEquals(0f, scaledLine.width, 0.001f)
        assertEquals(120f, scaledLine.height, 0.001f)
    }

    @Test
    fun scaleLayerProperties_scalesCurveBlurDashShadowSpacingAndSharedStroke() {
        val group = GroupLayer(
            name = "Styled",
            x = 10f, y = 10f, width = 100f, height = 80f,
            spacing = 6f,
            sharedStrokeWidth = 2f,
            children = listOf(
                TextLayer(
                    x = 0f, y = 0f, width = 80f, height = 30f,
                    text = "Arc", fontSize = 16f, curveRadius = -40f,
                    shadow = ShadowSpec(radius = 4f, dx = 2f, dy = 2f)
                ),
                ImageLayer(
                    x = 0f, y = 36f, width = 40f, height = 40f,
                    src = "images/a.png", cornerRadius = 8f, blurRadius = 6f
                ),
                ShapeLayer(
                    shape = "rect", x = 44f, y = 36f, width = 40f, height = 40f,
                    strokeWidth = 2f, strokeDash = 4f, strokeDashGap = 2f, fillImageBlur = 4f
                )
            )
        )
        val scaled = LayerTransformEngine.scaleSingleLayerFromBaseline(group, 2f) as GroupLayer
        assertEquals(12f, scaled.spacing, 0.001f)
        assertEquals(4f, scaled.sharedStrokeWidth!!, 0.001f)

        val t = scaled.children[0] as TextLayer
        assertEquals(32f, t.fontSize, 0.001f)
        assertEquals(-80f, t.curveRadius, 0.001f)
        assertEquals(8f, t.shadow!!.radius, 0.001f)

        val img = scaled.children[1] as ImageLayer
        assertEquals(16f, img.cornerRadius, 0.001f)
        assertEquals(12f, img.blurRadius, 0.001f)

        val shape = scaled.children[2] as ShapeLayer
        assertEquals(4f, shape.strokeWidth, 0.001f)
        assertEquals(8f, shape.strokeDash, 0.001f)
        assertEquals(4f, shape.strokeDashGap, 0.001f)
        assertEquals(8f, shape.fillImageBlur, 0.001f)
    }

    @Test
    fun aspectLockedResize_pinsOppositeCorner_evenAtMinClamp() {
        val preset = WidgetPreset(
            id = "p_anchor", name = "Anchor",
            canvas = CanvasSpec(width = 300f, height = 200f, backgroundColor = "#141416"),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 100f, y = 60f, width = 100f, height = 50f, fillColor = "#FFFFFFFF")
            )
        )
        val base = LayerTransformEngine.captureBaseline(preset, TransformTarget.Single(listOf(0)))!!
        // Drag TOP_LEFT inward past minimum bounds: bottom-right (200, 110) must stay pinned!
        val resizedTL = LayerTransformEngine.resizeFromBaseline(
            baseline = base,
            newBounds = LayerBounds(195f, 105f, 5f, 5f),
            aspectLocked = true,
            anchorRatioX = 1f,
            anchorRatioY = 1f
        ).layers[0] as ShapeLayer
        assertEquals(200f, resizedTL.x + resizedTL.width, 0.5f)
        assertEquals(110f, resizedTL.y + resizedTL.height, 0.5f)

        // Drag BOTTOM_RIGHT inward: top-left (100, 60) must stay pinned!
        val resizedBR = LayerTransformEngine.resizeFromBaseline(
            baseline = base,
            newBounds = LayerBounds(100f, 60f, 5f, 5f),
            aspectLocked = true,
            anchorRatioX = 0f,
            anchorRatioY = 0f
        ).layers[0] as ShapeLayer
        assertEquals(100f, resizedBR.x, 0.5f)
        assertEquals(60f, resizedBR.y, 0.5f)
    }

    @Test
    fun baselineTransforms_haveZeroRepeatedDrift() {
        val preset = WidgetPreset(
            id = "p_drift", name = "Drift",
            canvas = CanvasSpec(width = 300f, height = 200f, backgroundColor = "#141416"),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 40f, y = 40f, width = 80f, height = 40f, fillColor = "#FFFFFFFF")
            )
        )
        val base = LayerTransformEngine.captureBaseline(preset, TransformTarget.Single(listOf(0)))!!
        var latest = preset
        for (factor in listOf(0.5f, 1.7f, 0.3f, 2.3f, 1.0f)) {
            latest = LayerTransformEngine.scaleFromBaseline(base, factor)
        }
        val finalLayer = latest.layers[0]
        assertEquals(40f, finalLayer.x, 0.001f)
        assertEquals(40f, finalLayer.y, 0.001f)
        assertEquals(80f, finalLayer.width, 0.001f)
        assertEquals(40f, finalLayer.height, 0.001f)
    }

    @Test
    fun distributeWithNegativeGap_centersZeroGapWithoutInversion() {
        val preset = WidgetPreset(
            id = "p_dist", name = "Dist",
            canvas = CanvasSpec(width = 300f, height = 100f, backgroundColor = "#141416"),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 20f, y = 10f, width = 60f, height = 20f),
                ShapeLayer(shape = "rect", x = 40f, y = 10f, width = 60f, height = 20f),
                ShapeLayer(shape = "rect", x = 60f, y = 10f, width = 60f, height = 20f)
            )
        )
        val out = LayerTransformEngine.distribute(
            preset,
            TransformTarget.Multi(setOf(listOf(0), listOf(1), listOf(2))),
            horizontal = true
        )
        val xs = out.layers.map { it.x }
        // Span was 20..120 (mid = 70), total width = 180 -> packed centered at -20, 40, 100.
        assertEquals(-20f, xs[0], 0.5f)
        assertEquals(40f, xs[1], 0.5f)
        assertEquals(100f, xs[2], 0.5f)
    }

    @Test
    fun nestedUngroup_propagatesProperties_andWarnsOnRotationOrFlip() {
        val inner = GroupLayer(
            name = "Inner",
            x = 10f, y = 10f, width = 60f, height = 30f,
            alpha = 0.5f,
            blendMode = "multiply",
            tintColor = "#5AC8FA",
            visibleWhen = "\$battery > 10\$",
            locked = true,
            rotation = "15",
            flipX = true,
            children = listOf(
                TextLayer(x = 0f, y = 0f, width = 40f, height = 20f, text = "Hi", color = "#FFFFFFFF", alpha = 0.8f)
            )
        )
        val outer = GroupLayer(name = "Outer", x = 20f, y = 30f, width = 100f, height = 80f, children = listOf(inner))
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "p_ungroup", name = "Ungroup",
                canvas = CanvasSpec(width = 200f, height = 200f, backgroundColor = "#141416"),
                layers = listOf(outer)
            )
        )
        state.selectPath(listOf(0, 0))
        val blocked = state.ungroupSelectedLayerWithResult(allowDropLossyTransform = false)
        assertFalse(blocked.success)
        assertNotNull(blocked.warning)
        assertTrue(blocked.warning!!.hasRotation)
        assertTrue(blocked.warning!!.hasFlipX)
        assertFalse(blocked.warning!!.hasFlipY)

        val forced = state.ungroupSelectedLayerWithResult(allowDropLossyTransform = true)
        assertTrue(forced.success)
        val updatedOuter = state.preset.layers[0] as GroupLayer
        val childText = updatedOuter.children[0] as TextLayer
        assertEquals(0.4f, childText.alpha, 0.001f)
        assertEquals("#5AC8FA", childText.color)
        assertTrue(childText.locked)
        assertEquals("\$battery > 10\$", childText.visibleWhen)
    }

    @Test
    fun splitSelectedTextIntoGroup_stripsMaskLockedFlipAndSyncsTouchZone() {
        val textLayer = TextLayer(
            x = 20f, y = 30f, width = 120f, height = 40f,
            text = "12:34", fontSize = 24f, align = "center",
            maskMode = "clip", locked = true, flipX = true, flipY = true
        )
        val zone = TouchZone(id = "tz_1", x = 20f, y = 30f, width = 120f, height = 40f, action = RefreshAction)
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "p_split", name = "Split",
                canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#141416"),
                layers = listOf(textLayer),
                touchZones = listOf(zone)
            )
        )
        state.selectLayer(0)
        assertTrue(state.splitSelectedTextIntoGroup())
        val grp = state.preset.layers[0] as GroupLayer
        assertTrue(grp.locked)
        assertTrue(grp.flipX)
        assertTrue(grp.flipY)
        assertTrue(grp.children.size >= 2)
        for (child in grp.children.filterIsInstance<TextLayer>()) {
            assertEquals("none", child.maskMode)
            assertFalse(child.locked)
            assertFalse(child.flipX)
            assertFalse(child.flipY)
        }
        val syncedZone = state.preset.touchZones[0]
        assertEquals(grp.x, syncedZone.x, 0.001f)
        assertEquals(grp.width, syncedZone.width, 0.001f)
    }

    @Test
    fun selectAllContent_multiSelectShiftUndo_andTouchZoneSync() {
        val backdrop = ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f, fillColor = "#FF141416")
        val a = TextLayer(x = 10f, y = 10f, width = 50f, height = 20f, text = "A")
        val b = TextLayer(x = 70f, y = 10f, width = 50f, height = 20f, text = "B", locked = true)
        val c = ShapeLayer(shape = "rect", x = 130f, y = 10f, width = 40f, height = 20f, fillColor = "#FFFFFFFF")
        val border = ShapeLayer(shape = "rect", x = 1f, y = 1f, width = 198f, height = 98f, strokeColor = "#55FFFFFF", strokeWidth = 2f)
        val zoneA = TouchZone(id = "tz_a", x = 10f, y = 10f, width = 50f, height = 20f, action = RefreshAction)
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "p_multi", name = "Multi",
                canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#00000000"),
                layers = listOf(backdrop, a, b, c, border),
                touchZones = listOf(zoneA)
            )
        )

        state.selectAllContent()
        assertTrue(state.isMultiSelectMode)
        assertNull(state.selectedPath)
        assertEquals(setOf(1, 3), state.multiSelectedIndices)

        // Move index 1 up -> multiSelectedIndices shifts to {2, 3}
        state.moveLayerUp(1)
        assertEquals(setOf(2, 3), state.multiSelectedIndices)

        state.undo()
        assertEquals(setOf(1, 3), state.multiSelectedIndices)

        // AllContent anchor syncs touchZone linked to A
        state.clearMultiSelect()
        state.updateMultiSelectMode(false)
        state.anchorTarget(TransformTarget.AllContent, BuilderAnchor9.BOTTOM_RIGHT)
        val movedA = state.preset.layers[1]
        val movedZone = state.preset.touchZones[0]
        assertEquals(movedA.x, movedZone.x, 0.001f)
        assertEquals(movedA.y, movedZone.y, 0.001f)

        // Auto-stack child resize updates parent bounds and linked touch zone
        val autoGroup = GroupLayer(
            name = "Row", x = 10f, y = 10f, width = 80f, height = 20f,
            layoutMode = "row", spacing = 10f,
            children = listOf(
                ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 30f, height = 20f),
                ShapeLayer(shape = "rect", x = 40f, y = 0f, width = 40f, height = 20f)
            )
        )
        val autoState = WidgetBuilderState(
            WidgetPreset(
                id = "p_auto", name = "Auto",
                canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#141416"),
                layers = listOf(autoGroup),
                touchZones = listOf(TouchZone(id = "tz_g", x = 10f, y = 10f, width = 80f, height = 20f, action = RefreshAction))
            )
        )
        autoState.updateLayerBoundsAtPath(listOf(0, 0), 0f, 0f, 60f, 20f)
        val resizedGroup = autoState.preset.layers[0] as GroupLayer
        assertEquals(110f, resizedGroup.width, 0.001f)
        assertEquals(110f, autoState.preset.touchZones[0].width, 0.001f)

        // Select layer clears multi-select
        state.selectAllContent()
        state.selectLayer(1)
        assertTrue(state.multiSelectedIndices.isEmpty())
    }

    @Test
    fun phase3StateHelpers_aspectLockDefaults_batchActions_borderAndSurface() {
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "p_p3", name = "P3",
                canvas = CanvasSpec(width = 200f, height = 100f, cornerRadius = 24f, backgroundColor = "#FF141416"),
                layers = listOf(
                    ShapeLayer(shape = "rect", x = 10f, y = 10f, width = 40f, height = 20f),
                    ImageLayer(x = 60f, y = 10f, width = 40f, height = 40f, src = "images/a.png"),
                    PathLayer(x = 110f, y = 10f, width = 30f, height = 30f, pathData = "M0 0L10 10")
                )
            )
        )
        // Defaults: Shape=false, Image=true, Path=true, AllContent=true
        state.selectLayer(0)
        assertFalse(state.cornerAspectLocked)
        state.cornerAspectLocked = true
        assertTrue(state.cornerAspectLocked)
        state.selectLayer(1)
        assertTrue(state.cornerAspectLocked)
        state.selectLayer(2)
        assertTrue(state.cornerAspectLocked)
        state.selectLayer(null)
        assertTrue(state.cornerAspectLocked)

        // Surface & border controls
        state.applyCanvasSurfacePreset(WidgetSurfacePreset.FROSTED)
        assertEquals(WidgetSurfacePreset.FROSTED, state.detectCanvasSurfacePreset())
        assertNotNull(state.currentOuterBorderInfo())

        state.updateCanvasBorder(widthDp = 3f, colorHex = "#E5B567", opacity = 0.5f)
        val borderInfo = state.currentOuterBorderInfo()!!
        assertEquals(3f, borderInfo.strokeWidth, 0.001f)
        assertEquals("#E5B567", borderInfo.colorHex)

        state.updateCanvasCornerRadius(16f)
        val borderShape = state.preset.layers[borderInfo.layerIndex] as ShapeLayer
        assertEquals(14.5f, borderShape.cornerRadius, 0.001f)

        state.updateCanvasBorder(widthDp = 0f, colorHex = null, opacity = 0f)
        assertNull(state.currentOuterBorderInfo())

        // Batch duplicate, hide/show, delete
        state.selectAllContent()
        assertEquals(3, state.multiSelectedIndices.size)
        assertTrue(state.duplicateMultiSelected())
        assertEquals(6, state.preset.layers.size)
        assertTrue(state.toggleHideMultiSelected())
        assertTrue(state.areAllMultiSelectedHidden())
        assertTrue(state.toggleHideMultiSelected())
        assertFalse(state.areAllMultiSelectedHidden())
        assertTrue(state.deleteMultiSelected())
        assertEquals(3, state.preset.layers.size)
    }

    @Test
    fun alignMultiSelected_keepsSelectionWithinBounds() {
        val preset = WidgetPreset(
            id = "p_align", name = "Align",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#141416"),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 20f, y = 10f, width = 30f, height = 20f),
                ShapeLayer(shape = "rect", x = 80f, y = 40f, width = 50f, height = 20f)
            )
        )
        val aligned = LayerTransformEngine.align(
            preset,
            TransformTarget.Multi(setOf(listOf(0), listOf(1))),
            LayerAlignMode.RIGHT
        )
        assertEquals(100f, aligned.layers[0].x, 0.001f)
        assertEquals(80f, aligned.layers[1].x, 0.001f)
    }

    @Test
    fun rotatedSingleLayerResize_pinsOppositeCornerInWorldSpace() {
        fun rotateWorld(x: Float, y: Float, pivX: Float, pivY: Float, deg: Float): Pair<Float, Float> {
            val rad = deg * (PI / 180.0)
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            val dx = x - pivX
            val dy = y - pivY
            return (pivX + dx * c - dy * s) to (pivY + dx * s + dy * c)
        }

        for ((deg, pivX, pivY) in listOf(
            Triple("45", 0.5f, 0.5f),
            Triple("90", 0.5f, 0.5f),
            Triple("180", 0.5f, 0.5f),
            Triple("35", 0.5f, 1.0f)
        )) {
            val baseLayer = ShapeLayer(
                shape = "rect",
                x = 100f, y = 60f, width = 100f, height = 40f,
                rotation = deg, pivotX = pivX, pivotY = pivY
            )
            val preset = WidgetPreset(
                id = "p_rot_$deg", name = "Rot",
                canvas = CanvasSpec(width = 400f, height = 300f, backgroundColor = "#141416"),
                layers = listOf(baseLayer)
            )
            val base = LayerTransformEngine.captureBaseline(preset, TransformTarget.Single(listOf(0)))!!
            val oldPx = baseLayer.x + baseLayer.width * pivX
            val oldPy = baseLayer.y + baseLayer.height * pivY
            val degF = deg.toFloat()

            // Drag BOTTOM_RIGHT outward (free resize) -> TOP_LEFT (anchor 0, 0) stays pinned in world space
            val oldTL = rotateWorld(baseLayer.x, baseLayer.y, oldPx, oldPy, degF)
            val resizedBR = LayerTransformEngine.resizeFromBaseline(
                baseline = base,
                newBounds = LayerBounds(100f, 60f, 140f, 70f),
                aspectLocked = false,
                anchorRatioX = 0f,
                anchorRatioY = 0f
            ).layers[0] as ShapeLayer
            val newPxBR = resizedBR.x + resizedBR.width * pivX
            val newPyBR = resizedBR.y + resizedBR.height * pivY
            val newTL = rotateWorld(resizedBR.x, resizedBR.y, newPxBR, newPyBR, degF)
            assertEquals("rot=$deg BR TL.x", oldTL.first, newTL.first, 1.0f)
            assertEquals("rot=$deg BR TL.y", oldTL.second, newTL.second, 1.0f)

            // Drag TOP_LEFT inward past min clamp (aspect-locked) -> BOTTOM_RIGHT (anchor 1, 1) stays pinned
            val oldBR = rotateWorld(baseLayer.x + baseLayer.width, baseLayer.y + baseLayer.height, oldPx, oldPy, degF)
            val resizedTL = LayerTransformEngine.resizeFromBaseline(
                baseline = base,
                newBounds = LayerBounds(195f, 95f, 5f, 5f),
                aspectLocked = true,
                anchorRatioX = 1f,
                anchorRatioY = 1f
            ).layers[0] as ShapeLayer
            val newPxTL = resizedTL.x + resizedTL.width * pivX
            val newPyTL = resizedTL.y + resizedTL.height * pivY
            val newBR = rotateWorld(resizedTL.x + resizedTL.width, resizedTL.y + resizedTL.height, newPxTL, newPyTL, degF)
            assertEquals("rot=$deg TL BR.x", oldBR.first, newBR.first, 1.0f)
            assertEquals("rot=$deg TL BR.y", oldBR.second, newBR.second, 1.0f)
        }
    }

    @Test
    fun alignCenterAliases_andSingleMultiTargetHelpers_workAccurately() {
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "p_center", name = "Center",
                canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#FF141416"),
                layers = listOf(
                    ShapeLayer(shape = "rect", x = 10f, y = 5f, width = 40f, height = 20f),
                    GroupLayer(
                        name = "Loose",
                        x = 20f, y = 20f, width = 100f, height = 60f,
                        children = listOf(
                            ShapeLayer(shape = "rect", x = 10f, y = 10f, width = 30f, height = 20f)
                        )
                    )
                )
            )
        )
        // Regression test: previously "center" returned null from LayerAlignMode.fromKey
        state.selectLayer(0)
        state.alignSelectedLayerHorizontal("center")
        state.alignSelectedLayerVertical("center")
        assertEquals(80f, state.preset.layers[0].x, 0.001f)
        assertEquals(40f, state.preset.layers[0].y, 0.001f)

        // Single checked layer in multi-select mode uses activeTransformTarget path cleanly
        state.selectLayer(null)
        state.updateMultiSelectMode(true)
        state.toggleMultiSelect(1)
        val active = state.activeTransformTarget
        assertEquals(TransformTarget.Single(listOf(1)), active)
        state.updateLayerRotationAtPath(listOf(1), "30")
        assertEquals("30", (state.preset.layers[1] as GroupLayer).rotation)
        assertTrue(state.fitGroupBoundsAtPath(listOf(1)))
        val fitted = state.preset.layers[1] as GroupLayer
        assertEquals(30f, fitted.width, 0.001f)
        assertEquals(20f, fitted.height, 0.001f)
    }

    @Test
    fun duplicateMultiSelected_staysBelowTrailingBorder_andUpdateCanvasBorderDedupes() {
        val state = WidgetBuilderState(
            WidgetPreset(
                id = "p_border_dup", name = "BorderDup",
                canvas = CanvasSpec(width = 200f, height = 100f, cornerRadius = 20f, backgroundColor = "#FF141416"),
                layers = listOf(
                    ShapeLayer(shape = "rect", x = 0.5f, y = 0.5f, width = 199f, height = 99f, strokeColor = "#44FFFFFF", strokeWidth = 1f),
                    ShapeLayer(shape = "rect", x = 10f, y = 10f, width = 30f, height = 20f),
                    TextLayer(x = 50f, y = 10f, width = 40f, height = 20f, text = "Hi"),
                    ShapeLayer(shape = "rect", x = 0.75f, y = 0.75f, width = 198.5f, height = 98.5f, strokeColor = "#66FFFFFF", strokeWidth = 1.5f)
                )
            )
        )
        // Updating border deduplicates stale extra border at index 0
        state.updateCanvasBorder(widthDp = 2f, colorHex = "#E5B567", opacity = 0.5f)
        assertEquals(3, state.preset.layers.size)
        assertTrue(state.preset.layers.last().let { state.isOuterFrameBorderLayer(it) })
        assertEquals(2f, state.currentOuterBorderInfo()!!.strokeWidth, 0.001f)

        // Duplicating multiple content layers keeps copies BELOW trailing border
        state.updateMultiSelectMode(true)
        state.toggleMultiSelect(0)
        state.toggleMultiSelect(1)
        assertTrue(state.duplicateMultiSelected())
        assertEquals(5, state.preset.layers.size)
        assertTrue("Outer border must remain on top", state.isOuterFrameBorderLayer(state.preset.layers.last()))
        assertEquals(setOf(2, 3), state.multiSelectedIndices)

        // Transparent canvas with rect backdrop also adds surface rim on FROSTED
        val transRect = WidgetBuilderState(
            WidgetPreset(
                id = "p_trans_rect", name = "TransRect",
                canvas = CanvasSpec(width = 200f, height = 100f, cornerRadius = 20f, backgroundColor = "#00000000"),
                layers = listOf(
                    ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f, cornerRadius = 20f, fillColor = "#FF141416")
                )
            )
        )
        transRect.applyCanvasSurfacePreset(WidgetSurfacePreset.FROSTED)
        assertEquals(2, transRect.preset.layers.size)
        assertTrue(transRect.isOuterFrameBorderLayer(transRect.preset.layers[1]))
    }

    @Test
    fun recommendForCanvas_mapsLargeAndTallWidgetsTo4x4() {
        assertEquals(WidgetSlot.SLOT_2X2, WidgetSlot.recommendForCanvas(100f, 100f))
        assertEquals(WidgetSlot.SLOT_2X2, WidgetSlot.recommendForCanvas(200f, 200f))
        assertEquals(WidgetSlot.SLOT_2X1, WidgetSlot.recommendForCanvas(200f, 100f))
        assertEquals(WidgetSlot.SLOT_4X1, WidgetSlot.recommendForCanvas(400f, 100f))
        assertEquals(WidgetSlot.SLOT_4X2, WidgetSlot.recommendForCanvas(400f, 190f))
        assertEquals(WidgetSlot.SLOT_4X4, WidgetSlot.recommendForCanvas(400f, 300f))
        assertEquals(WidgetSlot.SLOT_4X4, WidgetSlot.recommendForCanvas(400f, 400f))
        assertEquals(WidgetSlot.SLOT_4X4, WidgetSlot.recommendForCanvas(400f, 500f))
        assertEquals(WidgetSlot.SLOT_4X4, WidgetSlot.recommendForCanvas(400f, 600f))
    }
}
