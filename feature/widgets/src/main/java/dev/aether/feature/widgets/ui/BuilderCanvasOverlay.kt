package dev.aether.feature.widgets.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.LocalAetherPalette
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.feature.widgets.engine.SystemSnapshot
import dev.aether.feature.widgets.engine.TokenResolver
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetLayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ResizeCorner(
    val anchorRatioX: Float,
    val anchorRatioY: Float
) {
    TOP_LEFT(1f, 1f),
    TOP_RIGHT(0f, 1f),
    BOTTOM_LEFT(1f, 0f),
    BOTTOM_RIGHT(0f, 0f)
}

private sealed interface ActiveDragMode {
    val baseline: TransformBaseline

    data class Move(
        override val baseline: TransformBaseline,
        val excludeRoots: Set<Int>
    ) : ActiveDragMode

    data class Resize(
        override val baseline: TransformBaseline,
        val corner: ResizeCorner,
        val baseRotDeg: Float,
        val aspectLocked: Boolean,
        val minW: Float,
        val minH: Float,
        val excludeRoots: Set<Int>
    ) : ActiveDragMode

    data class Rotate(
        override val baseline: TransformBaseline,
        val pivotX: Float,
        val pivotY: Float,
        val startAngleDeg: Float,
        val baseRotDeg: Float,
        val isSingle: Boolean
    ) : ActiveDragMode
}

private data class SnapResult(
    val value: Float,
    val guide: Float?
)

private data class TargetOverlayGeometry(
    val target: TransformTarget,
    val bounds: LayerBounds,
    val isLocked: Boolean,
    val rotationDeg: Float,
    val hasDynamicRotation: Boolean,
    val pivotRatioX: Float,
    val pivotRatioY: Float
) {
    val pivotX: Float get() = bounds.x + bounds.width * pivotRatioX
    val pivotY: Float get() = bounds.y + bounds.height * pivotRatioY
    val canRotate: Boolean get() = !isLocked && !hasDynamicRotation
}

