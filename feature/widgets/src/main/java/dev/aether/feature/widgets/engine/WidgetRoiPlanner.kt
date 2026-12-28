package dev.aether.feature.widgets.engine

import android.graphics.RectF
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Pixel bounding box with inclusive [left]/[top] and exclusive [right]/[bottom]. */
internal data class RoiRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val area: Long get() = width.toLong() * height.toLong()
    val byteCount: Long get() = area * 4L

    fun isEmpty(): Boolean = width <= 0 || height <= 0

    fun intersects(other: RoiRect): Boolean =
        left < other.right && right > other.left && top < other.bottom && bottom > other.top

    fun gapTo(other: RoiRect): Int {
        val dx = when {
            right < other.left -> other.left - right
            other.right < left -> left - other.right
            else -> 0
        }
        val dy = when {
            bottom < other.top -> other.top - bottom
            other.bottom < top -> top - other.bottom
            else -> 0
        }
        return max(dx, dy)
    }

    fun union(other: RoiRect): RoiRect = RoiRect(
        left = min(left, other.left),
        top = min(top, other.top),
        right = max(right, other.right),
        bottom = max(bottom, other.bottom)
    )

    fun padded(padPx: Int, maxW: Int, maxH: Int, avoidRects: List<RoiRect> = emptyList()): RoiRect {
        var l = (left - padPx).coerceIn(0, maxW)
        var t = (top - padPx).coerceIn(0, maxH)
        var r = (right + padPx).coerceIn(0, maxW)
        var b = (bottom + padPx).coerceIn(0, maxH)
        for (avoid in avoidRects) {
            if (avoid.isEmpty() || avoid == this) continue
            val overlapsY = top < avoid.bottom && bottom > avoid.top
            val overlapsX = left < avoid.right && right > avoid.left
            if (overlapsY) {
                if (avoid.right <= left) {
                    val safeLeft = (left - (left - avoid.right) / 2).coerceAtMost(left)
                    l = max(l, safeLeft)
                }
                if (avoid.left >= right) {
                    val safeRight = (right + (avoid.left - right) / 2).coerceAtLeast(right)
                    r = min(r, safeRight)
                }
            }
            if (overlapsX) {
                if (avoid.bottom <= top) {
                    val safeTop = (top - (top - avoid.bottom) / 2).coerceAtMost(top)
                    t = max(t, safeTop)
                }
                if (avoid.top >= bottom) {
                    val safeBottom = (bottom + (avoid.top - bottom) / 2).coerceAtLeast(bottom)
                    b = min(b, safeBottom)
                }
            }
        }
        return RoiRect(l, t, max(l, r), max(t, b))
    }

    fun clamped(maxW: Int, maxH: Int): RoiRect = RoiRect(
        left = left.coerceIn(0, maxW),
        top = top.coerceIn(0, maxH),
        right = right.coerceIn(0, maxW),
        bottom = bottom.coerceIn(0, maxH)
    )

    fun overlapArea(other: RoiRect): Long {
        val w = (min(right, other.right) - max(left, other.left)).coerceAtLeast(0)
        val h = (min(bottom, other.bottom) - max(top, other.top)).coerceAtLeast(0)
        return w.toLong() * h.toLong()
    }
}

internal data class HostOverlayRectDp(
    val leftDp: Float,
    val topDp: Float,
    val widthDp: Float,
    val heightDp: Float
)

internal data class PlannedRoi(
    val rect: RoiRect,
    val isPulseTarget: Boolean
)

internal enum class RoiFallbackReason {
    NONE,
    API_BELOW_31,
    NO_CHANGE,
    TOO_MANY_REGIONS,
    OVER_BYTE_BUDGET
}

internal data class RoiPlan(
    val regions: List<PlannedRoi>,
    val fallbackReason: RoiFallbackReason
) {
    val canUseRoi: Boolean
        get() = fallbackReason == RoiFallbackReason.NONE && regions.isNotEmpty()
}

internal object WidgetRoiPlanner {

