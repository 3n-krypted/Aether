package dev.aether.core.designsystem.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics

data class BottomTabItem(
    val label: String,
    val icon: ImageVector
)

@Composable
fun FrostedBottomBar(
    items: List<BottomTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fabIcon: ImageVector? = null,
    fabContentDescription: String? = null,
    onFabClick: (() -> Unit)? = null
) {
    val haptics = rememberAetherHaptics()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(min = 248.dp, max = 324.dp)
                .height(64.dp),
            shape = RoundedCornerShape(32.dp),
            color = AetherColors.FloatingChrome,
            border = BorderStroke(1.dp, AetherColors.FloatingBorder),
            shadowElevation = 14.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
            ) {
                val count = items.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val safeIndex = selectedIndex.coerceIn(0, count - 1)
                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * safeIndex,
                    animationSpec = AetherMotion.pillSpring(),
                    label = "floatingPillOffset"
                )

                Box(
                    modifier = Modifier
                        .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.dp))
                        .background(AetherColors.Accent)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = index == safeIndex
                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()

                        val tint by animateColorAsState(
                            targetValue = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                            animationSpec = AetherMotion.expressiveEffectsSpring(),
                            label = "tabTint"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = when {
                                pressed -> 0.92f
                                selected -> 1.06f
                                else -> 1f
                            },
                            animationSpec = AetherMotion.pillSpring(),
                            label = "tabScale"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(26.dp))
                                .semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    this.selected = selected
                                }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null
                                ) {
                                    if (!selected) {
                                        haptics.tick()
                                        onSelect(index)
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                        ) {
                            AetherIcon(
                                imageVector = item.icon,
                                tint = tint,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            BasicText(
                                text = item.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = AetherTypography.TabLabel.copy(
                                    color = tint,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }
        }

        if (fabIcon != null && onFabClick != null) {
            ExpressiveDetachedFab(
                icon = fabIcon,
                contentDescription = fabContentDescription,
                onClick = {
                    haptics.tick()
                    onFabClick()
                }
            )
        }
    }
}

@Composable
private fun ExpressiveDetachedFab(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) 32.dp else 21.dp,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "fabCornerMorph"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "fabScale"
    )
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        modifier = Modifier
            .size(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = shape,
        color = AetherColors.Accent,
        contentColor = AetherColors.OnAccent,
        border = BorderStroke(1.dp, AetherColors.FabBorder),
        shadowElevation = 14.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .semantics { role = Role.Button }
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = AetherColors.OnAccent),
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            AetherIcon(
                imageVector = icon,
                tint = AetherColors.OnAccent,
                contentDescription = contentDescription,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
