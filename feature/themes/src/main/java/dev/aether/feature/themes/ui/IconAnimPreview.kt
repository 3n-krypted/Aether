package dev.aether.feature.themes.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.themes.studio.IconAnimEasing
import dev.aether.feature.themes.studio.IconAnimKeyframe
import dev.aether.feature.themes.studio.IconAnimPreset
import dev.aether.feature.themes.studio.MamlIconGenerator
import dev.aether.feature.themes.studio.MtzStudioEngine
import kotlin.math.abs
import kotlin.math.pow

/**
 * Interactive Compose preview simulating HyperOS `back_home_finish` icon animation
 * using an exact elapsed-ms clock over decoupled multi-keyframe MAML tracks.
 */
@Composable
fun IconAnimPreviewBox(
    preset: IconAnimPreset,
    iconBitmap: Bitmap?,
    baseBitmap: Bitmap? = null,
    glyphBitmap: Bitmap? = null,
    layered: Boolean = false,
    size: Dp = 72.dp,
    replayToken: Int = 0,
    onReplay: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var localReplay by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val coordScale = with(density) { size.toPx() } / 512f

    val effectiveLayered = layered && baseBitmap != null && glyphBitmap != null &&
        !baseBitmap.isRecycled && !glyphBitmap.isRecycled

    val tracks = remember(preset, coordScale, effectiveLayered) {
        val all = MamlIconGenerator.resolveTracks(preset, coordScale)
        if (effectiveLayered && preset.baseRecoil) all else all.filterNot { it.prop.startsWith("base") }
    }
    val totalMs = remember(tracks) {
        (tracks.maxOfOrNull { it.effectiveFrames().lastOrNull()?.timeMs ?: 0 } ?: 960).coerceAtLeast(150)
    }

    val elapsedAnim = remember { Animatable(totalMs.toFloat()) }

    LaunchedEffect(preset, replayToken, localReplay, totalMs) {
        elapsedAnim.snapTo(0f)
        elapsedAnim.animateTo(
            targetValue = totalMs.toFloat(),
            animationSpec = tween(durationMillis = totalMs, easing = LinearEasing)
        )
    }

    val elapsed = elapsedAnim.value
    var animScale = 1f
    var animRotZ = 0f
    var animRotX = 0f
    var animTx = 0f
    var animTy = 0f
    var animAlpha = 1f
    var baseTx = 0f
    var baseTy = 0f
    var baseScale = 1f

    for (t in tracks) {
        val value = evalFrames(t.effectiveFrames(), elapsed)
        when (t.prop) {
            "x" -> animTx = value
            "y" -> animTy = value
            "scale" -> animScale = value
            "rotationZ" -> animRotZ = value
            "rotationX" -> animRotX = value
            "alpha" -> animAlpha = (value / 255f).coerceIn(0f, 1f)
            "baseX" -> baseTx = value
            "baseY" -> baseTy = value
            "baseScale" -> baseScale = value
        }
    }

    val backdropBmp = if (effectiveLayered) baseBitmap else iconBitmap
    val isDarkGlyph = remember(backdropBmp) { MtzStudioEngine.isDarkTransparentGlyph(backdropBmp) }

    Box(
        modifier = modifier
            .size(size)
            .clip(IconSquirclePreviewShape)
            .background(if (isDarkGlyph) AetherColors.LightPreviewBackdrop else AetherColors.SurfaceLowest)
            .border(
                width = 0.5.dp,
                color = if (isDarkGlyph) AetherColors.LightPreviewBorder else AetherColors.Hairline,
                shape = IconSquirclePreviewShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                localReplay++
                onReplay?.invoke()
            },
        contentAlignment = Alignment.Center
    ) {
        if (effectiveLayered && baseBitmap != null && glyphBitmap != null) {
            Image(
                bitmap = baseBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = baseTx
                        translationY = baseTy
                        scaleX = baseScale
                        scaleY = baseScale
                    }
            )
            Image(
                bitmap = glyphBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = animScale
                        scaleY = animScale
                        rotationZ = animRotZ
                        rotationX = animRotX
                        translationX = animTx
                        translationY = animTy
                        alpha = animAlpha
                        cameraDistance = 12f * density.density
                    }
            )
        } else if (iconBitmap != null && !iconBitmap.isRecycled) {
            Image(
                bitmap = iconBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = animScale
                        scaleY = animScale
                        rotationZ = animRotZ
                        rotationX = animRotX
                        translationX = animTx
                        translationY = animTy
                        alpha = animAlpha
                        cameraDistance = 12f * density.density
                    }
            )
        }
    }
}

private fun evalFrames(frames: List<IconAnimKeyframe>, elapsed: Float): Float {
    if (frames.isEmpty()) return 0f
    if (elapsed <= frames.first().timeMs) return frames.first().value
    val last = frames.last()
    if (elapsed >= last.timeMs) return last.value
    for (i in 0 until frames.lastIndex) {
        val f0 = frames[i]
        val f1 = frames[i + 1]
        if (elapsed <= f1.timeMs) {
            if (abs(f1.value - f0.value) <= 1e-4f) return f0.value
            val span = (f1.timeMs - f0.timeMs).coerceAtLeast(1)
            val frac = ((elapsed - f0.timeMs) / span).coerceIn(0f, 1f)
            val eased = mamlToComposeEasing(f0.easing).transform(frac)
            return f0.value + (f1.value - f0.value) * eased
        }
    }
    return last.value
}

@Composable
fun ReplayAnimPill(
    onClick: () -> Unit,
    label: String = "Replay",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(AetherColors.SurfaceTertiary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
            .tactileClick(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AetherIcon(
            imageVector = Icons.Rounded.PlayArrow,
            tint = AetherColors.LabelPrimary,
            modifier = Modifier.size(15.dp)
        )
        BasicText(
            text = label,
            style = AetherTypography.TabLabel.copy(
                color = AetherColors.LabelPrimary,
                fontSize = 12.sp
            )
        )
    }
}

private fun mamlToComposeEasing(rawEasing: String): Easing = when (IconAnimEasing.fromXmlValue(rawEasing)) {
    IconAnimEasing.BACK_EASE_OUT -> {
        val s = 1.70158f
        Easing { t ->
            val u = t - 1f
            1f + u * u * ((s + 1f) * u + s)
        }
    }
    IconAnimEasing.QUART_EASE_OUT -> Easing { t -> 1f - (1f - t).pow(4) }
    IconAnimEasing.QUINT_EASE_OUT -> Easing { t -> 1f - (1f - t).pow(5) }
    IconAnimEasing.CUBIC_EASE_OUT -> Easing { t -> 1f - (1f - t).pow(3) }
    IconAnimEasing.CUBIC_EASE_IN_OUT -> Easing { t ->
        if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f
    }
    IconAnimEasing.LINEAR -> LinearEasing
}