    const val MIN_ROI_API_LEVEL = 31
    const val MAX_ROI_REGIONS = 2
    const val DEFAULT_DIFF_THRESHOLD = 4
    private const val CELL_SIZE = 8
    private const val MIN_BUTTON_VIRTUAL_DIM = 16f
    private const val MIN_PATH_BUTTON_VIRTUAL_DIM = 20f
    private const val MAX_BUTTON_FRACTION = 0.70f

    /**
     * Computes bounded ARGB_8888 dimensions strictly at or under [maxBytes] using consistent
     * floor truncation so callers never overshoot and resample twice.
     */
    fun computeBoundedDimensions(
        targetW: Int,
        targetH: Int,
        maxBytes: Int,
        minEdgePx: Int = 64
    ): Pair<Int, Int> {
        val safeTargetW = targetW.coerceAtLeast(1)
        val safeTargetH = targetH.coerceAtLeast(1)
        val safeMaxBytes = maxBytes.coerceAtLeast(4)
        val bytes = safeTargetW.toLong() * safeTargetH.toLong() * 4L
        if (bytes <= safeMaxBytes) return safeTargetW to safeTargetH

        val ratio = sqrt(safeMaxBytes.toDouble() / bytes.toDouble())
        val floorW = min(safeTargetW, minEdgePx).coerceAtLeast(1)
        val floorH = min(safeTargetH, minEdgePx).coerceAtLeast(1)
        var w = floor(safeTargetW * ratio).toInt().coerceAtLeast(floorW)
        var h = floor(safeTargetH * ratio).toInt().coerceAtLeast(floorH)

        while (w.toLong() * h.toLong() * 4L > safeMaxBytes && (w > 1 || h > 1)) {
            if (w >= h && w > 1) w-- else if (h > 1) h-- else w--
        }
        return w to h
    }

    /** Computes merge gap proportional to the shorter canvas edge so glyphs coalesce without merging adjacent buttons. */
    fun computeMergeGapPx(width: Int, height: Int): Int =
        max(6, (min(width, height) * 0.03f).roundToInt()).coerceAtMost(14)

    fun computePadPx(width: Int, height: Int): Int =
        max(4, (min(width, height) * 0.012f).roundToInt()).coerceAtMost(8)

    fun findDirtyRegions(
        fromPixels: IntArray,
        toPixels: IntArray,
        width: Int,
        height: Int,
        diffThreshold: Int = DEFAULT_DIFF_THRESHOLD,
        maxRegions: Int = MAX_ROI_REGIONS
    ): Pair<List<RoiRect>, RoiFallbackReason> {
        if (width <= 0 || height <= 0 || fromPixels.size != width * height || toPixels.size != width * height) {
            return emptyList<RoiRect>() to RoiFallbackReason.NO_CHANGE
        }
        val gridW = (width + CELL_SIZE - 1) / CELL_SIZE
        val gridH = (height + CELL_SIZE - 1) / CELL_SIZE
        val cellCount = gridW * gridH
        val dirty = BooleanArray(cellCount)
        val cellMinX = IntArray(cellCount) { Int.MAX_VALUE }
        val cellMinY = IntArray(cellCount) { Int.MAX_VALUE }
        val cellMaxX = IntArray(cellCount) { -1 }
        val cellMaxY = IntArray(cellCount) { -1 }
        var anyDirty = false

        var idx = 0
        for (y in 0 until height) {
            val gy = (y / CELL_SIZE) * gridW
            for (x in 0 until width) {
                val p1 = fromPixels[idx]
                val p2 = toPixels[idx]
                idx++
                if (p1 == p2) continue
                if (!exceedsChannelThreshold(p1, p2, diffThreshold)) continue
                anyDirty = true
                val ci = gy + (x / CELL_SIZE)
                dirty[ci] = true
                if (x < cellMinX[ci]) cellMinX[ci] = x
                if (y < cellMinY[ci]) cellMinY[ci] = y
                if (x > cellMaxX[ci]) cellMaxX[ci] = x
                if (y > cellMaxY[ci]) cellMaxY[ci] = y
            }
        }
        if (!anyDirty) {
            return emptyList<RoiRect>() to RoiFallbackReason.NO_CHANGE
        }

        val visited = BooleanArray(cellCount)
        val queue = IntArray(cellCount)
        val boxes = ArrayList<RoiRect>(8)

        for (start in 0 until cellCount) {
            if (!dirty[start] || visited[start]) continue
            visited[start] = true
            var head = 0
            var tail = 0
            queue[tail++] = start
            var minX = cellMinX[start]
            var minY = cellMinY[start]
            var maxX = cellMaxX[start]
            var maxY = cellMaxY[start]

            while (head < tail) {
                val cur = queue[head++]
                val cx = cur % gridW
                val cy = cur / gridW
                for (ny in max(0, cy - 1)..min(gridH - 1, cy + 1)) {
                    val rowOff = ny * gridW
                    for (nx in max(0, cx - 1)..min(gridW - 1, cx + 1)) {
                        val ni = rowOff + nx
                        if (!dirty[ni] || visited[ni]) continue
                        visited[ni] = true
                        queue[tail++] = ni
                        if (cellMinX[ni] < minX) minX = cellMinX[ni]
                        if (cellMinY[ni] < minY) minY = cellMinY[ni]
                        if (cellMaxX[ni] > maxX) maxX = cellMaxX[ni]
                        if (cellMaxY[ni] > maxY) maxY = cellMaxY[ni]
                    }
                }
            }
            boxes.add(RoiRect(minX, minY, maxX + 1, maxY + 1))
        }

        val merged = mergeNearbyBoxes(boxes, computeMergeGapPx(width, height))
        return if (merged.size > maxRegions) {
            merged to RoiFallbackReason.TOO_MANY_REGIONS
        } else {
            merged to RoiFallbackReason.NONE
        }
    }

