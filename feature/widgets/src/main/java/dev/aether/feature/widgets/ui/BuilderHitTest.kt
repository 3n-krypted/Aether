package dev.aether.feature.widgets.ui

import android.graphics.Color as AndroidColor
import androidx.compose.ui.geometry.Offset
import dev.aether.feature.widgets.engine.WidgetStyleApplier
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetLayer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal object BuilderHitTest {

    private const val MIN_VISIBLE_ALPHA = 0.01f
    private const val MIN_COLOR_ALPHA = 4

    /**
     * Returns root layer indices intersecting (canvasX, canvasY), ordered topmost -> bottommost.
     * Ignores invisible/alpha-0 layers, conditional layers resolving hidden, clip masks,
     * outer card frame borders, hollow shape interiors, empty group gaps, and diagonal line dead zones.
     */
    fun hitTestCandidates(
        state: WidgetBuilderState,
        canvasX: Float,
        canvasY: Float,
        visibilityResolver: ((String?) -> Boolean)? = null,
        colorResolver: ((String?) -> String?)? = null,
        textResolver: ((String) -> String)? = null,
        angleResolver: ((String?) -> Float)? = null
    ): List<Int> {
        val layers = state.preset.layers
        val hits = mutableListOf<Int>()
        for (idx in layers.lastIndex downTo 0) {
            val layer = layers[idx]
            if (layer.locked) continue
            if (state.isOuterFrameBorderLayer(layer)) continue
            if (hitLayer(
                    layer = layer,
                    px = canvasX,
                    py = canvasY,
                    parentAlpha = 1f,
                    visibilityResolver = visibilityResolver,
                    colorResolver = colorResolver,
                    textResolver = textResolver,
                    angleResolver = angleResolver
                )
            ) {
                hits.add(idx)
            }
        }
        return hits
    }

    /**
     * Selects the topmost candidate on a fresh tap, or cycles to the next layer underneath
     * when tapping the same overlapping stack again.
     */
    fun pickNextTapTarget(
        candidates: List<Int>,
        currentSelectedRoot: Int?,
        sameSpotAsLastTap: Boolean
    ): Int? {
        if (candidates.isEmpty()) return null
        if (!sameSpotAsLastTap || currentSelectedRoot == null) return candidates.first()
        val idx = candidates.indexOf(currentSelectedRoot)
        return if (idx >= 0 && idx + 1 < candidates.size) candidates[idx + 1] else candidates.first()
    }

    private fun hitLayer(
        layer: WidgetLayer,
        px: Float,
        py: Float,
        parentAlpha: Float,
        visibilityResolver: ((String?) -> Boolean)?,
        colorResolver: ((String?) -> String?)?,
        textResolver: ((String) -> String)?,
        angleResolver: ((String?) -> Float)?
    ): Boolean {
        val effAlpha = parentAlpha * layerAlphaOf(layer)
        if (effAlpha <= MIN_VISIBLE_ALPHA) return false
        if (visibilityResolver != null && !visibilityResolver(layer.visibleWhen)) return false
        if (isMaskLayer(layer)) return false

        val local = toLayerLocal(layer, px, py, angleResolver)
        val lx = local.x
        val ly = local.y

        return when (layer) {
            is GroupLayer -> {
                if (layer.children.isEmpty()) return false
                val gx = lx - layer.x
                val gy = ly - layer.y
                for (childIdx in layer.children.lastIndex downTo 0) {
                    val child = layer.children[childIdx]
                    if (hitLayer(
                            layer = child,
                            px = gx,
                            py = gy,
                            parentAlpha = effAlpha,
                            visibilityResolver = visibilityResolver,
                            colorResolver = colorResolver,
                            textResolver = textResolver,
                            angleResolver = angleResolver
                        )
                    ) {
                        return true
                    }
                }
                false
            }

            is ShapeLayer -> hitShape(layer, lx, ly, colorResolver)

            is TextLayer -> {
                val resolvedColor = colorResolver?.invoke(layer.color) ?: layer.color
                val resolvedStroke = colorResolver?.invoke(layer.strokeColor) ?: layer.strokeColor
                val hasFill = layer.fillGradient != null || colorAlpha(resolvedColor) > MIN_COLOR_ALPHA
                val hasStroke = layer.strokeWidth > 0f && colorAlpha(resolvedStroke) > MIN_COLOR_ALPHA
                if (!hasFill && !hasStroke) return false
                if (textResolver != null && textResolver(layer.text).isEmpty()) return false
                val pad = 2f
                lx >= layer.x - pad &&
                    lx <= layer.x + layer.width + pad &&
                    ly >= layer.y - pad &&
                    ly <= layer.y + layer.height + pad
            }

            is ImageLayer -> {
                if (layer.src.isBlank()) return false
                val pad = 2f
                lx >= layer.x - pad &&
                    lx <= layer.x + layer.width + pad &&
                    ly >= layer.y - pad &&
                    ly <= layer.y + layer.height + pad
            }

            is PathLayer -> {
                if (layer.pathData.isBlank()) return false
                val resolvedFill = colorResolver?.invoke(layer.fillColor) ?: layer.fillColor
                val resolvedStroke = colorResolver?.invoke(layer.strokeColor) ?: layer.strokeColor
                val hasFill = layer.fillGradient != null || colorAlpha(resolvedFill) > MIN_COLOR_ALPHA
                val hasStroke = layer.strokeWidth > 0f && (layer.strokeGradient != null || colorAlpha(resolvedStroke) > MIN_COLOR_ALPHA)
                if (!hasFill && !hasStroke) return false
                val pad = 4f
                lx >= layer.x - pad &&
                    lx <= layer.x + layer.width + pad &&
                    ly >= layer.y - pad &&
                    ly <= layer.y + layer.height + pad
            }
        }
    }

    private fun hitShape(
        layer: ShapeLayer,
        lx: Float,
        ly: Float,
        colorResolver: ((String?) -> String?)?
    ): Boolean {
        val kind = layer.shape.lowercase(Locale.US)
        val left = layer.x
        val top = layer.y
        val right = layer.x + layer.width
        val bottom = layer.y + layer.height
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f

        val resolvedFill = colorResolver?.invoke(layer.fillColor) ?: layer.fillColor
        val resolvedStroke = colorResolver?.invoke(layer.strokeColor) ?: layer.strokeColor
        val resolvedTrack = colorResolver?.invoke(layer.trackColor) ?: layer.trackColor
        val hasFill = layer.fillGradient != null ||
            !layer.fillImage.isNullOrBlank() ||
            colorAlpha(resolvedFill) > MIN_COLOR_ALPHA
        val hasStroke = layer.strokeWidth > 0f &&
            (layer.strokeGradient != null || colorAlpha(resolvedStroke) > MIN_COLOR_ALPHA)
        val hasTrack = colorAlpha(resolvedTrack) > MIN_COLOR_ALPHA
        val strokeTol = max(6f, layer.strokeWidth * 0.5f + 4f)

        return when (kind) {
            "line" -> {
                if (!hasStroke && !hasFill) return false
                val tol = max(8f, layer.strokeWidth * 0.5f + 4f)
                pointToSegmentDistance(lx, ly, left, top, right, bottom) <= tol
            }

            "arc" -> {
                if (!hasStroke && !hasTrack) return false
                val rx = max(1f, (layer.width - layer.strokeWidth) * 0.5f)
                val ry = max(1f, (layer.height - layer.strokeWidth) * 0.5f)
                val dx = lx - cx
                val dy = ly - cy
                val normR = hypot(dx / rx, dy / ry)
                val approxPxDist = abs(normR - 1f) * min(rx, ry)
                if (approxPxDist > strokeTol) return false
                if (hasTrack || abs(layer.sweepAngle) >= 359.5f) return true
                isAngleInSweep(
                    angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat(),
                    startDeg = layer.startAngle,
                    sweepDeg = layer.sweepAngle
                )
            }

            "bar" -> {
                if (!hasFill && !hasTrack) return false
                val pad = 3f
                lx >= left - pad && lx <= right + pad && ly >= top - pad && ly <= bottom + pad
            }

            "circle" -> {
                if (!hasFill && !hasStroke) return false
                val rx = max(1f, layer.width * 0.5f)
                val ry = max(1f, layer.height * 0.5f)
                val normR = hypot((lx - cx) / rx, (ly - cy) / ry)
                if (hasFill) {
                    normR <= 1f + (2f / min(rx, ry))
                } else {
                    abs(normR - 1f) * min(rx, ry) <= strokeTol
                }
            }

            "triangle" -> {
                val ax = cx; val ay = top
                val bx = right; val by = bottom
                val cxPt = left; val cyPt = bottom
                hitPolygon(lx, ly, floatArrayOf(ax, bx, cxPt), floatArrayOf(ay, by, cyPt), hasFill, hasStroke, strokeTol)
            }

            "right_triangle" -> {
                hitPolygon(lx, ly, floatArrayOf(left, right, left), floatArrayOf(top, bottom, bottom), hasFill, hasStroke, strokeTol)
            }

            "hexagon" -> {
                val w = layer.width
                val xs = floatArrayOf(left + w * 0.25f, left + w * 0.75f, right, left + w * 0.75f, left + w * 0.25f, left)
                val ys = floatArrayOf(top, top, cy, bottom, bottom, cy)
                hitPolygon(lx, ly, xs, ys, hasFill, hasStroke, strokeTol)
            }

            "slice" -> {
                if (!hasFill && !hasTrack && !hasStroke) return false
                val rx = max(1f, layer.width * 0.5f)
                val ry = max(1f, layer.height * 0.5f)
                val dx = lx - cx
                val dy = ly - cy
                val normR = hypot(dx / rx, dy / ry)
                val insideCircle = normR <= 1f + (2f / min(rx, ry))
                if (!insideCircle) return false
                if (abs(layer.sweepAngle) >= 359.5f) {
                    return if (hasFill || hasTrack) true else abs(normR - 1f) * min(rx, ry) <= strokeTol
                }
                val inAngle = isAngleInSweep(
                    angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat(),
                    startDeg = layer.startAngle,
                    sweepDeg = layer.sweepAngle
                )
                inAngle && (hasFill || hasTrack || abs(normR - 1f) * min(rx, ry) <= strokeTol)
            }

            else -> {
                // "rect" / "pill"
                if (!hasFill && !hasStroke) return false
                val maxR = min(layer.width, layer.height) * 0.5f
                val r = if (kind == "pill") maxR else layer.cornerRadius.coerceIn(0f, maxR)
                val sd = signedRoundRectDistance(lx - cx, ly - cy, layer.width * 0.5f, layer.height * 0.5f, r)
                if (hasFill) {
                    sd <= 2f
                } else {
                    abs(sd) <= strokeTol
                }
            }
        }
    }

    private fun hitPolygon(
        px: Float,
        py: Float,
        xs: FloatArray,
        ys: FloatArray,
        hasFill: Boolean,
        hasStroke: Boolean,
        strokeTol: Float
    ): Boolean {
        if (!hasFill && !hasStroke) return false
        if (hasFill && pointInPolygon(px, py, xs, ys)) return true
        for (i in xs.indices) {
            val j = (i + 1) % xs.size
            val d = pointToSegmentDistance(px, py, xs[i], ys[i], xs[j], ys[j])
            if (d <= if (hasFill) 2f else strokeTol) return true
        }
        return false
    }

    private fun pointInPolygon(px: Float, py: Float, xs: FloatArray, ys: FloatArray): Boolean {
        var inside = false
        var j = xs.lastIndex
        for (i in xs.indices) {
            val xi = xs[i]; val yi = ys[i]
            val xj = xs[j]; val yj = ys[j]
            val intersects = ((yi > py) != (yj > py)) &&
                (px < (xj - xi) * (py - yi) / ((yj - yi).let { if (abs(it) < 1e-6f) 1e-6f else it }) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    private fun signedRoundRectDistance(px: Float, py: Float, halfW: Float, halfH: Float, radius: Float): Float {
        val bx = max(0f, halfW - radius)
        val by = max(0f, halfH - radius)
        val qx = abs(px) - bx
        val qy = abs(py) - by
        val outDist = hypot(max(qx, 0f), max(qy, 0f))
        val inDist = min(max(qx, qy), 0f)
        return outDist + inDist - radius
    }

    private fun pointToSegmentDistance(
        px: Float,
        py: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float
    ): Float {
        val vx = x2 - x1
        val vy = y2 - y1
        val lenSq = vx * vx + vy * vy
        if (lenSq < 1e-6f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * vx + (py - y1) * vy) / lenSq).coerceIn(0f, 1f)
        return hypot(px - (x1 + t * vx), py - (y1 + t * vy))
    }

    private fun isAngleInSweep(angleDeg: Float, startDeg: Float, sweepDeg: Float): Boolean {
        if (abs(sweepDeg) >= 359.5f) return true
        val normStart = ((startDeg % 360f) + 360f) % 360f
        val normAngle = ((angleDeg % 360f) + 360f) % 360f
        return if (sweepDeg >= 0f) {
            val delta = ((normAngle - normStart) % 360f + 360f) % 360f
            delta <= sweepDeg + 6f || delta >= 354f
        } else {
            val delta = ((normStart - normAngle) % 360f + 360f) % 360f
            delta <= -sweepDeg + 6f || delta >= 354f
        }
    }

    private fun toLayerLocal(
        layer: WidgetLayer,
        px: Float,
        py: Float,
        angleResolver: ((String?) -> Float)?
    ): Offset {
        val rawRot = rotationOf(layer)
        val rotDeg = angleResolver?.invoke(rawRot) ?: rawRot?.trim()?.toFloatOrNull() ?: 0f
        val (pivRX, pivRY) = pivotOf(layer)
        var x = px
        var y = py
        if (abs(rotDeg) > 0.01f) {
            val pivX = layer.x + layer.width * pivRX
            val pivY = layer.y + layer.height * pivRY
            val rad = -rotDeg * (PI / 180.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val dx = x - pivX
            val dy = y - pivY
            x = pivX + dx * cosA - dy * sinA
            y = pivY + dx * sinA + dy * cosA
        }
        val cx = layer.x + layer.width * 0.5f
        val cy = layer.y + layer.height * 0.5f
        if (layer.flipX) x = cx - (x - cx)
        if (layer.flipY) y = cy - (y - cy)
        return Offset(x, y)
    }

    private fun isMaskLayer(layer: WidgetLayer): Boolean = when (layer) {
        is ShapeLayer -> !layer.maskMode.equals("none", ignoreCase = true)
        is PathLayer -> !layer.maskMode.equals("none", ignoreCase = true)
        is TextLayer -> !layer.maskMode.equals("none", ignoreCase = true)
        else -> false
    }

    private fun layerAlphaOf(layer: WidgetLayer): Float = when (layer) {
        is ShapeLayer -> layer.alpha
        is PathLayer -> layer.alpha
        is TextLayer -> layer.alpha
        is ImageLayer -> layer.alpha
        is GroupLayer -> layer.alpha
    }

    private fun rotationOf(layer: WidgetLayer): String? = when (layer) {
        is ShapeLayer -> layer.rotation
        is PathLayer -> layer.rotation
        is TextLayer -> layer.rotation
        is ImageLayer -> layer.rotation
        is GroupLayer -> layer.rotation
    }

    private fun pivotOf(layer: WidgetLayer): Pair<Float, Float> = when (layer) {
        is ShapeLayer -> layer.pivotX to layer.pivotY
        is PathLayer -> layer.pivotX to layer.pivotY
        is TextLayer -> layer.pivotX to layer.pivotY
        is ImageLayer -> layer.pivotX to layer.pivotY
        is GroupLayer -> layer.pivotX to layer.pivotY
    }

    private fun colorAlpha(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val parsed = WidgetStyleApplier.parseColorOrNull(raw) ?: return 0
        return AndroidColor.alpha(parsed)
    }
}
