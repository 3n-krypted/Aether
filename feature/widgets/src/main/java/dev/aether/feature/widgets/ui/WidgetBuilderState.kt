package dev.aether.feature.widgets.ui

import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface as AndroidTypeface
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.aether.feature.widgets.engine.WidgetCanvasRenderer
import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.GradientSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.ShadowSpec
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.TouchAction
import dev.aether.feature.widgets.schema.TouchZone
import dev.aether.feature.widgets.schema.WidgetCanvasPreset
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class BuilderLayerKind(val label: String) {
    TEXT("Text"),
    SHAPE("Shape"),
    PROGRESS("Progress"),
    IMAGE("Image"),
    SVG_ICON("SVG Icon")
}

internal enum class BuilderBlockKind(val label: String) {
    BATTERY_RING("Battery Ring"),
    ANALOG_CLOCK("Analog Clock"),
    MEDIA_PILL("Media Pill"),
    DATE_BADGE("Date Badge"),
    WEATHER_CARD("Weather Card"),
    AGENDA_CARD("Agenda Card")
}

internal enum class BuilderAnchor9(
    val shortLabel: String,
    val xFactor: Float,
    val yFactor: Float
) {
    TOP_LEFT("↖", 0f, 0f),
    TOP_CENTER("↑", 0.5f, 0f),
    TOP_RIGHT("↗", 1f, 0f),
    CENTER_LEFT("←", 0f, 0.5f),
    CENTER("•", 0.5f, 0.5f),
    CENTER_RIGHT("→", 1f, 0.5f),
    BOTTOM_LEFT("↙", 0f, 1f),
    BOTTOM_CENTER("↓", 0.5f, 1f),
    BOTTOM_RIGHT("↘", 1f, 1f)
}

private data class BuilderSnapshot(
    val preset: WidgetPreset,
    val selectedLayerIndex: Int?,
    val selectedChildIndex: Int? = null,
    val hiddenAlphaCache: Map<Int, Float>,
    val linkedZoneIds: Map<Int, String>
)

internal data class LayerStyleClipboard(
    val fillColor: String? = null,
    val fillGradient: GradientSpec? = null,
    val strokeColor: String? = null,
    val strokeGradient: GradientSpec? = null,
    val strokeWidth: Float = 0f,
    val strokeCap: String = "round",
    val strokeDash: Float = 0f,
    val strokeDashGap: Float = 0f,
    val cornerRadius: Float = 0f,
    val alpha: Float = 1f,
    val shadow: ShadowSpec? = null,
    val blendMode: String = "normal"
)

internal data class ParsedSvgSnippet(
    val pathData: String,
    val viewBoxW: Float,
    val viewBoxH: Float
)