    private fun exceedsChannelThreshold(a: Int, b: Int, threshold: Int): Boolean {
        val da = abs(((a ushr 24) and 0xFF) - ((b ushr 24) and 0xFF))
        if (da > threshold) return true
        val dr = abs(((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF))
        if (dr > threshold) return true
        val dg = abs(((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF))
        if (dg > threshold) return true
        val db = abs((a and 0xFF) - (b and 0xFF))
        return db > threshold
    }

    private fun mergeNearbyBoxes(input: List<RoiRect>, maxGapPx: Int): List<RoiRect> {
        val list = input.toMutableList()
        var mergedAny = true
        while (mergedAny) {
            mergedAny = false
            var i = 0
            while (i < list.size) {
                var j = i + 1
                while (j < list.size) {
                    if (list[i].gapTo(list[j]) <= maxGapPx) {
                        list[i] = list[i].union(list[j])
                        list.removeAt(j)
                        mergedAny = true
                    } else {
                        j++
                    }
                }
                i++
            }
        }
        return list
    }

    /** Collects non-backdrop button-sized [ShapeLayer] and filled [PathLayer] rects in virtual preset coordinates. */
    fun collectButtonCandidateRects(
        preset: WidgetPreset,
        virtualW: Float = preset.canvas.width,
        virtualH: Float = preset.canvas.height
    ): List<RectF> {
        val out = ArrayList<RectF>()
        collectShapes(preset.layers, 0f, 0f, virtualW, virtualH, out)
        return out
    }

    private fun collectShapes(
        layers: List<WidgetLayer>,
        offsetX: Float,
        offsetY: Float,
        virtualW: Float,
        virtualH: Float,
        out: MutableList<RectF>
    ) {
        for (layer in layers) {
            when (layer) {
                is ShapeLayer -> {
                    if (!layer.maskMode.equals("none", ignoreCase = true)) continue
                    if (layer.shape.equals("bar", ignoreCase = true)) continue
                    if (!layer.rotation.isNullOrBlank() && layer.rotation != "0") continue
                    val hasFill = !layer.fillColor.isNullOrBlank() || layer.fillGradient != null || !layer.fillImage.isNullOrBlank()
                    val hasStroke = layer.strokeWidth > 0f && (!layer.strokeColor.isNullOrBlank() || layer.strokeGradient != null)
                    if (!hasFill && !hasStroke) continue
                    if (layer.width < MIN_BUTTON_VIRTUAL_DIM || layer.height < MIN_BUTTON_VIRTUAL_DIM) continue
                    if (layer.width >= virtualW * MAX_BUTTON_FRACTION || layer.height >= virtualH * MAX_BUTTON_FRACTION) continue
                    val x = offsetX + layer.x
                    val y = offsetY + layer.y
                    out.add(RectF(x, y, x + layer.width, y + layer.height))
                }
                is PathLayer -> {
                    if (!layer.maskMode.equals("none", ignoreCase = true)) continue
                    if (!layer.rotation.isNullOrBlank() && layer.rotation != "0") continue
                    val hasFill = !layer.fillColor.isNullOrBlank() || layer.fillGradient != null
                    if (!hasFill) continue
                    if (layer.width < MIN_PATH_BUTTON_VIRTUAL_DIM || layer.height < MIN_PATH_BUTTON_VIRTUAL_DIM) continue
                    if (layer.width >= virtualW * MAX_BUTTON_FRACTION || layer.height >= virtualH * MAX_BUTTON_FRACTION) continue
                    val x = offsetX + layer.x
                    val y = offsetY + layer.y
                    out.add(RectF(x, y, x + layer.width, y + layer.height))
                }
                is GroupLayer -> {
                    if (!layer.rotation.isNullOrBlank() && layer.rotation != "0") continue
                    if (!layer.layoutMode.equals("free", ignoreCase = true)) continue
                    collectShapes(layer.children, offsetX + layer.x, offsetY + layer.y, virtualW, virtualH, out)
                }
                else -> Unit
            }
        }
    }

    /** Maps a virtual-space rectangle through [transform] into clamped pixel coordinates. */
    fun virtualRectToPixelRect(
        rect: RectF,
        transform: WidgetRenderTransform,
        maxW: Int,
        maxH: Int
    ): RoiRect {
        val (l, t) = transform.virtualToOutput(rect.left, rect.top)
        val (r, b) = transform.virtualToOutput(rect.right, rect.bottom)
        return RoiRect(
            left = floor(min(l, r)).toInt(),
            top = floor(min(t, b)).toInt(),
            right = kotlin.math.ceil(max(l, r)).toInt(),
            bottom = kotlin.math.ceil(max(t, b)).toInt()
        ).clamped(maxW, maxH)
    }

    /**
     * Resolves the visual button pixel rect to pulse during media/volume taps.
     * Prefers matching a [ShapeLayer] overlapping [tappedZoneVirtual]; falls back to button-like dirty ROIs.
     */
    fun resolveButtonRectPx(
        buttonCandidatesPx: List<RoiRect>,
        tappedZonePx: RoiRect?,
        dirtyRegions: List<RoiRect>
    ): RoiRect? {
        if (tappedZonePx != null && !tappedZonePx.isEmpty()) {
            var bestContained: RoiRect? = null
            var bestContainedOverlap = 0L
            var bestPartial: RoiRect? = null
            var bestPartialOverlap = 0L
            for (cand in buttonCandidatesPx) {
                if (cand.isEmpty() || !isButtonLikeAspect(cand)) continue
                val overlap = cand.overlapArea(tappedZonePx)
                if (overlap <= 0L) continue
                val candRatio = overlap.toFloat() / cand.area.coerceAtLeast(1L).toFloat()
                val zoneRatio = overlap.toFloat() / tappedZonePx.area.coerceAtLeast(1L).toFloat()
                if (candRatio >= 0.65f) {
                    if (bestContained == null ||
                        overlap > bestContainedOverlap ||
                        (overlap == bestContainedOverlap && cand.area < bestContained.area)
                    ) {
                        bestContainedOverlap = overlap
                        bestContained = cand
                    }
                } else if (candRatio >= 0.25f || zoneRatio >= 0.35f) {
                    if (bestPartial == null ||
                        overlap > bestPartialOverlap ||
                        (overlap == bestPartialOverlap && cand.area < bestPartial.area)
                    ) {
                        bestPartialOverlap = overlap
                        bestPartial = cand
                    }
                }
            }
            val bestShape = bestContained ?: bestPartial
            if (bestShape != null) return bestShape

            val dirtyMatch = dirtyRegions.firstOrNull { !it.isEmpty() && it.intersects(tappedZonePx) }
            if (dirtyMatch != null) return dirtyMatch
            return null
        }

        val buttonLikeDirty = dirtyRegions
            .filter { isButtonLikeAspect(it) }
            .minByOrNull { it.area }
            ?: return null

        val enclosingShape = buttonCandidatesPx
            .filter { !it.isEmpty() && it.intersects(buttonLikeDirty) }
            .filter { cand ->
                cand.overlapArea(buttonLikeDirty).toFloat() / buttonLikeDirty.area.coerceAtLeast(1L).toFloat() >= 0.75f
            }
            .minByOrNull { it.area }

        return enclosingShape ?: buttonLikeDirty
    }

    internal fun isButtonLikeAspect(rect: RoiRect): Boolean {
        if (rect.isEmpty()) return false
        val aspect = rect.width.toFloat() / rect.height.toFloat()
        return aspect in 0.35f..2.6f
    }

    fun planRoiTransition(
        fromPixels: IntArray,
        toPixels: IntArray,
        width: Int,
        height: Int,
        sdkInt: Int,
        maxBytes: Int,
        pulseScale: Boolean,
        buttonRectPx: RoiRect? = null,
        avoidRectsForPulse: List<RoiRect> = emptyList(),
        diffThreshold: Int = DEFAULT_DIFF_THRESHOLD,
        precomputedDirty: Pair<List<RoiRect>, RoiFallbackReason>? = null,
        maxRegions: Int = MAX_ROI_REGIONS,
        minApiLevel: Int = MIN_ROI_API_LEVEL
    ): RoiPlan {
        if (sdkInt < minApiLevel) {
            return RoiPlan(emptyList(), RoiFallbackReason.API_BELOW_31)
        }

        val (dirty, status) = precomputedDirty ?: findDirtyRegions(
            fromPixels = fromPixels,
            toPixels = toPixels,
            width = width,
            height = height,
            diffThreshold = diffThreshold,
            maxRegions = maxRegions
        )
        if (status == RoiFallbackReason.TOO_MANY_REGIONS) {
            return RoiPlan(emptyList(), RoiFallbackReason.TOO_MANY_REGIONS)
        }

        val padPx = computePadPx(width, height)
        if (status == RoiFallbackReason.NO_CHANGE) {
            if (pulseScale && buttonRectPx != null && !buttonRectPx.isEmpty()) {
                val padded = buttonRectPx.padded(padPx, width, height, avoidRectsForPulse)
                if (padded.isEmpty()) return RoiPlan(emptyList(), RoiFallbackReason.NO_CHANGE)
                return if (padded.byteCount <= maxBytes) {
                    RoiPlan(listOf(PlannedRoi(padded, isPulseTarget = true)), RoiFallbackReason.NONE)
                } else {
                    RoiPlan(emptyList(), RoiFallbackReason.OVER_BYTE_BUDGET)
                }
            }
            return RoiPlan(emptyList(), RoiFallbackReason.NO_CHANGE)
        }

        val baseEntries = dirty.map { roi ->
            val shouldPulse = pulseScale &&
                buttonRectPx != null &&
                !buttonRectPx.isEmpty() &&
                roi.intersects(buttonRectPx)
            val baseRect = if (shouldPulse) roi.union(buttonRectPx!!) else roi
            baseRect to shouldPulse
        }

        val planned = baseEntries.mapIndexed { idx, (baseRect, shouldPulse) ->
            val siblingBases = baseEntries.mapIndexedNotNull { otherIdx, (otherRect, _) ->
                if (otherIdx != idx && !otherRect.intersects(baseRect)) otherRect else null
            }
            val avoid = if (shouldPulse) {
                avoidRectsForPulse.filter { !it.intersects(baseRect) } + siblingBases
            } else {
                siblingBases
            }
            PlannedRoi(
                rect = baseRect.padded(padPx, width, height, avoid),
                isPulseTarget = shouldPulse
            )
        }.toMutableList()

        // Ensure no overlapping padded overlays compete for the same pixels; cross-region merge disables pulse.
        var mergedAnyOverlap = true
        while (mergedAnyOverlap) {
            mergedAnyOverlap = false
            var i = 0
            while (i < planned.size) {
                var j = i + 1
                while (j < planned.size) {
                    if (planned[i].rect.intersects(planned[j].rect)) {
                        val mergedRect = planned[i].rect.union(planned[j].rect)
                        planned[i] = PlannedRoi(mergedRect, isPulseTarget = false)
                        planned.removeAt(j)
                        mergedAnyOverlap = true
                    } else {
                        j++
                    }
                }
                i++
            }
        }

        // Volume Up/Down often updates a bar/readout disjoint from the tapped button; add a disjoint ROI slot to pulse it.
        if (pulseScale &&
            buttonRectPx != null &&
            !buttonRectPx.isEmpty() &&
            planned.none { it.isPulseTarget } &&
            planned.size < maxRegions
        ) {
            val existingRects = planned.map { it.rect }
            if (existingRects.none { it.intersects(buttonRectPx) }) {
                val avoid = avoidRectsForPulse.filter { !it.intersects(buttonRectPx) } + existingRects
                val btnPadded = buttonRectPx.padded(padPx, width, height, avoid)
                val usedBytes = planned.sumOf { it.rect.byteCount }
                if (!btnPadded.isEmpty() &&
                    existingRects.none { it.intersects(btnPadded) } &&
                    usedBytes + btnPadded.byteCount <= maxBytes
                ) {
                    planned.add(PlannedRoi(btnPadded, isPulseTarget = true))
                }
            }
        }

        if (planned.size > maxRegions) {
            return RoiPlan(emptyList(), RoiFallbackReason.TOO_MANY_REGIONS)
        }
        val totalBytes = planned.sumOf { it.rect.byteCount }
        if (totalBytes > maxBytes) {
            return RoiPlan(emptyList(), RoiFallbackReason.OVER_BYTE_BUDGET)
        }
        return RoiPlan(planned, RoiFallbackReason.NONE)
    }

    /**
     * Maps a full-res pixel [roi] inside a ([targetW] x [targetH]) bitmap to dp bounds matching
     * an ImageView with `scaleType="fitCenter"` inside ([hostWidthDp] x [hostHeightDp]).
     */
    fun computeHostOverlayRectDp(
        roi: RoiRect,
        targetW: Int,
        targetH: Int,
        hostWidthDp: Float,
        hostHeightDp: Float
    ): HostOverlayRectDp {
        val safeTargetW = targetW.coerceAtLeast(1).toFloat()
        val safeTargetH = targetH.coerceAtLeast(1).toFloat()
        val safeHostW = hostWidthDp.coerceAtLeast(1f)
        val safeHostH = hostHeightDp.coerceAtLeast(1f)
        val scale = min(safeHostW / safeTargetW, safeHostH / safeTargetH)
        val drawnW = safeTargetW * scale
        val drawnH = safeTargetH * scale
        val offsetX = (safeHostW - drawnW) * 0.5f
        val offsetY = (safeHostH - drawnH) * 0.5f
        return HostOverlayRectDp(
            leftDp = offsetX + roi.left * scale,
            topDp = offsetY + roi.top * scale,
            widthDp = roi.width * scale,
            heightDp = roi.height * scale
        )
    }

    /**
     * Synthesizes an opaque local backdrop behind a button ROI from its perimeter ring using
     * solid fill (uniform cards) or Coons-patch bilinear blending (smooth gradients).
     * Returns `null` if any perimeter pixel is translucent or high-variance so callers skip pulsing
     * instead of drawing an ugly opaque patch over glass, wallpaper, or adjacent buttons.
     */
    fun buildCoonsBackdropPixels(
        cropPixels: IntArray,
        width: Int,
        height: Int,
        minAlpha: Int = 250,
        maxEdgeSpread: Int = 40
    ): IntArray? {
        if (width < 3 || height < 3 || cropPixels.size != width * height) return null

        var minR = 255
        var maxR = 0
        var minG = 255
        var maxG = 0
        var minB = 255
        var maxB = 0
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0

        fun inspect(px: Int): Boolean {
            val a = (px ushr 24) and 0xFF
            if (a < minAlpha) return false
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            if (r < minR) minR = r
            if (r > maxR) maxR = r
            if (g < minG) minG = g
            if (g > maxG) maxG = g
            if (b < minB) minB = b
            if (b > maxB) maxB = b
            sumR += r
            sumG += g
            sumB += b
            count++
            return true
        }

        val lastRowOff = (height - 1) * width
        for (x in 0 until width) {
            if (!inspect(cropPixels[x])) return null
            if (!inspect(cropPixels[lastRowOff + x])) return null
        }
        for (y in 1 until height - 1) {
            val rowOff = y * width
            if (!inspect(cropPixels[rowOff])) return null
            if (!inspect(cropPixels[rowOff + width - 1])) return null
        }

        val spread = max(maxR - minR, max(maxG - minG, maxB - minB))
        if (spread > maxEdgeSpread) return null

        if (spread <= 6 && count > 0) {
            val avgR = (sumR / count).toInt().coerceIn(0, 255)
            val avgG = (sumG / count).toInt().coerceIn(0, 255)
            val avgB = (sumB / count).toInt().coerceIn(0, 255)
            val solid = (0xFF shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
            return IntArray(width * height) { solid }
        }

        val tl = cropPixels[0]
        val tr = cropPixels[width - 1]
        val bl = cropPixels[lastRowOff]
        val br = cropPixels[lastRowOff + width - 1]

        val out = IntArray(width * height)
        val invW = 1f / (width - 1).toFloat()
        val invH = 1f / (height - 1).toFloat()

        val tlR = (tl ushr 16) and 0xFF
        val tlG = (tl ushr 8) and 0xFF
        val tlB = tl and 0xFF
        val trR = (tr ushr 16) and 0xFF
        val trG = (tr ushr 8) and 0xFF
        val trB = tr and 0xFF
        val blR = (bl ushr 16) and 0xFF
        val blG = (bl ushr 8) and 0xFF
        val blB = bl and 0xFF
        val brR = (br ushr 16) and 0xFF
        val brG = (br ushr 8) and 0xFF
        val brB = br and 0xFF

        for (y in 0 until height) {
            val v = y * invH
            val oneMinusV = 1f - v
            val rowOff = y * width
            val lPx = cropPixels[rowOff]
            val rPx = cropPixels[rowOff + width - 1]
            val lR = (lPx ushr 16) and 0xFF
            val lG = (lPx ushr 8) and 0xFF
            val lB = lPx and 0xFF
            val rR = (rPx ushr 16) and 0xFF
            val rG = (rPx ushr 8) and 0xFF
            val rB = rPx and 0xFF

            for (x in 0 until width) {
                val u = x * invW
                val oneMinusU = 1f - u
                val tPx = cropPixels[x]
                val bPx = cropPixels[lastRowOff + x]
                val tR = (tPx ushr 16) and 0xFF
                val tG = (tPx ushr 8) and 0xFF
                val tB = tPx and 0xFF
                val bR = (bPx ushr 16) and 0xFF
                val bG = (bPx ushr 8) and 0xFF
                val bB = bPx and 0xFF

                val bilR = oneMinusU * oneMinusV * tlR + u * oneMinusV * trR + oneMinusU * v * blR + u * v * brR
                val bilG = oneMinusU * oneMinusV * tlG + u * oneMinusV * trG + oneMinusU * v * blG + u * v * brG
                val bilB = oneMinusU * oneMinusV * tlB + u * oneMinusV * trB + oneMinusU * v * blB + u * v * brB

                val cr = (oneMinusU * lR + u * rR + oneMinusV * tR + v * bR - bilR).roundToInt().coerceIn(0, 255)
                val cg = (oneMinusU * lG + u * rG + oneMinusV * tG + v * bG - bilG).roundToInt().coerceIn(0, 255)
                val cb = (oneMinusU * lB + u * rB + oneMinusV * tB + v * bB - bilB).roundToInt().coerceIn(0, 255)
                out[rowOff + x] = (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
            }
        }
        return out
    }
}
