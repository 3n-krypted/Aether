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
data class WidgetPaletteSpec(
    val name: String? = null,
    val active: Map<String, String> = emptyMap(),
    val contrast: Map<String, String> = emptyMap()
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
    val globals: List<WidgetGlobal> = emptyList(),
    val clockFormat: String? = null, // "12h" | "24h" | null
    val defaultTapAction: TouchAction? = null,
    val palette: WidgetPaletteSpec? = null
) {
    /**
     * Merges optional per-layer `onTap` shorthands (resolved recursively through `GroupLayer`s)
     * with explicit `touchZones`. Explicit `touchZones` appear last so they win tie-breakers.
     */
    fun effectiveTouchZones(): List<TouchZone> {
        val compiled = mutableListOf<TouchZone>()
        var idx = 0
        fun collect(list: List<WidgetLayer>, offsetX: Float, offsetY: Float) {
            for (layer in list) {
                val absX = offsetX + layer.x
                val absY = offsetY + layer.y
                val tap = layer.onTap
                if (tap != null) {
                    compiled.add(
                        TouchZone(
                            id = "layer_tap_${idx++}",
                            x = absX,
                            y = absY,
                            width = layer.width,
                            height = layer.height,
                            action = tap
                        )
                    )
                }
                if (layer is GroupLayer) {
                    collect(layer.children, absX, absY)
                }
            }
        }
        collect(layers, 0f, 0f)
        return if (compiled.isEmpty()) touchZones else compiled + touchZones
    }
}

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
    val animX: String?
    val animY: String?
    val onTap: TouchAction?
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
    val removeColor: String = "none",
    val segments: Int = 0,
    val segmentGap: Float = 4f,
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null,
    override val animX: String? = null,
    override val animY: String? = null,
    override val onTap: TouchAction? = null,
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
    val removeColor: String = "none",
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null,
    override val animX: String? = null,
    override val animY: String? = null,
    override val onTap: TouchAction? = null,
    val maskMode: String = "none" // "none" | "clip_next" | "clip_all" | "invert_next" | "invert_all"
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
    override val animX: String? = null,
    override val animY: String? = null,
    override val onTap: TouchAction? = null,
    val curveRadius: Float = 0f,
    val blendMode: String = "normal",
    val removeColor: String = "none",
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
    val blendMode: String = "normal",
    val removeColor: String = "none",
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null,
    override val animX: String? = null,
    override val animY: String? = null,
    override val onTap: TouchAction? = null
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
    val removeColor: String = "none",
    val tintColor: String? = null,
    val sharedStrokeColor: String? = null,
    val sharedStrokeWidth: Float? = null,
    val layoutMode: String = "free", // "free" | "row" | "column"
    val spacing: Float = 0f,
    val alignItems: String = "center", // "start" | "center" | "end"
    override val locked: Boolean = false,
    override val flipX: Boolean = false,
    override val flipY: Boolean = false,
    override val visibleWhen: String? = null,
    override val animX: String? = null,
    override val animY: String? = null,
    override val onTap: TouchAction? = null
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
data class OpenUriAction(
    val uri: String,
    val fallbackUri: String? = null
) : TouchAction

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

@Serializable
@SerialName("toggle_wifi")
data object ToggleWifiAction : TouchAction

@Serializable
@SerialName("toggle_bluetooth")
data object ToggleBluetoothAction : TouchAction

@Serializable
@SerialName("toggle_data")
data object ToggleDataAction : TouchAction

@Serializable
@SerialName("toggle_flashlight")
data object ToggleFlashlightAction : TouchAction

@Serializable
@SerialName("toggle_airplane")
data object ToggleAirplaneAction : TouchAction

@Serializable
@SerialName("toggle_dnd")
data object ToggleDndAction : TouchAction

@Serializable
@SerialName("toggle_dark_mode")
data object ToggleDarkModeAction : TouchAction

@Serializable
@SerialName("toggle_power_save")
data object TogglePowerSaveAction : TouchAction

@Serializable
@SerialName("toggle_auto_rotate")
data object ToggleAutoRotateAction : TouchAction

@Serializable
@SerialName("toggle_location")
data object ToggleLocationAction : TouchAction

@Serializable
@SerialName("toggle_nfc")
data object ToggleNfcAction : TouchAction

@Serializable
@SerialName("toggle_auto_brightness")
data object ToggleAutoBrightnessAction : TouchAction

@Serializable
@SerialName("toggle_ringer")
data object ToggleRingerAction : TouchAction

