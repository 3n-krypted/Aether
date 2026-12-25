package dev.aether.feature.widgets.ui

import dev.aether.feature.widgets.engine.WidgetStyleApplier
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShadowSpec
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal sealed interface TransformTarget {
    data class Single(val path: List<Int>) : TransformTarget
    data class Multi(val paths: Set<List<Int>>) : TransformTarget
    data object AllContent : TransformTarget
}

internal enum class LayerAlignMode(val key: String) {
    LEFT("left"),
    CENTER_H("center_h"),
    RIGHT("right"),
    TOP("top"),
    CENTER_V("center_v"),
    BOTTOM("bottom");

    companion object {
        fun fromKey(key: String): LayerAlignMode? {
            val normalized = key.trim().lowercase(Locale.US)
            return entries.firstOrNull { it.key == normalized }
        }
    }
}

internal enum class TransformAxis {
    WIDTH,
    HEIGHT
}

internal data class LayerBounds(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height
    val centerX: Float get() = x + width * 0.5f
    val centerY: Float get() = y + height * 0.5f
}

internal data class TransformBaseline(
    val preset: WidgetPreset,
    val target: TransformTarget,
    val paths: List<List<Int>>,
    val bounds: LayerBounds
)

/**
 * Pure, baseline-driven geometry & transform engine for Build mode.
 *
 * Every transform reads from an immutable [TransformBaseline] (or starting [WidgetPreset])
 * so intra-gesture drags and repeated slider adjustments never accumulate rounding drift
 * or inflate thin child layers (e.g., 4f AGENDA_CARD accent pill, 1.5–4f ANALOG_CLOCK hands).
 */
internal object LayerTransformEngine {

    private const val EPSILON = 0.0005f
    private const val DEFAULT_MIN_DIM = 12f
    private const val DEFAULT_CHILD_MIN_DIM = 6f
    private const val DEFAULT_TEXT_MIN_W = 4f
    private const val DEFAULT_LINE_MIN_H = 2f
    private const val THIN_FLOOR = 0.5f

    fun roundHalf(value: Float): Float = (value * 2f).roundToInt() / 2f

    private fun roundTenth(value: Float): Float = (value * 10f).roundToInt() / 10f

    fun minDimensionFor(layer: WidgetLayer, isWidth: Boolean, isChild: Boolean = false): Float {
        val isLine = layer is ShapeLayer && layer.shape.equals("line", ignoreCase = true)
        val baseDim = if (isWidth) layer.width else layer.height
        if (baseDim <= 0f) return 0f
        val defaultMin = when {
            isWidth && layer is TextLayer -> DEFAULT_TEXT_MIN_W
            !isWidth && isLine -> DEFAULT_LINE_MIN_H
            isChild -> DEFAULT_CHILD_MIN_DIM
            else -> DEFAULT_MIN_DIM
        }
        return if (baseDim < defaultMin) THIN_FLOOR else defaultMin
    }

    internal fun childFloorForScale(baseDim: Float, defaultMin: Float, scale: Float): Float {
        if (baseDim <= 0f) return 0f
        if (scale >= 1f) {
            return THIN_FLOOR
        }
        return if (baseDim < defaultMin) {
            THIN_FLOOR
        } else {
            min(defaultMin, max(THIN_FLOOR, baseDim * scale))
        }
    }

    fun getLayerAtPath(preset: WidgetPreset, path: List<Int>): WidgetLayer? {
        if (path.isEmpty()) return null
        var current: WidgetLayer = preset.layers.getOrNull(path[0]) ?: return null
        for (i in 1 until path.size) {
            val group = current as? GroupLayer ?: return null
            current = group.children.getOrNull(path[i]) ?: return null
        }
        return current
    }

    fun parentOffsetForPath(preset: WidgetPreset, path: List<Int>): Pair<Float, Float> {
        if (path.size <= 1) return 0f to 0f
        var ox = 0f
        var oy = 0f
        var current: WidgetLayer = preset.layers.getOrNull(path[0]) ?: return 0f to 0f
        for (i in 1 until path.size) {
            val group = current as? GroupLayer ?: return ox to oy
            ox += group.x
            oy += group.y
            current = group.children.getOrNull(path[i]) ?: return ox to oy
        }
        return ox to oy
    }

    fun isPathLocked(preset: WidgetPreset, path: List<Int>): Boolean {
        if (path.isEmpty()) return false
        var current: WidgetLayer = preset.layers.getOrNull(path[0]) ?: return false
        if (current.locked) return true
        for (i in 1 until path.size) {
            val group = current as? GroupLayer ?: return current.locked
            current = group.children.getOrNull(path[i]) ?: return false
            if (current.locked) return true
        }
        return false
    }

    fun validatePath(preset: WidgetPreset, path: List<Int>?): List<Int>? {
        if (path.isNullOrEmpty()) return null
        return if (getLayerAtPath(preset, path) != null) path.toList() else null
    }

    fun validateOrClampPath(preset: WidgetPreset, path: List<Int>?): List<Int>? {
        if (path.isNullOrEmpty()) return null
        val rootIdx = path[0]
        var current: WidgetLayer = preset.layers.getOrNull(rootIdx) ?: return null
        val valid = mutableListOf(rootIdx)
        for (i in 1 until path.size) {
            val group = current as? GroupLayer ?: break
            val childIdx = path[i]
            val child = group.children.getOrNull(childIdx) ?: break
            valid.add(childIdx)
            current = child
        }
        return valid
    }

    fun replaceLayerAtPath(
        preset: WidgetPreset,
        path: List<Int>,
        transform: (WidgetLayer) -> WidgetLayer
    ): WidgetPreset {
        if (path.isEmpty()) return preset
        val rootIdx = path[0]
        val root = preset.layers.getOrNull(rootIdx) ?: return preset
        val updatedRoot = replaceInLayer(root, path, 1, transform)
        if (updatedRoot === root) return preset
        val mutable = preset.layers.toMutableList()
        mutable[rootIdx] = updatedRoot
        return preset.copy(layers = mutable)
    }

    private fun replaceInLayer(
        current: WidgetLayer,
        path: List<Int>,
        depth: Int,
        transform: (WidgetLayer) -> WidgetLayer
    ): WidgetLayer {
        if (depth >= path.size) {
            return transform(current)
        }
        val group = current as? GroupLayer ?: return current
        val childIdx = path[depth]
        val child = group.children.getOrNull(childIdx) ?: return current
        val updatedChild = replaceInLayer(child, path, depth + 1, transform)
        if (updatedChild === child) return current
        val mutableChildren = group.children.toMutableList()
        mutableChildren[childIdx] = updatedChild
        return group.copy(children = mutableChildren)
    }

