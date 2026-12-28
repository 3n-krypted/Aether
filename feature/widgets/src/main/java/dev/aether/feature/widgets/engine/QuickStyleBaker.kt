package dev.aether.feature.widgets.engine

import android.graphics.Color
import dev.aether.feature.widgets.model.WidgetFontPreset
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.model.WidgetTapOverride
import dev.aether.feature.widgets.model.WidgetTextCasePreset
import dev.aether.feature.widgets.model.WidgetTextShadowPreset
import dev.aether.feature.widgets.schema.GradientSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.TouchAction
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.ui.LayerTransformEngine
import dev.aether.feature.widgets.ui.TransformTarget
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

data class DetectedOuterBorder(
    val layerIndex: Int,
    val strokeWidth: Float,
    val colorHex: String,
    val opacity: Float
)

data class QuickStyleBakeResult(
    val preset: WidgetPreset,
    val remainingOverride: WidgetStyleOverride,
    val bakedCustomFont: Boolean,
    val keptInQuickStyle: List<String>,
    val stagedFontRelPath: String? = null,
    val stagedFontFinalRelPath: String? = null,
    val layerIndexMap: Map<Int, Int> = emptyMap()
)

/**
 * Flattens bakeable visual fields from [WidgetStyleOverride] directly into [WidgetPreset]
 * canvas and layers so Build / JSON reflect them 1:1 without destroying layout, scale, or tap rules.
 */
object QuickStyleBaker {

    const val URI_LAUNCH_CLOCK = "aether://clock"
    const val URI_LAUNCH_CALENDAR = "aether://calendar"
    const val URI_LAUNCH_AETHER = "aether://aether"

    fun tapOverrideToTouchAction(
        tapOverride: WidgetTapOverride,
        customTapPackage: String? = null
    ): TouchAction? = when (tapOverride) {
        WidgetTapOverride.PRESET -> null
        WidgetTapOverride.CLOCK -> OpenUriAction(URI_LAUNCH_CLOCK)
        WidgetTapOverride.CALENDAR -> OpenUriAction(URI_LAUNCH_CALENDAR)
        WidgetTapOverride.MUSIC -> OpenMediaAppAction
        WidgetTapOverride.REFRESH -> RefreshAction
        WidgetTapOverride.OPEN_AETHER -> OpenUriAction(URI_LAUNCH_AETHER)
        WidgetTapOverride.CUSTOM_APP -> customTapPackage?.trim()?.takeIf { it.isNotEmpty() }?.let { LaunchAppAction(it) }
        WidgetTapOverride.CUSTOM_URI -> null
    }

    fun touchActionToTapOverride(action: TouchAction?): WidgetTapOverride = when (action) {
        null -> WidgetTapOverride.PRESET
        is OpenMediaAppAction -> WidgetTapOverride.MUSIC
        is RefreshAction -> WidgetTapOverride.REFRESH
        is LaunchAppAction -> WidgetTapOverride.CUSTOM_APP
        is OpenUriAction -> {
            val route = AetherUriCatalog.parseAetherRoute(action.uri)
            if (route != null && route.path.isEmpty() && action.fallbackUri.isNullOrBlank()) {
                when (route.host) {
                    "clock" -> WidgetTapOverride.CLOCK
                    "calendar" -> WidgetTapOverride.CALENDAR
                    "aether" -> WidgetTapOverride.OPEN_AETHER
                    "media", "music" -> WidgetTapOverride.MUSIC
                    else -> WidgetTapOverride.CUSTOM_URI
                }
            } else {
                WidgetTapOverride.CUSTOM_URI
            }
        }
        else -> WidgetTapOverride.PRESET
    }

    /**
     * One-shot auto-migration from a legacy [WidgetStyleOverride] into a unified [WidgetPreset]
     * draft. Leaves disk untouched until the user taps Save; caller tracks any staged font path
     * for commit on Save or cleanup on Discard.
     */
    fun migrateLegacyOverrideToPreset(
        preset: WidgetPreset,
        override: WidgetStyleOverride,
        bundleDir: File,
        targetAspect: Float = (preset.canvas.width.coerceAtLeast(1f) / preset.canvas.height.coerceAtLeast(1f)),
        stageCustomFont: Boolean = true
    ): QuickStyleBakeResult {
        if (override.isDefault()) {
            return QuickStyleBakeResult(
                preset = preset,
                remainingOverride = WidgetStyleOverride(),
                bakedCustomFont = false,
                keptInQuickStyle = emptyList(),
                layerIndexMap = preset.layers.indices.associateWith { it }
            )
        }

        val vw = preset.canvas.width.coerceAtLeast(1f)
        val vh = preset.canvas.height.coerceAtLeast(1f)
        val safeAspect = targetAspect.coerceIn(0.45f, 4.2f)
        val targetW = 1000
        val targetH = (1000f / safeAspect).roundToInt().coerceIn(200, 1000)

        // Compute layout delta BEFORE baking visuals so freeformScalable matches WidgetCanvasRenderer.
        val baseRt = WidgetRenderTransform.compute(
            preset = preset,
            targetWidthPx = targetW,
            targetHeightPx = targetH,
            styleOverride = WidgetStyleOverride(),
            fillTargetBounds = true
        )
        val ovRt = WidgetRenderTransform.compute(
            preset = preset,
            targetWidthPx = targetW,
            targetHeightPx = targetH,
            styleOverride = override,
            fillTargetBounds = true
        )
        val (baseCx, baseCy) = baseRt.virtualToOutput(vw * 0.5f, vh * 0.5f)
        val (ovCx, ovCy) = ovRt.virtualToOutput(vw * 0.5f, vh * 0.5f)
        val safeUniform = baseRt.uniformScale.coerceAtLeast(0.0001f)
        val dxVirt = (ovCx - baseCx) / safeUniform
        val dyVirt = (ovCy - baseCy) / safeUniform
        val scaleFactor = ovRt.contentScale

        // 1) Bake visual overrides (only when bakeable visuals exist to avoid touching dynamic canvas expressions).
        val bakeResult = if (override.hasBakeableVisualOverride()) {
            bake(
                preset = preset,
                styleOverride = override,
                bundleDir = bundleDir,
                stageCustomFont = stageCustomFont
            )
        } else {
            QuickStyleBakeResult(
                preset = preset,
                remainingOverride = WidgetStyleOverride(),
                bakedCustomFont = false,
                keptInQuickStyle = emptyList(),
                layerIndexMap = preset.layers.indices.associateWith { it }
            )
        }

        var nextPreset = bakeResult.preset

        // 2) Fold Quick-Style-only secondaryTextDim into secondary text layer alpha when textColorHex didn't already apply it.
        if (override.secondaryTextDim < 0.995f && override.textColorHex.isNullOrBlank()) {
            val dim = override.secondaryTextDim.coerceIn(0.30f, 1f)
            nextPreset = foldSecondaryTextDim(nextPreset, dim)
        }

        // 3) Apply layout transform (scale + anchor/offset shift) to content layers only (keeping backdrop/border pinned).
        val needsScale = abs(scaleFactor - 1f) > 0.002f
        val needsShift = override.hasCustomPosition() && (abs(dxVirt) > 0.1f || abs(dyVirt) > 0.1f)
        if (needsScale || needsShift) {
            val cx = vw * 0.5f
            val cy = vh * 0.5f
            var transformed = nextPreset
            if (needsScale) {
                val base = LayerTransformEngine.captureBaseline(transformed, TransformTarget.AllContent)
                if (base != null) {
                    transformed = LayerTransformEngine.scaleFromBaseline(
                        baseline = base,
                        factor = scaleFactor,
                        anchorX = cx,
                        anchorY = cy,
                        minFactor = 0.2f,
                        maxFactor = 4.0f
                    )
                }
            }
            if (needsShift) {
                val shiftBase = LayerTransformEngine.captureBaseline(transformed, TransformTarget.AllContent)
                if (shiftBase != null) {
                    transformed = LayerTransformEngine.translateFromBaseline(
                        baseline = shiftBase,
                        dx = dxVirt,
                        dy = dyVirt
                    )
                }
            }
            val effScale = if (needsScale) scaleFactor else 1f
            val effDx = if (needsShift) dxVirt else 0f
            val effDy = if (needsShift) dyVirt else 0f
            val syncedZones = transformed.touchZones.map { zone ->
                val nextX = LayerTransformEngine.roundHalf(cx + (zone.x - cx) * effScale + effDx)
                val nextY = LayerTransformEngine.roundHalf(cy + (zone.y - cy) * effScale + effDy)
                val nextW = LayerTransformEngine.roundHalf((zone.width * effScale).coerceAtLeast(1f))
                val nextH = LayerTransformEngine.roundHalf((zone.height * effScale).coerceAtLeast(1f))
                zone.copy(x = nextX, y = nextY, width = nextW, height = nextH)
            }
            nextPreset = transformed.copy(touchZones = syncedZones)
        }

        // 4) Transfer clock format & whole-widget tap override into Schema v2 preset fields.
        val migratedClock = WidgetStyleApplier.formatClockFormat(override.use12HourClock) ?: nextPreset.clockFormat
        val migratedTap = tapOverrideToTouchAction(override.tapOverride, override.customTapPackage) ?: nextPreset.defaultTapAction
        nextPreset = nextPreset.copy(
            clockFormat = migratedClock,
            defaultTapAction = migratedTap
        )

        val remaining = if (override.fontPreset == WidgetFontPreset.CUSTOM && !bakeResult.bakedCustomFont) {
            WidgetStyleOverride(
                fontPreset = override.fontPreset,
                customFontPath = override.customFontPath,
                customFontName = override.customFontName
            )
        } else {
            WidgetStyleOverride()
        }

        return bakeResult.copy(
            preset = nextPreset,
            remainingOverride = remaining,
            keptInQuickStyle = if (remaining.fontPreset == WidgetFontPreset.CUSTOM) listOf("Custom Font") else emptyList()
        )
    }

