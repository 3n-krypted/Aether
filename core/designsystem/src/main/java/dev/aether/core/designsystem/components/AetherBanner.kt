package dev.aether.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography

enum class AetherBannerTone {
    INFO,
    SUCCESS,
    ERROR
}

@Immutable
data class AetherBannerState(
    val id: Long,
    val message: String,
    val tone: AetherBannerTone = AetherBannerTone.INFO
)

@Composable
fun FrostedStatusBanner(
    banner: AetherBannerState?,
    modifier: Modifier = Modifier,
    bottomOffset: Dp = 90.dp
) {
    val dotColor = when (banner?.tone) {
        AetherBannerTone.SUCCESS -> AetherColors.Green
        AetherBannerTone.ERROR -> AetherColors.Red
        AetherBannerTone.INFO, null -> AetherColors.Accent
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = bottomOffset),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = banner != null,
            enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                slideInVertically(AetherMotion.offsetSpring()) { it / 2 },
            exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                slideOutVertically(AetherMotion.offsetSpring()) { it / 2 }
        ) {
            val current = banner ?: return@AnimatedVisibility
            Surface(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShape(24.dp),
                color = AetherColors.SurfaceSecondary,
                border = BorderStroke(1.dp, AetherColors.Hairline),
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    BasicText(
                        text = current.message,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.LabelPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}