    fun applyGroupLayout(group: GroupLayer): GroupLayer {
        val mode = group.layoutMode.lowercase(Locale.US)
        if ((mode != "row" && mode != "column") || group.children.isEmpty()) return group
        val gap = group.spacing.coerceAtLeast(0f)
        val crossSize = if (mode == "row") {
            group.children.maxOf { it.height }.coerceAtLeast(1f)
        } else {
            group.children.maxOf { it.width }.coerceAtLeast(1f)
        }
        var cursor = 0f
        val laidOut = group.children.map { child ->
            val nx: Float
            val ny: Float
            if (mode == "row") {
                nx = roundHalf(cursor)
                ny = roundHalf(
                    when (group.alignItems.lowercase(Locale.US)) {
                        "start" -> 0f
                        "end" -> (crossSize - child.height).coerceAtLeast(0f)
                        else -> (crossSize - child.height) * 0.5f
                    }
                )
                cursor += child.width + gap
            } else {
                ny = roundHalf(cursor)
                nx = roundHalf(
                    when (group.alignItems.lowercase(Locale.US)) {
                        "start" -> 0f
                        "end" -> (crossSize - child.width).coerceAtLeast(0f)
                        else -> (crossSize - child.width) * 0.5f
                    }
                )
                cursor += child.height + gap
            }
            withBounds(child, nx, ny, child.width, child.height)
        }
        val mainSize = (cursor - gap).coerceAtLeast(1f)
        val nextW = roundHalf(if (mode == "row") mainSize else crossSize)
        val nextH = roundHalf(if (mode == "row") crossSize else mainSize)
        if (laidOut == group.children && nextW == group.width && nextH == group.height) {
            return group
        }
        return group.copy(children = laidOut, width = nextW, height = nextH)
    }

    fun applyGroupLayoutRecursive(layers: List<WidgetLayer>): List<WidgetLayer> {
        var changed = false
        val mapped = layers.map { layer ->
            if (layer is GroupLayer) {
                val laidOutChildren = applyGroupLayoutRecursive(layer.children)
                val withChildren = if (laidOutChildren !== layer.children) {
                    layer.copy(children = laidOutChildren)
                } else {
                    layer
                }
                val result = applyGroupLayout(withChildren)
                if (result !== layer) changed = true
                result
            } else {
                layer
            }
        }
        return if (changed) mapped else layers
    }

    fun applyAncestorLayouts(preset: WidgetPreset, path: List<Int>): WidgetPreset {
        if (path.size <= 1) return preset
        var current = preset
        for (depth in (path.size - 1) downTo 1) {
            val ancestorPath = path.subList(0, depth)
            current = replaceLayerAtPath(current, ancestorPath) { layer ->
                if (layer is GroupLayer) applyGroupLayout(layer) else layer
            }
        }
        return current
    }

    private fun applyAncestorsForPaths(preset: WidgetPreset, paths: Collection<List<Int>>): WidgetPreset {
        val ancestors = mutableSetOf<List<Int>>()
        for (path in paths) {
            for (depth in 1 until path.size) {
                ancestors.add(path.subList(0, depth))
            }
        }
        if (ancestors.isEmpty()) return preset
        var current = preset
        for (ancPath in ancestors.sortedByDescending { it.size }) {
            current = replaceLayerAtPath(current, ancPath) { layer ->
                if (layer is GroupLayer) applyGroupLayout(layer) else layer
            }
        }
        return current
    }

