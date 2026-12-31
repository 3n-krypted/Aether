package dev.aether.feature.widgets.schema

import dev.aether.feature.widgets.model.WidgetSlot
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

enum class WidgetCanvasPreset(
    val slot: WidgetSlot,
    val label: String,
    val width: Float,
    val height: Float,
    val subtitle: String
) {
    SLOT_2X1(WidgetSlot.SLOT_2X1, "2×1", 200f, 100f, "Compact"),
    SLOT_4X1(WidgetSlot.SLOT_4X1, "4×1", 400f, 100f, "Wide Bar"),
    SLOT_2X2(WidgetSlot.SLOT_2X2, "2×2", 200f, 200f, "Square"),
    SLOT_4X2(WidgetSlot.SLOT_4X2, "4×2", 400f, 190f, "Classic Card"),
    SLOT_4X4(WidgetSlot.SLOT_4X4, "4×4", 400f, 400f, "Dashboard")
}

enum class WidgetStarterTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultName: String
) {
    BLANK("blank", "Blank Canvas", "Transparent canvas", "Untitled Widget"),
    MINIMAL_CLOCK("minimal_clock", "Minimal Clock", "Adaptive time & date", "Minimal Clock"),
    LIVE_ANALOG_CLOCK("live_analog_clock", "Live Analog", "Ticking seconds hand", "Live Analog Clock"),
    MEDIA_DECK("media_deck", "Media Deck", "Art, progress & controls", "Media Deck"),
    SYSTEM_PILL("system_pill", "System Pill", "Battery, RAM & disk", "System Pill"),
    WEATHER("weather", "Weather", "Temp, condition & forecast", "Weather"),
    CALENDAR_AGENDA("calendar_agenda", "Calendar Agenda", "Next event & countdown", "Agenda"),
    QUICK_CONTROLS("quick_controls", "Quick Controls", "Wi-Fi, BT, data & torch", "Quick Controls")
}

object WidgetTemplates {

    // Static neutral dark palette (borderless M3 cards)
    private const val CARD_BG = "#FF161618"
    private const val SURFACE_CHIP = "#FF26262A"
    private const val SURFACE_BTN = "#FF26262A"
    private const val TRACK_COLOR = "#FF34343A"
    private const val DIAL_BG = "#FF1F1F23"
    private const val INK_PRIMARY = "#FFF2F2F4"
    private const val INK_SECONDARY = "#FFA0A0A8"
    private const val INK_MUTED = "#FF6E6E76"
    private const val INK_ON_ACCENT = "#FF161618"
    private const val DIVIDER_COLOR = "#FF2C2C32"
    private const val SECOND_ACCENT = "#FFEF5350"

    private const val ICON_PREV = "M6 6h2v12H6zm3.5 6l8.5 6V6z"
    private const val ICON_NEXT = "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"
    private const val ICON_PLAY = "M8 5v14l11-7z"
    private const val ICON_PAUSE = "M6 19h4V5H6v14zm8-14v14h4V5h-4z"
    private const val ICON_MUSIC = "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z"
    private const val ICON_CLOUD = "M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96z"
    private const val ICON_REFRESH = "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z"
    private const val ICON_WIFI = "M12 16.4 C11.01 16.4 10.2 17.21 10.2 18.2 S11.01 20 12 20 S13.8 19.19 13.8 18.2 S12.99 16.4 12 16.4 Z M7.62 14.62 A6.2 6.2 0 0 1 16.38 14.62 L14.97 16.03 A4.2 4.2 0 0 0 9.03 16.03 Z M4.65 11.65 A10.4 10.4 0 0 1 19.35 11.65 L17.94 13.06 A8.4 8.4 0 0 0 6.06 13.06 Z M1.68 8.68 A14.6 14.6 0 0 1 22.32 8.68 L20.91 10.09 A12.6 12.6 0 0 0 3.09 10.09 Z"
    private const val ICON_BLUETOOTH = "M17.71 7.71L12 2h-1v7.59L6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 11 14.41V22h1l5.71-5.71-4.3-4.29 4.3-4.29zM13 5.83l1.88 1.88L13 9.59V5.83zm1.88 10.46L13 18.17v-3.76l1.88 1.88z"
    private const val ICON_DATA = "M16 17.01V10h-2v7.01h-3L15 21l4-3.99h-3zM9 3L5 6.99h3V14h2V6.99h3L9 3z"
    private const val ICON_TORCH = "M6 2h12v3H6V2zm0 5l2 3v12h8V10l2-3H6zm6 8.5c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5z"
    private const val ICON_DND = "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm5 11H7v-2h10v2z"
    private const val ICON_MOON = "M12 3 A9 9 0 1 0 21 12 A7 7 0 0 1 12 3 Z"

    private const val VISIBLE_PLAYING = "\$if(mi(state)=PLAYING, 1, 0)\$"
    private const val VISIBLE_NOT_PLAYING = "\$if(mi(state)=PLAYING, 0, 1)\$"
    private const val VISIBLE_CAL2 = "\$if(ci(title, 1)!=\"\", 1, 0)\$"
    private const val VISIBLE_CAL3 = "\$if(ci(title, 2)!=\"\", 1, 0)\$"
    private const val ALARM_OR_STATUS = "\$if(si(alarmt)!=\"\", si(alarmt), bi(status))\$"

    fun buildPreset(
        template: WidgetStarterTemplate,
        canvasPreset: WidgetCanvasPreset,
        customName: String = ""
    ): WidgetPreset {
        val cleanName = customName.trim().ifBlank { template.defaultName }
        val slug = cleanName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { template.id }

        val w = canvasPreset.width
        val h = canvasPreset.height
        val corner = when (canvasPreset) {
            WidgetCanvasPreset.SLOT_2X1, WidgetCanvasPreset.SLOT_4X1 -> 24f
            WidgetCanvasPreset.SLOT_4X4 -> 28f
            else -> 26f
        }

        val canvas = CanvasSpec(
            width = w,
            height = h,
            cornerRadius = corner,
            backgroundColor = "#00000000"
        )

        val backdrop = ShapeLayer(
            shape = "rect",
            x = 0f,
            y = 0f,
            width = w,
            height = h,
            cornerRadius = corner,
            fillColor = CARD_BG
        )

        val rawPreset = when (template) {
            WidgetStarterTemplate.BLANK -> WidgetPreset(
                schemaVersion = 2,
                id = slug,
                name = cleanName,
                author = "Aether Studio",
                canvas = canvas,
                layers = emptyList(),
                touchZones = emptyList()
            )

            WidgetStarterTemplate.MINIMAL_CLOCK -> buildMinimalClock(
                id = slug,
                name = cleanName,
                canvas = canvas,
                backdrop = backdrop,
                preset = canvasPreset
            )

            WidgetStarterTemplate.LIVE_ANALOG_CLOCK -> buildLiveAnalogClock(
                id = slug,
                name = cleanName,
                canvas = canvas,
                backdrop = backdrop,
                preset = canvasPreset
            )

            WidgetStarterTemplate.MEDIA_DECK -> buildMediaDeck(
                id = slug,
                name = cleanName,
                canvas = canvas,
                backdrop = backdrop,
                preset = canvasPreset
            )

            WidgetStarterTemplate.SYSTEM_PILL -> buildSystemPill(
                id = slug,
                name = cleanName,
                canvas = canvas,
                backdrop = backdrop,
                preset = canvasPreset
            )

            WidgetStarterTemplate.WEATHER -> buildWeather(
                id = slug,
                name = cleanName,
                canvas = canvas,
                backdrop = backdrop,
                preset = canvasPreset
            )

            WidgetStarterTemplate.CALENDAR_AGENDA -> buildCalendarAgenda(
                id = slug,
                name = cleanName,
                canvas = canvas,
                backdrop = backdrop,
                preset = canvasPreset
            )

            WidgetStarterTemplate.QUICK_CONTROLS -> buildQuickControls(
                id = slug,
                name = cleanName,
                canvas = canvas,
                backdrop = backdrop,
                preset = canvasPreset
            )
        }
        return rawPreset.copy(
            palette = NEUTRAL_DARK_PALETTE,
            layers = organizeTemplateLayers(rawPreset.layers, rawPreset.canvas)
        )
    }

    private val NEUTRAL_DARK_PALETTE = WidgetPaletteSpec(
        name = "Neutral Dark",
        active = mapOf(
            "lowest" to "#FF121214",
            "low" to CARD_BG,
            "base" to DIAL_BG,
            "high" to SURFACE_CHIP,
            "highest" to TRACK_COLOR,
            "ink" to INK_PRIMARY,
            "muted" to INK_SECONDARY,
            "outline" to INK_MUTED,
            "primary" to INK_PRIMARY,
            "on_pri" to INK_ON_ACCENT
        ),
        contrast = mapOf(
            "lowest" to "#FFFFFFFF",
            "low" to "#FFF5F5F7",
            "base" to "#FFEEEEF2",
            "high" to "#FFE4E4E8",
            "highest" to "#FFD4D4DA",
            "ink" to "#FF161618",
            "muted" to "#FF5E5E66",
            "outline" to "#FF8A8A94",
            "primary" to "#FF161618",
            "on_pri" to "#FFF5F5F7"
        )
    )

    private val TEMPLATE_CAT_Z_ORDER = mapOf(
        "Tiles & Shapes" to 0,
        "Media Art" to 1,
        "Meters & Bars" to 2,
        "Clock Digits" to 3,
        "Accent & Dots" to 4,
        "Controls & Toggles" to 5,
        "Icons" to 6,
        "Date & Labels" to 7
    )

    private fun isFullBleedRectBackdrop(layer: WidgetLayer, cw: Float, ch: Float): Boolean {
        if (layer !is ShapeLayer || !layer.shape.equals("rect", true)) return false
        if (!layer.maskMode.equals("none", true) || layer.strokeWidth > 0f) return false
        return layer.x <= 4f && layer.y <= 4f && layer.width >= cw - 8f && layer.height >= ch - 8f
    }

    private fun splitAtomicUnits(layers: List<WidgetLayer>): List<List<WidgetLayer>> {
        val units = mutableListOf<List<WidgetLayer>>()
        var i = 0
        while (i < layers.size) {
            val cur = layers[i]
            val maskMode = when (cur) {
                is ShapeLayer -> cur.maskMode
                is PathLayer -> cur.maskMode
                else -> "none"
            }
            if (maskMode.equals("clip_next", true) && i + 1 < layers.size) {
                units += listOf(cur, layers[i + 1])
                i += 2
            } else {
                units += listOf(cur)
                i += 1
            }
        }
        return units
    }

