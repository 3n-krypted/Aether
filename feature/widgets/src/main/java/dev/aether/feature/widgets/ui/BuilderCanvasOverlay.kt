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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.feature.widgets.schema.ShapeLayer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private enum class ResizeCorner {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT
}

private sealed interface ActiveDragMode {
    data class Move(
        val layerIndex: Int,
        val startX: Float,
        val startY: Float,
        val width: Float,
        val height: Float
    ) : ActiveDragMode

    data class Resize(
        val layerIndex: Int,
        val corner: ResizeCorner,
        val startX: Float,
        val startY: Float,
        val startW: Float,
        val startH: Float,
        val minH: Float
    ) : ActiveDragMode
}

private data class SnapResult(
    val value: Float,
    val guide: Float?
)

@Composable
internal fun BuilderCanvasOverlay(
    state: WidgetBuilderState,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val latestState by rememberUpdatedState(state)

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
                    val scaleX = pxW / vw
                    val scaleY = pxH / vh

                    fun toCanvasX(px: Float): Float = px / scaleX
                    fun toCanvasY(py: Float): Float = py / scaleY

                    val downCanvasX = toCanvasX(down.position.x)
                    val downCanvasY = toCanvasY(down.position.y)

                    val handleHitRadiusPx = 24.dp.toPx()
                    val selectedIdx = s.selectedLayerIndex
                    val selectedLayer = selectedIdx?.let { s.preset.layers.getOrNull(it) }

                    val hitCorner: ResizeCorner? = if (selectedLayer != null) {
                        val corners = listOf(
                            ResizeCorner.TOP_LEFT to Offset(selectedLayer.x * scaleX, selectedLayer.y * scaleY),
                            ResizeCorner.TOP_RIGHT to Offset((selectedLayer.x + selectedLayer.width) * scaleX, selectedLayer.y * scaleY),
                            ResizeCorner.BOTTOM_LEFT to Offset(selectedLayer.x * scaleX, (selectedLayer.y + selectedLayer.height) * scaleY),
                            ResizeCorner.BOTTOM_RIGHT to Offset((selectedLayer.x + selectedLayer.width) * scaleX, (selectedLayer.y + selectedLayer.height) * scaleY)
                        )
                        corners
                            .map { (corner, pt) -> corner to hypot(down.position.x - pt.x, down.position.y - pt.y) }
                            .filter { (_, dist) -> dist <= handleHitRadiusPx }
                            .minByOrNull { (_, dist) -> dist }
                            ?.first
                    } else {
                        null
                    }

                    val hitLayerIdx: Int? = if (hitCorner != null) {
                        selectedIdx
                    } else {
                        hitTestTopmostLayer(s, downCanvasX, downCanvasY)
                    }

                    val touchSlop = viewConfiguration.touchSlop
                    var dragMode: ActiveDragMode? = null
                    var lastSnapX: Float? = null
                    var lastSnapY: Float? = null

                    val snapTargetsX = mutableListOf<Float>()
                    val snapTargetsY = mutableListOf<Float>()

                    fun buildSnapTargets(excludeIndex: Int) {
                        snapTargetsX.clear()
                        snapTargetsY.clear()
                        snapTargetsX += listOf(0f, 16f, vw * 0.5f, (vw - 16f).coerceAtLeast(0f), vw)
                        snapTargetsY += listOf(0f, 16f, vh * 0.5f, (vh - 16f).coerceAtLeast(0f), vh)
                        s.preset.layers.forEachIndexed { idx, other ->
                            if (idx == excludeIndex) return@forEachIndexed
                            if (s.layerAlpha(other) <= 0.01f) return@forEachIndexed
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

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val totalDxPx = change.position.x - down.position.x
                            val totalDyPx = change.position.y - down.position.y

                            if (!change.pressed) {
                                if (dragMode == null) {
                                    // Tap selection
                                    val currentSel = s.selectedLayerIndex
                                    if (hitLayerIdx != currentSel) {
                                        s.selectLayer(hitLayerIdx)
                                        haptics.tick()
                                    } else if (hitLayerIdx == null && currentSel != null) {
                                        s.selectLayer(null)
                                        haptics.tick()
                                    }
                                    change.consume()
                                } else {
                                    change.consume()
                                }
                                break
                            }

                            if (dragMode == null && hypot(totalDxPx, totalDyPx) >= touchSlop) {
                                if (hitCorner != null && selectedIdx != null && selectedLayer != null) {
                                    val isLine = selectedLayer is ShapeLayer &&
                                        selectedLayer.shape.equals("line", ignoreCase = true)
                                    dragMode = ActiveDragMode.Resize(
                                        layerIndex = selectedIdx,
                                        corner = hitCorner,
                                        startX = selectedLayer.x,
                                        startY = selectedLayer.y,
                                        startW = selectedLayer.width,
                                        startH = selectedLayer.height,
                                        minH = if (isLine) 2f else 12f
                                    )
                                    buildSnapTargets(selectedIdx)
                                    s.beginGestureTransaction()
                                    change.consume()
                                } else if (hitLayerIdx != null) {
                                    val targetLayer = s.preset.layers.getOrNull(hitLayerIdx)
                                    if (targetLayer != null) {
                                        if (s.selectedLayerIndex != hitLayerIdx) {
                                            s.selectLayer(hitLayerIdx)
                                            haptics.tick()
                                        }
                                        dragMode = ActiveDragMode.Move(
                                            layerIndex = hitLayerIdx,
                                            startX = targetLayer.x,
                                            startY = targetLayer.y,
                                            width = targetLayer.width,
                                            height = targetLayer.height
                                        )
                                        buildSnapTargets(hitLayerIdx)
                                        s.beginGestureTransaction()
                                        change.consume()
                                    }
                                }
                            }

                            val active = dragMode ?: continue
                            change.consume()
                            val dCanvasX = totalDxPx / scaleX
                            val dCanvasY = totalDyPx / scaleY
                            val doSnap = s.snapEnabled
                            val threshold = 6f

                            when (active) {
                                is ActiveDragMode.Move -> {
                                    val rawX = active.startX + dCanvasX
                                    val rawY = active.startY + dCanvasY
                                    val snapX = if (doSnap) {
                                        findBestBoxSnap(
                                            start = rawX,
                                            size = active.width,
                                            targets = snapTargetsX,
                                            threshold = threshold
                                        )
                                    } else {
                                        SnapResult(rawX, null)
                                    }
                                    val snapY = if (doSnap) {
                                        findBestBoxSnap(
                                            start = rawY,
                                            size = active.height,
                                            targets = snapTargetsY,
                                            threshold = threshold
                                        )
                                    } else {
                                        SnapResult(rawY, null)
                                    }
                                    maybeHapticSnap(snapX.guide, snapY.guide)
                                    activeGuideX = snapX.guide
                                    activeGuideY = snapY.guide
                                    s.updateLayerBounds(
                                        index = active.layerIndex,
                                        x = snapX.value,
                                        y = snapY.value,
                                        width = active.width,
                                        height = active.height,
                                        inGesture = true
                                    )
                                    hudText = "X ${snapX.value.roundToInt()} · Y ${snapY.value.roundToInt()} · ${active.width.roundToInt()}×${active.height.roundToInt()}"
                                }

                                is ActiveDragMode.Resize -> {
                                    val minW = 12f
                                    val minH = active.minH
                                    var left = active.startX
                                    var top = active.startY
                                    var right = active.startX + active.startW
                                    var bottom = active.startY + active.startH
                                    var gX: Float? = null
                                    var gY: Float? = null

                                    when (active.corner) {
                                        ResizeCorner.TOP_LEFT -> {
                                            val rawL = (active.startX + dCanvasX).coerceAtMost(right - minW)
                                            val rawT = (active.startY + dCanvasY).coerceAtMost(bottom - minH)
                                            val sl = if (doSnap) findBestEdgeSnap(rawL, snapTargetsX, threshold) else SnapResult(rawL, null)
                                            val st = if (doSnap) findBestEdgeSnap(rawT, snapTargetsY, threshold) else SnapResult(rawT, null)
                                            left = sl.value.coerceAtMost(right - minW)
                                            top = st.value.coerceAtMost(bottom - minH)
                                            gX = sl.guide
                                            gY = st.guide
                                        }

                                        ResizeCorner.TOP_RIGHT -> {
                                            val rawR = max(left + minW, active.startX + active.startW + dCanvasX)
                                            val rawT = (active.startY + dCanvasY).coerceAtMost(bottom - minH)
                                            val sr = if (doSnap) findBestEdgeSnap(rawR, snapTargetsX, threshold) else SnapResult(rawR, null)
                                            val st = if (doSnap) findBestEdgeSnap(rawT, snapTargetsY, threshold) else SnapResult(rawT, null)
                                            right = max(left + minW, sr.value)
                                            top = st.value.coerceAtMost(bottom - minH)
                                            gX = sr.guide
                                            gY = st.guide
                                        }

                                        ResizeCorner.BOTTOM_LEFT -> {
                                            val rawL = (active.startX + dCanvasX).coerceAtMost(right - minW)
                                            val rawB = max(top + minH, active.startY + active.startH + dCanvasY)
                                            val sl = if (doSnap) findBestEdgeSnap(rawL, snapTargetsX, threshold) else SnapResult(rawL, null)
                                            val sb = if (doSnap) findBestEdgeSnap(rawB, snapTargetsY, threshold) else SnapResult(rawB, null)
                                            left = sl.value.coerceAtMost(right - minW)
                                            bottom = max(top + minH, sb.value)
                                            gX = sl.guide
                                            gY = sb.guide
                                        }

                                        ResizeCorner.BOTTOM_RIGHT -> {
                                            val rawR = max(left + minW, active.startX + active.startW + dCanvasX)
                                            val rawB = max(top + minH, active.startY + active.startH + dCanvasY)
                                            val sr = if (doSnap) findBestEdgeSnap(rawR, snapTargetsX, threshold) else SnapResult(rawR, null)
                                            val sb = if (doSnap) findBestEdgeSnap(rawB, snapTargetsY, threshold) else SnapResult(rawB, null)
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
                                    s.updateLayerBounds(
                                        index = active.layerIndex,
                                        x = left,
                                        y = top,
                                        width = finalW,
                                        height = finalH,
                                        inGesture = true
                                    )
                                    hudText = "X ${left.roundToInt()} · Y ${top.roundToInt()} · ${finalW.roundToInt()}×${finalH.roundToInt()}"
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
        val selectedLayer = state.selectedLayer
        val showZones = state.showTouchZones
        val zones = state.preset.touchZones
        val guideX = activeGuideX
        val guideY = activeGuideY

        Canvas(modifier = Modifier.fillMaxSize()) {
            val scaleX = size.width / vw
            val scaleY = size.height / vh

            // Optional dashed green Touch Zones overlay
            if (showZones && zones.isNotEmpty()) {
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                val strokeW = 1.2.dp.toPx()
                zones.forEach { zone ->
                    val topLeft = Offset(zone.x * scaleX, zone.y * scaleY)
                    val zSize = Size(zone.width * scaleX, zone.height * scaleY)
                    drawRect(
                        color = AetherColors.Green.copy(alpha = 0.12f),
                        topLeft = topLeft,
                        size = zSize
                    )
                    drawRect(
                        color = AetherColors.Green.copy(alpha = 0.90f),
                        topLeft = topLeft,
                        size = zSize,
                        style = Stroke(width = strokeW, pathEffect = dashEffect)
                    )
                }
            }

            // Active magnetic snap guides
            if (guideX != null) {
                val gx = guideX * scaleX
                drawLine(
                    color = AetherColors.Accent.copy(alpha = 0.85f),
                    start = Offset(gx, 0f),
                    end = Offset(gx, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            if (guideY != null) {
                val gy = guideY * scaleY
                drawLine(
                    color = AetherColors.Accent.copy(alpha = 0.85f),
                    start = Offset(0f, gy),
                    end = Offset(size.width, gy),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Selected layer bounding box & 4 corner resize handles
            if (selectedLayer != null) {
                val left = selectedLayer.x * scaleX
                val top = selectedLayer.y * scaleY
                val w = selectedLayer.width * scaleX
                val h = selectedLayer.height * scaleY
                val right = left + w
                val bottom = top + h

                drawRect(
                    color = AetherColors.Accent,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = Stroke(width = 1.2.dp.toPx())
                )

                val handleRadius = 4.5.dp.toPx()
                val handleStroke = 1.6.dp.toPx()
                val corners = listOf(
                    Offset(left, top),
                    Offset(right, top),
                    Offset(left, bottom),
                    Offset(right, bottom)
                )
                corners.forEach { pt ->
                    drawCircle(
                        color = AetherColors.OnAccent,
                        radius = handleRadius,
                        center = pt
                    )
                    drawCircle(
                        color = AetherColors.Accent,
                        radius = handleRadius,
                        center = pt,
                        style = Stroke(width = handleStroke)
                    )
                }
            }
        }

        val hud = hudText
        if (hud != null) {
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
                    text = hud,
                    style = AetherTypography.Mono.copy(color = AetherColors.Accent)
                )
            }
        }
    }
}

private fun hitTestTopmostLayer(
    state: WidgetBuilderState,
    canvasX: Float,
    canvasY: Float
): Int? {
    val layers = state.preset.layers
    for (idx in layers.lastIndex downTo 0) {
        val layer = layers[idx]
        if (state.layerAlpha(layer) <= 0.01f) continue
        if (state.isOuterFrameBorderLayer(layer) && state.selectedLayerIndex != idx) continue
        val pad = if (layer is ShapeLayer && layer.shape.equals("line", ignoreCase = true)) 8f else 4f
        val hit = canvasX >= layer.x - pad &&
            canvasX <= layer.x + layer.width + pad &&
            canvasY >= layer.y - pad &&
            canvasY <= layer.y + layer.height + pad
        if (hit) return idx
    }
    return null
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
