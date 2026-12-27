package dev.aether.core.designsystem.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography

@Composable
fun IosPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = AetherColors.SurfaceTertiary,
    contentColor: Color = AetherColors.LabelPrimary,
    enabled: Boolean = true,
    border: BorderStroke? = null,
    shadowElevation: Dp = 0.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (pressed && enabled) 12.dp else 24.dp,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "pillCornerMorph"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "pillScale"
    )
    val shape = RoundedCornerShape(cornerRadius)

    val resolvedContentColor = contentColor.copy(alpha = if (enabled) 1f else 0.45f)

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = shape,
        color = containerColor.copy(alpha = if (enabled) 1f else 0.42f),
        contentColor = resolvedContentColor,
        border = border,
        shadowElevation = shadowElevation
    ) {
        Row(
            modifier = Modifier
                .clip(shape)
                .semantics { role = Role.Button }
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = contentColor),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(horizontal = 22.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
        ) {
            if (icon != null) {
                AetherIcon(
                    imageVector = icon,
                    tint = resolvedContentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            BasicText(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.BodyMedium.copy(color = resolvedContentColor)
            )
        }
    }
}