    fun fitGroupBoundsToChildren(group: GroupLayer): GroupLayer {
        if (group.children.isEmpty()) return group
        val mode = group.layoutMode.lowercase(Locale.US)
        if (mode == "row" || mode == "column") {
            return applyGroupLayout(group)
        }
        // Avoid shifting pivot silently on flipped or dynamically rotated groups.
        val staticRot = when {
            group.rotation.isNullOrBlank() -> 0f
            else -> group.rotation.trim().toFloatOrNull()
        }
        val minX = group.children.minOf { it.x }
        val minY = group.children.minOf { it.y }
        val maxR = group.children.maxOf { it.x + it.width }
        val maxB = group.children.maxOf { it.y + it.height }
        val newW = roundHalf(max(1f, maxR - minX))
        val newH = roundHalf(max(1f, maxB - minY))
        if (abs(minX) < 0.001f && abs(minY) < 0.001f &&
            abs(newW - group.width) < 0.001f && abs(newH - group.height) < 0.001f
        ) {
            return group
        }
        if (group.flipX || group.flipY || staticRot == null) {
            return group
        }

        val shiftX = roundHalf(minX)
        val shiftY = roundHalf(minY)
        val shiftedChildren = group.children.map { child ->
            if (abs(shiftX) < 0.001f && abs(shiftY) < 0.001f) {
                child
            } else {
                withBounds(child, roundHalf(child.x - shiftX), roundHalf(child.y - shiftY), child.width, child.height)
            }
        }

        val px = group.pivotX
        val py = group.pivotY
        val oldPivotX = group.x + group.width * px
        val oldPivotY = group.y + group.height * py
        val localShiftX = (newW - group.width) * px + shiftX
        val localShiftY = (newH - group.height) * py + shiftY
        val nextX: Float
        val nextY: Float
        if (abs(staticRot) < 0.01f) {
            nextX = roundHalf(group.x + shiftX)
            nextY = roundHalf(group.y + shiftY)
        } else {
            val rad = Math.toRadians(staticRot.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val rotDx = localShiftX * cosA - localShiftY * sinA
            val rotDy = localShiftX * sinA + localShiftY * cosA
            val newPivotX = oldPivotX + rotDx
            val newPivotY = oldPivotY + rotDy
            nextX = roundHalf(newPivotX - newW * px)
            nextY = roundHalf(newPivotY - newH * py)
        }

        return group.copy(
            x = nextX,
            y = nextY,
            width = newW,
            height = newH,
            children = shiftedChildren
        )
    }

    private fun isMaskLayer(layer: WidgetLayer): Boolean =
        (layer is ShapeLayer && !layer.maskMode.equals("none", ignoreCase = true)) ||
            (layer is PathLayer && !layer.maskMode.equals("none", ignoreCase = true)) ||
            (layer is TextLayer && !layer.maskMode.equals("none", ignoreCase = true))

    private fun hasVisibleShapeFill(layer: ShapeLayer): Boolean =
        layer.fillGradient != null || WidgetStyleApplier.hasVisibleColor(layer.fillColor)

    fun outerFrameBorderIndices(preset: WidgetPreset): Set<Int> {
        val vw = preset.canvas.width.coerceAtLeast(1f)
        val vh = preset.canvas.height.coerceAtLeast(1f)
        val out = mutableSetOf<Int>()
        preset.layers.forEachIndexed { idx, layer ->
            if (layer is ShapeLayer &&
                layer.maskMode.equals("none", ignoreCase = true) &&
                WidgetStyleApplier.isOuterFrameBorder(layer, vw, vh)
            ) {
                out.add(idx)
            }
        }
        return out
    }

    fun outerBackdropIndices(preset: WidgetPreset): Set<Int> {
        val vw = preset.canvas.width.coerceAtLeast(1f)
        val vh = preset.canvas.height.coerceAtLeast(1f)
        val isTransparentCanvas = WidgetStyleApplier.isTransparentCanvas(preset)
        val borders = outerFrameBorderIndices(preset)
        val out = mutableSetOf<Int>()
        var seenNonBackdrop = false
        preset.layers.forEachIndexed { idx, layer ->
            val mask = isMaskLayer(layer)
            val border = idx in borders
            val isBackdropCandidate = !seenNonBackdrop && !mask && !border
            val isCircleBackdrop = isBackdropCandidate && isTransparentCanvas &&
                layer is ShapeLayer &&
                layer.fillImage.isNullOrBlank() &&
                hasVisibleShapeFill(layer) &&
                WidgetStyleApplier.isFullCircleBackdrop(layer, vw, vh)
            val isRectBackdrop = isBackdropCandidate && !isCircleBackdrop &&
                layer is ShapeLayer &&
                WidgetStyleApplier.isOuterBackdrop(layer, vw, vh)
            if (isCircleBackdrop || isRectBackdrop) {
                out.add(idx)
            } else if (!mask && !border) {
                seenNonBackdrop = true
            }
        }
        return out
    }

    fun allContentRootIndices(preset: WidgetPreset): List<Int> {
        val excluded = outerFrameBorderIndices(preset) + outerBackdropIndices(preset)
        return preset.layers.indices.filter { idx ->
            idx !in excluded && !preset.layers[idx].locked
        }
    }

    fun resolveTargetPaths(preset: WidgetPreset, target: TransformTarget): List<List<Int>> {
        val rawPaths: List<List<Int>> = when (target) {
            is TransformTarget.Single -> {
                val valid = validatePath(preset, target.path) ?: return emptyList()
                if (isPathLocked(preset, valid)) return emptyList()
                listOf(valid)
            }
            is TransformTarget.Multi -> {
                val borders = outerFrameBorderIndices(preset)
                target.paths.mapNotNull { path ->
                    val valid = validatePath(preset, path) ?: return@mapNotNull null
                    if (isPathLocked(preset, valid)) return@mapNotNull null
                    if (valid.size == 1 && valid[0] in borders) return@mapNotNull null
                    valid
                }
            }
            TransformTarget.AllContent -> allContentRootIndices(preset).map { listOf(it) }
        }
        if (rawPaths.size <= 1) return rawPaths

        val sorted = rawPaths.distinct().sortedBy { it.size }
        val deduped = mutableListOf<List<Int>>()
        for (path in sorted) {
            val hasAncestor = deduped.any { anc ->
                anc.size < path.size && path.subList(0, anc.size) == anc
            }
            if (!hasAncestor) {
                deduped.add(path)
            }
        }
        return deduped
    }

    fun computeBounds(preset: WidgetPreset, paths: Collection<List<Int>>): LayerBounds? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxR = Float.NEGATIVE_INFINITY
        var maxB = Float.NEGATIVE_INFINITY
        var found = false
        for (path in paths) {
            val layer = getLayerAtPath(preset, path) ?: continue
            val (ox, oy) = parentOffsetForPath(preset, path)
            val ax = ox + layer.x
            val ay = oy + layer.y
            minX = min(minX, ax)
            minY = min(minY, ay)
            maxR = max(maxR, ax + layer.width)
            maxB = max(maxB, ay + layer.height)
            found = true
        }
        if (!found) return null
        return LayerBounds(
            x = minX,
            y = minY,
            width = (maxR - minX).coerceAtLeast(0f),
            height = (maxB - minY).coerceAtLeast(0f)
        )
    }

    fun targetBounds(preset: WidgetPreset, target: TransformTarget): LayerBounds? {
        val paths = resolveTargetPaths(preset, target)
        return computeBounds(preset, paths)
    }

    fun captureBaseline(preset: WidgetPreset, target: TransformTarget): TransformBaseline? {
        val paths = resolveTargetPaths(preset, target)
        if (paths.isEmpty()) return null
        val bounds = computeBounds(preset, paths) ?: return null
        return TransformBaseline(
            preset = preset,
            target = target,
            paths = paths,
            bounds = bounds
        )
    }

    fun translateFromBaseline(
        baseline: TransformBaseline,
        dx: Float,
        dy: Float
    ): WidgetPreset {
        if (baseline.paths.isEmpty() || (abs(dx) < EPSILON && abs(dy) < EPSILON)) {
            return baseline.preset
        }
        var current = baseline.preset
        for (path in baseline.paths) {
            val baseLayer = getLayerAtPath(baseline.preset, path) ?: continue
            current = replaceLayerAtPath(current, path) {
                withBounds(
                    layer = baseLayer,
                    x = roundHalf(baseLayer.x + dx),
                    y = roundHalf(baseLayer.y + dy),
                    width = baseLayer.width,
                    height = baseLayer.height
                )
            }
        }
        return applyAncestorsForPaths(current, baseline.paths)
    }

    fun scaleFromBaseline(
        baseline: TransformBaseline,
        factor: Float,
        anchorX: Float = baseline.bounds.centerX,
        anchorY: Float = baseline.bounds.centerY,
        minFactor: Float = 0.2f,
        maxFactor: Float = 4.0f
    ): WidgetPreset {
        if (baseline.paths.isEmpty()) return baseline.preset
        val bw = baseline.bounds.width
        val bh = baseline.bounds.height
        val safeFactor = factor.coerceIn(minFactor, maxFactor)
        val effFactor = computeAspectLockedFactor(baseline, safeFactor, minFactor, maxFactor)
        if (abs(effFactor - 1f) < EPSILON) return baseline.preset

        return applyScaleFactorsFromBaseline(
            baseline = baseline,
            sx = effFactor,
            sy = effFactor,
            anchorX = anchorX,
            anchorY = anchorY,
            bw = bw,
            bh = bh
        )
    }

