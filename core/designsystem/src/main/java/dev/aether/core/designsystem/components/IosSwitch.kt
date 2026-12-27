package dev.aether.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.rememberAetherHaptics

@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactive: Boolean = true
) {
    val haptics = rememberAetherHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val trackColor by animateColorAsState(
        targetValue = if (checked) AetherColors.Accent else AetherColors.SwitchOff,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "m3SwitchTrack"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) Color.Transparent else AetherColors.Outline,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "m3SwitchBorder"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) AetherColors.OnAccent else AetherColors.LabelSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "m3SwitchThumbColor"
    )
    val thumbSize by animateDpAsState(
        targetValue = when {
            pressed && enabled -> 28.dp
            checked -> 24.dp
            else -> 16.dp
        },
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "m3SwitchThumbSize"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) (48.dp - thumbSize) else ((32.dp - thumbSize) / 2f),
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "m3SwitchThumbOffset"
    )

    val touchModifier = if (interactive) {
        Modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = { next ->
                    haptics.toggle(next)
                    onCheckedChange(next)
                }
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(touchModifier)
            .width(52.dp)
            .height(32.dp)
            .clip(CircleShape)
            .background(trackColor.copy(alpha = if (enabled) 1f else 0.4f))
            .border(1.5.dp, borderColor.copy(alpha = if (enabled) 1f else 0.35f), CircleShape),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = checked,
                enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                    scaleIn(initialScale = 0.6f, animationSpec = AetherMotion.expressiveSpatialSpring()),
                exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                    scaleOut(targetScale = 0.6f, animationSpec = AetherMotion.expressiveSpatialSpring())
            ) {
                AetherIcon(
                    imageVector = Icons.Rounded.Check,
                    tint = AetherColors.Accent,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