    private fun foldSecondaryTextDim(preset: WidgetPreset, dim: Float): WidgetPreset {
        fun visit(layer: WidgetLayer): WidgetLayer = when (layer) {
            is GroupLayer -> layer.copy(children = layer.children.map(::visit))
            is TextLayer -> {
                val baseFill = WidgetStyleApplier.parseColorOrNull(layer.color) ?: Color.WHITE
                val hasFill = Color.alpha(baseFill) > 0 && layer.alpha > 0.004f
                val isAccent = hasFill && WidgetStyleApplier.isAccentColor(baseFill)
                val lum = WidgetStyleApplier.colorLuminance(baseFill)
                val isDarkBtn = hasFill && lum < 0.16f && !isAccent
                val isSecondary = hasFill && !isAccent && !isDarkBtn && (lum < 0.72f || layer.alpha < 0.85f)
                if (isSecondary) layer.copy(alpha = (layer.alpha * dim).coerceIn(0f, 1f)) else layer
            }
            else -> layer
        }
        return preset.copy(layers = preset.layers.map(::visit))
    }

    private fun rgbMatches(a: Int, b: Int, tolerance: Int = 2): Boolean =
        abs(Color.red(a) - Color.red(b)) <= tolerance &&
            abs(Color.green(a) - Color.green(b)) <= tolerance &&
            abs(Color.blue(a) - Color.blue(b)) <= tolerance

    private fun gradientRgbMatches(actual: GradientSpec, expected: GradientSpec, tolerance: Int = 2): Boolean {
        if (!actual.type.equals(expected.type, ignoreCase = true)) return false
        if (abs(actual.angle - expected.angle) > 1f) return false
        if (actual.colors.size != expected.colors.size) return false
        return actual.colors.indices.all { i ->
            val a = WidgetStyleApplier.parseColorOrNull(actual.colors[i]) ?: return false
            val b = WidgetStyleApplier.parseColorOrNull(expected.colors[i]) ?: return false
            rgbMatches(a, b, tolerance)
        }
    }

    private fun matchSurfaceGradient(
        grad: GradientSpec,
        isCircleBackdrop: Boolean
    ): Triple<WidgetSurfacePreset, Int?, GradientSpec>? {
        val candidates = listOf(WidgetSurfacePreset.FROSTED, WidgetSurfacePreset.GLASS)
        for (opt in candidates) {
            val expected = if (isCircleBackdrop) {
                WidgetStyleApplier.surfaceGradientForCircle(opt, isInnerDial = false)
            } else {
                WidgetStyleApplier.resolveEffectiveCanvasSurface(
                    presetBgColor = Color.parseColor("#FF141416"),
                    presetBgGradient = null,
                    surfacePreset = opt,
                    surfaceTint = null,
                    bgOpacity = 1f
                )?.backgroundGradient
            } ?: continue
            if (gradientRgbMatches(grad, expected)) {
                return Triple(opt, null, expected)
            }
        }
        // Check tinted surface presets (3-stop mid stop is base tint RGB; 2-stop AMOLED is 0.72x/0.35x tint RGB).
        if (grad.colors.size == 2 && !isCircleBackdrop && grad.type.equals("linear", ignoreCase = true) && abs(grad.angle - 135f) <= 1f) {
            val c0 = WidgetStyleApplier.parseColorOrNull(grad.colors[0])
            val c1 = WidgetStyleApplier.parseColorOrNull(grad.colors[1])
            if (c0 != null && c1 != null) {
                val estTint = Color.rgb(
                    (Color.red(c0) / 0.72f).roundToInt().coerceIn(0, 255),
                    (Color.green(c0) / 0.72f).roundToInt().coerceIn(0, 255),
                    (Color.blue(c0) / 0.72f).roundToInt().coerceIn(0, 255)
                )
                val expected = WidgetStyleApplier.buildTintedSurfaceGradient(estTint, WidgetSurfacePreset.AMOLED)
                if (gradientRgbMatches(grad, expected, tolerance = 4)) {
                    return Triple(WidgetSurfacePreset.AMOLED, estTint, expected)
                }
            }
        }
        val midRaw = grad.colors.getOrNull(1)
        val midParsed = WidgetStyleApplier.parseColorOrNull(midRaw)
        if (midParsed != null && grad.colors.size == 3) {
            val opaqueMid = Color.rgb(Color.red(midParsed), Color.green(midParsed), Color.blue(midParsed))
            val probe = if (isCircleBackdrop) {
                WidgetStyleApplier.tintedGradientForCircle(opaqueMid, WidgetSurfacePreset.FROSTED, isInnerDial = false)
            } else {
                WidgetStyleApplier.buildTintedSurfaceGradient(opaqueMid, WidgetSurfacePreset.FROSTED)
            }
            if (gradientRgbMatches(grad, probe, tolerance = 3)) {
                val firstAlpha = grad.colors.firstOrNull()?.let { WidgetStyleApplier.parseColorOrNull(it) }?.let { Color.alpha(it) } ?: 0
                val secondAlpha = grad.colors.getOrNull(1)?.let { WidgetStyleApplier.parseColorOrNull(it) }?.let { Color.alpha(it) } ?: 0
                val ratio = if (firstAlpha > 0) secondAlpha.toFloat() / firstAlpha.toFloat() else 1f
                val chosen = when {
                    ratio < 0.78f -> WidgetSurfacePreset.GLASS
                    !isCircleBackdrop && firstAlpha > 0xEE -> WidgetSurfacePreset.DEFAULT
                    else -> WidgetSurfacePreset.FROSTED
                }
                val chosenExpected = if (isCircleBackdrop) {
                    WidgetStyleApplier.tintedGradientForCircle(opaqueMid, chosen, isInnerDial = false)
                } else {
                    WidgetStyleApplier.buildTintedSurfaceGradient(opaqueMid, chosen)
                }
                return Triple(chosen, opaqueMid, chosenExpected)
            }
        }
        return null
    }

    private fun normalizeGradientOpacity(
        actual: GradientSpec,
        targetOpacity: Float,
        isCircleBackdrop: Boolean
    ): GradientSpec {
        val clamped = targetOpacity.coerceIn(0f, 1f)
        val matched = matchSurfaceGradient(actual, isCircleBackdrop)
        if (matched != null) {
            return scaleGradientAlpha(matched.third, clamped)
        }
        val parsed = actual.colors.map { WidgetStyleApplier.parseColorOrNull(it) }
        val maxAlpha = parsed.filterNotNull().maxOfOrNull { Color.alpha(it) } ?: 0
        val mapped = actual.colors.mapIndexed { idx, raw ->
            val col = parsed[idx] ?: return@mapIndexed raw
            val outA = if (maxAlpha > 0) {
                (Color.alpha(col) * clamped * 255f / maxAlpha).roundToInt().coerceIn(0, 255)
            } else {
                (clamped * 255f).roundToInt().coerceIn(0, 255)
            }
            WidgetStyleApplier.formatHexArgb(
                Color.argb(outA, Color.red(col), Color.green(col), Color.blue(col))
            )
        }
        return actual.copy(colors = mapped)
    }

    private fun computeGradientOpacity(actual: GradientSpec, isCircleBackdrop: Boolean): Float {
        val matched = matchSurfaceGradient(actual, isCircleBackdrop)
        if (matched != null) {
            val baseFirstAlpha = WidgetStyleApplier.parseColorOrNull(matched.third.colors.firstOrNull())
                ?.let { Color.alpha(it) } ?: 255
            val actualFirstAlpha = WidgetStyleApplier.parseColorOrNull(actual.colors.firstOrNull())
                ?.let { Color.alpha(it) } ?: baseFirstAlpha
            return if (baseFirstAlpha > 0) (actualFirstAlpha.toFloat() / baseFirstAlpha.toFloat()).coerceIn(0f, 1f) else 1f
        }
        val parsed = actual.colors.mapNotNull { WidgetStyleApplier.parseColorOrNull(it) }
        val maxAlpha = parsed.maxOfOrNull { Color.alpha(it) } ?: return 1f
        return (maxAlpha / 255f).coerceIn(0f, 1f)
    }

    fun detectBackgroundOpacity(preset: WidgetPreset): Float {
        val isTrans = WidgetStyleApplier.isTransparentCanvas(preset)
        val backdropIdx = LayerTransformEngine.outerBackdropIndices(preset).firstOrNull()
        if (!isTrans) {
            val grad = preset.canvas.backgroundGradient
            if (grad != null) {
                return computeGradientOpacity(grad, isCircleBackdrop = false)
            }
            val parsed = WidgetStyleApplier.parseColorOrNull(preset.canvas.backgroundColor) ?: return 1f
            return (Color.alpha(parsed) / 255f).coerceIn(0f, 1f)
        }
        if (backdropIdx == null) return 0f
        val shape = preset.layers.getOrNull(backdropIdx) as? ShapeLayer ?: return 0f
        val isCircle = shape.shape.equals("circle", ignoreCase = true)
        val grad = shape.fillGradient
        val fillFactor = if (grad != null) {
            computeGradientOpacity(grad, isCircleBackdrop = isCircle)
        } else {
            WidgetStyleApplier.parseColorOrNull(shape.fillColor)?.let { Color.alpha(it) / 255f } ?: 1f
        }
        return (shape.alpha * fillFactor).coerceIn(0f, 1f)
    }

