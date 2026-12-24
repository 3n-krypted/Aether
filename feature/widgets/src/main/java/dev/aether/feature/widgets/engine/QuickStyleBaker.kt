package dev.aether.feature.widgets.engine

import android.graphics.Color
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
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

data class QuickStyleBakeResult(
    val preset: WidgetPreset,
    val remainingOverride: WidgetStyleOverride,
    val bakedCustomFont: Boolean,
    val keptInQuickStyle: List<String>
)

/**
 * Flattens bakeable visual fields from [WidgetStyleOverride] directly into [WidgetPreset]
 * canvas and layers so Build / JSON reflect them 1:1 without destroying layout, scale, or tap rules.
 */
object QuickStyleBaker {

    fun bake(
        preset: WidgetPreset,
        styleOverride: WidgetStyleOverride,
        bundleDir: File
    ): QuickStyleBakeResult {
        val accentOverride = WidgetCanvasRenderer.parseColorOrNull(styleOverride.accentHex)
        val surfaceTintOverride = when {
            !styleOverride.surfaceTintHex.isNullOrBlank() ->
                WidgetCanvasRenderer.parseColorOrNull(styleOverride.surfaceTintHex)
            styleOverride.surfacePreset == WidgetSurfacePreset.AMOLED -> Color.BLACK
            else -> null
        }
        val textColorOverride = WidgetCanvasRenderer.parseColorOrNull(styleOverride.textColorHex)
        val bgOpacity = styleOverride.backgroundOpacity.coerceIn(0f, 1f)
        val textOpacity = styleOverride.textOpacity.coerceIn(0.15f, 1f)
        val letterDelta = styleOverride.letterSpacingDelta
        val shadowPreset = styleOverride.textShadowPreset

        val virtualW = preset.canvas.width.coerceAtLeast(1f)
        val virtualH = preset.canvas.height.coerceAtLeast(1f)
        val maxRadius = min(virtualW, virtualH) * 0.5f
        val effectiveCornerRadius = (styleOverride.cornerRadius ?: preset.canvas.cornerRadius)
            .coerceIn(0f, maxRadius)

        val bakedFontRelPath = copyCustomFontIntoBundle(styleOverride, bundleDir)
        val fontPresetToBake = when (styleOverride.fontPreset) {
            WidgetFontPreset.CUSTOM -> if (bakedFontRelPath != null) WidgetFontPreset.CUSTOM else WidgetFontPreset.DEFAULT
            else -> styleOverride.fontPreset
        }

        // 1) Bake canvas background & corner radius
        val rawCanvasBg = WidgetCanvasRenderer.parseColorOrNull(preset.canvas.backgroundColor) ?: Color.TRANSPARENT
        val hasCanvasBg = Color.alpha(rawCanvasBg) > 0 || preset.canvas.backgroundGradient != null
        val nextCanvasBgColor = when {
            surfaceTintOverride != null && hasCanvasBg -> {
                val baseAlpha = if (Color.alpha(rawCanvasBg) > 0) Color.alpha(rawCanvasBg) else 230
                formatHexArgb(replaceRgbScaleAlpha(surfaceTintOverride, baseAlpha, bgOpacity))
            }
            Color.alpha(rawCanvasBg) > 0 && bgOpacity < 0.995f -> {
                formatHexArgb(scaleAlpha(rawCanvasBg, bgOpacity))
            }
            else -> preset.canvas.backgroundColor
        }
        val nextCanvasGradient = when {
            surfaceTintOverride != null && preset.canvas.backgroundGradient != null -> null
            bgOpacity < 0.995f && preset.canvas.backgroundGradient != null -> {
                scaleGradientAlpha(preset.canvas.backgroundGradient, bgOpacity)
            }
            else -> preset.canvas.backgroundGradient
        }
        val nextCanvas = preset.canvas.copy(
            cornerRadius = effectiveCornerRadius,
            backgroundColor = nextCanvasBgColor,
            backgroundGradient = nextCanvasGradient
        )

        // 2) Bake layers recursively
        var updatedBorderLayer = false
        val bakedLayers = preset.layers.map { layer ->
            bakeLayer(
                layer = layer,
                isTopLevel = true,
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
                styleOverride = styleOverride,
                onBorderUpdated = { updatedBorderLayer = true }
            )
        }.toMutableList()

        // 3) If Quick Style defined a custom border and no outer border shape existed, add one
        if (styleOverride.hasCustomBorder() && !updatedBorderLayer) {
            val strokeW = (styleOverride.borderWidthDp ?: 1.25f).coerceIn(0f, 4f)
            val borderOpacity = styleOverride.borderOpacity.coerceIn(0f, 1f)
            if (strokeW > 0.05f && borderOpacity > 0.01f) {
                val baseColor = WidgetCanvasRenderer.parseColorOrNull(styleOverride.borderColorHex)
                    ?: Color.parseColor("#55F4F3EF")
                bakedLayers.add(
                    ShapeLayer(
                        shape = "rect",
                        x = 0f,
                        y = 0f,
                        width = virtualW,
                        height = virtualH,
                        cornerRadius = effectiveCornerRadius,
                        fillColor = null,
                        strokeColor = formatHexArgb(scaleAlpha(baseColor, borderOpacity)),
                        strokeWidth = strokeW,
                        alpha = 1f
                    )
                )
            }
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
            if (remaining.surfacePreset != WidgetSurfacePreset.DEFAULT) add(remaining.surfacePreset.label)
            if (remaining.textCasePreset != WidgetTextCasePreset.DEFAULT) add("Text Case")
            if (remaining.secondaryTextDim < 0.995f) add("Secondary Dim")
            if (remaining.textContrast !in 0.99f..1.01f) add("Contrast")
            if (remaining.fontPreset == WidgetFontPreset.CUSTOM) add("Custom Font")
        }

        return QuickStyleBakeResult(
            preset = bakedPreset,
            remainingOverride = remaining,
            bakedCustomFont = bakedFontRelPath != null,
            keptInQuickStyle = kept
        )
    }

