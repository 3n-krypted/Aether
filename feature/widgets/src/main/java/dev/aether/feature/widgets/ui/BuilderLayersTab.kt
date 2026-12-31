package dev.aether.feature.widgets.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.ConfirmDestructiveDialog
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.engine.SystemSnapshot
import dev.aether.feature.widgets.engine.TokenResolver
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetLayer
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun BuilderLayersTab(
    state: WidgetBuilderState,
    scrollState: ScrollState = rememberScrollState(),
    stageSnapshot: SystemSnapshot? = null,
    tokenResolver: TokenResolver? = null,
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val layers = state.preset.layers
    val selectedPath = state.selectedPath
    val selectedIdx = state.selectedLayerIndex
    val canvas = state.preset.canvas
    val isMultiSelectMode = state.isMultiSelectMode

    // Auto-expand top-level "Content" container groups by 1 level so semantic sub-groups are 1 tap away.
    var expandedGroupPaths by remember(state.preset.id) {
        mutableStateOf(WidgetStudioGroupTools.defaultExpandedGroupPaths(state.preset.layers))
    }
    var pendingUngroupWarning by remember { mutableStateOf<UngroupTransformWarning?>(null) }

    LaunchedEffect(selectedPath) {
        if (selectedPath != null && selectedPath.size >= 2) {
            val ancestors = (1 until selectedPath.size).map { depth ->
                selectedPath.subList(0, depth).toList()
            }
            if (ancestors.any { it !in expandedGroupPaths }) {
                expandedGroupPaths = expandedGroupPaths + ancestors
            }
        }
    }

    val activeLayer = selectedPath?.takeIf { !isMultiSelectMode }
        ?.let { LayerTransformEngine.getLayerAtPath(state.preset, it) }
    val hasSingleSelection = activeLayer != null
    val isEditingChild = hasSingleSelection && (selectedPath?.size ?: 0) >= 2
    val parentPath = if (isEditingChild) selectedPath?.dropLast(1) else null
    val parentGroup = parentPath?.let { LayerTransformEngine.getLayerAtPath(state.preset, it) as? GroupLayer }
    val indexInParent = if (hasSingleSelection) selectedPath?.lastOrNull() ?: -1 else -1
    val siblingCount = parentGroup?.children?.size ?: layers.size
    val isHidden = if (hasSingleSelection && selectedPath != null) state.isPathHidden(selectedPath) else false
    val canMoveUp = hasSingleSelection && indexInParent < siblingCount - 1
    val canMoveDown = hasSingleSelection && indexInParent > 0

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Sticky fixed-height compact action bar: list never shifts vertically when selecting layers.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AetherColors.SurfaceElevated)
                .border(1.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statusLabel = when {
                    isMultiSelectMode -> {
                        val n = state.multiSelectedIndices.size
                        if (n == 0) "Select layers to batch edit" else "$n layers selected"
                    }
                    isEditingChild && parentGroup != null ->
                        "Inside ${parentGroup.name.ifBlank { "Group" }}"
                    hasSingleSelection ->
                        state.layerDisplayName(activeLayer, selectedPath?.lastOrNull() ?: 0)
                    else -> "Widget (All Layers)"
                }
                BasicText(
                    text = statusLabel,
                    style = AetherTypography.Caption.copy(
                        color = if (hasSingleSelection || isMultiSelectMode) AetherColors.LabelSecondary else AetherColors.LabelTertiary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isEditingChild && parentPath != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .tactileClick(pressedScale = 0.94f) {
                                    haptics.tick()
                                    state.selectPath(parentPath)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                text = "Parent",
                                style = AetherTypography.MicroLabel.copy(
                                    color = AetherColors.Accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                    if (hasSingleSelection) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .tactileClick(pressedScale = 0.94f) {
                                    haptics.tick()
                                    state.selectLayer(null)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                text = "Widget",
                                style = AetherTypography.MicroLabel.copy(
                                    color = if (isEditingChild) AetherColors.LabelPrimary else AetherColors.Accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    } else if (!isMultiSelectMode) {
                        BasicText(
                            text = "Tap a layer below",
                            style = AetherTypography.MicroLabel.copy(
                                color = AetherColors.LabelTertiary
                            )
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LayerActionPill(
                    icon = Icons.Rounded.ArrowUpward,
                    label = "Up",
                    enabled = canMoveUp,
                    tint = AetherColors.LabelPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptics.tick()
                        state.moveLayerUp()
                    }
                )
                LayerActionPill(
                    icon = Icons.Rounded.ArrowDownward,
                    label = "Down",
                    enabled = canMoveDown,
                    tint = AetherColors.LabelPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptics.tick()
                        state.moveLayerDown()
                    }
                )
                LayerActionPill(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Duplicate",
                    enabled = hasSingleSelection,
                    tint = AetherColors.LabelPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptics.tick()
                        state.duplicateSelectedLayer()
                    }
                )
                LayerActionPill(
                    icon = if (isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    label = if (isHidden) "Show" else "Hide",
                    enabled = hasSingleSelection,
                    tint = AetherColors.LabelPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        selectedPath?.let { target ->
                            haptics.toggle(isHidden)
                            state.toggleVisibilityAtPath(target)
                        }
                    }
                )
                LayerActionPill(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    enabled = hasSingleSelection,
                    tint = AetherColors.Red,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptics.tick()
                        state.deleteSelectedLayer()
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LayerCompactPill(
                    icon = Icons.Rounded.Style,
                    label = "Copy Style",
                    enabled = hasSingleSelection,
                    tint = AetherColors.LabelPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (state.copySelectedLayerStyle()) {
                            haptics.confirm()
                            onBanner("Layer style copied", AetherBannerTone.INFO)
                        }
                    }
                )
                LayerCompactPill(
                    icon = Icons.Rounded.ContentPaste,
                    label = "Paste Style",
                    enabled = hasSingleSelection && state.copiedStyle != null,
                    tint = if (hasSingleSelection && state.copiedStyle != null) AetherColors.Accent else AetherColors.LabelTertiary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (state.pasteStyleToSelectedLayer()) {
                            haptics.confirm()
                            onBanner("Layer style pasted", AetherBannerTone.SUCCESS)
                        }
                    }
                )
                LayerCompactPill(
                    icon = Icons.Rounded.Layers,
                    label = "Ungroup",
                    enabled = activeLayer is GroupLayer,
                    tint = if (activeLayer is GroupLayer) AetherColors.Accent else AetherColors.LabelTertiary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val res = state.ungroupSelectedLayerWithResult(allowDropLossyTransform = false)
                        when {
                            res.success -> {
                                haptics.confirm()
                                onBanner("Group ungrouped", AetherBannerTone.INFO)
                            }
                            res.warning?.hasLossyTransform == true -> {
                                haptics.tick()
                                pendingUngroupWarning = res.warning
                            }
                        }
                    }
                )
            }
        }

        // Scrollable z-stack list (topmost first) + pinned Canvas (Background) root
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicText(
                        text = "LAYERS",
                        style = AetherTypography.SectionTitle
                    )
                    BasicText(
                        text = if (layers.size == 1) "1" else "${layers.size}",
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isMultiSelectMode) {
                        val contentIndices = state.allContentIndices()
                        val allSelected = contentIndices.isNotEmpty() &&
                            contentIndices.all { it in state.multiSelectedIndices }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .alpha(if (contentIndices.isNotEmpty()) 1f else 0.4f)
                                .tactileClick(enabled = contentIndices.isNotEmpty(), pressedScale = 0.94f) {
                                    haptics.tick()
                                    if (allSelected) {
                                        state.clearMultiSelect()
                                    } else {
                                        state.selectAllContent()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = if (allSelected) "Clear" else "Select All",
                                maxLines = 1,
                                softWrap = false,
                                style = AetherTypography.MicroLabel.copy(
                                    color = AetherColors.LabelPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    if (layers.isNotEmpty() || isMultiSelectMode) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(CircleShape)
                                .background(if (isMultiSelectMode) AetherColors.SurfaceTertiary else AetherColors.SurfaceSecondary)
                                .border(
                                    0.5.dp,
                                    if (isMultiSelectMode) AetherColors.Accent else AetherColors.Hairline,
                                    CircleShape
                                )
                                .tactileClick(pressedScale = 0.94f) {
                                    haptics.tick()
                                    state.updateMultiSelectMode(!isMultiSelectMode)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = if (isMultiSelectMode) "Done" else "Select",
                                maxLines = 1,
                                softWrap = false,
                                style = AetherTypography.MicroLabel.copy(
                                    color = if (isMultiSelectMode) AetherColors.Accent else AetherColors.LabelSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }

            // Multi-select Align, Distribute & Batch Action bar
            AnimatedVisibility(
                visible = isMultiSelectMode && state.multiSelectedIndices.size >= 2,
                enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                    expandVertically(AetherMotion.expressiveSpatialSpring()),
                exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                    shrinkVertically(AetherMotion.expressiveSpatialSpring())
            ) {
                val canDistribute = state.multiSelectedIndices.size >= 3
                val allHidden = state.areAllMultiSelectedHidden()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AetherColors.SurfaceElevated)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf(
                            "L" to "left",
                            "H•" to "center_h",
                            "R" to "right",
                            "T" to "top",
                            "V•" to "center_v",
                            "B" to "bottom"
                        ).forEach { (label, mode) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AetherColors.SurfaceSecondary)
                                    .tactileClick(pressedScale = 0.92f) {
                                        haptics.tick()
                                        state.alignMultiSelected(mode)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = label,
                                    style = AetherTypography.MicroLabel.copy(
                                        color = AetherColors.LabelPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Distribute H" to true, "Distribute V" to false).forEach { (label, horiz) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AetherColors.SurfaceSecondary)
                                    .alpha(if (canDistribute) 1f else 0.35f)
                                    .tactileClick(enabled = canDistribute, pressedScale = 0.94f) {
                                        haptics.tick()
                                        state.distributeMultiSelected(horiz)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = label,
                                    style = AetherTypography.MicroLabel.copy(
                                        color = AetherColors.LabelPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LayerActionPill(
                            icon = Icons.Rounded.Layers,
                            label = "Group (${state.multiSelectedIndices.size})",
                            enabled = true,
                            tint = AetherColors.Accent,
                            modifier = Modifier.weight(1.15f),
                            onClick = {
                                if (state.groupSelectedLayers()) {
                                    haptics.confirm()
                                    onBanner("Layers grouped", AetherBannerTone.SUCCESS)
                                }
                            }
                        )
                        LayerActionPill(
                            icon = Icons.Rounded.ContentCopy,
                            label = "Duplicate",
                            enabled = true,
                            tint = AetherColors.LabelPrimary,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (state.duplicateMultiSelected()) {
                                    haptics.confirm()
                                    onBanner("Layers duplicated", AetherBannerTone.INFO)
                                }
                            }
                        )
                        LayerActionPill(
                            icon = if (allHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            label = if (allHidden) "Show" else "Hide",
                            enabled = true,
                            tint = AetherColors.LabelPrimary,
                            modifier = Modifier.weight(0.9f),
                            onClick = {
                                if (state.toggleHideMultiSelected()) {
                                    haptics.toggle(allHidden)
                                }
                            }
                        )
                        LayerActionPill(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "Delete",
                            enabled = true,
                            tint = AetherColors.Red,
                            modifier = Modifier.weight(0.9f),
                            onClick = {
                                if (state.deleteMultiSelected()) {
                                    haptics.confirm()
                                    onBanner("Deleted selected layers", AetherBannerTone.INFO)
                                }
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (layers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = "No layers yet — use the dock below to add",
                            style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                        )
                    }
                } else {
                    for (idx in layers.lastIndex downTo 0) {
                        val layer = layers[idx]
                        val rootPath = listOf(idx)
                        LayerTreeNode(
                            state = state,
                            layer = layer,
                            path = rootPath,
                            depth = 0,
                            parentHidden = false,
                            stageSnapshot = stageSnapshot,
                            tokenResolver = tokenResolver,
                            isMultiSelectMode = isMultiSelectMode,
                            expandedGroupPaths = expandedGroupPaths,
                            onToggleExpand = { groupPath ->
                                expandedGroupPaths = if (groupPath in expandedGroupPaths) {
                                    expandedGroupPaths.minusElement(groupPath)
                                } else {
                                    expandedGroupPaths.plusElement(groupPath)
                                }
                            },
                            onToggleLock = { targetPath, currentlyLocked ->
                                haptics.toggle(!currentlyLocked)
                                state.toggleLockAtPath(targetPath)
                            },
                            onSelectPath = { targetPath ->
                                haptics.tick()
                                if (isMultiSelectMode && targetPath.size == 1) {
                                    state.toggleMultiSelect(targetPath[0])
                                } else {
                                    state.selectPath(targetPath)
                                }
                            }
                        )
                    }
                }

                // Hairline separator above root Canvas row
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .height(1.dp)
                        .background(AetherColors.Hairline)
                )

                // Root Widget (All Layers) row pinned at the bottom
                LayerStackRow(
                    icon = Icons.Rounded.Layers,
                    title = "Widget (All Layers)",
                    subtitle = "Move, scale & style whole widget",
                    dimensions = "${canvas.width.roundToInt()}×${canvas.height.roundToInt()}",
                    isSelected = selectedIdx == null && !isMultiSelectMode,
                    isHidden = false,
                    isTouchLinked = false,
                    onClick = {
                        haptics.tick()
                        state.updateMultiSelectMode(false)
                        state.selectLayer(null)
                    }
                )
            }
        }
    }

    val warning = pendingUngroupWarning
    if (warning != null) {
        val droppedParts = buildList {
            if (warning.hasRotation) add("rotation")
            if (warning.hasFlipX) add("horizontal flip")
            if (warning.hasFlipY) add("vertical flip")
        }
        val droppedSummary = when (droppedParts.size) {
            0 -> "group transforms"
            1 -> droppedParts[0]
            2 -> "${droppedParts[0]} and ${droppedParts[1]}"
            else -> droppedParts.dropLast(1).joinToString(", ") + ", and " + droppedParts.last()
        }
        ConfirmDestructiveDialog(
            visible = true,
            title = "Drop group transforms?",
            message = "This group has $droppedSummary that can't be transferred directly to ungrouped layers. Ungroup anyway?",
            confirmLabel = "Ungroup Anyway",
            cancelLabel = "Keep Group",
            onCancel = { pendingUngroupWarning = null },
            onConfirm = {
                pendingUngroupWarning = null
                val res = state.ungroupSelectedLayerWithResult(allowDropLossyTransform = true)
                if (res.success) {
                    haptics.confirm()
                    onBanner("Group ungrouped", AetherBannerTone.INFO)
                }
            }
        )
    }
}

@Composable
private fun LayerTreeNode(
    state: WidgetBuilderState,
    layer: WidgetLayer,
    path: List<Int>,
    depth: Int,
    parentHidden: Boolean = false,
    stageSnapshot: SystemSnapshot? = null,
    tokenResolver: TokenResolver? = null,
    isMultiSelectMode: Boolean,
    expandedGroupPaths: Set<List<Int>>,
    onToggleExpand: (List<Int>) -> Unit,
    onToggleLock: (List<Int>, Boolean) -> Unit,
    onSelectPath: (List<Int>) -> Unit
) {
    val isRoot = path.size == 1
    val isSelected = if (isMultiSelectMode && isRoot) {
        path[0] in state.multiSelectedIndices
    } else {
        state.selectedPath == path
    }
    val isMultiChecked = isRoot && path[0] in state.multiSelectedIndices
    val isSelectableInMulti = !isMultiSelectMode || (
        isRoot && !layer.locked && !state.isOuterFrameBorderLayer(layer, state.preset.canvas)
    )
    val isSelfHidden = state.isPathHidden(path)
    val isHidden = isSelfHidden || parentHidden
    val hasCondition = !layer.visibleWhen.isNullOrBlank()
    val condCurrentlyVisible = if (hasCondition && stageSnapshot != null && tokenResolver != null) {
        tokenResolver.resolveVisibility(
            layer.visibleWhen,
            stageSnapshot,
            state.preset.globals,
            state.preset.canvas.width,
            state.preset.canvas.height
        )
    } else {
        true
    }
    val isTouchLinked = state.isPathLinkedToTouchZone(path)
    val isGroupWithChildren = layer is GroupLayer && layer.children.isNotEmpty()
    val uniformGroupColorHex = remember(layer) {
        if (layer is GroupLayer) WidgetStudioGroupTools.uniformGroupFillHex(layer) else null
    }
    val isExpanded = isGroupWithChildren && !isMultiSelectMode && path in expandedGroupPaths
    val indentDp = (depth.coerceAtMost(3) * 14).dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (depth > 0) 6.dp else 0.dp)
    ) {
        if (depth > 0) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) AetherColors.Accent else AetherColors.Hairline)
            )
        }
        LayerStackRow(
            icon = layer.iconVector(),
            title = state.layerDisplayName(layer, path.last()),
            subtitle = layer.typeSubtitle(),
            dimensions = "${layer.width.roundToInt()}×${layer.height.roundToInt()}",
            isSelected = isSelected,
            isHidden = isHidden,
            isTouchLinked = isTouchLinked,
            hasCondition = hasCondition,
            isConditionVisible = condCurrentlyVisible,
            isLocked = layer.locked,
            uniformGroupColorHex = uniformGroupColorHex,
            multiSelectMode = isMultiSelectMode && isRoot,
            multiSelected = isMultiChecked,
            multiEnabled = isSelectableInMulti,
            showExpandToggle = isGroupWithChildren && !isMultiSelectMode,
            isExpanded = isExpanded,
            onToggleExpand = if (isGroupWithChildren && !isMultiSelectMode) {
                { onToggleExpand(path) }
            } else {
                null
            },
            onToggleLock = if (isMultiSelectMode) null else {
                { onToggleLock(path, layer.locked) }
            },
            onClick = {
                if (!isMultiSelectMode || isSelectableInMulti) {
                    onSelectPath(path)
                }
            },
            modifier = Modifier.weight(1f)
        )
    }

    if (layer is GroupLayer && isExpanded) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 3.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            // Render group children topmost-first to match root layers and Up/Down arrows.
            for (childIdx in layer.children.lastIndex downTo 0) {
                val child = layer.children[childIdx]
                LayerTreeNode(
                    state = state,
                    layer = child,
                    path = path + childIdx,
                    depth = depth + 1,
                    parentHidden = isHidden,
                    stageSnapshot = stageSnapshot,
                    tokenResolver = tokenResolver,
                    isMultiSelectMode = false,
                    expandedGroupPaths = expandedGroupPaths,
                    onToggleExpand = onToggleExpand,
                    onToggleLock = onToggleLock,
                    onSelectPath = onSelectPath
                )
            }
        }
    }
}

