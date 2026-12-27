package dev.aether.feature.widgets.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherButton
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
import dev.aether.feature.widgets.schema.WidgetPreset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val DYNAMIC_ANGLE_PRESETS = listOf(
    "0°" to null,
    "{{hour_angle}}" to "{{hour_angle}}",
    "{{minute_angle}}" to "{{minute_angle}}",
    "{{second_angle}}" to "{{second_angle}}",
    "{{battery_angle}}" to "{{battery_angle}}"
)

private enum class BoundAxis(val label: String, val allowNegative: Boolean) {
    X("X", true),
    Y("Y", true),
    W("W", false),
    H("H", false)
}

@Composable
internal fun BuilderPositionTab(
    state: WidgetBuilderState,
    isParentScrolling: Boolean,
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val activeTarget = state.activeTransformTarget
    val isMulti = activeTarget is TransformTarget.Multi

    if (isMulti) {
        val multiTarget = activeTarget as TransformTarget.Multi
        val multiBounds = state.targetBounds(multiTarget)
        val count = multiTarget.paths.size
        val canDistribute = count >= 3
        val allHidden = state.areAllMultiSelectedHidden()

        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Selection summary header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AetherColors.SelectionTint)
                    .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "$count layers selected",
                    style = AetherTypography.BodyMedium.copy(
                        color = AetherColors.LabelPrimary,
                        fontSize = 13.5.sp
                    )
                )
                if (multiBounds != null) {
                    BasicText(
                        text = "${multiBounds.width.roundToInt()}×${multiBounds.height.roundToInt()}",
                        style = AetherTypography.Mono.copy(color = AetherColors.Accent)
                    )
                }
            }

            // Align & Distribute
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(
                    text = "ALIGN & DISTRIBUTE",
                    style = AetherTypography.SectionTitle,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AetherColors.SurfaceElevated)
                        .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(10.dp))
                                    .tactileClick(pressedScale = 0.92f) {
                                        haptics.tick()
                                        state.alignMultiSelected(mode)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = label,
                                    style = AetherTypography.Caption.copy(
                                        color = AetherColors.LabelPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Distribute H" to true, "Distribute V" to false).forEach { (label, horiz) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AetherColors.SurfaceSecondary)
                                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(10.dp))
                                    .alpha(if (canDistribute) 1f else 0.35f)
                                    .tactileClick(enabled = canDistribute, pressedScale = 0.94f) {
                                        haptics.tick()
                                        state.distributeMultiSelected(horiz)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = label,
                                    style = AetherTypography.Caption.copy(
                                        color = AetherColors.LabelPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            TargetScaleCard(
                title = "SCALE",
                targetKey = "multi_${multiTarget.paths.joinToString(",") { it.joinToString(".") }}",
                state = state,
                target = multiTarget,
                isParentScrolling = isParentScrolling,
                showAspectLock = true
            )

            TargetBoundsCard(
                targetKey = "multi_bounds_${multiTarget.paths.joinToString(",") { it.joinToString(".") }}",
                state = state,
                target = multiTarget
            )

            TargetRotationCard(
                targetKey = "multi_rot_${multiTarget.paths.joinToString(",") { it.joinToString(".") }}",
                state = state,
                target = multiTarget,
                isParentScrolling = isParentScrolling,
                showMirror = true
            )

            // Batch actions
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(
                    text = "ACTIONS",
                    style = AetherTypography.SectionTitle,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AetherColors.SurfaceElevated)
                        .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PosBatchActionButton(
                        icon = Icons.Rounded.Layers,
                        label = "Group",
                        tint = AetherColors.Accent,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (state.groupSelectedLayers()) {
                                haptics.confirm()
                                onBanner("Layers grouped", AetherBannerTone.SUCCESS)
                            }
                        }
                    )
                    PosBatchActionButton(
                        icon = Icons.Rounded.ContentCopy,
                        label = "Duplicate",
                        tint = AetherColors.LabelPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (state.duplicateMultiSelected()) {
                                haptics.confirm()
                                onBanner("Layers duplicated", AetherBannerTone.INFO)
                            }
                        }
                    )
                    PosBatchActionButton(
                        icon = if (allHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        label = if (allHidden) "Show" else "Hide",
                        tint = AetherColors.LabelPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (state.toggleHideMultiSelected()) {
                                haptics.toggle(allHidden)
                            }
                        }
                    )
                    PosBatchActionButton(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Delete",
                        tint = AetherColors.Red,
                        modifier = Modifier.weight(1f),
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
        return
    }

    val singleTarget = activeTarget as? TransformTarget.Single
    val selectedPath = singleTarget?.path
    val layer = selectedPath?.let { LayerTransformEngine.getLayerAtPath(state.preset, it) }

    // Canvas / All-Content Mode
    if (singleTarget == null || selectedPath == null || layer == null) {
        val allBounds = state.targetBounds(TransformTarget.AllContent)
        val contentCount = state.allContentIndices().size
        if (allBounds == null || contentCount == 0) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.OpenWith,
                        tint = AetherColors.LabelTertiary,
                        modifier = Modifier.size(22.dp)
                    )
                    BasicText(
                        text = "Add a layer to position, anchor, or scale widget content",
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.LabelSecondary,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
            return
        }

        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "CONTENT (ALL LAYERS)",
                    style = AetherTypography.SectionTitle
                )
                BasicText(
                    text = if (contentCount == 1) "1 layer" else "$contentCount layers",
                    style = AetherTypography.Mono.copy(color = AetherColors.Accent)
                )
            }

            BasicText(
                text = "Tip: Drag anywhere on the widget to move all · Tap a layer to edit it",
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelTertiary,
                    fontSize = 11.5.sp
                ),
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            // Unified Move layout: Align + Scale + Bounds (X/Y/W/H) + Rotation & Mirror
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(
                    text = "ALIGN",
                    style = AetherTypography.SectionTitle,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                LayerAlignBar(state = state, target = TransformTarget.AllContent)
            }

            TargetScaleCard(
                title = "SCALE",
                targetKey = "all_content",
                state = state,
                target = TransformTarget.AllContent,
                isParentScrolling = isParentScrolling,
                showAspectLock = true
            )

            TargetBoundsCard(
                targetKey = "all_content_bounds",
                state = state,
                target = TransformTarget.AllContent
            )

            TargetRotationCard(
                targetKey = "all_content_rot",
                state = state,
                target = TransformTarget.AllContent,
                isParentScrolling = isParentScrolling,
                showMirror = true
            )
        }
        return
    }

    // Single Layer Mode (root or arbitrarily nested child, matching activeTransformTarget)
    val pathKey = selectedPath.joinToString(".")
    val aspectLocked = state.isCornerAspectLocked(singleTarget)
    var lockedRatio by remember(pathKey) {
        mutableFloatStateOf((layer.width / layer.height.coerceAtLeast(1f)).coerceAtLeast(0.01f))
    }
    var lastStepperPreset by remember(pathKey) { mutableStateOf<WidgetPreset?>(null) }
    if (lastStepperPreset !== null && state.preset !== lastStepperPreset) {
        lockedRatio = (layer.width / layer.height.coerceAtLeast(1f)).coerceAtLeast(0.01f)
        lastStepperPreset = null
    }

    var editingAxis by remember(pathKey) { mutableStateOf<BoundAxis?>(null) }
    var numericDraft by remember { mutableStateOf("") }

    val isChild = selectedPath.size >= 2
    val minW = LayerTransformEngine.minDimensionFor(layer, isWidth = true, isChild = isChild)
    val minH = LayerTransformEngine.minDimensionFor(layer, isWidth = false, isChild = isChild)

    val rawRotation = layer.rotationString()
    val rotFloat = rawRotation?.trim()?.toFloatOrNull() ?: 0f
    val (pivotX, pivotY) = layer.pivotCoords()

    val applyNumericBound: (BoundAxis, Float) -> Unit = { axis, rawVal ->
        when (axis) {
            BoundAxis.X -> state.updateLayerBoundsAtPath(selectedPath, rawVal, layer.y, layer.width, layer.height)
            BoundAxis.Y -> state.updateLayerBoundsAtPath(selectedPath, layer.x, rawVal, layer.width, layer.height)
            BoundAxis.W -> {
                val nextW = max(minW, rawVal)
                val nextH = if (aspectLocked) max(minH, nextW / lockedRatio) else layer.height
                state.updateLayerBoundsAtPath(selectedPath, layer.x, layer.y, nextW, nextH)
                lastStepperPreset = state.preset
            }
            BoundAxis.H -> {
                val nextH = max(minH, rawVal)
                val nextW = if (aspectLocked) max(minW, nextH * lockedRatio) else layer.width
                state.updateLayerBoundsAtPath(selectedPath, layer.x, layer.y, nextW, nextH)
                lastStepperPreset = state.preset
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Group bounds helper + Auto-Stack badge
        if (layer is GroupLayer) {
            val modeLower = layer.layoutMode.lowercase(Locale.US)
            val isAutoStack = modeLower == "row" || modeLower == "column"
            val modeLabel = when (modeLower) {
                "row" -> "Auto-Stack · Row ${layer.spacing.roundToInt()}dp"
                "column" -> "Auto-Stack · Column ${layer.spacing.roundToInt()}dp"
                else -> "Free Group"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = layer.name.ifBlank { "Group" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.BodyMedium.copy(
                            color = AetherColors.LabelPrimary,
                            fontSize = 14.sp
                        ),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isAutoStack) AetherColors.Accent.copy(alpha = 0.16f)
                                else AetherColors.SurfaceSecondary
                            )
                            .border(
                                0.5.dp,
                                if (isAutoStack) AetherColors.Accent.copy(alpha = 0.45f) else AetherColors.Hairline,
                                CircleShape
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        BasicText(
                            text = modeLabel,
                            maxLines = 1,
                            style = AetherTypography.Caption.copy(
                                color = if (isAutoStack) AetherColors.Accent else AetherColors.LabelSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp))
                        .tactileClick(pressedScale = 0.96f) {
                            val changed = state.fitGroupBoundsAtPath(selectedPath)
                            if (changed) {
                                haptics.confirm()
                                onBanner("Group bounds fitted to children", AetherBannerTone.SUCCESS)
                            } else {
                                haptics.tick()
                                val reason = when {
                                    layer.flipX || layer.flipY -> "Skipped · clear flip before fitting bounds"
                                    rawRotation?.trim()?.takeIf { it.isNotEmpty() }?.toFloatOrNull() == null &&
                                        !rawRotation.isNullOrBlank() -> "Skipped · dynamic rotation active"
                                    else -> "Bounds already fit children"
                                }
                                onBanner(reason, AetherBannerTone.INFO)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.CropFree,
                        tint = AetherColors.Accent,
                        modifier = Modifier.size(16.dp)
                    )
                    BasicText(
                        text = "Fit Bounds to Children",
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.LabelPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    )
                }
            }
        }

        // Align-to-Canvas & Fit/Center
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText(
                text = "ALIGN",
                style = AetherTypography.SectionTitle,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            LayerAlignBar(state = state, target = singleTarget)
        }

        // Baseline-driven Proportional Scale % (no rounding drift)
        TargetScaleCard(
            title = "SCALE",
            targetKey = "single_$pathKey",
            state = state,
            target = singleTarget,
            isParentScrolling = isParentScrolling,
            showAspectLock = false
        )

        // Fine X / Y / W / H Steppers + Tap-to-Type + shared Aspect Lock
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "BOUNDS",
                    style = AetherTypography.SectionTitle
                )
                AspectLockPill(
                    locked = aspectLocked,
                    onClick = {
                        val nextLocked = !aspectLocked
                        if (nextLocked) {
                            lockedRatio = (layer.width / layer.height.coerceAtLeast(1f)).coerceAtLeast(0.01f)
                            lastStepperPreset = state.preset
                        }
                        state.setCornerAspectLocked(nextLocked, singleTarget)
                        haptics.toggle(nextLocked)
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BoundStepperRow(
                    axis = "X",
                    value = layer.x,
                    onTapValue = {
                        haptics.tick()
                        numericDraft = layer.x.roundToInt().toString()
                        editingAxis = BoundAxis.X
                    },
                    onStep = { delta ->
                        haptics.tick()
                        state.updateLayerBoundsAtPath(selectedPath, layer.x + delta, layer.y, layer.width, layer.height)
                    }
                )
                BoundStepperRow(
                    axis = "Y",
                    value = layer.y,
                    onTapValue = {
                        haptics.tick()
                        numericDraft = layer.y.roundToInt().toString()
                        editingAxis = BoundAxis.Y
                    },
                    onStep = { delta ->
                        haptics.tick()
                        state.updateLayerBoundsAtPath(selectedPath, layer.x, layer.y + delta, layer.width, layer.height)
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(AetherColors.Hairline)
                )
                BoundStepperRow(
                    axis = "W",
                    value = layer.width,
                    onTapValue = {
                        haptics.tick()
                        numericDraft = layer.width.roundToInt().toString()
                        editingAxis = BoundAxis.W
                    },
                    onStep = { delta ->
                        haptics.tick()
                        val nextW = max(minW, layer.width + delta)
                        val nextH = if (aspectLocked) max(minH, nextW / lockedRatio) else layer.height
                        state.updateLayerBoundsAtPath(selectedPath, layer.x, layer.y, nextW, nextH)
                        lastStepperPreset = state.preset
                    }
                )
                BoundStepperRow(
                    axis = "H",
                    value = layer.height,
                    onTapValue = {
                        haptics.tick()
                        numericDraft = layer.height.roundToInt().toString()
                        editingAxis = BoundAxis.H
                    },
                    onStep = { delta ->
                        haptics.tick()
                        val nextH = max(minH, layer.height + delta)
                        val nextW = if (aspectLocked) max(minW, nextH * lockedRatio) else layer.width
                        state.updateLayerBoundsAtPath(selectedPath, layer.x, layer.y, nextW, nextH)
                        lastStepperPreset = state.preset
                    }
                )
            }
        }

        // Rotation & Pivot Section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "ROTATION",
                    style = AetherTypography.SectionTitle
                )
                BasicText(
                    text = when {
                        rawRotation.isNullOrBlank() -> "0°"
                        rawRotation.trim().toFloatOrNull() != null -> "${rotFloat.roundToInt()}°"
                        else -> rawRotation.trim()
                    },
                    style = AetherTypography.Mono.copy(color = AetherColors.Accent)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressiveSlider(
                    value = rotFloat.coerceIn(-180f, 180f),
                    valueRange = -180f..180f,
                    centerZero = true,
                    isParentScrolling = isParentScrolling,
                    onValueChange = { next ->
                        state.beginGestureTransaction()
                        val snapped = if (abs(next) < 1.5f) 0f else next.roundToInt().toFloat()
                        state.updateLayerRotationAtPath(
                            selectedPath,
                            if (snapped == 0f) null else snapped.roundToInt().toString(),
                            inGesture = true
                        )
                    },
                    onValueChangeFinished = { state.commitGestureTransaction() }
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(AetherColors.Hairline)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = "Mirror",
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    PivotPresetPill(
                        label = "Flip X",
                        active = layer.flipX,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.toggle(!layer.flipX)
                            state.toggleLayerFlipAtPath(selectedPath, horizontal = true)
                        }
                    )
                    PivotPresetPill(
                        label = "Flip Y",
                        active = layer.flipY,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.toggle(!layer.flipY)
                            state.toggleLayerFlipAtPath(selectedPath, horizontal = false)
                        }
                    )
                }
            }
        }

        var moveAdvancedExpanded by remember(pathKey) { mutableStateOf(false) }
        AdvancedDisclosureSection(
            expanded = moveAdvancedExpanded,
            summary = if (rawRotation?.trim()?.takeIf { it.isNotEmpty() }?.toFloatOrNull() == null && !rawRotation.isNullOrBlank()) {
                rawRotation.trim()
            } else {
                "Pivot & dynamic angle"
            },
            onToggle = { moveAdvancedExpanded = !moveAdvancedExpanded }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(
                    text = "Dynamic Angle Token",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DYNAMIC_ANGLE_PRESETS.forEach { (label, token) ->
                        val active = if (token == null) {
                            rawRotation.isNullOrBlank() ||
                                (rawRotation.trim().toFloatOrNull()?.let { abs(it) < 0.01f } == true)
                        } else {
                            rawRotation?.trim()?.equals(token, ignoreCase = true) == true
                        }
                        RotationChip(
                            label = label,
                            active = active,
                            onClick = {
                                haptics.tick()
                                state.updateLayerRotationAtPath(selectedPath, token)
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(AetherColors.Hairline)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "Pivot",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                    modifier = Modifier.padding(end = 4.dp)
                )
                PivotPresetPill(
                    label = "Center",
                    active = abs(pivotX - 0.5f) < 0.01f && abs(pivotY - 0.5f) < 0.01f,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptics.tick()
                        state.updateLayerPivotAtPath(selectedPath, 0.5f, 0.5f)
                    }
                )
                PivotPresetPill(
                    label = "Bottom",
                    active = abs(pivotX - 0.5f) < 0.01f && abs(pivotY - 1.0f) < 0.01f,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptics.tick()
                        state.updateLayerPivotAtPath(selectedPath, 0.5f, 1.0f)
                    }
                )
            }
        }
    }

    val activeAxis = editingAxis
    if (activeAxis != null) {
        BoundNumericSheet(
            axis = activeAxis,
            draft = numericDraft,
            onDraftChange = { numericDraft = it },
            onApply = {
                val parsed = numericDraft.trim().toFloatOrNull()
                if (parsed != null && parsed.isFinite()) {
                    haptics.confirm()
                    applyNumericBound(activeAxis, parsed)
                }
                editingAxis = null
            },
            onDismiss = { editingAxis = null }
        )
    }
}