@Composable
internal fun BuilderCanvasOverlay(
    state: WidgetBuilderState,
    stageSnapshot: SystemSnapshot? = null,
    tokenResolver: TokenResolver? = null,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val latestState by rememberUpdatedState(state)
    val latestSnapshot by rememberUpdatedState(stageSnapshot)
    val latestResolver by rememberUpdatedState(tokenResolver)
    val lastTapHolder = remember { object { var px: Offset? = null } }

    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var activeGuideX by remember { mutableStateOf<Float?>(null) }
    var activeGuideY by remember { mutableStateOf<Float?>(null) }
    var hudText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .onSizeChanged { overlaySize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val s = latestState
                    val vw = s.preset.canvas.width.coerceAtLeast(1f)
                    val vh = s.preset.canvas.height.coerceAtLeast(1f)
                    val pxW = size.width.toFloat().coerceAtLeast(1f)
                    val pxH = size.height.toFloat().coerceAtLeast(1f)

                    fun toVirt(px: Offset): Offset = Offset(px.x / (pxW / vw), px.y / (pxH / vh))
                    fun toPx(vx: Float, vy: Float): Offset = Offset(vx * (pxW / vw), vy * (pxH / vh))

                    val downVirt = toVirt(down.position)
                    val zoomComp = 1f / s.canvasZoom.coerceIn(0.5f, 1f)
                    val handleHitRadiusPx = (24.dp.toPx() * zoomComp).coerceAtMost(48.dp.toPx())
                    val knobHitRadiusPx = (22.dp.toPx() * zoomComp).coerceAtMost(44.dp.toPx())
                    val knobOffsetPx = 28.dp.toPx()
                    val repeatTapTolPx = 10.dp.toPx()

                    val snap = latestSnapshot
                    val resolver = latestResolver
                    val visCheck: ((String?) -> Boolean)? = if (snap != null && resolver != null) {
                        { expr -> resolver.resolveVisibility(expr, snap, s.preset.globals, vw, vh) }
                    } else null
                    val colorCheck: ((String?) -> String?)? = if (snap != null && resolver != null) {
                        { raw ->
                            if (raw.isNullOrBlank() || (!raw.contains('$') && !raw.contains("{{"))) raw
                            else resolver.resolveTemplate(raw, snap, s.preset.globals, vw, vh).trim()
                        }
                    } else null
                    val textCheck: ((String) -> String)? = if (snap != null && resolver != null) {
                        { raw -> resolver.resolveTemplate(raw, snap, s.preset.globals, vw, vh) }
                    } else null
                    val angleCheck: ((String?) -> Float)? = if (snap != null && resolver != null) {
                        { expr -> resolver.resolveAngle(expr, snap, s.preset.globals, vw, vh) }
                    } else null

                    val targetGeom = resolveTargetGeometry(s)
                    val target = targetGeom?.target ?: s.activeTransformTarget
                    val isMultiActive = target is TransformTarget.Multi
                    val isAllContentActive = target is TransformTarget.AllContent

                    val hitRotateKnob: Boolean = if (targetGeom != null && targetGeom.canRotate) {
                        val knobPx = computeRotationKnobPx(targetGeom, knobOffsetPx, ::toPx)
                        hypot(down.position.x - knobPx.x, down.position.y - knobPx.y) <= knobHitRadiusPx
                    } else {
                        false
                    }

                    val hitCorner: ResizeCorner? = if (!hitRotateKnob && targetGeom != null && !targetGeom.isLocked) {
                        val corners = computeRotatedCornersVirtual(targetGeom)
                        corners
                            .map { (corner, vPt) ->
                                val pt = toPx(vPt.x, vPt.y)
                                corner to hypot(down.position.x - pt.x, down.position.y - pt.y)
                            }
                            .filter { (_, dist) -> dist <= handleHitRadiusPx }
                            .minByOrNull { (_, dist) -> dist }
                            ?.first
                    } else {
                        null
                    }

                    val hitAllContentBox: Boolean = if (
                        isAllContentActive &&
                        s.canvasZoom <= 1.02f &&
                        !hitRotateKnob &&
                        hitCorner == null &&
                        targetGeom != null &&
                        !targetGeom.isLocked
                    ) {
                        pointInRotatedBounds(downVirt, targetGeom, 4f)
                    } else {
                        false
                    }

                    val hitActiveBody: Boolean = if (
                        !hitRotateKnob &&
                        hitCorner == null &&
                        targetGeom != null &&
                        !targetGeom.isLocked &&
                        !isAllContentActive
                    ) {
                        val pad = if (
                            target is TransformTarget.Single &&
                            (LayerTransformEngine.getLayerAtPath(s.preset, target.path) as? ShapeLayer)
                                ?.shape?.equals("line", ignoreCase = true) == true
                        ) {
                            8f
                        } else {
                            4f
                        }
                        pointInRotatedBounds(downVirt, targetGeom, pad)
                    } else {
                        false
                    }

                    val hitCandidates: List<Int> = if (hitRotateKnob || hitCorner != null) {
                        emptyList()
                    } else {
                        BuilderHitTest.hitTestCandidates(
                            state = s,
                            canvasX = downVirt.x,
                            canvasY = downVirt.y,
                            visibilityResolver = visCheck,
                            colorResolver = colorCheck,
                            textResolver = textCheck,
                            angleResolver = angleCheck
                        )
                    }
                    val hitLayerIdx: Int? = hitCandidates.firstOrNull()

                    val touchSlop = viewConfiguration.touchSlop
                    var dragMode: ActiveDragMode? = null
                    var abortedForMultiTouch = false
                    var lastSnapX: Float? = null
                    var lastSnapY: Float? = null
                    var lastSnapAngle: Float? = null

                    val snapTargetsX = mutableListOf<Float>()
                    val snapTargetsY = mutableListOf<Float>()

                    fun buildSnapTargets(excludeRoots: Set<Int>) {
                        snapTargetsX.clear()
                        snapTargetsY.clear()
                        snapTargetsX += listOf(0f, 16f, vw * 0.5f, (vw - 16f).coerceAtLeast(0f), vw)
                        snapTargetsY += listOf(0f, 16f, vh * 0.5f, (vh - 16f).coerceAtLeast(0f), vh)
                        s.preset.layers.forEachIndexed { idx, other ->
                            if (idx in excludeRoots) return@forEachIndexed
                            if (s.layerAlpha(other) <= 0.01f) return@forEachIndexed
                            if (visCheck != null && !visCheck(other.visibleWhen)) return@forEachIndexed
                            if (s.isOuterFrameBorderLayer(other)) return@forEachIndexed
                            snapTargetsX += other.x
                            snapTargetsX += other.x + other.width * 0.5f
                            snapTargetsX += other.x + other.width
                            snapTargetsY += other.y
                            snapTargetsY += other.y + other.height * 0.5f
                            snapTargetsY += other.y + other.height
                        }
                    }

                    fun maybeHapticSnap(nextX: Float?, nextY: Float?) {
                        val xChanged = nextX != null && nextX != lastSnapX
                        val yChanged = nextY != null && nextY != lastSnapY
                        if (xChanged || yChanged) {
                            haptics.tick()
                        }
                        lastSnapX = nextX
                        lastSnapY = nextY
                    }

                    fun rootsForPaths(paths: List<List<Int>>): Set<Int> =
                        paths.mapNotNull { it.firstOrNull() }.toSet()

                    fun computeMinDims(baseline: TransformBaseline): Pair<Float, Float> {
                        if (baseline.paths.size == 1) {
                            val path = baseline.paths[0]
                            val layer = LayerTransformEngine.getLayerAtPath(baseline.preset, path)
                            if (layer != null) {
                                val isChild = path.size >= 2
                                return LayerTransformEngine.minDimensionFor(layer, isWidth = true, isChild = isChild) to
                                    LayerTransformEngine.minDimensionFor(layer, isWidth = false, isChild = isChild)
                            }
                        }
                        val minW = when {
                            baseline.bounds.width <= 0f -> 0f
                            baseline.bounds.width < 12f -> 0.5f
                            else -> 12f
                        }
                        val minH = when {
                            baseline.bounds.height <= 0f -> 0f
                            baseline.bounds.height < 12f -> 0.5f
                            else -> 12f
                        }
                        return minW to minH
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }

                            // Block and abort single-finger drags whenever a second finger touches down (pinch-to-zoom).
                            if (pressedCount > 1) {
                                if (!abortedForMultiTouch) {
                                    abortedForMultiTouch = true
                                    if (dragMode != null) {
                                        s.cancelGestureTransaction()
                                        dragMode = null
                                        activeGuideX = null
                                        activeGuideY = null
                                        hudText = null
                                    }
                                }
                                if (event.changes.none { it.pressed }) break
                                continue
                            }

                            if (abortedForMultiTouch) {
                                if (pressedCount == 0) break
                                continue
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val totalDxPx = change.position.x - down.position.x
                            val totalDyPx = change.position.y - down.position.y

                            if (!change.pressed) {
                                if (dragMode == null) {
                                    // Tap selection with smart tap-through & repeat-tap cycling
                                    if (isMultiActive) {
                                        if (!hitActiveBody && hitLayerIdx == null) {
                                            s.clearMultiSelect()
                                            s.selectLayer(null)
                                            lastTapHolder.px = null
                                            haptics.tick()
                                        }
                                    } else if (!hitRotateKnob && hitCorner == null) {
                                        val prevTap = lastTapHolder.px
                                        val sameSpot = prevTap != null &&
                                            hypot(down.position.x - prevTap.x, down.position.y - prevTap.y) <= repeatTapTolPx
                                        val currentRoot = s.selectedLayerIndex
                                        val nextRoot = BuilderHitTest.pickNextTapTarget(
                                            candidates = hitCandidates,
                                            currentSelectedRoot = currentRoot,
                                            sameSpotAsLastTap = sameSpot
                                        )
                                        lastTapHolder.px = if (nextRoot != null) down.position else null
                                        if (nextRoot != currentRoot) {
                                            s.selectPath(nextRoot?.let(::listOf))
                                            haptics.tick()
                                        }
                                    }
                                    change.consume()
                                } else {
                                    lastTapHolder.px = null
                                    change.consume()
                                }
                                break
                            }

                            if (dragMode == null && hypot(totalDxPx, totalDyPx) >= touchSlop) {
                                if (hitRotateKnob && targetGeom != null && targetGeom.canRotate) {
                                    val baseline = s.captureTransformBaseline(targetGeom.target)
                                    if (baseline != null) {
                                        val startAngle = Math.toDegrees(
                                            atan2(
                                                (downVirt.y - targetGeom.pivotY).toDouble(),
                                                (downVirt.x - targetGeom.pivotX).toDouble()
                                            )
                                        ).toFloat()
                                        val isSingle = baseline.paths.size == 1
                                        dragMode = ActiveDragMode.Rotate(
                                            baseline = baseline,
                                            pivotX = targetGeom.pivotX,
                                            pivotY = targetGeom.pivotY,
                                            startAngleDeg = startAngle,
                                            baseRotDeg = targetGeom.rotationDeg,
                                            isSingle = isSingle
                                        )
                                        lastSnapAngle = null
                                        s.beginGestureTransaction()
                                        change.consume()
                                    }
                                } else if (hitCorner != null && targetGeom != null && !targetGeom.isLocked) {
                                    val baseline = s.captureTransformBaseline(targetGeom.target)
                                    if (baseline != null) {
                                        val (minW, minH) = computeMinDims(baseline)
                                        val excl = rootsForPaths(baseline.paths)
                                        dragMode = ActiveDragMode.Resize(
                                            baseline = baseline,
                                            corner = hitCorner,
                                            baseRotDeg = targetGeom.rotationDeg,
                                            aspectLocked = s.isCornerAspectLocked(targetGeom.target),
                                            minW = minW,
                                            minH = minH,
                                            excludeRoots = excl
                                        )
                                        buildSnapTargets(excl)
                                        s.beginGestureTransaction()
                                        change.consume()
                                    }
                                } else if (hitActiveBody && targetGeom != null && !targetGeom.isLocked) {
                                    val baseline = s.captureTransformBaseline(targetGeom.target)
                                    if (baseline != null) {
                                        val excl = rootsForPaths(baseline.paths)
                                        dragMode = ActiveDragMode.Move(baseline = baseline, excludeRoots = excl)
                                        buildSnapTargets(excl)
                                        s.beginGestureTransaction()
                                        change.consume()
                                    }
                                } else if (hitAllContentBox && targetGeom != null && !targetGeom.isLocked) {
                                    // Dragging anywhere inside Widget (All Layers) box moves ALL layers together.
                                    // Quick tap (no drag) still falls through to select the tapped layer underneath.
                                    val baseline = s.captureTransformBaseline(TransformTarget.AllContent)
                                    if (baseline != null) {
                                        val excl = rootsForPaths(baseline.paths)
                                        dragMode = ActiveDragMode.Move(baseline = baseline, excludeRoots = excl)
                                        buildSnapTargets(excl)
                                        s.beginGestureTransaction()
                                        change.consume()
                                    }
                                } else if (!isMultiActive && hitLayerIdx != null) {
                                    val layerTarget = TransformTarget.Single(listOf(hitLayerIdx))
                                    if (s.selectedPath != listOf(hitLayerIdx)) {
                                        s.selectLayer(hitLayerIdx)
                                        haptics.tick()
                                    }
                                    val baseline = s.captureTransformBaseline(layerTarget)
                                    if (baseline != null) {
                                        val excl = setOf(hitLayerIdx)
                                        dragMode = ActiveDragMode.Move(baseline = baseline, excludeRoots = excl)
                                        buildSnapTargets(excl)
                                        s.beginGestureTransaction()
                                        change.consume()
                                    }
                                }
                            }

                            val active = dragMode ?: continue
                            change.consume()
                            val curVirt = toVirt(change.position)
                            val dCanvasX = curVirt.x - downVirt.x
                            val dCanvasY = curVirt.y - downVirt.y
                            val doSnap = s.snapEnabled
                            val threshold = 6f

                            when (active) {
                                is ActiveDragMode.Move -> {
                                    val b = active.baseline.bounds
                                    val rawX = b.x + dCanvasX
                                    val rawY = b.y + dCanvasY
                                    val snapX = if (doSnap) {
                                        findBestBoxSnap(rawX, b.width, snapTargetsX, threshold)
                                    } else {
                                        SnapResult(rawX, null)
                                    }
                                    val snapY = if (doSnap) {
                                        findBestBoxSnap(rawY, b.height, snapTargetsY, threshold)
                                    } else {
                                        SnapResult(rawY, null)
                                    }
                                    maybeHapticSnap(snapX.guide, snapY.guide)
                                    activeGuideX = snapX.guide
                                    activeGuideY = snapY.guide
                                    val dx = snapX.value - b.x
                                    val dy = snapY.value - b.y
                                    s.translateTargetFromBaseline(
                                        baseline = active.baseline,
                                        dx = dx,
                                        dy = dy,
                                        inGesture = true
                                    )
                                    val count = active.baseline.paths.size
                                    hudText = if (count > 1) {
                                        "$count layers · X ${snapX.value.roundToInt()} · Y ${snapY.value.roundToInt()}"
                                    } else {
                                        "X ${snapX.value.roundToInt()} · Y ${snapY.value.roundToInt()} · ${b.width.roundToInt()}×${b.height.roundToInt()}"
                                    }
                                }

                                is ActiveDragMode.Resize -> {
                                    val b = active.baseline.bounds
                                    val (localDx, localDy) = if (abs(active.baseRotDeg) > 0.01f) {
                                        rotateVec(dCanvasX, dCanvasY, -active.baseRotDeg)
                                    } else {
                                        dCanvasX to dCanvasY
                                    }
                                    val allowEdgeSnap = doSnap && abs(active.baseRotDeg) < 0.01f
                                    val minW = active.minW
                                    val minH = active.minH
                                    var left = b.x
                                    var top = b.y
                                    var right = b.right
                                    var bottom = b.bottom
                                    var gX: Float? = null
                                    var gY: Float? = null

                                    when (active.corner) {
                                        ResizeCorner.TOP_LEFT -> {
                                            val rawL = (b.x + localDx).coerceAtMost(right - minW)
                                            val rawT = (b.y + localDy).coerceAtMost(bottom - minH)
                                            val sl = if (allowEdgeSnap) findBestEdgeSnap(rawL, snapTargetsX, threshold) else SnapResult(rawL, null)
                                            val st = if (allowEdgeSnap) findBestEdgeSnap(rawT, snapTargetsY, threshold) else SnapResult(rawT, null)
                                            left = sl.value.coerceAtMost(right - minW)
                                            top = st.value.coerceAtMost(bottom - minH)
                                            gX = sl.guide
                                            gY = st.guide
                                        }

                                        ResizeCorner.TOP_RIGHT -> {
                                            val rawR = max(left + minW, b.right + localDx)
                                            val rawT = (b.y + localDy).coerceAtMost(bottom - minH)
                                            val sr = if (allowEdgeSnap) findBestEdgeSnap(rawR, snapTargetsX, threshold) else SnapResult(rawR, null)
                                            val st = if (allowEdgeSnap) findBestEdgeSnap(rawT, snapTargetsY, threshold) else SnapResult(rawT, null)
                                            right = max(left + minW, sr.value)
                                            top = st.value.coerceAtMost(bottom - minH)
                                            gX = sr.guide
                                            gY = st.guide
                                        }

                                        ResizeCorner.BOTTOM_LEFT -> {
                                            val rawL = (b.x + localDx).coerceAtMost(right - minW)
                                            val rawB = max(top + minH, b.bottom + localDy)
                                            val sl = if (allowEdgeSnap) findBestEdgeSnap(rawL, snapTargetsX, threshold) else SnapResult(rawL, null)
                                            val sb = if (allowEdgeSnap) findBestEdgeSnap(rawB, snapTargetsY, threshold) else SnapResult(rawB, null)
                                            left = sl.value.coerceAtMost(right - minW)
                                            bottom = max(top + minH, sb.value)
                                            gX = sl.guide
                                            gY = sb.guide
                                        }

                                        ResizeCorner.BOTTOM_RIGHT -> {
                                            val rawR = max(left + minW, b.right + localDx)
                                            val rawB = max(top + minH, b.bottom + localDy)
                                            val sr = if (allowEdgeSnap) findBestEdgeSnap(rawR, snapTargetsX, threshold) else SnapResult(rawR, null)
                                            val sb = if (allowEdgeSnap) findBestEdgeSnap(rawB, snapTargetsY, threshold) else SnapResult(rawB, null)
                                            right = max(left + minW, sr.value)
                                            bottom = max(top + minH, sb.value)
                                            gX = sr.guide
                                            gY = sb.guide
                                        }
                                    }

                                    val finalW = max(minW, right - left)
                                    val finalH = max(minH, bottom - top)
                                    maybeHapticSnap(gX, gY)
                                    activeGuideX = gX
                                    activeGuideY = gY
                                    s.resizeTargetFromBaseline(
                                        baseline = active.baseline,
                                        newBounds = LayerBounds(left, top, finalW, finalH),
                                        aspectLocked = active.aspectLocked,
                                        inGesture = true,
                                        anchorRatioX = active.corner.anchorRatioX,
                                        anchorRatioY = active.corner.anchorRatioY
                                    )
                                    val displayBounds = s.targetBounds(active.baseline.target)
                                        ?: LayerBounds(left, top, finalW, finalH)
                                    val lockSuffix = if (active.aspectLocked) " · Locked" else ""
                                    hudText = "${displayBounds.width.roundToInt()}×${displayBounds.height.roundToInt()}$lockSuffix"
                                }

                                is ActiveDragMode.Rotate -> {
                                    val curAngle = Math.toDegrees(
                                        atan2(
                                            (curVirt.y - active.pivotY).toDouble(),
                                            (curVirt.x - active.pivotX).toDouble()
                                        )
                                    ).toFloat()
                                    val rawDelta = wrapDegrees(curAngle - active.startAngleDeg)
                                    val snapStep = if (doSnap) 15f else null
                                    val displayedAngle = if (active.isSingle) {
                                        val nextAbs = active.baseRotDeg + rawDelta
                                        if (snapStep != null) (nextAbs / snapStep).roundToInt() * snapStep else nextAbs
                                    } else {
                                        if (snapStep != null) (rawDelta / snapStep).roundToInt() * snapStep else rawDelta
                                    }
                                    val wrappedDisplay = wrapDegrees(displayedAngle)
                                    if (snapStep != null && lastSnapAngle != wrappedDisplay) {
                                        if (lastSnapAngle != null) haptics.tick()
                                        lastSnapAngle = wrappedDisplay
                                    }
                                    s.rotateTargetFromBaseline(
                                        baseline = active.baseline,
                                        deltaDegrees = rawDelta,
                                        snapDegrees = snapStep,
                                        inGesture = true
                                    )
                                    hudText = if (active.isSingle) {
                                        "${wrappedDisplay.roundToInt()}°"
                                    } else {
                                        val signed = wrappedDisplay.roundToInt()
                                        if (signed >= 0) "Rotate +$signed°" else "Rotate $signed°"
                                    }
                                }
                            }
                        }
                    } finally {
                        activeGuideX = null
                        activeGuideY = null
                        hudText = null
                        if (dragMode != null) {
                            s.commitGestureTransaction()
                        }
                    }
                }
            }
    ) {
        val vw = state.preset.canvas.width.coerceAtLeast(1f)
        val vh = state.preset.canvas.height.coerceAtLeast(1f)
        val targetGeom = resolveTargetGeometry(state)
        val showZones = state.showTouchZones
        val zones = state.preset.touchZones
        val guideX = activeGuideX
        val guideY = activeGuideY
        val canvasSpec = state.preset.canvas
        val isTransparentBg = remember(canvasSpec.backgroundColor, canvasSpec.backgroundGradient) {
            if (canvasSpec.backgroundGradient != null) {
                false
            } else {
                val parsed = dev.aether.feature.widgets.engine.WidgetStyleApplier.parseColorOrNull(canvasSpec.backgroundColor)
                parsed == null || android.graphics.Color.alpha(parsed) < 20
            }
        }

        val palette = LocalAetherPalette.current
        val boxPath = remember { Path() }
        val boundaryDash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }
        val zoneDash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
        val lockDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }
        val multiDash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f) }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pxW = size.width
            val pxH = size.height
            fun toPx(vx: Float, vy: Float): Offset = Offset(vx * (pxW / vw), vy * (pxH / vh))

            // Always show widget canvas boundary: crisp dashed rounded border when transparent,
            // faint hairline when filled so cut-off edges stay readable in Widget Studio.
            val boundaryStrokeW = if (isTransparentBg) 1.dp.toPx() else 0.6.dp.toPx()
            val halfStroke = boundaryStrokeW * 0.5f
            val cornerPx = (canvasSpec.cornerRadius * (pxW / vw)).coerceAtLeast(0f)
            val boundaryStyle = if (isTransparentBg) {
                Stroke(
                    width = boundaryStrokeW,
                    pathEffect = boundaryDash
                )
            } else {
                Stroke(width = boundaryStrokeW)
            }
            drawRoundRect(
                color = if (isTransparentBg) {
                    palette.LabelSecondary.copy(alpha = 0.55f)
                } else {
                    palette.LabelPrimary.copy(alpha = 0.16f)
                },
                topLeft = Offset(halfStroke, halfStroke),
                size = androidx.compose.ui.geometry.Size(
                    width = (pxW - boundaryStrokeW).coerceAtLeast(0f),
                    height = (pxH - boundaryStrokeW).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius(
                    x = (cornerPx - halfStroke).coerceAtLeast(0f),
                    y = (cornerPx - halfStroke).coerceAtLeast(0f)
                ),
                style = boundaryStyle
            )

            // Optional Illustrator alignment grid (20-unit spacing + center crosshair)
            if (state.showGrid) {
                val gridColor = palette.LabelTertiary.copy(alpha = 0.16f)
                val gridStroke = 0.6.dp.toPx()
                val step = 20f
                var gx = step
                while (gx < vw) {
                    drawLine(gridColor, toPx(gx, 0f), toPx(gx, vh), strokeWidth = gridStroke)
                    gx += step
                }
                var gy = step
                while (gy < vh) {
                    drawLine(gridColor, toPx(0f, gy), toPx(vw, gy), strokeWidth = gridStroke)
                    gy += step
                }
                val midColor = palette.Accent.copy(alpha = 0.24f)
                drawLine(midColor, toPx(vw * 0.5f, 0f), toPx(vw * 0.5f, vh), strokeWidth = 0.8.dp.toPx())
                drawLine(midColor, toPx(0f, vh * 0.5f), toPx(vw, vh * 0.5f), strokeWidth = 0.8.dp.toPx())
            }

            // Optional dashed green Touch Zones overlay
            if (showZones && zones.isNotEmpty()) {
                val strokeW = 1.2.dp.toPx()
                zones.forEach { zone ->
                    val tl = toPx(zone.x, zone.y)
                    val br = toPx(zone.x + zone.width, zone.y + zone.height)
                    val zSize = androidx.compose.ui.geometry.Size(
                        width = (br.x - tl.x).coerceAtLeast(0f),
                        height = (br.y - tl.y).coerceAtLeast(0f)
                    )
                    drawRect(
                        color = palette.Green.copy(alpha = 0.12f),
                        topLeft = tl,
                        size = zSize
                    )
                    drawRect(
                        color = palette.Green.copy(alpha = 0.90f),
                        topLeft = tl,
                        size = zSize,
                        style = Stroke(width = strokeW, pathEffect = zoneDash)
                    )
                }
            }

            // Active magnetic snap guides
            if (guideX != null) {
                drawLine(
                    color = palette.Accent.copy(alpha = 0.85f),
                    start = toPx(guideX, 0f),
                    end = toPx(guideX, vh),
                    strokeWidth = 1.dp.toPx()
                )
            }
            if (guideY != null) {
                drawLine(
                    color = palette.Accent.copy(alpha = 0.85f),
                    start = toPx(0f, guideY),
                    end = toPx(vw, guideY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Unified selection frame, 4 corner resize handles, and top rotation knob
            if (targetGeom != null) {
                val cornersVirt = computeRotatedCornersVirtual(targetGeom)
                val tl = toPx(cornersVirt[0].second.x, cornersVirt[0].second.y)
                val tr = toPx(cornersVirt[1].second.x, cornersVirt[1].second.y)
                val bl = toPx(cornersVirt[2].second.x, cornersVirt[2].second.y)
                val br = toPx(cornersVirt[3].second.x, cornersVirt[3].second.y)

                boxPath.reset()
                boxPath.moveTo(tl.x, tl.y)
                boxPath.lineTo(tr.x, tr.y)
                boxPath.lineTo(br.x, br.y)
                boxPath.lineTo(bl.x, bl.y)
                boxPath.close()

                when {
                    targetGeom.isLocked -> {
                        drawPath(
                            path = boxPath,
                            color = palette.LabelTertiary.copy(alpha = 0.85f),
                            style = Stroke(width = 1.2.dp.toPx(), pathEffect = lockDash)
                        )
                    }

                    else -> {
                        val isAllContent = targetGeom.target is TransformTarget.AllContent
                        val isMulti = targetGeom.target is TransformTarget.Multi
                        // Wallpaper-independent dual-tone selection outline (readable on dark & light wallpapers alike).
                        val outerHaloColor = Color.Black.copy(alpha = if (isAllContent) 0.42f else 0.50f)
                        val innerStrokeColor = palette.CanvasContrastLight.copy(alpha = if (isAllContent) 0.88f else 1f)
                        val handleFill = palette.CanvasContrastLight
                        val handleRim = palette.CanvasContrastDark
                        val frameEffect = if (isAllContent || isMulti) multiDash else null
                        drawPath(
                            path = boxPath,
                            color = outerHaloColor,
                            style = Stroke(width = 2.8.dp.toPx(), pathEffect = frameEffect)
                        )
                        drawPath(
                            path = boxPath,
                            color = innerStrokeColor,
                            style = Stroke(width = 1.25.dp.toPx(), pathEffect = frameEffect)
                        )

                        if (targetGeom.canRotate) {
                            val topCenterPx = Offset((tl.x + tr.x) * 0.5f, (tl.y + tr.y) * 0.5f)
                            val knobPx = computeRotationKnobPx(targetGeom, 28.dp.toPx(), ::toPx)
                            drawLine(
                                color = outerHaloColor,
                                start = topCenterPx,
                                end = knobPx,
                                strokeWidth = 2.6.dp.toPx()
                            )
                            drawLine(
                                color = innerStrokeColor,
                                start = topCenterPx,
                                end = knobPx,
                                strokeWidth = 1.2.dp.toPx()
                            )
                            val knobRadius = if (isAllContent) 4.8.dp.toPx() else 5.5.dp.toPx()
                            drawCircle(
                                color = handleFill,
                                radius = knobRadius,
                                center = knobPx
                            )
                            drawCircle(
                                color = handleRim,
                                radius = knobRadius,
                                center = knobPx,
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                            drawCircle(
                                color = handleRim,
                                radius = 1.6.dp.toPx(),
                                center = knobPx
                            )
                        }

                        val handleRadius = if (isAllContent) 4.0.dp.toPx() else 4.5.dp.toPx()
                        val handleStroke = 1.5.dp.toPx()
                        listOf(tl, tr, bl, br).forEach { pt ->
                            drawCircle(
                                color = handleFill,
                                radius = handleRadius,
                                center = pt
                            )
                            drawCircle(
                                color = handleRim,
                                radius = handleRadius,
                                center = pt,
                                style = Stroke(width = handleStroke)
                            )
                        }
                    }
                }
            }
        }

        val badgeText = hudText ?: when (val t = targetGeom?.target) {
            is TransformTarget.Multi -> "${t.paths.size} layers selected"
            else -> null
        }
        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(AetherColors.SurfaceElevated.copy(alpha = 0.94f))
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                BasicText(
                    text = badgeText,
                    style = AetherTypography.Mono.copy(color = AetherColors.Accent)
                )
            }
        }
    }
}

