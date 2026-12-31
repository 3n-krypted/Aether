package dev.aether.feature.widgets.ui

import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPaletteSpec
import dev.aether.feature.widgets.schema.WidgetPreset
import java.util.Locale

internal data class BuilderSwatch(
    val label: String,
    val hex: String?,
    val isTransparent: Boolean = false
)

internal enum class GroupRecolorScope(val label: String) {
    ALL("All"),
    TEXT_AND_ICONS("Text & Icons"),
    SHAPES("Shapes")
}

internal data class ThemePaletteSwatches(
    val theme: List<BuilderSwatch>,
    val contrast: List<BuilderSwatch>,
    val neutrals: List<BuilderSwatch>,
    val fromMetadata: Boolean
) {
    val all: List<BuilderSwatch>
        get() = (theme + contrast + neutrals).distinctBy { it.hex?.uppercase(Locale.US) }

    val allHexes: List<String>
        get() = all.mapNotNull { it.hex }

    /** Contrast roles followed by White/Gray/Black (omitted if theme is empty fallback). */
    val secondary: List<BuilderSwatch>
        get() = if (theme.isEmpty()) emptyList() else contrast + neutrals

    val primary: List<BuilderSwatch>
        get() = theme.ifEmpty { neutrals }

    val defaultSurfaceHex: String
        get() = roleOrFirstHex("low", "base", fallback = "#161618")

    val defaultAccentHex: String
        get() = roleOrFirstHex("primary", "ink", fallback = "#F2F2F4")

    val defaultTextHex: String
        get() = roleOrFirstHex("ink", "on_pri", fallback = "#F2F2F4")

    val defaultBorderHex: String
        get() = roleOrFirstHex("outline", "muted", fallback = "#6E6E76")

    private fun roleOrFirstHex(vararg labels: String, fallback: String): String {
        for (target in labels) {
            theme.firstOrNull { it.label.equals(target, ignoreCase = true) }?.hex?.let { return it }
        }
        return primary.firstOrNull()?.hex ?: fallback
    }
}

internal data class GroupRecolorResult(
    val updatedGroup: GroupLayer,
    val updatedCount: Int,
    val skippedDynamicCount: Int
)

internal object WidgetStudioGroupTools {

    private val ROLE_ORDER = listOf(
        "primary", "ink", "muted", "outline", "on_pri",
        "low", "high", "base", "highest", "lowest"
    )

    val NEUTRAL_SWATCHES = listOf(
        BuilderSwatch("White", "#FFFFFF"),
        BuilderSwatch("Gray", "#989792"),
        BuilderSwatch("Black", "#000000")
    )

    fun normalizeSixOrEightHex(raw: String?): String? {
        val s = raw?.trim() ?: return null
        if (s.isEmpty() || s.contains('$') || s.contains("{{")) return null
        if (!s.startsWith("#")) return null
        val body = s.substring(1).uppercase(Locale.US)
        return when (body.length) {
            6 -> if (body.all { it in '0'..'9' || it in 'A'..'F' }) "#$body" else null
            8 -> {
                if (!body.all { it in '0'..'9' || it in 'A'..'F' }) return null
                // Collapse opaque #FFRRGGBB to #RRGGBB for clean deduplication in swatch rows.
                if (body.startsWith("FF")) "#${body.substring(2)}" else "#$body"
            }
            else -> null
        }
    }

    private fun isTransparentOrBlank(raw: String?): Boolean {
        val s = raw?.trim() ?: return true
        if (s.isEmpty() || s.equals("none", true) || s.equals("transparent", true)) return true
        if (s.startsWith("#") && s.length == 9 && s.substring(1, 3) == "00") return true
        return false
    }

    private fun isDynamicExpr(raw: String?): Boolean =
        raw != null && (raw.contains('$') || raw.contains("{{"))

