package dev.aether.feature.widgets.engine

import android.graphics.Color
import dev.aether.feature.widgets.model.WidgetAnchor
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.model.WidgetTextCasePreset
import dev.aether.feature.widgets.model.WidgetTextShadowPreset
import dev.aether.feature.widgets.schema.GradientSpec
import dev.aether.feature.widgets.schema.ShadowSpec
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Single source of truth for widget surface, border, backdrop, color, typography,
 * and override resolution shared across [WidgetCanvasRenderer] and [QuickStyleBaker].
 */
object WidgetStyleApplier {

    data class ResolvedCanvasSurface(
        val backgroundColor: Int,
        val backgroundGradient: GradientSpec?,
        val rimColor: Int?,
        val rimStrokeWidth: Float = 1.25f,
        val rimInset: Float = 0.625f
    )

    data class ResolvedBorderSpec(
        val strokeWidth: Float,
        val colorArgb: Int,
        val inset: Float,
        val cornerRadius: Float
    )

    data class ResolvedTextColors(
        val fillColor: Int?,
        val strokeColor: Int?,
        val gradientAlpha: Float,
        val isAccentFill: Boolean,
        val isDarkButtonGlyph: Boolean,
        val isSecondaryText: Boolean,
        val secondaryBaseAlphaFactor: Float
    )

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

    fun parseColor(raw: String?, fallback: Int): Int = parseColorOrNull(raw) ?: fallback

    fun isDynamicColorExpr(raw: String?): Boolean =
        !raw.isNullOrBlank() && (raw.contains('$') || raw.contains("{{"))

    fun hasVisibleColor(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        if (isDynamicColorExpr(raw)) return true
        val parsed = parseColorOrNull(raw) ?: return false
        return Color.alpha(parsed) > 0
    }

    fun isMediaArtSrc(src: String): Boolean =
        src.trim().equals("{{media_art}}", ignoreCase = true)

    fun isDynamicGlyphImage(src: String): Boolean {
        if (isMediaArtSrc(src)) return false
        return src.contains("{{") || src.contains("colon", ignoreCase = true)
    }

    fun isTransparentCanvas(preset: WidgetPreset): Boolean {
        val rawBg = parseColorOrNull(preset.canvas.backgroundColor) ?: Color.TRANSPARENT
        return Color.alpha(rawBg) == 0 && preset.canvas.backgroundGradient == null
    }

