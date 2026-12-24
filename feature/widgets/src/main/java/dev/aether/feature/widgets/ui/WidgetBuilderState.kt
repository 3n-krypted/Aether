package dev.aether.feature.widgets.ui

import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.aether.feature.widgets.engine.WidgetCanvasRenderer
import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.RefreshAction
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
    val hiddenAlphaCache: Map<Int, Float>,
    val linkedZoneIds: Map<Int, String>
)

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

    var snapEnabled: Boolean by mutableStateOf(true)
    var showTouchZones: Boolean by mutableStateOf(false)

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

    val selectedLayer: WidgetLayer?
        get() = selectedLayerIndex?.let { preset.layers.getOrNull(it) }

    init {
        rebuildLinkedZoneIds(initialPreset)
    }

    private fun currentSnapshot(): BuilderSnapshot = BuilderSnapshot(
        preset = preset,
        selectedLayerIndex = selectedLayerIndex,
        hiddenAlphaCache = hiddenAlphaCache.toMap(),
        linkedZoneIds = linkedZoneIds.toMap()
    )

    private fun applySnapshot(snapshot: BuilderSnapshot) {
        preset = snapshot.preset
        selectedLayerIndex = snapshot.selectedLayerIndex?.takeIf { it in snapshot.preset.layers.indices }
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
    }

    fun layerAlpha(layer: WidgetLayer): Float = when (layer) {
        is ShapeLayer -> layer.alpha
        is PathLayer -> layer.alpha
        is TextLayer -> layer.alpha
        is ImageLayer -> layer.alpha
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
                        text = "{{time:HH:mm}}",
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
        }
    }

    fun moveLayerUp(index: Int = selectedLayerIndex ?: -1) {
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
        val source = preset.layers.getOrNull(index) ?: return
        commitMutation {
            val maxX = (preset.canvas.width - source.width).coerceAtLeast(0f)
            val maxY = (preset.canvas.height - source.height).coerceAtLeast(0f)
            val nx = roundHalf((source.x + 12f).coerceIn(0f, maxX))
            val ny = roundHalf((source.y + 12f).coerceIn(0f, maxY))
            val copy = withBounds(source, nx, ny, source.width, source.height)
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

    fun deleteSelectedLayer() {
        val index = selectedLayerIndex ?: return
        if (index !in preset.layers.indices) return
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
        val current = preset.layers.getOrNull(index) ?: return
        commitMutation(inGesture = inGesture) {
            val next = transform(current)
            val updatedLayers = preset.layers.toMutableList()
            updatedLayers[index] = next

            val boundsChanged = next.x != current.x ||
                next.y != current.y ||
                next.width != current.width ||
                next.height != current.height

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
        inGesture: Boolean = false
    ) {
        val current = preset.layers.getOrNull(index) ?: return
        val isLine = current is ShapeLayer && current.shape.equals("line", ignoreCase = true)
        val minW = 12f
        val minH = if (isLine) 2f else 12f
        val safeW = roundHalf(max(minW, width))
        val safeH = roundHalf(max(minH, height))
        val safeX = roundHalf(x)
        val safeY = roundHalf(y)

        commitMutation(inGesture = inGesture) {
            val next = withBounds(current, safeX, safeY, safeW, safeH)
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
    }

    private fun withAlpha(layer: WidgetLayer, alpha: Float): WidgetLayer {
        val clamped = alpha.coerceIn(0f, 1f)
        return when (layer) {
            is ShapeLayer -> layer.copy(alpha = clamped)
            is PathLayer -> layer.copy(alpha = clamped)
            is TextLayer -> layer.copy(alpha = clamped)
            is ImageLayer -> layer.copy(alpha = clamped)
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