    private fun bakeLayer(
        layer: WidgetLayer,
        isTopLevel: Boolean,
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
        onBorderUpdated: () -> Unit
    ): WidgetLayer {
        return when (layer) {
            is GroupLayer -> layer.copy(
                children = layer.children.map { child ->
                    bakeLayer(
                        layer = child,
                        isTopLevel = false,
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
                        onBorderUpdated = onBorderUpdated
                    )
                }
            )

            is ShapeLayer -> {
                val isBorderFrame = isTopLevel && isOuterFrameBorder(layer, virtualW, virtualH)
                val isBackdrop = isTopLevel && isOuterBackdrop(layer, virtualW, virtualH)
                var nextFill = layer.fillColor
                var nextFillGrad = layer.fillGradient
                var nextStroke = layer.strokeColor
                var nextStrokeGrad = layer.strokeGradient
                var nextStrokeW = layer.strokeWidth
                var nextAlpha = layer.alpha
                var nextCorner = layer.cornerRadius

                if (isBackdrop) {
                    if (styleOverride.cornerRadius != null && layer.shape.equals("rect", ignoreCase = true)) {
                        nextCorner = effectiveCornerRadius
                    }
                    if (surfaceTintOverride != null) {
                        val existing = WidgetCanvasRenderer.parseColorOrNull(layer.fillColor)
                        val baseAlpha = if (existing != null && Color.alpha(existing) > 0) Color.alpha(existing) else 235
                        nextFill = formatHexArgb(replaceRgbScaleAlpha(surfaceTintOverride, baseAlpha, 1f))
                        nextFillGrad = null
                    }
                    if (bgOpacity < 0.995f) {
                        nextAlpha = (nextAlpha * bgOpacity).coerceIn(0f, 1f)
                    }
                } else {
                    if (accentOverride != null) {
                        nextFill = maybeBakeAccent(nextFill, accentOverride)
                        nextFillGrad = maybeBakeAccentGradient(nextFillGrad, accentOverride)
                        nextStroke = maybeBakeAccent(nextStroke, accentOverride)
                        nextStrokeGrad = maybeBakeAccentGradient(nextStrokeGrad, accentOverride)
                    }
                }

                if (isBorderFrame && styleOverride.hasCustomBorder()) {
                    onBorderUpdated()
                    val strokeW = (styleOverride.borderWidthDp ?: layer.strokeWidth.coerceAtLeast(1.25f))
                        .coerceIn(0f, 4f)
                    val borderOpacity = styleOverride.borderOpacity.coerceIn(0f, 1f)
                    val baseColor = WidgetCanvasRenderer.parseColorOrNull(styleOverride.borderColorHex)
                        ?: WidgetCanvasRenderer.parseColorOrNull(layer.strokeColor)
                        ?: Color.parseColor("#55F4F3EF")
                    nextStrokeW = strokeW
                    nextStroke = if (strokeW <= 0.05f || borderOpacity <= 0.01f) {
                        null
                    } else {
                        formatHexArgb(scaleAlpha(baseColor, borderOpacity))
                    }
                    if (styleOverride.cornerRadius != null) {
                        nextCorner = effectiveCornerRadius
                    }
                }

                layer.copy(
                    cornerRadius = nextCorner,
                    fillColor = nextFill,
                    fillGradient = nextFillGrad,
                    strokeColor = nextStroke,
                    strokeGradient = nextStrokeGrad,
                    strokeWidth = nextStrokeW,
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
                val baseFill = WidgetCanvasRenderer.parseColorOrNull(layer.color)
                val nextColor = when {
                    baseFill != null && isAccentColor(baseFill) && accentOverride != null ->
                        formatHexArgb(replaceRgbScaleAlpha(accentOverride, Color.alpha(baseFill), 1f))
                    baseFill != null && Color.alpha(baseFill) > 0 && textColorOverride != null ->
                        formatHexArgb(replaceRgbScaleAlpha(textColorOverride, Color.alpha(baseFill), 1f))
                    else -> layer.color
                }
                val baseStroke = WidgetCanvasRenderer.parseColorOrNull(layer.strokeColor)
                val nextStrokeColor = when {
                    baseStroke != null && isAccentColor(baseStroke) && accentOverride != null ->
                        formatHexArgb(replaceRgbScaleAlpha(accentOverride, Color.alpha(baseStroke), 1f))
                    baseStroke != null && (baseFill == null || Color.alpha(baseFill) == 0) && textColorOverride != null ->
                        formatHexArgb(replaceRgbScaleAlpha(textColorOverride, Color.alpha(baseStroke), 1f))
                    else -> layer.strokeColor
                }
                val nextAlpha = if (textOpacity < 0.995f) {
                    (layer.alpha * textOpacity).coerceIn(0f, 1f)
                } else {
                    layer.alpha
                }
                val nextLetterSpacing = if (abs(letterDelta) >= 0.002f) {
                    (layer.letterSpacing + letterDelta).coerceIn(-0.15f, 0.45f)
                } else {
                    layer.letterSpacing
                }
                val nextShadow = when (shadowPreset) {
                    WidgetTextShadowPreset.DEFAULT -> layer.shadow
                    WidgetTextShadowPreset.OFF -> null
                    WidgetTextShadowPreset.SOFT -> ShadowSpec(radius = 10f, dx = 0f, dy = 2f, color = "#88000000")
                    WidgetTextShadowPreset.CRISP -> ShadowSpec(radius = 3.5f, dx = 0f, dy = 1.5f, color = "#CC000000")
                }
                val (nextFont, nextWeight) = when (fontPreset) {
                    WidgetFontPreset.CUSTOM -> (bakedFontRelPath ?: layer.font) to layer.fontWeight
                    WidgetFontPreset.MONO -> null to "mono"
                    WidgetFontPreset.LIGHT -> null to "light"
                    WidgetFontPreset.SANS -> null to layer.fontWeight
                    WidgetFontPreset.DEFAULT -> layer.font to layer.fontWeight
                }
                layer.copy(
                    color = nextColor,
                    strokeColor = nextStrokeColor,
                    alpha = nextAlpha,
                    letterSpacing = nextLetterSpacing,
                    shadow = nextShadow,
                    font = nextFont,
                    fontWeight = nextWeight
                )
            }

            is ImageLayer -> {
                if (textOpacity < 0.995f) {
                    layer.copy(alpha = (layer.alpha * textOpacity).coerceIn(0f, 1f))
                } else {
                    layer
                }
            }
        }
    }

    private fun copyCustomFontIntoBundle(styleOverride: WidgetStyleOverride, bundleDir: File): String? {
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
            val relName = "baked_${slug}.$ext"
            val dest = File(fontsDir, relName)
            FileInputStream(src).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            }
            "fonts/$relName"
        }.getOrNull()
    }

    private fun isOuterBackdrop(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean {
        val kind = layer.shape.lowercase(Locale.US)
        if (kind != "rect" && kind != "circle") return false
        val coversCanvas = layer.x <= 6f && layer.y <= 6f &&
            layer.width >= virtualW - 12f && layer.height >= virtualH - 12f
        if (!coversCanvas) return false
        val fillCol = WidgetCanvasRenderer.parseColorOrNull(layer.fillColor)
        return layer.fillGradient != null || (fillCol != null && Color.alpha(fillCol) > 0)
    }

    private fun isOuterFrameBorder(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean {
        val kind = layer.shape.lowercase(Locale.US)
        if (kind != "rect") return false
        val coversCanvas = layer.x <= 4f && layer.y <= 4f &&
            layer.width >= virtualW - 8f && layer.height >= virtualH - 8f
        if (!coversCanvas) return false
        val fillCol = WidgetCanvasRenderer.parseColorOrNull(layer.fillColor)
        val fillTransparent = layer.fillGradient == null && (fillCol == null || Color.alpha(fillCol) == 0)
        return fillTransparent && !layer.strokeColor.isNullOrBlank()
    }

    private fun isAccentColor(colorInt: Int): Boolean {
        if (Color.alpha(colorInt) < 40) return false
        val hsv = FloatArray(3)
        Color.colorToHSV(colorInt, hsv)
        return hsv[1] >= 0.35f && hsv[2] >= 0.30f
    }

    private fun maybeBakeAccent(rawHex: String?, accentOverride: Int): String? {
        if (rawHex.isNullOrBlank() || rawHex.contains('$') || rawHex.contains("{{")) return rawHex
        val parsed = WidgetCanvasRenderer.parseColorOrNull(rawHex) ?: return rawHex
        if (!isAccentColor(parsed)) return rawHex
        return formatHexArgb(replaceRgbScaleAlpha(accentOverride, Color.alpha(parsed), 1f))
    }

    private fun maybeBakeAccentGradient(spec: GradientSpec?, accentOverride: Int): GradientSpec? {
        if (spec == null) return null
        val mapped = spec.colors.map { raw -> maybeBakeAccent(raw, accentOverride) ?: raw }
        return spec.copy(colors = mapped)
    }

    private fun scaleGradientAlpha(spec: GradientSpec, factor: Float): GradientSpec {
        val mapped = spec.colors.map { raw ->
            val parsed = WidgetCanvasRenderer.parseColorOrNull(raw)
            if (parsed != null) formatHexArgb(scaleAlpha(parsed, factor)) else raw
        }
        return spec.copy(colors = mapped)
    }

    private fun replaceRgbScaleAlpha(rgbSource: Int, alpha: Int, factor: Float): Int {
        val outA = (alpha * factor).roundToInt().coerceIn(0, 255)
        return Color.argb(outA, Color.red(rgbSource), Color.green(rgbSource), Color.blue(rgbSource))
    }

    private fun scaleAlpha(argb: Int, factor: Float): Int {
        val outA = (Color.alpha(argb) * factor).roundToInt().coerceIn(0, 255)
        return Color.argb(outA, Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    private fun formatHexArgb(argb: Int): String {
        val a = Color.alpha(argb)
        return if (a >= 255) {
            String.format(Locale.US, "#%06X", argb and 0x00FFFFFF)
        } else {
            String.format(Locale.US, "#%08X", argb)
        }
    }
}
