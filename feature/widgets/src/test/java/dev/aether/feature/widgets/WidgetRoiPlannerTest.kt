package dev.aether.feature.widgets

import android.graphics.RectF
import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import dev.aether.feature.widgets.engine.RoiFallbackReason
import dev.aether.feature.widgets.engine.RoiRect
import dev.aether.feature.widgets.engine.WidgetRenderTransform
import dev.aether.feature.widgets.engine.WidgetRoiPlanner
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRoiPlannerTest {

    private fun solidPixels(w: Int, h: Int, color: Int): IntArray = IntArray(w * h) { color }

    private fun fillRect(pixels: IntArray, w: Int, h: Int, l: Int, t: Int, r: Int, b: Int, color: Int) {
        for (y in t.coerceIn(0, h) until b.coerceIn(0, h)) {
            val row = y * w
            for (x in l.coerceIn(0, w) until r.coerceIn(0, w)) {
                pixels[row + x] = color
            }
        }
    }

    @Test
    fun boundedDimensionsNeverOvershootFor4x2And4x1() {
        val cases = listOf(
            1080 to 508, // 4x2 previous roundToInt overshoot: 592x279x4 = 660,672
            1440 to 356, // 4x1 previous roundToInt overshoot near 817x202x4 = 660,136
            1200 to 1200,
            2560 to 1280,
            1000 to 1000
        )
        for ((w, h) in cases) {
            val (bw, bh) = WidgetRoiPlanner.computeBoundedDimensions(w, h, RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES)
            val bytes = bw.toLong() * bh.toLong() * 4L
            assertTrue("Expected $bw x $bh ($bytes B) <= 660000 for $w x $h", bytes <= RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES)
        }
        val (w42, h42) = WidgetRoiPlanner.computeBoundedDimensions(1080, 508, RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES)
        assertEquals(592, w42)
        assertEquals(278, h42)
        assertTrue(w42.toLong() * h42.toLong() * 4L <= RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES)
    }

    @Test
    fun mediaDeckProducesTwoDisjointRoisWithButtonOnlyPulse() {
        val w = 800
        val h = 400
        val bg = 0xFF1B1B1Bu.toInt()
        val white = 0xFFFFFFFF.toInt()
        val gray = 0xFFABABABu.toInt()
        val from = solidPixels(w, h, bg)
        val to = solidPixels(w, h, bg)

        // Draw static white pill for play/pause (246..326, 126..174 scaled x2 -> 492..652, 252..348)
        fillRect(from, w, h, 492, 252, 652, 348, white)
        fillRect(to, w, h, 492, 252, 652, 348, white)
        // Draw changed glyph inside pill
        fillRect(from, w, h, 548, 276, 596, 324, 0xFF000000.toInt())
        fillRect(to, w, h, 556, 276, 588, 324, 0xFF000000.toInt())
        fillRect(to, w, h, 556, 290, 588, 310, white)

        // Draw changed media_state label far above (190..308, 24..48 scaled x2 -> 380..616, 48..96)
        // Use distinct "PAUSED" -> "NOW PLAYING" stroke segments (<= 10px gaps) so glyphs coalesce into one label ROI.
        for (gx in intArrayOf(446, 464, 482, 500, 518, 536)) {
            fillRect(from, w, h, gx, 62, gx + 10, 82, gray)
        }
        for (gx in intArrayOf(386, 404, 422, 452, 470, 488, 506, 524, 542, 560, 578, 596)) {
            fillRect(to, w, h, gx, 62, gx + 12, 82, 0xFFD0D0D0u.toInt())
        }

        val pillPx = RoiRect(492, 252, 652, 348)
        val prevPx = RoiRect(380, 252, 476, 348)
        val nextPx = RoiRect(668, 252, 764, 348)

        val plan = WidgetRoiPlanner.planRoiTransition(
            fromPixels = from,
            toPixels = to,
            width = w,
            height = h,
            sdkInt = 34,
            maxBytes = RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES,
            pulseScale = true,
            buttonRectPx = pillPx,
            avoidRectsForPulse = listOf(prevPx, nextPx)
        )
        assertTrue(plan.canUseRoi)
        assertEquals(2, plan.regions.size)
        val pulsed = plan.regions.filter { it.isPulseTarget }
        val nonPulsed = plan.regions.filterNot { it.isPulseTarget }
        assertEquals(1, pulsed.size)
        assertEquals(1, nonPulsed.size)
        // Pulsed ROI must cover the whole pill while stopping cleanly before prev (476) and next (668)
        assertTrue(pulsed[0].rect.left <= pillPx.left && pulsed[0].rect.left > prevPx.right)
        assertTrue(pulsed[0].rect.right >= pillPx.right && pulsed[0].rect.right < nextPx.left)
        assertTrue(plan.regions.sumOf { it.rect.byteCount } <= RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES)
    }

    @Test
    fun connectivityToggleProducesSingleNonPulsedRoi() {
        val w = 920
        val h = 200
        val from = solidPixels(w, h, 0xFF1B1B1Bu.toInt())
        val to = solidPixels(w, h, 0xFF1B1B1Bu.toInt())
        fillRect(from, w, h, 20, 20, 302, 180, 0xFF2A2A2Au.toInt())
        fillRect(to, w, h, 20, 20, 302, 180, 0xFFFFFFFF.toInt())

        val plan = WidgetRoiPlanner.planRoiTransition(
            fromPixels = from,
            toPixels = to,
            width = w,
            height = h,
            sdkInt = 35,
            maxBytes = RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES,
            pulseScale = false
        )
        assertTrue(plan.canUseRoi)
        assertEquals(1, plan.regions.size)
        assertFalse(plan.regions[0].isPulseTarget)
    }

    @Test
    fun fallsBackOnTooManyRegionsOverBudgetAndApiBelow31() {
        val w = 800
        val h = 400
        val bg = 0xFF101010u.toInt()
        val fg = 0xFFFFFFFFu.toInt()
        val from = solidPixels(w, h, bg)
        val to = solidPixels(w, h, bg)
        fillRect(to, w, h, 20, 20, 60, 60, fg)
        fillRect(to, w, h, 350, 20, 390, 60, fg)
        fillRect(to, w, h, 700, 300, 740, 340, fg)

        val tooMany = WidgetRoiPlanner.planRoiTransition(
            from, to, w, h, sdkInt = 34, maxBytes = 660_000, pulseScale = false
        )
        assertFalse(tooMany.canUseRoi)
        assertEquals(RoiFallbackReason.TOO_MANY_REGIONS, tooMany.fallbackReason)

        val api29 = WidgetRoiPlanner.planRoiTransition(
            from, to, w, h, sdkInt = 29, maxBytes = 660_000, pulseScale = false
        )
        assertFalse(api29.canUseRoi)
        assertEquals(RoiFallbackReason.API_BELOW_31, api29.fallbackReason)

        val bigTo = solidPixels(w, h, bg)
        fillRect(bigTo, w, h, 20, 20, 700, 350, fg)
        val overBudget = WidgetRoiPlanner.planRoiTransition(
            from, bigTo, w, h, sdkInt = 34, maxBytes = 660_000, pulseScale = false
        )
        assertFalse(overBudget.canUseRoi)
        assertEquals(RoiFallbackReason.OVER_BYTE_BUDGET, overBudget.fallbackReason)
    }

    @Test
    fun zeroDiffNextPrevTapPulsesButtonRectOnly() {
        val w = 800
        val h = 400
        val pixels = solidPixels(w, h, 0xFF1B1B1Bu.toInt())
        val nextBtn = RoiRect(668, 252, 764, 348)

        val withPulse = WidgetRoiPlanner.planRoiTransition(
            fromPixels = pixels,
            toPixels = pixels,
            width = w,
            height = h,
            sdkInt = 34,
            maxBytes = 660_000,
            pulseScale = true,
            buttonRectPx = nextBtn
        )
        assertTrue(withPulse.canUseRoi)
        assertEquals(1, withPulse.regions.size)
        assertTrue(withPulse.regions[0].isPulseTarget)

        val withoutPulse = WidgetRoiPlanner.planRoiTransition(
            fromPixels = pixels,
            toPixels = pixels,
            width = w,
            height = h,
            sdkInt = 34,
            maxBytes = 660_000,
            pulseScale = false
        )
        assertFalse(withoutPulse.canUseRoi)
        assertEquals(RoiFallbackReason.NO_CHANGE, withoutPulse.fallbackReason)
    }

    @Test
    fun resolveButtonRectMatchesRealMediaDeckPillOverShiftedTouchZone() {
        val preset = WidgetPreset(
            schemaVersion = 2,
            id = "test-media-deck",
            name = "Test Media Deck",
            author = "test",
            canvas = CanvasSpec(width = 400f, height = 200f, cornerRadius = 28f, backgroundColor = "#00000000"),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 400f, height = 200f, fillColor = "#FF1B1B1B"),
                ShapeLayer(shape = "circle", x = 190f, y = 126f, width = 48f, height = 48f, fillColor = "#FF2A2A2A"),
                ShapeLayer(shape = "rect", x = 246f, y = 126f, width = 80f, height = 48f, cornerRadius = 24f, fillColor = "#FFFFFFFF"),
                ShapeLayer(shape = "circle", x = 334f, y = 126f, width = 48f, height = 48f, fillColor = "#FF2A2A2A"),
                GroupLayer(
                    name = "GroupedBtn",
                    x = 10f,
                    y = 10f,
                    width = 60f,
                    height = 60f,
                    children = listOf(
                        ShapeLayer(shape = "circle", x = 4f, y = 4f, width = 40f, height = 40f, fillColor = "#FF2A2A2A")
                    )
                )
            )
        )
        val transform = WidgetRenderTransform.compute(preset, 800, 400, WidgetStyleOverride(), fillTargetBounds = true)
        val candsVirtual = WidgetRoiPlanner.collectButtonCandidateRects(preset)
        // Full-canvas backdrop excluded; 3 buttons + 1 grouped button included.
        assertEquals(4, candsVirtual.size)

        val candsPx = candsVirtual.map { WidgetRoiPlanner.virtualRectToPixelRect(it, transform, 800, 400) }
        val ppZonePx = WidgetRoiPlanner.virtualRectToPixelRect(RectF(266f, 100f, 333f, 200f), transform, 800, 400)
        val prevZonePx = WidgetRoiPlanner.virtualRectToPixelRect(RectF(200f, 100f, 266f, 200f), transform, 800, 400)

        assertEquals(RoiRect(492, 252, 652, 348), WidgetRoiPlanner.resolveButtonRectPx(candsPx, ppZonePx, emptyList()))
        assertEquals(RoiRect(380, 252, 476, 348), WidgetRoiPlanner.resolveButtonRectPx(candsPx, prevZonePx, emptyList()))

        // Without tappedZonePx, fallback ignores wide thin label (4.9:1) and selects button-like dirty ROI
        val labelDirty = RoiRect(380, 48, 616, 96)
        val glyphDirty = RoiRect(548, 276, 596, 324)
        assertEquals(
            RoiRect(492, 252, 652, 348),
            WidgetRoiPlanner.resolveButtonRectPx(candsPx, tappedZonePx = null, dirtyRegions = listOf(labelDirty, glyphDirty))
        )
    }

    @Test
    fun coonsBackdropSupportsSolidAndGradientRejectsTranslucentAndBusyEdges() {
        val w = 20
        val h = 16
        val card = 0xFF1B1B1Bu.toInt()
        val solid = solidPixels(w, h, card)
        fillRect(solid, w, h, 4, 4, 16, 12, 0xFFFFFFFF.toInt())
        val solidBg = WidgetRoiPlanner.buildCoonsBackdropPixels(solid, w, h)
        assertNotNull(solidBg)
        assertEquals(card, solidBg!![h / 2 * w + w / 2])

        // Vertical linear gradient (#FF242424 -> #FF141414)
        val grad = IntArray(w * h)
        for (y in 0 until h) {
            val v = (0x24 - (y * 0x10 / (h - 1))).coerceIn(0, 255)
            val c = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            for (x in 0 until w) grad[y * w + x] = c
        }
        fillRect(grad, w, h, 5, 4, 15, 12, 0xFFFFFFFF.toInt())
        val gradBg = WidgetRoiPlanner.buildCoonsBackdropPixels(grad, w, h)
        assertNotNull(gradBg)
        val midPx = gradBg!![(h / 2) * w + (w / 2)]
        val midR = (midPx ushr 16) and 0xFF
        assertTrue("Expected midpoint gradient near 0x1C, got $midR", midR in 0x1A..0x1E)

        // Translucent perimeter returns null (no opaque box on glass/wallpaper)
        val glass = solidPixels(w, h, 0x991B1B1Bu.toInt())
        assertNull(WidgetRoiPlanner.buildCoonsBackdropPixels(glass, w, h))

        // High-variance perimeter (adjacent button clipping edge) returns null
        val busy = solidPixels(w, h, card)
        fillRect(busy, w, h, 0, 2, 1, 10, 0xFFFFFFFF.toInt())
        assertNull(WidgetRoiPlanner.buildCoonsBackdropPixels(busy, w, h))
    }

    @Test
    fun hostOverlayRectDpUsesHostDpNotOversampledPixelsAndAccountsForFitCenter() {
        // Oversampled 1.25x + boost: 1200x600 px representing a 340x170 dp host widget
        val full = WidgetRoiPlanner.computeHostOverlayRectDp(
            roi = RoiRect(600, 300, 900, 450),
            targetW = 1200,
            targetH = 600,
            hostWidthDp = 340f,
            hostHeightDp = 170f
        )
        assertEquals(170f, full.leftDp, 0.01f)
        assertEquals(85f, full.topDp, 0.01f)
        assertEquals(85f, full.widthDp, 0.01f)
        assertEquals(42.5f, full.heightDp, 0.01f)

        // Letterboxed fitCenter case (1000x500 bitmap inside 200x200 dp container -> 50dp top/bottom bars)
        val boxed = WidgetRoiPlanner.computeHostOverlayRectDp(
            roi = RoiRect(0, 0, 500, 250),
            targetW = 1000,
            targetH = 500,
            hostWidthDp = 200f,
            hostHeightDp = 200f
        )
        assertEquals(0f, boxed.leftDp, 0.01f)
        assertEquals(50f, boxed.topDp, 0.01f)
        assertEquals(100f, boxed.widthDp, 0.01f)
        assertEquals(50f, boxed.heightDp, 0.01f)
    }

    @Test
    fun collectAndResolveButtonsSupportsPathScallopsAndExcludesBarsAndWideContainers() {
        val preset = WidgetPreset(
            schemaVersion = 2,
            id = "test-scallop-volume",
            name = "Test Scallop & Control Deck",
            author = "test",
            canvas = CanvasSpec(width = 400f, height = 200f, cornerRadius = 28f, backgroundColor = "#00000000"),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 400f, height = 200f, fillColor = "#FF1B1B1B"),
                // Scallop PathLayer Vol+ button (like mm-4x1-sound-volume / mm-2x2-volume-ringer / mm-2x1-mini-media)
                PathLayer(x = 20f, y = 16f, width = 72f, height = 72f, viewportWidth = 200f, viewportHeight = 200f, pathData = "M0,0Z", fillColor = "#FFFFFFFF"),
                // Inner stroked icon should be ignored
                PathLayer(x = 44f, y = 40f, width = 24f, height = 24f, viewportWidth = 24f, viewportHeight = 24f, pathData = "M0,0Z", strokeColor = "#FF000000", strokeWidth = 2f),
                // Progress bar should be excluded
                ShapeLayer(shape = "bar", x = 110f, y = 40f, width = 120f, height = 18f, fillColor = "#FFFFFFFF"),
                // Auto-layout row group should be excluded (children offset differs from raw x/y)
                GroupLayer(
                    name = "RowGroup",
                    x = 250f,
                    y = 10f,
                    width = 120f,
                    height = 60f,
                    layoutMode = "row",
                    children = listOf(ShapeLayer(shape = "circle", x = 0f, y = 0f, width = 40f, height = 40f, fillColor = "#FF2A2A2A"))
                ),
                // Wide volume container card + inner Vol- circle (like mm-4x2-control-deck)
                ShapeLayer(shape = "rect", x = 140f, y = 104f, width = 248f, height = 84f, cornerRadius = 22f, fillColor = "#FF2A2A2A"),
                ShapeLayer(shape = "circle", x = 154f, y = 140f, width = 36f, height = 36f, fillColor = "#FFFFFFFF"),
                // Shared segmented pill + two inner filled icons (like mm-2x2-scallop-media)
                ShapeLayer(shape = "rect", x = 280f, y = 16f, width = 92f, height = 42f, cornerRadius = 21f, fillColor = "#FF353535"),
                PathLayer(x = 293f, y = 26f, width = 22f, height = 22f, viewportWidth = 24f, viewportHeight = 24f, pathData = "M0,0Z", fillColor = "#FFFFFFFF"),
                PathLayer(x = 339f, y = 26f, width = 22f, height = 22f, viewportWidth = 24f, viewportHeight = 24f, pathData = "M0,0Z", fillColor = "#FFFFFFFF")
            )
        )
        val transform = WidgetRenderTransform.compute(preset, 800, 400, WidgetStyleOverride(), fillTargetBounds = true)
        val candsPx = WidgetRoiPlanner.collectButtonCandidateRects(preset)
            .map { WidgetRoiPlanner.virtualRectToPixelRect(it, transform, 800, 400) }

        // Scallop PathLayer matches Vol+
        val volUpZone = WidgetRoiPlanner.virtualRectToPixelRect(RectF(0f, 0f, 110f, 100f), transform, 800, 400)
        assertEquals(RoiRect(40, 32, 184, 176), WidgetRoiPlanner.resolveButtonRectPx(candsPx, volUpZone, emptyList()))

        // Wide container card (aspect 2.95) is skipped; Vol- circle wins
        val volDownZone = WidgetRoiPlanner.virtualRectToPixelRect(RectF(133f, 100f, 267f, 200f), transform, 800, 400)
        assertEquals(RoiRect(308, 280, 380, 352), WidgetRoiPlanner.resolveButtonRectPx(candsPx, volDownZone, emptyList()))

        // Shared pill prefers inner contained filled icon (candRatio=1.0) over half-covered pill (candRatio=0.52)
        val sharedPrevZone = WidgetRoiPlanner.virtualRectToPixelRect(RectF(272f, 2f, 328f, 82f), transform, 800, 400)
        assertEquals(RoiRect(586, 52, 630, 96), WidgetRoiPlanner.resolveButtonRectPx(candsPx, sharedPrevZone, emptyList()))

        // Auto-layout row group child and bar must not be collected
        assertFalse(candsPx.contains(RoiRect(220, 80, 460, 116)))
        assertFalse(candsPx.contains(RoiRect(500, 20, 580, 100)))
    }

    @Test
    fun disjointVolumeButtonAddsSecondPulsedRoiAndOverlapMergeDisablesPulse() {
        val w = 800
        val h = 400
        val bg = 0xFF1B1B1Bu.toInt()
        val from = solidPixels(w, h, bg)
        val to = solidPixels(w, h, bg)
        // Volume text changes on bottom-left; Vol+ scallop button is top-right (unchanged pixels)
        fillRect(to, w, h, 40, 300, 160, 336, 0xFFFFFFFF.toInt())
        val volBtn = RoiRect(600, 30, 740, 170)

        val precomputed = WidgetRoiPlanner.findDirtyRegions(from, to, w, h)
        val plan = WidgetRoiPlanner.planRoiTransition(
            fromPixels = from,
            toPixels = to,
            width = w,
            height = h,
            sdkInt = 34,
            maxBytes = RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES,
            pulseScale = true,
            buttonRectPx = volBtn,
            precomputedDirty = precomputed
        )
        assertTrue(plan.canUseRoi)
        assertEquals(2, plan.regions.size)
        assertEquals(1, plan.regions.count { it.isPulseTarget })
        assertEquals(1, plan.regions.count { !it.isPulseTarget })
        val pulsed = plan.regions.first { it.isPulseTarget }
        assertTrue(pulsed.rect.left <= volBtn.left && pulsed.rect.right >= volBtn.right)

        // When 2 dirty regions already fill MAX_ROI_REGIONS, keep the 2 dirty ROIs without pulsing
        val toTwo = solidPixels(w, h, bg)
        fillRect(toTwo, w, h, 40, 300, 160, 336, 0xFFFFFFFF.toInt())
        fillRect(toTwo, w, h, 40, 60, 160, 96, 0xFFFFFFFF.toInt())
        val planFull = WidgetRoiPlanner.planRoiTransition(
            fromPixels = from,
            toPixels = toTwo,
            width = w,
            height = h,
            sdkInt = 34,
            maxBytes = RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES,
            pulseScale = true,
            buttonRectPx = volBtn
        )
        assertTrue(planFull.canUseRoi)
        assertEquals(2, planFull.regions.size)
        assertTrue(planFull.regions.none { it.isPulseTarget })

        // Edge-touching sibling label stays disjoint with padding clamped at the shared boundary
        val preTouching = listOf(RoiRect(640, 80, 680, 120), RoiRect(600, 170, 740, 198)) to RoiFallbackReason.NONE
        val touchingPlan = WidgetRoiPlanner.planRoiTransition(
            fromPixels = from,
            toPixels = to,
            width = w,
            height = h,
            sdkInt = 34,
            maxBytes = RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES,
            pulseScale = true,
            buttonRectPx = volBtn,
            precomputedDirty = preTouching
        )
        assertTrue(touchingPlan.canUseRoi)
        assertEquals(2, touchingPlan.regions.size)
        assertEquals(1, touchingPlan.regions.count { it.isPulseTarget })
        assertEquals(170, touchingPlan.regions.first { it.isPulseTarget }.rect.bottom)
        assertEquals(170, touchingPlan.regions.first { !it.isPulseTarget }.rect.top)

        // Forced merge between overlapping button and adjacent non-button label disables pulse so text never shrinks
        val preOverlap = listOf(RoiRect(640, 80, 680, 120), RoiRect(600, 165, 740, 198)) to RoiFallbackReason.NONE
        val mergedPlan = WidgetRoiPlanner.planRoiTransition(
            fromPixels = from,
            toPixels = to,
            width = w,
            height = h,
            sdkInt = 34,
            maxBytes = RemoteViewsDispatcher.MAX_ANIM_SYNC_BYTES,
            pulseScale = true,
            buttonRectPx = volBtn,
            precomputedDirty = preOverlap
        )
        assertTrue(mergedPlan.canUseRoi)
        assertEquals(1, mergedPlan.regions.size)
        assertFalse(mergedPlan.regions[0].isPulseTarget)
    }
}
