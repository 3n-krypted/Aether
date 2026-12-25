package dev.aether.feature.widgets.schema

import dev.aether.feature.widgets.model.WidgetSlot
import java.util.Locale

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
    MINIMAL_CLOCK("minimal_clock", "Minimal Clock", "Ivory time & date", "Minimal Clock"),
    MEDIA_DECK("media_deck", "Media Deck", "Art & clean controls", "Clean Media Deck"),
    SYSTEM_PILL("system_pill", "System Pill", "Battery, RAM & disk", "System Pill")
}

object WidgetTemplates {

    private const val CARD_BG = "#E6141416"
    private const val CARD_BORDER = "#24E1E0DC"
    private const val SURFACE_CHIP = "#FF1E1E22"
    private const val SURFACE_BTN = "#FF26262C"
    private const val INK_PRIMARY = "#E1E0DC"
    private const val INK_SECONDARY = "#989792"
    private const val INK_MUTED = "#6E6D6A"
    private const val INK_ON_ACCENT = "#0B0B0D"
    private const val TRACK_DARK = "#FF2A2A30"

    private const val ICON_PREV = "M6 6h2v12H6zm3.5 6l8.5 6V6z"
    private const val ICON_NEXT = "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"
    private const val ICON_MUSIC = "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z"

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
            WidgetCanvasPreset.SLOT_2X1, WidgetCanvasPreset.SLOT_4X1 -> 22f
            WidgetCanvasPreset.SLOT_4X4 -> 28f
            else -> 24f
        }

        val canvas = CanvasSpec(
            width = w,
            height = h,
            cornerRadius = corner,
            backgroundColor = CARD_BG
        )

        val borderLayer = ShapeLayer(
            shape = "rect",
            x = 0.75f,
            y = 0.75f,
            width = w - 1.5f,
            height = h - 1.5f,
            cornerRadius = (corner - 0.75f).coerceAtLeast(0f),
            strokeColor = CARD_BORDER,
            strokeWidth = 1.2f
        )

        return when (template) {
            WidgetStarterTemplate.BLANK -> WidgetPreset(
                schemaVersion = 2,
                id = slug,
                name = cleanName,
                author = "Aether Studio",
                canvas = canvas.copy(backgroundColor = "#00000000"),
                layers = emptyList(),
                touchZones = emptyList()
            )

            WidgetStarterTemplate.MINIMAL_CLOCK -> buildMinimalClock(
                id = slug,
                name = cleanName,
                canvas = canvas,
                borderLayer = borderLayer,
                preset = canvasPreset
            )

            WidgetStarterTemplate.MEDIA_DECK -> buildMediaDeck(
                id = slug,
                name = cleanName,
                canvas = canvas,
                borderLayer = borderLayer,
                preset = canvasPreset
            )

            WidgetStarterTemplate.SYSTEM_PILL -> buildSystemPill(
                id = slug,
                name = cleanName,
                canvas = canvas,
                borderLayer = borderLayer,
                preset = canvasPreset
            )
        }
    }

    private fun buildMinimalClock(
        id: String,
        name: String,
        canvas: CanvasSpec,
        borderLayer: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(borderLayer)

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                layers += TextLayer(
                    x = 16f,
                    y = 14f,
                    width = w - 32f,
                    height = 18f,
                    text = "{{day_short}} · {{month_short}} {{day_num}}",
                    fontSize = 11f,
                    fontWeight = "medium",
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
                    fontWeight = "light",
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
                    fontWeight = "light",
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
                    text = "BAT {{battery}}% · {{next_alarm_time}}",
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
                    fontWeight = "light",
                    color = INK_PRIMARY,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = -0.04f
                )
                layers += ShapeLayer(
                    shape = "line",
                    x = 64f,
                    y = 146f,
                    width = 72f,
                    height = 2f,
                    strokeColor = CARD_BORDER,
                    strokeWidth = 1.2f
                )
                layers += TextLayer(
                    x = 18f,
                    y = 156f,
                    width = w - 36f,
                    height = 20f,
                    text = "{{battery}}% · {{battery_state}}",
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
                    fontWeight = "light",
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
                    text = "BATTERY {{battery}}%  ·  ALARM {{next_alarm_time}}",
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
                    fontWeight = "light",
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
                    shape = "line",
                    x = 120f,
                    y = 282f,
                    width = 160f,
                    height = 2f,
                    strokeColor = CARD_BORDER,
                    strokeWidth = 1.2f
                )
                layers += TextLayer(
                    x = 32f,
                    y = 310f,
                    width = w - 64f,
                    height = 24f,
                    text = "BAT {{battery}}%  ·  RAM {{ram_used}}  ·  {{storage_free}} FREE",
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
                    id = "refresh_clock",
                    x = 0f,
                    y = 0f,
                    width = w,
                    height = h,
                    action = RefreshAction
                )
            )
        )
    }

    private fun buildMediaDeck(
        id: String,
        name: String,
        canvas: CanvasSpec,
        borderLayer: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(borderLayer)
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
                    y = 16f,
                    width = 94f,
                    height = 22f,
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
                    y = 36f,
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
                    shape = "circle",
                    x = 104f,
                    y = 56f,
                    width = 32f,
                    height = 32f,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 104f,
                    y = 56f,
                    width = 32f,
                    height = 32f,
                    text = "{{media_play_icon}}",
                    fontSize = 13f,
                    fontWeight = "bold",
                    color = INK_ON_ACCENT,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 144f,
                    y = 56f,
                    width = 32f,
                    height = 32f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 152f,
                    y = 64f,
                    width = 16f,
                    height = 16f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_NEXT,
                    fillColor = INK_PRIMARY
                )
                zones += TouchZone("open_media", 10f, 10f, 82f, 80f, OpenMediaAppAction)
                zones += TouchZone("play_pause", 98f, 52f, 42f, 40f, MediaPlayPauseAction)
                zones += TouchZone("next", 142f, 52f, 42f, 40f, MediaNextAction)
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
                    y = 22f,
                    width = 156f,
                    height = 26f,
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
                    y = 50f,
                    width = 156f,
                    height = 22f,
                    text = "{{media_artist}}",
                    fontSize = 12f,
                    fontWeight = "normal",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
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
                layers += ShapeLayer(
                    shape = "circle",
                    x = 304f,
                    y = 29f,
                    width = 42f,
                    height = 42f,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 304f,
                    y = 29f,
                    width = 42f,
                    height = 42f,
                    text = "{{media_play_icon}}",
                    fontSize = 16f,
                    fontWeight = "bold",
                    color = INK_ON_ACCENT,
                    align = "center",
                    verticalAlign = "center"
                )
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
                zones += TouchZone("open_media", 12f, 12f, 240f, 76f, OpenMediaAppAction)
                zones += TouchZone("prev", 258f, 24f, 44f, 52f, MediaPrevAction)
                zones += TouchZone("play_pause", 302f, 24f, 46f, 52f, MediaPlayPauseAction)
                zones += TouchZone("next", 350f, 24f, 44f, 52f, MediaNextAction)
            }

            WidgetCanvasPreset.SLOT_2X2 -> {
                layers += ShapeLayer(
                    shape = "rect",
                    x = 18f,
                    y = 16f,
                    width = 64f,
                    height = 64f,
                    cornerRadius = 16f,
                    fillColor = SURFACE_CHIP
                )
                layers += PathLayer(
                    x = 38f,
                    y = 36f,
                    width = 24f,
                    height = 24f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_MUSIC,
                    fillColor = INK_MUTED
                )
                layers += ImageLayer(
                    x = 18f,
                    y = 16f,
                    width = 64f,
                    height = 64f,
                    src = "{{media_art}}",
                    scaleType = "crop",
                    cornerRadius = 16f
                )
                layers += TextLayer(
                    x = 92f,
                    y = 20f,
                    width = 92f,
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
                    x = 18f,
                    y = 88f,
                    width = w - 36f,
                    height = 26f,
                    text = "{{media_title}}",
                    fontSize = 15f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += TextLayer(
                    x = 18f,
                    y = 114f,
                    width = w - 36f,
                    height = 20f,
                    text = "{{media_artist}}",
                    fontSize = 12f,
                    fontWeight = "normal",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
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
                layers += ShapeLayer(
                    shape = "circle",
                    x = 78f,
                    y = 143f,
                    width = 44f,
                    height = 44f,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 78f,
                    y = 143f,
                    width = 44f,
                    height = 44f,
                    text = "{{media_play_icon}}",
                    fontSize = 16f,
                    fontWeight = "bold",
                    color = INK_ON_ACCENT,
                    align = "center",
                    verticalAlign = "center"
                )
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
                zones += TouchZone("open_media", 14f, 14f, 172f, 120f, OpenMediaAppAction)
                zones += TouchZone("prev", 18f, 140f, 50f, 50f, MediaPrevAction)
                zones += TouchZone("play_pause", 74f, 138f, 52f, 52f, MediaPlayPauseAction)
                zones += TouchZone("next", 132f, 140f, 50f, 50f, MediaNextAction)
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
                    y = 22f,
                    width = 192f,
                    height = 18f,
                    text = "{{media_state}}",
                    fontSize = 10.5f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.16f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 186f,
                    y = 44f,
                    width = 192f,
                    height = 46f,
                    text = "{{media_title}}",
                    fontSize = 18f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "top",
                    maxLines = 2
                )
                layers += TextLayer(
                    x = 186f,
                    y = 92f,
                    width = 192f,
                    height = 20f,
                    text = "{{media_artist}}",
                    fontSize = 13f,
                    fontWeight = "normal",
                    color = INK_SECONDARY,
                    align = "left",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 190f,
                    y = 124f,
                    width = 44f,
                    height = 44f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 201f,
                    y = 135f,
                    width = 22f,
                    height = 22f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_PREV,
                    fillColor = INK_PRIMARY
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 250f,
                    y = 120f,
                    width = 52f,
                    height = 52f,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 250f,
                    y = 120f,
                    width = 52f,
                    height = 52f,
                    text = "{{media_play_icon}}",
                    fontSize = 19f,
                    fontWeight = "bold",
                    color = INK_ON_ACCENT,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 318f,
                    y = 124f,
                    width = 44f,
                    height = 44f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 329f,
                    y = 135f,
                    width = 22f,
                    height = 22f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_NEXT,
                    fillColor = INK_PRIMARY
                )
                zones += TouchZone("open_media", 16f, 16f, 156f, 158f, OpenMediaAppAction)
                zones += TouchZone("prev", 184f, 118f, 56f, 56f, MediaPrevAction)
                zones += TouchZone("play_pause", 246f, 116f, 60f, 60f, MediaPlayPauseAction)
                zones += TouchZone("next", 312f, 118f, 56f, 56f, MediaNextAction)
            }

            WidgetCanvasPreset.SLOT_4X4 -> {
                layers += ShapeLayer(
                    shape = "rect",
                    x = 96f,
                    y = 28f,
                    width = 208f,
                    height = 208f,
                    cornerRadius = 24f,
                    fillColor = SURFACE_CHIP
                )
                layers += PathLayer(
                    x = 172f,
                    y = 104f,
                    width = 56f,
                    height = 56f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_MUSIC,
                    fillColor = INK_MUTED
                )
                layers += ImageLayer(
                    x = 96f,
                    y = 28f,
                    width = 208f,
                    height = 208f,
                    src = "{{media_art}}",
                    scaleType = "crop",
                    cornerRadius = 24f
                )
                layers += TextLayer(
                    x = 32f,
                    y = 248f,
                    width = w - 64f,
                    height = 18f,
                    text = "{{media_state}}",
                    fontSize = 11f,
                    fontWeight = "bold",
                    color = INK_MUTED,
                    align = "center",
                    verticalAlign = "center",
                    letterSpacing = 0.18f,
                    uppercase = true
                )
                layers += TextLayer(
                    x = 28f,
                    y = 268f,
                    width = w - 56f,
                    height = 30f,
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
                    y = 298f,
                    width = w - 56f,
                    height = 22f,
                    text = "{{media_artist}}",
                    fontSize = 14f,
                    fontWeight = "normal",
                    color = INK_SECONDARY,
                    align = "center",
                    verticalAlign = "center",
                    maxLines = 1
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 96f,
                    y = 330f,
                    width = 48f,
                    height = 48f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 108f,
                    y = 342f,
                    width = 24f,
                    height = 24f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_PREV,
                    fillColor = INK_PRIMARY
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 171f,
                    y = 325f,
                    width = 58f,
                    height = 58f,
                    fillColor = INK_PRIMARY
                )
                layers += TextLayer(
                    x = 171f,
                    y = 325f,
                    width = 58f,
                    height = 58f,
                    text = "{{media_play_icon}}",
                    fontSize = 22f,
                    fontWeight = "bold",
                    color = INK_ON_ACCENT,
                    align = "center",
                    verticalAlign = "center"
                )
                layers += ShapeLayer(
                    shape = "circle",
                    x = 256f,
                    y = 330f,
                    width = 48f,
                    height = 48f,
                    fillColor = SURFACE_BTN
                )
                layers += PathLayer(
                    x = 268f,
                    y = 342f,
                    width = 24f,
                    height = 24f,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    pathData = ICON_NEXT,
                    fillColor = INK_PRIMARY
                )
                zones += TouchZone("open_media", 60f, 24f, 280f, 224f, OpenMediaAppAction)
                zones += TouchZone("prev", 90f, 324f, 60f, 60f, MediaPrevAction)
                zones += TouchZone("play_pause", 166f, 320f, 68f, 68f, MediaPlayPauseAction)
                zones += TouchZone("next", 250f, 324f, 60f, 60f, MediaNextAction)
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
        borderLayer: ShapeLayer,
        preset: WidgetCanvasPreset
    ): WidgetPreset {
        val w = canvas.width
        val h = canvas.height
        val layers = mutableListOf<WidgetLayer>(borderLayer)

        when (preset) {
            WidgetCanvasPreset.SLOT_2X1 -> {
                layers += ShapeLayer(
                    shape = "arc",
                    x = 16f,
                    y = 18f,
                    width = 64f,
                    height = 64f,
                    strokeColor = INK_PRIMARY,
                    trackColor = TRACK_DARK,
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
                    trackColor = TRACK_DARK,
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
                    text = "MEMORY",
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
                    trackColor = TRACK_DARK,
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
                    trackColor = TRACK_DARK,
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
                    text = "MEMORY  ·  {{ram_used}}",
                    fontSize = 11.5f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.10f
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 176f,
                    y = 54f,
                    width = 198f,
                    height = 8f,
                    cornerRadius = 4f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_DARK,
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
                    letterSpacing = 0.10f
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 176f,
                    y = 106f,
                    width = 198f,
                    height = 8f,
                    cornerRadius = 4f,
                    fillColor = INK_SECONDARY,
                    trackColor = TRACK_DARK,
                    progressToken = "{{storage_pct}}"
                )
                layers += TextLayer(
                    x = 176f,
                    y = 136f,
                    width = 198f,
                    height = 20f,
                    text = "TEMP {{battery_temp}}  ·  DAY {{day_short}}",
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
                    trackColor = TRACK_DARK,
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
                    text = "MEMORY  ·  {{ram_used}}",
                    fontSize = 12f,
                    fontWeight = "semibold",
                    color = INK_PRIMARY,
                    align = "left",
                    verticalAlign = "center",
                    letterSpacing = 0.12f
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 36f,
                    y = 274f,
                    width = w - 72f,
                    height = 10f,
                    cornerRadius = 5f,
                    fillColor = INK_PRIMARY,
                    trackColor = TRACK_DARK,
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
                    letterSpacing = 0.12f
                )
                layers += ShapeLayer(
                    shape = "bar",
                    x = 36f,
                    y = 330f,
                    width = w - 72f,
                    height = 10f,
                    cornerRadius = 5f,
                    fillColor = INK_SECONDARY,
                    trackColor = TRACK_DARK,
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