    fun detectSurfacePreset(preset: WidgetPreset): WidgetSurfacePreset {
        val backdropIdx = LayerTransformEngine.outerBackdropIndices(preset).firstOrNull()
        val isTrans = WidgetStyleApplier.isTransparentCanvas(preset)
        val bgColorRaw: String?
        val bgGrad: GradientSpec?
        val isCircleBackdrop: Boolean
        if (isTrans && backdropIdx != null) {
            val shape = preset.layers.getOrNull(backdropIdx) as? ShapeLayer
            bgColorRaw = shape?.fillColor
            bgGrad = shape?.fillGradient
            isCircleBackdrop = shape?.shape?.equals("circle", ignoreCase = true) == true
        } else {
            bgColorRaw = preset.canvas.backgroundColor
            bgGrad = preset.canvas.backgroundGradient
            isCircleBackdrop = false
        }
        if (bgGrad != null) {
            matchSurfaceGradient(bgGrad, isCircleBackdrop)?.let { return it.first }
            return WidgetSurfacePreset.DEFAULT
        }
        val parsedBg = WidgetStyleApplier.parseColorOrNull(bgColorRaw) ?: return WidgetSurfacePreset.DEFAULT
        return if (isCircleBackdrop) {
            if (rgbMatches(parsedBg, Color.parseColor("#FF0E0E10"), tolerance = 1)) {
                WidgetSurfacePreset.AMOLED
            } else {
                WidgetSurfacePreset.DEFAULT
            }
        } else {
            if (Color.alpha(parsedBg) > 0 && rgbMatches(parsedBg, Color.BLACK, tolerance = 0)) {
                WidgetSurfacePreset.AMOLED
            } else {
                WidgetSurfacePreset.DEFAULT
            }
        }
    }

    fun detectSurfaceTint(preset: WidgetPreset, candidateHexes: List<String> = emptyList()): String? {
        val backdropIdx = LayerTransformEngine.outerBackdropIndices(preset).firstOrNull()
        val isTrans = WidgetStyleApplier.isTransparentCanvas(preset)
        val bgGrad: GradientSpec?
        val isCircleBackdrop: Boolean
        if (isTrans && backdropIdx != null) {
            val shape = preset.layers.getOrNull(backdropIdx) as? ShapeLayer
            bgGrad = shape?.fillGradient
            isCircleBackdrop = shape?.shape?.equals("circle", ignoreCase = true) == true
        } else {
            bgGrad = preset.canvas.backgroundGradient
            isCircleBackdrop = false
        }
        val matched = bgGrad?.let { matchSurfaceGradient(it, isCircleBackdrop) } ?: return null
        val surface = matched.first
        // Snap lossy 8-bit quantized AMOLED gradients back to an exact curated/wallpaper swatch when identical.
        if (surface == WidgetSurfacePreset.AMOLED && !isCircleBackdrop && candidateHexes.isNotEmpty()) {
            val exact = candidateHexes.firstOrNull { hex ->
                val col = WidgetStyleApplier.parseColorOrNull(hex) ?: return@firstOrNull false
                val expected = WidgetStyleApplier.buildTintedSurfaceGradient(
                    Color.rgb(Color.red(col), Color.green(col), Color.blue(col)),
                    WidgetSurfacePreset.AMOLED
                )
                gradientRgbMatches(bgGrad, expected, tolerance = 0)
            }
            if (exact != null) return exact.uppercase(Locale.US)
        }
        val tint = matched.second ?: return null
        return String.format(Locale.US, "#%06X", tint and 0x00FFFFFF)
    }

    fun detectOuterBorder(preset: WidgetPreset): DetectedOuterBorder? {
        val vw = preset.canvas.width.coerceAtLeast(1f)
        val vh = preset.canvas.height.coerceAtLeast(1f)
        val borderIdx = LayerTransformEngine.outerFrameBorderIndices(preset)
            .filter { idx ->
                val shape = preset.layers.getOrNull(idx) as? ShapeLayer ?: return@filter false
                !WidgetStyleApplier.isDefaultSurfaceRim(shape, vw, vh)
            }
            .maxOrNull() ?: return null
        val border = preset.layers.getOrNull(borderIdx) as? ShapeLayer ?: return null
        val parsed = WidgetStyleApplier.parseColorOrNull(border.strokeColor) ?: return null
        val opacity = (Color.alpha(parsed) / 255f).coerceIn(0f, 1f)
        val opaqueHex = String.format(Locale.US, "#%06X", parsed and 0x00FFFFFF)
        return DetectedOuterBorder(
            layerIndex = borderIdx,
            strokeWidth = border.strokeWidth.coerceIn(0f, 4f),
            colorHex = opaqueHex,
            opacity = opacity
        )
    }

    fun detectGlobalTextOpacity(preset: WidgetPreset): Float {
        var maxAlpha = 0f
        fun visit(layer: WidgetLayer) {
            when (layer) {
                is GroupLayer -> layer.children.forEach(::visit)
                is TextLayer -> {
                    val baseFill = WidgetStyleApplier.parseColorOrNull(layer.color) ?: Color.WHITE
                    val isAccent = Color.alpha(baseFill) > 0 && WidgetStyleApplier.isAccentColor(baseFill)
                    val isDarkGlyph = Color.alpha(baseFill) > 0 && WidgetStyleApplier.colorLuminance(baseFill) < 0.16f && !isAccent
                    if (!isDarkGlyph && layer.alpha > 0.004f) {
                        if (layer.alpha > maxAlpha) maxAlpha = layer.alpha
                    }
                }
                else -> Unit
            }
        }
        preset.layers.forEach(::visit)
        return if (maxAlpha <= 0.004f) 1f else maxAlpha.coerceIn(0.15f, 1f)
    }

    fun detectGlobalFont(preset: WidgetPreset): WidgetFontPreset {
        val texts = mutableListOf<TextLayer>()
        fun visit(layer: WidgetLayer) {
            when (layer) {
                is GroupLayer -> layer.children.forEach(::visit)
                is TextLayer -> texts.add(layer)
                else -> Unit
            }
        }
        preset.layers.forEach(::visit)
        if (texts.isEmpty()) return WidgetFontPreset.DEFAULT
        if (texts.any { !it.font.isNullOrBlank() }) return WidgetFontPreset.CUSTOM
        val buckets = texts.map { WidgetStyleApplier.normalizeWeightBucket(it.fontWeight) }
        return when {
            buckets.all { it == "mono" || it == "mono-bold" } -> WidgetFontPreset.MONO
            buckets.all { it == "light" || it == "thin" } -> WidgetFontPreset.LIGHT
            else -> WidgetFontPreset.DEFAULT
        }
    }

    fun detectDominantAccent(preset: WidgetPreset): String? {
        val backdropIndices = LayerTransformEngine.outerBackdropIndices(preset)
        val counts = mutableMapOf<String, Int>()
        fun record(raw: String?) {
            if (raw.isNullOrBlank() || WidgetStyleApplier.isDynamicColorExpr(raw)) return
            val col = WidgetStyleApplier.parseColorOrNull(raw) ?: return
            if (!WidgetStyleApplier.isAccentColor(col)) return
            val hex = String.format(Locale.US, "#%06X", col and 0x00FFFFFF)
            counts[hex] = (counts[hex] ?: 0) + 1
        }
        fun visit(layer: WidgetLayer) {
            when (layer) {
                is GroupLayer -> {
                    record(layer.tintColor)
                    layer.children.forEach(::visit)
                }
                is ShapeLayer -> {
                    record(layer.fillColor)
                    record(layer.strokeColor)
                    layer.fillGradient?.colors?.forEach(::record)
                }
                is PathLayer -> {
                    record(layer.fillColor)
                    record(layer.strokeColor)
                }
                is TextLayer -> {
                    record(layer.color)
                    record(layer.strokeColor)
                }
                else -> Unit
            }
        }
        preset.layers.forEachIndexed { idx, layer ->
            if (idx !in backdropIndices) visit(layer)
        }
        return counts.maxByOrNull { it.value }?.key
    }

    fun detectDominantTextColor(preset: WidgetPreset): String? {
        val counts = mutableMapOf<String, Int>()
        fun visit(layer: WidgetLayer) {
            when (layer) {
                is GroupLayer -> layer.children.forEach(::visit)
                is TextLayer -> {
                    if (layer.alpha <= 0.004f || WidgetStyleApplier.isDynamicColorExpr(layer.color)) return
                    val fill = WidgetStyleApplier.parseColorOrNull(layer.color) ?: Color.WHITE
                    val hasFill = Color.alpha(fill) > 0
                    val chosen = when {
                        hasFill && !WidgetStyleApplier.isAccentColor(fill) && WidgetStyleApplier.colorLuminance(fill) >= 0.16f -> fill
                        !hasFill && layer.strokeWidth > 0f && !WidgetStyleApplier.isDynamicColorExpr(layer.strokeColor) -> {
                            WidgetStyleApplier.parseColorOrNull(layer.strokeColor)
                                ?.takeIf { Color.alpha(it) > 0 && !WidgetStyleApplier.isAccentColor(it) }
                        }
                        else -> null
                    } ?: return
                    val hex = String.format(Locale.US, "#%06X", chosen and 0x00FFFFFF)
                    counts[hex] = (counts[hex] ?: 0) + 1
                }
                else -> Unit
            }
        }
        preset.layers.forEach(::visit)
        return counts.maxByOrNull { it.value }?.key
    }