@Composable
private fun TargetScaleCard(
    title: String,
    targetKey: String,
    state: WidgetBuilderState,
    target: TransformTarget,
    isParentScrolling: Boolean,
    showAspectLock: Boolean
) {
    val haptics = rememberAetherHaptics()
    var scaleBaseline by remember(targetKey) { mutableStateOf<TransformBaseline?>(null) }
    var lastScaledPreset by remember(targetKey) { mutableStateOf<WidgetPreset?>(null) }
    var scaleFactor by remember(targetKey) { mutableFloatStateOf(1f) }

    if (lastScaledPreset !== null && state.preset !== lastScaledPreset) {
        scaleBaseline = null
        lastScaledPreset = null
        scaleFactor = 1f
    }

    val aspectLocked = state.isCornerAspectLocked(target)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = title,
                style = AetherTypography.SectionTitle
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showAspectLock) {
                    AspectLockPill(
                        locked = aspectLocked,
                        onClick = {
                            val nextLocked = !aspectLocked
                            state.setCornerAspectLocked(nextLocked, target)
                            haptics.toggle(nextLocked)
                        }
                    )
                }
                BasicText(
                    text = "${(scaleFactor * 100f).roundToInt()}%",
                    style = AetherTypography.Mono.copy(
                        color = if (abs(scaleFactor - 1f) < 0.005f) AetherColors.LabelSecondary else AetherColors.Accent
                    )
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveSlider(
                value = scaleFactor.coerceIn(0.25f, 3.0f),
                valueRange = 0.25f..3.0f,
                hapticDetents = 11,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val snapped = if (abs(next - 1f) < 0.03f) 1f else (next * 100f).roundToInt() / 100f
                    val base = scaleBaseline ?: state.captureTransformBaseline(target)?.also {
                        scaleBaseline = it
                    } ?: return@ExpressiveSlider
                    scaleFactor = snapped
                    state.beginGestureTransaction()
                    state.scaleTargetFromBaseline(base, snapped, inGesture = true)
                    lastScaledPreset = state.preset
                },
                onValueChangeFinished = { state.commitGestureTransaction() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0.5f to "50%", 1.0f to "100%", 1.5f to "150%").forEach { (pct, label) ->
                    val active = abs(scaleFactor - pct) < 0.015f
                    PivotPresetPill(
                        label = label,
                        active = active,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val base = scaleBaseline ?: state.captureTransformBaseline(target)?.also {
                                scaleBaseline = it
                            } ?: return@PivotPresetPill
                            haptics.tick()
                            scaleFactor = pct
                            state.scaleTargetFromBaseline(base, pct, inGesture = false)
                            lastScaledPreset = state.preset
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TargetBoundsCard(
    targetKey: String,
    state: WidgetBuilderState,
    target: TransformTarget
) {
    val haptics = rememberAetherHaptics()
    val bounds = state.targetBounds(target) ?: return
    val aspectLocked = state.isCornerAspectLocked(target)
    var editingAxis by remember(targetKey) { mutableStateOf<BoundAxis?>(null) }
    var numericDraft by remember { mutableStateOf("") }

    val applyBoundsChange: (BoundAxis, Float, Boolean) -> Unit = apply@{ axis, rawVal, isDelta ->
        val baseline = state.captureTransformBaseline(target) ?: return@apply
        val b = baseline.bounds
        when (axis) {
            BoundAxis.X -> {
                val dx = if (isDelta) rawVal else rawVal - b.x
                state.translateTargetFromBaseline(baseline, dx, 0f)
            }
            BoundAxis.Y -> {
                val dy = if (isDelta) rawVal else rawVal - b.y
                state.translateTargetFromBaseline(baseline, 0f, dy)
            }
            BoundAxis.W -> {
                val targetW = max(12f, if (isDelta) b.width + rawVal else rawVal)
                val targetH = if (aspectLocked && b.width > 0.5f) {
                    max(12f, b.height * (targetW / b.width))
                } else {
                    b.height
                }
                state.resizeTargetFromBaseline(
                    baseline = baseline,
                    newBounds = LayerBounds(b.x, b.y, targetW, targetH),
                    aspectLocked = aspectLocked,
                    constrainedAxis = TransformAxis.WIDTH
                )
            }
            BoundAxis.H -> {
                val targetH = max(12f, if (isDelta) b.height + rawVal else rawVal)
                val targetW = if (aspectLocked && b.height > 0.5f) {
                    max(12f, b.width * (targetH / b.height))
                } else {
                    b.width
                }
                state.resizeTargetFromBaseline(
                    baseline = baseline,
                    newBounds = LayerBounds(b.x, b.y, targetW, targetH),
                    aspectLocked = aspectLocked,
                    constrainedAxis = TransformAxis.HEIGHT
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = "BOUNDS",
                style = AetherTypography.SectionTitle
            )
            AspectLockPill(
                locked = aspectLocked,
                onClick = {
                    val nextLocked = !aspectLocked
                    state.setCornerAspectLocked(nextLocked, target)
                    haptics.toggle(nextLocked)
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BoundStepperRow(
                axis = "X",
                value = bounds.x,
                onTapValue = {
                    haptics.tick()
                    numericDraft = bounds.x.roundToInt().toString()
                    editingAxis = BoundAxis.X
                },
                onStep = { delta ->
                    haptics.tick()
                    applyBoundsChange(BoundAxis.X, delta, true)
                }
            )
            BoundStepperRow(
                axis = "Y",
                value = bounds.y,
                onTapValue = {
                    haptics.tick()
                    numericDraft = bounds.y.roundToInt().toString()
                    editingAxis = BoundAxis.Y
                },
                onStep = { delta ->
                    haptics.tick()
                    applyBoundsChange(BoundAxis.Y, delta, true)
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(AetherColors.Hairline)
            )
            BoundStepperRow(
                axis = "W",
                value = bounds.width,
                onTapValue = {
                    haptics.tick()
                    numericDraft = bounds.width.roundToInt().toString()
                    editingAxis = BoundAxis.W
                },
                onStep = { delta ->
                    haptics.tick()
                    applyBoundsChange(BoundAxis.W, delta, true)
                }
            )
            BoundStepperRow(
                axis = "H",
                value = bounds.height,
                onTapValue = {
                    haptics.tick()
                    numericDraft = bounds.height.roundToInt().toString()
                    editingAxis = BoundAxis.H
                },
                onStep = { delta ->
                    haptics.tick()
                    applyBoundsChange(BoundAxis.H, delta, true)
                }
            )
        }
    }

    val activeAxis = editingAxis
    if (activeAxis != null) {
        BoundNumericSheet(
            axis = activeAxis,
            draft = numericDraft,
            onDraftChange = { numericDraft = it },
            onApply = {
                val parsed = numericDraft.trim().toFloatOrNull()
                if (parsed != null && parsed.isFinite()) {
                    haptics.confirm()
                    applyBoundsChange(activeAxis, parsed, false)
                }
                editingAxis = null
            },
            onDismiss = { editingAxis = null }
        )
    }
}

@Composable
private fun TargetRotationCard(
    targetKey: String,
    state: WidgetBuilderState,
    target: TransformTarget,
    isParentScrolling: Boolean,
    showMirror: Boolean = false
) {
    val haptics = rememberAetherHaptics()
    var rotBaseline by remember(targetKey) { mutableStateOf<TransformBaseline?>(null) }
    var lastRotatedPreset by remember(targetKey) { mutableStateOf<WidgetPreset?>(null) }
    var rotDelta by remember(targetKey) { mutableFloatStateOf(0f) }

    if (lastRotatedPreset !== null && state.preset !== lastRotatedPreset) {
        rotBaseline = null
        lastRotatedPreset = null
        rotDelta = 0f
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = "ROTATION",
                style = AetherTypography.SectionTitle
            )
            BasicText(
                text = if (rotDelta.roundToInt() > 0) "+${rotDelta.roundToInt()}°" else "${rotDelta.roundToInt()}°",
                style = AetherTypography.Mono.copy(
                    color = if (abs(rotDelta) < 0.5f) AetherColors.LabelSecondary else AetherColors.Accent
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(1.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveSlider(
                value = rotDelta.coerceIn(-180f, 180f),
                valueRange = -180f..180f,
                centerZero = true,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val snapped = if (abs(next) < 2f) 0f else next.roundToInt().toFloat()
                    val base = rotBaseline ?: state.captureTransformBaseline(target)?.also {
                        rotBaseline = it
                    } ?: return@ExpressiveSlider
                    rotDelta = snapped
                    state.beginGestureTransaction()
                    state.rotateTargetFromBaseline(
                        baseline = base,
                        deltaDegrees = snapped,
                        snapDegrees = null,
                        inGesture = true
                    )
                    lastRotatedPreset = state.preset
                },
                onValueChangeFinished = { state.commitGestureTransaction() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(-90f to "−90°", -15f to "−15°", 0f to "0°", 15f to "+15°", 90f to "+90°").forEach { (deg, label) ->
                    PivotPresetPill(
                        label = label,
                        active = abs(rotDelta - deg) < 0.5f,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val base = rotBaseline ?: state.captureTransformBaseline(target)?.also {
                                rotBaseline = it
                            } ?: return@PivotPresetPill
                            haptics.tick()
                            rotDelta = deg
                            state.rotateTargetFromBaseline(
                                baseline = base,
                                deltaDegrees = deg,
                                snapDegrees = null,
                                inGesture = false
                            )
                            lastRotatedPreset = state.preset
                        }
                    )
                }
            }

            if (showMirror) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(AetherColors.Hairline)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = "Mirror",
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    PivotPresetPill(
                        label = "Flip X",
                        active = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            state.toggleTargetFlip(target, horizontal = true)
                        }
                    )
                    PivotPresetPill(
                        label = "Flip Y",
                        active = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            state.toggleTargetFlip(target, horizontal = false)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PosBatchActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp))
            .tactileClick(pressedScale = 0.93f, onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        AetherIcon(
            imageVector = icon,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
        BasicText(
            text = label,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.TabLabel.copy(
                color = if (tint == AetherColors.Red) AetherColors.Red else AetherColors.LabelSecondary,
                fontSize = 10.5.sp
            )
        )
    }
}

@Composable
private fun BoundNumericSheet(
    axis: BoundAxis,
    draft: String,
    onDraftChange: (String) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val parsed = draft.trim().toFloatOrNull()
    val valid = parsed != null && parsed.isFinite() && (axis.allowNegative || parsed >= 2f)

    LaunchedEffect(axis) {
        runCatching { focusRequester.requestFocus() }
    }

    AetherModalSheet(
        visible = true,
        title = "Set ${axis.label} Value",
        onDismiss = onDismiss
    ) {
        BasicTextField(
            value = draft,
            onValueChange = { raw ->
                val filtered = raw.filterIndexed { i, ch ->
                    ch.isDigit() || ch == '.' || (axis.allowNegative && ch == '-' && i == 0)
                }
                if (filtered.count { it == '.' } <= 1) {
                    onDraftChange(filtered)
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (axis.allowNegative) KeyboardType.Decimal else KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { if (valid) onApply() }),
            textStyle = AetherTypography.Mono.copy(
                color = AetherColors.LabelPrimary,
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(AetherColors.Accent),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .clip(RoundedCornerShape(14.dp))
                .background(AetherColors.SurfaceSecondary)
                .border(1.dp, AetherColors.Accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        )
        Box(modifier = Modifier.height(12.dp))
        AetherButton(
            label = "Apply",
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
            onClick = onApply
        )
    }
}

@Composable
private fun AspectLockPill(
    locked: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (locked) AetherColors.Accent else AetherColors.SurfaceSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "aspectLockBg"
    )
    val contentColor = if (locked) AetherColors.OnAccent else AetherColors.LabelSecondary

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(bgColor)
            .border(
                1.dp,
                if (locked) AetherColors.Accent else AetherColors.Hairline,
                RoundedCornerShape(100.dp)
            )
            .tactileClick(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AetherIcon(
            imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            tint = contentColor,
            modifier = Modifier.size(13.dp)
        )
        BasicText(
            text = "Lock Aspect",
            style = AetherTypography.Caption.copy(
                color = contentColor,
                fontSize = 11.5.sp
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun BoundStepperRow(
    axis: String,
    value: Float,
    onTapValue: () -> Unit,
    onStep: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BasicText(
            text = axis,
            style = AetherTypography.SectionTitle.copy(
                color = AetherColors.LabelSecondary,
                textAlign = TextAlign.Center
            ),
            modifier = Modifier.width(16.dp)
        )
        StepperButton(label = "−10", modifier = Modifier.weight(1f), onClick = { onStep(-10f) })
        StepperButton(label = "−1", modifier = Modifier.weight(1f), onClick = { onStep(-1f) })
        Box(
            modifier = Modifier
                .weight(1.25f)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AetherColors.SurfaceSecondary)
                .border(1.dp, AetherColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .tactileClick(pressedScale = 0.94f, onClick = onTapValue),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = value.roundToInt().toString(),
                style = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary),
                maxLines = 1,
                softWrap = false
            )
        }
        StepperButton(label = "+1", modifier = Modifier.weight(1f), onClick = { onStep(1f) })
        StepperButton(label = "+10", modifier = Modifier.weight(1f), onClick = { onStep(10f) })
    }
}

@Composable
private fun StepperButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AetherColors.SurfaceTertiary)
            .border(1.dp, AetherColors.Hairline, RoundedCornerShape(10.dp))
            .tactileClick(pressedScale = 0.92f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = AetherTypography.Mono.copy(
                color = AetherColors.LabelPrimary,
                fontSize = 11.5.sp
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun RotationChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) AetherColors.Accent else AetherColors.SurfaceSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "rotChipBg"
    )
    val contentColor = if (active) AetherColors.OnAccent else AetherColors.LabelPrimary

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(bgColor)
            .border(
                1.dp,
                if (active) AetherColors.Accent else AetherColors.Hairline,
                RoundedCornerShape(100.dp)
            )
            .tactileClick(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = AetherTypography.Mono.copy(
                color = contentColor,
                fontSize = 11.sp
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun PivotPresetPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) AetherColors.Accent else AetherColors.SurfaceSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "pivotBg"
    )
    val contentColor = if (active) AetherColors.OnAccent else AetherColors.LabelPrimary

    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                1.dp,
                if (active) AetherColors.Accent else AetherColors.Hairline,
                RoundedCornerShape(10.dp)
            )
            .tactileClick(pressedScale = 0.95f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = AetherTypography.Caption.copy(color = contentColor),
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun WidgetLayer.rotationString(): String? = when (this) {
    is ShapeLayer -> rotation
    is PathLayer -> rotation
    is TextLayer -> rotation
    is ImageLayer -> rotation
    is GroupLayer -> rotation
}

private fun WidgetLayer.pivotCoords(): Pair<Float, Float> = when (this) {
    is ShapeLayer -> pivotX to pivotY
    is PathLayer -> pivotX to pivotY
    is TextLayer -> pivotX to pivotY
    is ImageLayer -> pivotX to pivotY
    is GroupLayer -> pivotX to pivotY
}