private fun resolveTargetGeometry(state: WidgetBuilderState): TargetOverlayGeometry? {
    val target = state.activeTransformTarget
    val bounds = state.targetBounds(target) ?: return null
    return when (target) {
        is TransformTarget.Single -> {
            val layer = LayerTransformEngine.getLayerAtPath(state.preset, target.path) ?: return null
            val rawRot = layer.overlayRotationString()?.trim()
            val hasDynamicRot = !rawRot.isNullOrEmpty() && rawRot.toFloatOrNull() == null
            val rotDeg = if (hasDynamicRot) 0f else rawRot?.toFloatOrNull() ?: 0f
            val (px, py) = layer.overlayPivotCoords()
            TargetOverlayGeometry(
                target = target,
                bounds = bounds,
                isLocked = LayerTransformEngine.isPathLocked(state.preset, target.path),
                rotationDeg = rotDeg,
                hasDynamicRotation = hasDynamicRot,
                pivotRatioX = px,
                pivotRatioY = py
            )
        }

        is TransformTarget.Multi,
        TransformTarget.AllContent -> TargetOverlayGeometry(
            target = target,
            bounds = bounds,
            isLocked = false,
            rotationDeg = 0f,
            hasDynamicRotation = false,
            pivotRatioX = 0.5f,
            pivotRatioY = 0.5f
        )
    }
}

