package dev.aether.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.rememberReducedMotion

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
fun AetherStatusBanner(
    banner: AetherBannerState?,
    modifier: Modifier = Modifier,
    bottomOffset: Dp = 96.dp
) {
    val reducedMotion = rememberReducedMotion()
    val isDark = AetherColors.IsDark
    val iconColor = when (banner?.tone) {
        AetherBannerTone.SUCCESS -> if (isDark) AetherColors.Green else MaterialTheme.colorScheme.inversePrimary
        AetherBannerTone.ERROR -> MaterialTheme.colorScheme.errorContainer
        AetherBannerTone.INFO, null -> MaterialTheme.colorScheme.inverseOnSurface
    }
    val icon = when (banner?.tone) {
        AetherBannerTone.SUCCESS -> Icons.Rounded.CheckCircle
        AetherBannerTone.ERROR -> Icons.Rounded.ErrorOutline
        AetherBannerTone.INFO, null -> Icons.Rounded.Info
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = bottomOffset),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = banner != null,
            enter = if (reducedMotion) fadeIn() else fadeIn(AetherMotion.defaultEffectsSpring()) +
                slideInVertically(AetherMotion.offsetSpring()) { it / 2 },
            exit = if (reducedMotion) fadeOut() else fadeOut(AetherMotion.fastEffectsSpring()) +
                slideOutVertically(AetherMotion.offsetSpring()) { it / 2 }
        ) {
            val current = banner ?: return@AnimatedVisibility
            Surface(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = current.message,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.inverseOnSurface
                    )
                }
            }
        }
    }
}
