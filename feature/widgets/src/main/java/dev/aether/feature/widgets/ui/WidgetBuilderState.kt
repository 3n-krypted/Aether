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
import dev.aether.feature.widgets.engine.WidgetStyleApplier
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

internal data class BuilderSnapshot(
    val preset: WidgetPreset,
    val selectedLayerIndex: Int?,
    val selectedChildIndex: Int? = null,
    val hiddenAlphaCache: Map<Int, Float>,
    val linkedZoneIds: Map<Int, String>,
    val selectedPath: List<Int>? = selectedLayerIndex?.let { root ->
        if (selectedChildIndex != null) listOf(root, selectedChildIndex) else listOf(root)
    },
    val multiSelectedIndices: Set<Int> = emptySet(),
    val hiddenChildAlphaCache: Map<String, Float> = emptyMap()
)

internal data class UngroupTransformWarning(
    val hasRotation: Boolean,
    val hasFlipX: Boolean,
    val hasFlipY: Boolean
) {
    val hasLossyTransform: Boolean get() = hasRotation || hasFlipX || hasFlipY
}

internal data class UngroupResult(
    val success: Boolean,
    val warning: UngroupTransformWarning? = null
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
    val blendMode: String = "normal",
    val removeColor: String = "none"
)

internal data class ParsedSvgSnippet(
    val pathData: String,
    val viewBoxW: Float,
    val viewBoxH: Float
)