@Composable
private fun LayerCompactPill(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.34f
    Row(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) AetherColors.SurfaceSecondary else Color.Transparent)
            .tactileClick(enabled = enabled, pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 6.dp)
            .alpha(contentAlpha),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AetherIcon(
            imageVector = icon,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        BasicText(
            text = label,
            style = AetherTypography.TabLabel.copy(
                color = if (tint == AetherColors.Red) AetherColors.Red else AetherColors.LabelSecondary
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LayerActionPill(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.32f
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) AetherColors.SurfaceSecondary else Color.Transparent)
            .tactileClick(enabled = enabled, pressedScale = 0.93f, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .alpha(contentAlpha),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        AetherIcon(
            imageVector = icon,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
        BasicText(
            text = label,
            style = AetherTypography.TabLabel.copy(
                color = if (tint == AetherColors.Red) AetherColors.Red else AetherColors.LabelSecondary
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LayerStackRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    dimensions: String,
    isSelected: Boolean,
    isHidden: Boolean,
    isTouchLinked: Boolean,
    hasCondition: Boolean = false,
    isConditionVisible: Boolean = true,
    isLocked: Boolean = false,
    uniformGroupColorHex: String? = null,
    multiSelectMode: Boolean = false,
    multiSelected: Boolean = false,
    multiEnabled: Boolean = true,
    showExpandToggle: Boolean = false,
    isExpanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    onToggleLock: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) AetherColors.SelectionTint else AetherColors.SurfaceSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "layerRowBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) AetherColors.Accent else Color.Transparent,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "layerRowBorder"
    )
    val rowAlpha = when {
        !multiEnabled -> 0.42f
        isHidden -> 0.46f
        hasCondition && !isConditionVisible -> 0.62f
        else -> 1f
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .tactileClick(enabled = multiEnabled, pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp)
            .alpha(rowAlpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (multiSelectMode) {
            AetherIcon(
                imageVector = if (multiSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                tint = if (multiSelected) AetherColors.Accent else AetherColors.LabelTertiary,
                modifier = Modifier.size(18.dp)
            )
        } else if (showExpandToggle && onToggleExpand != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .tactileClick(pressedScale = 0.88f, onClick = onToggleExpand),
                contentAlignment = Alignment.Center
            ) {
                AetherIcon(
                    imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    tint = AetherColors.LabelSecondary,
                    contentDescription = if (isExpanded) "Collapse group" else "Expand group",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (isSelected) AetherColors.Accent.copy(alpha = 0.16f) else AetherColors.SurfaceTertiary),
            contentAlignment = Alignment.Center
        ) {
            AetherIcon(
                imageVector = icon,
                tint = if (isSelected) AetherColors.Accent else AetherColors.LabelSecondary,
                modifier = Modifier.size(16.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BasicText(
                    text = title,
                    style = AetherTypography.TitleCompact.copy(
                        color = if (isSelected) AetherColors.LabelPrimary else AetherColors.LabelPrimary.copy(alpha = 0.92f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (uniformGroupColorHex != null) {
                    val dotColor = remember(uniformGroupColorHex) {
                        parseComposeColorOrNull(uniformGroupColorHex)
                    }
                    if (dotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(0.5.dp, AetherColors.Outline, CircleShape)
                        )
                    }
                }
                if (isTouchLinked) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(AetherColors.Green)
                    )
                }
                if (hasCondition) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (isConditionVisible) AetherColors.Accent.copy(alpha = 0.16f)
                                else AetherColors.LabelTertiary.copy(alpha = 0.18f)
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        BasicText(
                            text = if (isConditionVisible) "Cond" else "Cond·Off",
                            style = AetherTypography.MicroLabel.copy(
                                color = if (isConditionVisible) AetherColors.Accent else AetherColors.LabelSecondary,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            BasicText(
                text = subtitle,
                style = AetherTypography.LabelEmphasis.copy(
                    color = AetherColors.LabelTertiary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isHidden) {
                AetherIcon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    tint = AetherColors.LabelTertiary,
                    modifier = Modifier.size(15.dp)
                )
            }
            BasicText(
                text = dimensions,
                style = AetherTypography.MonoSmall.copy(
                    color = if (isSelected) AetherColors.Accent else AetherColors.LabelTertiary
                ),
                maxLines = 1,
                softWrap = false
            )
            if (onToggleLock != null) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isLocked) AetherColors.Accent.copy(alpha = 0.16f)
                            else Color.Transparent
                        )
                        .tactileClick(pressedScale = 0.90f, onClick = onToggleLock),
                    contentAlignment = Alignment.Center
                ) {
                    AetherIcon(
                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        tint = if (isLocked) AetherColors.Accent else AetherColors.LabelTertiary.copy(alpha = 0.55f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private fun WidgetLayer.iconVector(): ImageVector = when (this) {
    is TextLayer -> Icons.Rounded.TextFields
    is ShapeLayer -> when (shape.lowercase(Locale.US)) {
        "arc" -> Icons.Rounded.DonutLarge
        "bar" -> Icons.Rounded.LinearScale
        else -> Icons.Rounded.CropSquare
    }
    is ImageLayer -> Icons.Rounded.Image
    is PathLayer -> Icons.Rounded.AutoAwesome
    is GroupLayer -> Icons.Rounded.Workspaces
}

private fun WidgetLayer.typeSubtitle(): String = when (this) {
    is TextLayer -> "Text"
    is ShapeLayer -> when (shape.lowercase(Locale.US)) {
        "arc" -> if (!progressToken.isNullOrBlank()) "Arc progress" else "Arc shape"
        "bar" -> if (!progressToken.isNullOrBlank()) "Progress bar" else "Bar shape"
        "circle" -> "Circle shape"
        "pill" -> "Pill shape"
        "line" -> "Line divider"
        "triangle" -> "Triangle shape"
        "right_triangle" -> "Right triangle"
        "hexagon" -> "Hexagon shape"
        "slice" -> "Pie slice"
        else -> "Rectangle shape"
    }
    is ImageLayer -> "Image"
    is PathLayer -> "SVG icon"
    is GroupLayer -> "Group · ${children.size} items"
}