    /** Resolves theme-synced suggested swatches: active roles -> contrast roles -> White/Gray/Black. */
    fun resolveStudioPalette(preset: WidgetPreset): ThemePaletteSwatches {
        val meta = preset.palette
        if (meta != null && (meta.active.isNotEmpty() || meta.contrast.isNotEmpty())) {
            val seen = mutableSetOf<String>()
            fun buildRoleList(source: Map<String, String>): List<BuilderSwatch> {
                val orderedKeys = (ROLE_ORDER.filter { it in source } + source.keys.filter { it !in ROLE_ORDER })
                val out = mutableListOf<BuilderSwatch>()
                for (role in orderedKeys) {
                    val hex = normalizeSixOrEightHex(source[role]) ?: continue
                    if (seen.add(hex)) {
                        val label = role.replace('_', ' ')
                            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                        out += BuilderSwatch(label, hex)
                    }
                }
                return out
            }
            val themeList = buildRoleList(meta.active)
            val contrastList = buildRoleList(meta.contrast)
            val neutrals = NEUTRAL_SWATCHES.filter { it.hex != null && seen.add(it.hex.uppercase(Locale.US)) }
            return ThemePaletteSwatches(
                theme = themeList,
                contrast = contrastList,
                neutrals = neutrals,
                fromMetadata = true
            )
        }

        // Fallback for legacy/imported widgets without palette metadata: extract static colors from layers.
        val extracted = linkedSetOf<String>()
        fun visit(layer: WidgetLayer) {
            when (layer) {
                is GroupLayer -> layer.children.forEach(::visit)
                is ShapeLayer -> {
                    normalizeSixOrEightHex(layer.fillColor)?.let(extracted::add)
                    normalizeSixOrEightHex(layer.strokeColor)?.let(extracted::add)
                    normalizeSixOrEightHex(layer.trackColor)?.let(extracted::add)
                }
                is PathLayer -> {
                    normalizeSixOrEightHex(layer.fillColor)?.let(extracted::add)
                    normalizeSixOrEightHex(layer.strokeColor)?.let(extracted::add)
                }
                is TextLayer -> {
                    normalizeSixOrEightHex(layer.color)?.let(extracted::add)
                    normalizeSixOrEightHex(layer.strokeColor)?.let(extracted::add)
                }
                is ImageLayer -> {
                    normalizeSixOrEightHex(layer.tint)?.let(extracted::add)
                }
            }
        }
        preset.layers.forEach(::visit)
        val themeList = extracted.take(10).map { BuilderSwatch(it, it) }
        val seen = themeList.mapNotNull { it.hex }.toMutableSet()
        val neutrals = NEUTRAL_SWATCHES.filter { it.hex != null && seen.add(it.hex.uppercase(Locale.US)) }
        return ThemePaletteSwatches(
            theme = themeList,
            contrast = emptyList(),
            neutrals = neutrals,
            fromMetadata = false
        )
    }

    /** Recommends TEXT_AND_ICONS when a group mixes shapes and text/icons so users don't flatten cards into a solid blob. */
    fun recommendedRecolorScope(group: GroupLayer): GroupRecolorScope {
        var hasShapes = false
        var hasTextOrIcons = false
        fun scan(list: List<WidgetLayer>) {
            for (l in list) {
                when (l) {
                    is GroupLayer -> scan(l.children)
                    is TextLayer, is ImageLayer -> hasTextOrIcons = true
                    is PathLayer -> hasTextOrIcons = true
                    is ShapeLayer -> if (!isTransparentOrBlank(l.fillColor) && l.maskMode.equals("none", true)) {
                        hasShapes = true
                    }
                }
            }
        }
        scan(group.children)
        return if (hasShapes && hasTextOrIcons) GroupRecolorScope.TEXT_AND_ICONS else GroupRecolorScope.ALL
    }

    fun countDynamicColorChildren(group: GroupLayer): Int {
        var count = 0
        fun scan(list: List<WidgetLayer>) {
            for (l in list) {
                when (l) {
                    is GroupLayer -> scan(l.children)
                    is ShapeLayer -> if (isDynamicExpr(l.fillColor) || isDynamicExpr(l.strokeColor) || isDynamicExpr(l.trackColor)) count++
                    is PathLayer -> if (isDynamicExpr(l.fillColor) || isDynamicExpr(l.strokeColor)) count++
                    is TextLayer -> if (isDynamicExpr(l.color) || isDynamicExpr(l.strokeColor)) count++
                    is ImageLayer -> if (isDynamicExpr(l.tint)) count++
                }
            }
        }
        scan(group.children)
        return count
    }