private fun computeRotatedCornersVirtual(geom: TargetOverlayGeometry): List<Pair<ResizeCorner, Offset>> {
    val b = geom.bounds
    val pivX = geom.pivotX
    val pivY = geom.pivotY
    val deg = geom.rotationDeg
    return listOf(
        ResizeCorner.TOP_LEFT to rotatePoint(b.x, b.y, pivX, pivY, deg),
        ResizeCorner.TOP_RIGHT to rotatePoint(b.right, b.y, pivX, pivY, deg),
        ResizeCorner.BOTTOM_LEFT to rotatePoint(b.x, b.bottom, pivX, pivY, deg),
        ResizeCorner.BOTTOM_RIGHT to rotatePoint(b.right, b.bottom, pivX, pivY, deg)
    )
}

private fun computeRotationKnobPx(
    geom: TargetOverlayGeometry,
    knobOffsetPx: Float,
    toPx: (Float, Float) -> Offset
): Offset {
    val b = geom.bounds
    val topCenterV = rotatePoint(b.centerX, b.y, geom.pivotX, geom.pivotY, geom.rotationDeg)
    val botCenterV = rotatePoint(b.centerX, b.bottom, geom.pivotX, geom.pivotY, geom.rotationDeg)
    val topPx = toPx(topCenterV.x, topCenterV.y)
    val botPx = toPx(botCenterV.x, botCenterV.y)
    val vx = topPx.x - botPx.x
    val vy = topPx.y - botPx.y
    val len = hypot(vx, vy)
    return if (len > 0.001f) {
        Offset(topPx.x + (vx / len) * knobOffsetPx, topPx.y + (vy / len) * knobOffsetPx)
    } else {
        Offset(topPx.x, topPx.y - knobOffsetPx)
    }
}