    fun resizeFromBaseline(
        baseline: TransformBaseline,
        newBounds: LayerBounds,
        aspectLocked: Boolean = true,
        constrainedAxis: TransformAxis? = null,
        minFactor: Float = 0.05f,
        maxFactor: Float = 8.0f,
        anchorRatioX: Float = 0f,
        anchorRatioY: Float = 0f
    ): WidgetPreset {
        if (baseline.paths.isEmpty()) return baseline.preset
        val bw = baseline.bounds.width.coerceAtLeast(0.01f)
        val bh = baseline.bounds.height.coerceAtLeast(0.01f)
        val safeAnchorX = anchorRatioX.coerceIn(0f, 1f)
        val safeAnchorY = anchorRatioY.coerceIn(0f, 1f)

        val sx: Float
        val sy: Float
        if (aspectLocked) {
            val rawSx = newBounds.width / bw
            val rawSy = newBounds.height / bh
            val candidate = when (constrainedAxis) {
                TransformAxis.WIDTH -> rawSx
                TransformAxis.HEIGHT -> rawSy
                null -> min(rawSx, rawSy)
            }.coerceIn(minFactor, maxFactor)
            val eff = computeAspectLockedFactor(baseline, candidate, minFactor, maxFactor)
            sx = eff
            sy = eff
        } else {
            val (minW, minH) = baselineMinBounds(baseline)
            val clampedW = max(minW, roundHalf(newBounds.width))
            val clampedH = max(minH, roundHalf(newBounds.height))
            sx = (clampedW / bw).coerceIn(minFactor, maxFactor)
            sy = (clampedH / bh).coerceIn(minFactor, maxFactor)
        }

        var current = baseline.preset
        val targetW = roundHalf(bw * sx)
        val targetH = roundHalf(bh * sy)
        val originAbsX = roundHalf(newBounds.x + (newBounds.width - targetW) * safeAnchorX)
        val originAbsY = roundHalf(newBounds.y + (newBounds.height - targetH) * safeAnchorY)
        val isSingle = baseline.paths.size == 1

        if (isSingle) {
            val path = baseline.paths[0]
            val baseLayer = getLayerAtPath(baseline.preset, path) ?: return baseline.preset
            val (ox, oy) = parentOffsetForPath(baseline.preset, path)
            val nextW = if (aspectLocked) targetW else max(minDimensionFor(baseLayer, true, path.size > 1), roundHalf(newBounds.width))
            val nextH = if (aspectLocked) targetH else max(minDimensionFor(baseLayer, false, path.size > 1), roundHalf(newBounds.height))
            val fallbackAbsX = newBounds.x + (newBounds.width - nextW) * safeAnchorX
            val fallbackAbsY = newBounds.y + (newBounds.height - nextH) * safeAnchorY
            val staticRot = baseLayer.staticRotationDegreesOrNull()
            val (nextAbsX, nextAbsY) = if (staticRot != null && abs(staticRot) > 0.01f) {
                val (pivX, pivY) = baseLayer.pivotPair()
                val baseAbsX = ox + baseLayer.x
                val baseAbsY = oy + baseLayer.y
                val oldPivotX = baseAbsX + baseLayer.width * pivX
                val oldPivotY = baseAbsY + baseLayer.height * pivY
                val rad = Math.toRadians(staticRot.toDouble())
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val oldAnchorLocalX = baseLayer.width * (safeAnchorX - pivX)
                val oldAnchorLocalY = baseLayer.height * (safeAnchorY - pivY)
                val worldAnchorX = oldPivotX + oldAnchorLocalX * cosA - oldAnchorLocalY * sinA
                val worldAnchorY = oldPivotY + oldAnchorLocalX * sinA + oldAnchorLocalY * cosA
                val newAnchorLocalX = nextW * (safeAnchorX - pivX)
                val newAnchorLocalY = nextH * (safeAnchorY - pivY)
                val newPivotX = worldAnchorX - (newAnchorLocalX * cosA - newAnchorLocalY * sinA)
                val newPivotY = worldAnchorY - (newAnchorLocalX * sinA + newAnchorLocalY * cosA)
                (newPivotX - nextW * pivX) to (newPivotY - nextH * pivY)
            } else {
                fallbackAbsX to fallbackAbsY
            }
            val nextX = roundHalf(nextAbsX - ox)
            val nextY = roundHalf(nextAbsY - oy)
            val effSx = if (baseLayer.width > 0.01f) nextW / baseLayer.width else sx
            val effSy = if (baseLayer.height > 0.01f) nextH / baseLayer.height else sy
            val scaled = if (abs(effSx - 1f) < EPSILON && abs(effSy - 1f) < EPSILON) {
                withBounds(baseLayer, nextX, nextY, baseLayer.width, baseLayer.height)
            } else {
                scaleLayerProperties(
                    layer = baseLayer,
                    x = nextX,
                    y = nextY,
                    width = nextW,
                    height = nextH,
                    sx = effSx,
                    sy = effSy,
                    relayoutAutoStackGroup = true
                )
            }
            current = replaceLayerAtPath(current, path) { scaled }
            return applyAncestorsForPaths(current, baseline.paths)
        }

        // Multi / AllContent: scale relative to baseline origin anchored at anchorRatioX/Y.
        for (path in baseline.paths) {
            val baseLayer = getLayerAtPath(baseline.preset, path) ?: continue
            val (ox, oy) = parentOffsetForPath(baseline.preset, path)
            val baseAbsX = ox + baseLayer.x
            val baseAbsY = oy + baseLayer.y
            val relX = baseAbsX - baseline.bounds.x
            val relY = baseAbsY - baseline.bounds.y
            val nextAbsX = roundHalf(originAbsX + relX * sx)
            val nextAbsY = roundHalf(originAbsY + relY * sy)
            val isChild = path.size > 1
            val itemWFloor = childFloorForScale(baseLayer.width, minDimensionFor(baseLayer, true, isChild), sx)
            val itemHFloor = childFloorForScale(baseLayer.height, minDimensionFor(baseLayer, false, isChild), sy)
            val nextW = roundHalf(max(itemWFloor, baseLayer.width * sx))
            val nextH = roundHalf(max(itemHFloor, baseLayer.height * sy))
            val scaled = scaleLayerProperties(
                layer = baseLayer,
                x = roundHalf(nextAbsX - ox),
                y = roundHalf(nextAbsY - oy),
                width = nextW,
                height = nextH,
                sx = sx,
                sy = sy,
                relayoutAutoStackGroup = true
            )
            current = replaceLayerAtPath(current, path) { scaled }
        }
        return applyAncestorsForPaths(current, baseline.paths)
    }