internal fun parseSvgSnippet(raw: String): ParsedSvgSnippet? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null

    if (trimmed.contains("<svg", ignoreCase = true) || trimmed.contains("<path", ignoreCase = true)) {
        var vw = 24f
        var vh = 24f
        Regex("""viewBox\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
            val nums = m.groupValues[1].trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
            if (nums.size >= 4 && nums[2] > 0f && nums[3] > 0f) {
                vw = nums[2]
                vh = nums[3]
            }
        } ?: run {
            val wMatch = Regex("""\bwidth\s*=\s*["'](\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(trimmed)
            val hMatch = Regex("""\bheight\s*=\s*["'](\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(trimmed)
            val w = wMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()
            val h = hMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()
            if (w != null && h != null && w > 0f && h > 0f) {
                vw = w
                vh = h
            }
        }
        val dRegex = Regex("""\bd\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val paths = dRegex.findAll(trimmed).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
        if (paths.isEmpty()) return null
        return ParsedSvgSnippet(paths.joinToString(" "), vw, vh)
    }

    val first = trimmed.firstOrNull() ?: return null
    if (first in "MmLlHhVvCcSsQqTtAaZz") {
        return ParsedSvgSnippet(trimmed, 24f, 24f)
    }
    return null
}

@Stable
internal class WidgetBuilderState(initialPreset: WidgetPreset) {

    private companion object {
        const val MAX_HISTORY_STEPS = 30
        const val DEFAULT_SPARKLE_PATH =
            "M12 2L14.3 8.9L21.5 9.2L15.8 13.7L17.9 20.6L12 16.5L6.1 20.6L8.2 13.7L2.5 9.2L9.7 8.9Z"
    }

    var preset: WidgetPreset by mutableStateOf(initialPreset)
        private set

    var savedPreset: WidgetPreset by mutableStateOf(initialPreset)
        private set

    var selectedLayerIndex: Int? by mutableStateOf(null)
        private set

    var selectedChildIndex: Int? by mutableStateOf(null)
        private set

    var multiSelectedIndices: Set<Int> by mutableStateOf(emptySet())
        private set

    var snapEnabled: Boolean by mutableStateOf(true)
    var showTouchZones: Boolean by mutableStateOf(false)
    var showGrid: Boolean by mutableStateOf(false)
    var canvasZoom: Float by mutableFloatStateOf(1f)
    var canvasPanX: Float by mutableFloatStateOf(0f)
    var canvasPanY: Float by mutableFloatStateOf(0f)
    var copiedStyle: LayerStyleClipboard? by mutableStateOf(null)
    var recentColors: List<String> by mutableStateOf(emptyList())

    fun resetViewport() {
        canvasZoom = 1f
        canvasPanX = 0f
        canvasPanY = 0f
    }

    fun recordRecentColor(hex: String?) {
        val norm = normalizeBuilderHex(hex ?: return) ?: return
        if (recentColors.firstOrNull() == norm) return
        recentColors = (listOf(norm) + recentColors.filterNot { it == norm }).take(8)
    }

    private val hiddenAlphaCache = mutableStateMapOf<Int, Float>()
    private val linkedZoneIds = mutableStateMapOf<Int, String>()

    private val undoStack = ArrayDeque<BuilderSnapshot>()
    private val redoStack = ArrayDeque<BuilderSnapshot>()
    private var historyRevision by mutableIntStateOf(0)

    private var inTransaction: Boolean = false
    private var transactionStartSnapshot: BuilderSnapshot? = null

    val isDirty: Boolean
        get() = preset != savedPreset

    val canUndo: Boolean
        get() {
            @Suppress("UNUSED_EXPRESSION")
            historyRevision
            return undoStack.isNotEmpty()
        }

    val canRedo: Boolean
        get() {
            @Suppress("UNUSED_EXPRESSION")
            historyRevision
            return redoStack.isNotEmpty()
        }

    val selectedRootLayer: WidgetLayer?
        get() = selectedLayerIndex?.let { preset.layers.getOrNull(it) }

    val selectedLayer: WidgetLayer?
        get() {
            val root = selectedRootLayer ?: return null
            val childIdx = selectedChildIndex ?: return root
            return if (root is GroupLayer) root.children.getOrNull(childIdx) ?: root else root
        }

    val selectedLayerParentOffset: Pair<Float, Float>
        get() {
            val root = selectedRootLayer
            return if (selectedChildIndex != null && root is GroupLayer) {
                root.x to root.y
            } else {
                0f to 0f
            }
        }

    init {
        rebuildLinkedZoneIds(initialPreset)
    }

    private fun currentSnapshot(): BuilderSnapshot = BuilderSnapshot(
        preset = preset,
        selectedLayerIndex = selectedLayerIndex,
        selectedChildIndex = selectedChildIndex,
        hiddenAlphaCache = hiddenAlphaCache.toMap(),
        linkedZoneIds = linkedZoneIds.toMap()
    )

    private fun applySnapshot(snapshot: BuilderSnapshot) {
        preset = snapshot.preset
        val validRoot = snapshot.selectedLayerIndex?.takeIf { it in snapshot.preset.layers.indices }
        selectedLayerIndex = validRoot
        val rootLayer = validRoot?.let { snapshot.preset.layers.getOrNull(it) }
        selectedChildIndex = if (rootLayer is GroupLayer) {
            snapshot.selectedChildIndex?.takeIf { it in rootLayer.children.indices }
        } else {
            null
        }
        multiSelectedIndices = multiSelectedIndices.filter { it in snapshot.preset.layers.indices }.toSet()
        hiddenAlphaCache.clear()
        hiddenAlphaCache.putAll(snapshot.hiddenAlphaCache)
        linkedZoneIds.clear()
        linkedZoneIds.putAll(snapshot.linkedZoneIds)
    }

    private fun pushUndoSnapshot(snapshot: BuilderSnapshot) {
        if (undoStack.size >= MAX_HISTORY_STEPS) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
        historyRevision++
    }

    private fun commitMutation(inGesture: Boolean = false, mutate: () -> Unit) {
        if (inGesture) {
            if (!inTransaction) {
                beginGestureTransaction()
            }
            mutate()
            return
        }
        if (inTransaction) {
            mutate()
            return
        }
        val before = currentSnapshot()
        mutate()
        val after = currentSnapshot()
        if (after != before) {
            pushUndoSnapshot(before)
        }
    }

    fun beginGestureTransaction() {
        if (!inTransaction) {
            transactionStartSnapshot = currentSnapshot()
            inTransaction = true
        }
    }

    fun commitGestureTransaction() {
        if (!inTransaction) return
        inTransaction = false
        val start = transactionStartSnapshot
        transactionStartSnapshot = null
        if (start != null && currentSnapshot() != start) {
            pushUndoSnapshot(start)
        }
    }

    fun cancelGestureTransaction() {
        if (!inTransaction) return
        inTransaction = false
        val start = transactionStartSnapshot
        transactionStartSnapshot = null
        if (start != null) {
            applySnapshot(start)
        }
    }

    fun undo() {
        if (inTransaction) cancelGestureTransaction()
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(currentSnapshot())
        applySnapshot(prev)
        historyRevision++
    }

    fun redo() {
        if (inTransaction) cancelGestureTransaction()
        val next = redoStack.removeLastOrNull() ?: return
        if (undoStack.size >= MAX_HISTORY_STEPS) {
            undoStack.removeFirst()
        }
        undoStack.addLast(currentSnapshot())
        applySnapshot(next)
        historyRevision++
    }

    fun markSaved(saved: WidgetPreset = preset) {
        savedPreset = saved
        if (preset != saved) {
            preset = saved
        }
    }

    fun replacePresetUndoable(newPreset: WidgetPreset) {
        commitMutation {
            preset = newPreset
        }
    }

    fun syncFromExternal(newPreset: WidgetPreset, resetDirty: Boolean = true) {
        inTransaction = false
        transactionStartSnapshot = null
        undoStack.clear()
        redoStack.clear()
        preset = newPreset
        if (resetDirty) {
            savedPreset = newPreset
        }
        selectedLayerIndex = selectedLayerIndex?.takeIf { it in newPreset.layers.indices }
        selectedChildIndex = null
        multiSelectedIndices = emptySet()
        hiddenAlphaCache.clear()
        rebuildLinkedZoneIds(newPreset)
        historyRevision++
    }

    private fun rebuildLinkedZoneIds(sourcePreset: WidgetPreset) {
        linkedZoneIds.clear()
        val usedZoneIds = mutableSetOf<String>()
        sourcePreset.layers.forEachIndexed { idx, layer ->
            if (isOuterFrameBorderLayer(layer, sourcePreset.canvas)) return@forEachIndexed
            val match = sourcePreset.touchZones.firstOrNull { zone ->
                zone.id !in usedZoneIds &&
                    abs(zone.x - layer.x) <= 2f &&
                    abs(zone.y - layer.y) <= 2f &&
                    abs(zone.width - layer.width) <= 2f &&
                    abs(zone.height - layer.height) <= 2f
            }
            if (match != null) {
                linkedZoneIds[idx] = match.id
                usedZoneIds += match.id
            }
        }
    }

    fun selectLayer(index: Int?) {
        selectedLayerIndex = if (index != null && index in preset.layers.indices) index else null
        selectedChildIndex = null
    }

    fun selectGroupChild(groupIndex: Int, childIndex: Int) {
        val group = preset.layers.getOrNull(groupIndex) as? GroupLayer ?: return
        if (childIndex !in group.children.indices) return
        selectedLayerIndex = groupIndex
        selectedChildIndex = childIndex
        multiSelectedIndices = emptySet()
    }

    fun toggleMultiSelect(index: Int) {
        if (index !in preset.layers.indices) return
        multiSelectedIndices = if (index in multiSelectedIndices) {
            multiSelectedIndices - index
        } else {
            multiSelectedIndices + index
        }
    }

    fun clearMultiSelect() {
        multiSelectedIndices = emptySet()
    }

    fun groupSelectedLayers(): Boolean {
        val indices = multiSelectedIndices.filter { it in preset.layers.indices }.sorted()
        if (indices.size < 2) return false
        commitMutation {
            val targets = indices.map { preset.layers[it] }
            val minX = targets.minOf { it.x }
            val minY = targets.minOf { it.y }
            val maxR = targets.maxOf { it.x + it.width }
            val maxB = targets.maxOf { it.y + it.height }
            val groupW = max(12f, roundHalf(maxR - minX))
            val groupH = max(12f, roundHalf(maxB - minY))
            val relativeChildren = targets.map { child ->
                withBounds(child, roundHalf(child.x - minX), roundHalf(child.y - minY), child.width, child.height)
            }
            val group = GroupLayer(
                name = "Group (${relativeChildren.size})",
                x = roundHalf(minX),
                y = roundHalf(minY),
                width = groupW,
                height = groupH,
                children = relativeChildren
            )
            val insertAt = indices.last() - (indices.size - 1)
            val remaining = preset.layers.filterIndexed { idx, _ -> idx !in indices }.toMutableList()
            val safeInsert = insertAt.coerceIn(0, remaining.size)
            remaining.add(safeInsert, group)

            hiddenAlphaCache.clear()
            linkedZoneIds.clear()
            preset = preset.copy(layers = remaining)
            rebuildLinkedZoneIds(preset)
            multiSelectedIndices = emptySet()
            selectedLayerIndex = safeInsert
            selectedChildIndex = null
        }
        return true
    }

    fun ungroupSelectedLayer(): Boolean {
        val idx = selectedLayerIndex ?: return false
        val group = preset.layers.getOrNull(idx) as? GroupLayer ?: return false
        commitMutation {
            val restored = group.children.map { child ->
                withBounds(child, roundHalf(group.x + child.x), roundHalf(group.y + child.y), child.width, child.height)
            }
            val mutable = preset.layers.toMutableList()
            mutable.removeAt(idx)
            mutable.addAll(idx, restored)

            hiddenAlphaCache.clear()
            linkedZoneIds.clear()
            preset = preset.copy(layers = mutable)
            rebuildLinkedZoneIds(preset)
            selectedChildIndex = null
            selectedLayerIndex = if (restored.isNotEmpty()) idx else null
            multiSelectedIndices = emptySet()
        }
        return true
    }

    fun splitSelectedTextIntoGroup(): Boolean {
        val rootIdx = selectedLayerIndex ?: return false
        val rootLayer = preset.layers.getOrNull(rootIdx) ?: return false
        if (selectedChildIndex != null || rootLayer !is TextLayer) return false
        val parts = smartSplitTextParts(rootLayer.text)
        val nonBlankCount = parts.count { it.isNotBlank() }
        if (nonBlankCount < 2) return false

        commitMutation {
            val fontSize = rootLayer.fontSize.coerceAtLeast(4f)
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                textSize = fontSize
                letterSpacing = rootLayer.letterSpacing
                typeface = typefaceForWeight(rootLayer.fontWeight)
            }
            val strokePad = if (rootLayer.strokeWidth > 0f) rootLayer.strokeWidth + 1.5f else 1.5f
            val halfPad = strokePad * 0.5f
            val h = rootLayer.height.coerceAtLeast(fontSize * 1.15f)

            var cursorX = halfPad
            val children = mutableListOf<WidgetLayer>()
            parts.forEach { part ->
                val sample = sampleTextForMeasure(part, rootLayer.uppercase)
                val measured = paint.measureText(sample).coerceAtLeast(if (part.isBlank()) fontSize * 0.25f else 1f)
                if (part.isNotBlank()) {
                    val partW = roundHalf(max(4f, measured + strokePad))
                    val childX = roundHalf((cursorX - halfPad).coerceAtLeast(0f))
                    children += rootLayer.copy(
                        x = childX,
                        y = 0f,
                        width = partW,
                        height = h,
                        text = part,
                        align = "center",
                        rotation = null,
                        pivotX = 0.5f,
                        pivotY = 0.5f
                    )
                }
                cursorX += measured
            }

            if (children.size < 2) return@commitMutation

            val contentRight = children.maxOf { it.x + it.width }
            val finalGroupW = roundHalf(max(12f, max(contentRight, cursorX + halfPad)))
            val groupX = when (rootLayer.align.lowercase(Locale.US)) {
                "center" -> roundHalf(rootLayer.x + (rootLayer.width - finalGroupW) * 0.5f)
                "right" -> roundHalf(rootLayer.x + rootLayer.width - finalGroupW)
                else -> rootLayer.x
            }
            val groupLabel = when {
                rootLayer.text.contains("{{time:", ignoreCase = true) -> "Clock Group"
                else -> rootLayer.text.replace('\n', ' ').trim().take(16).ifBlank { "Split Text" }
            }
            val group = GroupLayer(
                name = groupLabel,
                x = groupX,
                y = rootLayer.y,
                width = finalGroupW,
                height = h,
                children = children,
                alpha = rootLayer.alpha,
                rotation = rootLayer.rotation,
                pivotX = rootLayer.pivotX,
                pivotY = rootLayer.pivotY,
                locked = rootLayer.locked,
                flipX = rootLayer.flipX,
                flipY = rootLayer.flipY,
                visibleWhen = rootLayer.visibleWhen
            )
            val mutable = preset.layers.toMutableList()
            mutable[rootIdx] = group
            preset = preset.copy(layers = mutable)
            selectedLayerIndex = rootIdx
            selectedChildIndex = 0
        }
        return true
    }

    private fun smartSplitTextParts(raw: String): List<String> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val timeMatch = Regex("""\{\{\s*time:([^}]+)\s*\}\}""", RegexOption.IGNORE_CASE).matchEntire(text)
        if (timeMatch != null) {
            val pattern = timeMatch.groupValues[1].trim()
            val segments = Regex("""(HH|hh|H|h|mm|m|ss|s|a|A|[^A-Za-z]+)""")
                .findAll(pattern)
                .map { it.value }
                .filter { it.isNotEmpty() }
                .toList()
            if (segments.count { it.isNotBlank() } >= 2) {
                return segments.map { seg ->
                    if (seg.any { it.isLetter() }) "{{time:$seg}}" else seg
                }
            }
        }
        val tokensAndText = Regex("""(\{\{[^}]+\}\}|\$[^$]+\$|.)""")
            .findAll(text)
            .map { it.value }
            .filter { it.isNotEmpty() }
            .toList()
        return if (tokensAndText.count { it.isNotBlank() } >= 2) tokensAndText else emptyList()
    }

    private fun sampleTextForMeasure(part: String, uppercase: Boolean): String {
        val lower = part.lowercase(Locale.US)
        return when {
            lower.startsWith("{{time:hh") || lower.startsWith("{{time:mm") ||
                lower.startsWith("{{time:ss") || lower.startsWith("{{time:h") ||
                lower.startsWith("{{time:m") || lower.startsWith("{{time:s") -> "88"
            lower.startsWith("{{time:a") || lower == "{{ampm}}" -> "PM"
            part.startsWith("{{") && part.endsWith("}}") -> "888"
            part.startsWith("$") && part.endsWith("$") -> "888"
            uppercase -> part.uppercase(Locale.getDefault())
            else -> part
        }
    }

    private fun typefaceForWeight(weight: String): AndroidTypeface = when (weight.lowercase(Locale.US)) {
        "bold", "extrabold", "black", "heavy" -> AndroidTypeface.create(AndroidTypeface.DEFAULT, AndroidTypeface.BOLD)
        "semibold", "medium" -> AndroidTypeface.create("sans-serif-medium", AndroidTypeface.NORMAL)
        "light" -> AndroidTypeface.create("sans-serif-light", AndroidTypeface.NORMAL)
        "thin" -> AndroidTypeface.create("sans-serif-thin", AndroidTypeface.NORMAL)
        else -> AndroidTypeface.DEFAULT
    }

    fun layerAlpha(layer: WidgetLayer): Float = when (layer) {
        is ShapeLayer -> layer.alpha
        is PathLayer -> layer.alpha
        is TextLayer -> layer.alpha
        is ImageLayer -> layer.alpha
        is GroupLayer -> layer.alpha
    }

    fun isLayerHidden(index: Int): Boolean {
        val layer = preset.layers.getOrNull(index) ?: return false
        return layerAlpha(layer) <= 0.005f
    }

    fun layerDisplayName(layer: WidgetLayer, index: Int): String = when (layer) {
        is TextLayer -> {
            val clean = layer.text.replace('\n', ' ').trim()
            if (clean.isBlank()) "Text ${index + 1}" else clean.take(22)
        }
        is ShapeLayer -> {
            if (isOuterFrameBorderLayer(layer)) {
                "Card Border"
            } else {
                val kind = layer.shape.lowercase(Locale.US)
                when (kind) {
                    "arc" -> if (!layer.progressToken.isNullOrBlank()) "Arc Progress" else "Arc"
                    "bar" -> if (!layer.progressToken.isNullOrBlank()) "Progress Bar" else "Bar"
                    "circle" -> "Circle"
                    "pill" -> "Pill"
                    "line" -> "Divider Line"
                    "triangle" -> "Triangle"
                    "right_triangle" -> "Right Triangle"
                    "hexagon" -> "Hexagon"
                    "slice" -> "Slice"
                    else -> "Rectangle"
                }
            }
        }
        is ImageLayer -> {
            if (layer.src.trim().equals("{{media_art}}", ignoreCase = true)) {
                "Album Art"
            } else {
                val base = layer.src.substringAfterLast('/').substringBeforeLast('.')
                if (base.isBlank()) "Image ${index + 1}" else base.take(20)
            }
        }
        is PathLayer -> "SVG Icon ${index + 1}"
        is GroupLayer -> layer.name.ifBlank { "Group ${index + 1}" }
    }

    fun isOuterFrameBorderLayer(
        layer: WidgetLayer,
        canvas: CanvasSpec = preset.canvas
    ): Boolean {
        if (layer !is ShapeLayer) return false
        if (!layer.shape.equals("rect", ignoreCase = true)) return false
        val coversCanvas = layer.x <= 4f &&
            layer.y <= 4f &&
            layer.width >= canvas.width - 8f &&
            layer.height >= canvas.height - 8f
        if (!coversCanvas) return false
        val fillTransparent = layer.fillGradient == null && (
            layer.fillColor.isNullOrBlank() ||
                (WidgetCanvasRenderer.parseColorOrNull(layer.fillColor)?.let { AndroidColor.alpha(it) == 0 } ?: true)
            )
        return fillTransparent && !layer.strokeColor.isNullOrBlank()
    }

    fun addLayer(kind: BuilderLayerKind) {
        commitMutation {
            val cw = preset.canvas.width.coerceAtLeast(40f)
            val ch = preset.canvas.height.coerceAtLeast(40f)
            val newLayer: WidgetLayer = when (kind) {
                BuilderLayerKind.TEXT -> {
                    val lw = min(180f, (cw - 24f).coerceAtLeast(40f))
                    val lh = min(40f, (ch - 16f).coerceAtLeast(20f))
                    TextLayer(
                        x = roundHalf((cw - lw) * 0.5f),
                        y = roundHalf((ch - lh) * 0.5f),
                        width = roundHalf(lw),
                        height = roundHalf(lh),
                        text = "Text",
                        fontSize = min(32f, lh * 0.78f).coerceAtLeast(12f),
                        fontWeight = "semibold",
                        color = "#E1E0DC",
                        align = "center",
                        verticalAlign = "center"
                    )
                }

                BuilderLayerKind.SHAPE -> {
                    val lw = min(120f, (cw * 0.45f).coerceAtLeast(32f))
                    val lh = min(64f, (ch * 0.45f).coerceAtLeast(28f))
                    ShapeLayer(
                        shape = "rect",
                        x = roundHalf((cw - lw) * 0.5f),
                        y = roundHalf((ch - lh) * 0.5f),
                        width = roundHalf(lw),
                        height = roundHalf(lh),
                        cornerRadius = 16f,
                        fillColor = "#FF26262C",
                        strokeColor = "#28E1E0DC",
                        strokeWidth = 1f
                    )
                }

                BuilderLayerKind.PROGRESS -> {
                    val lw = min(180f, (cw - 40f).coerceAtLeast(60f))
                    val lh = 10f
                    ShapeLayer(
                        shape = "bar",
                        x = roundHalf((cw - lw) * 0.5f),
                        y = roundHalf((ch - lh) * 0.5f),
                        width = roundHalf(lw),
                        height = lh,
                        cornerRadius = 5f,
                        fillColor = "#E1E0DC",
                        trackColor = "#FF2A2A30",
                        progressToken = "{{battery_pct}}"
                    )
                }

                BuilderLayerKind.IMAGE -> {
                    val side = min(72f, (min(cw, ch) * 0.65f).coerceAtLeast(32f))
                    ImageLayer(
                        x = roundHalf((cw - side) * 0.5f),
                        y = roundHalf((ch - side) * 0.5f),
                        width = roundHalf(side),
                        height = roundHalf(side),
                        src = "{{media_art}}",
                        scaleType = "crop",
                        cornerRadius = 16f
                    )
                }

                BuilderLayerKind.SVG_ICON -> {
                    val side = min(36f, (min(cw, ch) * 0.4f).coerceAtLeast(20f))
                    PathLayer(
                        x = roundHalf((cw - side) * 0.5f),
                        y = roundHalf((ch - side) * 0.5f),
                        width = roundHalf(side),
                        height = roundHalf(side),
                        viewportWidth = 24f,
                        viewportHeight = 24f,
                        pathData = DEFAULT_SPARKLE_PATH,
                        fillColor = "#E1E0DC"
                    )
                }
            }

            val updated = preset.layers + newLayer
            preset = preset.copy(layers = updated)
            selectedLayerIndex = updated.lastIndex
            selectedChildIndex = null
        }
    }

    fun moveLayerUp(index: Int = selectedLayerIndex ?: -1) {
        val childIdx = selectedChildIndex
        val rootLayer = preset.layers.getOrNull(index)
        if (index == selectedLayerIndex && childIdx != null && rootLayer is GroupLayer) {
            if (childIdx !in rootLayer.children.indices || childIdx >= rootLayer.children.lastIndex) return
            commitMutation {
                val target = childIdx + 1
                val mutableChildren = rootLayer.children.toMutableList()
                val item = mutableChildren[childIdx]
                mutableChildren[childIdx] = mutableChildren[target]
                mutableChildren[target] = item
                val mutableLayers = preset.layers.toMutableList()
                mutableLayers[index] = applyGroupLayout(rootLayer.copy(children = mutableChildren))
                preset = preset.copy(layers = mutableLayers)
                selectedChildIndex = target
            }
            return
        }
        if (index !in preset.layers.indices || index >= preset.layers.lastIndex) return
        commitMutation {
            val target = index + 1
            val mutable = preset.layers.toMutableList()
            val item = mutable[index]
            mutable[index] = mutable[target]
            mutable[target] = item
            swapMapEntries(hiddenAlphaCache, index, target)
            swapMapEntries(linkedZoneIds, index, target)
            preset = preset.copy(layers = mutable)
            if (selectedLayerIndex == index) {
                selectedLayerIndex = target
            } else if (selectedLayerIndex == target) {
                selectedLayerIndex = index
            }
        }
    }

    fun moveLayerDown(index: Int = selectedLayerIndex ?: -1) {
        val childIdx = selectedChildIndex
        val rootLayer = preset.layers.getOrNull(index)
        if (index == selectedLayerIndex && childIdx != null && rootLayer is GroupLayer) {
            if (childIdx !in rootLayer.children.indices || childIdx <= 0) return
            commitMutation {
                val target = childIdx - 1
                val mutableChildren = rootLayer.children.toMutableList()
                val item = mutableChildren[childIdx]
                mutableChildren[childIdx] = mutableChildren[target]
                mutableChildren[target] = item
                val mutableLayers = preset.layers.toMutableList()
                mutableLayers[index] = applyGroupLayout(rootLayer.copy(children = mutableChildren))
                preset = preset.copy(layers = mutableLayers)
                selectedChildIndex = target
            }
            return
        }
        if (index !in preset.layers.indices || index <= 0) return
        commitMutation {
            val target = index - 1
            val mutable = preset.layers.toMutableList()
            val item = mutable[index]
            mutable[index] = mutable[target]
            mutable[target] = item
            swapMapEntries(hiddenAlphaCache, index, target)
            swapMapEntries(linkedZoneIds, index, target)
            preset = preset.copy(layers = mutable)
            if (selectedLayerIndex == index) {
                selectedLayerIndex = target
            } else if (selectedLayerIndex == target) {
                selectedLayerIndex = index
            }
        }
    }

    fun duplicateSelectedLayer() {
        val index = selectedLayerIndex ?: return
        val rootLayer = preset.layers.getOrNull(index) ?: return
        val childIdx = selectedChildIndex
        if (childIdx != null && rootLayer is GroupLayer) {
            val sourceChild = rootLayer.children.getOrNull(childIdx) ?: return
            commitMutation {
                val copy = withBounds(sourceChild, roundHalf(sourceChild.x + 8f), roundHalf(sourceChild.y + 8f), sourceChild.width, sourceChild.height).let {
                    when (it) {
                        is ShapeLayer -> it.copy(locked = false)
                        is PathLayer -> it.copy(locked = false)
                        is TextLayer -> it.copy(locked = false)
                        is ImageLayer -> it.copy(locked = false)
                        is GroupLayer -> it.copy(locked = false)
                    }
                }
                val insertAt = childIdx + 1
                val mutableChildren = rootLayer.children.toMutableList()
                mutableChildren.add(insertAt, copy)
                val mutableLayers = preset.layers.toMutableList()
                mutableLayers[index] = rootLayer.copy(children = mutableChildren)
                preset = preset.copy(layers = mutableLayers)
                selectedChildIndex = insertAt
            }
            return
        }
        val source = rootLayer
        commitMutation {
            val maxX = (preset.canvas.width - source.width).coerceAtLeast(0f)
            val maxY = (preset.canvas.height - source.height).coerceAtLeast(0f)
            val nx = roundHalf((source.x + 12f).coerceIn(0f, maxX))
            val ny = roundHalf((source.y + 12f).coerceIn(0f, maxY))
            val copy = withBounds(source, nx, ny, source.width, source.height).let {
                when (it) {
                    is ShapeLayer -> it.copy(locked = false)
                    is PathLayer -> it.copy(locked = false)
                    is TextLayer -> it.copy(locked = false)
                    is ImageLayer -> it.copy(locked = false)
                    is GroupLayer -> it.copy(locked = false)
                }
            }
            val insertAt = index + 1
            val mutable = preset.layers.toMutableList()
            mutable.add(insertAt, copy)

            shiftIndicesUp(hiddenAlphaCache, insertAt)
            shiftIndicesUp(linkedZoneIds, insertAt)
            hiddenAlphaCache[index]?.let { hiddenAlphaCache[insertAt] = it }

            preset = preset.copy(layers = mutable)
            selectedLayerIndex = insertAt
        }
    }

    fun toggleLayerVisibility(index: Int = selectedLayerIndex ?: -1) {
        val layer = preset.layers.getOrNull(index) ?: return
        val childIdx = selectedChildIndex
        if (index == selectedLayerIndex && childIdx != null && layer is GroupLayer) {
            val child = layer.children.getOrNull(childIdx) ?: return
            commitMutation {
                val nextAlpha = if (layerAlpha(child) <= 0.005f) 1f else 0f
                val updatedChildren = layer.children.toMutableList()
                updatedChildren[childIdx] = withAlpha(child, nextAlpha)
                val updatedLayers = preset.layers.toMutableList()
                updatedLayers[index] = layer.copy(children = updatedChildren)
                preset = preset.copy(layers = updatedLayers)
            }
            return
        }
        commitMutation {
            val currentAlpha = layerAlpha(layer)
            val nextAlpha = if (currentAlpha <= 0.005f) {
                val restored = hiddenAlphaCache.remove(index) ?: 1f
                if (restored <= 0.05f) 1f else restored
            } else {
                hiddenAlphaCache[index] = currentAlpha
                0f
            }
            val updatedLayers = preset.layers.toMutableList()
            updatedLayers[index] = withAlpha(layer, nextAlpha)
            preset = preset.copy(layers = updatedLayers)
        }
    }

    fun toggleLayerLock(index: Int = selectedLayerIndex ?: -1) {
        val layer = preset.layers.getOrNull(index) ?: return
        commitMutation {
            val updatedLayers = preset.layers.toMutableList()
            updatedLayers[index] = when (layer) {
                is ShapeLayer -> layer.copy(locked = !layer.locked)
                is PathLayer -> layer.copy(locked = !layer.locked)
                is TextLayer -> layer.copy(locked = !layer.locked)
                is ImageLayer -> layer.copy(locked = !layer.locked)
                is GroupLayer -> layer.copy(locked = !layer.locked)
            }
            preset = preset.copy(layers = updatedLayers)
        }
    }

    fun deleteSelectedLayer() {
        val index = selectedLayerIndex ?: return
        if (index !in preset.layers.indices) return
        val childIdx = selectedChildIndex
        val rootLayer = preset.layers[index]
        if (childIdx != null && rootLayer is GroupLayer && childIdx in rootLayer.children.indices) {
            commitMutation {
                val mutableChildren = rootLayer.children.toMutableList()
                mutableChildren.removeAt(childIdx)
                if (mutableChildren.isEmpty()) {
                    val removedZoneId = linkedZoneIds.remove(index)
                    val mutableLayers = preset.layers.toMutableList()
                    mutableLayers.removeAt(index)
                    hiddenAlphaCache.remove(index)
                    shiftIndicesDown(hiddenAlphaCache, index)
                    shiftIndicesDown(linkedZoneIds, index)
                    val nextZones = if (removedZoneId != null) {
                        preset.touchZones.filterNot { it.id == removedZoneId }
                    } else preset.touchZones
                    preset = preset.copy(layers = mutableLayers, touchZones = nextZones)
                    selectedChildIndex = null
                    selectedLayerIndex = when {
                        mutableLayers.isEmpty() -> null
                        index < mutableLayers.size -> index
                        else -> mutableLayers.lastIndex
                    }
                } else {
                    val mutableLayers = preset.layers.toMutableList()
                    mutableLayers[index] = rootLayer.copy(children = mutableChildren)
                    preset = preset.copy(layers = mutableLayers)
                    selectedChildIndex = if (childIdx < mutableChildren.size) childIdx else mutableChildren.lastIndex
                }
            }
            return
        }
        commitMutation {
            val removedZoneId = linkedZoneIds.remove(index)
            val mutableLayers = preset.layers.toMutableList()
            mutableLayers.removeAt(index)

            hiddenAlphaCache.remove(index)
            shiftIndicesDown(hiddenAlphaCache, index)
            shiftIndicesDown(linkedZoneIds, index)

            val nextZones = if (removedZoneId != null) {
                preset.touchZones.filterNot { it.id == removedZoneId }
            } else {
                preset.touchZones
            }

            preset = preset.copy(layers = mutableLayers, touchZones = nextZones)
            selectedLayerIndex = when {
                mutableLayers.isEmpty() -> null
                index < mutableLayers.size -> index
                else -> mutableLayers.lastIndex
            }
        }
    }

    fun updateCanvas(inGesture: Boolean = false, transform: (CanvasSpec) -> CanvasSpec) {
        commitMutation(inGesture = inGesture) {
            preset = preset.copy(canvas = transform(preset.canvas))
        }
    }

    fun resizeCanvasPreset(canvasPreset: WidgetCanvasPreset) {
        commitMutation {
            val oldCanvas = preset.canvas
            val newW = canvasPreset.width
            val newH = canvasPreset.height
            val newCorner = when (canvasPreset) {
                WidgetCanvasPreset.SLOT_2X1, WidgetCanvasPreset.SLOT_4X1 -> 22f
                WidgetCanvasPreset.SLOT_4X4 -> 28f
                else -> 24f
            }
            val newCanvas = oldCanvas.copy(
                width = newW,
                height = newH,
                cornerRadius = newCorner
            )

            val updatedLayers = preset.layers.mapIndexed { idx, layer ->
                if (idx == 0 && isOuterFrameBorderLayer(layer, oldCanvas) && layer is ShapeLayer) {
                    layer.copy(
                        x = 0.75f,
                        y = 0.75f,
                        width = (newW - 1.5f).coerceAtLeast(10f),
                        height = (newH - 1.5f).coerceAtLeast(10f),
                        cornerRadius = (newCorner - 0.75f).coerceAtLeast(0f)
                    )
                } else {
                    layer
                }
            }
            preset = preset.copy(canvas = newCanvas, layers = updatedLayers)
        }
    }

    fun updateSelectedLayer(
        inGesture: Boolean = false,
        transform: (WidgetLayer) -> WidgetLayer
    ) {
        val index = selectedLayerIndex ?: return
        val currentRoot = preset.layers.getOrNull(index) ?: return
        val childIdx = selectedChildIndex
        if (childIdx != null && currentRoot is GroupLayer) {
            val currentChild = currentRoot.children.getOrNull(childIdx) ?: return
            commitMutation(inGesture = inGesture) {
                val nextChild = transform(currentChild)
                val updatedChildren = currentRoot.children.toMutableList()
                updatedChildren[childIdx] = nextChild
                val updatedLayers = preset.layers.toMutableList()
                updatedLayers[index] = applyGroupLayout(currentRoot.copy(children = updatedChildren))
                preset = preset.copy(layers = updatedLayers)
            }
            return
        }
        commitMutation(inGesture = inGesture) {
            val next = transform(currentRoot)
            val updatedLayers = preset.layers.toMutableList()
            updatedLayers[index] = next

            val boundsChanged = next.x != currentRoot.x ||
                next.y != currentRoot.y ||
                next.width != currentRoot.width ||
                next.height != currentRoot.height

            val nextZones = if (boundsChanged) {
                syncLinkedZoneBounds(index, next, preset.touchZones)
            } else {
                preset.touchZones
            }

            // Keep hiddenAlphaCache aligned if user explicitly raised alpha above 0
            if (layerAlpha(next) > 0.005f) {
                hiddenAlphaCache.remove(index)
            }

            preset = preset.copy(layers = updatedLayers, touchZones = nextZones)
        }
    }

    fun updateLayerBounds(
        index: Int,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        inGesture: Boolean = false,
        childIndex: Int? = null
    ) {
        val currentRoot = preset.layers.getOrNull(index) ?: return
        if (childIndex != null && currentRoot is GroupLayer) {
            val currentChild = currentRoot.children.getOrNull(childIndex) ?: return
            val isLine = currentChild is ShapeLayer && currentChild.shape.equals("line", ignoreCase = true)
            val minW = if (currentChild is TextLayer) 4f else 12f
            val safeW = roundHalf(max(minW, width))
            val safeH = roundHalf(max(if (isLine) 2f else 12f, height))
            val safeX = roundHalf(x)
            val safeY = roundHalf(y)
            commitMutation(inGesture = inGesture) {
                val updatedChildren = currentRoot.children.toMutableList()
                updatedChildren[childIndex] = withBounds(currentChild, safeX, safeY, safeW, safeH)
                val updatedLayers = preset.layers.toMutableList()
                updatedLayers[index] = applyGroupLayout(currentRoot.copy(children = updatedChildren))
                preset = preset.copy(layers = updatedLayers)
            }
            return
        }
        val isLine = currentRoot is ShapeLayer && currentRoot.shape.equals("line", ignoreCase = true)
        val minW = if (currentRoot is TextLayer) 4f else 12f
        val minH = if (isLine) 2f else 12f
        val safeW = roundHalf(max(minW, width))
        val safeH = roundHalf(max(minH, height))
        val safeX = roundHalf(x)
        val safeY = roundHalf(y)

        commitMutation(inGesture = inGesture) {
            val next = withBounds(currentRoot, safeX, safeY, safeW, safeH)
            val updatedLayers = preset.layers.toMutableList()
            updatedLayers[index] = next
            val nextZones = syncLinkedZoneBounds(index, next, preset.touchZones)
            preset = preset.copy(layers = updatedLayers, touchZones = nextZones)
        }
    }

    fun applyAnchorToSelectedLayer(anchor: BuilderAnchor9, inset: Float = 0f) {
        val index = selectedLayerIndex ?: return
        val layer = preset.layers.getOrNull(index) ?: return
        val safeInset = inset.coerceAtLeast(0f)
        val minX = safeInset
        val minY = safeInset
        val maxX = max(minX, preset.canvas.width - safeInset - layer.width)
        val maxY = max(minY, preset.canvas.height - safeInset - layer.height)
        val targetX = minX + (maxX - minX) * anchor.xFactor
        val targetY = minY + (maxY - minY) * anchor.yFactor
        updateLayerBounds(
            index = index,
            x = targetX,
            y = targetY,
            width = layer.width,
            height = layer.height
        )
    }

    fun updateSelectedLayerRotation(rotation: String?, inGesture: Boolean = false) {
        val normalized = rotation?.trim()?.takeIf { it.isNotEmpty() }
        updateSelectedLayer(inGesture = inGesture) { layer ->
            when (layer) {
                is ShapeLayer -> layer.copy(rotation = normalized)
                is PathLayer -> layer.copy(rotation = normalized)
                is TextLayer -> layer.copy(rotation = normalized)
                is ImageLayer -> layer.copy(rotation = normalized)
                is GroupLayer -> layer.copy(rotation = normalized)
            }
        }
    }

    fun updateSelectedLayerPivot(pivotX: Float, pivotY: Float) {
        val px = pivotX.coerceIn(0f, 1f)
        val py = pivotY.coerceIn(0f, 1f)
        updateSelectedLayer { layer ->
            when (layer) {
                is ShapeLayer -> layer.copy(pivotX = px, pivotY = py)
                is PathLayer -> layer.copy(pivotX = px, pivotY = py)
                is TextLayer -> layer.copy(pivotX = px, pivotY = py)
                is ImageLayer -> layer.copy(pivotX = px, pivotY = py)
                is GroupLayer -> layer.copy(pivotX = px, pivotY = py)
            }
        }
    }

    fun toggleSelectedLayerFlip(horizontal: Boolean) {
        updateSelectedLayer { layer ->
            val x = if (horizontal) !layer.flipX else layer.flipX
            val y = if (horizontal) layer.flipY else !layer.flipY
            when (layer) {
                is ShapeLayer -> layer.copy(flipX = x, flipY = y)
                is PathLayer -> layer.copy(flipX = x, flipY = y)
                is TextLayer -> layer.copy(flipX = x, flipY = y)
                is ImageLayer -> layer.copy(flipX = x, flipY = y)
                is GroupLayer -> layer.copy(flipX = x, flipY = y)
            }
        }
    }

    fun toggleSelectedLayerLock() {
        updateSelectedLayer { layer ->
            when (layer) {
                is ShapeLayer -> layer.copy(locked = !layer.locked)
                is PathLayer -> layer.copy(locked = !layer.locked)
                is TextLayer -> layer.copy(locked = !layer.locked)
                is ImageLayer -> layer.copy(locked = !layer.locked)
                is GroupLayer -> layer.copy(locked = !layer.locked)
            }
        }
    }

    fun linkedTouchZoneFor(layerIndex: Int): TouchZone? {
        val zoneId = linkedZoneIds[layerIndex] ?: return null
        return preset.touchZones.firstOrNull { it.id == zoneId }
    }

    fun isLayerLinkedToTouchZone(layerIndex: Int): Boolean = linkedTouchZoneFor(layerIndex) != null

    fun setSelectedLayerTouchLinked(
        linked: Boolean,
        defaultAction: TouchAction = RefreshAction
    ) {
        val index = selectedLayerIndex ?: return
        val layer = preset.layers.getOrNull(index) ?: return
        commitMutation {
            if (!linked) {
                val oldZoneId = linkedZoneIds.remove(index)
                if (oldZoneId != null) {
                    preset = preset.copy(
                        touchZones = preset.touchZones.filterNot { it.id == oldZoneId }
                    )
                }
            } else {
                val existing = linkedTouchZoneFor(index)
                if (existing != null) {
                    val synced = existing.copy(
                        x = layer.x,
                        y = layer.y,
                        width = layer.width,
                        height = layer.height
                    )
                    preset = preset.copy(
                        touchZones = preset.touchZones.map { if (it.id == existing.id) synced else it }
                    )
                } else {
                    val boundsMatch = preset.touchZones.firstOrNull { zone ->
                        zone.id !in linkedZoneIds.values &&
                            abs(zone.x - layer.x) <= 2f &&
                            abs(zone.y - layer.y) <= 2f &&
                            abs(zone.width - layer.width) <= 2f &&
                            abs(zone.height - layer.height) <= 2f
                    }
                    if (boundsMatch != null) {
                        linkedZoneIds[index] = boundsMatch.id
                        val synced = boundsMatch.copy(
                            x = layer.x,
                            y = layer.y,
                            width = layer.width,
                            height = layer.height
                        )
                        preset = preset.copy(
                            touchZones = preset.touchZones.map { if (it.id == boundsMatch.id) synced else it }
                        )
                    } else {
                        val newId = generateUniqueZoneId()
                        val newZone = TouchZone(
                            id = newId,
                            x = layer.x,
                            y = layer.y,
                            width = layer.width,
                            height = layer.height,
                            action = defaultAction
                        )
                        linkedZoneIds[index] = newId
                        preset = preset.copy(touchZones = preset.touchZones + newZone)
                    }
                }
            }
        }
    }

    fun updateSelectedLayerTouchAction(action: TouchAction) {
        val index = selectedLayerIndex ?: return
        val layer = preset.layers.getOrNull(index) ?: return
        commitMutation {
            val existing = linkedTouchZoneFor(index)
            if (existing != null) {
                val updated = existing.copy(
                    x = layer.x,
                    y = layer.y,
                    width = layer.width,
                    height = layer.height,
                    action = action
                )
                preset = preset.copy(
                    touchZones = preset.touchZones.map { if (it.id == existing.id) updated else it }
                )
            } else {
                val newId = generateUniqueZoneId()
                val newZone = TouchZone(
                    id = newId,
                    x = layer.x,
                    y = layer.y,
                    width = layer.width,
                    height = layer.height,
                    action = action
                )
                linkedZoneIds[index] = newId
                preset = preset.copy(touchZones = preset.touchZones + newZone)
            }
        }
    }

    fun removeTouchZone(zoneId: String) {
        commitMutation {
            val keysToRemove = linkedZoneIds.entries
                .filter { it.value == zoneId }
                .map { it.key }
            keysToRemove.forEach { linkedZoneIds.remove(it) }
            preset = preset.copy(touchZones = preset.touchZones.filterNot { it.id == zoneId })
        }
    }

    private fun generateUniqueZoneId(): String {
        val existingIds = preset.touchZones.mapTo(mutableSetOf()) { it.id }
        var suffix = preset.touchZones.size + 1
        while ("tz_layer_$suffix" in existingIds) {
            suffix++
        }
        return "tz_layer_$suffix"
    }

    private fun syncLinkedZoneBounds(
        layerIndex: Int,
        layer: WidgetLayer,
        zones: List<TouchZone>
    ): List<TouchZone> {
        val zoneId = linkedZoneIds[layerIndex] ?: return zones
        return zones.map { zone ->
            if (zone.id == zoneId) {
                zone.copy(
                    x = layer.x,
                    y = layer.y,
                    width = layer.width,
                    height = layer.height
                )
            } else {
                zone
            }
        }
    }

    fun addShapeLayer(shapeKind: String) {
        val kind = shapeKind.trim().lowercase(Locale.US)
        commitMutation {
            val cw = preset.canvas.width.coerceAtLeast(40f)
            val ch = preset.canvas.height.coerceAtLeast(40f)
            val layer = when (kind) {
                "line" -> ShapeLayer(
                    shape = "line",
                    x = roundHalf((cw - min(160f, cw * 0.7f)) * 0.5f),
                    y = roundHalf(ch * 0.5f),
                    width = roundHalf(min(160f, cw * 0.7f)),
                    height = 2f,
                    strokeColor = "#FFE1E0DC",
                    strokeWidth = 2f
                )
                "arc" -> {
                    val side = roundHalf(min(96f, min(cw, ch) * 0.65f).coerceAtLeast(36f))
                    ShapeLayer(
                        shape = "arc",
                        x = roundHalf((cw - side) * 0.5f),
                        y = roundHalf((ch - side) * 0.5f),
                        width = side,
                        height = side,
                        strokeColor = "#FF5AC8FA",
                        trackColor = "#2EFFFFFF",
                        strokeWidth = 8f,
                        progressToken = "{{battery_pct}}"
                    )
                }
                "bar" -> {
                    val lw = roundHalf(min(180f, (cw - 40f).coerceAtLeast(60f)))
                    ShapeLayer(
                        shape = "bar",
                        x = roundHalf((cw - lw) * 0.5f),
                        y = roundHalf((ch - 10f) * 0.5f),
                        width = lw,
                        height = 10f,
                        cornerRadius = 5f,
                        fillColor = "#FFE1E0DC",
                        trackColor = "#FF2A2A30",
                        progressToken = "{{battery_pct}}"
                    )
                }
                "circle", "triangle", "right_triangle", "hexagon", "slice" -> {
                    val side = roundHalf(min(92f, min(cw, ch) * 0.62f).coerceAtLeast(36f))
                    ShapeLayer(
                        shape = kind,
                        x = roundHalf((cw - side) * 0.5f),
                        y = roundHalf((ch - side) * 0.5f),
                        width = side,
                        height = side,
                        fillColor = "#FF2E2E36",
                        strokeColor = "#FFE1E0DC",
                        strokeWidth = 1.5f,
                        sweepAngle = if (kind == "slice") 240f else 360f
                    )
                }
                else -> {
                    val lw = roundHalf(min(128f, (cw * 0.48f).coerceAtLeast(36f)))
                    val lh = roundHalf(min(64f, (ch * 0.45f).coerceAtLeast(28f)))
                    ShapeLayer(
                        shape = kind,
                        x = roundHalf((cw - lw) * 0.5f),
                        y = roundHalf((ch - lh) * 0.5f),
                        width = lw,
                        height = lh,
                        cornerRadius = if (kind == "pill") lh * 0.5f else 16f,
                        fillColor = "#FF26262C",
                        strokeColor = "#33E1E0DC",
                        strokeWidth = 1.5f
                    )
                }
            }
            preset = preset.copy(layers = preset.layers + layer)
            selectedLayerIndex = preset.layers.lastIndex
            selectedChildIndex = null
        }
    }

    fun addImportedImageLayer(relativePath: String, imgWidth: Int, imgHeight: Int) {
        if (relativePath.isBlank()) return
        commitMutation {
            val cw = preset.canvas.width.coerceAtLeast(40f)
            val ch = preset.canvas.height.coerceAtLeast(40f)
            val aspect = (imgWidth.coerceAtLeast(1).toFloat() / imgHeight.coerceAtLeast(1).toFloat())
                .coerceIn(0.25f, 4f)
            val maxW = (cw * 0.72f).coerceAtLeast(32f)
            val maxH = (ch * 0.72f).coerceAtLeast(32f)
            val lw: Float
            val lh: Float
            if (maxW / maxH > aspect) {
                lh = maxH
                lw = maxH * aspect
            } else {
                lw = maxW
                lh = maxW / aspect
            }
            val safeW = roundHalf(lw.coerceAtLeast(24f))
            val safeH = roundHalf(lh.coerceAtLeast(24f))
            val layer = ImageLayer(
                x = roundHalf((cw - safeW) * 0.5f),
                y = roundHalf((ch - safeH) * 0.5f),
                width = safeW,
                height = safeH,
                src = relativePath,
                scaleType = "crop",
                cornerRadius = 16f
            )
            val updated = preset.layers + layer
            preset = preset.copy(layers = updated)
            selectedLayerIndex = updated.lastIndex
            selectedChildIndex = null
        }
    }

    fun addPathLayer(pathData: String, viewBoxW: Float = 24f, viewBoxH: Float = 24f) {
        if (pathData.isBlank()) return
        commitMutation {
            val cw = preset.canvas.width.coerceAtLeast(40f)
            val ch = preset.canvas.height.coerceAtLeast(40f)
            val aspect = (viewBoxW / viewBoxH.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
            val baseSide = min(56f, min(cw, ch) * 0.45f).coerceAtLeast(24f)
            val lw = roundHalf(if (aspect >= 1f) baseSide else baseSide * aspect)
            val lh = roundHalf(if (aspect >= 1f) baseSide / aspect else baseSide)
            val layer = PathLayer(
                x = roundHalf((cw - lw) * 0.5f),
                y = roundHalf((ch - lh) * 0.5f),
                width = lw,
                height = lh,
                viewportWidth = viewBoxW.coerceAtLeast(1f),
                viewportHeight = viewBoxH.coerceAtLeast(1f),
                pathData = pathData.trim(),
                fillColor = "#FFE1E0DC"
            )
            preset = preset.copy(layers = preset.layers + layer)
            selectedLayerIndex = preset.layers.lastIndex
            selectedChildIndex = null
        }
    }

    fun applyGroupLayout(group: GroupLayer): GroupLayer {
        val mode = group.layoutMode.lowercase(Locale.US)
        if ((mode != "row" && mode != "column") || group.children.isEmpty()) return group
        val gap = group.spacing.coerceAtLeast(0f)
        val crossSize = if (mode == "row") {
            group.children.maxOf { it.height }.coerceAtLeast(12f)
        } else {
            group.children.maxOf { it.width }.coerceAtLeast(12f)
        }
        var cursor = 0f
        val laidOut = group.children.map { child ->
            val nx: Float
            val ny: Float
            if (mode == "row") {
                nx = roundHalf(cursor)
                ny = roundHalf(
                    when (group.alignItems.lowercase(Locale.US)) {
                        "start" -> 0f
                        "end" -> (crossSize - child.height).coerceAtLeast(0f)
                        else -> (crossSize - child.height) * 0.5f
                    }
                )
                cursor += child.width + gap
            } else {
                ny = roundHalf(cursor)
                nx = roundHalf(
                    when (group.alignItems.lowercase(Locale.US)) {
                        "start" -> 0f
                        "end" -> (crossSize - child.width).coerceAtLeast(0f)
                        else -> (crossSize - child.width) * 0.5f
                    }
                )
                cursor += child.height + gap
            }
            withBounds(child, nx, ny, child.width, child.height)
        }
        val mainSize = (cursor - gap).coerceAtLeast(12f)
        val nextW = roundHalf(if (mode == "row") mainSize else crossSize)
        val nextH = roundHalf(if (mode == "row") crossSize else mainSize)
        return group.copy(children = laidOut, width = nextW, height = nextH)
    }

    fun updateSelectedGroupLayout(
        layoutMode: String? = null,
        spacing: Float? = null,
        alignItems: String? = null,
        inGesture: Boolean = false
    ) {
        updateSelectedLayer(inGesture = inGesture) { current ->
            if (current !is GroupLayer) return@updateSelectedLayer current
            val next = current.copy(
                layoutMode = layoutMode ?: current.layoutMode,
                spacing = spacing?.coerceIn(0f, 48f) ?: current.spacing,
                alignItems = alignItems ?: current.alignItems
            )
            applyGroupLayout(next)
        }
    }

    fun alignMultiSelected(mode: String) {
        val indices = multiSelectedIndices.filter { it in preset.layers.indices }
        if (indices.size < 2) return
        commitMutation {
            val targets = indices.map { preset.layers[it] }
            val minX = targets.minOf { it.x }
            val minY = targets.minOf { it.y }
            val maxR = targets.maxOf { it.x + it.width }
            val maxB = targets.maxOf { it.y + it.height }
            val midX = (minX + maxR) * 0.5f
            val midY = (minY + maxB) * 0.5f
            val mutable = preset.layers.toMutableList()
            indices.forEach { idx ->
                val l = mutable[idx]
                val nx = when (mode) {
                    "left" -> minX
                    "center_h" -> midX - l.width * 0.5f
                    "right" -> maxR - l.width
                    else -> l.x
                }
                val ny = when (mode) {
                    "top" -> minY
                    "center_v" -> midY - l.height * 0.5f
                    "bottom" -> maxB - l.height
                    else -> l.y
                }
                mutable[idx] = withBounds(l, roundHalf(nx), roundHalf(ny), l.width, l.height)
            }
            preset = preset.copy(layers = mutable)
        }
    }

    fun distributeMultiSelected(horizontal: Boolean) {
        val indices = multiSelectedIndices.filter { it in preset.layers.indices }
        if (indices.size < 3) return
        commitMutation {
            val sorted = indices.sortedBy { idx ->
                val l = preset.layers[idx]
                if (horizontal) l.x else l.y
            }
            val first = preset.layers[sorted.first()]
            val last = preset.layers[sorted.last()]
            val mutable = preset.layers.toMutableList()
            if (horizontal) {
                val totalSpan = (last.x + last.width) - first.x
                val totalItems = sorted.sumOf { preset.layers[it].width.toDouble() }.toFloat()
                val gap = (totalSpan - totalItems) / (sorted.size - 1)
                var cursor = first.x
                sorted.forEach { idx ->
                    val l = mutable[idx]
                    mutable[idx] = withBounds(l, roundHalf(cursor), l.y, l.width, l.height)
                    cursor += l.width + gap
                }
            } else {
                val totalSpan = (last.y + last.height) - first.y
                val totalItems = sorted.sumOf { preset.layers[it].height.toDouble() }.toFloat()
                val gap = (totalSpan - totalItems) / (sorted.size - 1)
                var cursor = first.y
                sorted.forEach { idx ->
                    val l = mutable[idx]
                    mutable[idx] = withBounds(l, l.x, roundHalf(cursor), l.width, l.height)
                    cursor += l.height + gap
                }
            }
            preset = preset.copy(layers = mutable)
        }
    }

    fun addPresetBlock(kind: BuilderBlockKind) {
        commitMutation {
            val cw = preset.canvas.width.coerceAtLeast(60f)
            val ch = preset.canvas.height.coerceAtLeast(60f)
            val group: GroupLayer = when (kind) {
                BuilderBlockKind.BATTERY_RING -> {
                    val s = roundHalf(min(cw, ch) * 0.56f).coerceIn(56f, 120f)
                    GroupLayer(
                        name = "Battery Ring",
                        x = roundHalf((cw - s) * 0.5f),
                        y = roundHalf((ch - s) * 0.5f),
                        width = s,
                        height = s,
                        children = listOf(
                            ShapeLayer(
                                shape = "arc",
                                x = 0f,
                                y = 0f,
                                width = s,
                                height = s,
                                strokeColor = "#FF30D158",
                                trackColor = "#33FFFFFF",
                                strokeWidth = roundHalf(s * 0.09f).coerceAtLeast(5f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                progressToken = "{{battery_pct}}"
                            ),
                            TextLayer(
                                x = 0f,
                                y = roundHalf(s * 0.28f),
                                width = s,
                                height = roundHalf(s * 0.30f),
                                text = "{{battery_full}}",
                                fontSize = roundHalf(s * 0.23f).coerceAtLeast(12f),
                                fontWeight = "bold",
                                color = "#FFE1E0DC",
                                align = "center",
                                verticalAlign = "center"
                            ),
                            TextLayer(
                                x = 0f,
                                y = roundHalf(s * 0.56f),
                                width = s,
                                height = roundHalf(s * 0.20f),
                                text = "{{charging_symbol}} BATT",
                                fontSize = roundHalf(s * 0.11f).coerceAtLeast(8f),
                                fontWeight = "semibold",
                                color = "#99E1E0DC",
                                align = "center",
                                verticalAlign = "center"
                            )
                        )
                    )
                }
                BuilderBlockKind.ANALOG_CLOCK -> {
                    val s = roundHalf(min(cw, ch) * 0.72f).coerceIn(68f, 140f)
                    val r = s * 0.5f
                    val handW = roundHalf(max(2f, s * 0.032f))
                    val hourLen = roundHalf(s * 0.28f)
                    val minLen = roundHalf(s * 0.39f)
                    GroupLayer(
                        name = "Analog Clock",
                        x = roundHalf((cw - s) * 0.5f),
                        y = roundHalf((ch - s) * 0.5f),
                        width = s,
                        height = s,
                        children = listOf(
                            ShapeLayer(
                                shape = "circle",
                                x = 0f,
                                y = 0f,
                                width = s,
                                height = s,
                                fillColor = "#1FFFFFFF",
                                strokeColor = "#44FFFFFF",
                                strokeWidth = 1.5f
                            ),
                            ShapeLayer(
                                shape = "pill",
                                x = roundHalf(r - handW * 0.5f),
                                y = roundHalf(r - hourLen),
                                width = handW,
                                height = hourLen,
                                fillColor = "#FFFFFFFF",
                                rotation = "{{hour_angle}}",
                                pivotX = 0.5f,
                                pivotY = 1f
                            ),
                            ShapeLayer(
                                shape = "pill",
                                x = roundHalf(r - handW * 0.4f),
                                y = roundHalf(r - minLen),
                                width = roundHalf(max(1.5f, handW * 0.8f)),
                                height = minLen,
                                fillColor = "#FF5AC8FA",
                                rotation = "{{minute_angle}}",
                                pivotX = 0.5f,
                                pivotY = 1f
                            ),
                            ShapeLayer(
                                shape = "circle",
                                x = roundHalf(r - 4f),
                                y = roundHalf(r - 4f),
                                width = 8f,
                                height = 8f,
                                fillColor = "#FFFFFFFF"
                            )
                        )
                    )
                }
                BuilderBlockKind.MEDIA_PILL -> {
                    val w = roundHalf(min(cw * 0.86f, 260f)).coerceAtLeast(140f)
                    val h = 58f
                    GroupLayer(
                        name = "Media Pill",
                        x = roundHalf((cw - w) * 0.5f),
                        y = roundHalf((ch - h) * 0.5f),
                        width = w,
                        height = h,
                        children = listOf(
                            ShapeLayer(
                                shape = "pill",
                                x = 0f,
                                y = 0f,
                                width = w,
                                height = h,
                                fillColor = "#CC1C1C22",
                                strokeColor = "#2EFFFFFF",
                                strokeWidth = 1f
                            ),
                            ImageLayer(
                                x = 8f,
                                y = 8f,
                                width = 42f,
                                height = 42f,
                                src = "{{media_art}}",
                                scaleType = "crop",
                                cornerRadius = 21f
                            ),
                            TextLayer(
                                x = 60f,
                                y = 11f,
                                width = roundHalf((w - 102f).coerceAtLeast(40f)),
                                height = 20f,
                                text = "{{media_title}}",
                                fontSize = 13f,
                                fontWeight = "semibold",
                                color = "#FFFFFFFF",
                                align = "left",
                                verticalAlign = "center"
                            ),
                            TextLayer(
                                x = 60f,
                                y = 30f,
                                width = roundHalf((w - 102f).coerceAtLeast(40f)),
                                height = 18f,
                                text = "{{media_artist}}",
                                fontSize = 11f,
                                fontWeight = "normal",
                                color = "#AAE1E0DC",
                                align = "left",
                                verticalAlign = "center"
                            ),
                            TextLayer(
                                x = roundHalf(w - 40f),
                                y = 15f,
                                width = 28f,
                                height = 28f,
                                text = "{{media_play_icon}}",
                                fontSize = 14f,
                                fontWeight = "bold",
                                color = "#FFFFFFFF",
                                align = "center",
                                verticalAlign = "center"
                            )
                        )
                    )
                }
                BuilderBlockKind.DATE_BADGE -> {
                    val w = 78f
                    val h = 78f
                    GroupLayer(
                        name = "Date Badge",
                        x = roundHalf((cw - w) * 0.5f),
                        y = roundHalf((ch - h) * 0.5f),
                        width = w,
                        height = h,
                        children = listOf(
                            ShapeLayer(
                                shape = "rect",
                                x = 0f,
                                y = 0f,
                                width = w,
                                height = h,
                                cornerRadius = 20f,
                                fillColor = "#E61C1C22",
                                strokeColor = "#2EFFFFFF",
                                strokeWidth = 1f
                            ),
                            TextLayer(
                                x = 0f,
                                y = 11f,
                                width = w,
                                height = 18f,
                                text = "{{day_short}}",
                                fontSize = 11f,
                                fontWeight = "bold",
                                color = "#FFFF453A",
                                align = "center",
                                verticalAlign = "center"
                            ),
                            TextLayer(
                                x = 0f,
                                y = 26f,
                                width = w,
                                height = 38f,
                                text = "{{day_num}}",
                                fontSize = 30f,
                                fontWeight = "bold",
                                color = "#FFFFFFFF",
                                align = "center",
                                verticalAlign = "center"
                            )
                        )
                    )
                }
                BuilderBlockKind.WEATHER_CARD -> {
                    val w = roundHalf(min(cw * 0.72f, 180f)).coerceAtLeast(120f)
                    val h = 72f
                    GroupLayer(
                        name = "Weather Card",
                        x = roundHalf((cw - w) * 0.5f),
                        y = roundHalf((ch - h) * 0.5f),
                        width = w,
                        height = h,
                        children = listOf(
                            ShapeLayer(
                                shape = "rect",
                                x = 0f,
                                y = 0f,
                                width = w,
                                height = h,
                                cornerRadius = 20f,
                                fillColor = "#CC1C1C22",
                                strokeColor = "#2EFFFFFF",
                                strokeWidth = 1f
                            ),
                            TextLayer(
                                x = 14f,
                                y = 10f,
                                width = roundHalf(w * 0.55f),
                                height = 34f,
                                text = "{{weather_icon}} {{weather_temp}}",
                                fontSize = 24f,
                                fontWeight = "bold",
                                color = "#FFFFFFFF",
                                align = "left",
                                verticalAlign = "center"
                            ),
                            TextLayer(
                                x = 14f,
                                y = 44f,
                                width = roundHalf(w - 28f),
                                height = 18f,
                                text = "{{weather_city}} · {{weather_cond}}",
                                fontSize = 11f,
                                fontWeight = "medium",
                                color = "#B8E1E0DC",
                                align = "left",
                                verticalAlign = "center"
                            )
                        )
                    )
                }
                BuilderBlockKind.AGENDA_CARD -> {
                    val w = roundHalf(min(cw * 0.84f, 220f)).coerceAtLeast(140f)
                    val h = 60f
                    GroupLayer(
                        name = "Agenda Card",
                        x = roundHalf((cw - w) * 0.5f),
                        y = roundHalf((ch - h) * 0.5f),
                        width = w,
                        height = h,
                        children = listOf(
                            ShapeLayer(
                                shape = "rect",
                                x = 0f,
                                y = 0f,
                                width = w,
                                height = h,
                                cornerRadius = 18f,
                                fillColor = "#CC1C1C22",
                                strokeColor = "#2EFFFFFF",
                                strokeWidth = 1f
                            ),
                            ShapeLayer(
                                shape = "pill",
                                x = 12f,
                                y = 14f,
                                width = 4f,
                                height = 32f,
                                fillColor = "#FF5AC8FA"
                            ),
                            TextLayer(
                                x = 24f,
                                y = 12f,
                                width = roundHalf(w - 36f),
                                height = 20f,
                                text = "{{cal_title}}",
                                fontSize = 13f,
                                fontWeight = "semibold",
                                color = "#FFFFFFFF",
                                align = "left",
                                verticalAlign = "center"
                            ),
                            TextLayer(
                                x = 24f,
                                y = 32f,
                                width = roundHalf(w - 36f),
                                height = 18f,
                                text = "{{cal_time}} · {{cal_countdown}}",
                                fontSize = 11f,
                                fontWeight = "medium",
                                color = "#AAE1E0DC",
                                align = "left",
                                verticalAlign = "center"
                            )
                        )
                    )
                }
            }
            val updated = preset.layers + group
            preset = preset.copy(layers = updated)
            selectedLayerIndex = updated.lastIndex
            selectedChildIndex = null
        }
    }

    fun copySelectedLayerStyle(): Boolean {
        val layer = selectedLayer ?: return false
        copiedStyle = when (layer) {
            is ShapeLayer -> LayerStyleClipboard(
                fillColor = layer.fillColor,
                fillGradient = layer.fillGradient,
                strokeColor = layer.strokeColor,
                strokeGradient = layer.strokeGradient,
                strokeWidth = layer.strokeWidth,
                strokeCap = layer.strokeCap,
                strokeDash = layer.strokeDash,
                strokeDashGap = layer.strokeDashGap,
                cornerRadius = layer.cornerRadius,
                alpha = layer.alpha,
                shadow = layer.shadow,
                blendMode = layer.blendMode
            )
            is PathLayer -> LayerStyleClipboard(
                fillColor = layer.fillColor,
                fillGradient = layer.fillGradient,
                strokeColor = layer.strokeColor,
                strokeGradient = layer.strokeGradient,
                strokeWidth = layer.strokeWidth,
                strokeCap = layer.strokeCap,
                strokeDash = layer.strokeDash,
                strokeDashGap = layer.strokeDashGap,
                alpha = layer.alpha,
                shadow = layer.shadow,
                blendMode = layer.blendMode
            )
            is TextLayer -> LayerStyleClipboard(
                fillColor = layer.color,
                fillGradient = layer.fillGradient,
                strokeColor = layer.strokeColor,
                strokeWidth = layer.strokeWidth,
                alpha = layer.alpha,
                shadow = layer.shadow
            )
            is ImageLayer -> LayerStyleClipboard(
                cornerRadius = layer.cornerRadius,
                alpha = layer.alpha
            )
            is GroupLayer -> LayerStyleClipboard(
                alpha = layer.alpha,
                blendMode = layer.blendMode,
                strokeColor = layer.sharedStrokeColor,
                strokeWidth = layer.sharedStrokeWidth ?: 0f,
                fillColor = layer.tintColor
            )
        }
        return true
    }

    fun pasteStyleToSelectedLayer(): Boolean {
        val clip = copiedStyle ?: return false
        if (selectedLayerIndex == null) return false
        updateSelectedLayer { layer ->
            when (layer) {
                is ShapeLayer -> layer.copy(
                    fillColor = clip.fillColor,
                    fillGradient = clip.fillGradient,
                    strokeColor = clip.strokeColor,
                    strokeGradient = clip.strokeGradient,
                    strokeWidth = clip.strokeWidth,
                    strokeCap = clip.strokeCap,
                    strokeDash = clip.strokeDash,
                    strokeDashGap = clip.strokeDashGap,
                    cornerRadius = clip.cornerRadius,
                    alpha = clip.alpha,
                    shadow = clip.shadow,
                    blendMode = clip.blendMode
                )
                is PathLayer -> layer.copy(
                    fillColor = clip.fillColor,
                    fillGradient = clip.fillGradient,
                    strokeColor = clip.strokeColor,
                    strokeGradient = clip.strokeGradient,
                    strokeWidth = clip.strokeWidth,
                    strokeCap = clip.strokeCap,
                    strokeDash = clip.strokeDash,
                    strokeDashGap = clip.strokeDashGap,
                    alpha = clip.alpha,
                    shadow = clip.shadow,
                    blendMode = clip.blendMode
                )
                is TextLayer -> layer.copy(
                    color = clip.fillColor ?: layer.color,
                    fillGradient = clip.fillGradient,
                    strokeColor = clip.strokeColor,
                    strokeWidth = clip.strokeWidth,
                    alpha = clip.alpha,
                    shadow = clip.shadow
                )
                is ImageLayer -> layer.copy(
                    cornerRadius = clip.cornerRadius,
                    alpha = clip.alpha
                )
                is GroupLayer -> layer.copy(
                    alpha = clip.alpha,
                    blendMode = clip.blendMode,
                    tintColor = clip.fillColor,
                    sharedStrokeColor = clip.strokeColor,
                    sharedStrokeWidth = clip.strokeWidth.takeIf { it > 0f }
                )
            }
        }
        return true
    }

    fun nudgeSelectedLayer(dx: Float, dy: Float) {
        updateSelectedLayer { layer ->
            withBounds(
                layer,
                roundHalf(layer.x + dx),
                roundHalf(layer.y + dy),
                layer.width,
                layer.height
            )
        }
    }

    private fun activeContainerSize(): Pair<Float, Float> {
        val root = selectedRootLayer
        return if (selectedChildIndex != null && root is GroupLayer) {
            root.width.coerceAtLeast(1f) to root.height.coerceAtLeast(1f)
        } else {
            preset.canvas.width.coerceAtLeast(1f) to preset.canvas.height.coerceAtLeast(1f)
        }
    }

    fun fitSelectedLayerToCanvas() {
        val (cw, ch) = activeContainerSize()
        updateSelectedLayer { layer -> withBounds(layer, 0f, 0f, cw, ch) }
    }

    fun centerSelectedLayer() {
        val (cw, ch) = activeContainerSize()
        updateSelectedLayer { layer ->
            withBounds(layer, roundHalf((cw - layer.width) * 0.5f), roundHalf((ch - layer.height) * 0.5f), layer.width, layer.height)
        }
    }

    fun alignSelectedLayerHorizontal(mode: String) {
        val (cw, _) = activeContainerSize()
        updateSelectedLayer { layer ->
            val nx = when (mode) {
                "left" -> 0f
                "right" -> (cw - layer.width).coerceAtLeast(0f)
                else -> (cw - layer.width) * 0.5f
            }
            withBounds(layer, roundHalf(nx), layer.y, layer.width, layer.height)
        }
    }

    fun alignSelectedLayerVertical(mode: String) {
        val (_, ch) = activeContainerSize()
        updateSelectedLayer { layer ->
            val ny = when (mode) {
                "top" -> 0f
                "bottom" -> (ch - layer.height).coerceAtLeast(0f)
                else -> (ch - layer.height) * 0.5f
            }
            withBounds(layer, layer.x, roundHalf(ny), layer.width, layer.height)
        }
    }

    fun updateSelectedLayerVisibility(visibleWhen: String?) {
        val cleaned = visibleWhen?.trim()?.takeIf { it.isNotEmpty() }
        updateSelectedLayer { layer ->
            when (layer) {
                is ShapeLayer -> layer.copy(visibleWhen = cleaned)
                is PathLayer -> layer.copy(visibleWhen = cleaned)
                is TextLayer -> layer.copy(visibleWhen = cleaned)
                is ImageLayer -> layer.copy(visibleWhen = cleaned)
                is GroupLayer -> layer.copy(visibleWhen = cleaned)
            }
        }
    }

    private fun withBounds(
        layer: WidgetLayer,
        x: Float,
        y: Float,
        width: Float,
        height: Float
    ): WidgetLayer = when (layer) {
        is ShapeLayer -> layer.copy(x = x, y = y, width = width, height = height)
        is PathLayer -> layer.copy(x = x, y = y, width = width, height = height)
        is TextLayer -> layer.copy(x = x, y = y, width = width, height = height)
        is ImageLayer -> layer.copy(x = x, y = y, width = width, height = height)
        is GroupLayer -> {
            val sx = if (layer.width > 0.5f) width / layer.width else 1f
            val sy = if (layer.height > 0.5f) height / layer.height else 1f
            val scaledChildren = if (abs(sx - 1f) > 0.001f || abs(sy - 1f) > 0.001f) {
                layer.children.map { child ->
                    withBounds(
                        child,
                        roundHalf(child.x * sx),
                        roundHalf(child.y * sy),
                        max(6f, roundHalf(child.width * sx)),
                        max(6f, roundHalf(child.height * sy))
                    )
                }
            } else {
                layer.children
            }
            layer.copy(x = x, y = y, width = width, height = height, children = scaledChildren)
        }
    }

    private fun withAlpha(layer: WidgetLayer, alpha: Float): WidgetLayer {
        val clamped = alpha.coerceIn(0f, 1f)
        return when (layer) {
            is ShapeLayer -> layer.copy(alpha = clamped)
            is PathLayer -> layer.copy(alpha = clamped)
            is TextLayer -> layer.copy(alpha = clamped)
            is ImageLayer -> layer.copy(alpha = clamped)
            is GroupLayer -> layer.copy(alpha = clamped)
        }
    }

    private fun <V> swapMapEntries(map: MutableMap<Int, V>, a: Int, b: Int) {
        val valA = map.remove(a)
        val valB = map.remove(b)
        if (valB != null) map[a] = valB
        if (valA != null) map[b] = valA
    }

    private fun <V> shiftIndicesUp(map: MutableMap<Int, V>, fromIndex: Int) {
        val shifted = map.entries
            .sortedByDescending { it.key }
            .map { (k, v) -> (if (k >= fromIndex) k + 1 else k) to v }
        map.clear()
        shifted.forEach { (k, v) -> map[k] = v }
    }

    private fun <V> shiftIndicesDown(map: MutableMap<Int, V>, removedIndex: Int) {
        val shifted = map.entries
            .filter { it.key != removedIndex }
            .map { (k, v) -> (if (k > removedIndex) k - 1 else k) to v }
        map.clear()
        shifted.forEach { (k, v) -> map[k] = v }
    }

    private fun roundHalf(value: Float): Float = (value * 2f).roundToInt() / 2f
}

internal fun extractHexAlpha(hex: String?, defaultAlpha: Float = 1f): Float {
    val parsed = WidgetCanvasRenderer.parseColorOrNull(hex) ?: return defaultAlpha.coerceIn(0f, 1f)
    return (AndroidColor.alpha(parsed) / 255f).coerceIn(0f, 1f)
}

internal fun withHexAlpha(hex: String, alpha: Float): String {
    val parsed = WidgetCanvasRenderer.parseColorOrNull(hex) ?: AndroidColor.parseColor("#141416")
    val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    return String.format(
        Locale.US,
        "#%02X%02X%02X%02X",
        a,
        AndroidColor.red(parsed),
        AndroidColor.green(parsed),
        AndroidColor.blue(parsed)
    )
}

internal fun parseComposeColorOrNull(hex: String?): Color? {
    val colorInt = WidgetCanvasRenderer.parseColorOrNull(hex) ?: return null
    return Color(colorInt)
}

internal fun normalizeBuilderHex(input: String): String? {
    val trimmed = input.trim().removePrefix("#")
    if (trimmed.length != 6 && trimmed.length != 8) return null
    if (!trimmed.all { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' }) return null
    return "#${trimmed.uppercase(Locale.US)}"
}