    private fun classifyTemplateUnit(unit: List<WidgetLayer>): String {
        if (unit.any { it is ImageLayer }) return "Media Art"
        val hasToggleFormula = unit.any { layer ->
            val texts = when (layer) {
                is ShapeLayer -> listOf(layer.fillColor.orEmpty(), layer.strokeColor.orEmpty(), layer.visibleWhen.orEmpty())
                is PathLayer -> listOf(layer.fillColor.orEmpty(), layer.strokeColor.orEmpty(), layer.visibleWhen.orEmpty())
                is TextLayer -> listOf(layer.text, layer.color, layer.visibleWhen.orEmpty())
                else -> emptyList()
            }
            texts.any { it.contains("nc(") || it.contains("si(ringer)") || it.contains("bi(charging)") }
        }
        if (hasToggleFormula) return "Controls & Toggles"
        if (unit.any { it is ShapeLayer && (it.shape.equals("bar", true) || it.shape.equals("arc", true)) }) {
            return "Meters & Bars"
        }
        if (unit.any { it is PathLayer }) return "Icons"
        if (unit.any { it is TextLayer }) return "Date & Labels"
        return "Tiles & Shapes"
    }

    private fun unitBounds(unit: List<WidgetLayer>): FloatArray {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (l in unit) {
            if (l.x < minX) minX = l.x
            if (l.y < minY) minY = l.y
            if (l.x + l.width > maxX) maxX = l.x + l.width
            if (l.y + l.height > maxY) maxY = l.y + l.height
        }
        return floatArrayOf(minX, minY, maxX, maxY)
    }

    private fun boxesOverlap(a: FloatArray, b: FloatArray): Boolean =
        a[0] < b[2] - 0.5f && a[2] > b[0] + 0.5f && a[1] < b[3] - 0.5f && a[3] > b[1] + 0.5f

    private fun mutuallyExclusiveVisibility(a: List<WidgetLayer>, b: List<WidgetLayer>): Boolean {
        if (a.size != 1 || b.size != 1) return false
        val va = a[0].visibleWhen?.replace(" ", "").orEmpty()
        val vb = b[0].visibleWhen?.replace(" ", "").orEmpty()
        if (va.isEmpty() || vb.isEmpty()) return false
        val regex = Regex("^\\\$if\\(([^,]+),([01]),([01])\\)\\\$")
        val ma = regex.matchEntire(va) ?: return false
        val mb = regex.matchEntire(vb) ?: return false
        return ma.groupValues[1] == mb.groupValues[1] &&
            ma.groupValues[2] != mb.groupValues[2] &&
            ma.groupValues[3] != mb.groupValues[3]
    }

    private fun isOrderSafe(
        ordered: List<Triple<Int, String, List<WidgetLayer>>>,
        bounds: Map<Int, FloatArray>
    ): Boolean {
        for (i in ordered.indices) {
            val (oi, _, ui) = ordered[i]
            val bi = bounds.getValue(oi)
            for (j in i + 1 until ordered.size) {
                val (oj, _, uj) = ordered[j]
                val bj = bounds.getValue(oj)
                if (oi > oj && boxesOverlap(bi, bj) && !mutuallyExclusiveVisibility(ui, uj)) {
                    return false
                }
            }
        }
        return true
    }

    private fun makeFreeGroup(name: String, cw: Float, ch: Float, children: List<WidgetLayer>) = GroupLayer(
        name = name,
        x = 0f,
        y = 0f,
        width = cw,
        height = ch,
        layoutMode = "free",
        children = children
    )

    internal fun organizeTemplateLayers(layers: List<WidgetLayer>, canvas: CanvasSpec): List<WidgetLayer> {
        if (layers.isEmpty() || layers.any { it is GroupLayer }) return layers
        val cw = canvas.width
        val ch = canvas.height
        val backdrop = if (isFullBleedRectBackdrop(layers[0], cw, ch)) listOf(layers[0]) else emptyList()
        val body = if (backdrop.isNotEmpty()) layers.drop(1) else layers
        if (body.isEmpty()) return layers

        val units = splitAtomicUnits(body)
        val indexed = units.mapIndexed { idx, unit -> Triple(idx, classifyTemplateUnit(unit), unit) }
        val bounds = indexed.associate { (idx, _, unit) -> idx to unitBounds(unit) }

        val zCats = indexed.map { it.second }.distinct().sortedBy { TEMPLATE_CAT_Z_ORDER[it] ?: 50 }
        val zOrdered = zCats.flatMap { cat -> indexed.filter { it.second == cat } }

        val seenCats = indexed.map { it.second }.distinct()
        val seenOrdered = seenCats.flatMap { cat -> indexed.filter { it.second == cat } }

        val safeMerged = when {
            isOrderSafe(zOrdered, bounds) -> zOrdered
            isOrderSafe(seenOrdered, bounds) -> seenOrdered
            else -> null
        }

        val subgroups = mutableListOf<WidgetLayer>()
        if (safeMerged != null) {
            val buckets = linkedMapOf<String, MutableList<WidgetLayer>>()
            for ((_, cat, unit) in safeMerged) {
                buckets.getOrPut(cat) { mutableListOf() }.addAll(unit)
            }
            for ((cat, items) in buckets) {
                subgroups += makeFreeGroup(cat, cw, ch, items)
            }
        } else {
            var curCat: String? = null
            val curItems = mutableListOf<WidgetLayer>()
            val runCounts = mutableMapOf<String, Int>()
            fun flush() {
                val c = curCat ?: return
                if (curItems.isEmpty()) return
                val nextCount = (runCounts[c] ?: 0) + 1
                runCounts[c] = nextCount
                val label = if (nextCount == 1) c else "$c $nextCount"
                subgroups += makeFreeGroup(label, cw, ch, curItems.toList())
                curItems.clear()
            }
            for ((_, cat, unit) in indexed) {
                if (cat != curCat) {
                    flush()
                    curCat = cat
                }
                curItems.addAll(unit)
            }
            flush()
        }

        return if (subgroups.size == 1) {
            backdrop + subgroups
        } else {
            backdrop + listOf(makeFreeGroup("Content", cw, ch, subgroups))
        }
    }

    private fun buildMinimalClock(
        id: String,
        name: String,
        canvas: CanvasSpec,
        backdrop: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(backdrop)

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                layers += TextLayer(
                    x = 16f,
                    y = 14f,
                    width = w - 32f,
                    height = 18f,
                    text = "{{day_short}} · {{month_short}} {{day_num}}",
                    fontSize = 11f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.14f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 12f,
                    y = 32f,
                    width = w - 24f,
                    height = 54f,
                    text = "{{time:HH:mm}}",
                    fontSize = 42f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = -0.03f
                )
            }

            WidgetCanvasPreset.SLOT_4X1 -> {
                layers += TextLayer(
                    x = 24f,
                    y = 18f,
                    width = 180f,
                    height = 64f,
                    text = "{{time:HH:mm}}",
                    fontSize = 48f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.03f
                )
                layers += TextLayer(
                    x = 212f,
                    y = 26f,
                    width = 164f,
                    height = 22f,
                    text = "{{day_short}} · {{month_short}} {{day_num}}",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "right",
                    verticalAlign = "center",
                    letterSpacing = 0.12f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 212f,
                    y = 50f,
                    width = 164f,
                    height = 20f,
                    text = "BAT {{battery}}%  ·  $ALARM_OR_STATUS",
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "right",
                    verticalAlign = "center",
                    letterSpacing = 0.08f
                )
            }

            WidgetCanvasPreset.SLOT_2X2 -> {
                layers += TextLayer(
                    x = 18f,
                    y = 30f,
                    width = w - 36f,
                    height = 20f,
                    text = "{{day_short}} · {{month_short}} {{day_num}}",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.16f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 14f,
                    y = 58f,
                    width = w - 28f,
                    height = 78f,
                    text = "{{time:HH:mm}}",
                    fontSize = 54f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = -0.04f
                )
                layers += ShapeLayer(
                    shape = "rect",
                    x = 64f,
                    y = 146f,
                    width = 72f,
                    height = 1.5f,
                    cornerRadius = 1f,
                    fillColor = DIVIDER_COLOR
                )
                layers += TextLayer(
                    x = 18f,
                    y = 156f,
                    width = w - 36f,
                    height = 20f,
                    text = "{{battery}}%  ·  $ALARM_OR_STATUS",
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.06f
                )
            }

            WidgetCanvasPreset.SLOT_4X2 -> {
                layers += TextLayer(
                    x = 26f,
                    y = 26f,
                    width = w - 52f,
                    height = 22f,
                    text = "{{day_short}} · {{month_short}} {{day_num}}",
                    fontSize = 13f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.18f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 24f,
                    y = 50f,
                    width = w - 48f,
                    height = 92f,
                    text = "{{time:HH:mm}}",
                    fontSize = 76f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = -0.04f
                )
                layers += TextLayer(
                    x = 26f,
                    y = 146f,
                    width = w - 52f,
                    height = 20f,
                    text = "BAT {{battery}}%  ·  $ALARM_OR_STATUS",
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.10f
                )
            }

