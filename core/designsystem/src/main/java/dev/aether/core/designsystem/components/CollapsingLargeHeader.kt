package dev.aether.core.designsystem.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
fun CompactFrostedTopBar(
    title: String,
    collapseProgress: () -> Float,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val clamped = collapseProgress().coerceIn(0f, 1f)
                val chromeAlpha = ((clamped - 0.12f) / 0.65f).coerceIn(0f, 1f)
                if (chromeAlpha > 0.004f) {
                    drawRect(AetherColors.FrostedChrome.copy(alpha = chromeAlpha))
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(54.dp)
                .padding(start = 16.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BasicText(
                text = title,
                style = AetherTypography.NavTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val clamped = collapseProgress().coerceIn(0f, 1f)
                        val stickyTitleAlpha = ((clamped - 0.50f) / 0.45f).coerceIn(0f, 1f)
                        alpha = stickyTitleAlpha
                        translationY = (1f - stickyTitleAlpha) * 6f
                    }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                content = actions
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .graphicsLayer {
                    val clamped = collapseProgress().coerceIn(0f, 1f)
                    alpha = ((clamped - 0.12f) / 0.65f).coerceIn(0f, 1f)
                }
                .background(AetherColors.Hairline)
        )
    }
}

@Composable
fun LargeHeaderTitle(
    title: String,
    modifier: Modifier = Modifier,
    collapseProgress: () -> Float = { 0f },
    horizontalPadding: Dp = 20.dp
) {
    BasicText(
        text = title,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = AetherTypography.LargeTitle,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = 6.dp, bottom = 14.dp)
            .graphicsLayer {
                val clamped = collapseProgress().coerceIn(0f, 1f)
                alpha = (1f - (clamped / 0.55f)).coerceIn(0f, 1f)
            }
    )
}

@Composable
fun HeaderIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 11.dp else 18.dp,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "headerBtnCorner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "headerBtnScale"
    )
    val shape = RoundedCornerShape(corner)

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(AetherColors.SurfaceSecondary)
                .border(0.5.dp, AetherColors.Hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            AetherIcon(
                imageVector = icon,
                tint = AetherColors.LabelPrimary,
                contentDescription = contentDescription,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
