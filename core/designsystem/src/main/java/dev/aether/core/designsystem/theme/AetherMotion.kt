package dev.aether.core.designsystem.theme

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

object AetherMotion {
    // M3 Expressive spatial & effects physics tokens
    fun <T> fastSpatialSpring() = spring<T>(
        dampingRatio = 0.6f,
        stiffness = 800f
    )

    fun <T> defaultSpatialSpring() = spring<T>(
        dampingRatio = 0.8f,
        stiffness = 380f
    )

    fun <T> slowSpatialSpring() = spring<T>(
        dampingRatio = 0.8f,
        stiffness = 200f
    )

    fun <T> fastEffectsSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 3800f
    )

    fun <T> defaultEffectsSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 1600f
    )

    fun <T> slowEffectsSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 800f
    )

    // Semantic aliases preserved across screens & studios
    fun <T> expressiveSpatialSpring() = fastSpatialSpring<T>()

    fun <T> expressiveEffectsSpring() = defaultEffectsSpring<T>()

    fun <T> standardSpring() = spring<T>(
        dampingRatio = 0.9f,
        stiffness = 700f
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.9f,
        stiffness = 1400f
    )

    fun offsetSpring() = defaultSpatialSpring<IntOffset>()

    fun <T> pillSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 700f
    )

    fun tabSlide() = tween<IntOffset>(
        durationMillis = 220,
        easing = FastOutSlowInEasing
    )

    fun tabScaleSpring() = defaultSpatialSpring<Float>()

    fun tabFadeIn() = tween<Float>(
        durationMillis = 180,
        easing = FastOutSlowInEasing
    )

    fun tabFadeOut() = tween<Float>(
        durationMillis = 100,
        easing = FastOutSlowInEasing
    )
}

val LocalReducedMotion = staticCompositionLocalOf<Boolean?> { null }

@Composable
internal fun rememberReducedMotionObserver(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun readReduced(): Boolean = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)

    var reduced by remember(context) { mutableStateOf(readReduced()) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reduced = readReduced()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return reduced
}

@Composable
fun rememberReducedMotion(): Boolean {
    return LocalReducedMotion.current ?: rememberReducedMotionObserver()
}

fun Modifier.tactileClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    indication: Indication? = null,
    useDefaultIndication: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    onClick: () -> Unit
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val resolvedIndication = indication ?: if (useDefaultIndication) LocalIndication.current else null
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) snap() else AetherMotion.fastSpatialSpring(),
        label = "tactileScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = resolvedIndication,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick
        )
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tactileCombinedClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    indication: Indication? = null,
    useDefaultIndication: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val resolvedIndication = indication ?: if (useDefaultIndication) LocalIndication.current else null
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) snap() else AetherMotion.fastSpatialSpring(),
        label = "tactileCombinedScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = resolvedIndication,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onLongClick = onLongClick?.let { handler ->
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    handler()
                }
            },
            onClick = onClick
        )
}