private val SVG_VIEWBOX_REGEX = Regex("""viewBox\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val SVG_NUM_SPLIT_REGEX = Regex("[\\s,]+")
private val SVG_WIDTH_REGEX = Regex("""\bwidth\s*=\s*["'](\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
private val SVG_HEIGHT_REGEX = Regex("""\bheight\s*=\s*["'](\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
private val SVG_PATH_D_REGEX = Regex("""\bd\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val SPLIT_TIME_TOKEN_REGEX = Regex("""\{\{\s*time:([^}]+)\s*\}\}""", RegexOption.IGNORE_CASE)
private val SPLIT_TIME_SEGMENT_REGEX = Regex("""(HH|hh|H|h|mm|m|ss|s|a|A|[^A-Za-z]+)""")
private val SPLIT_WORD_TOKEN_REGEX = Regex("""(\{\{[^}]+\}\}|\$[^$]+\$|\s+|[^\s{$]+)""")

internal fun remapHiddenChildCache(
    entries: Map<String, Float>,
    transform: (List<Int>) -> List<Int>?
): Map<String, Float> {
    if (entries.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, Float>(entries.size)
    for ((key, value) in entries) {
        val parsed = key.split('.').mapNotNull { it.toIntOrNull() }
        if (parsed.isEmpty()) continue
        val next = transform(parsed) ?: continue
        if (next.size >= 2) {
            out[next.joinToString(".")] = value
        }
    }
    return out
}

internal fun parseSvgSnippet(raw: String): ParsedSvgSnippet? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null

    if (trimmed.contains("<svg", ignoreCase = true) || trimmed.contains("<path", ignoreCase = true)) {
        var vw = 24f
        var vh = 24f
        SVG_VIEWBOX_REGEX.find(trimmed)?.let { m ->
            val nums = m.groupValues[1].trim().split(SVG_NUM_SPLIT_REGEX).mapNotNull { it.toFloatOrNull() }
            if (nums.size >= 4 && nums[2] > 0f && nums[3] > 0f) {
                vw = nums[2]
                vh = nums[3]
            }
        } ?: run {
            val wMatch = SVG_WIDTH_REGEX.find(trimmed)
            val hMatch = SVG_HEIGHT_REGEX.find(trimmed)
            val w = wMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()
            val h = hMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()
            if (w != null && h != null && w > 0f && h > 0f) {
                vw = w
                vh = h
            }
        }
        val paths = SVG_PATH_D_REGEX.findAll(trimmed).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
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

    var selectedPath: List<Int>? by mutableStateOf(null)
        private set

    val selectedLayerIndex: Int?
        get() = selectedPath?.firstOrNull()

    val selectedChildIndex: Int?
        get() = selectedPath?.takeIf { it.size >= 2 }?.get(1)

    var multiSelectedIndices: Set<Int> by mutableStateOf(emptySet())
        private set

    var isMultiSelectMode: Boolean by mutableStateOf(false)
        private set

    private var aspectLockOverride: Pair<String, Boolean>? by mutableStateOf(null)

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
    private val hiddenChildAlphaCache = mutableStateMapOf<String, Float>()
    private val linkedZoneIds = mutableStateMapOf<Int, String>()

    private val undoStack = ArrayDeque<BuilderSnapshot>()
    private val redoStack = ArrayDeque<BuilderSnapshot>()
    private var historyRevision by mutableIntStateOf(0)

    private var inTransaction: Boolean = false
    private var transactionStartSnapshot: BuilderSnapshot? = null

    internal var onSnapshotCommitted: ((before: BuilderSnapshot, after: BuilderSnapshot) -> Unit)? = null

    internal fun captureSnapshot(): BuilderSnapshot = currentSnapshot()

    internal fun restoreSnapshot(snapshot: BuilderSnapshot) {
        inTransaction = false
        transactionStartSnapshot = null
        applySnapshot(snapshot)
        historyRevision++
    }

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
        get() = selectedPath?.let { LayerTransformEngine.getLayerAtPath(preset, it) }

    val selectedLayerParentOffset: Pair<Float, Float>
        get() = selectedPath?.let { LayerTransformEngine.parentOffsetForPath(preset, it) } ?: (0f to 0f)

    val activeTransformTarget: TransformTarget
        get() {
            val validMulti = multiSelectedIndices.filter { idx ->
                val layer = preset.layers.getOrNull(idx)
                layer != null && !layer.locked && !isOuterFrameBorderLayer(layer, preset.canvas)
            }.sorted()
            return when {
                validMulti.size >= 2 -> TransformTarget.Multi(validMulti.map { listOf(it) }.toSet())
                validMulti.size == 1 -> TransformTarget.Single(listOf(validMulti.first()))
                selectedPath != null -> TransformTarget.Single(selectedPath!!)
                else -> TransformTarget.AllContent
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
        linkedZoneIds = linkedZoneIds.toMap(),
        selectedPath = selectedPath,
        multiSelectedIndices = multiSelectedIndices,
        hiddenChildAlphaCache = hiddenChildAlphaCache.toMap()
    )

    private fun applySnapshot(snapshot: BuilderSnapshot) {
        preset = snapshot.preset
        val rawPath = snapshot.selectedPath ?: snapshot.selectedLayerIndex?.let { root ->
            if (snapshot.selectedChildIndex != null) listOf(root, snapshot.selectedChildIndex) else listOf(root)
        }
        selectedPath = LayerTransformEngine.validateOrClampPath(snapshot.preset, rawPath)
        multiSelectedIndices = snapshot.multiSelectedIndices
            .filter { idx ->
                val layer = snapshot.preset.layers.getOrNull(idx)
                layer != null && !layer.locked && !isOuterFrameBorderLayer(layer, snapshot.preset.canvas)
            }
            .toSet()
        if (multiSelectedIndices.isNotEmpty()) {
            isMultiSelectMode = true
        }
        hiddenAlphaCache.clear()
        hiddenAlphaCache.putAll(snapshot.hiddenAlphaCache)
        hiddenChildAlphaCache.clear()
        hiddenChildAlphaCache.putAll(snapshot.hiddenChildAlphaCache)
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
        onSnapshotCommitted?.invoke(snapshot, currentSnapshot())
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

    fun replacePresetUndoable(newPreset: WidgetPreset, inGesture: Boolean = false) {
        commitMutation(inGesture = inGesture) {
            preset = newPreset
        }
    }

    fun replaceFontPathInHistory(fromRel: String, toRel: String) {
        fun rewrite(stack: ArrayDeque<BuilderSnapshot>) {
            val items = stack.toList()
            stack.clear()
            for (snap in items) {
                val updated = dev.aether.feature.widgets.engine.QuickStyleBaker.replaceFontPath(snap.preset, fromRel, toRel)
                stack.addLast(if (updated !== snap.preset) snap.copy(preset = updated) else snap)
            }
        }
        rewrite(undoStack)
        rewrite(redoStack)
        transactionStartSnapshot?.let { base ->
            val updated = dev.aether.feature.widgets.engine.QuickStyleBaker.replaceFontPath(base.preset, fromRel, toRel)
            if (updated !== base.preset) {
                transactionStartSnapshot = base.copy(preset = updated)
            }
        }
        val activeUpdated = dev.aether.feature.widgets.engine.QuickStyleBaker.replaceFontPath(preset, fromRel, toRel)
        if (activeUpdated !== preset) {
            preset = activeUpdated
        }
    }

    fun collectReferencedFontsInHistory(): Set<String> {
        val out = mutableSetOf<String>()
        for (snap in undoStack) out.addAll(dev.aether.feature.widgets.engine.QuickStyleBaker.collectReferencedFonts(snap.preset))
        for (snap in redoStack) out.addAll(dev.aether.feature.widgets.engine.QuickStyleBaker.collectReferencedFonts(snap.preset))
        transactionStartSnapshot?.let { out.addAll(dev.aether.feature.widgets.engine.QuickStyleBaker.collectReferencedFonts(it.preset)) }
        return out
    }

    fun syncFromExternal(newPreset: WidgetPreset, resetDirty: Boolean = true) {
        inTransaction = false
        transactionStartSnapshot = null
        undoStack.clear()
        redoStack.clear()
        val laidOutLayers = LayerTransformEngine.applyGroupLayoutRecursive(newPreset.layers)
        val laidOutPreset = if (laidOutLayers !== newPreset.layers) {
            newPreset.copy(layers = laidOutLayers)
        } else {
            newPreset
        }
        preset = laidOutPreset
        if (resetDirty) {
            savedPreset = laidOutPreset
        }
        selectedPath = LayerTransformEngine.validateOrClampPath(laidOutPreset, selectedPath)
        multiSelectedIndices = emptySet()
        isMultiSelectMode = false
        aspectLockOverride = null
        hiddenAlphaCache.clear()
        hiddenChildAlphaCache.clear()
        rebuildLinkedZoneIds(laidOutPreset)
        val syncedZones = syncAllLinkedZones(laidOutPreset.layers, laidOutPreset.touchZones)
        if (syncedZones !== laidOutPreset.touchZones) {
            val withZones = laidOutPreset.copy(touchZones = syncedZones)
            preset = withZones
            if (resetDirty) {
                savedPreset = withZones
            }
        }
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
        selectPath(index?.let(::listOf))
    }

    fun selectPath(path: List<Int>?) {
        selectedPath = LayerTransformEngine.validatePath(preset, path)
        multiSelectedIndices = emptySet()
    }

    fun selectGroupChild(groupIndex: Int, childIndex: Int) {
        selectPath(listOf(groupIndex, childIndex))
    }

    fun updateMultiSelectMode(enabled: Boolean) {
        isMultiSelectMode = enabled
        if (!enabled) {
            multiSelectedIndices = emptySet()
        }
    }

    fun toggleMultiSelect(index: Int) {
        val layer = preset.layers.getOrNull(index) ?: return
        if (layer.locked || isOuterFrameBorderLayer(layer, preset.canvas)) return
        multiSelectedIndices = if (index in multiSelectedIndices) {
            multiSelectedIndices - index
        } else {
            multiSelectedIndices + index
        }
    }

    fun clearMultiSelect() {
        multiSelectedIndices = emptySet()
    }

    fun allContentIndices(): Set<Int> = LayerTransformEngine.allContentRootIndices(preset).toSet()

    fun selectAllContent() {
        val content = allContentIndices()
        multiSelectedIndices = content
        if (content.isNotEmpty()) {
            isMultiSelectMode = true
            selectedPath = null
        }
    }

    fun groupSelectedLayers(): Boolean {
        val indices = multiSelectedIndices
            .filter { idx ->
                val layer = preset.layers.getOrNull(idx)
                layer != null && !layer.locked && !isOuterFrameBorderLayer(layer, preset.canvas)
            }
            .sorted()
        if (indices.size < 2) return false
        commitMutation {
            val targets = indices.map { preset.layers[it] }
            val minX = targets.minOf { it.x }
            val minY = targets.minOf { it.y }
            val maxR = targets.maxOf { it.x + it.width }
            val maxB = targets.maxOf { it.y + it.height }
            val groupW = max(2f, roundHalf(maxR - minX))
            val groupH = max(2f, roundHalf(maxB - minY))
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
            val indexSet = indices.toSet()
            val insertAt = indices.last() - (indices.size - 1)
            val remaining = preset.layers.filterIndexed { idx, _ -> idx !in indexSet }.toMutableList()
            val safeInsert = insertAt.coerceIn(0, remaining.size)
            remaining.add(safeInsert, group)

            // Preserve unrelated hiddenAlphaCache & linkedZoneIds entries across the z-order remap.
            val newHidden = mutableMapOf<Int, Float>()
            val newLinked = mutableMapOf<Int, String>()
            for (oldIdx in preset.layers.indices) {
                if (oldIdx in indexSet) continue
                val removedBefore = indices.count { it < oldIdx }
                val afterRemove = oldIdx - removedBefore
                val newIdx = if (afterRemove >= safeInsert) afterRemove + 1 else afterRemove
                hiddenAlphaCache[oldIdx]?.let { newHidden[newIdx] = it }
                linkedZoneIds[oldIdx]?.let { newLinked[newIdx] = it }
            }
            hiddenAlphaCache.clear()
            hiddenAlphaCache.putAll(newHidden)
            linkedZoneIds.clear()
            linkedZoneIds.putAll(newLinked)
            applyHiddenChildRemap { p ->
                val oldRoot = p[0]
                if (oldRoot in indexSet) return@applyHiddenChildRemap null
                val removedBefore = indices.count { it < oldRoot }
                val afterRemove = oldRoot - removedBefore
                val newRoot = if (afterRemove >= safeInsert) afterRemove + 1 else afterRemove
                listOf(newRoot) + p.drop(1)
            }

            preset = preset.copy(
                layers = remaining,
                touchZones = syncAllLinkedZones(remaining, preset.touchZones)
            )
            multiSelectedIndices = emptySet()
            isMultiSelectMode = false
            selectedPath = listOf(safeInsert)
        }
        return true
    }

    fun inspectUngroupWarning(path: List<Int>? = selectedPath): UngroupTransformWarning? {
        if (path.isNullOrEmpty()) return null
        val group = LayerTransformEngine.getLayerAtPath(preset, path) as? GroupLayer ?: return null
        val hasRotation = !group.rotation.isNullOrBlank() &&
            group.rotation.trim() != "0" &&
            (group.rotation.trim().toFloatOrNull()?.let { abs(it) > 0.01f } ?: true)
        return UngroupTransformWarning(
            hasRotation = hasRotation,
            hasFlipX = group.flipX,
            hasFlipY = group.flipY
        )
    }

    fun ungroupSelectedLayerWithResult(allowDropLossyTransform: Boolean = true): UngroupResult {
        val path = selectedPath ?: return UngroupResult(success = false)
        val group = LayerTransformEngine.getLayerAtPath(preset, path) as? GroupLayer
            ?: return UngroupResult(success = false)
        val laidOut = applyGroupLayout(group)
        val hasRotation = !laidOut.rotation.isNullOrBlank() &&
            laidOut.rotation.trim() != "0" &&
            (laidOut.rotation.trim().toFloatOrNull()?.let { abs(it) > 0.01f } ?: true)
        val warning = UngroupTransformWarning(
            hasRotation = hasRotation,
            hasFlipX = laidOut.flipX,
            hasFlipY = laidOut.flipY
        )
        if (!allowDropLossyTransform && warning.hasLossyTransform) {
            return UngroupResult(success = false, warning = warning)
        }

        commitMutation {
            val restored = laidOut.children.map { child ->
                propagateGroupPropertiesToChild(laidOut, child)
            }
            if (path.size == 1) {
                val idx = path[0]
                val mutable = preset.layers.toMutableList()
                mutable.removeAt(idx)
                mutable.addAll(idx, restored)

                val delta = restored.size - 1
                val newHidden = mutableMapOf<Int, Float>()
                val newLinked = mutableMapOf<Int, String>()
                hiddenAlphaCache.forEach { (k, v) ->
                    when {
                        k < idx -> newHidden[k] = v
                        k > idx -> newHidden[k + delta] = v
                    }
                }
                linkedZoneIds.forEach { (k, v) ->
                    when {
                        k < idx -> newLinked[k] = v
                        k > idx -> newLinked[k + delta] = v
                    }
                }
                hiddenAlphaCache.clear()
                hiddenAlphaCache.putAll(newHidden)
                linkedZoneIds.clear()
                linkedZoneIds.putAll(newLinked)
                applyHiddenChildRemap { p ->
                    when {
                        p[0] < idx -> p
                        p[0] > idx -> listOf(p[0] + delta) + p.drop(1)
                        else -> null
                    }
                }

                preset = preset.copy(
                    layers = mutable,
                    touchZones = syncAllLinkedZones(mutable, preset.touchZones)
                )
                selectedPath = if (restored.isNotEmpty()) listOf(idx) else null
                multiSelectedIndices = emptySet()
            } else {
                val parentPath = path.dropLast(1)
                val childIdx = path.last()
                var updated = LayerTransformEngine.replaceLayerAtPath(preset, parentPath) { parent ->
                    if (parent !is GroupLayer) return@replaceLayerAtPath parent
                    val mutableChildren = parent.children.toMutableList()
                    if (childIdx !in mutableChildren.indices) return@replaceLayerAtPath parent
                    mutableChildren.removeAt(childIdx)
                    mutableChildren.addAll(childIdx, restored)
                    parent.copy(children = mutableChildren)
                }
                updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
                val delta = restored.size - 1
                shiftHiddenChildSiblingsAfterReplace(parentPath, childIdx, delta)
                preset = updated.copy(
                    touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
                )
                selectedPath = if (restored.isNotEmpty()) parentPath + childIdx else parentPath
                multiSelectedIndices = emptySet()
            }
        }
        return UngroupResult(success = true, warning = warning.takeIf { it.hasLossyTransform })
    }

    fun ungroupSelectedLayer(): Boolean = ungroupSelectedLayerWithResult(allowDropLossyTransform = true).success

    private fun propagateGroupPropertiesToChild(group: GroupLayer, child: WidgetLayer): WidgetLayer {
        val moved = withBounds(
            layer = child,
            x = roundHalf(group.x + child.x),
            y = roundHalf(group.y + child.y),
            width = child.width,
            height = child.height
        )
        val groupBlend = group.blendMode.trim().takeIf {
            it.isNotEmpty() && !it.equals("normal", ignoreCase = true)
        }
        val groupTint = group.tintColor?.takeIf { it.isNotBlank() }
        val groupStrokeColor = group.sharedStrokeColor?.takeIf { it.isNotBlank() }
        val groupStrokeWidth = group.sharedStrokeWidth
        val combinedAlpha = (layerAlpha(moved) * group.alpha.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val combinedVisibleWhen = combineVisibleWhen(group.visibleWhen, moved.visibleWhen)
        val combinedLocked = moved.locked || group.locked

        return when (moved) {
            is ShapeLayer -> moved.copy(
                alpha = combinedAlpha,
                removeColor = if (moved.removeColor == "none") group.removeColor else moved.removeColor,
                blendMode = if (groupBlend != null && moved.blendMode.equals("normal", ignoreCase = true)) {
                    groupBlend
                } else {
                    moved.blendMode
                },
                fillColor = if (groupTint != null && WidgetStyleApplier.hasVisibleColor(moved.fillColor)) {
                    groupTint
                } else {
                    moved.fillColor
                },
                strokeColor = groupStrokeColor ?: moved.strokeColor,
                strokeWidth = groupStrokeWidth ?: moved.strokeWidth,
                visibleWhen = combinedVisibleWhen,
                locked = combinedLocked
            )
            is PathLayer -> moved.copy(
                alpha = combinedAlpha,
                removeColor = if (moved.removeColor == "none") group.removeColor else moved.removeColor,
                blendMode = if (groupBlend != null && moved.blendMode.equals("normal", ignoreCase = true)) {
                    groupBlend
                } else {
                    moved.blendMode
                },
                fillColor = if (groupTint != null && WidgetStyleApplier.hasVisibleColor(moved.fillColor)) {
                    groupTint
                } else {
                    moved.fillColor
                },
                strokeColor = groupStrokeColor ?: moved.strokeColor,
                strokeWidth = groupStrokeWidth ?: moved.strokeWidth,
                visibleWhen = combinedVisibleWhen,
                locked = combinedLocked
            )
            is TextLayer -> moved.copy(
                alpha = combinedAlpha,
                removeColor = if (moved.removeColor == "none") group.removeColor else moved.removeColor,
                blendMode = if (groupBlend != null && moved.blendMode.equals("normal", ignoreCase = true)) {
                    groupBlend
                } else {
                    moved.blendMode
                },
                color = if (groupTint != null && WidgetStyleApplier.hasVisibleColor(moved.color)) {
                    groupTint
                } else {
                    moved.color
                },
                strokeColor = groupStrokeColor ?: moved.strokeColor,
                strokeWidth = groupStrokeWidth ?: moved.strokeWidth,
                visibleWhen = combinedVisibleWhen,
                locked = combinedLocked
            )
            is ImageLayer -> moved.copy(
                alpha = combinedAlpha,
                removeColor = if (moved.removeColor == "none") group.removeColor else moved.removeColor,
                blendMode = if (groupBlend != null && moved.blendMode.equals("normal", ignoreCase = true)) {
                    groupBlend
                } else {
                    moved.blendMode
                },
                tint = if (groupTint != null && !WidgetStyleApplier.isMediaArtSrc(moved.src)) {
                    groupTint
                } else {
                    moved.tint
                },
                visibleWhen = combinedVisibleWhen,
                locked = combinedLocked
            )
            is GroupLayer -> {
                val tintedChildren = if (groupTint != null) {
                    applyInheritedGroupTintToDescendants(moved.children, groupTint)
                } else {
                    moved.children
                }
                moved.copy(
                    alpha = combinedAlpha,
                    removeColor = if (moved.removeColor == "none") group.removeColor else moved.removeColor,
                    blendMode = if (groupBlend != null && moved.blendMode.equals("normal", ignoreCase = true)) {
                        groupBlend
                    } else {
                        moved.blendMode
                    },
                    children = tintedChildren,
                    visibleWhen = combinedVisibleWhen,
                    locked = combinedLocked
                )
            }
        }
    }

    // Matches WidgetCanvasRenderer.drawGroup passing outer sharedTintInt as textColorOverride to nested groups.
    private fun applyInheritedGroupTintToDescendants(
        children: List<WidgetLayer>,
        tintHex: String
    ): List<WidgetLayer> = children.map { child ->
        when (child) {
            is TextLayer -> {
                val hasVisibleFill = WidgetStyleApplier.hasVisibleColor(child.color)
                val parsed = WidgetStyleApplier.parseColorOrNull(child.color)
                val isAccent = parsed != null && WidgetStyleApplier.isAccentColor(parsed)
                val isDarkGlyph = parsed != null && WidgetStyleApplier.colorLuminance(parsed) < 0.16f && !isAccent
                if (hasVisibleFill && !isAccent && !isDarkGlyph) {
                    child.copy(color = tintHex)
                } else if (!hasVisibleFill && child.strokeWidth > 0f && WidgetStyleApplier.hasVisibleColor(child.strokeColor)) {
                    child.copy(strokeColor = tintHex)
                } else {
                    child
                }
            }
            is ImageLayer -> {
                if (WidgetStyleApplier.isDynamicGlyphImage(child.src)) {
                    child.copy(tint = tintHex)
                } else {
                    child
                }
            }
            is GroupLayer -> child.copy(
                children = applyInheritedGroupTintToDescendants(child.children, tintHex)
            )
            else -> child
        }
    }

    private fun combineVisibleWhen(parentRule: String?, childRule: String?): String? {
        val p = parentRule?.trim()?.takeIf { it.isNotEmpty() }
        val c = childRule?.trim()?.takeIf { it.isNotEmpty() }
        if (p == null) return c
        if (c == null) return p
        if (p == c) return p
        val pInner = if (p.startsWith("$") && p.endsWith("$") && p.count { it == '$' } == 2) {
            p.substring(1, p.length - 1).trim()
        } else {
            p
        }
        val cInner = if (c.startsWith("$") && c.endsWith("$") && c.count { it == '$' } == 2) {
            c.substring(1, c.length - 1).trim()
        } else {
            c
        }
        return if (!pInner.contains('$') && !cInner.contains('$')) {
            "\$(${pInner}) && (${cInner})\$"
        } else {
            p
        }
    }

    fun splitSelectedTextIntoGroup(
        resolveTypeface: ((TextLayer) -> AndroidTypeface)? = null,
        resolvePartText: ((String) -> String)? = null
    ): Boolean {
        val path = selectedPath ?: return false
        if (path.size != 1) return false
        val rootIdx = path[0]
        val rootLayer = preset.layers.getOrNull(rootIdx) ?: return false
        if (rootLayer !is TextLayer) return false
        val parts = smartSplitTextParts(rootLayer.text)
        val nonBlankCount = parts.count { it.isNotBlank() }
        if (nonBlankCount < 2) return false

        var didSplit = false
        commitMutation {
            val fontSize = rootLayer.fontSize.coerceAtLeast(4f)
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                textSize = fontSize
                letterSpacing = rootLayer.letterSpacing
                typeface = resolveTypeface?.invoke(rootLayer) ?: typefaceForWeight(rootLayer.fontWeight)
            }
            val strokeExtra = if (rootLayer.strokeWidth > 0f) rootLayer.strokeWidth else 0f
            val h = rootLayer.height.coerceAtLeast(fontSize * 1.15f)

            // Cumulative measurement preserves kerning pairs while left-aligned children sit flush (0px gap).
            var cursorX = 0f
            var combinedSample = ""
            var lastNonEmptySample = ""
            val children = mutableListOf<WidgetLayer>()
            parts.forEach { part ->
                val resolvedRaw = resolvePartText?.invoke(part)?.takeIf { it.isNotEmpty() }
                val sample = if (resolvedRaw != null) {
                    if (rootLayer.uppercase) resolvedRaw.uppercase(Locale.getDefault()) else resolvedRaw
                } else {
                    sampleTextForMeasure(part, rootLayer.uppercase)
                }
                val prevWidth = if (combinedSample.isEmpty()) 0f else paint.measureText(combinedSample)
                val nextCombined = combinedSample + sample
                val stepAdvance = if (sample.isEmpty()) {
                    0f
                } else {
                    (paint.measureText(nextCombined) - prevWidth).coerceAtLeast(
                        if (part.isBlank()) fontSize * 0.25f else 1f
                    )
                }
                if (part.isNotBlank()) {
                    val ownWidth = paint.measureText(sample).coerceAtLeast(stepAdvance)
                    // Extra +1f on the right prevents StaticLayout truncation without shifting left-aligned glyphs.
                    val partW = roundHalf(max(2f, kotlin.math.ceil((ownWidth + strokeExtra).toDouble()).toFloat() + 1f))
                    val childX = roundHalf(cursorX)
                    children += rootLayer.copy(
                        x = childX,
                        y = 0f,
                        width = partW,
                        height = h,
                        text = part,
                        align = "left",
                        alpha = 1f,
                        rotation = null,
                        pivotX = 0.5f,
                        pivotY = 0.5f,
                        locked = false,
                        flipX = false,
                        flipY = false,
                        visibleWhen = null,
                        maskMode = "none"
                    )
                    lastNonEmptySample = sample
                }
                combinedSample = nextCombined
                cursorX += stepAdvance
            }

            if (children.size < 2) return@commitMutation

            val trailingLetterGap = if (lastNonEmptySample.isNotEmpty() && rootLayer.letterSpacing > 0f) {
                rootLayer.letterSpacing * fontSize
            } else {
                0f
            }
            val visualAdvance = max(12f, cursorX - trailingLetterGap)
            val contentRight = children.maxOf { it.x + it.width }
            val finalGroupW = roundHalf(max(12f, max(contentRight, cursorX)))
            val groupX = when (rootLayer.align.lowercase(Locale.US)) {
                "center" -> roundHalf(rootLayer.x + (rootLayer.width - visualAdvance) * 0.5f)
                "right" -> roundHalf(rootLayer.x + rootLayer.width - visualAdvance)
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
            preset = preset.copy(
                layers = mutable,
                touchZones = syncAllLinkedZones(mutable, preset.touchZones)
            )
            selectedPath = listOf(rootIdx, 0)
            multiSelectedIndices = emptySet()
            didSplit = true
        }
        return didSplit
    }

    internal fun smartSplitTextParts(raw: String): List<String> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        if (SPLIT_TIME_TOKEN_REGEX.containsMatchIn(text)) {
            val out = mutableListOf<String>()
            var pos = 0
            for (match in SPLIT_TIME_TOKEN_REGEX.findAll(text)) {
                if (match.range.first > pos) {
                    out += text.substring(pos, match.range.first)
                }
                val pattern = match.groupValues[1].trim()
                val segments = SPLIT_TIME_SEGMENT_REGEX
                    .findAll(pattern)
                    .map { it.value }
                    .filter { it.isNotEmpty() }
                    .toList()
                if (segments.count { it.isNotBlank() } >= 2) {
                    segments.forEach { seg ->
                        out += if (seg.any { it.isLetter() }) "{{time:$seg}}" else seg
                    }
                } else {
                    out += match.value
                }
                pos = match.range.last + 1
            }
            if (pos < text.length) out += text.substring(pos)
            if (out.count { it.isNotBlank() } >= 2) return out
        }

        val wordAndTokenParts = SPLIT_WORD_TOKEN_REGEX
            .findAll(text)
            .map { it.value }
            .filter { it.isNotEmpty() }
            .toList()
        val nonBlankChunks = wordAndTokenParts.count { it.isNotBlank() }
        if (nonBlankChunks >= 2) return wordAndTokenParts

        // Single plain word fallback: split per character
        val charParts = text.map { it.toString() }
        return if (charParts.count { it.isNotBlank() } >= 2) charParts else emptyList()
    }

    private fun sampleTextForMeasure(part: String, uppercase: Boolean): String {
        val lower = part.lowercase(Locale.US)
        return when {
            lower == "{{time:hh}}" || lower == "{{time:mm}}" || lower == "{{time:ss}}" -> "00"
            lower == "{{time:h}}" || lower == "{{time:m}}" || lower == "{{time:s}}" -> "0"
            lower.startsWith("{{time:a") || lower == "{{ampm}}" -> "PM"
            part.startsWith("{{") && part.endsWith("}}") -> "00"
            part.startsWith("$") && part.endsWith("$") -> "00"
            uppercase -> part.uppercase(Locale.getDefault())
            else -> part
        }
    }

    private fun typefaceForWeight(weight: String): AndroidTypeface = when (weight.lowercase(Locale.US)) {
        "black", "extrabold", "heavy" -> AndroidTypeface.create("sans-serif-black", AndroidTypeface.NORMAL)
        "bold" -> AndroidTypeface.create(AndroidTypeface.DEFAULT, AndroidTypeface.BOLD)
        "semibold", "medium" -> AndroidTypeface.create("sans-serif-medium", AndroidTypeface.NORMAL)
        "light" -> AndroidTypeface.create("sans-serif-light", AndroidTypeface.NORMAL)
        "thin" -> AndroidTypeface.create("sans-serif-thin", AndroidTypeface.NORMAL)
        "mono-bold" -> AndroidTypeface.create("monospace", AndroidTypeface.BOLD)
        "mono" -> AndroidTypeface.create("monospace", AndroidTypeface.NORMAL)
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
    ): Boolean = layer is ShapeLayer &&
        layer.maskMode.equals("none", ignoreCase = true) &&
        WidgetStyleApplier.isOuterFrameBorder(layer, canvas.width, canvas.height)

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
            selectedPath = listOf(updated.lastIndex)
            multiSelectedIndices = emptySet()
        }
    }

    fun moveLayerUp(index: Int = selectedLayerIndex ?: -1) {
        val path = selectedPath
        if (index == selectedLayerIndex && path != null && path.size >= 2) {
            val parentPath = path.dropLast(1)
            val childIdx = path.last()
            val parent = LayerTransformEngine.getLayerAtPath(preset, parentPath) as? GroupLayer ?: return
            if (childIdx !in parent.children.indices || childIdx >= parent.children.lastIndex) return
            commitMutation {
                val target = childIdx + 1
                var updated = LayerTransformEngine.replaceLayerAtPath(preset, parentPath) { group ->
                    if (group !is GroupLayer) return@replaceLayerAtPath group
                    val mutableChildren = group.children.toMutableList()
                    val item = mutableChildren[childIdx]
                    mutableChildren[childIdx] = mutableChildren[target]
                    mutableChildren[target] = item
                    group.copy(children = mutableChildren)
                }
                updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
                preset = updated.copy(
                    touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
                )
                swapHiddenChildSiblings(parentPath, childIdx, target)
                selectedPath = parentPath + target
                multiSelectedIndices = emptySet()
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
            swapHiddenChildRoots(index, target)
            preset = preset.copy(layers = mutable)
            selectedPath = selectedPath?.let { current ->
                when (current.firstOrNull()) {
                    index -> listOf(target) + current.drop(1)
                    target -> listOf(index) + current.drop(1)
                    else -> current
                }
            }
            multiSelectedIndices = swapSetIndices(multiSelectedIndices, index, target)
        }
    }

    fun moveLayerDown(index: Int = selectedLayerIndex ?: -1) {
        val path = selectedPath
        if (index == selectedLayerIndex && path != null && path.size >= 2) {
            val parentPath = path.dropLast(1)
            val childIdx = path.last()
            val parent = LayerTransformEngine.getLayerAtPath(preset, parentPath) as? GroupLayer ?: return
            if (childIdx !in parent.children.indices || childIdx <= 0) return
            commitMutation {
                val target = childIdx - 1
                var updated = LayerTransformEngine.replaceLayerAtPath(preset, parentPath) { group ->
                    if (group !is GroupLayer) return@replaceLayerAtPath group
                    val mutableChildren = group.children.toMutableList()
                    val item = mutableChildren[childIdx]
                    mutableChildren[childIdx] = mutableChildren[target]
                    mutableChildren[target] = item
                    group.copy(children = mutableChildren)
                }
                updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
                preset = updated.copy(
                    touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
                )
                swapHiddenChildSiblings(parentPath, childIdx, target)
                selectedPath = parentPath + target
                multiSelectedIndices = emptySet()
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
            swapHiddenChildRoots(index, target)
            preset = preset.copy(layers = mutable)
            selectedPath = selectedPath?.let { current ->
                when (current.firstOrNull()) {
                    index -> listOf(target) + current.drop(1)
                    target -> listOf(index) + current.drop(1)
                    else -> current
                }
            }
            multiSelectedIndices = swapSetIndices(multiSelectedIndices, index, target)
        }
    }

    fun duplicateSelectedLayer() {
        val path = selectedPath ?: return
        if (path.size >= 2) {
            val parentPath = path.dropLast(1)
            val childIdx = path.last()
            val parent = LayerTransformEngine.getLayerAtPath(preset, parentPath) as? GroupLayer ?: return
            val sourceChild = parent.children.getOrNull(childIdx) ?: return
            commitMutation {
                val copy = withBounds(
                    sourceChild,
                    roundHalf(sourceChild.x + 8f),
                    roundHalf(sourceChild.y + 8f),
                    sourceChild.width,
                    sourceChild.height
                ).let(::unlockLayer)
                val insertAt = childIdx + 1
                var updated = LayerTransformEngine.replaceLayerAtPath(preset, parentPath) { group ->
                    if (group !is GroupLayer) return@replaceLayerAtPath group
                    val mutableChildren = group.children.toMutableList()
                    mutableChildren.add(insertAt, copy)
                    group.copy(children = mutableChildren)
                }
                updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
                preset = updated.copy(
                    touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
                )
                val srcChildKey = path.joinToString(".")
                val srcChildAlpha = hiddenChildAlphaCache[srcChildKey]
                shiftHiddenChildSiblingsUp(parentPath, insertAt)
                if (srcChildAlpha != null) {
                    hiddenChildAlphaCache[(parentPath + insertAt).joinToString(".")] = srcChildAlpha
                }
                selectedPath = parentPath + insertAt
                multiSelectedIndices = emptySet()
            }
            return
        }
        val index = path[0]
        val source = preset.layers.getOrNull(index) ?: return
        commitMutation {
            val maxX = (preset.canvas.width - source.width).coerceAtLeast(0f)
            val maxY = (preset.canvas.height - source.height).coerceAtLeast(0f)
            val nx = roundHalf((source.x + 12f).coerceIn(0f, maxX))
            val ny = roundHalf((source.y + 12f).coerceIn(0f, maxY))
            val copy = withBounds(source, nx, ny, source.width, source.height)
                .let(::unlockLayer)
                .let { if (it is GroupLayer) applyGroupLayout(it) else it }
            val insertAt = index + 1
            val mutable = preset.layers.toMutableList()
            mutable.add(insertAt, copy)

            shiftIndicesUp(hiddenAlphaCache, insertAt)
            shiftIndicesUp(linkedZoneIds, insertAt)
            hiddenAlphaCache[index]?.let { hiddenAlphaCache[insertAt] = it }
            val duplicatedSubEntries = hiddenChildAlphaCache.entries
                .filter { it.key.startsWith("$index.") }
                .map { it.key.substringAfter('.') to it.value }
            shiftHiddenChildRootsUp(insertAt)
            duplicatedSubEntries.forEach { (suffix, alpha) ->
                hiddenChildAlphaCache["$insertAt.$suffix"] = alpha
            }

            preset = preset.copy(layers = mutable)
            selectedPath = listOf(insertAt)
            multiSelectedIndices = emptySet()
        }
    }

    fun isPathHidden(path: List<Int>): Boolean {
        val layer = LayerTransformEngine.getLayerAtPath(preset, path) ?: return false
        return layerAlpha(layer) <= 0.005f
    }

    fun toggleVisibilityAtPath(path: List<Int>) {
        if (path.isEmpty()) return
        if (path.size == 1) {
            toggleLayerVisibility(path[0])
            return
        }
        val child = LayerTransformEngine.getLayerAtPath(preset, path) ?: return
        val key = path.joinToString(".")
        commitMutation {
            val currentAlpha = layerAlpha(child)
            val nextAlpha = if (currentAlpha <= 0.005f) {
                val restored = hiddenChildAlphaCache.remove(key) ?: 1f
                if (restored <= 0.05f) 1f else restored
            } else {
                hiddenChildAlphaCache[key] = currentAlpha
                0f
            }
            var updated = LayerTransformEngine.replaceLayerAtPath(preset, path) {
                withAlpha(it, nextAlpha)
            }
            updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
            preset = updated.copy(
                touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
            )
        }
    }

    fun toggleLayerVisibility(index: Int = selectedLayerIndex ?: -1) {
        val path = selectedPath
        if (index == selectedLayerIndex && path != null && path.size >= 2) {
            toggleVisibilityAtPath(path)
            return
        }
        val layer = preset.layers.getOrNull(index) ?: return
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
            val nextLayer = withAlpha(layer, nextAlpha).let {
                if (it is GroupLayer) applyGroupLayout(it) else it
            }
            updatedLayers[index] = nextLayer
            preset = preset.copy(
                layers = updatedLayers,
                touchZones = syncAllLinkedZones(updatedLayers, preset.touchZones)
            )
        }
    }

    fun toggleLayerLock(index: Int = selectedLayerIndex ?: -1) {
        toggleLockAtPath(listOf(index))
    }

    fun toggleLockAtPath(path: List<Int>) {
        val layer = LayerTransformEngine.getLayerAtPath(preset, path) ?: return
        commitMutation {
            val nextLocked = !layer.locked
            val updated = LayerTransformEngine.replaceLayerAtPath(preset, path) { target ->
                setLayerLocked(target, nextLocked)
            }
            preset = updated
            if (path.size == 1 && nextLocked) {
                multiSelectedIndices = multiSelectedIndices - path[0]
            }
        }
    }

    fun deleteSelectedLayer() {
        val path = selectedPath ?: return
        if (path.size >= 2) {
            commitMutation {
                var currentPreset = preset
                var removePath = path
                while (removePath.size >= 2) {
                    val parentPath = removePath.dropLast(1)
                    val childIdx = removePath.last()
                    val parent = LayerTransformEngine.getLayerAtPath(currentPreset, parentPath) as? GroupLayer ?: break
                    if (childIdx !in parent.children.indices) break
                    val mutableChildren = parent.children.toMutableList()
                    mutableChildren.removeAt(childIdx)
                    if (mutableChildren.isNotEmpty()) {
                        currentPreset = LayerTransformEngine.replaceLayerAtPath(currentPreset, parentPath) { grp ->
                            if (grp is GroupLayer) grp.copy(children = mutableChildren) else grp
                        }
                        currentPreset = LayerTransformEngine.applyAncestorLayouts(currentPreset, removePath)
                        shiftHiddenChildSiblingsAfterReplace(parentPath, childIdx, -1)
                        preset = currentPreset.copy(
                            touchZones = syncAllLinkedZones(currentPreset.layers, currentPreset.touchZones)
                        )
                        val nextChildIdx = if (childIdx < mutableChildren.size) childIdx else mutableChildren.lastIndex
                        selectedPath = parentPath + nextChildIdx
                        multiSelectedIndices = emptySet()
                        return@commitMutation
                    }
                    // Parent group is now empty; continue removing upwards.
                    removePath = parentPath
                }

                // Removing an emptied root group.
                val rootIdx = removePath[0]
                if (rootIdx in currentPreset.layers.indices) {
                    val removedZoneId = linkedZoneIds.remove(rootIdx)
                    val mutableLayers = currentPreset.layers.toMutableList()
                    mutableLayers.removeAt(rootIdx)
                    hiddenAlphaCache.remove(rootIdx)
                    shiftIndicesDown(hiddenAlphaCache, rootIdx)
                    shiftIndicesDown(linkedZoneIds, rootIdx)
                    shiftHiddenChildRootsDown(rootIdx)
                    val nextZones = if (removedZoneId != null) {
                        currentPreset.touchZones.filterNot { it.id == removedZoneId }
                    } else {
                        currentPreset.touchZones
                    }
                    preset = currentPreset.copy(layers = mutableLayers, touchZones = nextZones)
                    multiSelectedIndices = shiftSetIndicesDown(multiSelectedIndices, rootIdx)
                    aspectLockOverride = null
                    selectedPath = when {
                        mutableLayers.isEmpty() -> null
                        rootIdx < mutableLayers.size -> listOf(rootIdx)
                        else -> listOf(mutableLayers.lastIndex)
                    }
                }
            }
            return
        }
        val index = path[0]
        if (index !in preset.layers.indices) return
        commitMutation {
            val removedZoneId = linkedZoneIds.remove(index)
            val mutableLayers = preset.layers.toMutableList()
            mutableLayers.removeAt(index)

            hiddenAlphaCache.remove(index)
            shiftIndicesDown(hiddenAlphaCache, index)
            shiftIndicesDown(linkedZoneIds, index)
            shiftHiddenChildRootsDown(index)

            val nextZones = if (removedZoneId != null) {
                preset.touchZones.filterNot { it.id == removedZoneId }
            } else {
                preset.touchZones
            }

            preset = preset.copy(layers = mutableLayers, touchZones = nextZones)
            multiSelectedIndices = shiftSetIndicesDown(multiSelectedIndices, index)
            aspectLockOverride = null
            selectedPath = when {
                mutableLayers.isEmpty() -> null
                index < mutableLayers.size -> listOf(index)
                else -> listOf(mutableLayers.lastIndex)
            }
        }
    }

    private fun transformTargetKey(target: TransformTarget): String = when (target) {
        is TransformTarget.Single -> "S:${target.path.joinToString(".")}"
        is TransformTarget.Multi -> "M:${target.paths.map { it.joinToString(".") }.sorted().joinToString(",")}"
        TransformTarget.AllContent -> "ALL"
    }

    fun defaultCornerAspectLocked(target: TransformTarget = activeTransformTarget): Boolean = when (target) {
        TransformTarget.AllContent -> true
        is TransformTarget.Multi -> true
        is TransformTarget.Single -> {
            val layer = LayerTransformEngine.getLayerAtPath(preset, target.path)
            layer is GroupLayer || layer is ImageLayer || layer is PathLayer
        }
    }

    fun isCornerAspectLocked(target: TransformTarget = activeTransformTarget): Boolean {
        val key = transformTargetKey(target)
        val override = aspectLockOverride
        return if (override != null && override.first == key) {
            override.second
        } else {
            defaultCornerAspectLocked(target)
        }
    }

    var cornerAspectLocked: Boolean
        get() = isCornerAspectLocked(activeTransformTarget)
        set(value) {
            setCornerAspectLocked(value, activeTransformTarget)
        }

    fun setCornerAspectLocked(locked: Boolean, target: TransformTarget = activeTransformTarget) {
        aspectLockOverride = transformTargetKey(target) to locked
    }

    fun isPathLinkedToTouchZone(path: List<Int>): Boolean =
        path.size == 1 && isLayerLinkedToTouchZone(path[0])

    fun duplicateMultiSelected(): Boolean {
        val indices = multiSelectedIndices
            .filter { idx ->
                val layer = preset.layers.getOrNull(idx)
                layer != null && !layer.locked && !isOuterFrameBorderLayer(layer, preset.canvas)
            }
            .sorted()
        if (indices.isEmpty()) return false
        commitMutation {
            val mutable = preset.layers.toMutableList()
            val borderIndices = LayerTransformEngine.outerFrameBorderIndices(preset)
            var insertAt = mutable.size
            while (insertAt > 0 && (insertAt - 1) in borderIndices) {
                insertAt--
            }
            val sourceHidden = indices.associateWith { hiddenAlphaCache[it] }
            val sourceHiddenChildren = indices.associateWith { rootIdx ->
                hiddenChildAlphaCache.entries
                    .filter { it.key.startsWith("$rootIdx.") }
                    .map { it.key.substringAfter('.') to it.value }
            }
            val newSelected = mutableSetOf<Int>()
            val cw = preset.canvas.width
            val ch = preset.canvas.height
            for (idx in indices) {
                val source = preset.layers[idx]
                val maxX = (cw - source.width).coerceAtLeast(0f)
                val maxY = (ch - source.height).coerceAtLeast(0f)
                val nx = roundHalf((source.x + 12f).coerceIn(0f, maxX))
                val ny = roundHalf((source.y + 12f).coerceIn(0f, maxY))
                val copy = withBounds(source, nx, ny, source.width, source.height)
                    .let(::unlockLayer)
                    .let { if (it is GroupLayer) applyGroupLayout(it) else it }
                val newIdx = insertAt++
                shiftIndicesUp(hiddenAlphaCache, newIdx)
                shiftIndicesUp(linkedZoneIds, newIdx)
                shiftHiddenChildRootsUp(newIdx)
                mutable.add(newIdx, copy)
                sourceHidden[idx]?.let { hiddenAlphaCache[newIdx] = it }
                sourceHiddenChildren[idx]?.forEach { (suffix, alpha) ->
                    hiddenChildAlphaCache["$newIdx.$suffix"] = alpha
                }
                newSelected.add(newIdx)
            }
            preset = preset.copy(
                layers = mutable,
                touchZones = syncAllLinkedZones(mutable, preset.touchZones)
            )
            multiSelectedIndices = newSelected
            isMultiSelectMode = newSelected.size >= 2
            if (newSelected.size == 1) {
                selectedPath = listOf(newSelected.first())
            }
        }
        return true
    }

    fun areAllMultiSelectedHidden(): Boolean {
        val indices = multiSelectedIndices.filter { it in preset.layers.indices }
        return indices.isNotEmpty() && indices.all { isLayerHidden(it) }
    }

    fun toggleHideMultiSelected(): Boolean {
        val indices = multiSelectedIndices
            .filter { idx ->
                val layer = preset.layers.getOrNull(idx)
                layer != null && !layer.locked && !isOuterFrameBorderLayer(layer, preset.canvas)
            }
            .sorted()
        if (indices.isEmpty()) return false
        val showAll = indices.all { isLayerHidden(it) }
        commitMutation {
            val updatedLayers = preset.layers.toMutableList()
            for (idx in indices) {
                val layer = updatedLayers[idx]
                val currentAlpha = layerAlpha(layer)
                val nextAlpha = if (showAll) {
                    val restored = hiddenAlphaCache.remove(idx) ?: 1f
                    if (restored <= 0.05f) 1f else restored
                } else {
                    if (currentAlpha > 0.005f) hiddenAlphaCache[idx] = currentAlpha
                    0f
                }
                updatedLayers[idx] = withAlpha(layer, nextAlpha).let {
                    if (it is GroupLayer) applyGroupLayout(it) else it
                }
            }
            preset = preset.copy(
                layers = updatedLayers,
                touchZones = syncAllLinkedZones(updatedLayers, preset.touchZones)
            )
        }
        return true
    }

    fun deleteMultiSelected(): Boolean {
        val indices = multiSelectedIndices
            .filter { idx ->
                val layer = preset.layers.getOrNull(idx)
                layer != null && !layer.locked && !isOuterFrameBorderLayer(layer, preset.canvas)
            }
            .sortedDescending()
        if (indices.isEmpty()) return false
        commitMutation {
            val mutableLayers = preset.layers.toMutableList()
            val removedZoneIds = mutableSetOf<String>()
            for (idx in indices) {
                linkedZoneIds.remove(idx)?.let(removedZoneIds::add)
                mutableLayers.removeAt(idx)
                hiddenAlphaCache.remove(idx)
                shiftIndicesDown(hiddenAlphaCache, idx)
                shiftIndicesDown(linkedZoneIds, idx)
                shiftHiddenChildRootsDown(idx)
            }
            val nextZones = if (removedZoneIds.isNotEmpty()) {
                preset.touchZones.filterNot { it.id in removedZoneIds }
            } else {
                preset.touchZones
            }
            preset = preset.copy(
                layers = mutableLayers,
                touchZones = syncAllLinkedZones(mutableLayers, nextZones)
            )
            multiSelectedIndices = emptySet()
            isMultiSelectMode = false
            aspectLockOverride = null
            selectedPath = null
        }
        return true
    }

    data class OuterBorderInfo(
        val layerIndex: Int,
        val strokeWidth: Float,
        val colorHex: String,
        val opacity: Float
    )

    fun currentOuterBorderInfo(): OuterBorderInfo? {
        val borderIdx = LayerTransformEngine.outerFrameBorderIndices(preset).maxOrNull() ?: return null
        val border = preset.layers.getOrNull(borderIdx) as? ShapeLayer ?: return null
        val parsed = WidgetStyleApplier.parseColorOrNull(border.strokeColor) ?: return null
        val opacity = (AndroidColor.alpha(parsed) / 255f).coerceIn(0f, 1f)
        val opaqueHex = String.format(
            Locale.US,
            "#%06X",
            parsed and 0x00FFFFFF
        )
        return OuterBorderInfo(
            layerIndex = borderIdx,
            strokeWidth = border.strokeWidth.coerceIn(0f, 4f),
            colorHex = opaqueHex,
            opacity = opacity
        )
    }

    fun updateCanvasCornerRadius(radius: Float, inGesture: Boolean = false) {
        val clamped = radius.coerceIn(0f, min(preset.canvas.width, preset.canvas.height) * 0.5f)
        commitMutation(inGesture = inGesture) {
            val borderIndices = LayerTransformEngine.outerFrameBorderIndices(preset)
            val nextCanvas = preset.canvas.copy(cornerRadius = clamped)
            val nextLayers = if (borderIndices.isEmpty()) {
                preset.layers
            } else {
                preset.layers.mapIndexed { idx, layer ->
                    if (idx in borderIndices && layer is ShapeLayer) {
                        val inset = layer.strokeWidth * 0.5f
                        layer.copy(cornerRadius = (clamped - inset).coerceAtLeast(0f))
                    } else {
                        layer
                    }
                }
            }
            preset = preset.copy(canvas = nextCanvas, layers = nextLayers)
        }
    }

    fun updateCanvasBorder(
        widthDp: Float,
        colorHex: String?,
        opacity: Float,
        inGesture: Boolean = false
    ) {
        val strokeW = widthDp.coerceIn(0f, 4f)
        val clampedOpacity = opacity.coerceIn(0f, 1f)
        commitMutation(inGesture = inGesture) {
            val vw = preset.canvas.width.coerceAtLeast(1f)
            val vh = preset.canvas.height.coerceAtLeast(1f)
            val borderIndices = LayerTransformEngine.outerFrameBorderIndices(preset).sorted()
            if (strokeW <= 0.05f || clampedOpacity <= 0.01f || colorHex.isNullOrBlank()) {
                if (borderIndices.isEmpty()) return@commitMutation
                val mutable = preset.layers.toMutableList()
                val removedZoneIds = mutableSetOf<String>()
                for (idx in borderIndices.asReversed()) {
                    linkedZoneIds.remove(idx)?.let(removedZoneIds::add)
                    mutable.removeAt(idx)
                    hiddenAlphaCache.remove(idx)
                    shiftIndicesDown(hiddenAlphaCache, idx)
                    shiftIndicesDown(linkedZoneIds, idx)
                    shiftHiddenChildRootsDown(idx)
                    multiSelectedIndices = shiftSetIndicesDown(multiSelectedIndices, idx)
                    selectedPath = selectedPath?.let { cur ->
                        val root = cur.firstOrNull() ?: return@let null
                        when {
                            root == idx -> null
                            root > idx -> listOf(root - 1) + cur.drop(1)
                            else -> cur
                        }
                    }
                }
                val nextZones = if (removedZoneIds.isNotEmpty()) {
                    preset.touchZones.filterNot { it.id in removedZoneIds }
                } else {
                    preset.touchZones
                }
                preset = preset.copy(layers = mutable, touchZones = nextZones)
                return@commitMutation
            }

            val baseColor = WidgetStyleApplier.parseColorOrNull(colorHex) ?: AndroidColor.parseColor("#E1E0DC")
            val opaqueBase = AndroidColor.rgb(
                AndroidColor.red(baseColor),
                AndroidColor.green(baseColor),
                AndroidColor.blue(baseColor)
            )
            val argb = WidgetStyleApplier.scaleAlpha(opaqueBase, clampedOpacity)
            val formattedHex = WidgetStyleApplier.formatHexArgb(argb)
            val inset = strokeW * 0.5f
            val cornerR = (preset.canvas.cornerRadius - inset).coerceAtLeast(0f)

            val mutable = preset.layers.toMutableList()
            val primaryIdx = borderIndices.lastOrNull()
            val removedZoneIds = mutableSetOf<String>()
            if (primaryIdx != null) {
                val existing = mutable[primaryIdx] as ShapeLayer
                mutable[primaryIdx] = existing.copy(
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
                // Drop stale duplicate outer borders so rendered border & inspector info stay 1:1.
                for (dupIdx in borderIndices.dropLast(1).asReversed()) {
                    linkedZoneIds.remove(dupIdx)?.let(removedZoneIds::add)
                    mutable.removeAt(dupIdx)
                    hiddenAlphaCache.remove(dupIdx)
                    shiftIndicesDown(hiddenAlphaCache, dupIdx)
                    shiftIndicesDown(linkedZoneIds, dupIdx)
                    shiftHiddenChildRootsDown(dupIdx)
                    multiSelectedIndices = shiftSetIndicesDown(multiSelectedIndices, dupIdx)
                    selectedPath = selectedPath?.let { cur ->
                        val root = cur.firstOrNull() ?: return@let null
                        when {
                            root == dupIdx -> null
                            root > dupIdx -> listOf(root - 1) + cur.drop(1)
                            else -> cur
                        }
                    }
                }
            } else {
                mutable.add(
                    ShapeLayer(
                        shape = "rect",
                        x = inset,
                        y = inset,
                        width = (vw - strokeW).coerceAtLeast(1f),
                        height = (vh - strokeW).coerceAtLeast(1f),
                        cornerRadius = cornerR,
                        fillColor = null,
                        strokeColor = formattedHex,
                        strokeWidth = strokeW,
                        alpha = 1f
                    )
                )
            }
            val nextZones = if (removedZoneIds.isNotEmpty()) {
                preset.touchZones.filterNot { it.id in removedZoneIds }
            } else {
                preset.touchZones
            }
            preset = preset.copy(layers = mutable, touchZones = nextZones)
        }
    }

    fun detectCanvasSurfacePreset(): dev.aether.feature.widgets.model.WidgetSurfacePreset {
        val targetPreset = dev.aether.feature.widgets.model.WidgetSurfacePreset.entries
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
        val parsedBg = WidgetStyleApplier.parseColorOrNull(bgColorRaw)
        for (opt in targetPreset) {
            if (opt == dev.aether.feature.widgets.model.WidgetSurfacePreset.DEFAULT) continue
            if (isCircleBackdrop) {
                val expectedGrad = WidgetStyleApplier.surfaceGradientForCircle(opt, isInnerDial = false)
                if (expectedGrad != null && bgGrad == expectedGrad) return opt
                if (opt == dev.aether.feature.widgets.model.WidgetSurfacePreset.AMOLED &&
                    bgGrad == null &&
                    parsedBg == AndroidColor.parseColor("#FF0E0E10")
                ) return opt
            } else {
                val resolved = WidgetStyleApplier.resolveEffectiveCanvasSurface(
                    presetBgColor = AndroidColor.parseColor("#FF141416"),
                    presetBgGradient = null,
                    surfacePreset = opt,
                    surfaceTint = null,
                    bgOpacity = 1f
                ) ?: continue
                if (resolved.backgroundGradient != null && bgGrad == resolved.backgroundGradient) return opt
                if (resolved.backgroundGradient == null && bgGrad == null && parsedBg == resolved.backgroundColor) return opt
            }
        }
        return dev.aether.feature.widgets.model.WidgetSurfacePreset.DEFAULT
    }

    fun applyCanvasSurfacePreset(surfacePreset: dev.aether.feature.widgets.model.WidgetSurfacePreset) {
        val defaultBg = AndroidColor.parseColor("#FF141416")
        commitMutation {
            val isTrans = WidgetStyleApplier.isTransparentCanvas(preset)
            val backdropIndices = LayerTransformEngine.outerBackdropIndices(preset)
            val borderIndices = LayerTransformEngine.outerFrameBorderIndices(preset)
            if (isTrans && backdropIndices.isNotEmpty()) {
                val mutable = preset.layers.toMutableList()
                val vw = preset.canvas.width.coerceAtLeast(1f)
                val vh = preset.canvas.height.coerceAtLeast(1f)
                var rectRimToAdd: ShapeLayer? = null
                for (idx in backdropIndices) {
                    val shape = mutable[idx] as? ShapeLayer ?: continue
                    if (shape.shape.equals("circle", ignoreCase = true)) {
                        val isInnerDial = shape.width < vw * 0.94f
                        mutable[idx] = when (surfacePreset) {
                            dev.aether.feature.widgets.model.WidgetSurfacePreset.DEFAULT ->
                                shape.copy(fillColor = "#FF141416", fillGradient = null)
                            dev.aether.feature.widgets.model.WidgetSurfacePreset.AMOLED ->
                                shape.copy(fillColor = if (isInnerDial) "#FF000000" else "#FF0E0E10", fillGradient = null)
                            else -> shape.copy(
                                fillColor = "#00000000",
                                fillGradient = WidgetStyleApplier.surfaceGradientForCircle(surfacePreset, isInnerDial)
                            )
                        }
                    } else {
                        val resolved = WidgetStyleApplier.resolveEffectiveCanvasSurface(
                            presetBgColor = defaultBg,
                            presetBgGradient = null,
                            surfacePreset = surfacePreset,
                            surfaceTint = null,
                            bgOpacity = 1f,
                            suppressDefaultRim = borderIndices.isNotEmpty()
                        ) ?: continue
                        mutable[idx] = if (resolved.backgroundGradient != null) {
                            shape.copy(fillColor = "#00000000", fillGradient = resolved.backgroundGradient)
                        } else {
                            shape.copy(
                                fillColor = WidgetStyleApplier.formatHexArgb(resolved.backgroundColor),
                                fillGradient = null
                            )
                        }
                        if (borderIndices.isEmpty() && resolved.rimColor != null && rectRimToAdd == null) {
                            val strokeW = resolved.rimStrokeWidth
                            val inset = resolved.rimInset
                            rectRimToAdd = ShapeLayer(
                                shape = "rect",
                                x = inset,
                                y = inset,
                                width = (vw - strokeW).coerceAtLeast(1f),
                                height = (vh - strokeW).coerceAtLeast(1f),
                                cornerRadius = (shape.cornerRadius - inset).coerceAtLeast(0f),
                                fillColor = null,
                                strokeColor = WidgetStyleApplier.formatHexArgb(resolved.rimColor),
                                strokeWidth = strokeW,
                                alpha = 1f
                            )
                        }
                    }
                }
                if (rectRimToAdd != null) {
                    mutable.add(rectRimToAdd)
                }
                preset = preset.copy(layers = mutable)
                return@commitMutation
            }

            val resolved = WidgetStyleApplier.resolveEffectiveCanvasSurface(
                presetBgColor = defaultBg,
                presetBgGradient = null,
                surfacePreset = surfacePreset,
                surfaceTint = null,
                bgOpacity = 1f,
                suppressDefaultRim = borderIndices.isNotEmpty()
            ) ?: return@commitMutation
            val nextCanvas = if (resolved.backgroundGradient != null) {
                preset.canvas.copy(
                    backgroundColor = "#00000000",
                    backgroundGradient = resolved.backgroundGradient
                )
            } else {
                preset.canvas.copy(
                    backgroundColor = WidgetStyleApplier.formatHexArgb(resolved.backgroundColor),
                    backgroundGradient = null
                )
            }
            val nextLayers = if (borderIndices.isEmpty() && resolved.rimColor != null) {
                val strokeW = resolved.rimStrokeWidth
                val inset = resolved.rimInset
                val vw = preset.canvas.width.coerceAtLeast(1f)
                val vh = preset.canvas.height.coerceAtLeast(1f)
                preset.layers + ShapeLayer(
                    shape = "rect",
                    x = inset,
                    y = inset,
                    width = (vw - strokeW).coerceAtLeast(1f),
                    height = (vh - strokeW).coerceAtLeast(1f),
                    cornerRadius = (preset.canvas.cornerRadius - inset).coerceAtLeast(0f),
                    fillColor = null,
                    strokeColor = WidgetStyleApplier.formatHexArgb(resolved.rimColor),
                    strokeWidth = strokeW,
                    alpha = 1f
                )
            } else {
                preset.layers
            }
            preset = preset.copy(canvas = nextCanvas, layers = nextLayers)
        }
    }

    fun updateCanvas(inGesture: Boolean = false, transform: (CanvasSpec) -> CanvasSpec) {
        commitMutation(inGesture = inGesture) {
            preset = preset.copy(canvas = transform(preset.canvas))
        }
    }

    fun resizeCanvasPreset(
        canvasPreset: WidgetCanvasPreset,
        scaleContentToFit: Boolean = false
    ) {
        commitMutation {
            val oldCanvas = preset.canvas
            val oldW = oldCanvas.width.coerceAtLeast(1f)
            val oldH = oldCanvas.height.coerceAtLeast(1f)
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

            val borderIndices = LayerTransformEngine.outerFrameBorderIndices(preset)
            val backdropIndices = LayerTransformEngine.outerBackdropIndices(preset)
            val oldCx = oldW * 0.5f
            val oldCy = oldH * 0.5f
            val newCx = newW * 0.5f
            val newCy = newH * 0.5f
            val fitScale = min(newW / oldW, newH / oldH).coerceIn(0.05f, 4.0f)
            val centerDx = roundHalf((newW - oldW) * 0.5f)
            val centerDy = roundHalf((newH - oldH) * 0.5f)

            val updatedLayers = preset.layers.mapIndexed { idx, layer ->
                when {
                    idx in borderIndices && layer is ShapeLayer -> {
                        val inset = if (layer.strokeWidth > 0f) layer.strokeWidth * 0.5f else 0.75f
                        layer.copy(
                            x = inset,
                            y = inset,
                            width = (newW - inset * 2f).coerceAtLeast(10f),
                            height = (newH - inset * 2f).coerceAtLeast(10f),
                            cornerRadius = (newCorner - inset).coerceAtLeast(0f)
                        )
                    }
                    idx in backdropIndices && layer is ShapeLayer -> {
                        if (layer.shape.equals("circle", ignoreCase = true)) {
                            val nextSideW = roundHalf(max(1f, layer.width * fitScale))
                            val nextSideH = roundHalf(max(1f, layer.height * fitScale))
                            layer.copy(
                                x = roundHalf((newW - nextSideW) * 0.5f),
                                y = roundHalf((newH - nextSideH) * 0.5f),
                                width = nextSideW,
                                height = nextSideH,
                                strokeWidth = if (layer.strokeWidth > 0f) {
                                    roundHalf((layer.strokeWidth * fitScale).coerceAtLeast(0.5f))
                                } else {
                                    0f
                                }
                            )
                        } else {
                            val nextRadius = when {
                                abs(layer.cornerRadius - oldCanvas.cornerRadius) <= 2f -> newCorner
                                layer.cornerRadius <= 0f -> 0f
                                else -> layer.cornerRadius.coerceIn(0f, min(newW, newH) * 0.5f)
                            }
                            layer.copy(
                                x = 0f,
                                y = 0f,
                                width = newW,
                                height = newH,
                                cornerRadius = nextRadius
                            )
                        }
                    }
                    scaleContentToFit && abs(fitScale - 1f) > 0.001f -> {
                        val nextX = roundHalf(newCx + (layer.x - oldCx) * fitScale)
                        val nextY = roundHalf(newCy + (layer.y - oldCy) * fitScale)
                        val minW = LayerTransformEngine.childFloorForScale(
                            layer.width,
                            LayerTransformEngine.minDimensionFor(layer, isWidth = true, isChild = false),
                            fitScale
                        )
                        val minH = LayerTransformEngine.childFloorForScale(
                            layer.height,
                            LayerTransformEngine.minDimensionFor(layer, isWidth = false, isChild = false),
                            fitScale
                        )
                        val nextW = roundHalf(max(minW, layer.width * fitScale))
                        val nextH = roundHalf(max(minH, layer.height * fitScale))
                        LayerTransformEngine.scaleLayerProperties(
                            layer = layer,
                            x = nextX,
                            y = nextY,
                            width = nextW,
                            height = nextH,
                            sx = fitScale,
                            sy = fitScale,
                            relayoutAutoStackGroup = true
                        )
                    }
                    abs(centerDx) > 0.001f || abs(centerDy) > 0.001f -> {
                        withBounds(
                            layer = layer,
                            x = roundHalf(layer.x + centerDx),
                            y = roundHalf(layer.y + centerDy),
                            width = layer.width,
                            height = layer.height
                        )
                    }
                    else -> layer
                }
            }
            preset = preset.copy(
                canvas = newCanvas,
                layers = updatedLayers,
                touchZones = syncAllLinkedZones(updatedLayers, preset.touchZones)
            )
        }
    }

    fun updateSelectedLayer(
        inGesture: Boolean = false,
        transform: (WidgetLayer) -> WidgetLayer
    ) {
        val path = selectedPath ?: return
        updateLayerAtPath(path, inGesture = inGesture, transform = transform)
    }

    fun updateLayerAtPath(
        path: List<Int>,
        inGesture: Boolean = false,
        transform: (WidgetLayer) -> WidgetLayer
    ) {
        val currentTarget = LayerTransformEngine.getLayerAtPath(preset, path) ?: return
        commitMutation(inGesture = inGesture) {
            val next = transform(currentTarget)
            var updated = LayerTransformEngine.replaceLayerAtPath(preset, path) { next }
            if (path.size >= 2) {
                if (layerAlpha(next) > 0.005f) {
                    hiddenChildAlphaCache.remove(path.joinToString("."))
                }
                updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
            } else {
                // Keep hiddenAlphaCache aligned if user explicitly raised root alpha above 0
                if (layerAlpha(next) > 0.005f) {
                    hiddenAlphaCache.remove(path[0])
                }
                if (next.locked || isOuterFrameBorderLayer(next, preset.canvas)) {
                    multiSelectedIndices = multiSelectedIndices - path[0]
                }
            }
            preset = updated.copy(
                touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
            )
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
        val path = if (childIndex != null) listOf(index, childIndex) else listOf(index)
        updateLayerBoundsAtPath(path, x, y, width, height, inGesture = inGesture)
    }

    fun updateLayerBoundsAtPath(
        path: List<Int>,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        inGesture: Boolean = false
    ) {
        val current = LayerTransformEngine.getLayerAtPath(preset, path) ?: return
        val isChild = path.size >= 2
        val minW = LayerTransformEngine.minDimensionFor(current, isWidth = true, isChild = isChild)
        val minH = LayerTransformEngine.minDimensionFor(current, isWidth = false, isChild = isChild)
        val safeW = roundHalf(max(minW, width))
        val safeH = roundHalf(max(minH, height))
        val safeX = roundHalf(x)
        val safeY = roundHalf(y)

        commitMutation(inGesture = inGesture) {
            var updated = LayerTransformEngine.replaceLayerAtPath(preset, path) {
                withBounds(current, safeX, safeY, safeW, safeH)
            }
            if (isChild) {
                updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
            }
            preset = updated.copy(
                touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
            )
        }
    }

    fun applyAnchorToSelectedLayer(anchor: BuilderAnchor9, inset: Float = 0f) {
        anchorTarget(activeTransformTarget, anchor, inset)
    }

    fun toggleSelectedLayerLock() {
        val path = selectedPath ?: return
        toggleLockAtPath(path)
    }

    fun updateSelectedLayerRotation(rotation: String?, inGesture: Boolean = false) {
        val path = selectedPath ?: return
        updateLayerRotationAtPath(path, rotation, inGesture = inGesture)
    }

    fun updateLayerRotationAtPath(path: List<Int>, rotation: String?, inGesture: Boolean = false) {
        val normalized = rotation?.trim()?.takeIf { it.isNotEmpty() }
        updateLayerAtPath(path, inGesture = inGesture) { layer ->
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
        val path = selectedPath ?: return
        updateLayerPivotAtPath(path, pivotX, pivotY)
    }

    fun updateLayerPivotAtPath(path: List<Int>, pivotX: Float, pivotY: Float) {
        val px = pivotX.coerceIn(0f, 1f)
        val py = pivotY.coerceIn(0f, 1f)
        updateLayerAtPath(path) { layer ->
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
        val path = selectedPath ?: return
        toggleLayerFlipAtPath(path, horizontal)
    }

    fun toggleLayerFlipAtPath(path: List<Int>, horizontal: Boolean) {
        updateLayerAtPath(path) { layer ->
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

    private fun syncAllLinkedZones(
        layers: List<WidgetLayer>,
        zones: List<TouchZone>
    ): List<TouchZone> {
        if (linkedZoneIds.isEmpty() || zones.isEmpty()) return zones
        val layerByZoneId = mutableMapOf<String, WidgetLayer>()
        linkedZoneIds.forEach { (idx, zoneId) ->
            layers.getOrNull(idx)?.let { layer ->
                layerByZoneId[zoneId] = layer
            }
        }
        if (layerByZoneId.isEmpty()) return zones
        var changed = false
        val updated = zones.map { zone ->
            val layer = layerByZoneId[zone.id] ?: return@map zone
            if (zone.x != layer.x || zone.y != layer.y || zone.width != layer.width || zone.height != layer.height) {
                changed = true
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
        return if (changed) updated else zones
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
            selectedPath = listOf(preset.layers.lastIndex)
            multiSelectedIndices = emptySet()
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
            selectedPath = listOf(updated.lastIndex)
            multiSelectedIndices = emptySet()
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
            selectedPath = listOf(preset.layers.lastIndex)
            multiSelectedIndices = emptySet()
        }
    }

    fun applyGroupLayout(group: GroupLayer): GroupLayer = LayerTransformEngine.applyGroupLayout(group)

    fun fitSelectedGroupBoundsToChildren(): Boolean {
        val path = selectedPath ?: return false
        return fitGroupBoundsAtPath(path)
    }

    fun fitGroupBoundsAtPath(path: List<Int>): Boolean {
        val group = LayerTransformEngine.getLayerAtPath(preset, path) as? GroupLayer ?: return false
        val fitted = LayerTransformEngine.fitGroupBoundsToChildren(group)
        if (fitted === group || fitted == group) return false
        commitMutation {
            var updated = LayerTransformEngine.replaceLayerAtPath(preset, path) { fitted }
            if (path.size >= 2) {
                updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
            }
            preset = updated.copy(
                touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
            )
        }
        return true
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
        val alignMode = LayerAlignMode.fromKey(mode) ?: return
        val paths = multiSelectedIndices
            .filter { it in preset.layers.indices }
            .map { listOf(it) }
            .toSet()
        if (paths.size < 2) return
        alignTarget(TransformTarget.Multi(paths), alignMode)
    }

    fun distributeMultiSelected(horizontal: Boolean) {
        val paths = multiSelectedIndices
            .filter { it in preset.layers.indices }
            .map { listOf(it) }
            .toSet()
        if (paths.size < 3) return
        distributeTarget(TransformTarget.Multi(paths), horizontal)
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
                                fillColor = "#FFFFFFFF",
                                rotation = "{{minute_angle}}",
                                pivotX = 0.5f,
                                pivotY = 1f
                            ),
                            ShapeLayer(
                                shape = "pill",
                                x = roundHalf(r - max(1.2f, handW * 0.35f) * 0.5f),
                                y = roundHalf(r - s * 0.46f * 0.8f),
                                width = roundHalf(max(1.2f, handW * 0.35f)),
                                height = roundHalf(s * 0.46f),
                                fillColor = "#FFEF5350",
                                rotation = "{{second_angle}}",
                                pivotX = 0.5f,
                                pivotY = 0.8f
                            ),
                            ShapeLayer(
                                shape = "circle",
                                x = roundHalf(r - 4f),
                                y = roundHalf(r - 4f),
                                width = 8f,
                                height = 8f,
                                fillColor = "#FFEF5350"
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
                            ShapeLayer(
                                shape = "circle",
                                x = 8f,
                                y = 8f,
                                width = 42f,
                                height = 42f,
                                fillColor = "#FF26262C"
                            ),
                            PathLayer(
                                x = 19f,
                                y = 19f,
                                width = 20f,
                                height = 20f,
                                viewportWidth = 24f,
                                viewportHeight = 24f,
                                pathData = "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z",
                                fillColor = "#88E1E0DC"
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
                                width = roundHalf((w - 106f).coerceAtLeast(40f)),
                                height = 20f,
                                text = "{{media_title}}",
                                fontSize = 13f,
                                fontWeight = "semibold",
                                color = "#FFFFFFFF",
                                align = "left",
                                verticalAlign = "center",
                                maxLines = 1
                            ),
                            TextLayer(
                                x = 60f,
                                y = 30f,
                                width = roundHalf((w - 106f).coerceAtLeast(40f)),
                                height = 18f,
                                text = "{{media_artist}}",
                                fontSize = 11f,
                                fontWeight = "normal",
                                color = "#AAE1E0DC",
                                align = "left",
                                verticalAlign = "center",
                                maxLines = 1
                            ),
                            ShapeLayer(
                                shape = "circle",
                                x = roundHalf(w - 42f),
                                y = 13f,
                                width = 32f,
                                height = 32f,
                                fillColor = "#FFFFFFFF"
                            ),
                            PathLayer(
                                x = roundHalf(w - 34f),
                                y = 21f,
                                width = 16f,
                                height = 16f,
                                viewportWidth = 24f,
                                viewportHeight = 24f,
                                pathData = "M8 5v14l11-7z",
                                fillColor = "#FF161618",
                                visibleWhen = "\$if(mi(state)=PLAYING, 0, 1)\$"
                            ),
                            PathLayer(
                                x = roundHalf(w - 34f),
                                y = 21f,
                                width = 16f,
                                height = 16f,
                                viewportWidth = 24f,
                                viewportHeight = 24f,
                                pathData = "M6 19h4V5H6v14zm8-14v14h4V5h-4z",
                                fillColor = "#FF161618",
                                visibleWhen = "\$if(mi(state)=PLAYING, 1, 0)\$"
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
            selectedPath = listOf(updated.lastIndex)
            multiSelectedIndices = emptySet()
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
                blendMode = layer.blendMode,
                removeColor = layer.removeColor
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
                blendMode = layer.blendMode,
                removeColor = layer.removeColor
            )
            is TextLayer -> LayerStyleClipboard(
                fillColor = layer.color,
                fillGradient = layer.fillGradient,
                strokeColor = layer.strokeColor,
                strokeWidth = layer.strokeWidth,
                alpha = layer.alpha,
                shadow = layer.shadow,
                blendMode = layer.blendMode,
                removeColor = layer.removeColor
            )
            is ImageLayer -> LayerStyleClipboard(
                cornerRadius = layer.cornerRadius,
                alpha = layer.alpha,
                blendMode = layer.blendMode,
                removeColor = layer.removeColor
            )
            is GroupLayer -> LayerStyleClipboard(
                alpha = layer.alpha,
                blendMode = layer.blendMode,
                removeColor = layer.removeColor,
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
                    blendMode = clip.blendMode,
                    removeColor = clip.removeColor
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
                    blendMode = clip.blendMode,
                    removeColor = clip.removeColor
                )
                is TextLayer -> layer.copy(
                    color = clip.fillColor ?: layer.color,
                    fillGradient = clip.fillGradient,
                    strokeColor = clip.strokeColor,
                    strokeWidth = clip.strokeWidth,
                    alpha = clip.alpha,
                    shadow = clip.shadow,
                    blendMode = clip.blendMode,
                    removeColor = clip.removeColor
                )
                is ImageLayer -> layer.copy(
                    cornerRadius = clip.cornerRadius,
                    alpha = clip.alpha,
                    blendMode = clip.blendMode,
                    removeColor = clip.removeColor
                )
                is GroupLayer -> layer.copy(
                    alpha = clip.alpha,
                    blendMode = clip.blendMode,
                    removeColor = clip.removeColor,
                    tintColor = clip.fillColor,
                    sharedStrokeColor = clip.strokeColor,
                    sharedStrokeWidth = clip.strokeWidth.takeIf { it > 0f }
                )
            }
        }
        return true
    }

    fun captureTransformBaseline(target: TransformTarget = activeTransformTarget): TransformBaseline? =
        LayerTransformEngine.captureBaseline(preset, target)

    fun targetBounds(target: TransformTarget = activeTransformTarget): LayerBounds? =
        LayerTransformEngine.targetBounds(preset, target)

    fun translateTargetFromBaseline(
        baseline: TransformBaseline,
        dx: Float,
        dy: Float,
        inGesture: Boolean = false
    ) {
        commitMutation(inGesture = inGesture) {
            val next = LayerTransformEngine.translateFromBaseline(baseline, dx, dy)
            preset = next.copy(touchZones = syncAllLinkedZones(next.layers, next.touchZones))
        }
    }

    fun scaleTargetFromBaseline(
        baseline: TransformBaseline,
        factor: Float,
        inGesture: Boolean = false,
        minFactor: Float = 0.2f,
        maxFactor: Float = 4.0f
    ) {
        commitMutation(inGesture = inGesture) {
            val next = LayerTransformEngine.scaleFromBaseline(
                baseline = baseline,
                factor = factor,
                minFactor = minFactor,
                maxFactor = maxFactor
            )
            preset = next.copy(touchZones = syncAllLinkedZones(next.layers, next.touchZones))
        }
    }

    fun resizeTargetFromBaseline(
        baseline: TransformBaseline,
        newBounds: LayerBounds,
        aspectLocked: Boolean = true,
        constrainedAxis: TransformAxis? = null,
        inGesture: Boolean = false,
        anchorRatioX: Float = 0f,
        anchorRatioY: Float = 0f
    ) {
        commitMutation(inGesture = inGesture) {
            val next = LayerTransformEngine.resizeFromBaseline(
                baseline = baseline,
                newBounds = newBounds,
                aspectLocked = aspectLocked,
                constrainedAxis = constrainedAxis,
                anchorRatioX = anchorRatioX,
                anchorRatioY = anchorRatioY
            )
            preset = next.copy(touchZones = syncAllLinkedZones(next.layers, next.touchZones))
        }
    }

    fun rotateTargetFromBaseline(
        baseline: TransformBaseline,
        deltaDegrees: Float,
        snapDegrees: Float? = null,
        inGesture: Boolean = false
    ) {
        commitMutation(inGesture = inGesture) {
            val next = LayerTransformEngine.rotateFromBaseline(
                baseline = baseline,
                deltaDegrees = deltaDegrees,
                snapDegrees = snapDegrees
            )
            preset = next.copy(touchZones = syncAllLinkedZones(next.layers, next.touchZones))
        }
    }

    fun toggleTargetFlip(
        target: TransformTarget = activeTransformTarget,
        horizontal: Boolean
    ) {
        if (target is TransformTarget.Single) {
            toggleLayerFlipAtPath(target.path, horizontal = horizontal)
            return
        }
        val baseline = captureTransformBaseline(target) ?: return
        val cx = baseline.bounds.x + baseline.bounds.width * 0.5f
        val cy = baseline.bounds.y + baseline.bounds.height * 0.5f
        commitMutation {
            var updatedLayers = preset.layers
            baseline.paths.forEach { path ->
                val cur = LayerTransformEngine.getLayerAtPath(preset.copy(layers = updatedLayers), path) ?: return@forEach
                val nextX = if (horizontal) roundHalf(2f * cx - (cur.x + cur.width)) else cur.x
                val nextY = if (!horizontal) roundHalf(2f * cy - (cur.y + cur.height)) else cur.y
                val flipped = when (cur) {
                    is ShapeLayer -> cur.copy(x = nextX, y = nextY, flipX = if (horizontal) !cur.flipX else cur.flipX, flipY = if (!horizontal) !cur.flipY else cur.flipY)
                    is PathLayer -> cur.copy(x = nextX, y = nextY, flipX = if (horizontal) !cur.flipX else cur.flipX, flipY = if (!horizontal) !cur.flipY else cur.flipY)
                    is TextLayer -> cur.copy(x = nextX, y = nextY, flipX = if (horizontal) !cur.flipX else cur.flipX, flipY = if (!horizontal) !cur.flipY else cur.flipY)
                    is ImageLayer -> cur.copy(x = nextX, y = nextY, flipX = if (horizontal) !cur.flipX else cur.flipX, flipY = if (!horizontal) !cur.flipY else cur.flipY)
                    is GroupLayer -> cur.copy(x = nextX, y = nextY, flipX = if (horizontal) !cur.flipX else cur.flipX, flipY = if (!horizontal) !cur.flipY else cur.flipY)
                }
                updatedLayers = LayerTransformEngine.replaceLayerAtPath(preset.copy(layers = updatedLayers), path) { flipped }.layers
            }
            preset = preset.copy(
                layers = updatedLayers,
                touchZones = syncAllLinkedZones(updatedLayers, preset.touchZones)
            )
        }
    }

    fun alignTarget(
        target: TransformTarget = activeTransformTarget,
        mode: LayerAlignMode
    ) {
        commitMutation {
            val next = LayerTransformEngine.align(preset, target, mode)
            preset = next.copy(touchZones = syncAllLinkedZones(next.layers, next.touchZones))
        }
    }

    fun anchorTarget(
        target: TransformTarget = activeTransformTarget,
        anchor: BuilderAnchor9,
        inset: Float = 0f
    ) {
        commitMutation {
            val next = LayerTransformEngine.anchor(preset, target, anchor, inset = inset)
            preset = next.copy(touchZones = syncAllLinkedZones(next.layers, next.touchZones))
        }
    }

    fun fitTargetToCanvas(
        target: TransformTarget = activeTransformTarget,
        inset: Float = 0f
    ) {
        val container = if (target is TransformTarget.Single && target.path.size >= 2) {
            LayerTransformEngine.defaultContainerForPath(preset, target.path)
        } else {
            LayerTransformEngine.canvasBounds(preset)
        }
        commitMutation {
            val next = LayerTransformEngine.fitToBox(preset, target, container, inset = inset)
            preset = next.copy(touchZones = syncAllLinkedZones(next.layers, next.touchZones))
        }
    }

    fun centerTarget(target: TransformTarget = activeTransformTarget) {
        anchorTarget(target, BuilderAnchor9.CENTER, inset = 0f)
    }

    fun distributeTarget(
        target: TransformTarget = activeTransformTarget,
        horizontal: Boolean
    ) {
        commitMutation {
            val next = LayerTransformEngine.distribute(preset, target, horizontal)
            preset = next.copy(touchZones = syncAllLinkedZones(next.layers, next.touchZones))
        }
    }

    fun nudgeSelectedLayer(dx: Float, dy: Float) {
        val baseline = captureTransformBaseline(activeTransformTarget) ?: return
        translateTargetFromBaseline(baseline, dx, dy)
    }

    fun fitSelectedLayerToCanvas() {
        fitTargetToCanvas(activeTransformTarget)
    }

    fun centerSelectedLayer() {
        centerTarget(activeTransformTarget)
    }

    fun alignSelectedLayerHorizontal(mode: String) {
        val alignMode = when (mode.trim().lowercase(Locale.US)) {
            "center" -> LayerAlignMode.CENTER_H
            else -> LayerAlignMode.fromKey(mode) ?: return
        }
        alignTarget(activeTransformTarget, alignMode)
    }

    fun alignSelectedLayerVertical(mode: String) {
        val alignMode = when (mode.trim().lowercase(Locale.US)) {
            "center" -> LayerAlignMode.CENTER_V
            else -> LayerAlignMode.fromKey(mode) ?: return
        }
        alignTarget(activeTransformTarget, alignMode)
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

    fun applyScaledLayerToSelected(
        baseLayer: WidgetLayer,
        factor: Float,
        inGesture: Boolean = false
    ): WidgetLayer? {
        val path = selectedPath ?: return null
        if (LayerTransformEngine.getLayerAtPath(preset, path) == null) return null
        val scaled = LayerTransformEngine.scaleSingleLayerFromBaseline(
            baseLayer = baseLayer,
            factor = factor,
            isChild = path.size >= 2
        )
        commitMutation(inGesture = inGesture) {
            var updated = LayerTransformEngine.replaceLayerAtPath(preset, path) { scaled }
            if (path.size >= 2) {
                updated = LayerTransformEngine.applyAncestorLayouts(updated, path)
            }
            preset = updated.copy(
                touchZones = syncAllLinkedZones(updated.layers, updated.touchZones)
            )
        }
        return LayerTransformEngine.getLayerAtPath(preset, path) ?: scaled
    }

    private fun withBounds(
        layer: WidgetLayer,
        x: Float,
        y: Float,
        width: Float,
        height: Float
    ): WidgetLayer = LayerTransformEngine.withBounds(layer, x, y, width, height)

    private fun unlockLayer(layer: WidgetLayer): WidgetLayer = setLayerLocked(layer, false)

    private fun setLayerLocked(layer: WidgetLayer, locked: Boolean): WidgetLayer = when (layer) {
        is ShapeLayer -> layer.copy(locked = locked)
        is PathLayer -> layer.copy(locked = locked)
        is TextLayer -> layer.copy(locked = locked)
        is ImageLayer -> layer.copy(locked = locked)
        is GroupLayer -> layer.copy(locked = locked)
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

    private fun swapSetIndices(indices: Set<Int>, a: Int, b: Int): Set<Int> {
        if (indices.isEmpty()) return indices
        return indices.map { idx ->
            when (idx) {
                a -> b
                b -> a
                else -> idx
            }
        }.toSet()
    }

    private fun shiftSetIndicesDown(indices: Set<Int>, removedIndex: Int): Set<Int> {
        if (indices.isEmpty()) return indices
        return indices
            .filter { it != removedIndex }
            .map { if (it > removedIndex) it - 1 else it }
            .toSet()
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

    private fun applyHiddenChildRemap(transform: (List<Int>) -> List<Int>?) {
        if (hiddenChildAlphaCache.isEmpty()) return
        val next = remapHiddenChildCache(hiddenChildAlphaCache, transform)
        hiddenChildAlphaCache.clear()
        hiddenChildAlphaCache.putAll(next)
    }

    private fun swapHiddenChildRoots(a: Int, b: Int) {
        applyHiddenChildRemap { p ->
            when (p[0]) {
                a -> listOf(b) + p.drop(1)
                b -> listOf(a) + p.drop(1)
                else -> p
            }
        }
    }

    private fun shiftHiddenChildRootsUp(fromIndex: Int) {
        applyHiddenChildRemap { p ->
            if (p[0] >= fromIndex) listOf(p[0] + 1) + p.drop(1) else p
        }
    }

    private fun shiftHiddenChildRootsDown(removedIndex: Int) {
        applyHiddenChildRemap { p ->
            when {
                p[0] == removedIndex -> null
                p[0] > removedIndex -> listOf(p[0] - 1) + p.drop(1)
                else -> p
            }
        }
    }

    private fun swapHiddenChildSiblings(parentPath: List<Int>, a: Int, b: Int) {
        val depth = parentPath.size
        applyHiddenChildRemap { p ->
            if (p.size > depth && p.subList(0, depth) == parentPath) {
                val nextIdx = when (p[depth]) {
                    a -> b
                    b -> a
                    else -> return@applyHiddenChildRemap p
                }
                p.toMutableList().also { it[depth] = nextIdx }
            } else {
                p
            }
        }
    }

    private fun shiftHiddenChildSiblingsUp(parentPath: List<Int>, fromIndex: Int) {
        val depth = parentPath.size
        applyHiddenChildRemap { p ->
            if (p.size > depth && p.subList(0, depth) == parentPath && p[depth] >= fromIndex) {
                p.toMutableList().also { it[depth] = it[depth] + 1 }
            } else {
                p
            }
        }
    }

    private fun shiftHiddenChildSiblingsAfterReplace(parentPath: List<Int>, childIdx: Int, delta: Int) {
        val depth = parentPath.size
        applyHiddenChildRemap { p ->
            if (p.size > depth && p.subList(0, depth) == parentPath) {
                when {
                    p[depth] == childIdx -> null
                    p[depth] > childIdx -> {
                        val shifted = p[depth] + delta
                        if (shifted >= 0) p.toMutableList().also { it[depth] = shifted } else null
                    }
                    else -> p
                }
            } else {
                p
            }
        }
    }

    private fun roundHalf(value: Float): Float = LayerTransformEngine.roundHalf(value)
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
