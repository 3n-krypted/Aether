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
    SYSTEM_PILL("system_pill", "System Pill", "Battery, RAM & disk", "System Pill")
}

object WidgetTemplates {

    // Adaptive Material Mono Dark / Light color formulas (borderless M3 cards)
    private const val CARD_BG = "\$if(si(darkmode)=1, #FF161618, #FFF5F5F7)\$"
    private const val SURFACE_CHIP = "\$if(si(darkmode)=1, #FF26262A, #FFE4E4E8)\$"
    private const val SURFACE_BTN = "\$if(si(darkmode)=1, #FF26262A, #FFE4E4E8)\$"
    private const val TRACK_COLOR = "\$if(si(darkmode)=1, #FF34343A, #FFD4D4DA)\$"
    private const val DIAL_BG = "\$if(si(darkmode)=1, #FF1F1F23, #FFEAEAEE)\$"
    private const val INK_PRIMARY = "\$if(si(darkmode)=1, #FFF2F2F4, #FF161618)\$"
    private const val INK_SECONDARY = "\$if(si(darkmode)=1, #FFA0A0A8, #FF5E5E66)\$"
    private const val INK_MUTED = "\$if(si(darkmode)=1, #FF6E6E76, #FF8A8A94)\$"
    private const val INK_ON_ACCENT = "\$if(si(darkmode)=1, #FF161618, #FFF5F5F7)\$"
    private const val DIVIDER_COLOR = "\$if(si(darkmode)=1, #FF2C2C32, #FFDCDCDE)\$"
    private const val SECOND_ACCENT = "#FFEF5350"

    private const val ICON_PREV = "M6 6h2v12H6zm3.5 6l8.5 6V6z"
    private const val ICON_NEXT = "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"
    private const val ICON_PLAY = "M8 5v14l11-7z"
    private const val ICON_PAUSE = "M6 19h4V5H6v14zm8-14v14h4V5h-4z"
    private const val ICON_MUSIC = "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z"

    private const val VISIBLE_PLAYING = "\$if(mi(state)=PLAYING, 1, 0)\$"
    private const val VISIBLE_NOT_PLAYING = "\$if(mi(state)=PLAYING, 0, 1)\$"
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

        return when (template) {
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
}
