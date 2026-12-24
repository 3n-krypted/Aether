package dev.aether.feature.widgets.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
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
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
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
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val layers = state.preset.layers
    val selectedIdx = state.selectedLayerIndex
    val selectedChildIdx = state.selectedChildIndex
    val canvas = state.preset.canvas
    var isMultiSelectMode by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick action strip for the currently selected layer
        AnimatedVisibility(
            visible = selectedIdx != null && selectedIdx in layers.indices && !isMultiSelectMode,
            enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                expandVertically(AetherMotion.expressiveSpatialSpring()),
            exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                shrinkVertically(AetherMotion.expressiveSpatialSpring())
        ) {
            val activeIdx = selectedIdx?.takeIf { it in layers.indices } ?: return@AnimatedVisibility
            val activeRoot = layers[activeIdx]
            val isEditingChild = selectedChildIdx != null && activeRoot is GroupLayer
            val activeChildIdx = if (isEditingChild) selectedChildIdx else null
            val childList = (activeRoot as? GroupLayer)?.children
            val isHidden = if (activeChildIdx != null && childList != null) {
                childList.getOrNull(activeChildIdx)?.let { state.layerAlpha(it) <= 0.005f } ?: false
            } else {
                state.isLayerHidden(activeIdx)
            }
            val canMoveUp = if (activeChildIdx != null && childList != null) {
                activeChildIdx < childList.lastIndex
            } else {
                activeIdx < layers.lastIndex
            }
            val canMoveDown = if (activeChildIdx != null) {
                activeChildIdx > 0
            } else {
                activeIdx > 0
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(1.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isEditingChild) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            text = "Inside ${(activeRoot as GroupLayer).name}",
                            style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .tactileClick(pressedScale = 0.94f) {
                                    haptics.tick()
                                    state.selectLayer(activeIdx)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                text = "Select Group",
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.Accent,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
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
                        enabled = true,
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
                        enabled = true,
                        tint = AetherColors.LabelPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.toggle(isHidden)
                            state.toggleLayerVisibility(activeIdx)
                        }
                    )
                    LayerActionPill(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Delete",
                        enabled = true,
                        tint = AetherColors.Red,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            state.deleteSelectedLayer()
                        }
                    )
                }

                // Separate row: Copy Style / Paste Style / Ungroup
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LayerActionPill(
                        icon = Icons.Rounded.Style,
                        label = "Copy Style",
                        enabled = true,
                        tint = AetherColors.LabelPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (state.copySelectedLayerStyle()) {
                                haptics.confirm()
                                onBanner("Layer style copied", AetherBannerTone.INFO)
                            }
                        }
                    )
                    LayerActionPill(
                        icon = Icons.Rounded.ContentPaste,
                        label = "Paste Style",
                        enabled = state.copiedStyle != null,
                        tint = if (state.copiedStyle != null) AetherColors.Accent else AetherColors.LabelTertiary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (state.pasteStyleToSelectedLayer()) {
                                haptics.confirm()
                                onBanner("Layer style pasted", AetherBannerTone.SUCCESS)
                            }
                        }
                    )
                    if (activeRoot is GroupLayer) {
                        LayerActionPill(
                            icon = Icons.Rounded.Layers,
                            label = "Ungroup",
                            enabled = true,
                            tint = AetherColors.Accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (state.ungroupSelectedLayer()) {
                                    haptics.confirm()
                                    onBanner("Group ungrouped", AetherBannerTone.INFO)
                                }
                            }
                        )
                    }
                }
            }
        }

        // Ordered z-stack list (topmost first) + pinned Canvas (Background) root
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        text = if (layers.size == 1) "1 layer" else "${layers.size} layers",
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isMultiSelectMode && state.multiSelectedIndices.size >= 2) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.Accent)
                                .tactileClick(pressedScale = 0.94f) {
                                    if (state.groupSelectedLayers()) {
                                        haptics.confirm()
                                        isMultiSelectMode = false
                                        onBanner("Layers grouped", AetherBannerTone.SUCCESS)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                text = "Group (${state.multiSelectedIndices.size})",
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.OnAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }

                    if (layers.size >= 2 || isMultiSelectMode) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isMultiSelectMode) AetherColors.SurfaceTertiary else AetherColors.SurfaceSecondary)
                                .border(0.5.dp, if (isMultiSelectMode) AetherColors.Accent else AetherColors.Hairline, CircleShape)
                                .tactileClick(pressedScale = 0.94f) {
                                    haptics.tick()
                                    isMultiSelectMode = !isMultiSelectMode
                                    if (!isMultiSelectMode) {
                                        state.clearMultiSelect()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                text = if (isMultiSelectMode) "Done" else "Select",
                                style = AetherTypography.Caption.copy(
                                    color = if (isMultiSelectMode) AetherColors.Accent else AetherColors.LabelSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                }
            }

            // Multi-select Align & Distribute bar
            AnimatedVisibility(
                visible = isMultiSelectMode && state.multiSelectedIndices.size >= 2,
                enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                    expandVertically(AetherMotion.expressiveSpatialSpring()),
                exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                    shrinkVertically(AetherMotion.expressiveSpatialSpring())
            ) {
                val canDistribute = state.multiSelectedIndices.size >= 3
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AetherColors.SurfaceElevated)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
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
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(AetherColors.SurfaceSecondary)
                                    .tactileClick(pressedScale = 0.92f) {
                                        haptics.tick()
                                        state.alignMultiSelected(mode)
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = label,
                                    style = AetherTypography.Caption.copy(
                                        color = AetherColors.LabelPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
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
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(AetherColors.SurfaceSecondary)
                                    .alpha(if (canDistribute) 1f else 0.35f)
                                    .tactileClick(enabled = canDistribute, pressedScale = 0.94f) {
                                        haptics.tick()
                                        state.distributeMultiSelected(horiz)
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = label,
                                    style = AetherTypography.Caption.copy(
                                        color = AetherColors.LabelPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                        }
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
                        val isSelected = selectedIdx == idx && selectedChildIdx == null
                        val isHidden = state.isLayerHidden(idx)
                        val isTouchLinked = state.isLayerLinkedToTouchZone(idx)
                        val isMultiChecked = idx in state.multiSelectedIndices

                        LayerStackRow(
                            icon = layer.iconVector(),
                            title = state.layerDisplayName(layer, idx),
                            subtitle = layer.typeSubtitle(),
                            dimensions = "${layer.width.roundToInt()}×${layer.height.roundToInt()}",
                            isSelected = isSelected || (isMultiSelectMode && isMultiChecked),
                            isHidden = isHidden,
                            isTouchLinked = isTouchLinked,
                            isLocked = layer.locked,
                            multiSelectMode = isMultiSelectMode,
                            multiSelected = isMultiChecked,
                            onToggleLock = if (isMultiSelectMode) null else {
                                {
                                    haptics.toggle(!layer.locked)
                                    state.toggleLayerLock(idx)
                                }
                            },
                            onClick = {
                                haptics.tick()
                                if (isMultiSelectMode) {
                                    state.toggleMultiSelect(idx)
                                } else {
                                    state.selectLayer(idx)
                                }
                            }
                        )

                        if (layer is GroupLayer && layer.children.isNotEmpty() && !isMultiSelectMode) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp, top = 2.dp, bottom = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                layer.children.forEachIndexed { childIdx, child ->
                                    val isChildSelected = selectedIdx == idx && selectedChildIdx == childIdx
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isChildSelected) AetherColors.Accent
                                                    else AetherColors.Hairline
                                                )
                                        )
                                        LayerStackRow(
                                            icon = child.iconVector(),
                                            title = state.layerDisplayName(child, childIdx),
                                            subtitle = child.typeSubtitle(),
                                            dimensions = "${child.width.roundToInt()}×${child.height.roundToInt()}",
                                            isSelected = isChildSelected,
                                            isHidden = state.layerAlpha(child) <= 0.005f,
                                            isTouchLinked = false,
                                            isLocked = child.locked,
                                            onClick = {
                                                haptics.tick()
                                                state.selectGroupChild(idx, childIdx)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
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

                // Root Canvas (Background) row pinned at the bottom
                LayerStackRow(
                    icon = Icons.Rounded.Layers,
                    title = "Canvas (Background)",
                    subtitle = "Root surface",
                    dimensions = "${canvas.width.roundToInt()}×${canvas.height.roundToInt()}",
                    isSelected = selectedIdx == null,
                    isHidden = false,
                    isTouchLinked = false,
                    onClick = {
                        haptics.tick()
                        state.selectLayer(null)
                    }
                )
            }
        }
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
                color = if (tint == AetherColors.Red) AetherColors.Red else AetherColors.LabelSecondary,
                fontSize = 10.sp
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
    isLocked: Boolean = false,
    multiSelectMode: Boolean = false,
    multiSelected: Boolean = false,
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .tactileClick(pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .alpha(if (isHidden) 0.54f else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (multiSelectMode) {
            AetherIcon(
                imageVector = if (multiSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                tint = if (multiSelected) AetherColors.Accent else AetherColors.LabelTertiary,
                modifier = Modifier.size(18.dp)
            )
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
                    style = AetherTypography.BodyMedium.copy(
                        color = if (isSelected) AetherColors.LabelPrimary else AetherColors.LabelPrimary.copy(alpha = 0.92f),
                        fontSize = 14.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isTouchLinked) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(AetherColors.Green)
                    )
                }
            }
            BasicText(
                text = subtitle,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelTertiary,
                    fontSize = 11.5.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                style = AetherTypography.Mono.copy(
                    color = if (isSelected) AetherColors.Accent else AetherColors.LabelTertiary,
                    fontSize = 11.sp
                ),
                maxLines = 1,
                softWrap = false
            )
            if (onToggleLock != null) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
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
