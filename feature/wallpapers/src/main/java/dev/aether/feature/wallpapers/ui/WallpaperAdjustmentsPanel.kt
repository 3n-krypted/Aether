package dev.aether.feature.wallpapers.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.rememberAetherHaptics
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
    val latestIsComparing by rememberUpdatedState(isComparingOriginal)
    val latestCompareChange by rememberUpdatedState(onCompareOriginalChange)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(AetherMotion.defaultEffectsSpring()) +
            slideInVertically(AetherMotion.offsetSpring()) { it / 2 },
        exit = fadeOut(AetherMotion.fastEffectsSpring()) +
            slideOutVertically(AetherMotion.offsetSpring()) { it / 2 }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            tonalElevation = 2.dp,
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isComparingOriginal) "Original preview" else "Adjustments",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap any label to reset slider",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!adjustments.isDefault) {
                            // Supports both press-and-hold and accessible TalkBack click toggle
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = if (isComparingOriginal) {
                                            "Showing original. Activate to return to edited."
                                        } else {
                                            "Compare original"
                                        }
                                        onClick {
                                            latestCompareChange(!latestIsComparing)
                                            true
                                        }
                                    }
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            latestCompareChange(true)
                                            try {
                                                waitForUpOrCancellation()
                                            } finally {
                                                latestCompareChange(false)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (isComparingOriginal) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            }
                                        )
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Visibility,
                                        contentDescription = null,
                                        tint = if (isComparingOriginal) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Hold",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isComparingOriginal) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }

                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    onResetAll()
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(text = "Reset")
                            }
                        }

                        FilledIconButton(
                            onClick = {
                                haptics.confirm()
                                onDone()
                            },
                            modifier = Modifier.size(48.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Done"
                            )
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

                AdjustmentSliderRow(
                    label = "Blur",
                    value = adjustments.blur,
                    minValue = 0f,
                    maxValue = 1f,
                    formattedValue = "${(adjustments.blur.coerceIn(0f, 1f) * 100f).toInt()}%",
                    onValueChange = { v -> onAdjustmentsChange(latestAdjustments.copy(blur = v)) },
                    onValueChangeFinished = { latestCommit(latestAdjustments) },
                    onResetSingle = {
                        val next = latestAdjustments.copy(blur = 0f)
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
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    enabled = isModified,
                    role = Role.Button,
                    onClickLabel = "Reset $label"
                ) {
                    haptics.tick()
                    onResetSingle()
                }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isModified) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isModified) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f)
            )
            Text(
                text = formattedValue,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum",
                    fontWeight = if (isModified) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (isModified) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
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

private val HUE_SPECTRUM_COLORS = WallpaperSpectrumPalette.HueStops