    fun applySurfacePreset(preset: WidgetPreset, surfacePreset: WidgetSurfacePreset): WidgetPreset {
        val currentOpacity = detectBackgroundOpacity(preset)
        val effOpacity = if (currentOpacity <= 0.01f) 1f else currentOpacity
        val existingBorder = detectOuterBorder(preset)
        val prevSurface = detectSurfacePreset(preset)
        val prevTint = detectSurfaceTint(preset)
        val hasGeneratedGradient = preset.canvas.backgroundGradient != null &&
            (prevSurface != WidgetSurfacePreset.DEFAULT || prevTint != null)
        val ov = WidgetStyleOverride(
            surfacePreset = surfacePreset,
            backgroundOpacity = effOpacity,
            borderWidthDp = existingBorder?.strokeWidth,
            borderColorHex = existingBorder?.colorHex,
            borderOpacity = existingBorder?.opacity ?: 1f
        )
        val baked = bake(preset, ov, File("."), stageCustomFont = false).preset
        return if (surfacePreset == WidgetSurfacePreset.DEFAULT && hasGeneratedGradient) {
            baked.copy(
                canvas = baked.canvas.copy(
                    backgroundColor = WidgetStyleApplier.formatHexArgb(
                        WidgetStyleApplier.scaleAlpha(Color.parseColor("#FF141416"), effOpacity)
                    ),
                    backgroundGradient = null
                )
            )
        } else {
            baked
        }
    }

    fun applySurfaceTint(preset: WidgetPreset, tintHex: String?): WidgetPreset {
        val currentOpacity = detectBackgroundOpacity(preset)
        val effOpacity = if (currentOpacity <= 0.01f) 1f else currentOpacity
        val surfacePreset = detectSurfacePreset(preset)
        val existingBorder = detectOuterBorder(preset)
        if (tintHex.isNullOrBlank()) {
            return applySurfacePreset(preset, surfacePreset)
        }
        val ov = WidgetStyleOverride(
            surfacePreset = surfacePreset,
            surfaceTintHex = tintHex,
            backgroundOpacity = effOpacity,
            borderWidthDp = existingBorder?.strokeWidth,
            borderColorHex = existingBorder?.colorHex,
            borderOpacity = existingBorder?.opacity ?: 1f
        )
        return bake(preset, ov, File("."), stageCustomFont = false).preset
    }

    /** Sets absolute background opacity (non-compounding and reversible even after releasing at 0% or on Glass/Frosted). */
    fun applyBackgroundOpacity(preset: WidgetPreset, opacity: Float): WidgetPreset {
        val clamped = opacity.coerceIn(0f, 1f)
        val vw = preset.canvas.width.coerceAtLeast(1f)
        val vh = preset.canvas.height.coerceAtLeast(1f)
        val isTrans = WidgetStyleApplier.isTransparentCanvas(preset)
        val backdropIndices = LayerTransformEngine.outerBackdropIndices(preset)
        val borderIndices = LayerTransformEngine.outerFrameBorderIndices(preset)
        val parsedBg = WidgetStyleApplier.parseColorOrNull(preset.canvas.backgroundColor) ?: Color.TRANSPARENT
        val isFadedSolidCanvas = isTrans &&
            preset.canvas.backgroundGradient == null &&
            backdropIndices.isEmpty() &&
            (parsedBg and 0x00FFFFFF) != 0

        val nextCanvas = if (isTrans && !isFadedSolidCanvas) {
            preset.canvas
        } else {
            val grad = preset.canvas.backgroundGradient
            if (grad != null) {
                preset.canvas.copy(
                    backgroundColor = "#00000000",
                    backgroundGradient = normalizeGradientOpacity(grad, clamped, isCircleBackdrop = false)
                )
            } else {
                val nextBg = setAbsoluteHexAlpha(preset.canvas.backgroundColor, clamped)
                preset.canvas.copy(backgroundColor = nextBg, backgroundGradient = null)
            }
        }

        val targetRimAlpha = when (detectSurfacePreset(preset)) {
            WidgetSurfacePreset.GLASS -> if (detectSurfaceTint(preset) != null) 0x44 else 0x42
            WidgetSurfacePreset.FROSTED -> if (detectSurfaceTint(preset) != null) 0x44 else 0x2E
            WidgetSurfacePreset.AMOLED -> 0x24
            WidgetSurfacePreset.DEFAULT -> 0x44
        }

        val nextLayers = preset.layers.mapIndexedNotNull { idx, layer ->
            when {
                idx in borderIndices && clamped <= 0.04f -> null
                idx in borderIndices && layer is ShapeLayer && WidgetStyleApplier.isDefaultSurfaceRim(layer, vw, vh) -> {
                    val outA = (targetRimAlpha * clamped).roundToInt().coerceIn(1, 0x46)
                    layer.copy(strokeColor = WidgetStyleApplier.toArgbHex(Color.WHITE, outA))
                }
                idx in backdropIndices && layer is ShapeLayer -> {
                    val isCircle = layer.shape.equals("circle", ignoreCase = true)
                    val normalizedGrad = layer.fillGradient?.let {
                        normalizeGradientOpacity(it, 1f, isCircleBackdrop = isCircle)
                    }
                    val normalizedFill = if (normalizedGrad == null && layer.fillColor != null && !WidgetStyleApplier.isDynamicColorExpr(layer.fillColor)) {
                        setAbsoluteHexAlpha(layer.fillColor, 1f)
                    } else {
                        layer.fillColor
                    }
                    layer.copy(
                        fillColor = normalizedFill,
                        fillGradient = normalizedGrad,
                        alpha = clamped.coerceIn(0f, 1f)
                    )
                }
                else -> layer
            }
        }
        return preset.copy(canvas = nextCanvas, layers = nextLayers)
    }

    fun applyCornerRadius(preset: WidgetPreset, radius: Float): WidgetPreset {
        val clamped = radius.coerceIn(0f, min(preset.canvas.width, preset.canvas.height) * 0.5f)
        val borderIndices = LayerTransformEngine.outerFrameBorderIndices(preset)
        val backdropIndices = LayerTransformEngine.outerBackdropIndices(preset)
        val nextCanvas = preset.canvas.copy(cornerRadius = clamped)
        val nextLayers = preset.layers.mapIndexed { idx, layer ->
            when {
                idx in borderIndices && layer is ShapeLayer -> {
                    val inset = layer.strokeWidth * 0.5f
                    layer.copy(cornerRadius = (clamped - inset).coerceAtLeast(0f))
                }
                idx in backdropIndices && layer is ShapeLayer && layer.shape.equals("rect", ignoreCase = true) -> {
                    layer.copy(cornerRadius = clamped)
                }
                else -> layer
            }
        }
        return preset.copy(canvas = nextCanvas, layers = nextLayers)
    }

