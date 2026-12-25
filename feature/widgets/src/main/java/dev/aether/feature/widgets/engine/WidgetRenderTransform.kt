package dev.aether.feature.widgets.engine

import android.graphics.RectF
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.schema.WidgetPreset
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shared placement math reused by [WidgetCanvasRenderer.render],
 * [RemoteViewsDispatcher.bindTouchZones], and Build overlays when Quick Style preview is ON.
 */
data class WidgetRenderTransform(
    val virtualWidth: Float,
    val virtualHeight: Float,
    val outWidth: Int,
    val outHeight: Int,
    val uniformScale: Float,
    val freeformScalable: Boolean,
    val contentScale: Float,
    val boxScale: Float,
    val innerZoom: Float,
    val drawLeft: Float,
    val drawTop: Float,
    val drawnWidth: Float,
    val drawnHeight: Float
) {
    val drawnBounds: RectF
        get() = RectF(drawLeft, drawTop, drawLeft + drawnWidth, drawTop + drawnHeight)

    /** Maps a point from virtual preset coordinates into rendered output pixel coordinates. */
    fun virtualToOutput(vx: Float, vy: Float): Pair<Float, Float> {
        val zx = if (innerZoom > 1.001f) (vx - virtualWidth * 0.5f) * innerZoom + virtualWidth * 0.5f else vx
        val zy = if (innerZoom > 1.001f) (vy - virtualHeight * 0.5f) * innerZoom + virtualHeight * 0.5f else vy
        return (drawLeft + zx * boxScale) to (drawTop + zy * boxScale)
    }

    /** Maps a point from rendered output pixel coordinates back into virtual preset coordinates. */
    fun outputToVirtual(px: Float, py: Float): Pair<Float, Float> {
        val safeScale = boxScale.coerceAtLeast(0.0001f)
        val rawX = (px - drawLeft) / safeScale
        val rawY = (py - drawTop) / safeScale
        val vx = if (innerZoom > 1.001f) (rawX - virtualWidth * 0.5f) / innerZoom + virtualWidth * 0.5f else rawX
        val vy = if (innerZoom > 1.001f) (rawY - virtualHeight * 0.5f) / innerZoom + virtualHeight * 0.5f else rawY
        return vx to vy
    }

    /** Maps a rectangle in output pixels into virtual preset coordinates. */
    fun outputRectToVirtual(left: Float, top: Float, right: Float, bottom: Float): RectF {
        val (vl, vt) = outputToVirtual(left, top)
        val (vr, vb) = outputToVirtual(right, bottom)
        return RectF(vl, vt, vr, vb)
    }

    companion object {
        fun compute(
            preset: WidgetPreset,
            targetWidthPx: Int,
            targetHeightPx: Int,
            styleOverride: WidgetStyleOverride,
            fillTargetBounds: Boolean
        ): WidgetRenderTransform {
            val virtualW = preset.canvas.width.coerceAtLeast(1f)
            val virtualH = preset.canvas.height.coerceAtLeast(1f)

            val clampedW = targetWidthPx.coerceIn(64, WidgetCanvasRenderer.MAX_RENDER_DIM_PX)
            val clampedH = targetHeightPx.coerceIn(64, WidgetCanvasRenderer.MAX_RENDER_DIM_PX)

            val uniformScale = min(clampedW / virtualW, clampedH / virtualH)
            val outW = if (fillTargetBounds) clampedW else (virtualW * uniformScale).roundToInt().coerceAtLeast(1)
            val outH = if (fillTargetBounds) clampedH else (virtualH * uniformScale).roundToInt().coerceAtLeast(1)

            val freeformScalable = WidgetStyleApplier.isFreeformScalable(preset, styleOverride)
            val maxScale = if (freeformScalable) {
                WidgetCanvasRenderer.MAX_FREEFORM_SCALE
            } else {
                WidgetCanvasRenderer.MAX_FRAMED_SCALE
            }
            val contentScale = styleOverride.contentScale.coerceIn(WidgetCanvasRenderer.MIN_SCALE, maxScale)

            val boxScale = if (freeformScalable) {
                uniformScale * contentScale
            } else {
                uniformScale * min(contentScale, 1f)
            }
            val drawnW = virtualW * boxScale
            val drawnH = virtualH * boxScale
            val freeW = if (freeformScalable) (outW - drawnW) else (outW - drawnW).coerceAtLeast(0f)
            val freeH = if (freeformScalable) (outH - drawnH) else (outH - drawnH).coerceAtLeast(0f)

            val anchorX = if (fillTargetBounds) styleOverride.anchor.xFactor else 0.5f
            val anchorY = if (fillTargetBounds) styleOverride.anchor.yFactor else 0.5f
            val nudgeX = if (fillTargetBounds) styleOverride.offsetX.coerceIn(-0.35f, 0.35f) * outW else 0f
            val nudgeY = if (fillTargetBounds) styleOverride.offsetY.coerceIn(-0.35f, 0.35f) * outH else 0f

            val drawLeft = freeW * anchorX + nudgeX
            val drawTop = freeH * anchorY + nudgeY
            val innerZoom = if (!freeformScalable && contentScale > 1.001f) contentScale else 1f

            return WidgetRenderTransform(
                virtualWidth = virtualW,
                virtualHeight = virtualH,
                outWidth = outW,
                outHeight = outH,
                uniformScale = uniformScale,
                freeformScalable = freeformScalable,
                contentScale = contentScale,
                boxScale = boxScale,
                innerZoom = innerZoom,
                drawLeft = drawLeft,
                drawTop = drawTop,
                drawnWidth = drawnW,
                drawnHeight = drawnH
            )
        }
    }
}
