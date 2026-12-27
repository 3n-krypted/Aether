package dev.aether.feature.wallpapers.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun WallpaperAdjustmentsPanel(
    visible: Boolean,
    adjustments: WallpaperAdjustments,
    isComparingOriginal: Boolean,
    onAdjustmentsChange: (WallpaperAdjustments) -> Unit,
    onAdjustmentsCommit: (WallpaperAdjustments) -> Unit,
    onCompareOriginalChange: (Boolean) -> Unit,
    onResetAll: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val latestAdjustments by rememberUpdatedState(adjustments)
    val latestCommit by rememberUpdatedState(onAdjustmentsCommit)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
            slideInVertically(AetherMotion.offsetSpring()) { it / 2 },
        exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
            slideOutVertically(AetherMotion.offsetSpring()) { it / 2 }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            shape = RoundedCornerShape(28.dp),
            color = AetherColors.OverlayPanel,
            border = BorderStroke(0.5.dp, AetherColors.Hairline),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        BasicText(
                            text = if (isComparingOriginal) "Original Preview" else "Adjustments",
                            style = AetherTypography.NavTitle
                        )
                        BasicText(
                            text = "Tap any label to reset slider",
                            style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (!adjustments.isDefault) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Hold to compare original"
                                    }
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            onCompareOriginalChange(true)
                                            waitForUpOrCancellation()
                                            onCompareOriginalChange(false)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (isComparingOriginal) AetherColors.Accent else AetherColors.SurfaceSecondary
                                        )
                                        .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        AetherIcon(
                                            imageVector = Icons.Rounded.Visibility,
                                            tint = if (isComparingOriginal) AetherColors.OnAccent else AetherColors.LabelPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        BasicText(
                                            text = "Hold",
                                            style = AetherTypography.TabLabel.copy(
                                                color = if (isComparingOriginal) AetherColors.OnAccent else AetherColors.LabelPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics(mergeDescendants = true) { role = Role.Button }
                                    .tactileClick {
                                        haptics.tick()
                                        onResetAll()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(AetherColors.SurfaceSecondary)
                                        .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicText(
                                        text = "Reset",
                                        style = AetherTypography.TabLabel.copy(
                                            color = AetherColors.Accent,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }

                        val doneInteraction = remember { MutableInteractionSource() }
                        val donePressed by doneInteraction.collectIsPressedAsState()
                        val doneCorner by animateDpAsState(
                            targetValue = if (donePressed) 10.dp else 17.dp,
                            animationSpec = AetherMotion.expressiveSpatialSpring(),
                            label = "adjDoneCorner"
                        )
                        val doneShape = RoundedCornerShape(doneCorner)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Done"
                                }
                                .clickable(
                                    interactionSource = doneInteraction,
                                    indication = null,
                                    role = Role.Button
                                ) {
                                    haptics.confirm()
                                    onDone()
                                },
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(doneShape)
                                    .background(AetherColors.Accent),
                                contentAlignment = Alignment.Center
                            ) {
                                AetherIcon(
                                    imageVector = Icons.Rounded.Check,
                                    tint = AetherColors.OnAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                AdjustmentSliderRow(
                    label = "Brightness",
                    value = adjustments.brightness,
                    minValue = -1f,
                    maxValue = 1f,
                    formattedValue = formatSignedPercent(adjustments.brightness),
                    onValueChange = { v -> onAdjustmentsChange(latestAdjustments.copy(brightness = v)) },
                    onValueChangeFinished = { latestCommit(latestAdjustments) },
                    onResetSingle = {
                        val next = latestAdjustments.copy(brightness = 0f)
                        onAdjustmentsChange(next)
                        latestCommit(next)
                    }
                )

                AdjustmentSliderRow(
                    label = "Contrast",
                    value = adjustments.contrast,
                    minValue = -1f,
                    maxValue = 1f,
                    formattedValue = formatSignedPercent(adjustments.contrast),
                    onValueChange = { v -> onAdjustmentsChange(latestAdjustments.copy(contrast = v)) },
                    onValueChangeFinished = { latestCommit(latestAdjustments) },
                    onResetSingle = {
                        val next = latestAdjustments.copy(contrast = 0f)
                        onAdjustmentsChange(next)
                        latestCommit(next)
                    }
                )

                AdjustmentSliderRow(
                    label = "Saturation",
                    value = adjustments.saturation,
                    minValue = -1f,
                    maxValue = 1f,
                    formattedValue = formatSignedPercent(adjustments.saturation),
                    onValueChange = { v -> onAdjustmentsChange(latestAdjustments.copy(saturation = v)) },
                    onValueChangeFinished = { latestCommit(latestAdjustments) },
                    onResetSingle = {
                        val next = latestAdjustments.copy(saturation = 0f)
                        onAdjustmentsChange(next)
                        latestCommit(next)
                    }
                )

                AdjustmentSliderRow(
                    label = "Hue Shift",
                    value = adjustments.hueShift,
                    minValue = -180f,
                    maxValue = 180f,
                    formattedValue = formatSignedDegrees(adjustments.hueShift),
                    hueSpectrumTrack = true,
                    onValueChange = { v -> onAdjustmentsChange(latestAdjustments.copy(hueShift = v)) },
                    onValueChangeFinished = { latestCommit(latestAdjustments) },
                    onResetSingle = {
                        val next = latestAdjustments.copy(hueShift = 0f)
                        onAdjustmentsChange(next)
                        latestCommit(next)
                    }
                )
            }
        }
    }
}

@Composable
private fun AdjustmentSliderRow(
    label: String,
    value: Float,
    minValue: Float,
    maxValue: Float,
    formattedValue: String,
    hueSpectrumTrack: Boolean = false,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onResetSingle: () -> Unit
) {
    val haptics = rememberAetherHaptics()
    val isModified = abs(value) >= (maxValue - minValue) * 0.002f

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tactileClick(enabled = isModified) {
                    haptics.tick()
                    onResetSingle()
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicText(
                text = label,
                style = AetherTypography.Caption.copy(
                    color = if (isModified) AetherColors.LabelPrimary else AetherColors.LabelSecondary,
                    fontWeight = if (isModified) FontWeight.Bold else FontWeight.Medium
                )
            )
            BasicText(
                text = formattedValue,
                style = AetherTypography.Mono.copy(
                    color = if (isModified) AetherColors.Accent else AetherColors.LabelSecondary,
                    fontWeight = if (isModified) FontWeight.SemiBold else FontWeight.Normal
                )
            )
        }

        ExpressiveSlider(
            value = value,
            valueRange = minValue..maxValue,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            centerZero = true,
            spectrumColors = if (hueSpectrumTrack) HUE_SPECTRUM_COLORS else null
        )
    }
}

private fun formatSignedPercent(norm: Float): String {
    val pct = (norm * 100f).roundToInt()
    return when {
        pct > 0 -> "+$pct%"
        pct < 0 -> "$pct%"
        else -> "0%"
    }
}

private fun formatSignedDegrees(deg: Float): String {
    val d = deg.roundToInt()
    return when {
        d > 0 -> "+$d°"
        d < 0 -> "$d°"
        else -> "0°"
    }
}

private val HUE_SPECTRUM_COLORS = listOf(
    Color(0xFF00E5FF),
    Color(0xFF2979FF),
    Color(0xFFD500F9),
    Color(0xFFFF1744),
    Color(0xFFFF9100),
    Color(0xFFFFEA00),
    Color(0xFF00E676),
    Color(0xFF00E5FF)
)
