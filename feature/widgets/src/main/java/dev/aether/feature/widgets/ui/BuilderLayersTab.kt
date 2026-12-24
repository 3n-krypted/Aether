package dev.aether.feature.widgets.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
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
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val layers = state.preset.layers
    val selectedIdx = state.selectedLayerIndex
    val canvas = state.preset.canvas

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // + Add Layer chip strip
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText(
                text = "ADD LAYER",
                style = AetherTypography.SectionTitle,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BuilderLayerKind.entries.forEach { kind ->
                    AddLayerChip(
                        kind = kind,
                        onClick = {
                            haptics.tick()
                            state.addLayer(kind)
                        }
                    )
                }
            }
        }

        // Quick action strip for the currently selected layer
        AnimatedVisibility(
            visible = selectedIdx != null && selectedIdx in layers.indices,
            enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                expandVertically(AetherMotion.expressiveSpatialSpring()),
            exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                shrinkVertically(AetherMotion.expressiveSpatialSpring())
        ) {
            val activeIdx = selectedIdx?.takeIf { it in layers.indices } ?: return@AnimatedVisibility
            val isHidden = state.isLayerHidden(activeIdx)
            val canMoveUp = activeIdx < layers.lastIndex
            val canMoveDown = activeIdx > 0

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(1.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
                    .padding(6.dp),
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
                BasicText(
                    text = "LAYERS",
                    style = AetherTypography.SectionTitle
                )
                BasicText(
                    text = if (layers.size == 1) "1 layer" else "${layers.size} layers",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                )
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
                            text = "No layers yet — tap + Add above",
                            style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                        )
                    }
                } else {
                    for (idx in layers.lastIndex downTo 0) {
                        val layer = layers[idx]
                        val isSelected = selectedIdx == idx
                        val isHidden = state.isLayerHidden(idx)
                        val isTouchLinked = state.isLayerLinkedToTouchZone(idx)

                        LayerStackRow(
                            icon = layer.iconVector(),
                            title = state.layerDisplayName(layer, idx),
                            subtitle = layer.typeSubtitle(),
                            dimensions = "${layer.width.roundToInt()}×${layer.height.roundToInt()}",
                            isSelected = isSelected,
                            isHidden = isHidden,
                            isTouchLinked = isTouchLinked,
                            onClick = {
                                haptics.tick()
                                state.selectLayer(idx)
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
private fun AddLayerChip(
    kind: BuilderLayerKind,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(AetherColors.SurfaceSecondary)
            .border(1.dp, AetherColors.Hairline, RoundedCornerShape(100.dp))
            .tactileClick(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AetherIcon(
            imageVector = Icons.Rounded.Add,
            tint = AetherColors.Accent,
            modifier = Modifier.size(14.dp)
        )
        AetherIcon(
            imageVector = kind.iconVector(),
            tint = AetherColors.LabelSecondary,
            modifier = Modifier.size(14.dp)
        )
        BasicText(
            text = kind.label,
            style = AetherTypography.Caption.copy(color = AetherColors.LabelPrimary),
            maxLines = 1,
            softWrap = false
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
        modifier = Modifier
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
        }
    }
}

private fun BuilderLayerKind.iconVector(): ImageVector = when (this) {
    BuilderLayerKind.TEXT -> Icons.Rounded.TextFields
    BuilderLayerKind.SHAPE -> Icons.Rounded.CropSquare
    BuilderLayerKind.PROGRESS -> Icons.Rounded.LinearScale
    BuilderLayerKind.IMAGE -> Icons.Rounded.Image
    BuilderLayerKind.SVG_ICON -> Icons.Rounded.AutoAwesome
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
}

private fun WidgetLayer.typeSubtitle(): String = when (this) {
    is TextLayer -> "Text"
    is ShapeLayer -> when (shape.lowercase(Locale.US)) {
        "arc" -> if (!progressToken.isNullOrBlank()) "Arc progress" else "Arc shape"
        "bar" -> if (!progressToken.isNullOrBlank()) "Progress bar" else "Bar shape"
        "circle" -> "Circle shape"
        "pill" -> "Pill shape"
        "line" -> "Line divider"
        else -> "Rectangle shape"
    }
    is ImageLayer -> "Image"
    is PathLayer -> "SVG icon"
}
