package dev.aether.feature.widgets.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.os.SystemClock
import android.text.TextUtils
import android.util.LruCache
import dev.aether.feature.widgets.model.WidgetFontPreset
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.schema.GradientSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShadowSpec
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetGlobal
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class WidgetCanvasRenderer(private val tokenResolver: TokenResolver) {

    private val typefaceCache = ConcurrentHashMap<String, Typeface>()
    private val svgPathCache = ConcurrentHashMap<String, Path>()
    private val layerBitmapCache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    @Volatile
    private var cachedSnapshot: SystemSnapshot? = null
    @Volatile
    private var cachedSnapshotAtMs: Long = 0L
    @Volatile
    private var cachedToggleStates: Map<String, Boolean> = emptyMap()
    @Volatile
    private var cachedCycleStates: Map<String, Int> = emptyMap()
    private data class PendingMask(val path: Path, val invert: Boolean)
    // Mask state is scoped inside render() so concurrent UI preview and RemoteViews renders never clobber each other.

    private fun getSnapshot(
        toggleStates: Map<String, Boolean>,
        allowCache: Boolean,
        cycleStates: Map<String, Int> = emptyMap()
    ): SystemSnapshot {
        val now = SystemClock.elapsedRealtime()
        val prev = cachedSnapshot
        if (allowCache && prev != null && (now - cachedSnapshotAtMs) < 1200L &&
            cachedToggleStates == toggleStates && cachedCycleStates == cycleStates
        ) {
            return prev
        }
        return tokenResolver.captureSnapshot(toggleStates, cycleStates = cycleStates).also {
            cachedSnapshot = it
            cachedSnapshotAtMs = now
            cachedToggleStates = toggleStates
            cachedCycleStates = cycleStates
        }
    }

    fun render(
        preset: WidgetPreset,
        bundleDir: File,
        targetWidthPx: Int,
        targetHeightPx: Int,
        toggleStates: Map<String, Boolean>,
        styleOverride: WidgetStyleOverride = WidgetStyleOverride(),
        fillTargetBounds: Boolean = false,
        useCachedSnapshot: Boolean = false,
        animT: Float = 1f,
        snapshotOverride: SystemSnapshot? = null,
        cycleStates: Map<String, Int> = emptyMap()
    ): Bitmap {
        val virtualW = preset.canvas.width.coerceAtLeast(1f)
        val virtualH = preset.canvas.height.coerceAtLeast(1f)

        val transform = WidgetRenderTransform.compute(
            preset = preset,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx,
            styleOverride = styleOverride,
            fillTargetBounds = fillTargetBounds
        )
        val outW = transform.outWidth
        val outH = transform.outHeight

        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val baseSnapshot = snapshotOverride ?: getSnapshot(
            toggleStates,
            allowCache = useCachedSnapshot && animT >= 0.999f,
            cycleStates = cycleStates
        )
        val snapshot = if (abs(baseSnapshot.animT - animT) > 0.0005f) {
            baseSnapshot.copy(animT = animT)
        } else {
            baseSnapshot
        }

        val accentOverride = parseOptionalColor(styleOverride.accentHex)
        val surfaceTintOverride = parseOptionalColor(styleOverride.surfaceTintHex)
        val textColorOverride = parseOptionalColor(styleOverride.textColorHex)
        val effectiveUse12HourClock = styleOverride.use12HourClock ?: WidgetStyleApplier.parseClockFormat(preset.clockFormat)
        val bgOpacity = styleOverride.backgroundOpacity.coerceIn(0f, 1f)
        val maxRadius = min(virtualW, virtualH) * 0.5f
        val effectiveCornerRadius = (styleOverride.cornerRadius ?: preset.canvas.cornerRadius)
            .coerceIn(0f, maxRadius)

        val rawCanvasBg = parseColor(preset.canvas.backgroundColor, Color.TRANSPARENT)
        val isTransparentCanvas = WidgetStyleApplier.isTransparentCanvas(preset)
        val freeformScalable = transform.freeformScalable
        val boxScale = transform.boxScale
        val innerZoom = transform.innerZoom

        val globals = preset.globals
        val firstVisibleLayer = preset.layers.firstOrNull {
            tokenResolver.resolveVisibility(it.visibleWhen, snapshot, globals, virtualW, virtualH)
        }
        val firstShapeLayer = firstVisibleLayer as? ShapeLayer
        val firstShapeRotationDeg = firstShapeLayer?.let {
            tokenResolver.resolveAngle(it.rotation, snapshot, globals, virtualW, virtualH)
        } ?: 0f
        val firstShapeHasVisibleFill = firstShapeLayer != null && (
            firstShapeLayer.fillGradient != null ||
                Color.alpha(
                    parseColor(
                        resolveDynamicColorStr(firstShapeLayer.fillColor, snapshot, globals, virtualW, virtualH),
                        Color.TRANSPARENT
                    )
                ) > 0
            )
        val expandedCardBounds = WidgetStyleApplier.resolveExpandedCardBounds(
            preset = preset,
            firstVisibleLayer = firstVisibleLayer,
            transform = transform,
            styleOverride = styleOverride,
            fillTargetBounds = fillTargetBounds,
            effectiveCornerRadius = effectiveCornerRadius,
            firstLayerRotationDeg = firstShapeRotationDeg,
            hasVisibleFirstRectFill = firstShapeHasVisibleFill
        )
        // Prevent white/light anti-alias fringe when an opaque full-canvas Layer 0 covers a contrasting canvas bg
        val firstLayerIsOpaqueBackdrop = !isTransparentCanvas &&
            firstVisibleLayer is ShapeLayer &&
            firstVisibleLayer.shape.equals("rect", ignoreCase = true) &&
            firstVisibleLayer.maskMode.equals("none", ignoreCase = true) &&
            firstVisibleLayer.fillImage.isNullOrBlank() &&
            firstVisibleLayer.fillGradient == null &&
            firstVisibleLayer.alpha >= 0.995f &&
            firstVisibleLayer.strokeWidth <= 0f &&
            firstVisibleLayer.x <= 0.5f && firstVisibleLayer.y <= 0.5f &&
            firstVisibleLayer.width >= virtualW - 1f && firstVisibleLayer.height >= virtualH - 1f &&
            Color.alpha(
                parseColor(
                    resolveDynamicColorStr(firstVisibleLayer.fillColor, snapshot, globals, virtualW, virtualH),
                    Color.TRANSPARENT
                )
            ) == 255 &&
            styleOverride.surfacePreset == WidgetSurfacePreset.DEFAULT &&
            surfaceTintOverride == null &&
            bgOpacity >= 0.995f &&
            styleOverride.cornerRadius == null

        canvas.save()
        canvas.translate(transform.drawLeft, transform.drawTop)
        canvas.scale(boxScale, boxScale)

        val rootRect = if (expandedCardBounds != null) {
            RectF(
                expandedCardBounds.left,
                expandedCardBounds.top,
                expandedCardBounds.right,
                expandedCardBounds.bottom
            )
        } else {
            RectF(0f, 0f, virtualW, virtualH)
        }
        val rootCornerRadius = expandedCardBounds?.cornerRadius ?: effectiveCornerRadius
        if (!freeformScalable && !firstLayerIsOpaqueBackdrop) {
            val rootClip = Path().apply {
                addRoundRect(rootRect, rootCornerRadius, rootCornerRadius, Path.Direction.CW)
            }
            canvas.clipPath(rootClip)
        }

        val hasCustomBorder = styleOverride.hasCustomBorder()
        val drawCustomBorder = hasCustomBorder && !isTransparentCanvas && bgOpacity > 0.04f
        val hideOuterFrameForZeroOverride = hasCustomBorder &&
            ((styleOverride.borderWidthDp ?: 1.25f) <= 0.05f || styleOverride.borderOpacity <= 0.01f)
        if (!isTransparentCanvas && !firstLayerIsOpaqueBackdrop) {
            drawCanvasSurface(
                canvas = canvas,
                rect = rootRect,
                cornerRadius = rootCornerRadius,
                presetBgColor = rawCanvasBg,
                presetBgGradient = preset.canvas.backgroundGradient,
                surfacePreset = styleOverride.surfacePreset,
                surfaceTint = surfaceTintOverride,
                bgOpacity = bgOpacity,
                suppressDefaultRim = drawCustomBorder
            )
        }

        var clipAllSaves = 0
        var pendingClipNext: PendingMask? = null
        var seenNonBackdrop = false
        var matchedOuterBorder: ShapeLayer? = null

        for (layer in preset.layers) {
            if (!tokenResolver.resolveVisibility(layer.visibleWhen, snapshot, globals, virtualW, virtualH)) {
                continue
            }

            val maskSpec: PendingMask? = when {
                layer is ShapeLayer && !layer.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedShapeMaskPath(layer, snapshot, globals, virtualW, virtualH, effectiveCornerRadius)
                    p?.let { PendingMask(it, invert = layer.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                layer is PathLayer && !layer.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedPathMaskPath(layer, snapshot, globals, virtualW, virtualH)
                    p?.let { PendingMask(it, invert = layer.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                layer is TextLayer && !layer.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedTextMaskPath(layer, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride, effectiveUse12HourClock)
                    p?.let { PendingMask(it, invert = layer.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                else -> null
            }
            val maskModeStr = when (layer) {
                is ShapeLayer -> layer.maskMode
                is PathLayer -> layer.maskMode
                is TextLayer -> layer.maskMode
                else -> "none"
            }
            if (maskSpec != null) {
                if (maskModeStr.endsWith("_all", ignoreCase = true)) {
                    canvas.save()
                    if (maskSpec.invert) canvas.clipOutPath(maskSpec.path) else canvas.clipPath(maskSpec.path)
                    clipAllSaves++
                    continue
                } else if (maskModeStr.endsWith("_next", ignoreCase = true)) {
                    pendingClipNext = maskSpec
                    continue
                }
            }

            val nextMask = pendingClipNext
            pendingClipNext = null
            if (nextMask != null) {
                canvas.save()
                if (nextMask.invert) canvas.clipOutPath(nextMask.path) else canvas.clipPath(nextMask.path)
            }

            val isOuterFrame = layer is ShapeLayer && isOuterFrameBorder(layer, virtualW, virtualH)
            if (isOuterFrame && (drawCustomBorder || bgOpacity <= 0.04f || hideOuterFrameForZeroOverride)) {
                if (drawCustomBorder) matchedOuterBorder = layer
                if (nextMask != null) canvas.restore()
                continue
            }
            val isBackdropCandidate = !seenNonBackdrop && !isOuterFrame
            val isCircularBackdrop = isBackdropCandidate && isTransparentCanvas && layer is ShapeLayer &&
                isFullCircleBackdrop(layer, virtualW, virtualH)
            val isRectBackdrop = isBackdropCandidate && !isCircularBackdrop && layer is ShapeLayer &&
                WidgetStyleApplier.isOuterBackdrop(layer, virtualW, virtualH)
            if (!isOuterFrame && !isCircularBackdrop && !isRectBackdrop) {
                seenNonBackdrop = true
            }

            val shouldZoomLayer = innerZoom > 1.001f && !isOuterFrame && !isCircularBackdrop && !isRectBackdrop
            if (shouldZoomLayer) {
                canvas.save()
                canvas.scale(innerZoom, innerZoom, virtualW * 0.5f, virtualH * 0.5f)
            }

            val animOffset = resolveAnimOffset(layer, snapshot, globals, virtualW, virtualH)
            if (animOffset != null) {
                canvas.save()
                canvas.translate(animOffset.first, animOffset.second)
            }

            when (layer) {
                is ShapeLayer -> withLayerBlend(canvas, layer.blendMode, layer.removeColor) { c ->
                    drawShape(
                        canvas = c,
                        layer = layer,
                        bundleDir = bundleDir,
                        snapshot = snapshot,
                        globals = globals,
                        virtualW = virtualW,
                        virtualH = virtualH,
                        effectiveCornerRadius = effectiveCornerRadius,
                        isTransparentCanvas = isTransparentCanvas,
                        isBackdropCandidate = isBackdropCandidate,
                        styleOverride = styleOverride,
                        accentOverride = accentOverride,
                        surfaceTint = surfaceTintOverride,
                        effectiveUse12HourClock = effectiveUse12HourClock,
                        expandedCardBounds = expandedCardBounds
                    )
                }
                is PathLayer -> withLayerBlend(canvas, layer.blendMode, layer.removeColor) { c ->
                    drawPath(c, layer, snapshot, globals, virtualW, virtualH, accentOverride)
                }
                is TextLayer -> withLayerBlend(canvas, layer.blendMode, layer.removeColor) { c ->
                    drawText(
                        canvas = c,
                        layer = layer,
                        bundleDir = bundleDir,
                        snapshot = snapshot,
                        globals = globals,
                        virtualW = virtualW,
                        virtualH = virtualH,
                        styleOverride = styleOverride,
                        accentOverride = accentOverride,
                        textColorOverride = textColorOverride,
                        effectiveUse12HourClock = effectiveUse12HourClock
                    )
                }
                is ImageLayer -> withLayerBlend(canvas, layer.blendMode, layer.removeColor) { c ->
                    drawImage(c, layer, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride, textColorOverride, effectiveUse12HourClock)
                }
                is GroupLayer -> withLayerBlend(
                    canvas,
                    if (layer.removeColor == "none") "normal" else layer.blendMode,
                    layer.removeColor
                ) { c ->
                    drawGroup(
                        canvas = c,
                        layer = if (layer.removeColor == "none") layer else layer.copy(blendMode = "normal"),
                        bundleDir = bundleDir,
                        snapshot = snapshot,
                        globals = globals,
                        virtualW = virtualW,
                        virtualH = virtualH,
                        effectiveCornerRadius = effectiveCornerRadius,
                        isTransparentCanvas = isTransparentCanvas,
                        styleOverride = styleOverride,
                        accentOverride = accentOverride,
                        surfaceTint = surfaceTintOverride,
                        textColorOverride = textColorOverride,
                        effectiveUse12HourClock = effectiveUse12HourClock
                    )
                }
            }

            if (animOffset != null) {
                canvas.restore()
            }
            if (shouldZoomLayer) {
                canvas.restore()
            }
            if (nextMask != null) {
                canvas.restore()
            }
        }
        pendingClipNext = null
        repeat(clipAllSaves) { canvas.restore() }

        if (drawCustomBorder) {
            val fallbackStrokeColor = matchedOuterBorder?.let { border ->
                resolveDynamicColorStr(border.strokeColor, snapshot, globals, virtualW, virtualH)
                    ?.let { parseOptionalColor(it) }
            }
            drawCustomCardBorder(
                canvas = canvas,
                rect = rootRect,
                cornerRadius = rootCornerRadius,
                styleOverride = styleOverride,
                fallbackStrokeWidth = matchedOuterBorder?.strokeWidth,
                fallbackStrokeColor = fallbackStrokeColor
            )
        }

        canvas.restore()
        return bitmap
    }

    private fun drawGroup(
        canvas: Canvas,
        layer: GroupLayer,
        bundleDir: File,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float,
        effectiveCornerRadius: Float,
        isTransparentCanvas: Boolean,
        styleOverride: WidgetStyleOverride,
        accentOverride: Int?,
        surfaceTint: Int?,
        textColorOverride: Int?,
        effectiveUse12HourClock: Boolean?
    ) {
        if (layer.children.isEmpty()) return
        val groupAlpha = layer.alpha.coerceIn(0f, 1f)
        if (groupAlpha <= 0.004f) return

        val needsOffscreen = groupAlpha < 0.995f || !layer.blendMode.equals("normal", ignoreCase = true)
        val rotDeg = tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
        val sharedTintInt = resolveDynamicColorStr(layer.tintColor, snapshot, globals, virtualW, virtualH)
            ?.takeIf { it.isNotBlank() }?.let { parseOptionalColor(it) }
        val sharedStrokeHex = resolveDynamicColorStr(layer.sharedStrokeColor, snapshot, globals, virtualW, virtualH)
            ?.takeIf { it.isNotBlank() }
        val sharedStrokeW = layer.sharedStrokeWidth

        val saveCount = if (needsOffscreen) {
            val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = (groupAlpha * 255f).roundToInt().coerceIn(0, 255)
                applyLayerBlend(layer.blendMode)
            }
            canvas.saveLayer(null, layerPaint)
        } else {
            canvas.save()
        }

        if (rotDeg != 0f) {
            val px = layer.x + layer.width * layer.pivotX
            val py = layer.y + layer.height * layer.pivotY
            canvas.rotate(rotDeg, px, py)
        }
        applyFlip(canvas, layer)
        canvas.translate(layer.x, layer.y)

        var groupClipNext: PendingMask? = null
        var groupClipAllSaves = 0

        val layoutChildren = computeAutoStackChildren(layer, snapshot, globals, virtualW, virtualH)
        for (rawChild in layoutChildren) {
            val child: WidgetLayer = if (sharedTintInt != null || sharedStrokeHex != null || sharedStrokeW != null) {
                val resolvedTintHex = resolveDynamicColorStr(layer.tintColor, snapshot, globals, virtualW, virtualH)
                    ?.takeIf { it.isNotBlank() }
                when (rawChild) {
                    is ShapeLayer -> rawChild.copy(
                        fillColor = if (resolvedTintHex != null && WidgetStyleApplier.hasVisibleColor(rawChild.fillColor)) {
                            resolvedTintHex
                        } else {
                            rawChild.fillColor
                        },
                        strokeColor = sharedStrokeHex ?: rawChild.strokeColor,
                        strokeWidth = sharedStrokeW ?: rawChild.strokeWidth
                    )
                    is PathLayer -> rawChild.copy(
                        fillColor = if (resolvedTintHex != null && WidgetStyleApplier.hasVisibleColor(rawChild.fillColor)) {
                            resolvedTintHex
                        } else {
                            rawChild.fillColor
                        },
                        strokeColor = sharedStrokeHex ?: rawChild.strokeColor,
                        strokeWidth = sharedStrokeW ?: rawChild.strokeWidth
                    )
                    is TextLayer -> rawChild.copy(
                        color = if (
                            textColorOverride == null &&
                            resolvedTintHex != null &&
                            WidgetStyleApplier.hasVisibleColor(rawChild.color)
                        ) {
                            resolvedTintHex
                        } else {
                            rawChild.color
                        },
                        strokeColor = sharedStrokeHex ?: rawChild.strokeColor,
                        strokeWidth = sharedStrokeW ?: rawChild.strokeWidth
                    )
                    is ImageLayer -> rawChild.copy(
                        tint = if (textColorOverride == null && resolvedTintHex != null) {
                            resolvedTintHex
                        } else {
                            rawChild.tint
                        }
                    )
                    is GroupLayer -> rawChild
                }
            } else rawChild

            val childMaskSpec: PendingMask? = when {
                child is ShapeLayer && !child.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedShapeMaskPath(child, snapshot, globals, virtualW, virtualH, effectiveCornerRadius)
                    p?.let { PendingMask(it, invert = child.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                child is PathLayer && !child.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedPathMaskPath(child, snapshot, globals, virtualW, virtualH)
                    p?.let { PendingMask(it, invert = child.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                child is TextLayer && !child.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedTextMaskPath(child, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride, effectiveUse12HourClock)
                    p?.let { PendingMask(it, invert = child.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                else -> null
            }
            val childMaskModeStr = when (child) {
                is ShapeLayer -> child.maskMode
                is PathLayer -> child.maskMode
                is TextLayer -> child.maskMode
                else -> "none"
            }
            if (childMaskSpec != null) {
                if (childMaskModeStr.endsWith("_all", ignoreCase = true)) {
                    canvas.save()
                    if (childMaskSpec.invert) canvas.clipOutPath(childMaskSpec.path) else canvas.clipPath(childMaskSpec.path)
                    groupClipAllSaves++
                    continue
                } else if (childMaskModeStr.endsWith("_next", ignoreCase = true)) {
                    groupClipNext = childMaskSpec
                    continue
                }
            }

            val nextMask = groupClipNext
            groupClipNext = null
            if (nextMask != null) {
                canvas.save()
                if (nextMask.invert) canvas.clipOutPath(nextMask.path) else canvas.clipPath(nextMask.path)
            }

            val childAnimOffset = resolveAnimOffset(child, snapshot, globals, virtualW, virtualH)
            if (childAnimOffset != null) {
                canvas.save()
                canvas.translate(childAnimOffset.first, childAnimOffset.second)
            }

            when (child) {
                is ShapeLayer -> withLayerBlend(canvas, child.blendMode, child.removeColor) { c ->
                    drawShape(
                        canvas = c,
                        layer = child,
                        bundleDir = bundleDir,
                        snapshot = snapshot,
                        globals = globals,
                        virtualW = virtualW,
                        virtualH = virtualH,
                        effectiveCornerRadius = effectiveCornerRadius,
                        isTransparentCanvas = isTransparentCanvas,
                        isBackdropCandidate = false,
                        styleOverride = styleOverride,
                        accentOverride = accentOverride,
                        surfaceTint = surfaceTint,
                        effectiveUse12HourClock = effectiveUse12HourClock
                    )
                }
                is PathLayer -> withLayerBlend(canvas, child.blendMode, child.removeColor) { c ->
                    drawPath(c, child, snapshot, globals, virtualW, virtualH, accentOverride)
                }
                is TextLayer -> withLayerBlend(canvas, child.blendMode, child.removeColor) { c ->
                    drawText(
                        canvas = c,
                        layer = child,
                        bundleDir = bundleDir,
                        snapshot = snapshot,
                        globals = globals,
                        virtualW = virtualW,
                        virtualH = virtualH,
                        styleOverride = styleOverride,
                        accentOverride = accentOverride,
                        textColorOverride = textColorOverride ?: sharedTintInt,
                        effectiveUse12HourClock = effectiveUse12HourClock
                    )
                }
                is ImageLayer -> withLayerBlend(canvas, child.blendMode, child.removeColor) { c ->
                    drawImage(
                        canvas = c,
                        layer = child,
                        bundleDir = bundleDir,
                        snapshot = snapshot,
                        globals = globals,
                        virtualW = virtualW,
                        virtualH = virtualH,
                        styleOverride = styleOverride,
                        textColorOverride = textColorOverride ?: sharedTintInt,
                        effectiveUse12HourClock = effectiveUse12HourClock
                    )
                }
                is GroupLayer -> withLayerBlend(
                    canvas,
                    if (child.removeColor == "none") "normal" else child.blendMode,
                    child.removeColor
                ) { c ->
                    drawGroup(
                        canvas = c,
                        layer = if (child.removeColor == "none") child else child.copy(blendMode = "normal"),
                        bundleDir = bundleDir,
                        snapshot = snapshot,
                        globals = globals,
                        virtualW = virtualW,
                        virtualH = virtualH,
                        effectiveCornerRadius = effectiveCornerRadius,
                        isTransparentCanvas = isTransparentCanvas,
                        styleOverride = styleOverride,
                        accentOverride = accentOverride,
                        surfaceTint = surfaceTint,
                        textColorOverride = textColorOverride ?: sharedTintInt,
                        effectiveUse12HourClock = effectiveUse12HourClock
                    )
                }
            }

            if (childAnimOffset != null) canvas.restore()
            if (nextMask != null) canvas.restore()
        }
        repeat(groupClipAllSaves) { canvas.restore() }
        canvas.restoreToCount(saveCount)
    }

    private fun drawCanvasSurface(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        presetBgColor: Int,
        presetBgGradient: GradientSpec?,
        surfacePreset: WidgetSurfacePreset,
        surfaceTint: Int?,
        bgOpacity: Float,
        suppressDefaultRim: Boolean = false
    ) {
        val surface = WidgetStyleApplier.resolveEffectiveCanvasSurface(
            presetBgColor = presetBgColor,
            presetBgGradient = presetBgGradient,
            surfacePreset = surfacePreset,
            surfaceTint = surfaceTint,
            bgOpacity = bgOpacity,
            suppressDefaultRim = suppressDefaultRim
        ) ?: return

        val alphaInt = (bgOpacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        val bgGradient = buildGradientShader(surface.backgroundGradient, rect, null)
        if (bgGradient != null) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = bgGradient
                alpha = alphaInt
            }
            canvas.drawRect(rect, bgPaint)
        } else {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = applyAlpha(surface.backgroundColor, bgOpacity)
            }
            canvas.drawRect(rect, bgPaint)
        }
        val rimColor = surface.rimColor
        if (rimColor != null) {
            drawSurfaceRim(canvas, rect, cornerRadius, rimColor, bgOpacity, surface.rimStrokeWidth, surface.rimInset)
        }
    }

    private fun drawSurfaceRim(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        rimColor: Int,
        bgOpacity: Float,
        strokeWidthPx: Float = 1.25f,
        insetPx: Float = 0.625f
    ) {
        if (bgOpacity <= 0.05f) return
        val rimRect = RectF(rect.left + insetPx, rect.top + insetPx, rect.right - insetPx, rect.bottom - insetPx)
        val innerRadius = (cornerRadius - insetPx).coerceAtLeast(0f)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeWidthPx
            color = applyAlpha(rimColor, bgOpacity)
        }
        canvas.drawRoundRect(rimRect, innerRadius, innerRadius, rimPaint)
    }

    private fun drawCustomCardBorder(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        styleOverride: WidgetStyleOverride,
        fallbackStrokeWidth: Float? = null,
        fallbackStrokeColor: Int? = null
    ) {
        val spec = WidgetStyleApplier.resolveCustomBorderSpec(
            styleOverride = styleOverride,
            effectiveCornerRadius = cornerRadius,
            fallbackStrokeWidth = fallbackStrokeWidth,
            fallbackStrokeColor = fallbackStrokeColor
        ) ?: return

        val rimRect = RectF(
            rect.left + spec.inset,
            rect.top + spec.inset,
            rect.right - spec.inset,
            rect.bottom - spec.inset
        )
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = spec.strokeWidth
            color = spec.colorArgb
        }
        canvas.drawRoundRect(rimRect, spec.cornerRadius, spec.cornerRadius, rimPaint)
    }

    private fun isOuterFrameBorder(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean =
        WidgetStyleApplier.isOuterFrameBorder(layer, virtualW, virtualH)

    private fun isFullCircleBackdrop(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean =
        WidgetStyleApplier.isFullCircleBackdrop(layer, virtualW, virtualH)

    private fun resolveDynamicColorStr(
        raw: String?,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float
    ): String? {
        if (raw.isNullOrBlank()) return raw
        if (!raw.contains('$') && !raw.contains("{{")) return raw
        return tokenResolver.resolveTemplate(raw, snapshot, globals, virtualW, virtualH).trim()
    }

    private fun buildTransformedShapeMaskPath(
        layer: ShapeLayer,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float,
        effectiveCornerRadius: Float
    ): Path? {
        val rect = RectF(layer.x, layer.y, layer.x + layer.width, layer.y + layer.height)
        val kind = layer.shape.lowercase(Locale.US)
        val radius = when {
            kind == "pill" -> min(layer.width, layer.height) * 0.5f
            isOuterFrameBorder(layer, virtualW, virtualH) -> effectiveCornerRadius
            else -> layer.cornerRadius
        }
        val basePath = buildShapePath(kind, rect, layer.startAngle, layer.sweepAngle) ?: Path().apply {
            if (kind == "circle") addOval(rect, Path.Direction.CW)
            else addRoundRect(rect, radius, radius, Path.Direction.CW)
        }
        val rotDeg = tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
        if (rotDeg != 0f || layer.flipX || layer.flipY) {
            val matrix = Matrix()
            val px = layer.x + layer.width * layer.pivotX
            val py = layer.y + layer.height * layer.pivotY
            if (layer.flipX || layer.flipY) {
                matrix.postScale(if (layer.flipX) -1f else 1f, if (layer.flipY) -1f else 1f, layer.x + layer.width * 0.5f, layer.y + layer.height * 0.5f)
            }
            if (rotDeg != 0f) {
                matrix.postRotate(rotDeg, px, py)
            }
            basePath.transform(matrix)
        }
        return basePath
    }

    private fun buildTransformedPathMaskPath(
        layer: PathLayer,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float
    ): Path? {
        if (layer.pathData.isBlank()) return null
        val cacheKey = "${layer.fillType}:${layer.pathData}"
        val parsed = svgPathCache.getOrPut(cacheKey) {
            val p = runCatching { SvgPathParser.parse(layer.pathData) }.getOrNull() ?: return null
            if (layer.fillType.equals("evenOdd", ignoreCase = true)) {
                p.fillType = Path.FillType.EVEN_ODD
            }
            p
        }
        val vpW = layer.viewportWidth.coerceAtLeast(1f)
        val vpH = layer.viewportHeight.coerceAtLeast(1f)
        val sx = layer.width / vpW
        val sy = layer.height / vpH
        val matrix = Matrix()
        matrix.postScale(sx, sy)
        matrix.postTranslate(layer.x, layer.y)
        if (layer.flipX || layer.flipY) {
            matrix.postScale(
                if (layer.flipX) -1f else 1f,
                if (layer.flipY) -1f else 1f,
                layer.x + layer.width * 0.5f,
                layer.y + layer.height * 0.5f
            )
        }
        val rotDeg = tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
        if (rotDeg != 0f) {
            matrix.postRotate(rotDeg, layer.x + layer.width * layer.pivotX, layer.y + layer.height * layer.pivotY)
        }
        val transformed = Path(parsed)
        transformed.transform(matrix)
        return transformed
    }

    private fun computeAutoStackChildren(
        group: GroupLayer,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float
    ): List<WidgetLayer> {
        val visibleChildren = group.children.filter {
            tokenResolver.resolveVisibility(it.visibleWhen, snapshot, globals, virtualW, virtualH)
        }
        if (visibleChildren.isEmpty()) return emptyList()
        val mode = group.layoutMode.lowercase(Locale.US)
        if (mode != "row" && mode != "column") return visibleChildren
        val gap = group.spacing.coerceAtLeast(0f)
        val crossSize = if (mode == "row") {
            visibleChildren.maxOfOrNull { it.height } ?: group.height
        } else {
            visibleChildren.maxOfOrNull { it.width } ?: group.width
        }
        var cursor = 0f
        return visibleChildren.map { child ->
            val nx: Float
            val ny: Float
            if (mode == "row") {
                nx = cursor
                ny = when (group.alignItems.lowercase(Locale.US)) {
                    "start" -> 0f
                    "end" -> (crossSize - child.height).coerceAtLeast(0f)
                    else -> (crossSize - child.height) * 0.5f
                }
                cursor += child.width + gap
            } else {
                ny = cursor
                nx = when (group.alignItems.lowercase(Locale.US)) {
                    "start" -> 0f
                    "end" -> (crossSize - child.width).coerceAtLeast(0f)
                    else -> (crossSize - child.width) * 0.5f
                }
                cursor += child.height + gap
            }
            when (child) {
                is ShapeLayer -> child.copy(x = nx, y = ny)
                is PathLayer -> child.copy(x = nx, y = ny)
                is TextLayer -> child.copy(x = nx, y = ny)
                is ImageLayer -> child.copy(x = nx, y = ny)
                is GroupLayer -> child.copy(x = nx, y = ny)
            }
        }
    }

    private fun buildTransformedTextMaskPath(
        layer: TextLayer,
        bundleDir: File,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float,
        styleOverride: WidgetStyleOverride,
        effectiveUse12HourClock: Boolean?
    ): Path? {
        val rawResolved = tokenResolver.resolveTemplate(layer.text, snapshot, globals, virtualW, virtualH, effectiveUse12HourClock)
        val resolved = if (WidgetStyleApplier.resolveEffectiveUppercase(layer.uppercase, styleOverride.textCasePreset)) {
            rawResolved.uppercase(Locale.getDefault())
        } else {
            rawResolved
        }
        if (resolved.isEmpty()) return null
        val resolvedSize = layer.fontSize.coerceAtLeast(4f)
        val resolvedLetterSpacing = (layer.letterSpacing + styleOverride.letterSpacingDelta).coerceIn(-0.15f, 0.45f)
        val resolvedTypeface = resolveTypeface(bundleDir, layer.font, layer.fontWeight, styleOverride)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = resolvedSize
            letterSpacing = resolvedLetterSpacing
            typeface = resolvedTypeface
        }
        val alignment = when (layer.align.lowercase(Locale.US)) {
            "center" -> Layout.Alignment.ALIGN_CENTER
            "right" -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
        val layoutWidth = layer.width.roundToInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder
            .obtain(resolved, 0, resolved.length, paint, layoutWidth)
            .setAlignment(alignment)
            .setIncludePad(false)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, layer.lineSpacingMultiplier.coerceAtLeast(0.5f))
            .setMaxLines(layer.maxLines.coerceAtLeast(1))
            .build()
        val dy = computeTextOpticalDy(layout, resolved, layer.height, layer.verticalAlign)
        val dx = computeTextOpticalDx(layout, resolved, layer.width, layer.align)
        val combined = Path()
        val linePath = Path()
        for (i in 0 until layout.lineCount) {
            val start = layout.getLineStart(i)
            val end = layout.getLineEnd(i)
            val lineStr = resolved.substring(start, end).trimEnd('\n', '\r')
            if (lineStr.isEmpty()) continue
            linePath.reset()
            paint.getTextPath(lineStr, 0, lineStr.length, layout.getLineLeft(i), layout.getLineBaseline(i).toFloat(), linePath)
            combined.addPath(linePath)
        }
        val matrix = Matrix()
        matrix.postTranslate(layer.x + dx, layer.y + dy)
        val rotDeg = tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
        if (layer.flipX || layer.flipY) {
            matrix.postScale(if (layer.flipX) -1f else 1f, if (layer.flipY) -1f else 1f, layer.x + layer.width * 0.5f, layer.y + layer.height * 0.5f)
        }
        if (rotDeg != 0f) {
            matrix.postRotate(rotDeg, layer.x + layer.width * layer.pivotX, layer.y + layer.height * layer.pivotY)
        }
        combined.transform(matrix)
        return combined
    }

    private fun drawShape(
        canvas: Canvas,
        layer: ShapeLayer,
        bundleDir: File,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float,
        effectiveCornerRadius: Float,
        isTransparentCanvas: Boolean,
        isBackdropCandidate: Boolean,
        styleOverride: WidgetStyleOverride,
        accentOverride: Int?,
        surfaceTint: Int?,
        effectiveUse12HourClock: Boolean?,
        expandedCardBounds: WidgetStyleApplier.ExpandedCardBounds? = null
    ) {
        val bgOpacity = styleOverride.backgroundOpacity.coerceIn(0f, 1f)

        val isOuterFrame = isOuterFrameBorder(layer, virtualW, virtualH)
        if (isOuterFrame && bgOpacity <= 0.04f) return

        val isCircleBackdrop = isBackdropCandidate && isTransparentCanvas && isFullCircleBackdrop(layer, virtualW, virtualH)
        val isRectBackdrop = isBackdropCandidate && !isOuterFrame && !isCircleBackdrop &&
            WidgetStyleApplier.isOuterBackdrop(layer, virtualW, virtualH)
        if (isRectBackdrop && bgOpacity <= 0.005f) return

        val expandBounds = expandedCardBounds?.takeIf {
            isOuterFrame || (isRectBackdrop && layer.shape.equals("rect", ignoreCase = true) && layer.fillImage.isNullOrBlank())
        }
        val expandToCardBounds = expandBounds != null
        val rect = if (expandBounds != null) {
            val insetL = layer.x.coerceAtLeast(0f)
            val insetT = layer.y.coerceAtLeast(0f)
            val insetR = (virtualW - (layer.x + layer.width)).coerceAtLeast(0f)
            val insetB = (virtualH - (layer.y + layer.height)).coerceAtLeast(0f)
            RectF(
                expandBounds.left + insetL,
                expandBounds.top + insetT,
                expandBounds.right - insetR,
                expandBounds.bottom - insetB
            )
        } else {
            RectF(layer.x, layer.y, layer.x + layer.width, layer.y + layer.height)
        }

        val effectiveAlpha = when {
            isCircleBackdrop || isRectBackdrop -> layer.alpha * bgOpacity
            isOuterFrame -> layer.alpha * bgOpacity
            else -> layer.alpha
        }.coerceIn(0f, 1f)

        val alphaInt = (effectiveAlpha * 255f).roundToInt()
        if (alphaInt <= 0) return

        val rotDeg = if (expandToCardBounds) 0f else tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
        canvas.save()
        if (rotDeg != 0f) {
            val px = layer.x + layer.width * layer.pivotX
            val py = layer.y + layer.height * layer.pivotY
            canvas.rotate(rotDeg, px, py)
        }
        if (!expandToCardBounds) {
            applyFlip(canvas, layer)
        }

        val dynFillColor = resolveDynamicColorStr(layer.fillColor, snapshot, globals, virtualW, virtualH)
        val dynStrokeColor = resolveDynamicColorStr(layer.strokeColor, snapshot, globals, virtualW, virtualH)
        val dynTrackColor = resolveDynamicColorStr(layer.trackColor, snapshot, globals, virtualW, virtualH)

        val kind = layer.shape.lowercase(Locale.US)
        when (kind) {
            "arc" -> {
                val inset = layer.strokeWidth * 0.5f
                val arcRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                val progress = tokenResolver.resolveProgress(layer.progressToken, snapshot, globals, virtualW, virtualH)
                val cap = parseStrokeCap(layer.strokeCap)

                val segmentCount = segmentCountOf(layer)
                if (!dynTrackColor.isNullOrBlank()) {
                    val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = cap
                        strokeWidth = layer.strokeWidth.coerceAtLeast(1f)
                        color = applyAlpha(parseColor(dynTrackColor, Color.DKGRAY), effectiveAlpha)
                    }
                    trackPaint.applyLayerBlend("")
                    if (segmentCount > 0) {
                        drawArcSegments(canvas, arcRect, layer, segmentCount, segmentCount, trackPaint)
                    } else if (layer.sweepAngle >= 360f) {
                        canvas.drawOval(arcRect, trackPaint)
                    } else {
                        canvas.drawArc(arcRect, layer.startAngle, layer.sweepAngle, false, trackPaint)
                    }
                }

                val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = cap
                    strokeWidth = layer.strokeWidth.coerceAtLeast(1f)
                    val shader = buildGradientShader(layer.strokeGradient, arcRect, accentOverride)
                    if (shader != null) {
                        this.shader = shader
                        alpha = alphaInt
                    } else {
                        val baseColor = parseColor(dynStrokeColor, Color.WHITE)
                        val tinted = WidgetStyleApplier.resolveProgressColor(
                            baseColor = baseColor,
                            accentOverride = accentOverride,
                            hasProgressToken = !layer.progressToken.isNullOrBlank(),
                            minAlpha = 215
                        )
                        color = applyAlpha(tinted, effectiveAlpha)
                    }
                }
                applyShadow(arcPaint, layer.shadow)
                arcPaint.applyDash(layer.strokeDash, layer.strokeDashGap)
                arcPaint.applyLayerBlend("")
                if (segmentCount > 0) {
                    val filled = (segmentCount * progress).roundToInt()
                    drawArcSegments(canvas, arcRect, layer, segmentCount, filled, arcPaint)
                } else {
                    canvas.drawArc(arcRect, layer.startAngle, layer.sweepAngle * progress, false, arcPaint)
                }
            }

            "bar" -> {
                val progress = tokenResolver.resolveProgress(layer.progressToken, snapshot, globals, virtualW, virtualH)
                val radius = if (layer.cornerRadius > 0f) layer.cornerRadius else min(layer.width, layer.height) * 0.5f
                val segmentCount = segmentCountOf(layer)
                if (!dynTrackColor.isNullOrBlank()) {
                    val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        color = applyAlpha(parseColor(dynTrackColor, Color.DKGRAY), effectiveAlpha)
                    }
                    trackPaint.applyLayerBlend("")
                    if (segmentCount > 0) {
                        drawBarSegments(canvas, rect, layer, segmentCount, segmentCount, trackPaint)
                    } else {
                        canvas.drawRoundRect(rect, radius, radius, trackPaint)
                    }
                }
                val filledW = (layer.width * progress).coerceAtLeast(0f)
                if (filledW > 0.5f) {
                    val fillRect = RectF(rect.left, rect.top, rect.left + filledW, rect.bottom)
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        val shader = buildGradientShader(layer.fillGradient, rect, accentOverride)
                        if (shader != null) {
                            this.shader = shader
                            alpha = alphaInt
                        } else {
                            val baseColor = parseColor(dynFillColor, Color.WHITE)
                            val tinted = WidgetStyleApplier.resolveProgressColor(
                                baseColor = baseColor,
                                accentOverride = accentOverride,
                                hasProgressToken = !layer.progressToken.isNullOrBlank(),
                                minAlpha = 225
                            )
                            color = applyAlpha(tinted, effectiveAlpha)
                        }
                    }
                    applyShadow(fillPaint, layer.shadow)
                    fillPaint.applyLayerBlend("")
                    if (segmentCount > 0) {
                        val filled = (segmentCount * progress).roundToInt()
                        drawBarSegments(canvas, rect, layer, segmentCount, filled, fillPaint)
                    } else {
                        canvas.save()
                        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
                        canvas.clipPath(clip)
                        canvas.drawRoundRect(fillRect, radius, radius, fillPaint)
                        canvas.restore()
                    }
                }
            }

            "line" -> {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = parseStrokeCap(layer.strokeCap)
                    strokeWidth = layer.strokeWidth.coerceAtLeast(1f)
                    val shader = buildGradientShader(layer.strokeGradient, rect, accentOverride)
                    if (shader != null) {
                        this.shader = shader
                        alpha = alphaInt
                    } else {
                        val baseColor = parseColor(dynStrokeColor ?: dynFillColor, Color.WHITE)
                        val tinted = maybeApplyAccent(baseColor, accentOverride)
                        color = applyAlpha(tinted, effectiveAlpha)
                    }
                }
                applyShadow(strokePaint, layer.shadow)
                strokePaint.applyDash(layer.strokeDash, layer.strokeDashGap)
                strokePaint.applyLayerBlend("")
                canvas.drawLine(rect.left, rect.top, rect.right, rect.bottom, strokePaint)
            }

            else -> {
                val radius = when {
                    expandBounds != null -> {
                        val inset = layer.x.coerceAtLeast(0f)
                        (expandBounds.cornerRadius - inset).coerceAtLeast(0f)
                    }
                    isOuterFrame -> (effectiveCornerRadius - layer.x.coerceAtLeast(0f)).coerceAtLeast(0f)
                    isRectBackdrop && styleOverride.cornerRadius != null && kind == "rect" -> effectiveCornerRadius
                    kind == "pill" -> min(layer.width, layer.height) * 0.5f
                    else -> layer.cornerRadius
                }

                val isInnerDial = layer.width < virtualW * 0.94f
                val resolvedRectSurface = if (isRectBackdrop) {
                    WidgetStyleApplier.resolveEffectiveCanvasSurface(
                        presetBgColor = parseColor(dynFillColor, Color.TRANSPARENT),
                        presetBgGradient = layer.fillGradient,
                        surfacePreset = styleOverride.surfacePreset,
                        surfaceTint = surfaceTint,
                        bgOpacity = bgOpacity,
                        suppressDefaultRim = true
                    )
                } else {
                    null
                }
                val resolvedGradientSpec = when {
                    isCircleBackdrop && surfaceTint != null -> {
                        tintedGradientForCircle(surfaceTint, styleOverride.surfacePreset, isInnerDial)
                    }
                    isCircleBackdrop && styleOverride.surfacePreset != WidgetSurfacePreset.DEFAULT -> {
                        surfaceGradientForCircle(styleOverride.surfacePreset, isInnerDial)
                    }
                    isRectBackdrop && resolvedRectSurface != null -> resolvedRectSurface.backgroundGradient
                    else -> layer.fillGradient
                }
                val resolvedSolidColor = when {
                    isCircleBackdrop && surfaceTint == null && styleOverride.surfacePreset == WidgetSurfacePreset.AMOLED -> {
                        if (isInnerDial) "#FF000000" else "#FF0E0E10"
                    }
                    isRectBackdrop && resolvedRectSurface != null -> {
                        if (resolvedRectSurface.backgroundGradient != null) null
                        else WidgetStyleApplier.formatHexArgb(resolvedRectSurface.backgroundColor)
                    }
                    else -> dynFillColor
                }

                val shapePath = buildShapePath(kind, rect, layer.startAngle, layer.sweepAngle)
                if (kind == "slice") {
                    // Pie track + progress: the track is the full slice, the fill follows the token.
                    if (shapePath != null && !dynTrackColor.isNullOrBlank()) {
                        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.FILL
                            color = applyAlpha(parseColor(dynTrackColor, Color.DKGRAY), effectiveAlpha)
                        }
                        trackPaint.applyLayerBlend("")
                        canvas.drawPath(shapePath, trackPaint)
                    }
                }
                val fillPath = if (kind == "slice") {
                    val progress = tokenResolver.resolveProgress(layer.progressToken, snapshot, globals, virtualW, virtualH)
                    buildShapePath(kind, rect, layer.startAngle, layer.sweepAngle * progress)
                } else {
                    shapePath
                }

                var drewFillImage = false
                if (!layer.fillImage.isNullOrBlank()) {
                    val pseudoImg = ImageLayer(
                        x = layer.x,
                        y = layer.y,
                        width = layer.width,
                        height = layer.height,
                        src = layer.fillImage,
                        scaleType = layer.fillImageScaleType,
                        cornerRadius = 0f,
                        alpha = effectiveAlpha,
                        blurRadius = layer.fillImageBlur,
                        dimAmount = layer.fillImageDim,
                        grayscale = layer.fillImageGrayscale
                    )
                    val imgFile = resolveImageFile(pseudoImg, bundleDir, snapshot, globals, virtualW, virtualH, effectiveUse12HourClock)
                    if (imgFile != null && imgFile.exists()) {
                        val cacheKey = "${imgFile.absolutePath}|${imgFile.lastModified()}"
                        val decoded = layerBitmapCache.get(cacheKey)?.takeUnless { it.isRecycled }
                            ?: decodeSampled(imgFile)?.also { layerBitmapCache.put(cacheKey, it) }
                        if (decoded != null) {
                            val processed = applyImageFx(decoded, pseudoImg, cacheKey)
                            val bw = processed.width.toFloat().coerceAtLeast(1f)
                            val bh = processed.height.toFloat().coerceAtLeast(1f)
                            val sc = if (layer.fillImageScaleType.equals("fit", ignoreCase = true)) {
                                min(layer.width / bw, layer.height / bh)
                            } else {
                                max(layer.width / bw, layer.height / bh)
                            }
                            val m = Matrix().apply {
                                postScale(sc, sc)
                                postTranslate(layer.x + (layer.width - bw * sc) * 0.5f, layer.y + (layer.height - bh * sc) * 0.5f)
                            }
                            val clipPath = fillPath ?: Path().apply {
                                if (kind == "circle") addOval(rect, Path.Direction.CW)
                                else addRoundRect(rect, radius, radius, Path.Direction.CW)
                            }
                            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                                alpha = alphaInt
                            }
                            canvas.save()
                            canvas.clipPath(clipPath)
                            canvas.drawBitmap(processed, m, bmpPaint)
                            canvas.restore()
                            drewFillImage = true
                        }
                    }
                }

                val fillShader = if (!drewFillImage) buildGradientShader(resolvedGradientSpec, rect, accentOverride) else null
                if (!drewFillImage && (fillShader != null || !resolvedSolidColor.isNullOrBlank())) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        if (fillShader != null) {
                            shader = fillShader
                            alpha = alphaInt
                        } else {
                            val baseColor = parseColor(resolvedSolidColor, Color.TRANSPARENT)
                            val tinted = maybeApplyAccent(baseColor, accentOverride)
                            color = applyAlpha(tinted, effectiveAlpha)
                        }
                    }
                    applyShadow(fillPaint, layer.shadow)
                    fillPaint.applyLayerBlend("")
                    if (fillPath != null) {
                        canvas.drawPath(fillPath, fillPaint)
                    } else if (kind == "circle") {
                        canvas.drawOval(rect, fillPaint)
                    } else {
                        canvas.drawRoundRect(rect, radius, radius, fillPaint)
                    }
                }

                val strokeShader = buildGradientShader(layer.strokeGradient, rect, accentOverride)
                if ((strokeShader != null || !dynStrokeColor.isNullOrBlank()) && layer.strokeWidth > 0f) {
                    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = layer.strokeWidth
                        strokeCap = parseStrokeCap(layer.strokeCap)
                        strokeJoin = Paint.Join.ROUND
                        if (strokeShader != null) {
                            shader = strokeShader
                            alpha = alphaInt
                        } else {
                            val baseColor = parseColor(dynStrokeColor, Color.TRANSPARENT)
                            val tinted = maybeApplyAccent(baseColor, accentOverride)
                            color = applyAlpha(tinted, effectiveAlpha)
                        }
                    }
                    strokePaint.applyDash(layer.strokeDash, layer.strokeDashGap)
                    strokePaint.applyLayerBlend("")
                    if (fillPath != null) {
                        canvas.drawPath(shapePath ?: fillPath, strokePaint)
                    } else if (kind == "circle") {
                        canvas.drawOval(rect, strokePaint)
                    } else {
                        canvas.drawRoundRect(rect, radius, radius, strokePaint)
                    }
                }
            }
        }

        canvas.restore()
    }

    private fun applyFlip(canvas: Canvas, layer: WidgetLayer) {
        if (!layer.flipX && !layer.flipY) return
        canvas.scale(
            if (layer.flipX) -1f else 1f,
            if (layer.flipY) -1f else 1f,
            layer.x + layer.width * 0.5f,
            layer.y + layer.height * 0.5f
        )
    }

    private fun Paint.applyDash(dash: Float, gap: Float) {
        if (dash >= 1f) {
            val g = if (gap >= 1f) gap else dash
            pathEffect = DashPathEffect(floatArrayOf(dash, g), 0f)
        }
    }

    private fun isCustomBlendMode(mode: String): Boolean {
        val m = mode.trim()
        return m.isNotEmpty() && !m.equals("normal", ignoreCase = true)
    }

    /** Composites an entire layer offscreen so fill, stroke, shadow, text, and images blend as one unit. */
    private inline fun withLayerBlend(
        canvas: Canvas,
        mode: String,
        removeColor: String,
        block: (Canvas) -> Unit
    ) {
        if ((removeColor == "black" || removeColor == "white") && canvas.width > 0 && canvas.height > 0) {
            // Draw the layer alone, turn black or white into transparency, then composite it.
            val source = Bitmap.createBitmap(canvas.width, canvas.height, Bitmap.Config.ARGB_8888)
            try {
                val offscreen = Canvas(source)
                @Suppress("DEPRECATION")
                offscreen.setMatrix(canvas.matrix)
                block(offscreen)
                removeColorFrom(source, removeColor == "white")
                val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { applyLayerBlend(mode) }
                canvas.save()
                canvas.setMatrix(null)
                canvas.drawBitmap(source, 0f, 0f, paint)
                canvas.restore()
            } finally {
                source.recycle()
            }
            return
        }
        if (!isCustomBlendMode(mode)) {
            block(canvas)
            return
        }
        val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            applyLayerBlend(mode)
        }
        val saveCount = canvas.saveLayer(null, blendPaint)
        try {
            block(canvas)
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }

    /** Black (or white) becomes transparent; in-between shades become partly transparent. */
    private fun removeColorFrom(bitmap: Bitmap, white: Boolean) {
        val w = bitmap.width
        val row = IntArray(w)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val p = row[x]
                val a = p ushr 24
                if (a == 0) continue
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val base = if (white) minOf(r, g, b) else 0
                val strength = if (white) 255 - base else maxOf(r, g, b)
                row[x] = if (strength == 0) {
                    0
                } else {
                    ((a * strength / 255) shl 24) or
                        (((r - base) * 255 / strength) shl 16) or
                        (((g - base) * 255 / strength) shl 8) or
                        ((b - base) * 255 / strength)
                }
            }
            bitmap.setPixels(row, 0, w, 0, y, w, 1)
        }
    }

    /** Maps Photoshop-compatible blend mode IDs to native Android BlendMode (API 29+).
     *  `"clear"` uses DST_OUT inside saveLayer so only the layer's alpha silhouette punches a hole. */
    private fun Paint.applyLayerBlend(mode: String) {
        blendMode = when (mode.trim().lowercase(Locale.US)) {
            "clear", "cutout" -> BlendMode.DST_OUT
            "darken" -> BlendMode.DARKEN
            "multiply" -> BlendMode.MULTIPLY
            "color_burn" -> BlendMode.COLOR_BURN
            "lighten" -> BlendMode.LIGHTEN
            "screen" -> BlendMode.SCREEN
            "color_dodge" -> BlendMode.COLOR_DODGE
            "plus", "add", "linear_dodge" -> BlendMode.PLUS
            "overlay" -> BlendMode.OVERLAY
            "soft_light" -> BlendMode.SOFT_LIGHT
            "hard_light" -> BlendMode.HARD_LIGHT
            "difference" -> BlendMode.DIFFERENCE
            "exclusion" -> BlendMode.EXCLUSION
            "hue" -> BlendMode.HUE
            "saturation" -> BlendMode.SATURATION
            "color" -> BlendMode.COLOR
            "luminosity" -> BlendMode.LUMINOSITY
            else -> null
        }
    }

    private fun segmentCountOf(layer: ShapeLayer): Int =
        if (layer.segments <= 0) 0 else layer.segments.coerceIn(4, 60)

    private fun drawArcSegments(
        canvas: Canvas,
        arcRect: RectF,
        layer: ShapeLayer,
        count: Int,
        filled: Int,
        paint: Paint
    ) {
        val radius = (min(arcRect.width(), arcRect.height()) * 0.5f).coerceAtLeast(1f)
        val total = layer.sweepAngle.coerceIn(1f, 360f)
        val gaps = if (total >= 360f) count else count - 1
        val gapDeg = Math.toDegrees((layer.segmentGap.coerceAtLeast(0f) / radius).toDouble()).toFloat()
            .coerceAtMost(total * 0.8f / gaps)
        val slot = (total - gapDeg * gaps) / count
        // Round and square caps extend past the arc ends, so shorten each tick to keep the gap visible.
        val capDeg = if (paint.strokeCap == Paint.Cap.BUTT) {
            0f
        } else {
            Math.toDegrees((paint.strokeWidth / radius).toDouble()).toFloat()
        }
        val drawn = (slot - capDeg).coerceAtLeast(0.1f)
        val lead = (slot - drawn) * 0.5f
        for (i in 0 until filled.coerceIn(0, count)) {
            val start = layer.startAngle + i * (slot + gapDeg) + lead
            canvas.drawArc(arcRect, start, drawn, false, paint)
        }
    }

    private fun drawBarSegments(
        canvas: Canvas,
        rect: RectF,
        layer: ShapeLayer,
        count: Int,
        filled: Int,
        paint: Paint
    ) {
        val gap = layer.segmentGap.coerceIn(0f, rect.width() * 0.8f / (count - 1))
        val segW = (rect.width() - gap * (count - 1)) / count
        val maxRadius = min(segW, rect.height()) * 0.5f
        val radius = if (layer.cornerRadius > 0f) min(layer.cornerRadius, maxRadius) else maxRadius
        for (i in 0 until filled.coerceIn(0, count)) {
            val left = rect.left + i * (segW + gap)
            canvas.drawRoundRect(left, rect.top, left + segW, rect.bottom, radius, radius, paint)
        }
    }

    /** Returns null for shapes that are drawn with drawOval or drawRoundRect. */
    private fun buildShapePath(kind: String, rect: RectF, startAngle: Float, sweepAngle: Float): Path? {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val w = rect.width()
        val cx = rect.centerX()
        val cy = rect.centerY()
        return when (kind) {
            "triangle" -> Path().apply {
                moveTo(cx, t)
                lineTo(r, b)
                lineTo(l, b)
                close()
            }
            "right_triangle" -> Path().apply {
                moveTo(l, t)
                lineTo(r, b)
                lineTo(l, b)
                close()
            }
            "hexagon" -> Path().apply {
                moveTo(l + w * 0.25f, t)
                lineTo(l + w * 0.75f, t)
                lineTo(r, cy)
                lineTo(l + w * 0.75f, b)
                lineTo(l + w * 0.25f, b)
                lineTo(l, cy)
                close()
            }
            "slice" -> Path().apply {
                if (sweepAngle >= 360f) {
                    addOval(rect, Path.Direction.CW)
                } else if (sweepAngle > 0f) {
                    moveTo(cx, cy)
                    arcTo(rect, startAngle, sweepAngle, false)
                    close()
                }
            }
            else -> null
        }
    }

    private fun applyImageFx(source: Bitmap, layer: ImageLayer, sourceKey: String): Bitmap {
        val blur = layer.blurRadius.coerceIn(0f, ImageFx.MAX_BLUR)
        val dim = layer.dimAmount.coerceIn(0f, 1f)
        if (blur <= 0f && dim <= 0f && !layer.grayscale) return source

        val key = "$sourceKey|fx|$blur|$dim|${layer.grayscale}|${layer.width}x${layer.height}|${layer.scaleType}"
        layerBitmapCache.get(key)?.takeUnless { it.isRecycled }?.let { return it }

        // Blur is given in canvas units; convert it to source pixels and shrink large radii for speed.
        val sx = layer.width / source.width
        val sy = layer.height / source.height
        val drawScale = (if (layer.scaleType.equals("fit", ignoreCase = true)) min(sx, sy) else max(sx, sy))
            .coerceAtLeast(0.001f)
        val sourceRadius = blur / drawScale
        val shrink = max(max(1f, sourceRadius / 6f), max(source.width, source.height) / 720f)
        val w = (source.width / shrink).roundToInt().coerceAtLeast(1)
        val h = (source.height / shrink).roundToInt().coerceAtLeast(1)

        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        val pixels = IntArray(w * h)
        try {
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        } finally {
            if (scaled !== source && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
        val radius = if (blur > 0f) (sourceRadius / shrink).roundToInt().coerceAtLeast(1) else 0
        ImageFx.process(pixels, w, h, radius, dim, layer.grayscale)

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, w, 0, 0, w, h)
        layerBitmapCache.put(key, result)
        return result
    }

    private fun surfaceGradientForCircle(preset: WidgetSurfacePreset, isInnerDial: Boolean): GradientSpec? =
        WidgetStyleApplier.surfaceGradientForCircle(preset, isInnerDial)

    private fun tintedGradientForCircle(
        tint: Int,
        preset: WidgetSurfacePreset,
        isInnerDial: Boolean
    ): GradientSpec = WidgetStyleApplier.tintedGradientForCircle(tint, preset, isInnerDial)

    private fun drawPath(
        canvas: Canvas,
        layer: PathLayer,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float,
        accentOverride: Int?
    ) {
        if (layer.pathData.isBlank()) return
        val alphaInt = (layer.alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        if (alphaInt <= 0) return

        val cacheKey = "${layer.fillType}:${layer.pathData}"
        val path = svgPathCache.getOrPut(cacheKey) {
            val parsed = runCatching { SvgPathParser.parse(layer.pathData) }.getOrNull() ?: return
            if (layer.fillType.equals("evenOdd", ignoreCase = true)) {
                parsed.fillType = Path.FillType.EVEN_ODD
            }
            parsed
        }

        val vpW = layer.viewportWidth.coerceAtLeast(1f)
        val vpH = layer.viewportHeight.coerceAtLeast(1f)
        val sx = layer.width / vpW
        val sy = layer.height / vpH
        val avgScale = ((sx + sy) * 0.5f).coerceAtLeast(0.01f)
        val vpRect = RectF(0f, 0f, vpW, vpH)

        val rotDeg = tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
        canvas.save()
        if (rotDeg != 0f) {
            val px = layer.x + layer.width * layer.pivotX
            val py = layer.y + layer.height * layer.pivotY
            canvas.rotate(rotDeg, px, py)
        }
        applyFlip(canvas, layer)
        canvas.translate(layer.x, layer.y)
        canvas.scale(sx, sy)

        val dynFillColor = resolveDynamicColorStr(layer.fillColor, snapshot, globals, virtualW, virtualH)
        val dynStrokeColor = resolveDynamicColorStr(layer.strokeColor, snapshot, globals, virtualW, virtualH)

        val fillShader = buildGradientShader(layer.fillGradient, vpRect, accentOverride)
        if (fillShader != null || !dynFillColor.isNullOrBlank()) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                if (fillShader != null) {
                    shader = fillShader
                    alpha = alphaInt
                } else {
                    val base = parseColor(dynFillColor, Color.TRANSPARENT)
                    color = applyAlpha(maybeApplyAccent(base, accentOverride), layer.alpha)
                }
            }
            applyShadow(fillPaint, layer.shadow)
            fillPaint.applyLayerBlend("")
            canvas.drawPath(path, fillPaint)
        }

        val strokeShader = buildGradientShader(layer.strokeGradient, vpRect, accentOverride)
        if ((strokeShader != null || !dynStrokeColor.isNullOrBlank()) && layer.strokeWidth > 0f) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = parseStrokeCap(layer.strokeCap)
                strokeJoin = Paint.Join.ROUND
                strokeWidth = layer.strokeWidth / avgScale
                if (strokeShader != null) {
                    shader = strokeShader
                    alpha = alphaInt
                } else {
                    val base = parseColor(dynStrokeColor, Color.TRANSPARENT)
                    color = applyAlpha(maybeApplyAccent(base, accentOverride), layer.alpha)
                }
            }
            applyShadow(strokePaint, layer.shadow)
            strokePaint.applyDash(layer.strokeDash / avgScale, layer.strokeDashGap / avgScale)
            strokePaint.applyLayerBlend("")
            canvas.drawPath(path, strokePaint)
        }

        canvas.restore()
    }

    private fun drawText(
        canvas: Canvas,
        layer: TextLayer,
        bundleDir: File,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float,
        styleOverride: WidgetStyleOverride,
        accentOverride: Int?,
        textColorOverride: Int?,
        effectiveUse12HourClock: Boolean?
    ) {
        val rawResolved = tokenResolver.resolveTemplate(layer.text, snapshot, globals, virtualW, virtualH, effectiveUse12HourClock)
        val resolved = if (WidgetStyleApplier.resolveEffectiveUppercase(layer.uppercase, styleOverride.textCasePreset)) {
            rawResolved.uppercase(Locale.getDefault())
        } else {
            rawResolved
        }
        if (resolved.isEmpty()) return

        val dynColor = resolveDynamicColorStr(layer.color, snapshot, globals, virtualW, virtualH)
        val baseColor = parseColor(dynColor, Color.WHITE)
        val hasGradientFill = layer.fillGradient != null && layer.fillGradient.colors.size >= 2
        val hasFill = (hasGradientFill || Color.alpha(baseColor) > 0) && layer.alpha > 0.004f
        val dynStrokeColor = resolveDynamicColorStr(layer.strokeColor, snapshot, globals, virtualW, virtualH)
        val strokeBaseColor = parseOptionalColor(dynStrokeColor)
        val hasStroke = strokeBaseColor != null &&
            Color.alpha(strokeBaseColor) > 0 &&
            layer.strokeWidth > 0f &&
            layer.alpha > 0.004f
        if (!hasFill && !hasStroke) return

        val resolvedTextColors = WidgetStyleApplier.resolveTextStyle(
            baseFillColor = baseColor,
            hasFill = hasFill,
            baseStrokeColor = strokeBaseColor,
            hasStroke = hasStroke,
            layerAlpha = layer.alpha,
            styleOverride = styleOverride,
            accentOverride = accentOverride,
            textColorOverride = textColorOverride
        )
        val resolvedSize = layer.fontSize.coerceAtLeast(4f)
        val resolvedLetterSpacing = (layer.letterSpacing + styleOverride.letterSpacingDelta).coerceIn(-0.15f, 0.45f)
        val resolvedTypeface = resolveTypeface(bundleDir, layer.font, layer.fontWeight, styleOverride)
        val effectiveShadow = WidgetStyleApplier.resolveTextShadow(layer.shadow, styleOverride.textShadowPreset)

        val alignment = when (layer.align.lowercase(Locale.US)) {
            "center" -> Layout.Alignment.ALIGN_CENTER
            "right" -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
        val layoutWidth = layer.width.roundToInt().coerceAtLeast(1)
        val lineMult = layer.lineSpacingMultiplier.coerceAtLeast(0.5f)
        val maxLines = layer.maxLines.coerceAtLeast(1)

        val strokeLayout = if (hasStroke && resolvedTextColors.strokeColor != null) {
            val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = layer.strokeWidth.coerceAtLeast(0.5f)
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = resolvedTextColors.strokeColor
                textSize = resolvedSize
                letterSpacing = resolvedLetterSpacing
                typeface = resolvedTypeface
            }
            applyShadow(strokePaint, effectiveShadow)
            StaticLayout.Builder
                .obtain(resolved, 0, resolved.length, strokePaint, layoutWidth)
                .setAlignment(alignment)
                .setIncludePad(false)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setLineSpacing(0f, lineMult)
                .setMaxLines(maxLines)
                .build()
        } else {
            null
        }

        val fillLayout = if (hasFill && resolvedTextColors.fillColor != null) {
            val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
                style = Paint.Style.FILL
                val textGradShader = if (hasGradientFill) {
                    buildGradientShader(layer.fillGradient, RectF(0f, 0f, layer.width, layer.height), accentOverride)
                } else null
                if (textGradShader != null) {
                    shader = textGradShader
                    alpha = (resolvedTextColors.gradientAlpha * 255f).roundToInt().coerceIn(0, 255)
                } else {
                    color = resolvedTextColors.fillColor
                }
                textSize = resolvedSize
                letterSpacing = resolvedLetterSpacing
                typeface = resolvedTypeface
            }
            if (strokeLayout == null) {
                applyShadow(fillPaint, effectiveShadow)
            }
            StaticLayout.Builder
                .obtain(resolved, 0, resolved.length, fillPaint, layoutWidth)
                .setAlignment(alignment)
                .setIncludePad(false)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setLineSpacing(0f, lineMult)
                .setMaxLines(maxLines)
                .build()
        } else {
            null
        }

        val refLayout = fillLayout ?: strokeLayout ?: return
        val layoutHeight = refLayout.height
        val dy = computeTextOpticalDy(refLayout, resolved, layer.height, layer.verticalAlign)
        val dx = computeTextOpticalDx(refLayout, resolved, layer.width, layer.align)

        val strokePad = if (hasStroke) (layer.strokeWidth * 0.75f + 2f) else 0f
        val shadowPad = if (effectiveShadow != null && effectiveShadow.radius > 0f) {
            effectiveShadow.radius + max(abs(effectiveShadow.dx), abs(effectiveShadow.dy)) + 2f
        } else {
            0f
        }
        val clipPad = max(strokePad, shadowPad)

        val rotDeg = tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
        if (abs(layer.curveRadius) >= 4f) {
            val r = abs(layer.curveRadius).coerceIn(12f, 800f)
            val cx = layer.x + layer.width * 0.5f
            val cy = if (layer.curveRadius > 0f) layer.y + layer.height * 0.5f + r else layer.y + layer.height * 0.5f - r
            val arcRect = RectF(cx - r, cy - r, cx + r, cy + r)
            val curvePath = Path().apply {
                if (layer.curveRadius > 0f) {
                    addArc(arcRect, 180f, 180f)
                } else {
                    addArc(arcRect, 180f, -180f)
                }
            }
            val singleLine = resolved.replace('\n', ' ')
            canvas.save()
            if (rotDeg != 0f) {
                canvas.rotate(rotDeg, layer.x + layer.width * layer.pivotX, layer.y + layer.height * layer.pivotY)
            }
            applyFlip(canvas, layer)
            if (hasStroke && resolvedTextColors.strokeColor != null) {
                val sp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = layer.strokeWidth.coerceAtLeast(0.5f)
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                    color = resolvedTextColors.strokeColor
                    textSize = resolvedSize
                    letterSpacing = resolvedLetterSpacing
                    typeface = resolvedTypeface
                    textAlign = Paint.Align.CENTER
                }
                applyShadow(sp, effectiveShadow)
                canvas.drawTextOnPath(singleLine, curvePath, 0f, resolvedSize * 0.35f, sp)
            }
            if (hasFill && resolvedTextColors.fillColor != null) {
                val fp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
                    style = Paint.Style.FILL
                    val curvedGradShader = if (hasGradientFill) {
                        buildGradientShader(layer.fillGradient, RectF(layer.x, layer.y, layer.x + layer.width, layer.y + layer.height), accentOverride)
                    } else null
                    if (curvedGradShader != null) {
                        shader = curvedGradShader
                        alpha = (resolvedTextColors.gradientAlpha * 255f).roundToInt().coerceIn(0, 255)
                    } else {
                        color = resolvedTextColors.fillColor
                    }
                    textSize = resolvedSize
                    letterSpacing = resolvedLetterSpacing
                    typeface = resolvedTypeface
                    textAlign = Paint.Align.CENTER
                }
                if (!hasStroke) applyShadow(fp, effectiveShadow)
                canvas.drawTextOnPath(singleLine, curvePath, 0f, resolvedSize * 0.35f, fp)
            }
            canvas.restore()
            return
        }

        canvas.save()
        if (rotDeg != 0f) {
            val px = layer.x + layer.width * layer.pivotX
            val py = layer.y + layer.height * layer.pivotY
            canvas.rotate(rotDeg, px, py)
        }
        applyFlip(canvas, layer)
        canvas.translate(layer.x + dx, layer.y + dy)
        canvas.clipRect(
            -dx - clipPad,
            min(-clipPad, -dy - clipPad),
            layer.width - dx + clipPad,
            max(layer.height - dy, layoutHeight.toFloat()) + clipPad
        )
        strokeLayout?.draw(canvas)
        fillLayout?.draw(canvas)
        canvas.restore()
    }

    private fun computeTextOpticalDy(
        layout: StaticLayout,
        text: String,
        layerHeight: Float,
        verticalAlign: String
    ): Float = when (verticalAlign.lowercase(Locale.US)) {
        "center" -> {
            if (layout.lineCount == 1 && text.isNotEmpty() && !text.contains('\n')) {
                val bounds = Rect()
                layout.paint.getTextBounds(text, 0, text.length, bounds)
                if (bounds.height() > 0) {
                    val glyphMidY = layout.getLineBaseline(0) + (bounds.top + bounds.bottom) * 0.5f
                    layerHeight * 0.5f - glyphMidY
                } else {
                    (layerHeight - layout.height) * 0.5f
                }
            } else {
                (layerHeight - layout.height) * 0.5f
            }
        }
        "bottom" -> layerHeight - layout.height
        else -> 0f
    }

    private fun computeTextOpticalDx(
        layout: StaticLayout,
        text: String,
        layerWidth: Float,
        align: String
    ): Float {
        if (!align.equals("center", ignoreCase = true) || text.isEmpty()) return 0f
        val bounds = Rect()
        var minLeft = Float.POSITIVE_INFINITY
        var maxRight = Float.NEGATIVE_INFINITY
        for (i in 0 until layout.lineCount) {
            val start = layout.getLineStart(i)
            val end = layout.getLineEnd(i)
            val lineStr = text.substring(start, end).trimEnd('\n', '\r')
            if (lineStr.isBlank()) continue
            layout.paint.getTextBounds(lineStr, 0, lineStr.length, bounds)
            if (bounds.width() <= 0) continue
            val lineLeft = layout.getLineLeft(i)
            val inkLeft = lineLeft + bounds.left
            val inkRight = lineLeft + bounds.right
            if (inkLeft < minLeft) minLeft = inkLeft
            if (inkRight > maxRight) maxRight = inkRight
        }
        if (!minLeft.isFinite() || !maxRight.isFinite()) return 0f
        val inkCenterX = (minLeft + maxRight) * 0.5f
        return layerWidth * 0.5f - inkCenterX
    }

    private fun drawImage(
        canvas: Canvas,
        layer: ImageLayer,
        bundleDir: File,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float,
        styleOverride: WidgetStyleOverride,
        textColorOverride: Int?,
        effectiveUse12HourClock: Boolean?
    ) {
        val imageFile = resolveImageFile(layer, bundleDir, snapshot, globals, virtualW, virtualH, effectiveUse12HourClock) ?: return
        if (!imageFile.exists()) return

        val cacheKey = "${imageFile.absolutePath}|${imageFile.lastModified()}|${imageFile.length()}"
        val decodedBitmap = layerBitmapCache.get(cacheKey)?.takeUnless { it.isRecycled }
            ?: decodeSampled(imageFile)?.also { decoded ->
                layerBitmapCache.put(cacheKey, decoded)
            }
            ?: return
        val srcBitmap = applyImageFx(decodedBitmap, layer, cacheKey)
        run {
            val dstRect = RectF(layer.x, layer.y, layer.x + layer.width, layer.y + layer.height)
            val bw = srcBitmap.width.toFloat().coerceAtLeast(1f)
            val bh = srcBitmap.height.toFloat().coerceAtLeast(1f)

            val scale = if (layer.scaleType.equals("fit", ignoreCase = true)) {
                min(layer.width / bw, layer.height / bh)
            } else {
                max(layer.width / bw, layer.height / bh)
            }

            val dx = layer.x + (layer.width - bw * scale) * 0.5f
            val dy = layer.y + (layer.height - bh * scale) * 0.5f
            val matrix = Matrix().apply {
                postScale(scale, scale)
                postTranslate(dx, dy)
            }

            val isDynamicGlyph = WidgetStyleApplier.isDynamicGlyphImage(layer.src)
            val textOpacity = styleOverride.textOpacity.coerceIn(0.15f, 1f)

            val effectiveAlpha = if (isDynamicGlyph) {
                (layer.alpha * textOpacity).coerceIn(0f, 1f)
            } else {
                layer.alpha.coerceIn(0f, 1f)
            }

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (effectiveAlpha * 255f).roundToInt()
                if (isDynamicGlyph) {
                    val resolvedTint = textColorOverride
                        ?: layer.tint?.takeIf { it.isNotBlank() }?.let { parseColor(it, Color.WHITE) }
                    if (resolvedTint != null && !isPureWhiteOpaque(resolvedTint)) {
                        colorFilter = PorterDuffColorFilter(resolvedTint, PorterDuff.Mode.MULTIPLY)
                    }
                } else if (!layer.tint.isNullOrBlank()) {
                    colorFilter = PorterDuffColorFilter(
                        parseColor(layer.tint, Color.WHITE),
                        PorterDuff.Mode.SRC_IN
                    )
                }
            }

            val rotDeg = tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
            canvas.save()
            if (rotDeg != 0f) {
                val px = layer.x + layer.width * layer.pivotX
                val py = layer.y + layer.height * layer.pivotY
                canvas.rotate(rotDeg, px, py)
            }
            applyFlip(canvas, layer)
            val clipPath = Path().apply {
                addRoundRect(dstRect, layer.cornerRadius, layer.cornerRadius, Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(srcBitmap, matrix, paint)
            canvas.restore()
        }
    }

    /** Never decodes far beyond the largest size a widget can draw. */
    private fun decodeSampled(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_RENDER_DIM_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private fun isPureWhiteOpaque(colorInt: Int): Boolean {
        return Color.alpha(colorInt) >= 250 &&
            Color.red(colorInt) >= 250 &&
            Color.green(colorInt) >= 250 &&
            Color.blue(colorInt) >= 250
    }

    private fun resolveImageFile(
        layer: ImageLayer,
        bundleDir: File,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float,
        effectiveUse12HourClock: Boolean?
    ): File? {
        val rawSrc = layer.src.trim()
        if (rawSrc.equals("{{media_art}}", ignoreCase = true)) {
            val artPath = snapshot.media.albumArtPath
            if (!artPath.isNullOrBlank()) {
                val artFile = File(artPath)
                if (artFile.exists()) return artFile
            }
            return layer.fallbackSrc?.takeIf { it.isNotBlank() }?.let {
                safeResolveBundleFile(bundleDir, it)
            }
        }
        val resolvedSrc = if (rawSrc.contains("{{") || rawSrc.contains('$')) {
            tokenResolver.resolveTemplate(rawSrc, snapshot, globals, virtualW, virtualH, effectiveUse12HourClock)
        } else {
            rawSrc
        }
        val direct = safeResolveBundleFile(bundleDir, resolvedSrc)
        if (direct != null && direct.exists()) return direct
        return layer.fallbackSrc?.takeIf { it.isNotBlank() }?.let { fallback ->
            val resolvedFallback = if (fallback.contains("{{") || fallback.contains('$')) {
                tokenResolver.resolveTemplate(fallback, snapshot, globals, virtualW, virtualH, effectiveUse12HourClock)
            } else {
                fallback
            }
            safeResolveBundleFile(bundleDir, resolvedFallback)
        }
    }

    private fun buildGradientShader(
        spec: GradientSpec?,
        rect: RectF,
        accentOverride: Int?
    ): Shader? {
        if (spec == null || spec.colors.size < 2) return null
        val colorInts = spec.colors.map { hex ->
            val parsed = parseColor(hex, Color.TRANSPARENT)
            maybeApplyAccent(parsed, accentOverride)
        }.toIntArray()
        val positions = spec.stops?.takeIf { it.size == colorInts.size }?.toFloatArray()

        return if (spec.type.equals("sweep", ignoreCase = true)) {
            SweepGradient(rect.centerX(), rect.centerY(), colorInts, positions).apply {
                setLocalMatrix(Matrix().apply { setRotate(spec.angle, rect.centerX(), rect.centerY()) })
            }
        } else if (spec.type.equals("radial", ignoreCase = true)) {
            val radius = (max(rect.width(), rect.height()) * 0.5f).coerceAtLeast(1f)
            RadialGradient(
                rect.centerX(),
                rect.centerY(),
                radius,
                colorInts,
                positions,
                Shader.TileMode.CLAMP
            )
        } else {
            val rad = Math.toRadians(spec.angle.toDouble())
            val dx = cos(rad).toFloat() * rect.width() * 0.5f
            val dy = sin(rad).toFloat() * rect.height() * 0.5f
            val cx = rect.centerX()
            val cy = rect.centerY()
            LinearGradient(
                cx - dx,
                cy - dy,
                cx + dx,
                cy + dy,
                colorInts,
                positions,
                Shader.TileMode.CLAMP
            )
        }
    }

    private fun isAccentColor(colorInt: Int): Boolean = WidgetStyleApplier.isAccentColor(colorInt)

    private fun maybeApplyAccent(colorInt: Int, accentOverride: Int?): Int =
        WidgetStyleApplier.maybeApplyAccent(colorInt, accentOverride, minAlpha = 0)

    private fun replaceColorPreserveAlpha(original: Int, replacement: Int, minAlpha: Int): Int =
        WidgetStyleApplier.replaceColorPreserveAlpha(original, replacement, minAlpha)

    private fun parseStrokeCap(cap: String): Paint.Cap = when (cap.lowercase(Locale.US)) {
        "butt" -> Paint.Cap.BUTT
        "square" -> Paint.Cap.SQUARE
        else -> Paint.Cap.ROUND
    }

    private fun applyAlpha(colorInt: Int, factor: Float): Int =
        WidgetStyleApplier.applyAlpha(colorInt, factor)

    private fun normalizeWeightBucket(weight: String): String =
        WidgetStyleApplier.normalizeWeightBucket(weight)

    internal fun resolveLayerTypeface(
        bundleDir: File,
        fontRelPath: String?,
        weight: String,
        styleOverride: WidgetStyleOverride = WidgetStyleOverride()
    ): Typeface = resolveTypeface(bundleDir, fontRelPath, weight, styleOverride)

    private fun resolveTypeface(
        bundleDir: File,
        fontRelPath: String?,
        weight: String,
        styleOverride: WidgetStyleOverride
    ): Typeface {
        val bucket = normalizeWeightBucket(weight)
        val isBold = WidgetStyleApplier.isBoldWeight(weight)
        when (styleOverride.fontPreset) {
            WidgetFontPreset.CUSTOM -> {
                val customPath = styleOverride.customFontPath
                if (!customPath.isNullOrBlank()) {
                    val file = File(customPath)
                    if (file.exists()) {
                        val base = typefaceCache.getOrPut("${file.absolutePath}|${file.lastModified()}|${file.length()}") {
                            runCatching { Typeface.createFromFile(file) }.getOrDefault(Typeface.SANS_SERIF)
                        }
                        return if (isBold) Typeface.create(base, Typeface.BOLD) else base
                    }
                }
            }

            WidgetFontPreset.SANS -> {
                return when (bucket) {
                    "black" -> Typeface.create("sans-serif-black", Typeface.NORMAL)
                    "bold", "mono-bold" -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    "semibold", "medium" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    "thin" -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
                    "light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
                    else -> Typeface.SANS_SERIF
                }
            }

            WidgetFontPreset.LIGHT -> {
                return if (isBold) {
                    Typeface.create("sans-serif-light", Typeface.NORMAL)
                } else {
                    Typeface.create("sans-serif-thin", Typeface.NORMAL)
                }
            }

            WidgetFontPreset.MONO -> {
                return if (isBold) {
                    Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                } else {
                    Typeface.MONOSPACE
                }
            }

            WidgetFontPreset.DEFAULT -> Unit
        }

        if (!fontRelPath.isNullOrBlank()) {
            val file = safeResolveBundleFile(bundleDir, fontRelPath)
            if (file != null && file.exists()) {
                val base = typefaceCache.getOrPut("${file.absolutePath}|${file.lastModified()}|${file.length()}") {
                    runCatching { Typeface.createFromFile(file) }.getOrDefault(Typeface.DEFAULT)
                }
                return if (isBold) Typeface.create(base, Typeface.BOLD) else base
            }
        }
        return when (bucket) {
            "black" -> Typeface.create("sans-serif-black", Typeface.NORMAL)
            "bold" -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            "semibold", "medium" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            "thin" -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
            "mono-bold" -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            "mono" -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
    }

    private fun safeResolveBundleFile(bundleDir: File, relativePath: String): File? {
        var normalized = relativePath.trim().replace('\\', '/')
        while (normalized.startsWith("/") || normalized.startsWith("./")) {
            normalized = normalized.removePrefix("/").removePrefix("./")
        }
        if (normalized.isEmpty()) return null
        return runCatching {
            val root = bundleDir.canonicalFile
            val target = File(root, normalized).canonicalFile
            if (target.path.startsWith(root.path + File.separator)) target else null
        }.getOrNull()
    }

    private fun applyShadow(paint: Paint, shadow: ShadowSpec?) {
        if (shadow != null && shadow.radius > 0f) {
            paint.setShadowLayer(
                shadow.radius,
                shadow.dx,
                shadow.dy,
                parseColor(shadow.color, Color.BLACK)
            )
        }
    }

    private fun resolveAnimOffset(
        layer: WidgetLayer,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal>,
        virtualW: Float,
        virtualH: Float
    ): Pair<Float, Float>? {
        val rawX = layer.animX
        val rawY = layer.animY
        if (rawX.isNullOrBlank() && rawY.isNullOrBlank()) return null
        val dx = if (!rawX.isNullOrBlank()) {
            tokenResolver.resolveTemplate(rawX, snapshot, globals, virtualW, virtualH)
                .trim().toFloatOrNull() ?: 0f
        } else 0f
        val dy = if (!rawY.isNullOrBlank()) {
            tokenResolver.resolveTemplate(rawY, snapshot, globals, virtualW, virtualH)
                .trim().toFloatOrNull() ?: 0f
        } else 0f
        if (abs(dx) < 0.01f && abs(dy) < 0.01f) return null
        return dx to dy
    }

    private fun parseOptionalColor(hex: String?): Int? = parseColorOrNull(hex)

    private fun parseColor(hex: String?, fallback: Int): Int = parseColorOrNull(hex) ?: fallback

    companion object {
        const val MAX_RENDER_DIM_PX = 2560
        const val MIN_SCALE = 0.50f
        const val MAX_FRAMED_SCALE = 1.35f
        const val MAX_FREEFORM_SCALE = 2.50f

        /** Crossfades [from] → [to] at [progress] (0..1) with an optional centered press-scale [pulseScale]. */
        fun renderCompositeFrame(
            from: Bitmap,
            to: Bitmap,
            progress: Float,
            pulseScale: Float = 1f
        ): Bitmap {
            val w = to.width.coerceAtLeast(1)
            val h = to.height.coerceAtLeast(1)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val t = progress.coerceIn(0f, 1f)
            val scale = pulseScale.coerceIn(0.85f, 1.0f)
            val needsScale = abs(scale - 1f) > 0.0005f
            if (needsScale) {
                canvas.save()
                canvas.scale(scale, scale, w * 0.5f, h * 0.5f)
            }
            val srcFromRect = Rect(0, 0, from.width, from.height)
            val dstRect = Rect(0, 0, w, h)
            // Keep `from` fully opaque underneath so SRC_OVER never dips alpha mid-transition (zero dimming)
            if (t < 0.999f) {
                val fromPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(from, srcFromRect, dstRect, fromPaint)
            }
            if (t > 0.001f) {
                val toPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (t * 255f).roundToInt().coerceIn(0, 255)
                }
                canvas.drawBitmap(to, Rect(0, 0, to.width, to.height), dstRect, toPaint)
            }
            if (needsScale) {
                canvas.restore()
            }
            return out
        }

        /**
         * Composites a cropped ROI frame at full native resolution.
         * Applies button-scoped [pulseScale] only when an opaque [backdropBitmap] is supplied so
         * shrinking a button never exposes transparent corners or the unscaled base widget beneath.
         */
        fun renderRoiCompositeFrame(
            fromCrop: Bitmap,
            toCrop: Bitmap,
            progress: Float,
            pulseScale: Float = 1f,
            backdropBitmap: Bitmap? = null
        ): Bitmap {
            val scale = pulseScale.coerceIn(0.85f, 1.0f)
            val needsScale = abs(scale - 1f) > 0.0005f && backdropBitmap != null
            if (!needsScale) {
                return renderCompositeFrame(fromCrop, toCrop, progress, 1f)
            }
            val w = toCrop.width.coerceAtLeast(1)
            val h = toCrop.height.coerceAtLeast(1)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val t = progress.coerceIn(0f, 1f)
            val dstRect = Rect(0, 0, w, h)

            val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(backdropBitmap!!, Rect(0, 0, backdropBitmap.width, backdropBitmap.height), dstRect, backdropPaint)

            canvas.save()
            canvas.scale(scale, scale, w * 0.5f, h * 0.5f)
            // Keep `fromCrop` fully opaque underneath so SRC_OVER never dips alpha mid-transition (zero dimming)
            if (t < 0.999f) {
                val fromPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(fromCrop, Rect(0, 0, fromCrop.width, fromCrop.height), dstRect, fromPaint)
            }
            if (t > 0.001f) {
                val toPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (t * 255f).roundToInt().coerceIn(0, 255)
                }
                canvas.drawBitmap(toCrop, Rect(0, 0, toCrop.width, toCrop.height), dstRect, toPaint)
            }
            canvas.restore()
            return out
        }

        fun parseColorOrNull(raw: String?): Int? = WidgetStyleApplier.parseColorOrNull(raw)

        fun isFreeformScalable(
            preset: WidgetPreset,
            styleOverride: WidgetStyleOverride
        ): Boolean = WidgetStyleApplier.isFreeformScalable(preset, styleOverride)

        fun maxScaleFor(
            preset: WidgetPreset,
            styleOverride: WidgetStyleOverride
        ): Float = if (isFreeformScalable(preset, styleOverride)) MAX_FREEFORM_SCALE else MAX_FRAMED_SCALE

        fun computeAutoFitMaxScale(
            preset: WidgetPreset,
            targetAspect: Float,
            styleOverride: WidgetStyleOverride
        ): Float {
            if (!isFreeformScalable(preset, styleOverride)) {
                return MAX_FRAMED_SCALE
            }
            val virtualW = preset.canvas.width.coerceAtLeast(1f)
            val virtualH = preset.canvas.height.coerceAtLeast(1f)
            val safeAspect = targetAspect.coerceIn(0.4f, 5f)
            val outW = 1000f
            val outH = outW / safeAspect
            val uniformScale = min(outW / virtualW, outH / virtualH).coerceAtLeast(0.001f)

            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY

            for (layer in preset.layers) {
                if (layer is ShapeLayer &&
                    layer.maskMode.equals("none", ignoreCase = true) &&
                    WidgetStyleApplier.isOuterFrameBorder(layer, virtualW, virtualH)
                ) {
                    continue
                }
                if (layer.width <= 0.5f && layer.height <= 0.5f) continue
                minX = min(minX, layer.x)
                minY = min(minY, layer.y)
                maxX = max(maxX, layer.x + layer.width)
                maxY = max(maxY, layer.y + layer.height)
            }

            if (!minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) {
                return 1.50f
            }

            val halfSpanX = max(virtualW * 0.5f - minX, maxX - virtualW * 0.5f).coerceAtLeast(1f)
            val halfSpanY = max(virtualH * 0.5f - minY, maxY - virtualH * 0.5f).coerceAtLeast(1f)

            val fitX = (outW * 0.5f * 0.98f) / (halfSpanX * uniformScale)
            val fitY = (outH * 0.5f * 0.98f) / (halfSpanY * uniformScale)
            return min(fitX, fitY).coerceIn(1.0f, MAX_FREEFORM_SCALE)
        }
    }
}