    fun applyCardBorder(
        preset: WidgetPreset,
        widthDp: Float,
        colorHex: String?,
        opacity: Float
    ): WidgetPreset {
        val vw = preset.canvas.width.coerceAtLeast(1f)
        val vh = preset.canvas.height.coerceAtLeast(1f)
        val strokeW = widthDp.coerceIn(0f, 4f)
        val clampedOpacity = opacity.coerceIn(0f, 1f)
        val borderIndices = LayerTransformEngine.outerFrameBorderIndices(preset).sorted()

        if (strokeW <= 0.05f || clampedOpacity <= 0.01f || colorHex.isNullOrBlank()) {
            if (borderIndices.isEmpty()) return preset
            return preset.copy(layers = preset.layers.filterIndexed { idx, _ -> idx !in borderIndices })
        }

        val baseColor = WidgetStyleApplier.parseColorOrNull(colorHex) ?: Color.parseColor("#E1E0DC")
        val opaqueBase = Color.rgb(Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
        val formattedHex = WidgetStyleApplier.formatHexArgb(WidgetStyleApplier.scaleAlpha(opaqueBase, clampedOpacity))
        val inset = strokeW * 0.5f
        val cornerR = (preset.canvas.cornerRadius - inset).coerceAtLeast(0f)

        val borderLayer = ShapeLayer(
            shape = "rect",
            x = inset,
            y = inset,
            width = (vw - strokeW).coerceAtLeast(1f),
            height = (vh - strokeW).coerceAtLeast(1f),
            cornerRadius = cornerR,
            fillColor = null,
            fillGradient = null,
            strokeColor = formattedHex,
            strokeGradient = null,
            strokeWidth = strokeW,
            alpha = 1f
        )
        val primaryIdx = borderIndices.lastOrNull()
        val updatedLayers = if (borderIndices.size == 1 && primaryIdx != null) {
            preset.layers.toMutableList().also { it[primaryIdx] = borderLayer }
        } else {
            preset.layers.filterIndexed { idx, _ -> idx !in borderIndices } + borderLayer
        }
        return preset.copy(layers = updatedLayers)
    }

    fun applyGlobalAccent(preset: WidgetPreset, accentHex: String?): WidgetPreset {
        if (accentHex.isNullOrBlank()) return preset
        return bake(preset, WidgetStyleOverride(accentHex = accentHex), File("."), stageCustomFont = false).preset
    }

    fun applyGlobalTextColor(preset: WidgetPreset, textColorHex: String?): WidgetPreset {
        if (textColorHex.isNullOrBlank()) return preset
        return bake(preset, WidgetStyleOverride(textColorHex = textColorHex), File("."), stageCustomFont = false).preset
    }

    fun applyGlobalTextOpacity(preset: WidgetPreset, textOpacity: Float): WidgetPreset {
        val clamped = textOpacity.coerceIn(0.15f, 1f)
        val currentMax = detectGlobalTextOpacity(preset)
        val factor = if (currentMax > 0.004f) clamped / currentMax else clamped
        fun visit(layer: WidgetLayer): WidgetLayer = when (layer) {
            is GroupLayer -> layer.copy(children = layer.children.map(::visit))
            is TextLayer -> {
                val baseFill = WidgetStyleApplier.parseColorOrNull(layer.color) ?: Color.WHITE
                val isAccent = Color.alpha(baseFill) > 0 && WidgetStyleApplier.isAccentColor(baseFill)
                val isDarkGlyph = Color.alpha(baseFill) > 0 && WidgetStyleApplier.colorLuminance(baseFill) < 0.16f && !isAccent
                if (isDarkGlyph || layer.alpha <= 0.004f) {
                    layer
                } else {
                    layer.copy(alpha = (layer.alpha * factor).coerceIn(0.01f, 1f))
                }
            }
            is ImageLayer -> {
                if (WidgetStyleApplier.isDynamicGlyphImage(layer.src) && layer.alpha > 0.004f) {
                    layer.copy(alpha = (layer.alpha * factor).coerceIn(0.01f, 1f))
                } else {
                    layer
                }
            }
            else -> layer
        }
        return preset.copy(layers = preset.layers.map(::visit))
    }

    fun applyGlobalFont(
        preset: WidgetPreset,
        fontPreset: WidgetFontPreset,
        customFontRelPath: String? = null
    ): WidgetPreset {
        if (fontPreset == WidgetFontPreset.CUSTOM) {
            if (customFontRelPath.isNullOrBlank()) return preset
            fun visit(layer: WidgetLayer): WidgetLayer = when (layer) {
                is TextLayer -> layer.copy(font = customFontRelPath)
                is GroupLayer -> layer.copy(children = layer.children.map(::visit))
                else -> layer
            }
            return preset.copy(layers = preset.layers.map(::visit))
        }
        if (fontPreset == WidgetFontPreset.DEFAULT) {
            fun visit(layer: WidgetLayer): WidgetLayer = when (layer) {
                is TextLayer -> {
                    val bucket = WidgetStyleApplier.normalizeWeightBucket(layer.fontWeight)
                    val cleanWeight = when (bucket) {
                        "mono-bold" -> "bold"
                        "mono" -> "normal"
                        else -> layer.fontWeight
                    }
                    layer.copy(font = null, fontWeight = cleanWeight)
                }
                is GroupLayer -> layer.copy(children = layer.children.map(::visit))
                else -> layer
            }
            return preset.copy(layers = preset.layers.map(::visit))
        }
        return bake(preset, WidgetStyleOverride(fontPreset = fontPreset), File("."), stageCustomFont = false).preset
    }

    fun applyGlobalTextCase(preset: WidgetPreset, textCasePreset: WidgetTextCasePreset): WidgetPreset {
        if (textCasePreset == WidgetTextCasePreset.DEFAULT) return preset
        return bake(preset, WidgetStyleOverride(textCasePreset = textCasePreset), File("."), stageCustomFont = false).preset
    }

    fun applyWallpaperPalette(
        preset: WidgetPreset,
        surfaceTintHex: String?,
        accentHex: String?,
        textColorHex: String?,
        borderColorHex: String?
    ): WidgetPreset {
        val currentOpacity = detectBackgroundOpacity(preset)
        val effOpacity = if (currentOpacity <= 0.01f) 1f else currentOpacity
        val surfacePreset = detectSurfacePreset(preset)
        val existingBorder = detectOuterBorder(preset)
        val ov = WidgetStyleOverride(
            surfacePreset = surfacePreset,
            surfaceTintHex = surfaceTintHex,
            backgroundOpacity = effOpacity,
            accentHex = accentHex,
            textColorHex = textColorHex,
            borderWidthDp = existingBorder?.strokeWidth,
            borderColorHex = if (existingBorder != null && !borderColorHex.isNullOrBlank()) borderColorHex else existingBorder?.colorHex,
            borderOpacity = existingBorder?.opacity ?: 1f
        )
        return bake(preset, ov, File("."), stageCustomFont = false).preset
    }

    fun applyClockFormat(preset: WidgetPreset, use12HourClock: Boolean?): WidgetPreset =
        preset.copy(clockFormat = WidgetStyleApplier.formatClockFormat(use12HourClock))

    fun applyDefaultTapAction(preset: WidgetPreset, action: TouchAction?): WidgetPreset =
        preset.copy(defaultTapAction = action)

    private fun setAbsoluteHexAlpha(rawHex: String, alpha: Float): String {
        if (WidgetStyleApplier.isDynamicColorExpr(rawHex)) return rawHex
        val parsed = WidgetStyleApplier.parseColorOrNull(rawHex) ?: return rawHex
        val outA = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return WidgetStyleApplier.formatHexArgb(
            Color.argb(outA, Color.red(parsed), Color.green(parsed), Color.blue(parsed))
        )
    }

    fun bake(
        preset: WidgetPreset,
        styleOverride: WidgetStyleOverride,
        bundleDir: File,
        stageCustomFont: Boolean = true
    ): QuickStyleBakeResult {
        val accentOverride = WidgetStyleApplier.parseColorOrNull(styleOverride.accentHex)
        val surfaceTintOverride = WidgetStyleApplier.parseColorOrNull(styleOverride.surfaceTintHex)
        val textColorOverride = WidgetStyleApplier.parseColorOrNull(styleOverride.textColorHex)
        val bgOpacity = styleOverride.backgroundOpacity.coerceIn(0f, 1f)
        val textOpacity = styleOverride.textOpacity.coerceIn(0.15f, 1f)
        val letterDelta = styleOverride.letterSpacingDelta
        val shadowPreset = styleOverride.textShadowPreset

        val virtualW = preset.canvas.width.coerceAtLeast(1f)
        val virtualH = preset.canvas.height.coerceAtLeast(1f)
        val maxRadius = min(virtualW, virtualH) * 0.5f
        val effectiveCornerRadius = (styleOverride.cornerRadius ?: preset.canvas.cornerRadius)
            .coerceIn(0f, maxRadius)

        val fontStage = copyCustomFontIntoBundle(styleOverride, bundleDir, stageCustomFont)
        val bakedFontRelPath = fontStage?.first
        val fontPresetToBake = when (styleOverride.fontPreset) {
            WidgetFontPreset.CUSTOM -> if (bakedFontRelPath != null) WidgetFontPreset.CUSTOM else WidgetFontPreset.DEFAULT
            else -> styleOverride.fontPreset
        }

        // 1) Bake canvas background, surface preset gradients/rim, and corner radius
        val rawCanvasBg = WidgetStyleApplier.parseColorOrNull(preset.canvas.backgroundColor) ?: Color.TRANSPARENT
        val isTransparentCanvas = WidgetStyleApplier.isTransparentCanvas(preset)
        var pendingSurfaceRimColor: Int? = null
        var pendingSurfaceRimWidth = 1.25f

        val nextCanvasBgColor: String
        val nextCanvasGradient: GradientSpec?
        when {
            isTransparentCanvas -> {
                nextCanvasBgColor = preset.canvas.backgroundColor
                nextCanvasGradient = null
            }
            bgOpacity <= 0.005f -> {
                nextCanvasBgColor = "#00000000"
                nextCanvasGradient = null
            }
            else -> {
                val resolvedSurface = WidgetStyleApplier.resolveEffectiveCanvasSurface(
                    presetBgColor = rawCanvasBg,
                    presetBgGradient = preset.canvas.backgroundGradient,
                    surfacePreset = styleOverride.surfacePreset,
                    surfaceTint = surfaceTintOverride,
                    bgOpacity = bgOpacity,
                    suppressDefaultRim = styleOverride.hasCustomBorder()
                )
                if (resolvedSurface == null) {
                    nextCanvasBgColor = "#00000000"
                    nextCanvasGradient = null
                } else if (resolvedSurface.backgroundGradient != null) {
                    nextCanvasBgColor = "#00000000"
                    nextCanvasGradient = if (bgOpacity < 0.995f) {
                        scaleGradientAlpha(resolvedSurface.backgroundGradient, bgOpacity)
                    } else {
                        resolvedSurface.backgroundGradient
                    }
                    pendingSurfaceRimColor = resolvedSurface.rimColor
                    pendingSurfaceRimWidth = resolvedSurface.rimStrokeWidth
                } else {
                    nextCanvasBgColor = WidgetStyleApplier.formatHexArgb(
                        WidgetStyleApplier.scaleAlpha(resolvedSurface.backgroundColor, bgOpacity)
                    )
                    nextCanvasGradient = null
                    pendingSurfaceRimColor = resolvedSurface.rimColor
                    pendingSurfaceRimWidth = resolvedSurface.rimStrokeWidth
                }
            }
        }
        val nextCanvas = preset.canvas.copy(
            cornerRadius = effectiveCornerRadius,
            backgroundColor = nextCanvasBgColor,
            backgroundGradient = nextCanvasGradient
        )

        // 2) Bake layers recursively (deleting 0dp/transparent borders and hoisting updated top border)
        var updatedBorderLayer = false
        var hoistedTopBorder: ShapeLayer? = null
        var hoistedBorderOldIndex: Int? = null
        var seenNonBackdrop = false
        val layerIndexMap = mutableMapOf<Int, Int>()
        val bakedLayers = mutableListOf<WidgetLayer>()
        for ((oldIndex, layer) in preset.layers.withIndex()) {
            val isMaskLayer = (layer is ShapeLayer && !layer.maskMode.equals("none", ignoreCase = true)) ||
                (layer is PathLayer && !layer.maskMode.equals("none", ignoreCase = true)) ||
                (layer is TextLayer && !layer.maskMode.equals("none", ignoreCase = true))
            val isTopBorder = layer is ShapeLayer &&
                layer.maskMode.equals("none", ignoreCase = true) &&
                WidgetStyleApplier.isOuterFrameBorder(layer, virtualW, virtualH)
            if (isTopBorder && styleOverride.hasCustomBorder()) {
                updatedBorderLayer = true
                val borderSpec = WidgetStyleApplier.resolveCustomBorderSpec(
                    styleOverride = styleOverride,
                    effectiveCornerRadius = effectiveCornerRadius,
                    fallbackStrokeWidth = layer.strokeWidth,
                    fallbackStrokeColor = WidgetStyleApplier.parseColorOrNull(layer.strokeColor)
                )
                if (borderSpec != null && bgOpacity > 0.04f) {
                    hoistedBorderOldIndex = oldIndex
                    hoistedTopBorder = layer.copy(
                        x = borderSpec.inset,
                        y = borderSpec.inset,
                        width = (virtualW - borderSpec.strokeWidth).coerceAtLeast(1f),
                        height = (virtualH - borderSpec.strokeWidth).coerceAtLeast(1f),
                        cornerRadius = borderSpec.cornerRadius,
                        fillColor = null,
                        fillGradient = null,
                        strokeColor = WidgetStyleApplier.formatHexArgb(borderSpec.colorArgb),
                        strokeGradient = null,
                        strokeWidth = borderSpec.strokeWidth,
                        alpha = 1f
                    )
                }
                continue
            }
            if (isTopBorder && bgOpacity <= 0.04f) {
                continue
            }
            if (isTopBorder && !styleOverride.hasCustomBorder() && WidgetStyleApplier.isDefaultSurfaceRim(layer, virtualW, virtualH)) {
                continue
            }
            val isBackdropCandidate = !seenNonBackdrop && !isMaskLayer && !isTopBorder
            val isCircleBackdrop = isBackdropCandidate && isTransparentCanvas && layer is ShapeLayer &&
                WidgetStyleApplier.isFullCircleBackdrop(layer, virtualW, virtualH)
            val isRectBackdrop = isBackdropCandidate && !isCircleBackdrop && layer is ShapeLayer &&
                WidgetStyleApplier.isOuterBackdrop(layer, virtualW, virtualH)
            if (!isMaskLayer && !isTopBorder && !isCircleBackdrop && !isRectBackdrop) {
                seenNonBackdrop = true
            }
            val baked = bakeLayer(
                layer = layer,
                isBackdropCandidate = isBackdropCandidate,
                isTransparentCanvas = isTransparentCanvas,
                virtualW = virtualW,
                virtualH = virtualH,
                surfaceTintOverride = surfaceTintOverride,
                bgOpacity = bgOpacity,
                accentOverride = accentOverride,
                textColorOverride = textColorOverride,
                textOpacity = textOpacity,
                letterDelta = letterDelta,
                shadowPreset = shadowPreset,
                fontPreset = fontPresetToBake,
                bakedFontRelPath = bakedFontRelPath,
                effectiveCornerRadius = effectiveCornerRadius,
                styleOverride = styleOverride
            )
            layerIndexMap[oldIndex] = bakedLayers.size
            bakedLayers.add(baked)
        }

        // 3) Append hoisted/new custom border or surface rim on top with exact stroke-center inset
        if (hoistedTopBorder != null) {
            hoistedBorderOldIndex?.let { layerIndexMap[it] = bakedLayers.size }
            bakedLayers.add(hoistedTopBorder)
        } else if (styleOverride.hasCustomBorder() && !updatedBorderLayer && !isTransparentCanvas && bgOpacity > 0.04f) {
            val borderSpec = WidgetStyleApplier.resolveCustomBorderSpec(
                styleOverride = styleOverride,
                effectiveCornerRadius = effectiveCornerRadius
            )
            if (borderSpec != null) {
                bakedLayers.add(
                    ShapeLayer(
                        shape = "rect",
                        x = borderSpec.inset,
                        y = borderSpec.inset,
                        width = (virtualW - borderSpec.strokeWidth).coerceAtLeast(1f),
                        height = (virtualH - borderSpec.strokeWidth).coerceAtLeast(1f),
                        cornerRadius = borderSpec.cornerRadius,
                        fillColor = null,
                        strokeColor = WidgetStyleApplier.formatHexArgb(borderSpec.colorArgb),
                        strokeWidth = borderSpec.strokeWidth,
                        alpha = 1f
                    )
                )
            }
        } else if (!styleOverride.hasCustomBorder() && !isTransparentCanvas && bgOpacity > 0.05f && pendingSurfaceRimColor != null) {
            val inset = pendingSurfaceRimWidth * 0.5f
            bakedLayers.add(
                ShapeLayer(
                    shape = "rect",
                    x = inset,
                    y = inset,
                    width = (virtualW - pendingSurfaceRimWidth).coerceAtLeast(1f),
                    height = (virtualH - pendingSurfaceRimWidth).coerceAtLeast(1f),
                    cornerRadius = (effectiveCornerRadius - inset).coerceAtLeast(0f),
                    fillColor = null,
                    strokeColor = WidgetStyleApplier.formatHexArgb(
                        WidgetStyleApplier.applyAlpha(pendingSurfaceRimColor, bgOpacity)
                    ),
                    strokeWidth = pendingSurfaceRimWidth,
                    alpha = 1f
                )
            )
        }

        val bakedPreset = preset.copy(canvas = nextCanvas, layers = bakedLayers)
        val remaining = styleOverride.clearBakedVisuals().let { cleared ->
            // If custom font copy failed, keep custom font override so user doesn't lose their font.
            if (styleOverride.fontPreset == WidgetFontPreset.CUSTOM && bakedFontRelPath == null) {
                cleared.copy(
                    fontPreset = styleOverride.fontPreset,
                    customFontPath = styleOverride.customFontPath,
                    customFontName = styleOverride.customFontName
                )
            } else {
                cleared
            }
        }

        val kept = buildList {
            if (remaining.secondaryTextDim < 0.995f) add("Secondary Dim")
            if (remaining.fontPreset == WidgetFontPreset.CUSTOM) add("Custom Font")
            if (remaining.use12HourClock != null) {
                add(if (remaining.use12HourClock == true) "12h Clock" else "24h Clock")
            }
        }

        return QuickStyleBakeResult(
            preset = bakedPreset,
            remainingOverride = remaining,
            bakedCustomFont = bakedFontRelPath != null,
            keptInQuickStyle = kept,
            stagedFontRelPath = if (stageCustomFont) fontStage?.first else null,
            stagedFontFinalRelPath = if (stageCustomFont) fontStage?.second else null,
            layerIndexMap = layerIndexMap
        )
    }

    fun commitStagedFont(bundleDir: File, stagedRelPath: String, finalRelPath: String): Boolean {
        val stagedFile = resolveSafeBundleFile(bundleDir, stagedRelPath) ?: return false
        val finalFile = resolveSafeBundleFile(bundleDir, finalRelPath) ?: return false
        if (!stagedFile.exists()) return finalFile.exists()
        return runCatching {
            finalFile.parentFile?.mkdirs()
            if (finalFile.exists()) finalFile.delete()
            if (!stagedFile.renameTo(finalFile)) {
                stagedFile.copyTo(finalFile, overwrite = true)
                stagedFile.delete()
            }
            true
        }.getOrDefault(false)
    }

    fun deleteStagedFont(bundleDir: File, stagedRelPath: String) {
        val stagedFile = resolveSafeBundleFile(bundleDir, stagedRelPath) ?: return
        runCatching {
            if (stagedFile.exists()) stagedFile.delete()
        }
    }

    fun replaceFontPath(preset: WidgetPreset, fromRel: String, toRel: String): WidgetPreset {
        fun visit(layer: WidgetLayer): WidgetLayer = when (layer) {
            is TextLayer -> if (layer.font == fromRel) layer.copy(font = toRel) else layer
            is GroupLayer -> layer.copy(children = layer.children.map(::visit))
            else -> layer
        }
        return preset.copy(layers = preset.layers.map(::visit))
    }

    fun collectReferencedFonts(preset: WidgetPreset): Set<String> {
        val out = mutableSetOf<String>()
        fun visit(layer: WidgetLayer) {
            when (layer) {
                is TextLayer -> layer.font?.takeIf { it.isNotBlank() }?.let(out::add)
                is GroupLayer -> layer.children.forEach(::visit)
                else -> Unit
            }
        }
        preset.layers.forEach(::visit)
        return out
    }

    private fun bakeLayer(
        layer: WidgetLayer,
        isBackdropCandidate: Boolean,
        isTransparentCanvas: Boolean,
        virtualW: Float,
        virtualH: Float,
        surfaceTintOverride: Int?,
        bgOpacity: Float,
        accentOverride: Int?,
        textColorOverride: Int?,
        textOpacity: Float,
        letterDelta: Float,
        shadowPreset: WidgetTextShadowPreset,
        fontPreset: WidgetFontPreset,
        bakedFontRelPath: String?,
        effectiveCornerRadius: Float,
        styleOverride: WidgetStyleOverride,
        inheritedGroupTint: Int? = null
    ): WidgetLayer {
        return when (layer) {
            is GroupLayer -> {
                val hasVisibleTint = !layer.tintColor.isNullOrBlank() && WidgetStyleApplier.hasVisibleColor(layer.tintColor)
                val pushDownTint = textColorOverride != null && hasVisibleTint
                val resolvedGroupTintForShapes = if (pushDownTint && accentOverride != null) {
                    maybeBakeAccent(layer.tintColor, accentOverride)
                } else {
                    layer.tintColor
                }
                val nextTintColor = if (pushDownTint) {
                    null
                } else if (accentOverride != null) {
                    maybeBakeAccent(layer.tintColor, accentOverride)
                } else {
                    layer.tintColor
                }
                val childInheritedTint = if (!pushDownTint && hasVisibleTint && !WidgetStyleApplier.isDynamicColorExpr(layer.tintColor)) {
                    WidgetStyleApplier.parseColorOrNull(nextTintColor)
                } else {
                    inheritedGroupTint
                }

                val hasStrokeOnlyTextChild = textColorOverride != null && layer.children.any { child ->
                    if (child !is TextLayer) return@any false
                    val fillCol = WidgetStyleApplier.parseColorOrNull(child.color) ?: Color.WHITE
                    val hasGrad = child.fillGradient != null && child.fillGradient.colors.size >= 2
                    val hasFill = (hasGrad || Color.alpha(fillCol) > 0) && child.alpha > 0.004f
                    !hasFill && child.strokeWidth > 0f && child.alpha > 0.004f
                }
                val bakedSharedStroke = if (accentOverride != null) {
                    maybeBakeAccent(layer.sharedStrokeColor, accentOverride)
                } else {
                    layer.sharedStrokeColor
                }
                val pushDownSharedStroke = hasStrokeOnlyTextChild && !layer.sharedStrokeColor.isNullOrBlank()
                val nextSharedStroke = if (pushDownSharedStroke) null else bakedSharedStroke

                layer.copy(
                    tintColor = nextTintColor,
                    sharedStrokeColor = nextSharedStroke,
                    children = layer.children.map { child ->
                        val preparedChild: WidgetLayer = when (child) {
                            is ShapeLayer -> child.copy(
                                fillColor = if (pushDownTint && WidgetStyleApplier.hasVisibleColor(child.fillColor)) {
                                    resolvedGroupTintForShapes
                                } else {
                                    child.fillColor
                                },
                                strokeColor = if (pushDownSharedStroke) bakedSharedStroke else child.strokeColor
                            )
                            is PathLayer -> child.copy(
                                fillColor = if (pushDownTint && WidgetStyleApplier.hasVisibleColor(child.fillColor)) {
                                    resolvedGroupTintForShapes
                                } else {
                                    child.fillColor
                                },
                                strokeColor = if (pushDownSharedStroke) bakedSharedStroke else child.strokeColor
                            )
                            is TextLayer -> if (pushDownSharedStroke) {
                                child.copy(strokeColor = bakedSharedStroke)
                            } else {
                                child
                            }
                            else -> child
                        }
                        bakeLayer(
                            layer = preparedChild,
                            isBackdropCandidate = false,
                            isTransparentCanvas = isTransparentCanvas,
                            virtualW = virtualW,
                            virtualH = virtualH,
                            surfaceTintOverride = surfaceTintOverride,
                            bgOpacity = bgOpacity,
                            accentOverride = accentOverride,
                            textColorOverride = textColorOverride,
                            textOpacity = textOpacity,
                            letterDelta = letterDelta,
                            shadowPreset = shadowPreset,
                            fontPreset = fontPreset,
                            bakedFontRelPath = bakedFontRelPath,
                            effectiveCornerRadius = effectiveCornerRadius,
                            styleOverride = styleOverride,
                            inheritedGroupTint = childInheritedTint
                        )
                    }
                )
            }

            is ShapeLayer -> {
                val isCircleBackdrop = isBackdropCandidate && isTransparentCanvas &&
                    WidgetStyleApplier.isFullCircleBackdrop(layer, virtualW, virtualH)
                val isBackdrop = isBackdropCandidate && !isCircleBackdrop &&
                    WidgetStyleApplier.isOuterBackdrop(layer, virtualW, virtualH)
                val kind = layer.shape.lowercase(Locale.US)
                var nextFill = layer.fillColor
                var nextFillGrad = layer.fillGradient
                var nextStroke = layer.strokeColor
                var nextStrokeGrad = layer.strokeGradient
                var nextAlpha = layer.alpha
                var nextCorner = layer.cornerRadius

                if (isCircleBackdrop) {
                    val isInnerDial = layer.width < virtualW * 0.94f
                    if (bgOpacity <= 0.005f) {
                        nextFill = "#00000000"
                        nextFillGrad = null
                        nextAlpha = 0f
                    } else {
                        when {
                            surfaceTintOverride != null -> {
                                nextFillGrad = WidgetStyleApplier.tintedGradientForCircle(
                                    surfaceTintOverride,
                                    styleOverride.surfacePreset,
                                    isInnerDial
                                )
                            }
                            styleOverride.surfacePreset == WidgetSurfacePreset.AMOLED -> {
                                nextFill = if (isInnerDial) "#FF000000" else "#FF0E0E10"
                                nextFillGrad = null
                            }
                            styleOverride.surfacePreset != WidgetSurfacePreset.DEFAULT -> {
                                nextFillGrad = WidgetStyleApplier.surfaceGradientForCircle(
                                    styleOverride.surfacePreset,
                                    isInnerDial
                                )
                            }
                        }
                        if (bgOpacity < 0.995f) {
                            nextAlpha = (nextAlpha * bgOpacity).coerceIn(0f, 1f)
                        }
                    }
                    if (accentOverride != null) {
                        nextStroke = maybeBakeAccent(nextStroke, accentOverride)
                        nextStrokeGrad = maybeBakeAccentGradient(nextStrokeGrad, accentOverride)
                    }
                } else if (isBackdrop) {
                    if (styleOverride.cornerRadius != null && kind == "rect") {
                        nextCorner = effectiveCornerRadius
                    }
                    if (bgOpacity <= 0.005f) {
                        nextFill = "#00000000"
                        nextFillGrad = null
                        nextAlpha = 0f
                    } else {
                        val rawFillCol = WidgetStyleApplier.parseColorOrNull(layer.fillColor) ?: Color.TRANSPARENT
                        val resolvedRectSurface = WidgetStyleApplier.resolveEffectiveCanvasSurface(
                            presetBgColor = rawFillCol,
                            presetBgGradient = layer.fillGradient,
                            surfacePreset = styleOverride.surfacePreset,
                            surfaceTint = surfaceTintOverride,
                            bgOpacity = bgOpacity,
                            suppressDefaultRim = true
                        )
                        if (resolvedRectSurface != null) {
                            if (resolvedRectSurface.backgroundGradient != null) {
                                nextFillGrad = resolvedRectSurface.backgroundGradient
                                nextFill = if (surfaceTintOverride != null || styleOverride.surfacePreset != WidgetSurfacePreset.DEFAULT) {
                                    "#00000000"
                                } else {
                                    nextFill
                                }
                            } else {
                                nextFill = if (
                                    surfaceTintOverride == null &&
                                    styleOverride.surfacePreset == WidgetSurfacePreset.DEFAULT &&
                                    WidgetStyleApplier.isDynamicColorExpr(layer.fillColor)
                                ) {
                                    layer.fillColor
                                } else {
                                    WidgetStyleApplier.formatHexArgb(resolvedRectSurface.backgroundColor)
                                }
                                nextFillGrad = null
                            }
                        }
                        if (accentOverride != null && surfaceTintOverride == null && styleOverride.surfacePreset == WidgetSurfacePreset.DEFAULT) {
                            nextFill = maybeBakeAccent(nextFill, accentOverride)
                            nextFillGrad = maybeBakeAccentGradient(nextFillGrad, accentOverride)
                        }
                        if (bgOpacity < 0.995f) {
                            nextAlpha = (nextAlpha * bgOpacity).coerceIn(0f, 1f)
                        }
                    }
                    if (accentOverride != null) {
                        nextStroke = maybeBakeAccent(nextStroke, accentOverride)
                        nextStrokeGrad = maybeBakeAccentGradient(nextStrokeGrad, accentOverride)
                    }
                } else {
                    if (accentOverride != null) {
                        val hasProgress = !layer.progressToken.isNullOrBlank()
                        nextFill = if (kind == "bar" && hasProgress) {
                            maybeBakeProgressColor(nextFill, accentOverride, minAlpha = 225)
                        } else {
                            maybeBakeAccent(nextFill, accentOverride)
                        }
                        nextFillGrad = maybeBakeAccentGradient(nextFillGrad, accentOverride)
                        nextStroke = if (kind == "arc" && hasProgress) {
                            maybeBakeProgressColor(nextStroke, accentOverride, minAlpha = 215)
                        } else {
                            maybeBakeAccent(nextStroke, accentOverride)
                        }
                        nextStrokeGrad = maybeBakeAccentGradient(nextStrokeGrad, accentOverride)
                    }
                }

                layer.copy(
                    cornerRadius = nextCorner,
                    fillColor = nextFill,
                    fillGradient = nextFillGrad,
                    strokeColor = nextStroke,
                    strokeGradient = nextStrokeGrad,
                    alpha = nextAlpha
                )
            }

            is PathLayer -> layer.copy(
                fillColor = if (accentOverride != null) maybeBakeAccent(layer.fillColor, accentOverride) else layer.fillColor,
                fillGradient = if (accentOverride != null) maybeBakeAccentGradient(layer.fillGradient, accentOverride) else layer.fillGradient,
                strokeColor = if (accentOverride != null) maybeBakeAccent(layer.strokeColor, accentOverride) else layer.strokeColor,
                strokeGradient = if (accentOverride != null) maybeBakeAccentGradient(layer.strokeGradient, accentOverride) else layer.strokeGradient
            )

            is TextLayer -> {
                val baseFill = if (textColorOverride == null && inheritedGroupTint != null && WidgetStyleApplier.hasVisibleColor(layer.color)) {
                    inheritedGroupTint
                } else {
                    WidgetStyleApplier.parseColorOrNull(layer.color) ?: Color.WHITE
                }
                val hasGradientFill = layer.fillGradient != null && layer.fillGradient.colors.size >= 2
                val hasFill = (hasGradientFill || Color.alpha(baseFill) > 0) && layer.alpha > 0.004f
                val baseStroke = WidgetStyleApplier.parseColorOrNull(layer.strokeColor)
                val hasStroke = baseStroke != null && Color.alpha(baseStroke) > 0 && layer.strokeWidth > 0f
                val resolved = WidgetStyleApplier.resolveTextStyle(
                    baseFillColor = baseFill,
                    hasFill = hasFill,
                    baseStrokeColor = baseStroke,
                    hasStroke = hasStroke,
                    layerAlpha = layer.alpha,
                    styleOverride = styleOverride,
                    accentOverride = accentOverride,
                    textColorOverride = textColorOverride
                )

                val nextFillGradient = if (accentOverride != null) {
                    maybeBakeAccentGradient(layer.fillGradient, accentOverride)
                } else {
                    layer.fillGradient
                }

                val isDynamicFill = WidgetStyleApplier.isDynamicColorExpr(layer.color)
                val nextColor = when {
                    isDynamicFill || hasGradientFill -> layer.color
                    resolved.isDarkButtonGlyph -> layer.color
                    resolved.isAccentFill && accentOverride != null ->
                        WidgetStyleApplier.formatHexArgb(
                            WidgetStyleApplier.replaceRgbScaleAlpha(accentOverride, Color.alpha(baseFill), 1f)
                        )
                    !resolved.isAccentFill && hasFill && textColorOverride != null ->
                        WidgetStyleApplier.formatHexArgb(
                            WidgetStyleApplier.replaceRgbScaleAlpha(textColorOverride, Color.alpha(baseFill), 1f)
                        )
                    else -> layer.color
                }

                val isDynamicStroke = WidgetStyleApplier.isDynamicColorExpr(layer.strokeColor)
                val nextStrokeColor = when {
                    isDynamicStroke || baseStroke == null -> layer.strokeColor
                    WidgetStyleApplier.isAccentColor(baseStroke) && accentOverride != null ->
                        WidgetStyleApplier.formatHexArgb(
                            WidgetStyleApplier.replaceRgbScaleAlpha(accentOverride, Color.alpha(baseStroke), 1f)
                        )
                    !hasFill && textColorOverride != null ->
                        WidgetStyleApplier.formatHexArgb(
                            WidgetStyleApplier.replaceRgbScaleAlpha(textColorOverride, Color.alpha(baseStroke), 1f)
                        )
                    else -> layer.strokeColor
                }

                val secondaryDim = styleOverride.secondaryTextDim.coerceIn(0.30f, 1f)
                val nextAlpha = when {
                    hasGradientFill -> if (textOpacity < 0.995f) (layer.alpha * textOpacity).coerceIn(0f, 1f) else layer.alpha
                    resolved.isDarkButtonGlyph -> layer.alpha
                    !resolved.isAccentFill && textColorOverride != null && resolved.isSecondaryText ->
                        (layer.alpha * resolved.secondaryBaseAlphaFactor * secondaryDim * textOpacity).coerceIn(0f, 1f)
                    textOpacity < 0.995f -> (layer.alpha * textOpacity).coerceIn(0f, 1f)
                    else -> layer.alpha
                }
                val nextLetterSpacing = if (abs(letterDelta) >= 0.002f) {
                    (layer.letterSpacing + letterDelta).coerceIn(-0.15f, 0.45f)
                } else {
                    layer.letterSpacing
                }
                val nextShadow = WidgetStyleApplier.resolveTextShadow(layer.shadow, shadowPreset)
                val nextUppercase = WidgetStyleApplier.resolveEffectiveUppercase(
                    layer.uppercase,
                    styleOverride.textCasePreset
                )
                val isBold = WidgetStyleApplier.isBoldWeight(layer.fontWeight)
                val normalizedBucket = WidgetStyleApplier.normalizeWeightBucket(layer.fontWeight)
                val (nextFont, nextWeight) = when (fontPreset) {
                    WidgetFontPreset.CUSTOM -> (bakedFontRelPath ?: layer.font) to layer.fontWeight
                    WidgetFontPreset.MONO -> null to if (isBold) "mono-bold" else "mono"
                    WidgetFontPreset.LIGHT -> null to if (isBold) "light" else "thin"
                    WidgetFontPreset.SANS -> null to when (normalizedBucket) {
                        "mono-bold" -> "bold"
                        "mono" -> "normal"
                        else -> layer.fontWeight
                    }
                    WidgetFontPreset.DEFAULT -> layer.font to layer.fontWeight
                }
                layer.copy(
                    color = nextColor,
                    fillGradient = nextFillGradient,
                    strokeColor = nextStrokeColor,
                    alpha = nextAlpha,
                    letterSpacing = nextLetterSpacing,
                    uppercase = nextUppercase,
                    shadow = nextShadow,
                    font = nextFont,
                    fontWeight = nextWeight
                )
            }

            is ImageLayer -> {
                if (!WidgetStyleApplier.isDynamicGlyphImage(layer.src)) {
                    // Never dim album art ({{media_art}}) or user photos during Bake.
                    layer
                } else {
                    val nextAlpha = if (textOpacity < 0.995f) {
                        (layer.alpha * textOpacity).coerceIn(0f, 1f)
                    } else {
                        layer.alpha
                    }
                    val nextTint = if (textColorOverride != null) {
                        WidgetStyleApplier.formatHexArgb(textColorOverride)
                    } else {
                        layer.tint
                    }
                    layer.copy(alpha = nextAlpha, tint = nextTint)
                }
            }
        }
    }

    private fun copyCustomFontIntoBundle(
        styleOverride: WidgetStyleOverride,
        bundleDir: File,
        stageCustomFont: Boolean
    ): Pair<String, String>? {
        if (styleOverride.fontPreset != WidgetFontPreset.CUSTOM) return null
        val srcPath = styleOverride.customFontPath?.takeIf { it.isNotBlank() } ?: return null
        val src = File(srcPath)
        if (!src.exists() || !src.isFile) return null
        return runCatching {
            val ext = src.extension.lowercase(Locale.US).let { if (it == "otf" || it == "ttf") it else "ttf" }
            val slug = (styleOverride.customFontName ?: src.nameWithoutExtension)
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(24)
                .ifBlank { "custom" }
            val fontsDir = File(bundleDir, "fonts").apply { mkdirs() }
            val finalFileName = "baked_${slug}.$ext"
            val writeFileName = if (stageCustomFont) {
                ".staged_baked_${slug}_${System.nanoTime()}.$ext"
            } else {
                finalFileName
            }
            val finalRel = "fonts/$finalFileName"
            val writeRel = "fonts/$writeFileName"
            val dest = File(fontsDir, writeFileName)
            FileInputStream(src).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            }
            writeRel to finalRel
        }.getOrNull()
    }

