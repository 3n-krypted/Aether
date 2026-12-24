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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.components.IosSwitch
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

private val ANCHOR_ROWS = listOf(
    listOf(BuilderAnchor9.TOP_LEFT, BuilderAnchor9.TOP_CENTER, BuilderAnchor9.TOP_RIGHT),
    listOf(BuilderAnchor9.CENTER_LEFT, BuilderAnchor9.CENTER, BuilderAnchor9.CENTER_RIGHT),
    listOf(BuilderAnchor9.BOTTOM_LEFT, BuilderAnchor9.BOTTOM_CENTER, BuilderAnchor9.BOTTOM_RIGHT)
)

@Composable
internal fun BuilderPositionTab(
    state: WidgetBuilderState,
    isParentScrolling: Boolean,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val selectedIdx = state.selectedLayerIndex
    val layer = state.selectedLayer

    if (selectedIdx == null || layer == null) {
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
                    text = "Select a layer to adjust position, size, or rotation",
                    style = AetherTypography.Caption.copy(
                        color = AetherColors.LabelSecondary,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
        return
    }

    var useSafeInset by remember { mutableStateOf(true) }
    var aspectLocked by remember(selectedIdx) { mutableStateOf(false) }
    var lockedRatio by remember(selectedIdx) {
        mutableFloatStateOf((layer.width / layer.height.coerceAtLeast(1f)).coerceAtLeast(0.01f))
    }

    val isLine = layer is ShapeLayer && layer.shape.equals("line", ignoreCase = true)
    val minW = 12f
    val minH = if (isLine) 2f else 12f
    val insetValue = if (useSafeInset) 16f else 0f

    val rawRotation = layer.rotationString()
    val rotFloat = rawRotation?.trim()?.toFloatOrNull() ?: 0f
    val (pivotX, pivotY) = layer.pivotCoords()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 9-Point Anchor Grid + Safe Inset Toggle
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText(
                text = "ANCHOR & ALIGN",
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ANCHOR_ROWS.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            row.forEach { anchor ->
                                val isMatched = isLayerAtAnchor(
                                    layer = layer,
                                    canvasWidth = state.preset.canvas.width,
                                    canvasHeight = state.preset.canvas.height,
                                    anchor = anchor,
                                    inset = insetValue
                                )
                                AnchorGridCell(
                                    label = anchor.shortLabel,
                                    active = isMatched,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptics.tick()
                                        state.applyAnchorToSelectedLayer(anchor, insetValue)
                                    }
                                )
                            }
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        BasicText(
                            text = "16f Safe Inset",
                            style = AetherTypography.BodyMedium.copy(fontSize = 14.sp)
                        )
                        BasicText(
                            text = if (useSafeInset) "Aligns 16 units inside canvas edge" else "Aligns flush to canvas edge",
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.LabelTertiary,
                                fontSize = 11.5.sp
                            )
                        )
                    }
                    IosSwitch(
                        checked = useSafeInset,
                        onCheckedChange = { useSafeInset = it }
                    )
                }
            }
        }

        // Fine X / Y / W / H Steppers + Aspect Lock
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
                        }
                        aspectLocked = nextLocked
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
                    onStep = { delta ->
                        haptics.tick()
                        state.updateLayerBounds(selectedIdx, layer.x + delta, layer.y, layer.width, layer.height)
                    }
                )
                BoundStepperRow(
                    axis = "Y",
                    value = layer.y,
                    onStep = { delta ->
                        haptics.tick()
                        state.updateLayerBounds(selectedIdx, layer.x, layer.y + delta, layer.width, layer.height)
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
                    onStep = { delta ->
                        haptics.tick()
                        val nextW = max(minW, layer.width + delta)
                        val nextH = if (aspectLocked) {
                            max(minH, nextW / lockedRatio)
                        } else {
                            layer.height
                        }
                        state.updateLayerBounds(selectedIdx, layer.x, layer.y, nextW, nextH)
                    }
                )
                BoundStepperRow(
                    axis = "H",
                    value = layer.height,
                    onStep = { delta ->
                        haptics.tick()
                        val nextH = max(minH, layer.height + delta)
                        val nextW = if (aspectLocked) {
                            max(minW, nextH * lockedRatio)
                        } else {
                            layer.width
                        }
                        state.updateLayerBounds(selectedIdx, layer.x, layer.y, nextW, nextH)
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
                        state.updateSelectedLayerRotation(
                            if (snapped == 0f) null else snapped.roundToInt().toString(),
                            inGesture = true
                        )
                    },
                    onValueChangeFinished = { state.commitGestureTransaction() }
                )

                // Dynamic angle preset chips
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
                                state.updateSelectedLayerRotation(token)
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(AetherColors.Hairline)
                )

                // Pivot presets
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
                            state.updateSelectedLayerPivot(0.5f, 0.5f)
                        }
                    )
                    PivotPresetPill(
                        label = "Bottom",
                        active = abs(pivotX - 0.5f) < 0.01f && abs(pivotY - 1.0f) < 0.01f,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            state.updateSelectedLayerPivot(0.5f, 1.0f)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AnchorGridCell(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) AetherColors.Accent else AetherColors.SurfaceSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "anchorBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) AetherColors.Accent else AetherColors.Hairline,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "anchorBorder"
    )
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .tactileClick(pressedScale = 0.94f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = AetherTypography.BodyMedium.copy(
                color = if (active) AetherColors.OnAccent else AetherColors.LabelPrimary,
                fontSize = 15.sp
            )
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
            .padding(horizontal = 10.dp, vertical = 5.dp),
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
            modifier = Modifier.width(14.dp)
        )
        StepperButton(label = "−10", modifier = Modifier.weight(1f), onClick = { onStep(-10f) })
        StepperButton(label = "−1", modifier = Modifier.weight(1f), onClick = { onStep(-1f) })
        Box(
            modifier = Modifier
                .weight(1.15f)
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AetherColors.SurfaceSecondary)
                .border(1.dp, AetherColors.Hairline, RoundedCornerShape(10.dp)),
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
            .height(34.dp)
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
            .padding(horizontal = 11.dp, vertical = 7.dp),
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
            .height(34.dp)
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

private fun isLayerAtAnchor(
    layer: WidgetLayer,
    canvasWidth: Float,
    canvasHeight: Float,
    anchor: BuilderAnchor9,
    inset: Float
): Boolean {
    val safeInset = inset.coerceAtLeast(0f)
    val maxX = max(safeInset, canvasWidth - safeInset - layer.width)
    val maxY = max(safeInset, canvasHeight - safeInset - layer.height)
    val expectedX = safeInset + (maxX - safeInset) * anchor.xFactor
    val expectedY = safeInset + (maxY - safeInset) * anchor.yFactor
    return abs(layer.x - expectedX) <= 1f && abs(layer.y - expectedY) <= 1f
}

private fun WidgetLayer.rotationString(): String? = when (this) {
    is ShapeLayer -> rotation
    is PathLayer -> rotation
    is TextLayer -> rotation
    is ImageLayer -> rotation
}

private fun WidgetLayer.pivotCoords(): Pair<Float, Float> = when (this) {
    is ShapeLayer -> pivotX to pivotY
    is PathLayer -> pivotX to pivotY
    is TextLayer -> pivotX to pivotY
    is ImageLayer -> pivotX to pivotY
}