    /** Returns the uniform hex color of a group's children, or null if mixed / empty. */
    fun uniformGroupFillHex(group: GroupLayer): String? {
        val colors = mutableSetOf<String>()
        fun scan(list: List<WidgetLayer>) {
            for (l in list) {
                when (l) {
                    is GroupLayer -> scan(l.children)
                    is ShapeLayer -> if (!isTransparentOrBlank(l.fillColor) && !isDynamicExpr(l.fillColor)) {
                        normalizeSixOrEightHex(l.fillColor)?.let(colors::add)
                    }
                    is PathLayer -> if (!isTransparentOrBlank(l.fillColor) && !isDynamicExpr(l.fillColor)) {
                        normalizeSixOrEightHex(l.fillColor)?.let(colors::add)
                    }
                    is TextLayer -> if (!isTransparentOrBlank(l.color) && !isDynamicExpr(l.color)) {
                        normalizeSixOrEightHex(l.color)?.let(colors::add)
                    }
                    is ImageLayer -> normalizeSixOrEightHex(l.tint)?.let(colors::add)
                }
            }
        }
        scan(group.children)
        return colors.singleOrNull()
    }

    fun recolorGroupChildren(
        group: GroupLayer,
        targetHex: String,
        strokeMode: Boolean,
        scope: GroupRecolorScope,
        skipDynamicFormulas: Boolean
    ): GroupRecolorResult {
        var updated = 0
        var skippedDynamic = 0

        fun allows(layer: WidgetLayer): Boolean = when (scope) {
            GroupRecolorScope.ALL -> true
            GroupRecolorScope.TEXT_AND_ICONS -> layer is TextLayer || layer is PathLayer || layer is ImageLayer
            GroupRecolorScope.SHAPES -> layer is ShapeLayer
        }

        fun visit(layer: WidgetLayer): WidgetLayer = when (layer) {
            is GroupLayer -> layer.copy(children = layer.children.map(::visit))
            is ShapeLayer -> {
                if (!allows(layer) || !layer.maskMode.equals("none", true)) layer
                else if (strokeMode) {
                    val cur = layer.strokeColor
                    when {
                        cur.isNullOrBlank() || isTransparentOrBlank(cur) || layer.strokeWidth <= 0f -> layer
                        isDynamicExpr(cur) && skipDynamicFormulas -> { skippedDynamic++; layer }
                        else -> { updated++; layer.copy(strokeColor = targetHex) }
                    }
                } else {
                    val cur = layer.fillColor
                    when {
                        isTransparentOrBlank(cur) -> layer
                        isDynamicExpr(cur) && skipDynamicFormulas -> { skippedDynamic++; layer }
                        else -> { updated++; layer.copy(fillColor = targetHex) }
                    }
                }
            }
            is PathLayer -> {
                if (!allows(layer) || !layer.maskMode.equals("none", true)) layer
                else if (strokeMode) {
                    val cur = layer.strokeColor
                    when {
                        cur.isNullOrBlank() || isTransparentOrBlank(cur) || layer.strokeWidth <= 0f -> layer
                        isDynamicExpr(cur) && skipDynamicFormulas -> { skippedDynamic++; layer }
                        else -> { updated++; layer.copy(strokeColor = targetHex) }
                    }
                } else {
                    val cur = layer.fillColor
                    when {
                        isTransparentOrBlank(cur) -> layer
                        isDynamicExpr(cur) && skipDynamicFormulas -> { skippedDynamic++; layer }
                        else -> { updated++; layer.copy(fillColor = targetHex) }
                    }
                }
            }
            is TextLayer -> {
                if (!allows(layer)) layer
                else if (strokeMode) {
                    val cur = layer.strokeColor
                    when {
                        cur.isNullOrBlank() || isTransparentOrBlank(cur) || layer.strokeWidth <= 0f -> layer
                        isDynamicExpr(cur) && skipDynamicFormulas -> { skippedDynamic++; layer }
                        else -> { updated++; layer.copy(strokeColor = targetHex) }
                    }
                } else {
                    val cur = layer.color
                    when {
                        isTransparentOrBlank(cur) -> layer
                        isDynamicExpr(cur) && skipDynamicFormulas -> { skippedDynamic++; layer }
                        else -> { updated++; layer.copy(color = targetHex) }
                    }
                }
            }
            is ImageLayer -> {
                if (!allows(layer) || strokeMode) layer
                else {
                    val cur = layer.tint
                    when {
                        cur.isNullOrBlank() -> layer
                        isDynamicExpr(cur) && skipDynamicFormulas -> { skippedDynamic++; layer }
                        else -> { updated++; layer.copy(tint = targetHex) }
                    }
                }
            }
        }

        val next = group.copy(children = group.children.map(::visit))
        return GroupRecolorResult(next, updated, skippedDynamic)
    }

