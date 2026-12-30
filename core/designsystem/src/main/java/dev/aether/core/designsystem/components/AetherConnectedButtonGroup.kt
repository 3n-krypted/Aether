package dev.aether.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.rememberReducedMotion

@Composable
fun <T> AetherConnectedButtonGroup(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemHorizontalPadding: Dp = 10.dp
) {
    val haptics = rememberAetherHaptics()
    val reducedMotion = rememberReducedMotion()
    val lastIdx = options.lastIndex

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, (value, text) ->
            val isSelected = value == selected
            val isFirst = index == 0
            val isLast = index == lastIdx
            val outer = 20.dp
            val inner = 6.dp
            val targetStart by animateDpAsState(
                targetValue = if (isSelected) 24.dp else if (isFirst) outer else inner,
                animationSpec = if (reducedMotion) snap() else AetherMotion.fastSpatialSpring(),
                label = "connectedStartR"
            )
            val targetEnd by animateDpAsState(
                targetValue = if (isSelected) 24.dp else if (isLast) outer else inner,
                animationSpec = if (reducedMotion) snap() else AetherMotion.fastSpatialSpring(),
                label = "connectedEndR"
            )
            val shape = RoundedCornerShape(
                topStart = targetStart,
                bottomStart = targetStart,
                topEnd = targetEnd,
                bottomEnd = targetEnd
            )
            val bg by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                animationSpec = if (reducedMotion) snap() else AetherMotion.fastEffectsSpring(),
                label = "connectedBg"
            )
            val targetFg = if (isSelected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            val fg by animateColorAsState(
                targetValue = targetFg,
                animationSpec = if (reducedMotion) snap() else AetherMotion.fastEffectsSpring(),
                label = "connectedFg"
            )
            val interactionSource = remember { MutableInteractionSource() }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(bg)
                    .semantics(mergeDescendants = true) {
                        role = Role.RadioButton
                        this.selected = isSelected
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = targetFg)
                    ) {
                        if (!isSelected) {
                            haptics.tick()
                            onSelect(value)
                        }
                    }
                    .padding(horizontal = itemHorizontalPadding, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = fg
                )
            }
        }
    }
}

@Composable
fun <T> AetherConnectedRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    stackVertically: Boolean = false
) {
    val fontScale = LocalDensity.current.fontScale
    val shouldStack = stackVertically || options.size >= 3 || fontScale > 1.3f

    if (shouldStack) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            AetherConnectedButtonGroup(
                options = options,
                selected = selected,
                onSelect = onSelect,
                itemHorizontalPadding = 8.dp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.36f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            AetherConnectedButtonGroup(
                options = options,
                selected = selected,
                onSelect = onSelect,
                itemHorizontalPadding = 8.dp,
                modifier = Modifier.weight(0.64f)
            )
        }
    }
}