    private fun resolveSafeBundleFile(bundleDir: File, relativePath: String): File? {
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

    private fun maybeBakeProgressColor(rawHex: String?, accentOverride: Int, minAlpha: Int): String? {
        if (rawHex.isNullOrBlank() || WidgetStyleApplier.isDynamicColorExpr(rawHex)) return rawHex
        val parsed = WidgetStyleApplier.parseColorOrNull(rawHex) ?: return rawHex
        return WidgetStyleApplier.formatHexArgb(
            WidgetStyleApplier.resolveProgressColor(
                baseColor = parsed,
                accentOverride = accentOverride,
                hasProgressToken = true,
                minAlpha = minAlpha
            )
        )
    }

    private fun maybeBakeAccent(rawHex: String?, accentOverride: Int): String? {
        if (rawHex.isNullOrBlank() || WidgetStyleApplier.isDynamicColorExpr(rawHex)) return rawHex
        val parsed = WidgetStyleApplier.parseColorOrNull(rawHex) ?: return rawHex
        if (!WidgetStyleApplier.isAccentColor(parsed)) return rawHex
        return WidgetStyleApplier.formatHexArgb(
            WidgetStyleApplier.replaceRgbScaleAlpha(accentOverride, Color.alpha(parsed), 1f)
        )
    }

    private fun maybeBakeAccentGradient(spec: GradientSpec?, accentOverride: Int): GradientSpec? {
        if (spec == null) return null
        val mapped = spec.colors.map { raw -> maybeBakeAccent(raw, accentOverride) ?: raw }
        return spec.copy(colors = mapped)
    }

    private fun scaleGradientAlpha(spec: GradientSpec, factor: Float): GradientSpec {
        val mapped = spec.colors.map { raw ->
            val parsed = WidgetStyleApplier.parseColorOrNull(raw)
            if (parsed != null) WidgetStyleApplier.formatHexArgb(WidgetStyleApplier.scaleAlpha(parsed, factor)) else raw
        }
        return spec.copy(colors = mapped)
    }
}