    fun isOuterBackdrop(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean {
        val kind = layer.shape.lowercase(Locale.US)
        if (kind != "rect" && kind != "circle") return false
        if (!layer.fillImage.isNullOrBlank()) return false
        val coversCanvas = layer.x <= 6f && layer.y <= 6f &&
            layer.width >= virtualW - 12f && layer.height >= virtualH - 12f
        if (!coversCanvas) return false
        if (layer.fillGradient != null || isDynamicColorExpr(layer.fillColor)) return true
        val fillCol = parseColorOrNull(layer.fillColor)
        return fillCol != null && Color.alpha(fillCol) > 0
    }

    const val DEFAULT_SURFACE_RIM_WIDTH = 1.25f

    fun isOuterFrameBorder(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean {
        val kind = layer.shape.lowercase(Locale.US)
        if (kind != "rect") return false
        val coversCanvas = layer.x <= 4f && layer.y <= 4f &&
            layer.width >= virtualW - 8f && layer.height >= virtualH - 8f
        if (!coversCanvas || layer.strokeWidth <= 0f) return false
        if (layer.fillGradient != null || isDynamicColorExpr(layer.fillColor)) return false
        val fillCol = parseColorOrNull(layer.fillColor)
        val fillTransparent = fillCol == null || Color.alpha(fillCol) == 0
        val hasStroke = !layer.strokeColor.isNullOrBlank() && (
            isDynamicColorExpr(layer.strokeColor) ||
                (parseColorOrNull(layer.strokeColor)?.let { Color.alpha(it) > 0 } ?: false)
            )
        return fillTransparent && hasStroke
    }

    /** Matches auto-generated AMOLED/FROSTED/GLASS/tinted rim layers (1.25dp translucent white stroke). */
    fun isDefaultSurfaceRim(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean {
        if (!layer.maskMode.equals("none", ignoreCase = true)) return false
        if (!isOuterFrameBorder(layer, virtualW, virtualH)) return false
        if (kotlin.math.abs(layer.strokeWidth - DEFAULT_SURFACE_RIM_WIDTH) > 0.01f) return false
        if (layer.strokeGradient != null || isDynamicColorExpr(layer.strokeColor)) return false
        val col = parseColorOrNull(layer.strokeColor) ?: return false
        val isWhiteRgb = Color.red(col) == 0xFF && Color.green(col) == 0xFF && Color.blue(col) == 0xFF
        val a = Color.alpha(col)
        return isWhiteRgb && a in 1..0x46
    }

    fun isFullCircleBackdrop(layer: ShapeLayer, virtualW: Float, virtualH: Float): Boolean {
        if (!layer.shape.equals("circle", ignoreCase = true)) return false
        return layer.width >= virtualW * 0.85f && layer.height >= virtualH * 0.85f
    }

    data class ExpandedCardBounds(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val cornerRadius: Float
    )

    /**
     * Expands eligible rectangular card backdrops to fill the full rendered slot bounds
     * while keeping inner layers centered at exact 1:1 scale (Google M3 WL-1.1 / WL-4).
     * Expressive non-rect shapes, image-filled cards, rotated backdrops, and manually
     * scaled/anchored/nudged Quick Style overrides stay untouched.
     */
    fun resolveExpandedCardBounds(
        preset: WidgetPreset,
        firstVisibleLayer: WidgetLayer?,
        transform: WidgetRenderTransform,
        styleOverride: WidgetStyleOverride,
        fillTargetBounds: Boolean,
        effectiveCornerRadius: Float,
        firstLayerRotationDeg: Float = 0f,
        hasVisibleFirstRectFill: Boolean = false
    ): ExpandedCardBounds? {
        if (!fillTargetBounds) return null
        if (styleOverride.backgroundOpacity.coerceIn(0f, 1f) <= 0.005f) return null
        if (abs(transform.contentScale - 1f) > 0.001f) return null
        if (styleOverride.anchor != WidgetAnchor.CENTER) return null
        if (abs(styleOverride.offsetX) > 0.001f || abs(styleOverride.offsetY) > 0.001f) return null
        if (transform.boxScale <= 0.001f) return null

        val hasSlack = abs(transform.drawnWidth - transform.outWidth) > 0.5f ||
            abs(transform.drawnHeight - transform.outHeight) > 0.5f
        if (!hasSlack) return null

        val virtualW = transform.virtualWidth
        val virtualH = transform.virtualHeight
        val transparentCanvas = isTransparentCanvas(preset)
        val firstRect = firstVisibleLayer as? ShapeLayer
        val hasExpandableFirstRect = firstRect != null &&
            firstRect.shape.equals("rect", ignoreCase = true) &&
            firstRect.maskMode.equals("none", ignoreCase = true) &&
            firstRect.fillImage.isNullOrBlank() &&
            !firstRect.flipX && !firstRect.flipY &&
            abs(firstLayerRotationDeg) <= 0.05f &&
            firstRect.x <= 4f && firstRect.y <= 4f &&
            firstRect.width >= virtualW - 8f && firstRect.height >= virtualH - 8f &&
            hasVisibleFirstRectFill

        if (transparentCanvas && !hasExpandableFirstRect) return null

        val left = -transform.drawLeft / transform.boxScale
        val top = -transform.drawTop / transform.boxScale
        val right = (transform.outWidth - transform.drawLeft) / transform.boxScale
        val bottom = (transform.outHeight - transform.drawTop) / transform.boxScale
        val expandedW = (right - left).coerceAtLeast(1f)
        val expandedH = (bottom - top).coerceAtLeast(1f)

        val baseRadius = if (transparentCanvas && styleOverride.cornerRadius == null && firstRect != null) {
            firstRect.cornerRadius
        } else {
            effectiveCornerRadius
        }
        val isFullPill = baseRadius >= min(virtualW, virtualH) * 0.5f - 0.5f
        val expandedCornerRadius = if (isFullPill) {
            min(expandedW, expandedH) * 0.5f
        } else {
            baseRadius.coerceIn(0f, min(expandedW, expandedH) * 0.5f)
        }

        return ExpandedCardBounds(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            cornerRadius = expandedCornerRadius
        )
    }

    fun isFreeformScalable(
        preset: WidgetPreset,
        styleOverride: WidgetStyleOverride
    ): Boolean {
        val bgOpacity = styleOverride.backgroundOpacity.coerceIn(0f, 1f)
        if (bgOpacity <= 0.01f) return true
        if (!isTransparentCanvas(preset)) return false

        val virtualW = preset.canvas.width.coerceAtLeast(1f)
        val virtualH = preset.canvas.height.coerceAtLeast(1f)
        val hasCircularBackdrop = preset.layers.any { layer ->
            layer is ShapeLayer && isFullCircleBackdrop(layer, virtualW, virtualH)
        }
        return !hasCircularBackdrop
    }

    fun resolveEffectiveCanvasSurface(
        presetBgColor: Int,
        presetBgGradient: GradientSpec?,
        surfacePreset: WidgetSurfacePreset,
        surfaceTint: Int?,
        bgOpacity: Float,
        suppressDefaultRim: Boolean = false
    ): ResolvedCanvasSurface? {
        val clampedOpacity = bgOpacity.coerceIn(0f, 1f)
        if (clampedOpacity <= 0.005f) return null

        val allowRim = !suppressDefaultRim && clampedOpacity > 0.05f
        if (surfaceTint != null) {
            val rimColor = when (surfacePreset) {
                WidgetSurfacePreset.GLASS -> Color.parseColor("#44FFFFFF")
                WidgetSurfacePreset.FROSTED -> Color.parseColor("#2EFFFFFF")
                else -> Color.parseColor("#24FFFFFF")
            }
            return ResolvedCanvasSurface(
                backgroundColor = Color.TRANSPARENT,
                backgroundGradient = buildTintedSurfaceGradient(surfaceTint, surfacePreset),
                rimColor = if (allowRim) rimColor else null
            )
        }

        return when (surfacePreset) {
            WidgetSurfacePreset.DEFAULT -> ResolvedCanvasSurface(
                backgroundColor = presetBgColor,
                backgroundGradient = presetBgGradient,
                rimColor = null
            )

            WidgetSurfacePreset.AMOLED -> ResolvedCanvasSurface(
                backgroundColor = Color.BLACK,
                backgroundGradient = null,
                rimColor = if (allowRim) Color.parseColor("#24FFFFFF") else null
            )

            WidgetSurfacePreset.FROSTED -> ResolvedCanvasSurface(
                backgroundColor = Color.TRANSPARENT,
                backgroundGradient = GradientSpec(
                    type = "linear",
                    angle = 135f,
                    colors = listOf("#EB28282D", "#E617171B", "#E8101013")
                ),
                rimColor = if (allowRim) Color.parseColor("#2EFFFFFF") else null
            )

            WidgetSurfacePreset.GLASS -> ResolvedCanvasSurface(
                backgroundColor = Color.TRANSPARENT,
                backgroundGradient = GradientSpec(
                    type = "linear",
                    angle = 135f,
                    colors = listOf("#66202026", "#38141418", "#52101014")
                ),
                rimColor = if (allowRim) Color.parseColor("#42FFFFFF") else null
            )
        }
    }

    fun buildTintedSurfaceGradient(baseTint: Int, surfacePreset: WidgetSurfacePreset): GradientSpec {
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

    fun surfaceGradientForCircle(preset: WidgetSurfacePreset, isInnerDial: Boolean): GradientSpec? {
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

    fun tintedGradientForCircle(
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

    fun resolveCustomBorderSpec(
        styleOverride: WidgetStyleOverride,
        effectiveCornerRadius: Float,
        fallbackStrokeWidth: Float? = null,
        fallbackStrokeColor: Int? = null
    ): ResolvedBorderSpec? {
        val strokeW = (styleOverride.borderWidthDp ?: fallbackStrokeWidth?.takeIf { it > 0.05f } ?: 1.25f)
            .coerceIn(0f, 4f)
        val borderOpacity = styleOverride.borderOpacity.coerceIn(0f, 1f)
        if (strokeW <= 0.05f || borderOpacity <= 0.01f) return null
        val baseColor = parseColorOrNull(styleOverride.borderColorHex)
            ?: fallbackStrokeColor
            ?: Color.parseColor("#55F4F3EF")
        val inset = strokeW * 0.5f
        return ResolvedBorderSpec(
            strokeWidth = strokeW,
            colorArgb = scaleAlpha(baseColor, borderOpacity),
            inset = inset,
            cornerRadius = (effectiveCornerRadius - inset).coerceAtLeast(0f)
        )
    }

    fun resolveProgressColor(
        baseColor: Int,
        accentOverride: Int?,
        hasProgressToken: Boolean,
        minAlpha: Int
    ): Int {
        if (accentOverride != null && (hasProgressToken || isAccentColor(baseColor))) {
            return replaceColorPreserveAlpha(baseColor, accentOverride, minAlpha = minAlpha)
        }
        return baseColor
    }

    fun resolveTextStyle(
        baseFillColor: Int,
        hasFill: Boolean,
        baseStrokeColor: Int?,
        hasStroke: Boolean,
        layerAlpha: Float,
        styleOverride: WidgetStyleOverride,
        accentOverride: Int?,
        textColorOverride: Int?
    ): ResolvedTextColors {
        val textOpacity = styleOverride.textOpacity.coerceIn(0.15f, 1f)
        val secondaryDim = styleOverride.secondaryTextDim.coerceIn(0.30f, 1f)

        val lum = colorLuminance(baseFillColor)
        val isAccentText = hasFill && isAccentColor(baseFillColor)
        val isDarkButtonGlyph = hasFill && lum < 0.16f && !isAccentText
        val isSecondaryText = hasFill && !isAccentText && !isDarkButtonGlyph && (lum < 0.72f || layerAlpha < 0.85f)
        val secondaryBaseAlphaFactor = if (isSecondaryText) {
            (lum / 0.95f).coerceIn(0.45f, 0.76f)
        } else {
            1f
        }

        val resolvedFillColor = if (hasFill) {
            when {
                isDarkButtonGlyph -> applyAlpha(baseFillColor, layerAlpha)
                isAccentText -> {
                    val accentCol = maybeApplyAccent(baseFillColor, accentOverride)
                    applyAlpha(accentCol, layerAlpha * textOpacity)
                }
                textColorOverride != null -> {
                    val replaced = Color.argb(
                        Color.alpha(baseFillColor),
                        Color.red(textColorOverride),
                        Color.green(textColorOverride),
                        Color.blue(textColorOverride)
                    )
                    val textFactor = if (isSecondaryText) secondaryBaseAlphaFactor * secondaryDim else 1f
                    applyAlpha(replaced, layerAlpha * textFactor * textOpacity)
                }
                else -> {
                    val factor = if (isSecondaryText) layerAlpha * secondaryDim * textOpacity else layerAlpha * textOpacity
                    applyAlpha(baseFillColor, factor)
                }
            }
        } else {
            null
        }

        val resolvedStrokeColor = if (hasStroke && baseStrokeColor != null) {
            val isAccentStroke = isAccentColor(baseStrokeColor)
            when {
                isAccentStroke -> {
                    val accentCol = maybeApplyAccent(baseStrokeColor, accentOverride)
                    applyAlpha(accentCol, layerAlpha * textOpacity)
                }
                textColorOverride != null && !hasFill -> {
                    val replaced = Color.argb(
                        Color.alpha(baseStrokeColor),
                        Color.red(textColorOverride),
                        Color.green(textColorOverride),
                        Color.blue(textColorOverride)
                    )
                    applyAlpha(replaced, layerAlpha * textOpacity)
                }
                else -> applyAlpha(baseStrokeColor, layerAlpha * textOpacity)
            }
        } else {
            null
        }

        return ResolvedTextColors(
            fillColor = resolvedFillColor,
            strokeColor = resolvedStrokeColor,
            gradientAlpha = (layerAlpha * textOpacity).coerceIn(0f, 1f),
            isAccentFill = isAccentText,
            isDarkButtonGlyph = isDarkButtonGlyph,
            isSecondaryText = isSecondaryText,
            secondaryBaseAlphaFactor = secondaryBaseAlphaFactor
        )
    }

    fun resolveTextShadow(layerShadow: ShadowSpec?, shadowPreset: WidgetTextShadowPreset): ShadowSpec? =
        when (shadowPreset) {
            WidgetTextShadowPreset.DEFAULT -> layerShadow
            WidgetTextShadowPreset.OFF -> null
            WidgetTextShadowPreset.SOFT -> ShadowSpec(radius = 10f, dx = 0f, dy = 2f, color = "#88000000")
            WidgetTextShadowPreset.CRISP -> ShadowSpec(radius = 3.5f, dx = 0f, dy = 1.5f, color = "#CC000000")
        }

    fun parseClockFormat(clockFormat: String?): Boolean? =
        when (clockFormat?.trim()?.lowercase(Locale.US)) {
            "12h", "12", "12hr" -> true
            "24h", "24", "24hr" -> false
            else -> null
        }

    fun formatClockFormat(use12HourClock: Boolean?): String? =
        when (use12HourClock) {
            true -> "12h"
            false -> "24h"
            null -> null
        }

    fun resolveEffectiveUppercase(layerUppercase: Boolean, textCasePreset: WidgetTextCasePreset): Boolean =
        when (textCasePreset) {
            WidgetTextCasePreset.DEFAULT -> layerUppercase
            WidgetTextCasePreset.UPPER -> true
            WidgetTextCasePreset.NORMAL -> false
        }

    fun normalizeWeightBucket(weight: String): String {
        val w = weight.trim().lowercase(Locale.US).replace("-", "").replace("_", "").replace(" ", "")
        return when (w) {
            "monobold" -> "mono-bold"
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

    fun isBoldWeight(weight: String): Boolean {
        val bucket = normalizeWeightBucket(weight)
        return bucket == "bold" || bucket == "semibold" || bucket == "black" || bucket == "mono-bold"
    }

    fun colorLuminance(colorInt: Int): Float {
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)
        return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }

    fun shiftBrightness(colorInt: Int, factor: Float): Int {
        val r = (Color.red(colorInt) * factor).roundToInt().coerceIn(0, 255)
        val g = (Color.green(colorInt) * factor).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(colorInt) * factor).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun toArgbHex(colorInt: Int, alphaByte: Int): String =
        String.format(
            Locale.US,
            "#%02X%02X%02X%02X",
            alphaByte.coerceIn(0, 255),
            Color.red(colorInt),
            Color.green(colorInt),
            Color.blue(colorInt)
        )

    fun formatHexArgb(argb: Int): String {
        val a = Color.alpha(argb)
        return if (a >= 255) {
            String.format(Locale.US, "#%06X", argb and 0x00FFFFFF)
        } else {
            String.format(Locale.US, "#%08X", argb)
        }
    }

    fun isAccentColor(colorInt: Int): Boolean {
        if (Color.alpha(colorInt) < 40) return false
        val hsv = FloatArray(3)
        Color.colorToHSV(colorInt, hsv)
        return hsv[1] >= 0.35f && hsv[2] >= 0.30f
    }

    fun maybeApplyAccent(colorInt: Int, accentOverride: Int?, minAlpha: Int = 0): Int {
        if (accentOverride == null || !isAccentColor(colorInt)) return colorInt
        return replaceColorPreserveAlpha(colorInt, accentOverride, minAlpha = minAlpha)
    }

    fun replaceColorPreserveAlpha(original: Int, replacement: Int, minAlpha: Int): Int {
        val alpha = max(Color.alpha(original), minAlpha).coerceIn(0, 255)
        return Color.argb(alpha, Color.red(replacement), Color.green(replacement), Color.blue(replacement))
    }

    fun replaceRgbScaleAlpha(rgbSource: Int, alpha: Int, factor: Float): Int {
        val outA = (alpha * factor).roundToInt().coerceIn(0, 255)
        return Color.argb(outA, Color.red(rgbSource), Color.green(rgbSource), Color.blue(rgbSource))
    }

    fun scaleAlpha(argb: Int, factor: Float): Int {
        val outA = (Color.alpha(argb) * factor.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(outA, Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    fun applyAlpha(colorInt: Int, factor: Float): Int {
        val clamped = factor.coerceIn(0f, 1f)
        if (clamped >= 0.999f) return colorInt
        return scaleAlpha(colorInt, clamped)
    }
}