    private fun applyScaleFactorsFromBaseline(
        baseline: TransformBaseline,
        sx: Float,
        sy: Float,
        anchorX: Float,
        anchorY: Float,
        bw: Float,
        bh: Float
    ): WidgetPreset {
        var current = baseline.preset
        if (baseline.paths.size == 1) {
            val path = baseline.paths[0]
            val baseLayer = getLayerAtPath(baseline.preset, path) ?: return baseline.preset
            val (ox, oy) = parentOffsetForPath(baseline.preset, path)
            val baseAbsX = ox + baseLayer.x
            val baseAbsY = oy + baseLayer.y
            val itemFloorW = childFloorForScale(baseLayer.width, minDimensionFor(baseLayer, true, path.size > 1), sx)
            val itemFloorH = childFloorForScale(baseLayer.height, minDimensionFor(baseLayer, false, path.size > 1), sy)
            val targetW = roundHalf(max(itemFloorW, bw * sx))
            val targetH = roundHalf(max(itemFloorH, bh * sy))
            val targetAbsX = roundHalf(anchorX + (baseAbsX - anchorX) * sx)
            val targetAbsY = roundHalf(anchorY + (baseAbsY - anchorY) * sy)
            val scaled = scaleLayerProperties(
                layer = baseLayer,
                x = roundHalf(targetAbsX - ox),
                y = roundHalf(targetAbsY - oy),
                width = targetW,
                height = targetH,
                sx = sx,
                sy = sy,
                relayoutAutoStackGroup = true
            )
            current = replaceLayerAtPath(current, path) { scaled }
            return applyAncestorsForPaths(current, baseline.paths)
        }

        for (path in baseline.paths) {
            val baseLayer = getLayerAtPath(baseline.preset, path) ?: continue
            val (ox, oy) = parentOffsetForPath(baseline.preset, path)
            val baseAbsX = ox + baseLayer.x
            val baseAbsY = oy + baseLayer.y
            val isChild = path.size > 1
            val itemFloorW = childFloorForScale(baseLayer.width, minDimensionFor(baseLayer, true, isChild), sx)
            val itemFloorH = childFloorForScale(baseLayer.height, minDimensionFor(baseLayer, false, isChild), sy)
            val nextW = roundHalf(max(itemFloorW, baseLayer.width * sx))
            val nextH = roundHalf(max(itemFloorH, baseLayer.height * sy))
            val nextAbsX = roundHalf(anchorX + (baseAbsX - anchorX) * sx)
            val nextAbsY = roundHalf(anchorY + (baseAbsY - anchorY) * sy)
            val scaled = scaleLayerProperties(
                layer = baseLayer,
                x = roundHalf(nextAbsX - ox),
                y = roundHalf(nextAbsY - oy),
                width = nextW,
                height = nextH,
                sx = sx,
                sy = sy,
                relayoutAutoStackGroup = true
            )
            current = replaceLayerAtPath(current, path) { scaled }
        }
        return applyAncestorsForPaths(current, baseline.paths)
    }

    private fun baselineMinBounds(baseline: TransformBaseline): Pair<Float, Float> {
        if (baseline.paths.size == 1) {
            val path = baseline.paths[0]
            val layer = getLayerAtPath(baseline.preset, path)
            if (layer != null) {
                val isChild = path.size > 1
                return minDimensionFor(layer, true, isChild) to minDimensionFor(layer, false, isChild)
            }
        }
        val minW = when {
            baseline.bounds.width <= 0f -> 0f
            baseline.bounds.width < DEFAULT_MIN_DIM -> THIN_FLOOR
            else -> DEFAULT_MIN_DIM
        }
        val minH = when {
            baseline.bounds.height <= 0f -> 0f
            baseline.bounds.height < DEFAULT_MIN_DIM -> THIN_FLOOR
            else -> DEFAULT_MIN_DIM
        }
        return minW to minH
    }

    private fun computeAspectLockedFactor(
        baseline: TransformBaseline,
        requestedFactor: Float,
        minFactor: Float,
        maxFactor: Float
    ): Float {
        val bw = baseline.bounds.width
        val bh = baseline.bounds.height
        val (minW, minH) = baselineMinBounds(baseline)
        val minWFactor = if (bw > 0.01f) minW / bw else 0f
        val minHFactor = if (bh > 0.01f) minH / bh else 0f
        val requiredFloorFactor = max(minWFactor, minHFactor)
        return max(requestedFactor, requiredFloorFactor).coerceIn(minFactor, maxFactor)
    }

    fun scaleSingleLayerFromBaseline(
        baseLayer: WidgetLayer,
        factor: Float,
        minFactor: Float = 0.2f,
        maxFactor: Float = 4.0f,
        isChild: Boolean = false
    ): WidgetLayer {
        val safeFactor = factor.coerceIn(minFactor, maxFactor)
        val bw = baseLayer.width
        val bh = baseLayer.height
        val minW = minDimensionFor(baseLayer, isWidth = true, isChild = isChild)
        val minH = minDimensionFor(baseLayer, isWidth = false, isChild = isChild)
        val minWFactor = if (bw > 0.01f) minW / bw else 0f
        val minHFactor = if (bh > 0.01f) minH / bh else 0f
        val effFactor = max(safeFactor, max(minWFactor, minHFactor)).coerceIn(minFactor, maxFactor)
        if (abs(effFactor - 1f) < EPSILON) return baseLayer

        val cx = baseLayer.x + bw * 0.5f
        val cy = baseLayer.y + bh * 0.5f
        val targetW = roundHalf(max(minW, bw * effFactor))
        val targetH = roundHalf(max(minH, bh * effFactor))
        val targetX = roundHalf(cx - targetW * 0.5f)
        val targetY = roundHalf(cy - targetH * 0.5f)
        return scaleLayerProperties(
            layer = baseLayer,
            x = targetX,
            y = targetY,
            width = targetW,
            height = targetH,
            sx = effFactor,
            sy = effFactor,
            relayoutAutoStackGroup = true
        )
    }