@Serializable
@SerialName("cycle_state")
data class CycleStateAction(val key: String, val count: Int = 2) : TouchAction

@Serializable
@SerialName("refresh_weather")
data object RefreshWeatherAction : TouchAction

data class PresetDecodeReport(
    val preset: WidgetPreset,
    val skippedLayers: Int = 0,
    val skippedTouchZones: Int = 0,
    val repairedCount: Int = 0,
    val skipReasons: List<String> = emptyList(),
    val rootWasWrapped: Boolean = false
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

        var rootObj = rootElement as? JsonObject
            ?: throw IllegalArgumentException("Widget JSON must start with a '{ ... }' object")

        var repairs = 0
        var rootWasWrapped = false
        if ("layers" !in rootObj) {
            val wrapped = (rootObj["preset"] as? JsonObject) ?: (rootObj["widget"] as? JsonObject)
            if (wrapped != null && ("layers" in wrapped || "canvas" in wrapped)) {
                rootObj = wrapped
                repairs++
                rootWasWrapped = true
            }
        }

        val schemaVersion = primitiveString(rootObj["schemaVersion"])?.let {
            it.toIntOrNull() ?: it.toDoubleOrNull()?.toInt()
        } ?: 2
        val rawId = rootObj["id"]
        val id = primitiveString(rawId) ?: run {
            if (rawId != null && rawId !is JsonNull) repairs++
            "widget"
        }
        val name = primitiveString(rootObj["name"])
            ?: primitiveString(rootObj["title"])?.also { repairs++ }
            ?: "Widget"
        val author = primitiveString(rootObj["author"]) ?: ""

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
        val skipReasons = mutableListOf<String>()

        if (rawLayers != null) {
            rawLayers.forEachIndexed { idx, item ->
                val obj = item as? JsonObject
                if (obj == null) {
                    skippedLayers++
                    if (skipReasons.size < 3) skipReasons.add("layer #${idx + 1}: not an object")
                    return@forEachIndexed
                }
                val (decoded, layerRepairs, layerSkipped) = decodeLayerSafely(
                    obj = obj,
                    label = "layer #${idx + 1}",
                    skipReasons = skipReasons
                )
                repairs += layerRepairs
                skippedLayers += layerSkipped
                if (decoded != null) {
                    decodedLayers.add(decoded)
                }
            }
        }

        if (rawLayers != null && rawLayers.isNotEmpty() && decodedLayers.isEmpty()) {
            val detail = if (skipReasons.isNotEmpty()) " (${skipReasons.joinToString("; ")})" else ""
            throw IllegalArgumentException(
                "No valid layers found$detail. Allowed types: shape, text, path, image, group."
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

        val clockFormat = when (val rawClock = rootObj["clockFormat"]) {
            null, is JsonNull -> null
            else -> when (primitiveString(rawClock)?.lowercase(Locale.US)) {
                "12h", "12", "12hr" -> "12h"
                "24h", "24", "24hr" -> "24h"
                else -> {
                    repairs++
                    null
                }
            }
        }

        val rawDefaultTap = rootObj["defaultTapAction"]
        val defaultTapAction = if (rawDefaultTap == null || rawDefaultTap is JsonNull) {
            null
        } else {
            val (repairedAction, didRepair) = repairTouchActionElement(rawDefaultTap)
            if (didRepair) repairs++
            repairedAction?.let { elem ->
                runCatching { serializer.decodeFromJsonElement<TouchAction>(elem) }.getOrNull()
            } ?: run {
                repairs++
                null
            }
        }

        val rawPalette = rootObj["palette"]
        val decodedPalette = if (rawPalette == null || rawPalette is JsonNull) {
            null
        } else {
            runCatching {
                serializer.decodeFromJsonElement<WidgetPaletteSpec>(rawPalette)
            }.getOrNull()?.takeIf { it.active.isNotEmpty() || it.contrast.isNotEmpty() }
        }

        val preset = WidgetPreset(
            schemaVersion = schemaVersion,
            id = id,
            name = name,
            author = author,
            canvas = canvas,
            layers = decodedLayers,
            touchZones = decodedZones,
            globals = decodedGlobals,
            clockFormat = clockFormat,
            defaultTapAction = defaultTapAction,
            palette = decodedPalette
        )

        return PresetDecodeReport(
            preset = preset,
            skippedLayers = skippedLayers,
            skippedTouchZones = skippedZones,
            repairedCount = repairs,
            skipReasons = skipReasons,
            rootWasWrapped = rootWasWrapped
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

    private fun primitiveString(elem: JsonElement?): String? {
        val prim = elem as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        return prim.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun sanitizeGradientObject(elem: JsonElement?): Pair<JsonElement?, Boolean> {
        if (elem == null || elem is JsonNull) return null to false
        val obj = elem as? JsonObject ?: return null to true
        val rawColors = obj["colors"] as? JsonArray ?: return null to true
        val cleanColors = rawColors.mapNotNull { item ->
            primitiveString(item)?.let { JsonPrimitive(it) }
        }
        if (cleanColors.size < 2) return null to true
        val map = obj.toMutableMap()
        var changed = cleanColors.size != rawColors.size
        map["colors"] = JsonArray(cleanColors)
        val rawStops = map["stops"]
        if (rawStops != null) {
            val stopArr = rawStops as? JsonArray
            val validStops = stopArr != null &&
                stopArr.size == cleanColors.size &&
                stopArr.all { it is JsonPrimitive && it !is JsonNull && it.contentOrNull?.toFloatOrNull() != null }
            if (!validStops) {
                map.remove("stops")
                changed = true
            }
        }
        if (map["type"] is JsonNull) { map.remove("type"); changed = true }
        if (map["angle"] is JsonNull) { map.remove("angle"); changed = true }
        return (if (changed) JsonObject(map) else obj) to changed
    }

    private fun sanitizeShadowObject(elem: JsonElement?): Pair<JsonElement?, Boolean> {
        if (elem == null || elem is JsonNull) return null to false
        val obj = elem as? JsonObject ?: return null to true
        val map = obj.toMutableMap()
        var changed = false
        for (k in listOf("radius", "dx", "dy", "color")) {
            if (map[k] is JsonNull) {
                map.remove(k)
                changed = true
            }
        }
        return (if (changed) JsonObject(map) else obj) to changed
    }

    private fun decodeLayerSafely(
        obj: JsonObject,
        label: String,
        skipReasons: MutableList<String>
    ): Triple<WidgetLayer?, Int, Int> {
        val (repairedLayer, didRepair) = repairLayerObject(obj)
        var repairs = if (didRepair) 1 else 0
        var skipped = 0
        val layerType = primitiveString(repairedLayer["type"])?.lowercase(Locale.US).orEmpty()

        if (layerType == "group") {
            val rawKids = repairedLayer["children"] as? JsonArray
            val validKids = mutableListOf<WidgetLayer>()
            rawKids?.forEachIndexed { childIdx, childElem ->
                val childObj = childElem as? JsonObject
                if (childObj == null) {
                    skipped++
                    if (skipReasons.size < 3) skipReasons.add("$label child #${childIdx + 1}: not an object")
                    return@forEachIndexed
                }
                val (kid, kidRepairs, kidSkipped) = decodeLayerSafely(
                    obj = childObj,
                    label = "$label.${childIdx + 1}",
                    skipReasons = skipReasons
                )
                repairs += kidRepairs
                skipped += kidSkipped
                if (kid != null) validKids.add(kid)
            }
            val groupShellMap = repairedLayer.toMutableMap().apply {
                put("children", JsonArray(emptyList()))
            }
            val decodedGroup = runCatching {
                serializer.decodeFromJsonElement<WidgetLayer>(JsonObject(groupShellMap)) as? GroupLayer
            }.getOrElse { err ->
                skipped++
                if (skipReasons.size < 3) {
                    val msg = err.message?.substringBefore('\n')?.take(60) ?: "invalid fields"
                    skipReasons.add("$label (group): $msg")
                }
                return Triple(null, repairs, skipped)
            }
            return if (decodedGroup != null) {
                Triple(decodedGroup.copy(children = validKids), repairs, skipped)
            } else {
                skipped++
                if (skipReasons.size < 3) skipReasons.add("$label (group): invalid fields")
                Triple(null, repairs, skipped)
            }
        }

        val decoded = runCatching {
            serializer.decodeFromJsonElement<WidgetLayer>(repairedLayer)
        }.getOrElse { err ->
            skipped++
            if (skipReasons.size < 3) {
                val reason = when {
                    layerType.isEmpty() -> "missing type"
                    layerType !in setOf("shape", "text", "path", "image") -> "unknown type '$layerType'"
                    layerType == "path" && primitiveString(repairedLayer["pathData"]) == null -> "missing pathData"
                    layerType == "image" && primitiveString(repairedLayer["src"]) == null -> "missing src"
                    else -> err.message?.substringBefore('\n')?.take(60) ?: "invalid fields"
                }
                val tag = if (layerType.isNotEmpty()) " ($layerType)" else ""
                skipReasons.add("$label$tag: $reason")
            }
            null
        }
        return Triple(decoded, repairs, skipped)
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
        for (k in listOf("width", "height", "cornerRadius", "backgroundColor")) {
            if (map[k] is JsonNull) {
                map.remove(k)
                changed = true
            }
        }
        if ("backgroundGradient" in map) {
            val (fixedGrad, gradChanged) = sanitizeGradientObject(map["backgroundGradient"])
            if (gradChanged) {
                if (fixedGrad == null) map.remove("backgroundGradient") else map["backgroundGradient"] = fixedGrad
                changed = true
            }
        }
        return if (changed) JsonObject(map) else obj
    }

    private fun repairLayerObject(obj: JsonObject): Pair<JsonObject, Boolean> {
        val map = obj.toMutableMap()
        var changed = false

        var rawType = primitiveString(map["type"])?.lowercase(Locale.US).orEmpty()
        if (rawType.isEmpty()) {
            val inferred = when {
                "shape" in map -> "shape"
                "pathData" in map || "d" in map -> "path"
                "children" in map -> "group"
                "src" in map -> "image"
                "text" in map -> "text"
                else -> ""
            }
            if (inferred.isNotEmpty()) {
                map["type"] = JsonPrimitive(inferred)
                rawType = inferred
                changed = true
            }
        }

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
            rawType == "stack" || rawType == "hstack" || rawType == "row" || rawType == "vstack" || rawType == "column" -> {
                map["type"] = JsonPrimitive("group")
                if ("layoutMode" !in map || map["layoutMode"] is JsonNull) {
                    val mode = when (rawType) {
                        "hstack", "row" -> "row"
                        "vstack", "column" -> "column"
                        else -> "free"
                    }
                    map["layoutMode"] = JsonPrimitive(mode)
                }
                changed = true
            }
        }

        val finalType = primitiveString(map["type"])?.lowercase(Locale.US).orEmpty()

        val rot = map["rotation"]
        when {
            rot is JsonPrimitive && !rot.isString && rot !is JsonNull -> {
                map["rotation"] = JsonPrimitive(rot.content)
                changed = true
            }
            rot != null && rot !is JsonPrimitive -> {
                map.remove("rotation")
                changed = true
            }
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
        for (gk in listOf("fillGradient", "strokeGradient")) {
            if (gk in map) {
                val (fixedGrad, gradChanged) = sanitizeGradientObject(map[gk])
                if (gradChanged) {
                    if (fixedGrad == null) map.remove(gk) else map[gk] = fixedGrad
                    changed = true
                }
            }
        }
        if ("shadow" in map) {
            val (fixedShadow, shadowChanged) = sanitizeShadowObject(map["shadow"])
            if (shadowChanged) {
                if (fixedShadow == null) map.remove("shadow") else map["shadow"] = fixedShadow
                changed = true
            }
        }
        if ("onTap" in map) {
            val (fixedTap, tapChanged) = repairTouchActionElement(map["onTap"])
            if (fixedTap == null) {
                map.remove("onTap")
                changed = true
            } else if (tapChanged) {
                map["onTap"] = fixedTap
                changed = true
            }
        }

        when (finalType) {
            "shape" -> {
                val shapeName = primitiveString(map["shape"])?.lowercase(Locale.US)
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
                if ("children" !in map && map["layers"] is JsonArray) {
                    map["children"] = map["layers"]!!
                    changed = true
                }
                if ("spacing" !in map && map["gap"] is JsonPrimitive) {
                    map["spacing"] = map["gap"]!!
                    changed = true
                }
                if ("layoutMode" !in map && map["layout"] is JsonPrimitive) {
                    map["layoutMode"] = map["layout"]!!
                    changed = true
                }
                if ("alignItems" !in map && map["align"] is JsonPrimitive) {
                    map["alignItems"] = map["align"]!!
                    changed = true
                }
            }
        }

        val nonNullKeys = setOf(
            "x", "y", "width", "height", "cornerRadius", "strokeWidth", "strokeCap",
            "startAngle", "sweepAngle", "alpha", "pivotX", "pivotY", "viewportWidth",
            "viewportHeight", "fillType", "fontSize", "fontWeight", "color", "align",
            "verticalAlign", "maxLines", "letterSpacing", "lineSpacingMultiplier",
            "uppercase", "scaleType", "shape", "text", "blendMode", "removeColor", "segments",
            "segmentGap", "blurRadius", "dimAmount", "grayscale", "locked", "flipX", "flipY",
            "maskMode", "fillImageScaleType", "fillImageBlur", "fillImageDim", "fillImageGrayscale",
            "curveRadius", "strokeDash", "strokeDashGap",
            "name", "layoutMode", "spacing", "alignItems", "children"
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

        if (primitiveString(map["id"]) == null) {
            map["id"] = JsonPrimitive("tz_$index")
            changed = true
        }
        for (k in listOf("x", "y", "width", "height")) {
            if (map[k] is JsonNull) {
                map.remove(k)
                changed = true
            }
        }

        val rawAction = map["action"]
        val (repairedAction, actionChanged) = repairTouchActionElement(rawAction)
        if (repairedAction != null && actionChanged) {
            map["action"] = repairedAction
            changed = true
        }

        return (if (changed) JsonObject(map) else obj) to changed
    }

    private fun repairTouchActionElement(rawAction: JsonElement?): Pair<JsonElement?, Boolean> {
        var changed = false
        val actionObj = when (rawAction) {
            is JsonPrimitive -> primitiveString(rawAction)?.let {
                JsonObject(mapOf("type" to JsonPrimitive(it)))
            }?.also { changed = true }
            is JsonObject -> rawAction
            else -> null
        } ?: return null to false

        val actMap = actionObj.toMutableMap()
        var actChanged = false
        val rawType = primitiveString(actMap["type"])?.lowercase(Locale.US).orEmpty()
        val mappedType = when (rawType) {
            "open_app", "launch", "app" -> "launch_app"
            "open_url", "open_link", "url", "link" -> "open_uri"
            "play_pause", "play", "pause" -> "media_play_pause"
            "next", "skip_next" -> "media_next"
            "prev", "previous", "skip_prev" -> "media_prev"
            "open_music", "music", "open_player" -> "open_media_app"
            "vol_up", "volume_up" -> "volume_up"
            "vol_down", "volume_down" -> "volume_down"
            "wifi", "toggle_wifi", "wifi_toggle" -> "toggle_wifi"
            "bluetooth", "bt", "toggle_bluetooth", "toggle_bt" -> "toggle_bluetooth"
            "data", "mobile_data", "toggle_data", "toggle_mobile_data" -> "toggle_data"
            "flashlight", "torch", "toggle_flashlight", "toggle_torch" -> "toggle_flashlight"
            "airplane", "airplane_mode", "toggle_airplane", "toggle_airplane_mode" -> "toggle_airplane"
            "dnd", "do_not_disturb", "zen", "toggle_dnd" -> "toggle_dnd"
            "dark_mode", "dark", "night_mode", "toggle_dark_mode", "toggle_dark" -> "toggle_dark_mode"
            "power_save", "battery_saver", "saver", "toggle_power_save", "toggle_battery_saver" -> "toggle_power_save"
            "auto_rotate", "rotate", "rotation", "toggle_auto_rotate", "toggle_rotate" -> "toggle_auto_rotate"
            "location", "gps", "toggle_location", "toggle_gps" -> "toggle_location"
            "nfc", "toggle_nfc" -> "toggle_nfc"
            "auto_brightness", "autobrightness", "adaptive_brightness", "toggle_auto_brightness" -> "toggle_auto_brightness"
            "ringer", "sound_mode", "toggle_ringer", "cycle_ringer" -> "toggle_ringer"
            "cycle", "cycle_state", "next_page" -> "cycle_state"
            "weather_refresh", "refresh_weather" -> "refresh_weather"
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
        if (mappedType == "open_uri") {
            if ("uri" !in actMap) {
                val alias = actMap["url"] ?: actMap["link"]
                if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                    actMap["uri"] = alias
                    actChanged = true
                }
            }
            if ("fallbackUri" !in actMap) {
                val alias = actMap["fallback_uri"] ?: actMap["fallback_url"] ?: actMap["fallbackUrl"]
                if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                    actMap["fallbackUri"] = alias
                    actChanged = true
                }
            }
        }
        if (mappedType == "toggle_state" && "key" !in actMap) {
            val alias = actMap["state"] ?: actMap["name"] ?: actMap["id"]
            if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                actMap["key"] = alias
                actChanged = true
            }
        }
        if (mappedType == "cycle_state" && "key" !in actMap) {
            val alias = actMap["state"] ?: actMap["name"] ?: actMap["id"]
            if (alias is JsonPrimitive && !alias.contentOrNull.isNullOrBlank()) {
                actMap["key"] = alias
                actChanged = true
            }
        }
        return JsonObject(actMap) to (changed || actChanged)
    }
}