    /** Builds shadow swatches strictly from pure black + translucent variants of active theme colors. */
    fun buildShadowSwatches(palette: ThemePaletteSwatches): List<BuilderSwatch> {
        val out = mutableListOf(
            BuilderSwatch("Soft Black", "#66000000"),
            BuilderSwatch("Deep Black", "#B3000000")
        )
        val seen = out.mapNotNull { it.hex?.uppercase(Locale.US) }.toMutableSet()
        val glowSeeds = palette.primary.take(3) + palette.contrast.take(1) + NEUTRAL_SWATCHES.take(1)
        for (swatch in glowSeeds) {
            val rgb = swatch.hex?.let(::sixDigitRgb) ?: continue
            val glow = "#88$rgb"
            if (seen.add(glow)) {
                out += BuilderSwatch("${swatch.label} Glow", glow)
            }
            if (out.size >= 7) break
        }
        return out
    }

    /** Builds progress track swatches strictly from theme surface/outline roles and translucent neutrals. */
    fun buildTrackSwatches(palette: ThemePaletteSwatches): List<BuilderSwatch> {
        val out = mutableListOf<BuilderSwatch>()
        val seen = mutableSetOf<String>()
        fun addUnique(label: String, hex: String) {
            val upper = hex.uppercase(Locale.US)
            if (seen.add(upper)) out += BuilderSwatch(label, upper)
        }
        for (role in listOf("highest", "high", "outline", "low")) {
            palette.theme.firstOrNull { it.label.equals(role, ignoreCase = true) }?.hex?.let { h ->
                sixDigitRgb(h)?.let { rgb ->
                    addUnique(role.replaceFirstChar { it.titlecase(Locale.US) }, "#FF$rgb")
                }
            }
        }
        val inkRgb = palette.theme.firstOrNull { it.label.equals("ink", ignoreCase = true) }?.hex?.let(::sixDigitRgb)
        if (inkRgb != null) {
            addUnique("Soft Ink", "#2E$inkRgb")
        }
        addUnique("Subtle Light", "#33FFFFFF")
        addUnique("Subtle Dark", "#28000000")
        return out.take(7)
    }

    private fun sixDigitRgb(raw: String): String? {
        val norm = normalizeSixOrEightHex(raw) ?: return null
        val body = norm.removePrefix("#").uppercase(Locale.US)
        return when (body.length) {
            6 -> body
            8 -> body.substring(2)
            else -> null
        }
    }

