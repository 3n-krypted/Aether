package dev.aether.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick

@Composable
fun <T> IosSegmentedRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        BasicText(text = label, style = AetherTypography.Body)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEach { (value, text) ->
                val isSelected = value == selected
                val bg by animateColorAsState(
                    targetValue = if (isSelected) AetherColors.Accent else Color.Transparent,
                    animationSpec = AetherMotion.expressiveEffectsSpring(),
                    label = "segBg"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                    animationSpec = AetherMotion.expressiveEffectsSpring(),
                    label = "segFg"
                )
                val segCorner by animateDpAsState(
                    targetValue = if (isSelected) 15.dp else 10.dp,
                    animationSpec = AetherMotion.expressiveSpatialSpring(),
                    label = "segCorner"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(segCorner))
                        .background(bg)
                        .tactileClick(pressedScale = 0.95f) {
                            if (!isSelected) {
                                haptics.tick()
                                onSelect(value)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = text,
                        style = AetherTypography.Caption.copy(
                            color = fg,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}
