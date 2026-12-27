package dev.aether.core.designsystem.theme

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset

object AetherMotion {
    fun <T> expressiveSpatialSpring() = spring<T>(
        dampingRatio = 0.66f,
        stiffness = 460f
    )

    fun <T> expressiveEffectsSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 620f
    )

    fun <T> standardSpring() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = 480f
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.68f,
        stiffness = 520f
    )

    fun offsetSpring() = spring<IntOffset>(
        dampingRatio = 0.74f,
        stiffness = 420f
    )

    // No overshoot: used for tab indicators so they settle exactly once
    fun <T> pillSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 500f
    )

    fun tabSlide() = tween<IntOffset>(
        durationMillis = 220,
        easing = FastOutSlowInEasing
    )

    fun tabScaleSpring() = spring<Float>(
        dampingRatio = 0.65f,
        stiffness = 480f
    )

    fun tabFadeIn() = tween<Float>(
        durationMillis = 180,
        easing = FastOutSlowInEasing
    )

    fun tabFadeOut() = tween<Float>(
        durationMillis = 100,
        easing = FastOutSlowInEasing
    )
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

fun Modifier.tactileClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onClick: () -> Unit
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "tactileScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tactileCombinedClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "tactileCombinedScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick?.let { handler ->
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    handler()
                }
            },
            onClick = onClick
        )
}