private fun pointInRotatedBounds(pt: Offset, geom: TargetOverlayGeometry, pad: Float): Boolean {
    val local = if (abs(geom.rotationDeg) > 0.01f) {
        rotatePoint(pt.x, pt.y, geom.pivotX, geom.pivotY, -geom.rotationDeg)
    } else {
        pt
    }
    val b = geom.bounds
    return local.x >= b.x - pad &&
        local.x <= b.right + pad &&
        local.y >= b.y - pad &&
        local.y <= b.bottom + pad
}

private fun rotatePoint(x: Float, y: Float, pivX: Float, pivY: Float, degrees: Float): Offset {
    if (abs(degrees) < 0.001f) return Offset(x, y)
    val rad = degrees * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val dx = x - pivX
    val dy = y - pivY
    return Offset(pivX + dx * cosA - dy * sinA, pivY + dx * sinA + dy * cosA)
}

private fun rotateVec(dx: Float, dy: Float, degrees: Float): Pair<Float, Float> {
    if (abs(degrees) < 0.001f) return dx to dy
    val rad = degrees * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    return (dx * cosA - dy * sinA) to (dx * sinA + dy * cosA)
}

private fun wrapDegrees(deg: Float): Float {
    var norm = deg % 360f
    if (norm > 180f) norm -= 360f
    if (norm <= -180f) norm += 360f
    return norm
}

