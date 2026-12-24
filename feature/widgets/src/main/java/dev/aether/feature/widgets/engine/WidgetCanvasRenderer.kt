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
import dev.aether.feature.widgets.model.WidgetTextCasePreset
import dev.aether.feature.widgets.model.WidgetTextShadowPreset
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
    private data class PendingMask(val path: Path, val invert: Boolean)
    private var pendingClipNext: PendingMask? = null

    private fun getSnapshot(toggleStates: Map<String, Boolean>, allowCache: Boolean): SystemSnapshot {
        val now = SystemClock.elapsedRealtime()
        val prev = cachedSnapshot
        if (allowCache && prev != null && (now - cachedSnapshotAtMs) < 1200L && cachedToggleStates == toggleStates) {
            return prev
        }
        return tokenResolver.captureSnapshot(toggleStates).also {
            cachedSnapshot = it
            cachedSnapshotAtMs = now
            cachedToggleStates = toggleStates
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
        useCachedSnapshot: Boolean = false
    ): Bitmap {
        val virtualW = preset.canvas.width.coerceAtLeast(1f)
        val virtualH = preset.canvas.height.coerceAtLeast(1f)

        val clampedW = targetWidthPx.coerceIn(64, MAX_RENDER_DIM_PX)
        val clampedH = targetHeightPx.coerceIn(64, MAX_RENDER_DIM_PX)

        val uniformScale = min(clampedW / virtualW, clampedH / virtualH)
        val outW = if (fillTargetBounds) clampedW else (virtualW * uniformScale).roundToInt().coerceAtLeast(1)
        val outH = if (fillTargetBounds) clampedH else (virtualH * uniformScale).roundToInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val snapshot = getSnapshot(toggleStates, allowCache = useCachedSnapshot)

        val accentOverride = parseOptionalColor(styleOverride.accentHex)
        val surfaceTintOverride = parseOptionalColor(styleOverride.surfaceTintHex)
        val textColorOverride = parseOptionalColor(styleOverride.textColorHex)
        val bgOpacity = styleOverride.backgroundOpacity.coerceIn(0f, 1f)
        val maxRadius = min(virtualW, virtualH) * 0.5f
        val effectiveCornerRadius = (styleOverride.cornerRadius ?: preset.canvas.cornerRadius)
            .coerceIn(0f, maxRadius)

        val rawCanvasBg = parseColor(preset.canvas.backgroundColor, Color.TRANSPARENT)
        val isTransparentCanvas = Color.alpha(rawCanvasBg) == 0 && preset.canvas.backgroundGradient == null
        val freeformScalable = isFreeformScalable(preset, styleOverride)
        val maxScale = if (freeformScalable) MAX_FREEFORM_SCALE else MAX_FRAMED_SCALE
        val contentScale = styleOverride.contentScale.coerceIn(MIN_SCALE, maxScale)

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

        canvas.save()
        canvas.translate(drawLeft, drawTop)
        canvas.scale(boxScale, boxScale)

        val rootRect = RectF(0f, 0f, virtualW, virtualH)
        if (!freeformScalable) {
            val rootClip = Path().apply {
                addRoundRect(rootRect, effectiveCornerRadius, effectiveCornerRadius, Path.Direction.CW)
            }
            canvas.clipPath(rootClip)
        }

        val hasCustomBorder = styleOverride.hasCustomBorder()
        if (!isTransparentCanvas) {
            drawCanvasSurface(
                canvas = canvas,
                rect = rootRect,
                cornerRadius = effectiveCornerRadius,
                presetBgColor = rawCanvasBg,
                presetBgGradient = preset.canvas.backgroundGradient,
                surfacePreset = styleOverride.surfacePreset,
                surfaceTint = surfaceTintOverride,
                bgOpacity = bgOpacity,
                suppressDefaultRim = hasCustomBorder
            )
        }

        val innerZoom = if (!freeformScalable && contentScale > 1.001f) contentScale else 1f
        val globals = preset.globals
        var clipAllSaves = 0

        for (layer in preset.layers) {
            if (!tokenResolver.resolveVisibility(layer.visibleWhen, snapshot, globals, virtualW, virtualH)) {
                continue
            }

            val maskSpec: PendingMask? = when {
                layer is ShapeLayer && !layer.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedShapeMaskPath(layer, snapshot, globals, virtualW, virtualH, effectiveCornerRadius)
                    p?.let { PendingMask(it, invert = layer.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                layer is TextLayer && !layer.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedTextMaskPath(layer, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride)
                    p?.let { PendingMask(it, invert = layer.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                else -> null
            }
            val maskModeStr = when (layer) {
                is ShapeLayer -> layer.maskMode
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
            if (isOuterFrame && hasCustomBorder) {
                if (nextMask != null) canvas.restore()
                continue
            }
            val isCircularBackdrop = isTransparentCanvas && layer is ShapeLayer &&
                isFullCircleBackdrop(layer, virtualW, virtualH)

            val shouldZoomLayer = innerZoom > 1.001f && !isOuterFrame && !isCircularBackdrop
            if (shouldZoomLayer) {
                canvas.save()
                canvas.scale(innerZoom, innerZoom, virtualW * 0.5f, virtualH * 0.5f)
            }

            when (layer) {
                is ShapeLayer -> drawShape(
                    canvas = canvas,
                    layer = layer,
                    bundleDir = bundleDir,
                    snapshot = snapshot,
                    globals = globals,
                    virtualW = virtualW,
                    virtualH = virtualH,
                    effectiveCornerRadius = effectiveCornerRadius,
                    isTransparentCanvas = isTransparentCanvas,
                    styleOverride = styleOverride,
                    accentOverride = accentOverride,
                    surfaceTint = surfaceTintOverride
                )
                is PathLayer -> drawPath(canvas, layer, snapshot, globals, virtualW, virtualH, accentOverride)
                is TextLayer -> drawText(
                    canvas = canvas,
                    layer = layer,
                    bundleDir = bundleDir,
                    snapshot = snapshot,
                    globals = globals,
                    virtualW = virtualW,
                    virtualH = virtualH,
                    styleOverride = styleOverride,
                    accentOverride = accentOverride,
                    textColorOverride = textColorOverride
                )
                is ImageLayer -> drawImage(canvas, layer, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride, textColorOverride)
                is GroupLayer -> drawGroup(
                    canvas = canvas,
                    layer = layer,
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
                    textColorOverride = textColorOverride
                )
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

        if (hasCustomBorder) {
            drawCustomCardBorder(
                canvas = canvas,
                rect = rootRect,
                cornerRadius = effectiveCornerRadius,
                styleOverride = styleOverride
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
        textColorOverride: Int?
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

        val layoutChildren = computeAutoStackChildren(layer)
        for (rawChild in layoutChildren) {
            if (!tokenResolver.resolveVisibility(rawChild.visibleWhen, snapshot, globals, virtualW, virtualH)) {
                continue
            }

            val child: WidgetLayer = if (sharedTintInt != null || sharedStrokeHex != null || sharedStrokeW != null) {
                val tintHex = layer.tintColor?.takeIf { it.isNotBlank() }
                when (rawChild) {
                    is ShapeLayer -> rawChild.copy(
                        fillColor = if (tintHex != null && rawChild.fillColor != null) tintHex else rawChild.fillColor,
                        strokeColor = sharedStrokeHex ?: rawChild.strokeColor,
                        strokeWidth = sharedStrokeW ?: rawChild.strokeWidth
                    )
                    is PathLayer -> rawChild.copy(
                        fillColor = if (tintHex != null && rawChild.fillColor != null) tintHex else rawChild.fillColor,
                        strokeColor = sharedStrokeHex ?: rawChild.strokeColor,
                        strokeWidth = sharedStrokeW ?: rawChild.strokeWidth
                    )
                    is TextLayer -> rawChild.copy(
                        color = if (tintHex != null && Color.alpha(parseColor(rawChild.color, Color.WHITE)) > 0) tintHex else rawChild.color,
                        strokeColor = sharedStrokeHex ?: rawChild.strokeColor,
                        strokeWidth = sharedStrokeW ?: rawChild.strokeWidth
                    )
                    is ImageLayer -> rawChild.copy(tint = tintHex ?: rawChild.tint)
                    is GroupLayer -> rawChild
                }
            } else rawChild

            val childMaskSpec: PendingMask? = when {
                child is ShapeLayer && !child.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedShapeMaskPath(child, snapshot, globals, virtualW, virtualH, effectiveCornerRadius)
                    p?.let { PendingMask(it, invert = child.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                child is TextLayer && !child.maskMode.equals("none", ignoreCase = true) -> {
                    val p = buildTransformedTextMaskPath(child, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride)
                    p?.let { PendingMask(it, invert = child.maskMode.startsWith("invert", ignoreCase = true)) }
                }
                else -> null
            }
            val childMaskModeStr = when (child) {
                is ShapeLayer -> child.maskMode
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

            when (child) {
                is ShapeLayer -> drawShape(
                    canvas = canvas,
                    layer = child,
                    bundleDir = bundleDir,
                    snapshot = snapshot,
                    globals = globals,
                    virtualW = virtualW,
                    virtualH = virtualH,
                    effectiveCornerRadius = effectiveCornerRadius,
                    isTransparentCanvas = isTransparentCanvas,
                    styleOverride = styleOverride,
                    accentOverride = accentOverride,
                    surfaceTint = surfaceTint
                )
                is PathLayer -> drawPath(canvas, child, snapshot, globals, virtualW, virtualH, accentOverride)
                is TextLayer -> drawText(
                    canvas = canvas,
                    layer = child,
                    bundleDir = bundleDir,
                    snapshot = snapshot,
                    globals = globals,
                    virtualW = virtualW,
                    virtualH = virtualH,
                    styleOverride = styleOverride,
                    accentOverride = accentOverride,
                    textColorOverride = sharedTintInt ?: textColorOverride
                )
                is ImageLayer -> drawImage(canvas, child, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride, sharedTintInt ?: textColorOverride)
                is GroupLayer -> drawGroup(
                    canvas = canvas,
                    layer = child,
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
                    textColorOverride = sharedTintInt ?: textColorOverride
                )
            }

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
        if (bgOpacity <= 0.005f) return

        val alphaInt = (bgOpacity * 255f).roundToInt().coerceIn(0, 255)
        if (surfaceTint != null) {
            val tintSpec = buildTintedSurfaceGradient(surfaceTint, surfacePreset)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = buildGradientShader(tintSpec, rect, null)
                alpha = alphaInt
            }
            canvas.drawRect(rect, bgPaint)
            val rimColor = when (surfacePreset) {
                WidgetSurfacePreset.GLASS -> Color.parseColor("#44FFFFFF")
                WidgetSurfacePreset.FROSTED -> Color.parseColor("#2EFFFFFF")
                else -> Color.parseColor("#24FFFFFF")
            }
            if (!suppressDefaultRim) drawSurfaceRim(canvas, rect, cornerRadius, rimColor, bgOpacity)
            return
        }

        when (surfacePreset) {
            WidgetSurfacePreset.DEFAULT -> {
                val bgGradient = buildGradientShader(presetBgGradient, rect, null)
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
                        color = applyAlpha(presetBgColor, bgOpacity)
                    }
                    canvas.drawRect(rect, bgPaint)
                }
            }

            WidgetSurfacePreset.AMOLED -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = applyAlpha(Color.BLACK, bgOpacity)
                }
                canvas.drawRect(rect, bgPaint)
                if (!suppressDefaultRim) drawSurfaceRim(canvas, rect, cornerRadius, Color.parseColor("#24FFFFFF"), bgOpacity)
            }

            WidgetSurfacePreset.FROSTED -> {
                val frostedSpec = GradientSpec(
                    type = "linear",
                    angle = 135f,
                    colors = listOf("#EB28282D", "#E617171B", "#E8101013")
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = buildGradientShader(frostedSpec, rect, null)
                    alpha = alphaInt
                }
                canvas.drawRect(rect, bgPaint)
                if (!suppressDefaultRim) drawSurfaceRim(canvas, rect, cornerRadius, Color.parseColor("#2EFFFFFF"), bgOpacity)
            }

            WidgetSurfacePreset.GLASS -> {
                val glassSpec = GradientSpec(
                    type = "linear",
                    angle = 135f,
                    colors = listOf("#66202026", "#38141418", "#52101014")
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = buildGradientShader(glassSpec, rect, null)
                    alpha = alphaInt
                }
                canvas.drawRect(rect, bgPaint)
                if (!suppressDefaultRim) drawSurfaceRim(canvas, rect, cornerRadius, Color.parseColor("#42FFFFFF"), bgOpacity)
            }
        }
    }

    private fun buildTintedSurfaceGradient(baseTint: Int, surfacePreset: WidgetSurfacePreset): GradientSpec {
        val lighter = shiftBrightness(baseTint, 1.38f)
        val darker = shiftBrightness(baseTint, 0.58f)
        return when (surfacePreset) {
            WidgetSurfacePreset.GLASS -> GradientSpec(
                type = "linear",
                angle = 135f,
                colors = listOf(
                    toArgbHex(lighter, 0x6E),
                    toArgbHex(baseTint, 0x42),
                    toArgbHex(darker, 0x5A)
                )
            )
            WidgetSurfacePreset.FROSTED -> GradientSpec(
                type = "linear",
                angle = 135f,
                colors = listOf(
                    toArgbHex(lighter, 0xEE),
                    toArgbHex(baseTint, 0xEA),
                    toArgbHex(darker, 0xEC)
                )
            )
            WidgetSurfacePreset.AMOLED -> GradientSpec(
                type = "linear",
                angle = 135f,
                colors = listOf(
                    toArgbHex(shiftBrightness(baseTint, 0.72f), 0xFF),
                    toArgbHex(shiftBrightness(baseTint, 0.35f), 0xFF)
                )
            )
            WidgetSurfacePreset.DEFAULT -> GradientSpec(
                type = "linear",
                angle = 135f,
                colors = listOf(
                    toArgbHex(lighter, 0xF5),
                    toArgbHex(baseTint, 0xF2),
                    toArgbHex(darker, 0xF6)
                )
            )
        }
    }

    private fun drawSurfaceRim(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        rimColor: Int,
        bgOpacity: Float
    ) {
        if (bgOpacity <= 0.05f) return
        val rimRect = RectF(rect.left + 0.75f, rect.top + 0.75f, rect.right - 0.75f, rect.bottom - 0.75f)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.25f
            color = applyAlpha(rimColor, bgOpacity)
        }
        canvas.drawRoundRect(rimRect, cornerRadius, cornerRadius, rimPaint)
    }

    private fun drawCustomCardBorder(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        styleOverride: WidgetStyleOverride
    ) {
        val strokeW = (styleOverride.borderWidthDp ?: 1.25f).coerceIn(0f, 4f)
        val opacity = styleOverride.borderOpacity.coerceIn(0f, 1f)
        if (strokeW <= 0.05f || opacity <= 0.01f) return

        val baseColor = parseOptionalColor(styleOverride.borderColorHex) ?: Color.parseColor("#55F4F3EF")
        val inset = strokeW * 0.5f
        val rimRect = RectF(
            rect.left + inset,
            rect.top + inset,
            rect.right - inset,
            rect.bottom - inset
        )
        val innerRadius = (cornerRadius - inset).coerceAtLeast(0f)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = applyAlpha(baseColor, opacity)
        }
        canvas.drawRoundRect(rimRect, innerRadius, innerRadius, rimPaint)
    }

    private fun isOuterFrameBorder(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean {
        val kind = layer.shape.lowercase(Locale.US)
        if (kind != "rect") return false
        val coversCanvas = layer.x <= 4f && layer.y <= 4f &&
            layer.width >= virtualW - 8f && layer.height >= virtualH - 8f
        if (!coversCanvas) return false
        val fillTransparent = layer.fillGradient == null &&
            (layer.fillColor.isNullOrBlank() || Color.alpha(parseColor(layer.fillColor, 0)) == 0)
        return fillTransparent && !layer.strokeColor.isNullOrBlank()
    }

    private fun isFullCircleBackdrop(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean {
        if (!layer.shape.equals("circle", ignoreCase = true)) return false
        return layer.width >= virtualW * 0.85f && layer.height >= virtualH * 0.85f
    }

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

    private fun computeAutoStackChildren(group: GroupLayer): List<WidgetLayer> {
        val mode = group.layoutMode.lowercase(Locale.US)
        if (mode != "row" && mode != "column") return group.children
        val gap = group.spacing.coerceAtLeast(0f)
        val crossSize = if (mode == "row") {
            group.children.maxOfOrNull { it.height } ?: group.height
        } else {
            group.children.maxOfOrNull { it.width } ?: group.width
        }
        var cursor = 0f
        return group.children.map { child ->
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
        styleOverride: WidgetStyleOverride
    ): Path? {
        val rawResolved = tokenResolver.resolveTemplate(layer.text, snapshot, globals, virtualW, virtualH, styleOverride.use12HourClock)
        val resolved = when (styleOverride.textCasePreset) {
            WidgetTextCasePreset.DEFAULT -> if (layer.uppercase) rawResolved.uppercase(Locale.getDefault()) else rawResolved
            WidgetTextCasePreset.UPPER -> rawResolved.uppercase(Locale.getDefault())
            WidgetTextCasePreset.NORMAL -> rawResolved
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
        val dy = when (layer.verticalAlign.lowercase(Locale.US)) {
            "center" -> ((layer.height - layout.height) * 0.5f).coerceAtLeast(0f)
            "bottom" -> (layer.height - layout.height).coerceAtLeast(0f)
            else -> 0f
        }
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
        matrix.postTranslate(layer.x, layer.y + dy)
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
        styleOverride: WidgetStyleOverride,
        accentOverride: Int?,
        surfaceTint: Int?
    ) {
        val rect = RectF(layer.x, layer.y, layer.x + layer.width, layer.y + layer.height)
        val bgOpacity = styleOverride.backgroundOpacity.coerceIn(0f, 1f)

        val isOuterFrame = isOuterFrameBorder(layer, virtualW, virtualH)
        if (isOuterFrame && bgOpacity <= 0.04f) return

        val isCircleBackdrop = isTransparentCanvas && isFullCircleBackdrop(layer, virtualW, virtualH)
        val effectiveAlpha = when {
            isCircleBackdrop -> layer.alpha * bgOpacity
            isOuterFrame -> layer.alpha * bgOpacity
            else -> layer.alpha
        }.coerceIn(0f, 1f)

        val alphaInt = (effectiveAlpha * 255f).roundToInt()
        if (alphaInt <= 0) return

        val rotDeg = tokenResolver.resolveAngle(layer.rotation, snapshot, globals, virtualW, virtualH)
        canvas.save()
        if (rotDeg != 0f) {
            val px = layer.x + layer.width * layer.pivotX
            val py = layer.y + layer.height * layer.pivotY
            canvas.rotate(rotDeg, px, py)
        }
        applyFlip(canvas, layer)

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
                    trackPaint.applyLayerBlend(layer.blendMode)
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
                        val tinted = if (accentOverride != null && (!layer.progressToken.isNullOrBlank() || isAccentColor(baseColor))) {
                            replaceColorPreserveAlpha(baseColor, accentOverride, minAlpha = 215)
                        } else {
                            baseColor
                        }
                        color = applyAlpha(tinted, effectiveAlpha)
                    }
                }
                applyShadow(arcPaint, layer.shadow)
                arcPaint.applyDash(layer.strokeDash, layer.strokeDashGap)
                arcPaint.applyLayerBlend(layer.blendMode)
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
                    trackPaint.applyLayerBlend(layer.blendMode)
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
                            val tinted = if (accentOverride != null && (!layer.progressToken.isNullOrBlank() || isAccentColor(baseColor))) {
                                replaceColorPreserveAlpha(baseColor, accentOverride, minAlpha = 225)
                            } else {
                                baseColor
                            }
                            color = applyAlpha(tinted, effectiveAlpha)
                        }
                    }
                    applyShadow(fillPaint, layer.shadow)
                    fillPaint.applyLayerBlend(layer.blendMode)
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
                strokePaint.applyLayerBlend(layer.blendMode)
                canvas.drawLine(rect.left, rect.top, rect.right, rect.bottom, strokePaint)
            }

            else -> {
                val radius = when {
                    isOuterFrame -> effectiveCornerRadius
                    kind == "pill" -> min(layer.width, layer.height) * 0.5f
                    else -> layer.cornerRadius
                }

                val isInnerDial = layer.width < virtualW * 0.94f
                val resolvedGradientSpec = when {
                    isCircleBackdrop && surfaceTint != null -> {
                        tintedGradientForCircle(surfaceTint, styleOverride.surfacePreset, isInnerDial)
                    }
                    isCircleBackdrop && styleOverride.surfacePreset != WidgetSurfacePreset.DEFAULT -> {
                        surfaceGradientForCircle(styleOverride.surfacePreset, isInnerDial)
                    }
                    else -> layer.fillGradient
                }
                val resolvedSolidColor = if (isCircleBackdrop && surfaceTint == null && styleOverride.surfacePreset == WidgetSurfacePreset.AMOLED) {
                    if (isInnerDial) "#FF000000" else "#FF0E0E10"
                } else {
                    dynFillColor
                }

                val shapePath = buildShapePath(kind, rect, layer.startAngle, layer.sweepAngle)
                if (kind == "slice") {
                    // Pie track + progress: the track is the full slice, the fill follows the token.
                    if (shapePath != null && !dynTrackColor.isNullOrBlank()) {
                        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.FILL
                            color = applyAlpha(parseColor(dynTrackColor, Color.DKGRAY), effectiveAlpha)
                        }
                        trackPaint.applyLayerBlend(layer.blendMode)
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
                    val imgFile = resolveImageFile(pseudoImg, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride)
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
                                applyLayerBlend(layer.blendMode)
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
                    fillPaint.applyLayerBlend(layer.blendMode)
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
                    strokePaint.applyLayerBlend(layer.blendMode)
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

    /** CLEAR punches a transparent hole through everything already drawn, canvas fill included. */
    private fun Paint.applyLayerBlend(mode: String) {
        blendMode = when (mode.lowercase(Locale.US)) {
            "clear" -> BlendMode.CLEAR
            "multiply" -> BlendMode.MULTIPLY
            "lighten" -> BlendMode.LIGHTEN
            else -> null
        }
        if (blendMode == BlendMode.CLEAR) clearShadowLayer()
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
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        val radius = if (blur > 0f) (sourceRadius / shrink).roundToInt().coerceAtLeast(1) else 0
        ImageFx.process(pixels, w, h, radius, dim, layer.grayscale)

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, w, 0, 0, w, h)
        layerBitmapCache.put(key, result)
        return result
    }

    private fun surfaceGradientForCircle(preset: WidgetSurfacePreset, isInnerDial: Boolean): GradientSpec? {
        return when (preset) {
            WidgetSurfacePreset.DEFAULT -> null
            WidgetSurfacePreset.AMOLED -> null
            WidgetSurfacePreset.FROSTED -> if (isInnerDial) {
                GradientSpec("radial", 135f, listOf("#EE2A2A30", "#E819191E", "#E6111115"), listOf(0f, 0.72f, 1f))
            } else {
                GradientSpec("linear", 135f, listOf("#F044444C", "#EA222227", "#E8111115"))
            }
            WidgetSurfacePreset.GLASS -> if (isInnerDial) {
                GradientSpec("radial", 135f, listOf("#48202026", "#32141418", "#420D0D11"), listOf(0f, 0.72f, 1f))
            } else {
                GradientSpec("linear", 135f, listOf("#58383842", "#2C18181E", "#42101014"))
            }
        }
    }

    private fun tintedGradientForCircle(
        tint: Int,
        preset: WidgetSurfacePreset,
        isInnerDial: Boolean
    ): GradientSpec {
        val alphaTop = if (preset == WidgetSurfacePreset.GLASS) 0x5A else 0xF2
        val alphaMid = if (preset == WidgetSurfacePreset.GLASS) 0x38 else 0xEC
        val alphaBot = if (preset == WidgetSurfacePreset.GLASS) 0x4E else 0xF6
        return if (isInnerDial) {
            GradientSpec(
                type = "radial",
                angle = 135f,
                colors = listOf(
                    toArgbHex(shiftBrightness(tint, 1.15f), alphaTop),
                    toArgbHex(shiftBrightness(tint, 0.75f), alphaMid),
                    toArgbHex(shiftBrightness(tint, 0.45f), alphaBot)
                ),
                stops = listOf(0f, 0.72f, 1f)
            )
        } else {
            GradientSpec(
                type = "linear",
                angle = 135f,
                colors = listOf(
                    toArgbHex(shiftBrightness(tint, 1.55f), alphaTop),
                    toArgbHex(tint, alphaMid),
                    toArgbHex(shiftBrightness(tint, 0.55f), alphaBot)
                )
            )
        }
    }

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
            fillPaint.applyLayerBlend(layer.blendMode)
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
            strokePaint.applyLayerBlend(layer.blendMode)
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
        textColorOverride: Int?
    ) {
        val rawResolved = tokenResolver.resolveTemplate(layer.text, snapshot, globals, virtualW, virtualH, styleOverride.use12HourClock)
        val resolved = when (styleOverride.textCasePreset) {
            WidgetTextCasePreset.DEFAULT -> if (layer.uppercase) rawResolved.uppercase(Locale.getDefault()) else rawResolved
            WidgetTextCasePreset.UPPER -> rawResolved.uppercase(Locale.getDefault())
            WidgetTextCasePreset.NORMAL -> rawResolved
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

        val textOpacity = styleOverride.textOpacity.coerceIn(0.15f, 1f)
        val secondaryDim = styleOverride.secondaryTextDim.coerceIn(0.30f, 1f)
        val resolvedSize = layer.fontSize.coerceAtLeast(4f)
        val resolvedLetterSpacing = (layer.letterSpacing + styleOverride.letterSpacingDelta).coerceIn(-0.15f, 0.45f)
        val resolvedTypeface = resolveTypeface(bundleDir, layer.font, layer.fontWeight, styleOverride)

        val effectiveShadow = when (styleOverride.textShadowPreset) {
            WidgetTextShadowPreset.DEFAULT -> layer.shadow
            WidgetTextShadowPreset.OFF -> null
            WidgetTextShadowPreset.SOFT -> ShadowSpec(radius = 10f, dx = 0f, dy = 2f, color = "#88000000")
            WidgetTextShadowPreset.CRISP -> ShadowSpec(radius = 3.5f, dx = 0f, dy = 1.5f, color = "#CC000000")
        }

        val alignment = when (layer.align.lowercase(Locale.US)) {
            "center" -> Layout.Alignment.ALIGN_CENTER
            "right" -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
        val layoutWidth = layer.width.roundToInt().coerceAtLeast(1)
        val lineMult = layer.lineSpacingMultiplier.coerceAtLeast(0.5f)
        val maxLines = layer.maxLines.coerceAtLeast(1)

        val strokeLayout = if (hasStroke && strokeBaseColor != null) {
            val isAccentStroke = isAccentColor(strokeBaseColor)
            val finalStrokeColor = when {
                isAccentStroke -> {
                    val accentCol = maybeApplyAccent(strokeBaseColor, accentOverride)
                    applyAlpha(accentCol, layer.alpha * textOpacity)
                }
                textColorOverride != null && !hasFill -> {
                    val replaced = Color.argb(
                        Color.alpha(strokeBaseColor),
                        Color.red(textColorOverride),
                        Color.green(textColorOverride),
                        Color.blue(textColorOverride)
                    )
                    applyAlpha(replaced, layer.alpha * textOpacity)
                }
                else -> applyAlpha(strokeBaseColor, layer.alpha * textOpacity)
            }
            val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = layer.strokeWidth.coerceAtLeast(0.5f)
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = finalStrokeColor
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

        val fillLayout = if (hasFill) {
            val lum = colorLuminance(baseColor)
            val isAccentText = isAccentColor(baseColor)
            val isDarkButtonGlyph = lum < 0.16f && !isAccentText
            val isSecondaryText = !isAccentText && !isDarkButtonGlyph && (lum < 0.72f || layer.alpha < 0.85f)

            val finalColor = when {
                isDarkButtonGlyph -> applyAlpha(baseColor, layer.alpha)
                isAccentText -> {
                    val accentCol = maybeApplyAccent(baseColor, accentOverride)
                    applyAlpha(accentCol, layer.alpha * textOpacity)
                }
                textColorOverride != null -> {
                    val baseAlphaFactor = if (isSecondaryText) {
                        (lum / 0.95f).coerceIn(0.45f, 0.76f) * secondaryDim
                    } else {
                        1f
                    }
                    val replaced = Color.argb(
                        Color.alpha(baseColor),
                        Color.red(textColorOverride),
                        Color.green(textColorOverride),
                        Color.blue(textColorOverride)
                    )
                    applyAlpha(replaced, layer.alpha * baseAlphaFactor * textOpacity)
                }
                else -> {
                    val contrastColor = applyTextContrast(baseColor, styleOverride.textContrast)
                    val factor = if (isSecondaryText) layer.alpha * secondaryDim * textOpacity else layer.alpha * textOpacity
                    applyAlpha(contrastColor, factor)
                }
            }

            val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                style = Paint.Style.FILL
                val textGradShader = if (hasGradientFill) {
                    buildGradientShader(layer.fillGradient, RectF(0f, 0f, layer.width, layer.height), accentOverride)
                } else null
                if (textGradShader != null) {
                    shader = textGradShader
                    alpha = (layer.alpha * textOpacity * 255f).roundToInt().coerceIn(0, 255)
                } else {
                    color = finalColor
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

        val layoutHeight = (fillLayout ?: strokeLayout ?: return).height
        val dy = when (layer.verticalAlign.lowercase(Locale.US)) {
            "center" -> ((layer.height - layoutHeight) * 0.5f).coerceAtLeast(0f)
            "bottom" -> (layer.height - layoutHeight).coerceAtLeast(0f)
            else -> 0f
        }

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
            if (hasStroke && strokeBaseColor != null) {
                val sp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = layer.strokeWidth.coerceAtLeast(0.5f)
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                    color = applyAlpha(strokeBaseColor, layer.alpha * textOpacity)
                    textSize = resolvedSize
                    letterSpacing = resolvedLetterSpacing
                    typeface = resolvedTypeface
                    textAlign = Paint.Align.CENTER
                }
                applyShadow(sp, effectiveShadow)
                canvas.drawTextOnPath(singleLine, curvePath, 0f, resolvedSize * 0.35f, sp)
            }
            if (hasFill) {
                val fp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                    style = Paint.Style.FILL
                    val curvedGradShader = if (hasGradientFill) {
                        buildGradientShader(layer.fillGradient, RectF(layer.x, layer.y, layer.x + layer.width, layer.y + layer.height), accentOverride)
                    } else null
                    if (curvedGradShader != null) {
                        shader = curvedGradShader
                        alpha = (layer.alpha * textOpacity * 255f).roundToInt().coerceIn(0, 255)
                    } else {
                        color = applyAlpha(textColorOverride ?: baseColor, layer.alpha * textOpacity)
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
        canvas.translate(layer.x, layer.y + dy)
        canvas.clipRect(
            -clipPad,
            -dy - clipPad,
            layer.width + clipPad,
            layer.height.coerceAtLeast(layoutHeight.toFloat()) + clipPad
        )
        strokeLayout?.draw(canvas)
        fillLayout?.draw(canvas)
        canvas.restore()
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
        textColorOverride: Int?
    ) {
        val imageFile = resolveImageFile(layer, bundleDir, snapshot, globals, virtualW, virtualH, styleOverride) ?: return
        if (!imageFile.exists()) return

        val cacheKey = "${imageFile.absolutePath}|${imageFile.lastModified()}"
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

            val isMediaArt = layer.src.trim().equals("{{media_art}}", ignoreCase = true)
            val isDynamicGlyph = !isMediaArt && (
                layer.src.contains("{{") ||
                    layer.src.contains("colon", ignoreCase = true)
                )

            val effectiveAlpha = if (isDynamicGlyph) {
                (layer.alpha * styleOverride.textOpacity).coerceIn(0f, 1f)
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
        styleOverride: WidgetStyleOverride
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
            tokenResolver.resolveTemplate(rawSrc, snapshot, globals, virtualW, virtualH, styleOverride.use12HourClock)
        } else {
            rawSrc
        }
        val direct = safeResolveBundleFile(bundleDir, resolvedSrc)
        if (direct != null && direct.exists()) return direct
        return layer.fallbackSrc?.takeIf { it.isNotBlank() }?.let { fallback ->
            val resolvedFallback = if (fallback.contains("{{") || fallback.contains('$')) {
                tokenResolver.resolveTemplate(fallback, snapshot, globals, virtualW, virtualH, styleOverride.use12HourClock)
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

    private fun colorLuminance(colorInt: Int): Float {
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)
        return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }

    private fun shiftBrightness(colorInt: Int, factor: Float): Int {
        val r = (Color.red(colorInt) * factor).roundToInt().coerceIn(0, 255)
        val g = (Color.green(colorInt) * factor).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(colorInt) * factor).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun toArgbHex(colorInt: Int, alphaByte: Int): String {
        return String.format(
            Locale.US,
            "#%02X%02X%02X%02X",
            alphaByte.coerceIn(0, 255),
            Color.red(colorInt),
            Color.green(colorInt),
            Color.blue(colorInt)
        )
    }

    private fun isAccentColor(colorInt: Int): Boolean {
        if (Color.alpha(colorInt) < 40) return false
        val hsv = FloatArray(3)
        Color.colorToHSV(colorInt, hsv)
        return hsv[1] >= 0.35f && hsv[2] >= 0.30f
    }

    private fun maybeApplyAccent(colorInt: Int, accentOverride: Int?): Int {
        if (accentOverride == null || !isAccentColor(colorInt)) return colorInt
        return replaceColorPreserveAlpha(colorInt, accentOverride, minAlpha = 0)
    }

    private fun replaceColorPreserveAlpha(original: Int, replacement: Int, minAlpha: Int): Int {
        val alpha = max(Color.alpha(original), minAlpha).coerceIn(0, 255)
        return Color.argb(alpha, Color.red(replacement), Color.green(replacement), Color.blue(replacement))
    }

    private fun applyTextContrast(colorInt: Int, contrast: Float): Int {
        val clamped = contrast.coerceIn(0.60f, 1.35f)
        if (clamped in 0.99f..1.01f) return colorInt
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)
        val a = Color.alpha(colorInt)
        val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        if (lum < 0.25f) return colorInt

        return if (clamped > 1f) {
            val t = ((clamped - 1f) / 0.35f).coerceIn(0f, 1f) * 0.65f
            Color.argb(
                a,
                (r + (255 - r) * t).roundToInt().coerceIn(0, 255),
                (g + (255 - g) * t).roundToInt().coerceIn(0, 255),
                (b + (255 - b) * t).roundToInt().coerceIn(0, 255)
            )
        } else {
            val nextAlpha = (a * clamped).roundToInt().coerceIn(0, 255)
            Color.argb(nextAlpha, r, g, b)
        }
    }

    private fun parseStrokeCap(cap: String): Paint.Cap = when (cap.lowercase(Locale.US)) {
        "butt" -> Paint.Cap.BUTT
        "square" -> Paint.Cap.SQUARE
        else -> Paint.Cap.ROUND
    }

    private fun applyAlpha(colorInt: Int, factor: Float): Int {
        val clamped = factor.coerceIn(0f, 1f)
        if (clamped >= 0.999f) return colorInt
        val origAlpha = Color.alpha(colorInt)
        val nextAlpha = (origAlpha * clamped).roundToInt().coerceIn(0, 255)
        return Color.argb(nextAlpha, Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))
    }

    private fun normalizeWeightBucket(weight: String): String {
        val w = weight.trim().lowercase(Locale.US).replace("-", "").replace("_", "").replace(" ", "")
        return when (w) {
            "mono", "monospace" -> "mono"
            "thin", "hairline", "extralight", "ultralight", "100", "200" -> "thin"
            "light", "300" -> "light"
            "medium", "500" -> "medium"
            "semibold", "demibold", "600" -> "semibold"
            "bold", "700" -> "bold"
            "extrabold", "ultrabold", "black", "heavy", "800", "900" -> "black"
            else -> "normal"
        }
    }

    private fun resolveTypeface(
        bundleDir: File,
        fontRelPath: String?,
        weight: String,
        styleOverride: WidgetStyleOverride
    ): Typeface {
        val bucket = normalizeWeightBucket(weight)
        val isBold = bucket == "bold" || bucket == "semibold" || bucket == "black"
        when (styleOverride.fontPreset) {
            WidgetFontPreset.CUSTOM -> {
                val customPath = styleOverride.customFontPath
                if (!customPath.isNullOrBlank()) {
                    val file = File(customPath)
                    if (file.exists()) {
                        val base = typefaceCache.getOrPut("${file.absolutePath}|${file.lastModified()}") {
                            runCatching { Typeface.createFromFile(file) }.getOrDefault(Typeface.SANS_SERIF)
                        }
                        return if (isBold) Typeface.create(base, Typeface.BOLD) else base
                    }
                }
            }

            WidgetFontPreset.SANS -> {
                return when (bucket) {
                    "black" -> Typeface.create("sans-serif-black", Typeface.NORMAL)
                    "bold" -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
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
                return typefaceCache.getOrPut("${file.absolutePath}|${file.lastModified()}") {
                    runCatching { Typeface.createFromFile(file) }.getOrDefault(Typeface.DEFAULT)
                }
            }
        }
        return when (bucket) {
            "black" -> Typeface.create("sans-serif-black", Typeface.NORMAL)
            "bold" -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            "semibold", "medium" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            "thin" -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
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

    private fun parseOptionalColor(hex: String?): Int? = parseColorOrNull(hex)

    private fun parseColor(hex: String?, fallback: Int): Int = parseColorOrNull(hex) ?: fallback

    companion object {
        const val MAX_RENDER_DIM_PX = 1800
        const val MIN_SCALE = 0.50f
        const val MAX_FRAMED_SCALE = 1.35f
        const val MAX_FREEFORM_SCALE = 2.50f

        fun parseColorOrNull(raw: String?): Int? {
            val input = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (input.equals("transparent", ignoreCase = true) || input.equals("none", ignoreCase = true)) {
                return Color.TRANSPARENT
            }
            if (input.startsWith("rgba(", ignoreCase = true) || input.startsWith("rgb(", ignoreCase = true)) {
                val inner = input.substringAfter('(').substringBeforeLast(')')
                val parts = inner.split(',').map { it.trim() }
                if (parts.size >= 3) {
                    val r = parts[0].toFloatOrNull()?.roundToInt()?.coerceIn(0, 255) ?: return null
                    val g = parts[1].toFloatOrNull()?.roundToInt()?.coerceIn(0, 255) ?: return null
                    val b = parts[2].toFloatOrNull()?.roundToInt()?.coerceIn(0, 255) ?: return null
                    val a = if (parts.size >= 4) {
                        val rawA = parts[3].toFloatOrNull() ?: 1f
                        if (rawA <= 1f) (rawA * 255f).roundToInt().coerceIn(0, 255)
                        else rawA.roundToInt().coerceIn(0, 255)
                    } else {
                        255
                    }
                    return Color.argb(a, r, g, b)
                }
            }
            if (input.startsWith("#")) {
                val hex = input.substring(1)
                when (hex.length) {
                    3 -> {
                        val expanded = "#FF${hex[0]}${hex[0]}${hex[1]}${hex[1]}${hex[2]}${hex[2]}"
                        return runCatching { Color.parseColor(expanded) }.getOrNull()
                    }
                    4 -> {
                        val expanded = "#${hex[0]}${hex[0]}${hex[1]}${hex[1]}${hex[2]}${hex[2]}${hex[3]}${hex[3]}"
                        return runCatching { Color.parseColor(expanded) }.getOrNull()
                    }
                }
            }
            return runCatching { Color.parseColor(input) }.getOrNull()
        }

        fun isFreeformScalable(
            preset: WidgetPreset,
            styleOverride: WidgetStyleOverride
        ): Boolean {
            val bgOpacity = styleOverride.backgroundOpacity.coerceIn(0f, 1f)
            if (bgOpacity <= 0.01f) return true

            val rawBg = parseColorOrNull(preset.canvas.backgroundColor) ?: Color.TRANSPARENT
            val isTransparentCanvas = Color.alpha(rawBg) == 0 && preset.canvas.backgroundGradient == null
            if (!isTransparentCanvas) return false

            val virtualW = preset.canvas.width.coerceAtLeast(1f)
            val virtualH = preset.canvas.height.coerceAtLeast(1f)
            val hasCircularBackdrop = preset.layers.any { layer ->
                layer is ShapeLayer &&
                    layer.shape.equals("circle", ignoreCase = true) &&
                    layer.width >= virtualW * 0.85f &&
                    layer.height >= virtualH * 0.85f
            }
            return !hasCircularBackdrop
        }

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
                if (layer is ShapeLayer) {
                    val isOuterBorder = layer.shape.equals("rect", ignoreCase = true) &&
                        layer.x <= 4f && layer.y <= 4f &&
                        layer.width >= virtualW - 8f && layer.height >= virtualH - 8f &&
                        layer.fillGradient == null &&
                        (layer.fillColor.isNullOrBlank() ||
                            runCatching { Color.alpha(Color.parseColor(layer.fillColor)) == 0 }.getOrDefault(false))
                    if (isOuterBorder) continue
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
