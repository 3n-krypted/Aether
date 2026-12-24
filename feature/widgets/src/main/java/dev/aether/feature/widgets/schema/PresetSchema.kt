package dev.aether.feature.widgets.schema

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import java.util.Locale

@Serializable
data class WidgetGlobal(
    val name: String,
    val type: String = "text", // "color" | "number" | "switch" | "text" | "font" | "formula"
    val value: String = ""
)

@Serializable
data class WidgetPreset(
    val schemaVersion: Int = 2,
    val id: String = "widget",
    val name: String = "Widget",
    val author: String = "",
    val canvas: CanvasSpec = CanvasSpec(),
    val layers: List<WidgetLayer> = emptyList(),
    val touchZones: List<TouchZone> = emptyList(),
    val globals: List<WidgetGlobal> = emptyList()
)

@Serializable
data class GradientSpec(
    val type: String = "linear",
    val angle: Float = 135f,
    val colors: List<String> = emptyList(),
    val stops: List<Float>? = null
)

@Serializable
data class CanvasSpec(
    val width: Float = 400f,
    val height: Float = 200f,
    val cornerRadius: Float = 24f,
    val backgroundColor: String = "#E61C1C1E",
    val backgroundGradient: GradientSpec? = null
)

@Serializable
data class ShadowSpec(
    val radius: Float = 0f,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val color: String = "#40000000"
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed interface WidgetLayer {
    val x: Float
    val y: Float
    val width: Float
    val height: Float
    val locked: Boolean
    val flipX: Boolean
    val flipY: Boolean
    val visibleWhen: String?
}

@Serializable
@SerialName("shape")
data class ShapeLayer(
    val shape: String = "rect",
    override val x: Float = 0f,
    override val y: Float = 0f,
    override val width: Float = 100f,
    override val height: Float = 100f,
    val cornerRadius: Float = 0f,
    val fillColor: String? = null,
    val fillGradient: GradientSpec? = null,
    val strokeColor: String? = null,
    val strokeGradient: GradientSpec? = null,
    val trackColor: String? = null,
    val strokeWidth: Float = 0f,
    val strokeCap: String = "round",
    val strokeDash: Float = 0f,
    val strokeDashGap: Float = 0f,
    val startAngle: Float = -90f,
    val sweepAngle: Float = 360f,
    val progressToken: String? = null,
    val alpha: Float = 1f,
    val rotation: String? = null,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    val shadow: ShadowSpec? = null,
    val blendMode: String = "normal",
    val segments: Int = 0,
    val segmentGap: Float = 4f,
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null,
    val maskMode: String = "none", // "none" | "clip_next" | "clip_all" | "invert_next" | "invert_all"
    val fillImage: String? = null,
    val fillImageScaleType: String = "crop",
    val fillImageBlur: Float = 0f,
    val fillImageDim: Float = 0f,
    val fillImageGrayscale: Boolean = false
) : WidgetLayer

@Serializable
@SerialName("path")
data class PathLayer(
    override val x: Float = 0f,
    override val y: Float = 0f,
    override val width: Float = 100f,
    override val height: Float = 100f,
    val viewportWidth: Float = 100f,
    val viewportHeight: Float = 100f,
    val pathData: String,
    val fillColor: String? = null,
    val fillGradient: GradientSpec? = null,
    val fillType: String = "nonZero",
    val strokeColor: String? = null,
    val strokeGradient: GradientSpec? = null,
    val strokeWidth: Float = 0f,
    val strokeCap: String = "round",
    val strokeDash: Float = 0f,
    val strokeDashGap: Float = 0f,
    val alpha: Float = 1f,
    val rotation: String? = null,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    val shadow: ShadowSpec? = null,
    val blendMode: String = "normal",
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null
) : WidgetLayer

@Serializable
@SerialName("text")
data class TextLayer(
    override val x: Float = 0f,
    override val y: Float = 0f,
    override val width: Float = 200f,
    override val height: Float = 40f,
    val text: String = "",
    val font: String? = null,
    val fontSize: Float = 18f,
    val fontWeight: String = "normal",
    val color: String = "#FFFFFF",
    val fillGradient: GradientSpec? = null,
    val strokeColor: String? = null,
    val strokeWidth: Float = 0f,
    val align: String = "left",
    val verticalAlign: String = "top",
    val maxLines: Int = 1,
    val letterSpacing: Float = 0f,
    val lineSpacingMultiplier: Float = 1.0f,
    val uppercase: Boolean = false,
    val alpha: Float = 1f,
    val rotation: String? = null,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    val shadow: ShadowSpec? = null,
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null,
    val curveRadius: Float = 0f,
    val maskMode: String = "none" // "none" | "clip_next" | "clip_all" | "invert_next" | "invert_all"
) : WidgetLayer

@Serializable
@SerialName("image")
data class ImageLayer(
    override val x: Float = 0f,
    override val y: Float = 0f,
    override val width: Float = 48f,
    override val height: Float = 48f,
    val src: String,
    val fallbackSrc: String? = null,
    val scaleType: String = "crop",
    val cornerRadius: Float = 0f,
    val alpha: Float = 1f,
    val tint: String? = null,
    val rotation: String? = null,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    val blurRadius: Float = 0f,
    val dimAmount: Float = 0f,
    val grayscale: Boolean = false,
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null
) : WidgetLayer

@Serializable
@SerialName("group")
data class GroupLayer(
    val name: String = "Group",
    override val x: Float = 0f,
    override val y: Float = 0f,
    override val width: Float = 100f,
    override val height: Float = 100f,
    val children: List<WidgetLayer> = emptyList(),
    val alpha: Float = 1f,
    val rotation: String? = null,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    val blendMode: String = "normal",
    val tintColor: String? = null,
    val sharedStrokeColor: String? = null,
    val sharedStrokeWidth: Float? = null,
    val layoutMode: String = "free", // "free" | "row" | "column"
    val spacing: Float = 0f,
    val alignItems: String = "center", // "start" | "center" | "end"
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null
) : WidgetLayer

@Serializable
data class TouchZone(
    val id: String = "zone",
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 100f,
    val height: Float = 100f,
    val action: TouchAction
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed interface TouchAction

@Serializable
@SerialName("launch_app")
data class LaunchAppAction(val packageName: String) : TouchAction

@Serializable
@SerialName("refresh")
data object RefreshAction : TouchAction

@Serializable
@SerialName("toggle_state")
data class ToggleStateAction(val key: String) : TouchAction

@Serializable
@SerialName("open_uri")
data class OpenUriAction(val uri: String) : TouchAction

@Serializable
@SerialName("media_play_pause")
data object MediaPlayPauseAction : TouchAction

@Serializable
@SerialName("media_next")
data object MediaNextAction : TouchAction

@Serializable
@SerialName("media_prev")
data object MediaPrevAction : TouchAction

@Serializable
@SerialName("open_media_app")
data object OpenMediaAppAction : TouchAction

@Serializable
@SerialName("volume_up")
data object VolumeUpAction : TouchAction

@Serializable
@SerialName("volume_down")
data object VolumeDownAction : TouchAction

data class PresetDecodeReport(
    val preset: WidgetPreset,
    val skippedLayers: Int = 0,
    val skippedTouchZones: Int = 0,
    val repairedCount: Int = 0
)

object PresetJson {
    val serializer = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    val prettySerializer = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = false
        prettyPrint = true
    }

    private val shapeAliasMap = mapOf(
        "rect" to "rect",
        "rectangle" to "rect",
        "box" to "rect",
        "rounded_rect" to "rect",
        "circle" to "circle",
        "oval" to "circle",
        "ellipse" to "circle",
        "pill" to "pill",
        "capsule" to "pill",
        "arc" to "arc",
        "ring" to "arc",
        "bar" to "bar",
        "progress" to "bar",
        "line" to "line",
        "divider" to "line",
        "triangle" to "triangle",
        "tri" to "triangle",
        "right_triangle" to "right_triangle",
        "righttriangle" to "right_triangle",
        "rtriangle" to "right_triangle",
        "hexagon" to "hexagon",
        "hex" to "hexagon",
        "polygon" to "hexagon",
        "slice" to "slice",
        "pie" to "slice",
        "wedge" to "slice",
        "sector" to "slice"
    )

    fun decode(raw: String): WidgetPreset = decodeWithRepair(raw).preset

    fun prettyPrint(raw: String): String {
        val sanitized = sanitizeJsonText(raw)
        val elem = serializer.parseToJsonElement(sanitized)
        return prettySerializer.encodeToString(JsonElement.serializer(), elem)
    }

    fun decodeWithRepair(raw: String): PresetDecodeReport {
        val sanitized = sanitizeJsonText(raw)
        val rootElement = runCatching { serializer.parseToJsonElement(sanitized) }
            .getOrElse { err ->
                val msg = err.message?.substringBefore('\n')?.take(110) ?: "Syntax error"
                throw IllegalArgumentException("Invalid JSON syntax: $msg")
            }

        val rootObj = rootElement as? JsonObject
            ?: throw IllegalArgumentException("Widget JSON must start with a '{ ... }' object")

        var repairs = 0
        val schemaVersion = (rootObj["schemaVersion"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 2
        val id = (rootObj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: "widget"
        val name = (rootObj["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: (rootObj["title"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.also { repairs++ }
            ?: "Widget"
        val author = (rootObj["author"] as? JsonPrimitive)?.contentOrNull ?: ""

        val canvasObj = (rootObj["canvas"] as? JsonObject)
        val canvas = if (canvasObj != null) {
            val repairedCanvas = repairCanvasObject(canvasObj)
            if (repairedCanvas !== canvasObj) repairs++
            runCatching { serializer.decodeFromJsonElement<CanvasSpec>(repairedCanvas) }
                .getOrElse { CanvasSpec() }
        } else {
            CanvasSpec()
        }

        val rawLayers = rootObj["layers"] as? JsonArray
        val decodedLayers = mutableListOf<WidgetLayer>()
        var skippedLayers = 0

        if (rawLayers != null) {
            for (item in rawLayers) {
                val obj = item as? JsonObject
                if (obj == null) {
                    skippedLayers++
                    continue
                }
                val (repairedLayer, didRepair) = repairLayerObject(obj)
                if (didRepair) repairs++
                val decoded = runCatching {
                    serializer.decodeFromJsonElement<WidgetLayer>(repairedLayer)
                }.getOrNull()
                if (decoded != null) {
                    decodedLayers.add(decoded)
                } else {
                    skippedLayers++
                }
            }
        }

        if (rawLayers != null && rawLayers.isNotEmpty() && decodedLayers.isEmpty()) {
            throw IllegalArgumentException(
                "No valid layers found. Check layer 'type' (shape, text, path, image) and required fields."
            )
        }

        val rawZones = rootObj["touchZones"] as? JsonArray
        val decodedZones = mutableListOf<TouchZone>()
        var skippedZones = 0

        if (rawZones != null) {
            rawZones.forEachIndexed { idx, item ->
                val obj = item as? JsonObject
                if (obj == null) {
                    skippedZones++
                    return@forEachIndexed
                }
                val (repairedZone, didRepair) = repairTouchZoneObject(obj, idx + 1)
                if (didRepair) repairs++
                val decoded = runCatching {
                    serializer.decodeFromJsonElement<TouchZone>(repairedZone)
                }.getOrNull()
                if (decoded != null) {
                    decodedZones.add(decoded)
                } else {
                    skippedZones++
                }
            }
        }

        val rawGlobals = rootObj["globals"] as? JsonArray
        val decodedGlobals = mutableListOf<WidgetGlobal>()
        if (rawGlobals != null) {
            for (item in rawGlobals) {
                val decoded = runCatching {
                    serializer.decodeFromJsonElement<WidgetGlobal>(item)
                }.getOrNull()
                if (decoded != null && decoded.name.isNotBlank()) {
                    decodedGlobals.add(decoded)
                }
            }
        }

        val preset = WidgetPreset(
            schemaVersion = schemaVersion,
            id = id,
            name = name,
            author = author,
            canvas = canvas,
            layers = decodedLayers,
            touchZones = decodedZones,
            globals = decodedGlobals
        )

        return PresetDecodeReport(
            preset = preset,
            skippedLayers = skippedLayers,
            skippedTouchZones = skippedZones,
            repairedCount = repairs
        )
    }

    fun sanitizeJsonText(raw: String): String {
        val noBom = raw.trimStart('\uFEFF').trim()
        val noComments = stripCommentsOutsideStrings(noBom)
        return stripTrailingCommasOutsideStrings(noComments)
    }

    private fun stripCommentsOutsideStrings(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        val n = input.length
        var inString = false
        var escaped = false

        while (i < n) {
            val ch = input[i]
            if (inString) {
                sb.append(ch)
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                i++
            } else {
                if (ch == '"') {
                    inString = true
                    sb.append(ch)
                    i++
                } else if (ch == '/' && i + 1 < n && input[i + 1] == '/') {
                    i += 2
                    while (i < n && input[i] != '\n' && input[i] != '\r') i++
                } else if (ch == '/' && i + 1 < n && input[i + 1] == '*') {
                    i += 2
                    while (i + 1 < n && !(input[i] == '*' && input[i + 1] == '/')) i++
                    if (i + 1 < n) i += 2
                } else {
                    sb.append(ch)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun stripTrailingCommasOutsideStrings(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        val n = input.length
        var inString = false
        var escaped = false

        while (i < n) {
            val ch = input[i]
            if (inString) {
                sb.append(ch)
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                i++
            } else {
                if (ch == '"') {
                    inString = true
                    sb.append(ch)
                    i++
                } else if (ch == ',') {
                    var j = i + 1
                    while (j < n && input[j].isWhitespace()) j++
                    if (j < n && (input[j] == '}' || input[j] == ']')) {
                        i++
                    } else {
                        sb.append(ch)
                        i++
                    }
                } else {
                    sb.append(ch)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun repairCanvasObject(obj: JsonObject): JsonObject {
        val map = obj.toMutableMap()
        var changed = false

        if ("backgroundColor" !in map || map["backgroundColor"] is JsonNull) {
            val alias = map["bg"] ?: map["background"] ?: map["color"]
            if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                map["backgroundColor"] = alias
                changed = true
            }
        }
        if ("cornerRadius" !in map || map["cornerRadius"] is JsonNull) {
            val alias = map["radius"]
            if (alias is JsonPrimitive && alias !is JsonNull) {
                map["cornerRadius"] = alias
                changed = true
            }
        }
        return if (changed) JsonObject(map) else obj
    }

    private fun repairLayerObject(obj: JsonObject): Pair<JsonObject, Boolean> {
        val map = obj.toMutableMap()
        var changed = false

        val rawType = (map["type"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.US).orEmpty()
        val mappedShape = shapeAliasMap[rawType]
        when {
            mappedShape != null -> {
                map["type"] = JsonPrimitive("shape")
                if ("shape" !in map || map["shape"] is JsonNull) {
                    map["shape"] = JsonPrimitive(mappedShape)
                }
                changed = true
            }
            rawType == "svg" || rawType == "vector" || rawType == "icon" -> {
                map["type"] = JsonPrimitive("path")
                changed = true
            }
            rawType == "label" -> {
                map["type"] = JsonPrimitive("text")
                changed = true
            }
            rawType == "img" || rawType == "bitmap" || rawType == "photo" -> {
                map["type"] = JsonPrimitive("image")
                changed = true
            }
        }

        val finalType = (map["type"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.US).orEmpty()

        val rot = map["rotation"]
        if (rot is JsonPrimitive && !rot.isString && rot !is JsonNull) {
            map["rotation"] = JsonPrimitive(rot.content)
            changed = true
        }

        if ("alpha" !in map && map["opacity"] is JsonPrimitive) {
            map["alpha"] = map["opacity"]!!
            changed = true
        }
        if ("fillColor" !in map && map["fill"] is JsonPrimitive) {
            map["fillColor"] = map["fill"]!!
            changed = true
        }
        if ("strokeColor" !in map && map["stroke"] is JsonPrimitive) {
            map["strokeColor"] = map["stroke"]!!
            changed = true
        }

        when (finalType) {
            "shape" -> {
                val shapeName = (map["shape"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.US)
                if (shapeName != null && shapeName in shapeAliasMap && shapeAliasMap[shapeName] != shapeName) {
                    map["shape"] = JsonPrimitive(shapeAliasMap[shapeName]!!)
                    changed = true
                }
                if ("cornerRadius" !in map && map["radius"] is JsonPrimitive) {
                    map["cornerRadius"] = map["radius"]!!
                    changed = true
                }
            }
            "path" -> {
                if ("pathData" !in map) {
                    val alias = map["d"] ?: map["path"]
                    if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                        map["pathData"] = alias
                        changed = true
                    }
                }
            }
            "text" -> {
                if ("text" !in map) {
                    val alias = map["content"] ?: map["value"] ?: map["label"]
                    if (alias is JsonPrimitive) {
                        map["text"] = alias
                        changed = true
                    }
                }
                if ("fontSize" !in map && map["size"] is JsonPrimitive) {
                    map["fontSize"] = map["size"]!!
                    changed = true
                }
                if ("fontWeight" !in map && map["weight"] is JsonPrimitive) {
                    map["fontWeight"] = map["weight"]!!
                    changed = true
                }
                if ("align" !in map && map["textAlign"] is JsonPrimitive) {
                    map["align"] = map["textAlign"]!!
                    changed = true
                }
                if ("strokeColor" !in map && map["outlineColor"] is JsonPrimitive) {
                    map["strokeColor"] = map["outlineColor"]!!
                    changed = true
                }
                if ("strokeWidth" !in map && map["outlineWidth"] is JsonPrimitive) {
                    map["strokeWidth"] = map["outlineWidth"]!!
                    changed = true
                }
            }
            "image" -> {
                if ("src" !in map) {
                    val alias = map["url"] ?: map["path"] ?: map["source"]
                    if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                        map["src"] = alias
                        changed = true
                    }
                }
                if ("cornerRadius" !in map && map["radius"] is JsonPrimitive) {
                    map["cornerRadius"] = map["radius"]!!
                    changed = true
                }
            }
            "group" -> {
                val rawKids = map["children"] as? JsonArray
                if (rawKids != null) {
                    var kidChanged = false
                    val repairedKids = rawKids.mapNotNull { elem ->
                        val obj = elem as? JsonObject ?: return@mapNotNull null
                        val (fixed, didFix) = repairLayerObject(obj)
                        if (didFix) kidChanged = true
                        fixed
                    }
                    if (kidChanged) {
                        map["children"] = JsonArray(repairedKids)
                        changed = true
                    }
                }
            }
        }

        val nonNullKeys = setOf(
            "x", "y", "width", "height", "cornerRadius", "strokeWidth", "strokeCap",
            "startAngle", "sweepAngle", "alpha", "pivotX", "pivotY", "viewportWidth",
            "viewportHeight", "fillType", "fontSize", "fontWeight", "color", "align",
            "verticalAlign", "maxLines", "letterSpacing", "lineSpacingMultiplier",
            "uppercase", "scaleType", "shape", "text", "blendMode", "segments",
            "segmentGap", "blurRadius", "dimAmount", "grayscale", "locked", "flipX", "flipY",
            "maskMode", "fillImageScaleType", "fillImageBlur", "fillImageDim", "fillImageGrayscale",
            "curveRadius", "strokeDash", "strokeDashGap"
        )
        for (k in nonNullKeys) {
            if (map[k] is JsonNull) {
                map.remove(k)
                changed = true
            }
        }

        return (if (changed) JsonObject(map) else obj) to changed
    }

    private fun repairTouchZoneObject(obj: JsonObject, index: Int): Pair<JsonObject, Boolean> {
        val map = obj.toMutableMap()
        var changed = false

        if ("id" !in map || map["id"] is JsonNull || (map["id"] as? JsonPrimitive)?.contentOrNull.isNullOrBlank()) {
            map["id"] = JsonPrimitive("tz_$index")
            changed = true
        }

        val actionObj = map["action"] as? JsonObject
        if (actionObj != null) {
            val actMap = actionObj.toMutableMap()
            var actChanged = false
            val rawType = (actMap["type"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase(Locale.US).orEmpty()
            val mappedType = when (rawType) {
                "open_app", "launch", "app" -> "launch_app"
                "open_url", "open_link", "url", "link" -> "open_uri"
                "play_pause", "play", "pause" -> "media_play_pause"
                "next", "skip_next" -> "media_next"
                "prev", "previous", "skip_prev" -> "media_prev"
                "open_music", "music", "open_player" -> "open_media_app"
                "vol_up", "volume_up" -> "volume_up"
                "vol_down", "volume_down" -> "volume_down"
                else -> rawType
            }
            if (mappedType != rawType && mappedType.isNotBlank()) {
                actMap["type"] = JsonPrimitive(mappedType)
                actChanged = true
            }
            if (mappedType == "launch_app" && "packageName" !in actMap) {
                val alias = actMap["package"] ?: actMap["pkg"] ?: actMap["app"]
                if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                    actMap["packageName"] = alias
                    actChanged = true
                }
            }
            if (mappedType == "open_uri" && "uri" !in actMap) {
                val alias = actMap["url"] ?: actMap["link"]
                if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                    actMap["uri"] = alias
                    actChanged = true
                }
            }
            if (actChanged) {
                map["action"] = JsonObject(actMap)
                changed = true
            }
        }

        return (if (changed) JsonObject(map) else obj) to changed
    }
}
