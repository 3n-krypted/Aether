package dev.aether.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion

enum class ShizukuPillTone {
    Connected,
    Attention,
    Offline
}

private val ShizukuHexBadgeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ShizukuHexBadge",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7.8f, 4.0f)
            lineTo(16.2f, 4.0f)
            quadTo(17.3f, 4.0f, 17.85f, 4.95f)
            lineTo(21.25f, 11.05f)
            quadTo(21.8f, 12.0f, 21.25f, 12.95f)
            lineTo(17.85f, 19.05f)
            quadTo(17.3f, 20.0f, 16.2f, 20.0f)
            lineTo(7.8f, 20.0f)
            quadTo(6.7f, 20.0f, 6.15f, 19.05f)
            lineTo(2.75f, 12.95f)
            quadTo(2.2f, 12.0f, 2.75f, 11.05f)
            lineTo(6.15f, 4.95f)
            quadTo(6.7f, 4.0f, 7.8f, 4.0f)
            close()
        }
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4.4f, 15.9f)
            curveTo(4.8f, 13.7f, 5.6f, 10.6f, 6.4f, 10.3f)
            curveTo(7.2f, 10.0f, 8.3f, 11.1f, 9.0f, 11.9f)
            curveTo(10.2f, 12.1f, 11.4f, 12.4f, 12.5f, 13.0f)
            curveTo(13.8f, 12.6f, 15.0f, 12.6f, 15.2f, 13.3f)
            curveTo(15.5f, 14.0f, 14.9f, 15.3f, 14.4f, 16.2f)
            curveTo(14.7f, 17.4f, 14.4f, 18.8f, 13.9f, 20.0f)
        }
        path(fill = SolidColor(Color.White)) {
            moveTo(9.15f, 15.7f)
            arcToRelative(1.15f, 1.15f, 0f, isMoreThanHalf = true, isPositiveArc = false, dx1 = -2.30f, dy1 = 0f)
            arcToRelative(1.15f, 1.15f, 0f, isMoreThanHalf = true, isPositiveArc = false, dx1 = 2.30f, dy1 = 0f)
            close()
        }
        path(fill = SolidColor(Color.White)) {
            moveTo(12.65f, 16.8f)
            arcToRelative(1.15f, 1.15f, 0f, isMoreThanHalf = true, isPositiveArc = false, dx1 = -2.30f, dy1 = 0f)
            arcToRelative(1.15f, 1.15f, 0f, isMoreThanHalf = true, isPositiveArc = false, dx1 = 2.30f, dy1 = 0f)
            close()
        }
    }.build()
}

@Composable
fun ShizukuStatusPill(
    tone: ShizukuPillTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val dotColor by animateColorAsState(
        targetValue = when (tone) {
            ShizukuPillTone.Connected -> AetherColors.Green
            ShizukuPillTone.Attention -> AetherColors.Orange
            ShizukuPillTone.Offline -> AetherColors.LabelTertiary
        },
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "shizukuDot"
    )
    val iconTint by animateColorAsState(
        targetValue = when (tone) {
            ShizukuPillTone.Offline -> AetherColors.LabelPrimary.copy(alpha = 0.72f)
            else -> AetherColors.LabelPrimary
        },
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "shizukuIconTint"
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) 11.dp else 18.dp,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "shizukuCorner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "shizukuScale"
    )
    val shape = RoundedCornerShape(corner)

    val stateLabel = when (tone) {
        ShizukuPillTone.Connected -> "Shizuku connected"
        ShizukuPillTone.Attention -> "Shizuku needs attention"
        ShizukuPillTone.Offline -> "Shizuku offline"
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = stateLabel
            }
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
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, shape),
                contentAlignment = Alignment.Center
            ) {
                AetherIcon(
                    imageVector = ShizukuHexBadgeIcon,
                    tint = iconTint,
                    contentDescription = "Shizuku",
                    modifier = Modifier.size(19.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(AetherColors.Canvas)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}