            WidgetCanvasPreset.SLOT_4X4 -> {
                layers += TextLayer(
                    x = 32f,
                    y = 56f,
                    width = w - 64f,
                    height = 24f,
                    text = "{{day_of_week}}",
                    fontSize = 14f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.22f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 24f,
                    y = 92f,
                    width = w - 48f,
                    height = 128f,
                    text = "{{time:HH:mm}}",
                    fontSize = 104f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = -0.04f
                )
                layers += TextLayer(
                    x = 32f,
                    y = 224f,
                    width = w - 64f,
                    height = 28f,
                    text = "{{date:MMMM d, yyyy}}",
                    fontSize = 16f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.04f
                )
                layers += ShapeLayer(
                    shape = "rect",
                    x = 120f,
                    y = 282f,
                    width = 160f,
                    height = 1.5f,
                    cornerRadius = 1f,
                    fillColor = DIVIDER_COLOR
                )
                layers += TextLayer(
                    x = 32f,
                    y = 310f,
                    width = w - 64f,
                    height = 24f,
                    text = "BAT {{battery}}%  ·  $ALARM_OR_STATUS  ·  {{ram_used}} RAM",
                    fontSize = 12f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.08f
                )
            }
        }

        return WidgetPreset(
            schemaVersion = 2,
            id = id,
            name = name,
            author = "Aether Studio",
            canvas = canvas,
            layers = layers,
            touchZones = listOf(
                TouchZone(
                    id = "open_clock",
                    x = 0f,
                    y = 0f,
                    width = w,
                    height = h,
                    action = OpenUriAction("aether://clock")
                )
            )
        )
    }

    private fun buildAnalogDialLayers(
        cx: Float,
        cy: Float,
        diameter: Float,
        cardinalOnly: Boolean
    ): List<WidgetLayer> {
        val r = diameter * 0.5f
        val list = mutableListOf<WidgetLayer>()
        list += ShapeLayer(
            shape = "circle",
            x = cx - r,
            y = cy - r,
            width = diameter,
            height = diameter,
            fillColor = DIAL_BG
        )

        val tickCount = if (cardinalOnly) 4 else 12
        val stepDeg = 360f / tickCount
        for (i in 0 until tickCount) {
            val deg = i * stepDeg
            val isCardinal = if (cardinalOnly) true else (i % 3 == 0)
            val rad = Math.toRadians((deg - 90f).toDouble())
            val tickLen = if (isCardinal) diameter * 0.095f else diameter * 0.055f
            val tickW = if (isCardinal) (diameter * 0.022f).coerceAtLeast(1.8f) else (diameter * 0.014f).coerceAtLeast(1.2f)
            val dist = r - diameter * 0.08f - tickLen * 0.5f
            val tx = cx + (cos(rad) * dist).toFloat()
            val ty = cy + (sin(rad) * dist).toFloat()
            list += ShapeLayer(
                shape = "pill",
                x = tx - tickW * 0.5f,
                y = ty - tickLen * 0.5f,
                width = tickW,
                height = tickLen,
                fillColor = if (isCardinal) INK_PRIMARY else INK_MUTED,
                rotation = deg.toString(),
                pivotX = 0.5f,
                pivotY = 0.5f
            )
        }

        val hourW = (diameter * 0.044f).coerceAtLeast(3f)
        val hourLen = r * 0.50f
        list += ShapeLayer(
            shape = "pill",
            x = cx - hourW * 0.5f,
            y = cy - hourLen,
            width = hourW,
            height = hourLen,
            fillColor = INK_PRIMARY,
            rotation = "{{hour_angle}}",
            pivotX = 0.5f,
            pivotY = 1f
        )

        val minW = (diameter * 0.030f).coerceAtLeast(2.2f)
        val minLen = r * 0.72f
        list += ShapeLayer(
            shape = "pill",
            x = cx - minW * 0.5f,
            y = cy - minLen,
            width = minW,
            height = minLen,
            fillColor = INK_PRIMARY,
            rotation = "{{minute_angle}}",
            pivotX = 0.5f,
            pivotY = 1f
        )

        val secW = (diameter * 0.015f).coerceAtLeast(1.3f)
        val secTotal = r * 0.96f
        val secPivotY = 0.80f
        list += ShapeLayer(
            shape = "pill",
            x = cx - secW * 0.5f,
            y = cy - secTotal * secPivotY,
            width = secW,
            height = secTotal,
            fillColor = SECOND_ACCENT,
            rotation = "{{second_angle}}",
            pivotX = 0.5f,
            pivotY = secPivotY
        )

        val capD = (diameter * 0.068f).coerceAtLeast(5f)
        list += ShapeLayer(
            shape = "circle",
            x = cx - capD * 0.5f,
            y = cy - capD * 0.5f,
            width = capD,
            height = capD,
            fillColor = SECOND_ACCENT
        )
        val innerCapD = capD * 0.44f
        list += ShapeLayer(
            shape = "circle",
            x = cx - innerCapD * 0.5f,
            y = cy - innerCapD * 0.5f,
            width = innerCapD,
            height = innerCapD,
            fillColor = DIAL_BG
        )
        return list
    }

    private fun buildLiveAnalogClock(
        id: String,
        name: String,
        canvas: CanvasSpec,
        backdrop: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(backdrop)

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                layers += buildAnalogDialLayers(cx = 50f, cy = 50f, diameter = 72f, cardinalOnly = true)
                layers += TextLayer(
                    x = 96f,
                    y = 24f,
                    width = 90f,
                    height = 24f,
                    text = "{{time:HH:mm:ss}}",
                    fontSize = 18f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.02f
                )
                layers += TextLayer(
                    x = 96f,
                    y = 50f,
                    width = 90f,
                    height = 18f,
                    text = "{{day_short}} {{day_num}}",
                    fontSize = 11f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.10f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 96f,
                    y = 68f,
                    width = 90f,
                    height = 16f,
                    text = "BAT {{battery}}%",
                    fontSize = 10f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center"
                )
            }

            WidgetCanvasPreset.SLOT_4X1 -> {
                layers += buildAnalogDialLayers(cx = 54f, cy = 50f, diameter = 74f, cardinalOnly = true)
                layers += TextLayer(
                    x = 106f,
                    y = 22f,
                    width = 166f,
                    height = 38f,
                    text = "{{time:HH:mm:ss}}",
                    fontSize = 30f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.03f
                )
                layers += TextLayer(
                    x = 106f,
                    y = 60f,
                    width = 166f,
                    height = 18f,
                    text = "{{day_short}} · {{month_short}} {{day_num}}",
                    fontSize = 11.5f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.12f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 278f,
                    y = 30f,
                    width = 98f,
                    height = 20f,
                    text = "BAT {{battery}}%",
                    fontSize = 13f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "right",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 278f,
                    y = 52f,
                    width = 98f,
                    height = 18f,
                    text = ALARM_OR_STATUS,
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "right",
                    verticalAlign = "center"
                )
            }

            WidgetCanvasPreset.SLOT_2X2 -> {
                layers += buildAnalogDialLayers(cx = 100f, cy = 94f, diameter = 148f, cardinalOnly = false)
                layers += ShapeLayer(
                    shape = "pill",
                    x = 64f,
                    y = 172f,
                    width = 72f,
                    height = 18f,
                    fillColor = SURFACE_CHIP
                )
                layers += TextLayer(
                    x = 64f,
                    y = 172f,
                    width = 72f,
                    height = 18f,
                    text = "{{day_short}} {{day_num}}",
                    fontSize = 9.5f,
                    fontWeight = "bold",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.10f,
                    uppercase = true
                )
            }

            WidgetCanvasPreset.SLOT_4X2 -> {
                layers += buildAnalogDialLayers(cx = 98f, cy = 95f, diameter = 152f, cardinalOnly = false)
                layers += TextLayer(
                    x = 196f,
                    y = 38f,
                    width = 180f,
                    height = 20f,
                    text = "{{day_short}} · {{month_short}} {{day_num}}",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 196f,
                    y = 66f,
                    width = 180f,
                    height = 54f,
                    text = "{{time:HH:mm:ss}}",
                    fontSize = 36f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.03f
                )
                layers += ShapeLayer(
                    shape = "rect",
                    x = 196f,
                    y = 128f,
                    width = 48f,
                    height = 2f,
                    cornerRadius = 1f,
                    fillColor = SECOND_ACCENT
                )
                layers += TextLayer(
                    x = 196f,
                    y = 138f,
                    width = 180f,
                    height = 20f,
                    text = "BAT {{battery}}%  ·  $ALARM_OR_STATUS",
                    fontSize = 11.5f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.06f
                )
            }

            WidgetCanvasPreset.SLOT_4X4 -> {
                layers += buildAnalogDialLayers(cx = 200f, cy = 166f, diameter = 264f, cardinalOnly = false)
                layers += ShapeLayer(
                    shape = "pill",
                    x = 36f,
                    y = 326f,
                    width = 328f,
                    height = 44f,
                    fillColor = SURFACE_CHIP
                )
                layers += TextLayer(
                    x = 56f,
                    y = 326f,
                    width = 148f,
                    height = 44f,
                    text = "{{day_short}} · {{month_short}} {{day_num}}",
                    fontSize = 12.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.12f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 204f,
                    y = 326f,
                    width = 140f,
                    height = 44f,
                    text = "{{time:HH:mm:ss}}  ·  {{battery}}%",
                    fontSize = 12.5f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "right",
                    verticalAlign = "center"
                )
            }
        }

        return WidgetPreset(
            schemaVersion = 2,
            id = id,
            name = name,
            author = "Aether Studio",
            canvas = canvas,
            layers = layers,
            touchZones = listOf(
                TouchZone(
                    id = "open_clock",
                    x = 0f,
                    y = 0f,
                    width = w,
                    height = h,
                    action = OpenUriAction("aether://clock")
                )
            )
        )
    }

    private fun buildPlayPauseVectorLayers(
        btnX: Float,
        btnY: Float,
        btnSize: Float,
        iconSize: Float
    ): List<WidgetLayer> {
        val ix = btnX + (btnSize - iconSize) * 0.5f
        val iy = btnY + (btnSize - iconSize) * 0.5f
        return listOf(
            ShapeLayer(
                shape = "circle",
                x = btnX,
                y = btnY,
                width = btnSize,
                height = btnSize,
                fillColor = INK_PRIMARY
            ),
            PathLayer(
                x = ix + iconSize * 0.05f,
                y = iy,
                width = iconSize,
                height = iconSize,
                viewportWidth = 24f,
                viewportHeight = 24f,
                pathData = ICON_PLAY,
                fillColor = INK_ON_ACCENT,
                visibleWhen = VISIBLE_NOT_PLAYING
            ),
            PathLayer(
                x = ix,
                y = iy,
                width = iconSize,
                height = iconSize,
                viewportWidth = 24f,
                viewportHeight = 24f,
                pathData = ICON_PAUSE,
                fillColor = INK_ON_ACCENT,
                visibleWhen = VISIBLE_PLAYING
            )
        )
    }

    private fun buildMediaDeck(
        id: String,
        name: String,
        canvas: CanvasSpec,
        backdrop: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(backdrop)
        val zones = mutableListOf<TouchZone>()

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                layers += ShapeLayer(
                    shape = "rect",
                    x = 12f,
                    y = 14f,
                    width = 72f,
                    height = 72f,
                    cornerRadius = 16f,
                    fillColor = SURFACE_CHIP
                )
                layers += PathLayer(
                    x = 34f,
                    y = 36f,
                    width = 28f,
                    height = 28f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_MUSIC,
                    fillColor = INK_MUTED
                )
                layers += ImageLayer(
                    x = 12f,
                    y = 14f,
                    width = 72f,
                    height = 72f,
                    src = "{{media_art}}",
                    scaleType = "crop",
                    cornerRadius = 16f
                )
                layers += TextLayer(
                    x = 94f,
                    y = 14f,
                    width = 94f,
                    height = 20f,
                    text = "{{media_title}}",
                    fontSize = 13f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 94f,
                    y = 33f,
                    width = 94f,
                    height = 16f,
                    text = "{{media_artist}}",
                    fontSize = 10.5f,
                    fontWeight = "normal",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 94f,
                    y = 51f,
                    width = 92f,
                    height = 3f,
                    cornerRadius = 1.5f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{media_pct}}"
                )
                layers += buildPlayPauseVectorLayers(btnX = 104f, btnY = 58f, btnSize = 30f, iconSize = 16f)
                layers += ShapeLayer(
                    shape = "circle",
                    x = 144f,
                    y = 58f,
                    width = 30f,
                    height = 30f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 151f,
                    y = 65f,
                    width = 16f,
                    height = 16f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_NEXT,
                    fillColor = INK_PRIMARY
                )
                zones += TouchZone("open_media", 0f, 0f, 198f, 52f, OpenMediaAppAction)
                zones += TouchZone("open_media_art", 0f, 52f, 94f, 48f, OpenMediaAppAction)
                zones += TouchZone("play_pause", 96f, 54f, 44f, 44f, MediaPlayPauseAction)
                zones += TouchZone("next", 142f, 54f, 46f, 44f, MediaNextAction)
            }

            WidgetCanvasPreset.SLOT_4X1 -> {
                layers += ShapeLayer(
                    shape = "rect",
                    x = 14f,
                    y = 14f,
                    width = 72f,
                    height = 72f,
                    cornerRadius = 16f,
                    fillColor = SURFACE_CHIP
                )
                layers += PathLayer(
                    x = 36f,
                    y = 36f,
                    width = 28f,
                    height = 28f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_MUSIC,
                    fillColor = INK_MUTED
                )
                layers += ImageLayer(
                    x = 14f,
                    y = 14f,
                    width = 72f,
                    height = 72f,
                    src = "{{media_art}}",
                    scaleType = "crop",
                    cornerRadius = 16f
                )
                layers += TextLayer(
                    x = 98f,
                    y = 18f,
                    width = 156f,
                    height = 24f,
                    text = "{{media_title}}",
                    fontSize = 15f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 98f,
                    y = 43f,
                    width = 156f,
                    height = 18f,
                    text = "{{media_artist}}",
                    fontSize = 12f,
                    fontWeight = "normal",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 98f,
                    y = 67f,
                    width = 150f,
                    height = 3.5f,
                    cornerRadius = 2f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{media_pct}}"
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 262f,
                    y = 32f,
                    width = 36f,
                    height = 36f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 271f,
                    y = 41f,
                    width = 18f,
                    height = 18f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_PREV,
                    fillColor = INK_PRIMARY
                )
                layers += buildPlayPauseVectorLayers(btnX = 304f, btnY = 29f, btnSize = 42f, iconSize = 20f)
                layers += ShapeLayer(
                    shape = "circle",
                    x = 352f,
                    y = 32f,
                    width = 36f,
                    height = 36f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 361f,
                    y = 41f,
                    width = 18f,
                    height = 18f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_NEXT,
                    fillColor = INK_PRIMARY
                )
                zones += TouchZone("open_media", 0f, 0f, 256f, 100f, OpenMediaAppAction)
                zones += TouchZone("prev", 256f, 20f, 46f, 60f, MediaPrevAction)
                zones += TouchZone("play_pause", 302f, 20f, 48f, 60f, MediaPlayPauseAction)
                zones += TouchZone("next", 350f, 20f, 48f, 60f, MediaNextAction)
            }

            WidgetCanvasPreset.SLOT_2X2 -> {
                layers += ShapeLayer(
                    shape = "rect",
                    x = 16f,
                    y = 14f,
                    width = 60f,
                    height = 60f,
                    cornerRadius = 15f,
                    fillColor = SURFACE_CHIP
                )
                layers += PathLayer(
                    x = 34f,
                    y = 32f,
                    width = 24f,
                    height = 24f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_MUSIC,
                    fillColor = INK_MUTED
                )
                layers += ImageLayer(
                    x = 16f,
                    y = 14f,
                    width = 60f,
                    height = 60f,
                    src = "{{media_art}}",
                    scaleType = "crop",
                    cornerRadius = 15f
                )
                layers += TextLayer(
                    x = 86f,
                    y = 24f,
                    width = 98f,
                    height = 16f,
                    text = "{{media_state}}",
                    fontSize = 9.5f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 86f,
                    y = 42f,
                    width = 98f,
                    height = 16f,
                    text = "{{media_pos}} / {{media_dur}}",
                    fontSize = 10f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 16f,
                    y = 82f,
                    width = w - 32f,
                    height = 24f,
                    text = "{{media_title}}",
                    fontSize = 14.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 16f,
                    y = 106f,
                    width = w - 32f,
                    height = 18f,
                    text = "{{media_artist}}",
                    fontSize = 11.5f,
                    fontWeight = "normal",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 16f,
                    y = 130f,
                    width = w - 32f,
                    height = 4f,
                    cornerRadius = 2f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{media_pct}}"
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 24f,
                    y = 146f,
                    width = 38f,
                    height = 38f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 34f,
                    y = 156f,
                    width = 18f,
                    height = 18f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_PREV,
                    fillColor = INK_PRIMARY
                )
                layers += buildPlayPauseVectorLayers(btnX = 78f, btnY = 143f, btnSize = 44f, iconSize = 21f)
                layers += ShapeLayer(
                    shape = "circle",
                    x = 138f,
                    y = 146f,
                    width = 38f,
                    height = 38f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 148f,
                    y = 156f,
                    width = 18f,
                    height = 18f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_NEXT,
                    fillColor = INK_PRIMARY
                )
                zones += TouchZone("open_media", 0f, 0f, w, 134f, OpenMediaAppAction)
                zones += TouchZone("prev", 14f, 138f, 54f, 56f, MediaPrevAction)
                zones += TouchZone("play_pause", 72f, 136f, 56f, 58f, MediaPlayPauseAction)
                zones += TouchZone("next", 132f, 138f, 54f, 56f, MediaNextAction)
            }

            WidgetCanvasPreset.SLOT_4X2 -> {
                layers += ShapeLayer(
                    shape = "rect",
                    x = 18f,
                    y = 19f,
                    width = 152f,
                    height = 152f,
                    cornerRadius = 18f,
                    fillColor = SURFACE_CHIP
                )
                layers += PathLayer(
                    x = 72f,
                    y = 73f,
                    width = 44f,
                    height = 44f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_MUSIC,
                    fillColor = INK_MUTED
                )
                layers += ImageLayer(
                    x = 18f,
                    y = 19f,
                    width = 152f,
                    height = 152f,
                    src = "{{media_art}}",
                    scaleType = "crop",
                    cornerRadius = 18f
                )
                layers += TextLayer(
                    x = 186f,
                    y = 18f,
                    width = 192f,
                    height = 16f,
                    text = "{{media_state}}",
                    fontSize = 10f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.16f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 186f,
                    y = 36f,
                    width = 192f,
                    height = 28f,
                    text = "{{media_title}}",
                    fontSize = 17.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 186f,
                    y = 63f,
                    width = 192f,
                    height = 18f,
                    text = "{{media_artist}}",
                    fontSize = 12.5f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 186f,
                    y = 80f,
                    width = 192f,
                    height = 16f,
                    text = "{{media_album}}",
                    fontSize = 10.5f,
                    fontWeight = "normal",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1,
                    visibleWhen = "\$if(mi(album)!=\"\", 1, 0)\$"
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 186f,
                    y = 103f,
                    width = 192f,
                    height = 4f,
                    cornerRadius = 2f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{media_pct}}"
                )
                layers += TextLayer(
                    x = 186f,
                    y = 109f,
                    width = 90f,
                    height = 14f,
                    text = "{{media_pos}}",
                    fontSize = 9.5f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 288f,
                    y = 109f,
                    width = 90f,
                    height = 14f,
                    text = "{{media_dur}}",
                    fontSize = 9.5f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "right",
                    verticalAlign = "center"
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 194f,
                    y = 130f,
                    width = 40f,
                    height = 40f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 204f,
                    y = 140f,
                    width = 20f,
                    height = 20f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_PREV,
                    fillColor = INK_PRIMARY
                )
                layers += buildPlayPauseVectorLayers(btnX = 252f, btnY = 125f, btnSize = 50f, iconSize = 23f)
                layers += ShapeLayer(
                    shape = "circle",
                    x = 320f,
                    y = 130f,
                    width = 40f,
                    height = 40f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 330f,
                    y = 140f,
                    width = 20f,
                    height = 20f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_NEXT,
                    fillColor = INK_PRIMARY
                )
                zones += TouchZone("open_media_art", 0f, 0f, 180f, h, OpenMediaAppAction)
                zones += TouchZone("open_media_meta", 180f, 0f, 220f, 118f, OpenMediaAppAction)
                zones += TouchZone("prev", 186f, 122f, 56f, 58f, MediaPrevAction)
                zones += TouchZone("play_pause", 246f, 120f, 62f, 62f, MediaPlayPauseAction)
                zones += TouchZone("next", 312f, 122f, 58f, 58f, MediaNextAction)
            }

            WidgetCanvasPreset.SLOT_4X4 -> {
                layers += ShapeLayer(
                    shape = "rect",
                    x = 104f,
                    y = 24f,
                    width = 192f,
                    height = 192f,
                    cornerRadius = 24f,
                    fillColor = SURFACE_CHIP
                )
                layers += PathLayer(
                    x = 172f,
                    y = 92f,
                    width = 56f,
                    height = 56f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_MUSIC,
                    fillColor = INK_MUTED
                )
                layers += ImageLayer(
                    x = 104f,
                    y = 24f,
                    width = 192f,
                    height = 192f,
                    src = "{{media_art}}",
                    scaleType = "crop",
                    cornerRadius = 24f
                )
                layers += TextLayer(
                    x = 32f,
                    y = 224f,
                    width = w - 64f,
                    height = 16f,
                    text = "{{media_state}}",
                    fontSize = 10.5f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.18f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 28f,
                    y = 242f,
                    width = w - 56f,
                    height = 28f,
                    text = "{{media_title}}",
                    fontSize = 21f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 28f,
                    y = 270f,
                    width = w - 56f,
                    height = 20f,
                    text = "{{media_artist}}",
                    fontSize = 14f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 28f,
                    y = 289f,
                    width = w - 56f,
                    height = 16f,
                    text = "{{media_album}}",
                    fontSize = 11.5f,
                    fontWeight = "normal",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1,
                    visibleWhen = "\$if(mi(album)!=\"\", 1, 0)\$"
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 40f,
                    y = 313f,
                    width = w - 80f,
                    height = 5f,
                    cornerRadius = 2.5f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{media_pct}}"
                )
                layers += TextLayer(
                    x = 40f,
                    y = 321f,
                    width = 80f,
                    height = 14f,
                    text = "{{media_pos}}",
                    fontSize = 10f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = w - 120f,
                    y = 321f,
                    width = 80f,
                    height = 14f,
                    text = "{{media_dur}}",
                    fontSize = 10f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "right",
                    verticalAlign = "center"
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 96f,
                    y = 338f,
                    width = 46f,
                    height = 46f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 107f,
                    y = 349f,
                    width = 24f,
                    height = 24f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_PREV,
                    fillColor = INK_PRIMARY
                )
                layers += buildPlayPauseVectorLayers(btnX = 172f, btnY = 333f, btnSize = 56f, iconSize = 26f)
                layers += ShapeLayer(
                    shape = "circle",
                    x = 258f,
                    y = 338f,
                    width = 46f,
                    height = 46f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 269f,
                    y = 349f,
                    width = 24f,
                    height = 24f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_NEXT,
                    fillColor = INK_PRIMARY
                )
                zones += TouchZone("open_media", 0f, 0f, w, 316f, OpenMediaAppAction)
                zones += TouchZone("prev", 84f, 326f, 68f, 66f, MediaPrevAction)
                zones += TouchZone("play_pause", 164f, 326f, 72f, 66f, MediaPlayPauseAction)
                zones += TouchZone("next", 248f, 326f, 68f, 66f, MediaNextAction)
            }
        }

        return WidgetPreset(
            schemaVersion = 2,
            id = id,
            name = name,
            author = "Aether Studio",
            canvas = canvas,
            layers = layers,
            touchZones = zones
        )
    }

    private fun buildSystemPill(
        id: String,
        name: String,
        canvas: CanvasSpec,
        backdrop: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(backdrop)

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                layers += ShapeLayer(
                    shape = "arc",
                    x = 16f,
                    y = 18f,
                    width = 64f,
                    height = 64f,
                    strokeColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    strokeWidth = 6f,
                    strokeCap = "round",
                    startAngle = -90f,
                    sweepAngle = 360f,
                    progressToken = "{{battery_pct}}"
                )
                layers += TextLayer(
                    x = 16f,
                    y = 18f,
                    width = 64f,
                    height = 64f,
                    text = "{{battery}}%",
                    fontSize = 15f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 92f,
                    y = 22f,
                    width = 92f,
                    height = 18f,
                    text = "RAM {{ram_used}}",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 92f,
                    y = 44f,
                    width = 92f,
                    height = 18f,
                    text = "{{storage_free}} FREE",
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 92f,
                    y = 64f,
                    width = 92f,
                    height = 16f,
                    text = "{{battery_temp}}",
                    fontSize = 10.5f,
                    fontWeight = "normal",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center"
                )
            }

            WidgetCanvasPreset.SLOT_4X1 -> {
                layers += ShapeLayer(
                    shape = "arc",
                    x = 18f,
                    y = 18f,
                    width = 64f,
                    height = 64f,
                    strokeColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    strokeWidth = 6f,
                    strokeCap = "round",
                    startAngle = -90f,
                    sweepAngle = 360f,
                    progressToken = "{{battery_pct}}"
                )
                layers += TextLayer(
                    x = 18f,
                    y = 18f,
                    width = 64f,
                    height = 64f,
                    text = "{{battery}}%",
                    fontSize = 15f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 98f,
                    y = 24f,
                    width = 94f,
                    height = 16f,
                    text = "BATTERY",
                    fontSize = 10f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f
                )
                layers += TextLayer(
                    x = 98f,
                    y = 44f,
                    width = 100f,
                    height = 24f,
                    text = "{{battery_state}}",
                    fontSize = 14f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 210f,
                    y = 24f,
                    width = 80f,
                    height = 16f,
                    text = "RAM",
                    fontSize = 10f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f
                )
                layers += TextLayer(
                    x = 210f,
                    y = 44f,
                    width = 80f,
                    height = 24f,
                    text = "{{ram_used}}",
                    fontSize = 16f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 300f,
                    y = 24f,
                    width = 84f,
                    height = 16f,
                    text = "FREE",
                    fontSize = 10f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f
                )
                layers += TextLayer(
                    x = 300f,
                    y = 44f,
                    width = 84f,
                    height = 24f,
                    text = "{{storage_free}}",
                    fontSize = 16f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center"
                )
            }

            WidgetCanvasPreset.SLOT_2X2 -> {
                layers += ShapeLayer(
                    shape = "arc",
                    x = 50f,
                    y = 20f,
                    width = 100f,
                    height = 100f,
                    strokeColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    strokeWidth = 8f,
                    strokeCap = "round",
                    startAngle = -90f,
                    sweepAngle = 360f,
                    progressToken = "{{battery_pct}}"
                )
                layers += TextLayer(
                    x = 50f,
                    y = 46f,
                    width = 100f,
                    height = 30f,
                    text = "{{battery}}%",
                    fontSize = 24f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 50f,
                    y = 76f,
                    width = 100f,
                    height = 16f,
                    text = "{{battery_temp}}",
                    fontSize = 10.5f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 18f,
                    y = 136f,
                    width = 76f,
                    height = 16f,
                    text = "RAM",
                    fontSize = 10f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.14f
                )
                layers += TextLayer(
                    x = 18f,
                    y = 154f,
                    width = 76f,
                    height = 22f,
                    text = "{{ram_used}}",
                    fontSize = 14f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 106f,
                    y = 136f,
                    width = 76f,
                    height = 16f,
                    text = "DISK",
                    fontSize = 10f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.14f
                )
                layers += TextLayer(
                    x = 106f,
                    y = 154f,
                    width = 76f,
                    height = 22f,
                    text = "{{storage_free}}",
                    fontSize = 14f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center"
                )
            }

            WidgetCanvasPreset.SLOT_4X2 -> {
                layers += ShapeLayer(
                    shape = "arc",
                    x = 26f,
                    y = 33f,
                    width = 124f,
                    height = 124f,
                    strokeColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    strokeWidth = 9f,
                    strokeCap = "round",
                    startAngle = -90f,
                    sweepAngle = 360f,
                    progressToken = "{{battery_pct}}"
                )
                layers += TextLayer(
                    x = 26f,
                    y = 66f,
                    width = 124f,
                    height = 36f,
                    text = "{{battery}}%",
                    fontSize = 28f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 26f,
                    y = 102f,
                    width = 124f,
                    height = 18f,
                    text = "{{battery_state}}",
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 176f,
                    y = 30f,
                    width = 200f,
                    height = 18f,
                    text = "RAM  ·  {{ram_used_gb}} ({{ram_used}})",
                    fontSize = 11.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.08f
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 176f,
                    y = 54f,
                    width = 198f,
                    height = 8f,
                    cornerRadius = 4f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{ram_pct}}"
                )
                layers += TextLayer(
                    x = 176f,
                    y = 82f,
                    width = 200f,
                    height = 18f,
                    text = "STORAGE  ·  {{storage_free}} FREE",
                    fontSize = 11.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.08f
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 176f,
                    y = 106f,
                    width = 198f,
                    height = 8f,
                    cornerRadius = 4f,
                    fillColor = INK_SECONDARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{storage_pct}}"
                )
                layers += TextLayer(
                    x = 176f,
                    y = 136f,
                    width = 198f,
                    height = 20f,
                    text = "TEMP {{battery_temp}}  ·  {{day_short}}",
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.10f
                )
            }

            WidgetCanvasPreset.SLOT_4X4 -> {
                layers += TextLayer(
                    x = 28f,
                    y = 26f,
                    width = w - 56f,
                    height = 20f,
                    text = "SYSTEM MONITOR",
                    fontSize = 11.5f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.22f
                )
                layers += ShapeLayer(
                    shape = "arc",
                    x = 122f,
                    y = 62f,
                    width = 156f,
                    height = 156f,
                    strokeColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    strokeWidth = 11f,
                    strokeCap = "round",
                    startAngle = -90f,
                    sweepAngle = 360f,
                    progressToken = "{{battery_pct}}"
                )
                layers += TextLayer(
                    x = 122f,
                    y = 108f,
                    width = 156f,
                    height = 42f,
                    text = "{{battery}}%",
                    fontSize = 36f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 122f,
                    y = 152f,
                    width = 156f,
                    height = 20f,
                    text = "{{battery_state}} · {{battery_temp}}",
                    fontSize = 12f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += TextLayer(
                    x = 36f,
                    y = 248f,
                    width = w - 72f,
                    height = 20f,
                    text = "RAM  ·  {{ram_used_gb}} ({{ram_used}})",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.10f
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 36f,
                    y = 274f,
                    width = w - 72f,
                    height = 10f,
                    cornerRadius = 5f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{ram_pct}}"
                )
                layers += TextLayer(
                    x = 36f,
                    y = 304f,
                    width = w - 72f,
                    height = 20f,
                    text = "STORAGE  ·  {{storage_free}} FREE",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.10f
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 36f,
                    y = 330f,
                    width = w - 72f,
                    height = 10f,
                    cornerRadius = 5f,
                    fillColor = INK_SECONDARY,
                    trackColor = TRACK_COLOR,
                    progressToken = "{{storage_pct}}"
                )
            }
        }

        return WidgetPreset(
            schemaVersion = 2,
            id = id,
            name = name,
            author = "Aether Studio",
            canvas = canvas,
            layers = layers,
            touchZones = listOf(
                TouchZone(
                    id = "refresh_system",
                    x = 0f,
                    y = 0f,
                    width = w,
                    height = h,
                    action = RefreshAction
                )
            )
        )
    }

    private fun buildRefreshChipLayers(
        x: Float,
        y: Float,
        size: Float
    ): List<WidgetLayer> {
        val iconSize = size * 0.52f
        return listOf(
            ShapeLayer(
                shape = "circle",
                x = x,
                y = y,
                width = size,
                height = size,
                fillColor = SURFACE_BTN
            ),
            PathLayer(
                x = x + (size - iconSize) * 0.5f,
                y = y + (size - iconSize) * 0.5f,
                width = iconSize,
                height = iconSize,
                viewportWidth = 24f,
                viewportHeight = 24f,
                pathData = ICON_REFRESH,
                fillColor = INK_SECONDARY
            )
        )
    }

    private fun buildWeather(
        id: String,
        name: String,
        canvas: CanvasSpec,
        backdrop: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(backdrop)
        val zones = mutableListOf<TouchZone>()

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                layers += PathLayer(
                    x = 16f,
                    y = 18f,
                    width = 26f,
                    height = 26f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_CLOUD,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 48f,
                    y = 12f,
                    width = 104f,
                    height = 36f,
                    text = "{{weather_temp}}",
                    fontSize = 28f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.02f
                )
                layers += buildRefreshChipLayers(x = 158f, y = 16f, size = 26f)
                layers += TextLayer(
                    x = 16f,
                    y = 50f,
                    width = 168f,
                    height = 20f,
                    text = "{{weather_cond}}",
                    fontSize = 12f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 16f,
                    y = 71f,
                    width = 168f,
                    height = 17f,
                    text = "H {{weather_hi}}  ·  L {{weather_lo}}",
                    fontSize = 10.5f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                zones += TouchZone("refresh_weather", 148f, 0f, 52f, 48f, RefreshWeatherAction)
                zones += TouchZone("open_weather_top", 0f, 0f, 148f, 48f, OpenUriAction("aether://weather"))
                zones += TouchZone("open_weather_body", 0f, 48f, w, h - 48f, OpenUriAction("aether://weather"))
            }

            WidgetCanvasPreset.SLOT_4X1 -> {
                layers += PathLayer(
                    x = 18f,
                    y = 35f,
                    width = 30f,
                    height = 30f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_CLOUD,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 56f,
                    y = 20f,
                    width = 92f,
                    height = 60f,
                    text = "{{weather_temp}}",
                    fontSize = 36f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.03f
                )
                layers += TextLayer(
                    x = 154f,
                    y = 27f,
                    width = 94f,
                    height = 22f,
                    text = "{{weather_city}}",
                    fontSize = 13.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 154f,
                    y = 51f,
                    width = 94f,
                    height = 20f,
                    text = "{{weather_cond}}",
                    fontSize = 11.5f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 250f,
                    y = 28f,
                    width = 92f,
                    height = 20f,
                    text = "{{weather_hi}} / {{weather_lo}}",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "right",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 250f,
                    y = 52f,
                    width = 92f,
                    height = 18f,
                    text = "HUM {{weather_humidity}}",
                    fontSize = 10.5f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "right",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += buildRefreshChipLayers(x = 354f, y = 34f, size = 32f)
                zones += TouchZone("refresh_weather", 344f, 0f, 56f, h, RefreshWeatherAction)
                zones += TouchZone("open_weather", 0f, 0f, 344f, h, OpenUriAction("aether://weather"))
            }

            WidgetCanvasPreset.SLOT_2X2 -> {
                layers += TextLayer(
                    x = 18f,
                    y = 18f,
                    width = 126f,
                    height = 24f,
                    text = "{{weather_city}}",
                    fontSize = 11.5f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.12f,
                    uppercase = true,
                    maxLines = 1
                )
                layers += buildRefreshChipLayers(x = 156f, y = 16f, size = 28f)
                layers += PathLayer(
                    x = 80f,
                    y = 48f,
                    width = 40f,
                    height = 40f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_CLOUD,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 16f,
                    y = 92f,
                    width = 168f,
                    height = 48f,
                    text = "{{weather_temp}}",
                    fontSize = 42f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = -0.03f
                )
                layers += TextLayer(
                    x = 16f,
                    y = 142f,
                    width = 168f,
                    height = 20f,
                    text = "{{weather_cond}}",
                    fontSize = 12.5f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 16f,
                    y = 166f,
                    width = 168f,
                    height = 18f,
                    text = "H {{weather_hi}}  ·  L {{weather_lo}}",
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
                zones += TouchZone("refresh_weather", 146f, 0f, 54f, 54f, RefreshWeatherAction)
                zones += TouchZone("open_weather_top", 0f, 0f, 146f, 54f, OpenUriAction("aether://weather"))
                zones += TouchZone("open_weather_body", 0f, 54f, w, h - 54f, OpenUriAction("aether://weather"))
            }

            WidgetCanvasPreset.SLOT_4X2 -> {
                layers += TextLayer(
                    x = 22f,
                    y = 20f,
                    width = 156f,
                    height = 20f,
                    text = "{{weather_city}}",
                    fontSize = 11.5f,
                    fontWeight = "bold",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f,
                    uppercase = true,
                    maxLines = 1
                )
                layers += PathLayer(
                    x = 22f,
                    y = 48f,
                    width = 34f,
                    height = 34f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_CLOUD,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 64f,
                    y = 42f,
                    width = 116f,
                    height = 46f,
                    text = "{{weather_temp}}",
                    fontSize = 38f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.03f
                )
                layers += TextLayer(
                    x = 22f,
                    y = 98f,
                    width = 156f,
                    height = 22f,
                    text = "{{weather_cond}}",
                    fontSize = 13.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 22f,
                    y = 124f,
                    width = 156f,
                    height = 18f,
                    text = "H {{weather_hi}}  ·  L {{weather_lo}}",
                    fontSize = 11.5f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 22f,
                    y = 148f,
                    width = 156f,
                    height = 18f,
                    text = "FEELS {{weather_feels}} · {{weather_wind}}",
                    fontSize = 10f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "rect",
                    x = 190f,
                    y = 24f,
                    width = 1.5f,
                    height = 142f,
                    cornerRadius = 1f,
                    fillColor = DIVIDER_COLOR
                )
                layers += TextLayer(
                    x = 208f,
                    y = 20f,
                    width = 124f,
                    height = 20f,
                    text = "HOURLY",
                    fontSize = 10.5f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f
                )
                layers += buildRefreshChipLayers(x = 354f, y = 16f, size = 26f)

                val hrTimes = listOf("{{weather_hr1_time}}", "{{weather_hr2_time}}", "{{weather_hr3_time}}")
                val hrIcons = listOf("{{weather_hr1_icon}}", "{{weather_hr2_icon}}", "{{weather_hr3_icon}}")
                val hrTemps = listOf("{{weather_hr1_temp}}", "{{weather_hr2_temp}}", "{{weather_hr3_temp}}")
                for (i in 0 until 3) {
                    val colX = 208f + i * 58f
                    layers += ShapeLayer(
                        shape = "rect",
                        x = colX,
                        y = 52f,
                        width = 52f,
                        height = 96f,
                        cornerRadius = 14f,
                        fillColor = SURFACE_CHIP
                    )
                    layers += TextLayer(
                        x = colX,
                        y = 62f,
                        width = 52f,
                        height = 18f,
                        text = hrTimes[i],
                        fontSize = 9.5f,
                        fontWeight = "semibold",
                        color = INK_SECONDARY,
                        align = "center",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    layers += TextLayer(
                        x = colX,
                        y = 87f,
                        width = 52f,
                        height = 26f,
                        text = hrIcons[i],
                        fontSize = 17f,
                        fontWeight = "normal",
                        color = INK_PRIMARY,
                        align = "center",
                        verticalAlign = "center"
                    )
                    layers += TextLayer(
                        x = colX,
                        y = 119f,
                        width = 52f,
                        height = 20f,
                        text = hrTemps[i],
                        fontSize = 12f,
                        fontWeight = "semibold",
                        color = INK_PRIMARY,
                        align = "center",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                }
                layers += TextLayer(
                    x = 208f,
                    y = 156f,
                    width = 168f,
                    height = 18f,
                    text = "HUM {{weather_humidity}}  ·  AQI {{weather_aqi}}",
                    fontSize = 10f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
                zones += TouchZone("refresh_weather", 344f, 0f, 56f, 50f, RefreshWeatherAction)
                zones += TouchZone("open_weather_top", 0f, 0f, 344f, 50f, OpenUriAction("aether://weather"))
                zones += TouchZone("open_weather_body", 0f, 50f, w, h - 50f, OpenUriAction("aether://weather"))
            }

            WidgetCanvasPreset.SLOT_4X4 -> {
                layers += TextLayer(
                    x = 26f,
                    y = 24f,
                    width = 296f,
                    height = 26f,
                    text = "{{weather_city}}",
                    fontSize = 13f,
                    fontWeight = "bold",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f,
                    uppercase = true,
                    maxLines = 1
                )
                layers += buildRefreshChipLayers(x = 342f, y = 20f, size = 32f)
                layers += PathLayer(
                    x = 28f,
                    y = 64f,
                    width = 56f,
                    height = 56f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_CLOUD,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 96f,
                    y = 56f,
                    width = 162f,
                    height = 68f,
                    text = "{{weather_temp}}",
                    fontSize = 54f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.04f
                )
                layers += TextLayer(
                    x = 258f,
                    y = 68f,
                    width = 116f,
                    height = 22f,
                    text = "{{weather_cond}}",
                    fontSize = 14f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "right",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 258f,
                    y = 94f,
                    width = 116f,
                    height = 20f,
                    text = "H {{weather_hi}} · L {{weather_lo}}",
                    fontSize = 12f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "right",
                    verticalAlign = "center",
                    maxLines = 1
                )

                val hrTimes = listOf("{{weather_hr1_time}}", "{{weather_hr2_time}}", "{{weather_hr3_time}}")
                val hrIcons = listOf("{{weather_hr1_icon}}", "{{weather_hr2_icon}}", "{{weather_hr3_icon}}")
                val hrTemps = listOf("{{weather_hr1_temp}}", "{{weather_hr2_temp}}", "{{weather_hr3_temp}}")
                for (i in 0 until 3) {
                    val colX = 26f + i * 122f
                    layers += ShapeLayer(
                        shape = "rect",
                        x = colX,
                        y = 140f,
                        width = 104f,
                        height = 78f,
                        cornerRadius = 18f,
                        fillColor = SURFACE_CHIP
                    )
                    layers += TextLayer(
                        x = colX,
                        y = 148f,
                        width = 104f,
                        height = 18f,
                        text = hrTimes[i],
                        fontSize = 10.5f,
                        fontWeight = "semibold",
                        color = INK_SECONDARY,
                        align = "center",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    layers += TextLayer(
                        x = colX,
                        y = 167f,
                        width = 104f,
                        height = 24f,
                        text = hrIcons[i],
                        fontSize = 18f,
                        fontWeight = "normal",
                        color = INK_PRIMARY,
                        align = "center",
                        verticalAlign = "center"
                    )
                    layers += TextLayer(
                        x = colX,
                        y = 192f,
                        width = 104f,
                        height = 20f,
                        text = hrTemps[i],
                        fontSize = 13f,
                        fontWeight = "semibold",
                        color = INK_PRIMARY,
                        align = "center",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                }

                layers += ShapeLayer(
                    shape = "rect",
                    x = 26f,
                    y = 234f,
                    width = 348f,
                    height = 1.5f,
                    cornerRadius = 1f,
                    fillColor = DIVIDER_COLOR
                )
                layers += TextLayer(
                    x = 26f,
                    y = 246f,
                    width = 220f,
                    height = 18f,
                    text = "3-DAY FORECAST",
                    fontSize = 10.5f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f
                )

                val dayLabels = listOf("{{weather_d1_day}}", "{{weather_d2_day}}", "{{weather_d3_day}}")
                val dayIcons = listOf("{{weather_d1_icon}}", "{{weather_d2_icon}}", "{{weather_d3_icon}}")
                val dayLow = listOf("{{weather_d1_lo}}", "{{weather_d2_lo}}", "{{weather_d3_lo}}")
                val dayHigh = listOf("{{weather_d1_hi}}", "{{weather_d2_hi}}", "{{weather_d3_hi}}")
                for (i in 0 until 3) {
                    val rowY = 269f + i * 26f
                    layers += TextLayer(
                        x = 26f,
                        y = rowY,
                        width = 76f,
                        height = 22f,
                        text = dayLabels[i],
                        fontSize = 12.5f,
                        fontWeight = "semibold",
                        color = INK_PRIMARY,
                        align = "left",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    layers += TextLayer(
                        x = 112f,
                        y = rowY,
                        width = 40f,
                        height = 22f,
                        text = dayIcons[i],
                        fontSize = 15f,
                        fontWeight = "normal",
                        color = INK_PRIMARY,
                        align = "center",
                        verticalAlign = "center"
                    )
                    layers += TextLayer(
                        x = 188f,
                        y = rowY,
                        width = 58f,
                        height = 22f,
                        text = dayLow[i],
                        fontSize = 12f,
                        fontWeight = "medium",
                        color = INK_MUTED,
                        align = "right",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    layers += ShapeLayer(
                        shape = "pill",
                        x = 256f,
                        y = rowY + 9f,
                        width = 56f,
                        height = 4f,
                        fillColor = TRACK_COLOR
                    )
                    layers += TextLayer(
                        x = 318f,
                        y = rowY,
                        width = 56f,
                        height = 22f,
                        text = dayHigh[i],
                        fontSize = 12.5f,
                        fontWeight = "semibold",
                        color = INK_PRIMARY,
                        align = "right",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                }

                layers += ShapeLayer(
                    shape = "pill",
                    x = 26f,
                    y = 354f,
                    width = 348f,
                    height = 28f,
                    fillColor = SURFACE_CHIP
                )
                layers += TextLayer(
                    x = 36f,
                    y = 354f,
                    width = 328f,
                    height = 28f,
                    text = "FEELS {{weather_feels}}  ·  HUM {{weather_humidity}}  ·  {{weather_wind}}  ·  AQI {{weather_aqi}}",
                    fontSize = 10f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )

                zones += TouchZone("refresh_weather", 332f, 0f, 68f, 60f, RefreshWeatherAction)
                zones += TouchZone("open_weather_top", 0f, 0f, 332f, 60f, OpenUriAction("aether://weather"))
                zones += TouchZone("open_weather_body", 0f, 60f, w, h - 60f, OpenUriAction("aether://weather"))
            }
        }

        return WidgetPreset(
            schemaVersion = 2,
            id = id,
            name = name,
            author = "Aether Studio",
            canvas = canvas,
            layers = layers,
            touchZones = zones
        )
    }

    private fun buildDateBadgeLayers(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        cornerRadius: Float,
        daySize: Float,
        numSize: Float
    ): List<WidgetLayer> = listOf(
        ShapeLayer(
            shape = "rect",
            x = x,
            y = y,
            width = width,
            height = height,
            cornerRadius = cornerRadius,
            fillColor = SURFACE_CHIP
        ),
        TextLayer(
            x = x + 4f,
            y = y + height * 0.14f,
            width = width - 8f,
            height = height * 0.24f,
            text = "{{day_short}}",
            fontSize = daySize,
            fontWeight = "bold",
            color = SECOND_ACCENT,
            align = "center",
            verticalAlign = "center",
            letterSpacing = 0.12f,
            uppercase = true,
            maxLines = 1
        ),
        TextLayer(
            x = x + 2f,
            y = y + height * 0.36f,
            width = width - 4f,
            height = height * 0.54f,
            text = "{{day_num}}",
            fontSize = numSize,
            fontWeight = "semibold",
            color = INK_PRIMARY,
            align = "center",
            verticalAlign = "center",
            letterSpacing = -0.02f
        )
    )

    private fun buildCalendarAgenda(
        id: String,
        name: String,
        canvas: CanvasSpec,
        backdrop: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(backdrop)

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                layers += buildDateBadgeLayers(x = 14f, y = 16f, width = 56f, height = 68f, cornerRadius = 16f, daySize = 9.5f, numSize = 26f)
                layers += TextLayer(
                    x = 80f,
                    y = 18f,
                    width = 106f,
                    height = 38f,
                    text = "{{cal_title}}",
                    fontSize = 13f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 2
                )
                layers += TextLayer(
                    x = 80f,
                    y = 59f,
                    width = 106f,
                    height = 20f,
                    text = "{{cal_time}}  ·  {{cal_countdown}}",
                    fontSize = 10f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
            }

            WidgetCanvasPreset.SLOT_4X1 -> {
                layers += buildDateBadgeLayers(x = 16f, y = 16f, width = 68f, height = 68f, cornerRadius = 16f, daySize = 10.5f, numSize = 28f)
                layers += TextLayer(
                    x = 98f,
                    y = 22f,
                    width = 196f,
                    height = 26f,
                    text = "{{cal_title}}",
                    fontSize = 15.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 98f,
                    y = 50f,
                    width = 196f,
                    height = 20f,
                    text = "{{cal_date}}  ·  {{cal_time}}",
                    fontSize = 11.5f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "pill",
                    x = 304f,
                    y = 34f,
                    width = 78f,
                    height = 32f,
                    fillColor = SURFACE_CHIP
                )
                layers += TextLayer(
                    x = 306f,
                    y = 34f,
                    width = 74f,
                    height = 32f,
                    text = "{{cal_countdown}}",
                    fontSize = 11f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
            }

            WidgetCanvasPreset.SLOT_2X2 -> {
                layers += TextLayer(
                    x = 18f,
                    y = 18f,
                    width = 96f,
                    height = 18f,
                    text = "{{day_short}}",
                    fontSize = 11f,
                    fontWeight = "bold",
                    color = SECOND_ACCENT,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 116f,
                    y = 18f,
                    width = 66f,
                    height = 18f,
                    text = "{{month_short}}",
                    fontSize = 11f,
                    fontWeight = "semibold",
                    color = INK_MUTED,
                    align = "right",
                    verticalAlign = "center",
                    letterSpacing = 0.12f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 18f,
                    y = 34f,
                    width = 110f,
                    height = 54f,
                    text = "{{day_num}}",
                    fontSize = 44f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.03f
                )
                layers += ShapeLayer(
                    shape = "rect",
                    x = 18f,
                    y = 94f,
                    width = 164f,
                    height = 1.5f,
                    cornerRadius = 1f,
                    fillColor = DIVIDER_COLOR
                )
                layers += ShapeLayer(
                    shape = "pill",
                    x = 18f,
                    y = 110f,
                    width = 3.5f,
                    height = 34f,
                    fillColor = SECOND_ACCENT
                )
                layers += TextLayer(
                    x = 29f,
                    y = 107f,
                    width = 153f,
                    height = 40f,
                    text = "{{cal_title}}",
                    fontSize = 13.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 2
                )
                layers += ShapeLayer(
                    shape = "pill",
                    x = 18f,
                    y = 156f,
                    width = 164f,
                    height = 26f,
                    fillColor = SURFACE_CHIP
                )
                layers += TextLayer(
                    x = 24f,
                    y = 156f,
                    width = 152f,
                    height = 26f,
                    text = "{{cal_time}}  ·  {{cal_countdown}}",
                    fontSize = 10.5f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
            }

            WidgetCanvasPreset.SLOT_4X2 -> {
                layers += TextLayer(
                    x = 22f,
                    y = 24f,
                    width = 92f,
                    height = 20f,
                    text = "{{day_short}}",
                    fontSize = 12f,
                    fontWeight = "bold",
                    color = SECOND_ACCENT,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 22f,
                    y = 44f,
                    width = 92f,
                    height = 66f,
                    text = "{{day_num}}",
                    fontSize = 54f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.04f
                )
                layers += TextLayer(
                    x = 22f,
                    y = 110f,
                    width = 92f,
                    height = 20f,
                    text = "{{month_short}}",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.12f,
                    uppercase = true
                )
                layers += ShapeLayer(
                    shape = "pill",
                    x = 22f,
                    y = 142f,
                    width = 88f,
                    height = 26f,
                    fillColor = SURFACE_CHIP
                )
                layers += TextLayer(
                    x = 26f,
                    y = 142f,
                    width = 80f,
                    height = 26f,
                    text = "{{cal_countdown}}",
                    fontSize = 10.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "rect",
                    x = 128f,
                    y = 22f,
                    width = 1.5f,
                    height = 146f,
                    cornerRadius = 1f,
                    fillColor = DIVIDER_COLOR
                )
                layers += TextLayer(
                    x = 146f,
                    y = 20f,
                    width = 230f,
                    height = 18f,
                    text = "UP NEXT",
                    fontSize = 10.5f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.14f
                )
                layers += ShapeLayer(
                    shape = "pill",
                    x = 146f,
                    y = 49f,
                    width = 3.5f,
                    height = 44f,
                    fillColor = SECOND_ACCENT
                )
                layers += TextLayer(
                    x = 158f,
                    y = 46f,
                    width = 220f,
                    height = 24f,
                    text = "{{cal_title}}",
                    fontSize = 15f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 158f,
                    y = 72f,
                    width = 220f,
                    height = 20f,
                    text = "{{cal_time}}  ·  {{cal_date}}",
                    fontSize = 11.5f,
                    fontWeight = "medium",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "pill",
                    x = 146f,
                    y = 115f,
                    width = 3.5f,
                    height = 42f,
                    fillColor = INK_MUTED,
                    visibleWhen = VISIBLE_CAL2
                )
                layers += TextLayer(
                    x = 158f,
                    y = 112f,
                    width = 220f,
                    height = 22f,
                    text = "{{cal2_title}}",
                    fontSize = 13.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1,
                    visibleWhen = VISIBLE_CAL2
                )
                layers += TextLayer(
                    x = 158f,
                    y = 136f,
                    width = 220f,
                    height = 18f,
                    text = "{{cal2_time}}  ·  {{cal2_countdown}}",
                    fontSize = 11f,
                    fontWeight = "medium",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1,
                    visibleWhen = VISIBLE_CAL2
                )
            }

            WidgetCanvasPreset.SLOT_4X4 -> {
                layers += TextLayer(
                    x = 26f,
                    y = 24f,
                    width = 200f,
                    height = 20f,
                    text = "{{day_of_week}}",
                    fontSize = 12f,
                    fontWeight = "bold",
                    color = SECOND_ACCENT,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.16f,
                    uppercase = true,
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 226f,
                    y = 24f,
                    width = 148f,
                    height = 20f,
                    text = "{{month_full}}",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_MUTED,
                    align = "right",
                    verticalAlign = "center",
                    letterSpacing = 0.12f,
                    uppercase = true,
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 26f,
                    y = 44f,
                    width = 150f,
                    height = 72f,
                    text = "{{day_num}}",
                    fontSize = 62f,
                    fontWeight = "medium",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = -0.04f
                )
                layers += ShapeLayer(
                    shape = "pill",
                    x = 282f,
                    y = 66f,
                    width = 92f,
                    height = 28f,
                    fillColor = SURFACE_CHIP
                )
                layers += TextLayer(
                    x = 286f,
                    y = 66f,
                    width = 84f,
                    height = 28f,
                    text = "{{cal_countdown}}",
                    fontSize = 11f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "rect",
                    x = 26f,
                    y = 126f,
                    width = 348f,
                    height = 1.5f,
                    cornerRadius = 1f,
                    fillColor = DIVIDER_COLOR
                )

                val titles = listOf("{{cal_title}}", "{{cal2_title}}", "{{cal3_title}}")
                val meta = listOf(
                    "{{cal_time}}  ·  {{cal_date}}",
                    "{{cal2_time}}  ·  {{cal2_date}}",
                    "{{cal3_time}}  ·  {{cal3_date}}"
                )
                val countdowns = listOf("{{cal_countdown}}", "{{cal2_countdown}}", "{{cal3_countdown}}")
                val vis = listOf<String?>(null, VISIBLE_CAL2, VISIBLE_CAL3)
                for (i in 0 until 3) {
                    val cardY = 144f + i * 79f
                    layers += ShapeLayer(
                        shape = "rect",
                        x = 26f,
                        y = cardY,
                        width = 348f,
                        height = 67f,
                        cornerRadius = 18f,
                        fillColor = SURFACE_CHIP,
                        visibleWhen = vis[i]
                    )
                    layers += ShapeLayer(
                        shape = "pill",
                        x = 40f,
                        y = cardY + 14f,
                        width = 3.5f,
                        height = 39f,
                        fillColor = if (i == 0) SECOND_ACCENT else INK_SECONDARY,
                        visibleWhen = vis[i]
                    )
                    layers += TextLayer(
                        x = 53f,
                        y = cardY + 12f,
                        width = 228f,
                        height = 22f,
                        text = titles[i],
                        fontSize = 14.5f,
                        fontWeight = "semibold",
                        color = INK_PRIMARY,
                        align = "left",
                        verticalAlign = "center",
                        maxLines = 1,
                        visibleWhen = vis[i]
                    )
                    layers += TextLayer(
                        x = 53f,
                        y = cardY + 36f,
                        width = 228f,
                        height = 18f,
                        text = meta[i],
                        fontSize = 11.5f,
                        fontWeight = "medium",
                        color = INK_SECONDARY,
                        align = "left",
                        verticalAlign = "center",
                        maxLines = 1,
                        visibleWhen = vis[i]
                    )
                    layers += TextLayer(
                        x = 285f,
                        y = cardY + 21f,
                        width = 76f,
                        height = 24f,
                        text = countdowns[i],
                        fontSize = 11f,
                        fontWeight = "semibold",
                        color = INK_SECONDARY,
                        align = "right",
                        verticalAlign = "center",
                        maxLines = 1,
                        visibleWhen = vis[i]
                    )
                }
            }
        }

        return WidgetPreset(
            schemaVersion = 2,
            id = id,
            name = name,
            author = "Aether Studio",
            canvas = canvas,
            layers = layers,
            touchZones = listOf(
                TouchZone(
                    id = "open_calendar",
                    x = 0f,
                    y = 0f,
                    width = w,
                    height = h,
                    action = OpenUriAction("aether://calendar")
                )
            )
        )
    }

    private data class QuickControlSpec(
        val id: String,
        val ncKey: String,
        val shortLabel: String,
        val fullLabel: String,
        val iconPath: String,
        val fillType: String = "nonZero",
        val action: TouchAction
    )

    private fun toggleFillColor(ncKey: String): String =
        "\$if(nc($ncKey)=1, #FFF2F2F4, #FF26262A)\$"

    private fun toggleInkColor(ncKey: String): String =
        "\$if(nc($ncKey)=1, #FF161618, #FFF2F2F4)\$"

    private fun toggleSubInkColor(ncKey: String): String =
        "\$if(nc($ncKey)=1, #FF5E5E66, #FFA0A0A8)\$"

    private fun toggleStateText(ncKey: String): String =
        "\$if(nc($ncKey)=1, On, Off)\$"

    private fun buildQuickControls(
        id: String,
        name: String,
        canvas: CanvasSpec,
        backdrop: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val controls = listOf(
            QuickControlSpec("wifi", "wifi", "Wi-Fi", "Wi-Fi", ICON_WIFI, action = ToggleWifiAction),
            QuickControlSpec("bt", "bt", "BT", "Bluetooth", ICON_BLUETOOTH, action = ToggleBluetoothAction),
            QuickControlSpec("data", "data", "Data", "Mobile Data", ICON_DATA, action = ToggleDataAction),
            QuickControlSpec("torch", "flashlight", "Torch", "Flashlight", ICON_TORCH, fillType = "evenOdd", action = ToggleFlashlightAction),
            QuickControlSpec("dnd", "dnd", "DND", "Do Not Disturb", ICON_DND, action = ToggleDndAction),
            QuickControlSpec("dark", "dark", "Dark", "Dark Mode", ICON_MOON, action = ToggleDarkModeAction)
        )
        val layers = mutableListOf<WidgetLayer>(backdrop)
        val zones = mutableListOf<TouchZone>()

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                val size = 38f
                val gap = 6f
                val startX = 15f
                val y = 26f
                for (i in 0 until 4) {
                    val spec = controls[i]
                    val x = startX + i * (size + gap)
                    layers += ShapeLayer(
                        shape = "circle",
                        x = x,
                        y = y,
                        width = size,
                        height = size,
                        fillColor = toggleFillColor(spec.ncKey)
                    )
                    layers += PathLayer(
                        x = x + 10f,
                        y = y + 10f,
                        width = 18f,
                        height = 18f,
                        viewportWidth = 24f,
                        viewportHeight = 24f,
                        pathData = spec.iconPath,
                        fillColor = toggleInkColor(spec.ncKey),
                        fillType = spec.fillType
                    )
                    layers += TextLayer(
                        x = x - 2f,
                        y = 70f,
                        width = size + 4f,
                        height = 16f,
                        text = spec.shortLabel,
                        fontSize = 9.5f,
                        fontWeight = "semibold",
                        color = INK_SECONDARY,
                        align = "center",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    zones += TouchZone(
                        id = "toggle_${spec.id}",
                        x = (x - 3f).coerceAtLeast(0f),
                        y = 0f,
                        width = size + 6f,
                        height = canvas.height,
                        action = spec.action
                    )
                }
            }

            WidgetCanvasPreset.SLOT_4X1 -> {
                val tileW = 85f
                val tileH = 64f
                val gap = 10f
                val startX = 15f
                val y = 18f
                for (i in 0 until 4) {
                    val spec = controls[i]
                    val x = startX + i * (tileW + gap)
                    layers += ShapeLayer(
                        shape = "rect",
                        x = x,
                        y = y,
                        width = tileW,
                        height = tileH,
                        cornerRadius = 20f,
                        fillColor = toggleFillColor(spec.ncKey)
                    )
                    layers += PathLayer(
                        x = x + (tileW - 20f) * 0.5f,
                        y = y + 12f,
                        width = 20f,
                        height = 20f,
                        viewportWidth = 24f,
                        viewportHeight = 24f,
                        pathData = spec.iconPath,
                        fillColor = toggleInkColor(spec.ncKey),
                        fillType = spec.fillType
                    )
                    layers += TextLayer(
                        x = x + 4f,
                        y = y + 36f,
                        width = tileW - 8f,
                        height = 18f,
                        text = spec.shortLabel,
                        fontSize = 10.5f,
                        fontWeight = "semibold",
                        color = toggleInkColor(spec.ncKey),
                        align = "center",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    zones += TouchZone(
                        id = "toggle_${spec.id}",
                        x = x,
                        y = y,
                        width = tileW,
                        height = tileH,
                        action = spec.action
                    )
                }
            }

            WidgetCanvasPreset.SLOT_2X2 -> {
                val tileW = 82f
                val tileH = 82f
                val gap = 12f
                for (i in 0 until 4) {
                    val spec = controls[i]
                    val col = i % 2
                    val row = i / 2
                    val x = 12f + col * (tileW + gap)
                    val y = 12f + row * (tileH + gap)
                    layers += ShapeLayer(
                        shape = "rect",
                        x = x,
                        y = y,
                        width = tileW,
                        height = tileH,
                        cornerRadius = 22f,
                        fillColor = toggleFillColor(spec.ncKey)
                    )
                    layers += PathLayer(
                        x = x + (tileW - 24f) * 0.5f,
                        y = y + 18f,
                        width = 24f,
                        height = 24f,
                        viewportWidth = 24f,
                        viewportHeight = 24f,
                        pathData = spec.iconPath,
                        fillColor = toggleInkColor(spec.ncKey),
                        fillType = spec.fillType
                    )
                    layers += TextLayer(
                        x = x + 6f,
                        y = y + 48f,
                        width = tileW - 12f,
                        height = 20f,
                        text = spec.shortLabel,
                        fontSize = 11f,
                        fontWeight = "semibold",
                        color = toggleInkColor(spec.ncKey),
                        align = "center",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    zones += TouchZone(
                        id = "toggle_${spec.id}",
                        x = x,
                        y = y,
                        width = tileW,
                        height = tileH,
                        action = spec.action
                    )
                }
            }

            WidgetCanvasPreset.SLOT_4X2 -> {
                val tileW = 178f
                val tileH = 74f
                val gap = 12f
                for (i in 0 until 4) {
                    val spec = controls[i]
                    val col = i % 2
                    val row = i / 2
                    val x = 16f + col * (tileW + gap)
                    val y = 15f + row * (tileH + gap)
                    layers += ShapeLayer(
                        shape = "rect",
                        x = x,
                        y = y,
                        width = tileW,
                        height = tileH,
                        cornerRadius = 22f,
                        fillColor = toggleFillColor(spec.ncKey)
                    )
                    layers += PathLayer(
                        x = x + 18f,
                        y = y + 25f,
                        width = 24f,
                        height = 24f,
                        viewportWidth = 24f,
                        viewportHeight = 24f,
                        pathData = spec.iconPath,
                        fillColor = toggleInkColor(spec.ncKey),
                        fillType = spec.fillType
                    )
                    layers += TextLayer(
                        x = x + 52f,
                        y = y + 18f,
                        width = tileW - 64f,
                        height = 21f,
                        text = spec.fullLabel,
                        fontSize = 13.5f,
                        fontWeight = "semibold",
                        color = toggleInkColor(spec.ncKey),
                        align = "left",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    layers += TextLayer(
                        x = x + 52f,
                        y = y + 40f,
                        width = tileW - 64f,
                        height = 17f,
                        text = toggleStateText(spec.ncKey),
                        fontSize = 11f,
                        fontWeight = "medium",
                        color = toggleSubInkColor(spec.ncKey),
                        align = "left",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    zones += TouchZone(
                        id = "toggle_${spec.id}",
                        x = x,
                        y = y,
                        width = tileW,
                        height = tileH,
                        action = spec.action
                    )
                }
            }

            WidgetCanvasPreset.SLOT_4X4 -> {
                layers += TextLayer(
                    x = 24f,
                    y = 22f,
                    width = 352f,
                    height = 20f,
                    text = "QUICK CONTROLS",
                    fontSize = 11.5f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.18f
                )
                val tileW = 170f
                val tileH = 96f
                val gap = 14f
                for (i in 0 until 6) {
                    val spec = controls[i]
                    val col = i % 2
                    val row = i / 2
                    val x = 23f + col * (tileW + gap)
                    val y = 56f + row * (tileH + gap)
                    layers += ShapeLayer(
                        shape = "rect",
                        x = x,
                        y = y,
                        width = tileW,
                        height = tileH,
                        cornerRadius = 26f,
                        fillColor = toggleFillColor(spec.ncKey)
                    )
                    layers += PathLayer(
                        x = x + 20f,
                        y = y + 18f,
                        width = 24f,
                        height = 24f,
                        viewportWidth = 24f,
                        viewportHeight = 24f,
                        pathData = spec.iconPath,
                        fillColor = toggleInkColor(spec.ncKey),
                        fillType = spec.fillType
                    )
                    layers += TextLayer(
                        x = x + 20f,
                        y = y + 50f,
                        width = tileW - 36f,
                        height = 21f,
                        text = spec.fullLabel,
                        fontSize = 13.5f,
                        fontWeight = "semibold",
                        color = toggleInkColor(spec.ncKey),
                        align = "left",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    layers += TextLayer(
                        x = x + 20f,
                        y = y + 71f,
                        width = tileW - 36f,
                        height = 16f,
                        text = toggleStateText(spec.ncKey),
                        fontSize = 11f,
                        fontWeight = "medium",
                        color = toggleSubInkColor(spec.ncKey),
                        align = "left",
                        verticalAlign = "center",
                        maxLines = 1
                    )
                    zones += TouchZone(
                        id = "toggle_${spec.id}",
                        x = x,
                        y = y,
                        width = tileW,
                        height = tileH,
                        action = spec.action
                    )
                }
            }
        }

        return WidgetPreset(
            schemaVersion = 2,
            id = id,
            name = name,
            author = "Aether Studio",
            canvas = canvas,
            layers = layers,
            touchZones = zones
        )
    }
}