    fun rotateFromBaseline(
        baseline: TransformBaseline,
        deltaDegrees: Float,
        snapDegrees: Float? = null
    ): WidgetPreset {
        if (baseline.paths.isEmpty()) return baseline.preset
        if (baseline.paths.size == 1) {
            val path = baseline.paths[0]
            val baseLayer = getLayerAtPath(baseline.preset, path) ?: return baseline.preset
            val rawRot = baseLayer.rotationValue()?.trim()
            val baseDeg = when {
                rawRot.isNullOrEmpty() -> 0f
                else -> rawRot.toFloatOrNull() ?: return baseline.preset // Preserve dynamic rotation expressions
            }
            val rawTarget = baseDeg + deltaDegrees
            val targetDeg = if (snapDegrees != null && snapDegrees > 0f) {
                (rawTarget / snapDegrees).roundToInt() * snapDegrees
            } else {
                rawTarget
            }
            val formatted = formatRotation(normalizeDegrees(targetDeg))
            if (formatted == rawRot?.takeIf { it.isNotEmpty() }) return baseline.preset
            return replaceLayerAtPath(baseline.preset, path) { withRotation(baseLayer, formatted) }
        }

        val effDelta = if (snapDegrees != null && snapDegrees > 0f) {
            (deltaDegrees / snapDegrees).roundToInt() * snapDegrees
        } else {
            deltaDegrees
        }
        if (abs(effDelta) < 0.01f) return baseline.preset

        val pivotX = baseline.bounds.centerX
        val pivotY = baseline.bounds.centerY
        val deltaRad = Math.toRadians(effDelta.toDouble())
        val cosD = cos(deltaRad).toFloat()
        val sinD = sin(deltaRad).toFloat()

        var current = baseline.preset
        for (path in baseline.paths) {
            val baseLayer = getLayerAtPath(baseline.preset, path) ?: continue
            val (ox, oy) = parentOffsetForPath(baseline.preset, path)
            val rawRot = baseLayer.rotationValue()?.trim()
            val numericBaseDeg = when {
                rawRot.isNullOrEmpty() -> 0f
                else -> rawRot.toFloatOrNull()
            }
            val (px, py) = baseLayer.pivotPair()
            val absX = ox + baseLayer.x
            val absY = oy + baseLayer.y
            val oldPivotX = absX + baseLayer.width * px
            val oldPivotY = absY + baseLayer.height * py
            val localCenterX = baseLayer.width * (0.5f - px)
            val localCenterY = baseLayer.height * (0.5f - py)

            val baseRad = Math.toRadians((numericBaseDeg ?: 0f).toDouble())
            val cosB = cos(baseRad).toFloat()
            val sinB = sin(baseRad).toFloat()
            val worldCenterX = oldPivotX + localCenterX * cosB - localCenterY * sinB
            val worldCenterY = oldPivotY + localCenterX * sinB + localCenterY * cosB

            val dcx = worldCenterX - pivotX
            val dcy = worldCenterY - pivotY
            val newCenterX = pivotX + dcx * cosD - dcy * sinD
            val newCenterY = pivotY + dcx * sinD + dcy * cosD

            val nextDeg = if (numericBaseDeg != null) normalizeDegrees(numericBaseDeg + effDelta) else null
            val nextRad = Math.toRadians((nextDeg ?: 0f).toDouble())
            val cosN = cos(nextRad).toFloat()
            val sinN = sin(nextRad).toFloat()
            val newPivotX = newCenterX - (localCenterX * cosN - localCenterY * sinN)
            val newPivotY = newCenterY - (localCenterX * sinN + localCenterY * cosN)
            val nextAbsX = roundHalf(newPivotX - baseLayer.width * px)
            val nextAbsY = roundHalf(newPivotY - baseLayer.height * py)

            val nextLayer = withBounds(
                layer = baseLayer,
                x = roundHalf(nextAbsX - ox),
                y = roundHalf(nextAbsY - oy),
                width = baseLayer.width,
                height = baseLayer.height
            ).let { moved ->
                if (nextDeg != null) withRotation(moved, formatRotation(nextDeg)) else moved
            }
            current = replaceLayerAtPath(current, path) { nextLayer }
        }
        return applyAncestorsForPaths(current, baseline.paths)
    }

    fun align(
        preset: WidgetPreset,
        target: TransformTarget,
        mode: LayerAlignMode,
        containerBounds: LayerBounds? = null
    ): WidgetPreset {
        val paths = resolveTargetPaths(preset, target)
        if (paths.isEmpty()) return preset

        return when (target) {
            is TransformTarget.Single -> {
                val path = paths[0]
                val layer = getLayerAtPath(preset, path) ?: return preset
                val (ox, oy) = parentOffsetForPath(preset, path)
                val container = containerBounds ?: defaultContainerForPath(preset, path)
                val absX = ox + layer.x
                val absY = oy + layer.y
                val nextAbsX = when (mode) {
                    LayerAlignMode.LEFT -> container.x
                    LayerAlignMode.CENTER_H -> container.centerX - layer.width * 0.5f
                    LayerAlignMode.RIGHT -> container.right - layer.width
                    else -> absX
                }
                val nextAbsY = when (mode) {
                    LayerAlignMode.TOP -> container.y
                    LayerAlignMode.CENTER_V -> container.centerY - layer.height * 0.5f
                    LayerAlignMode.BOTTOM -> container.bottom - layer.height
                    else -> absY
                }
                val moved = replaceLayerAtPath(preset, path) {
                    withBounds(layer, roundHalf(nextAbsX - ox), roundHalf(nextAbsY - oy), layer.width, layer.height)
                }
                applyAncestorsForPaths(moved, paths)
            }

            is TransformTarget.Multi -> {
                if (paths.size < 2) return preset
                val groupBounds = computeBounds(preset, paths) ?: return preset
                var current = preset
                for (path in paths) {
                    val layer = getLayerAtPath(preset, path) ?: continue
                    val (ox, oy) = parentOffsetForPath(preset, path)
                    val absX = ox + layer.x
                    val absY = oy + layer.y
                    val nextAbsX = when (mode) {
                        LayerAlignMode.LEFT -> groupBounds.x
                        LayerAlignMode.CENTER_H -> groupBounds.centerX - layer.width * 0.5f
                        LayerAlignMode.RIGHT -> groupBounds.right - layer.width
                        else -> absX
                    }
                    val nextAbsY = when (mode) {
                        LayerAlignMode.TOP -> groupBounds.y
                        LayerAlignMode.CENTER_V -> groupBounds.centerY - layer.height * 0.5f
                        LayerAlignMode.BOTTOM -> groupBounds.bottom - layer.height
                        else -> absY
                    }
                    current = replaceLayerAtPath(current, path) {
                        withBounds(layer, roundHalf(nextAbsX - ox), roundHalf(nextAbsY - oy), layer.width, layer.height)
                    }
                }
                applyAncestorsForPaths(current, paths)
            }

            TransformTarget.AllContent -> {
                val baseline = captureBaseline(preset, target) ?: return preset
                val container = containerBounds ?: canvasBounds(preset)
                val dx = when (mode) {
                    LayerAlignMode.LEFT -> container.x - baseline.bounds.x
                    LayerAlignMode.CENTER_H -> container.centerX - baseline.bounds.centerX
                    LayerAlignMode.RIGHT -> container.right - baseline.bounds.right
                    else -> 0f
                }
                val dy = when (mode) {
                    LayerAlignMode.TOP -> container.y - baseline.bounds.y
                    LayerAlignMode.CENTER_V -> container.centerY - baseline.bounds.centerY
                    LayerAlignMode.BOTTOM -> container.bottom - baseline.bounds.bottom
                    else -> 0f
                }
                translateFromBaseline(baseline, dx, dy)
            }
        }
    }

    fun anchor(
        preset: WidgetPreset,
        target: TransformTarget,
        anchor: BuilderAnchor9,
        containerBounds: LayerBounds? = null,
        inset: Float = 0f
    ): WidgetPreset {
        val baseline = captureBaseline(preset, target) ?: return preset
        val container = containerBounds ?: if (target is TransformTarget.Single && baseline.paths.size == 1) {
            defaultContainerForPath(preset, baseline.paths[0])
        } else {
            canvasBounds(preset)
        }
        val safeInset = inset.coerceAtLeast(0f)
        val minX = container.x + safeInset
        val minY = container.y + safeInset
        val maxX = max(minX, container.right - safeInset - baseline.bounds.width)
        val maxY = max(minY, container.bottom - safeInset - baseline.bounds.height)
        val targetX = minX + (maxX - minX) * anchor.xFactor
        val targetY = minY + (maxY - minY) * anchor.yFactor
        return translateFromBaseline(
            baseline = baseline,
            dx = targetX - baseline.bounds.x,
            dy = targetY - baseline.bounds.y
        )
    }