private fun findBestBoxSnap(
    start: Float,
    size: Float,
    targets: List<Float>,
    threshold: Float
): SnapResult {
    val anchors = listOf(0f, size * 0.5f, size)
    var bestDelta = Float.MAX_VALUE
    var bestValue = start
    var bestGuide: Float? = null

    for (anchor in anchors) {
        val edgePos = start + anchor
        for (target in targets) {
            val delta = target - edgePos
            if (abs(delta) <= threshold && abs(delta) < abs(bestDelta)) {
                bestDelta = delta
                bestValue = target - anchor
                bestGuide = target
            }
        }
    }
    return SnapResult(bestValue, bestGuide)
}

private fun findBestEdgeSnap(
    pos: Float,
    targets: List<Float>,
    threshold: Float
): SnapResult {
    var bestDelta = Float.MAX_VALUE
    var bestValue = pos
    var bestGuide: Float? = null

    for (target in targets) {
        val delta = target - pos
        if (abs(delta) <= threshold && abs(delta) < abs(bestDelta)) {
            bestDelta = delta
            bestValue = target
            bestGuide = target
        }
    }
    return SnapResult(bestValue, bestGuide)
}

private fun WidgetLayer.overlayRotationString(): String? = when (this) {
    is ShapeLayer -> rotation
    is PathLayer -> rotation
    is TextLayer -> rotation
    is ImageLayer -> rotation
    is GroupLayer -> rotation
}

private fun WidgetLayer.overlayPivotCoords(): Pair<Float, Float> = when (this) {
    is ShapeLayer -> pivotX to pivotY
    is PathLayer -> pivotX to pivotY
    is TextLayer -> pivotX to pivotY
    is ImageLayer -> pivotX to pivotY
    is GroupLayer -> pivotX to pivotY
}