    /**
     * Swaps active <-> contrast M3 palette roles across every child layer (and updates root palette
     * metadata if flipping the whole widget) without flattening visual card/tile/text hierarchy.
     */
    fun buildContrastColorMap(palette: WidgetPaletteSpec?): Map<String, String> {
        if (palette == null || palette.active.isEmpty() || palette.contrast.isEmpty()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for ((role, activeHex) in palette.active) {
            val contrastHex = palette.contrast[role] ?: continue
            val normA = normalizeSixOrEightHex(activeHex) ?: continue
            val normC = normalizeSixOrEightHex(contrastHex) ?: continue
            if (!normA.equals(normC, ignoreCase = true)) {
                map[normA] = contrastHex.uppercase(Locale.US)
                map[normC] = activeHex.uppercase(Locale.US)
            }
        }
        return map
    }

    private fun remapHexInString(raw: String?, colorMap: Map<String, String>): String? {
        if (raw.isNullOrBlank() || colorMap.isEmpty()) return raw
        if (!isDynamicExpr(raw)) {
            val norm = normalizeSixOrEightHex(raw) ?: return raw
            val mapped = colorMap[norm] ?: return raw
            return matchAlphaFormat(raw, mapped)
        }
        // Replace #FFRRGGBB / #RRGGBB literals inside dynamic formulas like $if(nc(wifi)=1, #FF000000, #FFE8E8E8)$
        return HEX_LITERAL_REGEX.replace(raw) { match ->
            val norm = normalizeSixOrEightHex(match.value) ?: return@replace match.value
            val mapped = colorMap[norm] ?: return@replace match.value
            matchAlphaFormat(match.value, mapped)
        }
    }

    private fun matchAlphaFormat(original: String, mapped: String): String {
        val orig = original.trim()
        val dst = mapped.uppercase(Locale.US)
        if (orig.length == 9 && orig.startsWith("#FF", ignoreCase = true) && dst.length == 7) {
            return "#FF${dst.substring(1)}"
        }
        return dst
    }

    fun swapContrastOnPreset(preset: WidgetPreset): Pair<WidgetPreset, Int> {
        val meta = preset.palette ?: return preset to 0
        val colorMap = buildContrastColorMap(meta)
        if (colorMap.isEmpty()) return preset to 0
        var changes = 0
        fun remap(raw: String?): String? {
            val next = remapHexInString(raw, colorMap)
            if (next != raw) changes++
            return next
        }
        fun visit(layer: WidgetLayer): WidgetLayer = when (layer) {
            is GroupLayer -> layer.copy(
                tintColor = remap(layer.tintColor),
                sharedStrokeColor = remap(layer.sharedStrokeColor),
                children = layer.children.map(::visit)
            )
            is ShapeLayer -> layer.copy(
                fillColor = remap(layer.fillColor),
                strokeColor = remap(layer.strokeColor),
                trackColor = remap(layer.trackColor)
            )
            is PathLayer -> layer.copy(
                fillColor = remap(layer.fillColor),
                strokeColor = remap(layer.strokeColor)
            )
            is TextLayer -> layer.copy(
                color = remap(layer.color) ?: layer.color,
                strokeColor = remap(layer.strokeColor)
            )
            is ImageLayer -> layer.copy(
                tint = remap(layer.tint)
            )
        }
        val nextLayers = preset.layers.map(::visit)
        val nextPalette = meta.copy(active = meta.contrast, contrast = meta.active)
        return preset.copy(layers = nextLayers, palette = nextPalette) to changes
    }

    fun swapContrastOnGroup(group: GroupLayer, palette: WidgetPaletteSpec?): Pair<GroupLayer, Int> {
        val colorMap = buildContrastColorMap(palette)
        if (colorMap.isEmpty()) return group to 0
        var changes = 0
        fun remap(raw: String?): String? {
            val next = remapHexInString(raw, colorMap)
            if (next != raw) changes++
            return next
        }
        fun visit(layer: WidgetLayer): WidgetLayer = when (layer) {
            is GroupLayer -> layer.copy(
                tintColor = remap(layer.tintColor),
                sharedStrokeColor = remap(layer.sharedStrokeColor),
                children = layer.children.map(::visit)
            )
            is ShapeLayer -> layer.copy(
                fillColor = remap(layer.fillColor),
                strokeColor = remap(layer.strokeColor),
                trackColor = remap(layer.trackColor)
            )
            is PathLayer -> layer.copy(
                fillColor = remap(layer.fillColor),
                strokeColor = remap(layer.strokeColor)
            )
            is TextLayer -> layer.copy(
                color = remap(layer.color) ?: layer.color,
                strokeColor = remap(layer.strokeColor)
            )
            is ImageLayer -> layer.copy(
                tint = remap(layer.tint)
            )
        }
        return group.copy(
            tintColor = remap(group.tintColor),
            sharedStrokeColor = remap(group.sharedStrokeColor),
            children = group.children.map(::visit)
        ) to changes
    }

    /** Auto-expands top-level "Content" container groups by 1 level so functional sub-groups appear in 1 tap. */
    fun defaultExpandedGroupPaths(layers: List<WidgetLayer>): Set<List<Int>> {
        val expanded = mutableSetOf<List<Int>>()
        layers.forEachIndexed { idx, layer ->
            if (layer is GroupLayer && layer.children.any { it is GroupLayer }) {
                expanded.add(listOf(idx))
            }
        }
        return expanded
    }

    private val HEX_LITERAL_REGEX = Regex("""#[0-9A-Fa-f]{6}(?:[0-9A-Fa-f]{2})?\b""")
}