    fun fitToBox(
        preset: WidgetPreset,
        target: TransformTarget,
        containerBounds: LayerBounds,
        inset: Float = 0f
    ): WidgetPreset {
        val baseline = captureBaseline(preset, target) ?: return preset
        val safeInset = inset.coerceAtLeast(0f)
        val availW = (containerBounds.width - safeInset * 2f).coerceAtLeast(1f)
        val availH = (containerBounds.height - safeInset * 2f).coerceAtLeast(1f)
        val bw = baseline.bounds.width.coerceAtLeast(0.01f)
        val bh = baseline.bounds.height.coerceAtLeast(0.01f)

        if (target is TransformTarget.Single && baseline.paths.size == 1) {
            val path = baseline.paths[0]
            val layer = getLayerAtPath(preset, path) ?: return preset
            val (ox, oy) = parentOffsetForPath(preset, path)
            val nextX = roundHalf(containerBounds.x + safeInset - ox)
            val nextY = roundHalf(containerBounds.y + safeInset - oy)
            val nextW = roundHalf(availW)
            val nextH = roundHalf(availH)
            val sx = if (layer.width > 0.01f) nextW / layer.width else 1f
            val sy = if (layer.height > 0.01f) nextH / layer.height else 1f
            val fitted = scaleLayerProperties(
                layer = layer,
                x = nextX,
                y = nextY,
                width = nextW,
                height = nextH,
                sx = sx,
                sy = sy,
                relayoutAutoStackGroup = true
            )
            return applyAncestorsForPaths(replaceLayerAtPath(preset, path) { fitted }, baseline.paths)
        }

        val factor = min(availW / bw, availH / bh).coerceIn(0.05f, 8.0f)
        val scaledW = bw * factor
        val scaledH = bh * factor
        val newBounds = LayerBounds(
            x = roundHalf(containerBounds.x + safeInset + (availW - scaledW) * 0.5f),
            y = roundHalf(containerBounds.y + safeInset + (availH - scaledH) * 0.5f),
            width = roundHalf(scaledW),
            height = roundHalf(scaledH)
        )
        return resizeFromBaseline(
            baseline = baseline,
            newBounds = newBounds,
            aspectLocked = true,
            minFactor = 0.05f,
            maxFactor = 8.0f
        )
    }

    fun distribute(
        preset: WidgetPreset,
        target: TransformTarget,
        horizontal: Boolean
    ): WidgetPreset {
        val paths = resolveTargetPaths(preset, target)
        if (paths.size < 3) return preset

        data class DistItem(
            val path: List<Int>,
            val layer: WidgetLayer,
            val ox: Float,
            val oy: Float,
            val absX: Float,
            val absY: Float
        ) {
            val start: Float get() = if (horizontal) absX else absY
            val size: Float get() = if (horizontal) layer.width else layer.height
            val end: Float get() = start + size
        }

        val items = paths.mapNotNull { path ->
            val layer = getLayerAtPath(preset, path) ?: return@mapNotNull null
            val (ox, oy) = parentOffsetForPath(preset, path)
            DistItem(path, layer, ox, oy, ox + layer.x, oy + layer.y)
        }.sortedWith(
            compareBy<DistItem> { it.start }
                .thenBy { if (horizontal) it.absY else it.absX }
        )
        if (items.size < 3) return preset

        val minStart = items.minOf { it.start }
        val maxEnd = items.maxOf { it.end }
        val totalSpan = maxEnd - minStart
        val totalItemSize = items.sumOf { it.size.toDouble() }.toFloat()
        val rawGap = (totalSpan - totalItemSize) / (items.size - 1)
        val gap = rawGap.coerceAtLeast(0f)

        // When items exceed the span (rawGap < 0), center the zero-gap packed strip so items never invert.
        var cursor = if (rawGap >= 0f) {
            minStart
        } else {
            val spanMid = (minStart + maxEnd) * 0.5f
            spanMid - totalItemSize * 0.5f
        }

        var current = preset
        for (item in items) {
            val nextAbsX = if (horizontal) roundHalf(cursor) else item.absX
            val nextAbsY = if (horizontal) item.absY else roundHalf(cursor)
            current = replaceLayerAtPath(current, item.path) {
                withBounds(
                    layer = item.layer,
                    x = roundHalf(nextAbsX - item.ox),
                    y = roundHalf(nextAbsY - item.oy),
                    width = item.layer.width,
                    height = item.layer.height
                )
            }
            cursor += item.size + gap
        }
        return applyAncestorsForPaths(current, paths)
    }

    fun scaleLayerProperties(
        layer: WidgetLayer,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        sx: Float,
        sy: Float,
        relayoutAutoStackGroup: Boolean = false
    ): WidgetLayer {
        if (abs(sx - 1f) < EPSILON && abs(sy - 1f) < EPSILON) {
            return when (layer) {
                is ShapeLayer -> layer.copy(x = x, y = y, width = width, height = height)
                is PathLayer -> layer.copy(x = x, y = y, width = width, height = height)
                is TextLayer -> layer.copy(x = x, y = y, width = width, height = height)
                is ImageLayer -> layer.copy(x = x, y = y, width = width, height = height)
                is GroupLayer -> layer.copy(x = x, y = y, width = width, height = height)
            }
        }

        val avg = ((sx + sy) * 0.5f).coerceAtLeast(0.05f)
        val scaleShadow: (ShadowSpec?) -> ShadowSpec? = { sh ->
            sh?.copy(
                radius = roundHalf((sh.radius * avg).coerceAtLeast(0f)),
                dx = roundHalf(sh.dx * sx),
                dy = roundHalf(sh.dy * sy)
            )
        }
        return when (layer) {
            is ShapeLayer -> layer.copy(
                x = x,
                y = y,
                width = width,
                height = height,
                cornerRadius = roundHalf((layer.cornerRadius * avg).coerceAtLeast(0f)),
                strokeWidth = if (layer.strokeWidth > 0f) roundHalf((layer.strokeWidth * avg).coerceAtLeast(0.5f)) else 0f,
                strokeDash = if (layer.strokeDash > 0f) roundHalf((layer.strokeDash * avg).coerceAtLeast(1f)) else 0f,
                strokeDashGap = if (layer.strokeDashGap > 0f) roundHalf((layer.strokeDashGap * avg).coerceAtLeast(1f)) else 0f,
                segmentGap = if (layer.segmentGap > 0f) roundHalf((layer.segmentGap * avg).coerceAtLeast(0f)) else 0f,
                shadow = scaleShadow(layer.shadow),
                fillImageBlur = if (layer.fillImageBlur > 0f) roundHalf((layer.fillImageBlur * avg).coerceAtLeast(0f)) else 0f
            )

            is PathLayer -> layer.copy(
                x = x,
                y = y,
                width = width,
                height = height,
                strokeWidth = if (layer.strokeWidth > 0f) roundHalf((layer.strokeWidth * avg).coerceAtLeast(0.5f)) else 0f,
                strokeDash = if (layer.strokeDash > 0f) roundHalf((layer.strokeDash * avg).coerceAtLeast(1f)) else 0f,
                strokeDashGap = if (layer.strokeDashGap > 0f) roundHalf((layer.strokeDashGap * avg).coerceAtLeast(1f)) else 0f,
                shadow = scaleShadow(layer.shadow)
            )

            is TextLayer -> layer.copy(
                x = x,
                y = y,
                width = width,
                height = height,
                fontSize = roundHalf((layer.fontSize * avg).coerceIn(4f, 240f)),
                strokeWidth = if (layer.strokeWidth > 0f) roundHalf((layer.strokeWidth * avg).coerceAtLeast(0.5f)) else 0f,
                shadow = scaleShadow(layer.shadow),
                curveRadius = if (abs(layer.curveRadius) > 0.001f) {
                    val sign = if (layer.curveRadius < 0f) -1f else 1f
                    sign * roundHalf(max(1f, abs(layer.curveRadius) * avg))
                } else {
                    0f
                }
            )

            is ImageLayer -> layer.copy(
                x = x,
                y = y,
                width = width,
                height = height,
                cornerRadius = roundHalf((layer.cornerRadius * avg).coerceAtLeast(0f)),
                blurRadius = if (layer.blurRadius > 0f) roundHalf((layer.blurRadius * avg).coerceAtLeast(0f)) else 0f
            )

            is GroupLayer -> {
                val scaledChildren = layer.children.map { child ->
                    val isLine = child is ShapeLayer && child.shape.equals("line", ignoreCase = true)
                    val defaultW = if (child is TextLayer) DEFAULT_TEXT_MIN_W else DEFAULT_CHILD_MIN_DIM
                    val defaultH = if (isLine) DEFAULT_LINE_MIN_H else DEFAULT_CHILD_MIN_DIM
                    val floorW = childFloorForScale(child.width, defaultW, sx)
                    val floorH = childFloorForScale(child.height, defaultH, sy)
                    val childW = roundHalf(max(floorW, child.width * sx))
                    val childH = roundHalf(max(floorH, child.height * sy))
                    scaleLayerProperties(
                        layer = child,
                        x = roundHalf(child.x * sx),
                        y = roundHalf(child.y * sy),
                        width = childW,
                        height = childH,
                        sx = sx,
                        sy = sy,
                        relayoutAutoStackGroup = relayoutAutoStackGroup
                    )
                }
                val updatedGroup = layer.copy(
                    x = x,
                    y = y,
                    width = width,
                    height = height,
                    sharedStrokeWidth = layer.sharedStrokeWidth?.let {
                        if (it > 0f) roundHalf((it * avg).coerceAtLeast(0.5f)) else 0f
                    },
                    spacing = if (layer.spacing > 0f) roundHalf((layer.spacing * avg).coerceAtLeast(0f)) else 0f,
                    children = scaledChildren
                )
                if (relayoutAutoStackGroup) applyGroupLayout(updatedGroup) else updatedGroup
            }
        }
    }

    fun withBounds(
        layer: WidgetLayer,
        x: Float,
        y: Float,
        width: Float,
        height: Float
    ): WidgetLayer = when (layer) {
        is ShapeLayer -> layer.copy(x = x, y = y, width = width, height = height)
        is PathLayer -> layer.copy(x = x, y = y, width = width, height = height)
        is TextLayer -> layer.copy(x = x, y = y, width = width, height = height)
        is ImageLayer -> layer.copy(x = x, y = y, width = width, height = height)
        is GroupLayer -> {
            if (abs(width - layer.width) < EPSILON && abs(height - layer.height) < EPSILON) {
                layer.copy(x = x, y = y)
            } else {
                val sx = if (layer.width > 0.01f) width / layer.width else 1f
                val sy = if (layer.height > 0.01f) height / layer.height else 1f
                scaleLayerProperties(layer, x, y, width, height, sx, sy, relayoutAutoStackGroup = false)
            }
        }
    }

    fun canvasBounds(preset: WidgetPreset): LayerBounds =
        LayerBounds(0f, 0f, preset.canvas.width.coerceAtLeast(1f), preset.canvas.height.coerceAtLeast(1f))

    fun defaultContainerForPath(preset: WidgetPreset, path: List<Int>): LayerBounds {
        if (path.size <= 1) return canvasBounds(preset)
        val parentPath = path.dropLast(1)
        val parent = getLayerAtPath(preset, parentPath) as? GroupLayer ?: return canvasBounds(preset)
        val (ox, oy) = parentOffsetForPath(preset, path)
        return LayerBounds(ox, oy, parent.width.coerceAtLeast(1f), parent.height.coerceAtLeast(1f))
    }

    private fun normalizeDegrees(deg: Float): Float {
        var norm = deg % 360f
        if (norm > 180f) norm -= 360f
        if (norm <= -180f) norm += 360f
        val rounded = roundTenth(norm)
        return if (abs(rounded) < 0.05f) 0f else rounded
    }

    private fun formatRotation(deg: Float): String? {
        if (abs(deg) < 0.05f) return null
        val roundedInt = deg.roundToInt()
        return if (abs(deg - roundedInt) < 0.05f) {
            roundedInt.toString()
        } else {
            String.format(Locale.US, "%.1f", deg)
        }
    }

    private fun withRotation(layer: WidgetLayer, rotation: String?): WidgetLayer = when (layer) {
        is ShapeLayer -> layer.copy(rotation = rotation)
        is PathLayer -> layer.copy(rotation = rotation)
        is TextLayer -> layer.copy(rotation = rotation)
        is ImageLayer -> layer.copy(rotation = rotation)
        is GroupLayer -> layer.copy(rotation = rotation)
    }

    private fun WidgetLayer.rotationValue(): String? = when (this) {
        is ShapeLayer -> rotation
        is PathLayer -> rotation
        is TextLayer -> rotation
        is ImageLayer -> rotation
        is GroupLayer -> rotation
    }

    private fun WidgetLayer.staticRotationDegreesOrNull(): Float? {
        val raw = rotationValue()?.trim()
        return if (raw.isNullOrEmpty()) 0f else raw.toFloatOrNull()
    }

    private fun WidgetLayer.pivotPair(): Pair<Float, Float> = when (this) {
        is ShapeLayer -> pivotX to pivotY
        is PathLayer -> pivotX to pivotY
        is TextLayer -> pivotX to pivotY
        is ImageLayer -> pivotX to pivotY
        is GroupLayer -> pivotX to pivotY
    }
}
