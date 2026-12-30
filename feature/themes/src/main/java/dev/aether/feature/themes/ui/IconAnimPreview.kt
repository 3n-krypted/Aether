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
import androidx.compose.runtime.mutableStateOf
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

private data class ResolvedPreviewTrack(
    val prop: String,
    val frames: List<IconAnimKeyframe>,
    val easings: List<Easing>
)

private val EASE_BACK_OUT: Easing = run {
    val s = 1.70158f
    Easing { t ->
        val u = t - 1f
        1f + u * u * ((s + 1f) * u + s)
    }
}
private val EASE_QUART_OUT: Easing = Easing { t -> 1f - (1f - t).pow(4) }
private val EASE_QUINT_OUT: Easing = Easing { t -> 1f - (1f - t).pow(5) }
private val EASE_CUBIC_OUT: Easing = Easing { t -> 1f - (1f - t).pow(3) }
private val EASE_CUBIC_IN_OUT: Easing = Easing { t ->
    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f
}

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
    val cameraDistPx = 12f * density.density

    val effectiveLayered = layered && baseBitmap != null && glyphBitmap != null &&
        !baseBitmap.isRecycled && !glyphBitmap.isRecycled

    val tracks = remember(preset, coordScale, effectiveLayered) {
        val all = MamlIconGenerator.resolveTracks(preset, coordScale)
        val filtered = if (effectiveLayered && preset.baseRecoil) all else all.filterNot { it.prop.startsWith("base") }
        filtered.map { t ->
            val frames = t.effectiveFrames()
            ResolvedPreviewTrack(
                prop = t.prop,
                frames = frames,
                easings = frames.map { mamlToComposeEasing(it.easing) }
            )
        }
    }
    val totalMs = remember(tracks) {
        (tracks.maxOfOrNull { it.frames.lastOrNull()?.timeMs ?: 0 } ?: 700).coerceAtLeast(150)
    }

    val elapsedAnim = remember { Animatable(totalMs.toFloat()) }
    var lastContinuousKey by remember {
        mutableStateOf(Triple(preset.durationMs, preset.delayMs, preset.intensity))
    }

    // Instant replay on preset swap, discrete controls, or explicit replay tap.
    LaunchedEffect(preset.id, preset.direction, preset.easing, preset.baseRecoil, replayToken, localReplay) {
        lastContinuousKey = Triple(preset.durationMs, preset.delayMs, preset.intensity)
        elapsedAnim.snapTo(0f)
        elapsedAnim.animateTo(
            targetValue = totalMs.toFloat(),
            animationSpec = tween(durationMillis = totalMs, easing = LinearEasing)
        )
    }

    // Debounce continuous slider tweaks so icons never strobe at frame 0 (e.g. alpha=0).
    LaunchedEffect(preset.durationMs, preset.delayMs, preset.intensity) {
        val currentKey = Triple(preset.durationMs, preset.delayMs, preset.intensity)
        if (currentKey == lastContinuousKey) return@LaunchedEffect
        lastContinuousKey = currentKey
        kotlinx.coroutines.delay(120L)
        elapsedAnim.snapTo(0f)
        elapsedAnim.animateTo(
            targetValue = totalMs.toFloat(),
            animationSpec = tween(durationMillis = totalMs, easing = LinearEasing)
        )
    }

    val backdropBmp = if (effectiveLayered) baseBitmap else iconBitmap
    val isDarkGlyph = remember(backdropBmp) { MtzStudioEngine.isDarkTransparentGlyph(backdropBmp) }
    val baseImageBitmap = remember(baseBitmap) { baseBitmap?.takeUnless { it.isRecycled }?.asImageBitmap() }
    val glyphImageBitmap = remember(glyphBitmap) { glyphBitmap?.takeUnless { it.isRecycled }?.asImageBitmap() }
    val iconImageBitmap = remember(iconBitmap) { iconBitmap?.takeUnless { it.isRecycled }?.asImageBitmap() }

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
        if (effectiveLayered && baseImageBitmap != null && glyphImageBitmap != null) {
            Image(
                bitmap = baseImageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val elapsed = elapsedAnim.value
                        var baseTx = 0f
                        var baseTy = 0f
                        var baseScale = 1f
                        for (t in tracks) {
                            when (t.prop) {
                                "baseX" -> baseTx = evalFrames(t.frames, t.easings, elapsed)
                                "baseY" -> baseTy = evalFrames(t.frames, t.easings, elapsed)
                                "baseScale" -> baseScale = evalFrames(t.frames, t.easings, elapsed)
                            }
                        }
                        translationX = baseTx
                        translationY = baseTy
                        scaleX = baseScale
                        scaleY = baseScale
                    }
            )
            Image(
                bitmap = glyphImageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val elapsed = elapsedAnim.value
                        var animScale = 1f
                        var animRotZ = 0f
                        var animRotX = 0f
                        var animTx = 0f
                        var animTy = 0f
                        var animAlpha = 1f
                        for (t in tracks) {
                            when (t.prop) {
                                "x" -> animTx = evalFrames(t.frames, t.easings, elapsed)
                                "y" -> animTy = evalFrames(t.frames, t.easings, elapsed)
                                "scale" -> animScale = evalFrames(t.frames, t.easings, elapsed)
                                "rotationZ" -> animRotZ = evalFrames(t.frames, t.easings, elapsed)
                                "rotationX" -> animRotX = evalFrames(t.frames, t.easings, elapsed)
                                "alpha" -> animAlpha = (evalFrames(t.frames, t.easings, elapsed) / 255f).coerceIn(0f, 1f)
                            }
                        }
                        scaleX = animScale
                        scaleY = animScale
                        rotationZ = animRotZ
                        rotationX = animRotX
                        translationX = animTx
                        translationY = animTy
                        alpha = animAlpha
                        cameraDistance = cameraDistPx
                    }
            )
        } else if (iconImageBitmap != null) {
            Image(
                bitmap = iconImageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val elapsed = elapsedAnim.value
                        var animScale = 1f
                        var animRotZ = 0f
                        var animRotX = 0f
                        var animTx = 0f
                        var animTy = 0f
                        var animAlpha = 1f
                        for (t in tracks) {
                            when (t.prop) {
                                "x" -> animTx = evalFrames(t.frames, t.easings, elapsed)
                                "y" -> animTy = evalFrames(t.frames, t.easings, elapsed)
                                "scale" -> animScale = evalFrames(t.frames, t.easings, elapsed)
                                "rotationZ" -> animRotZ = evalFrames(t.frames, t.easings, elapsed)
                                "rotationX" -> animRotX = evalFrames(t.frames, t.easings, elapsed)
                                "alpha" -> animAlpha = (evalFrames(t.frames, t.easings, elapsed) / 255f).coerceIn(0f, 1f)
                            }
                        }
                        scaleX = animScale
                        scaleY = animScale
                        rotationZ = animRotZ
                        rotationX = animRotX
                        translationX = animTx
                        translationY = animTy
                        alpha = animAlpha
                        cameraDistance = cameraDistPx
                    }
            )
        }
    }
}

private fun evalFrames(frames: List<IconAnimKeyframe>, easings: List<Easing>, elapsed: Float): Float {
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
            val eased = easings[i].transform(frac)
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
            style = AetherTypography.LabelEmphasis.copy(
                color = AetherColors.LabelPrimary
            )
        )
    }
}

private fun mamlToComposeEasing(rawEasing: String): Easing = when (IconAnimEasing.fromXmlValue(rawEasing)) {
    IconAnimEasing.BACK_EASE_OUT -> EASE_BACK_OUT
    IconAnimEasing.QUART_EASE_OUT -> EASE_QUART_OUT
    IconAnimEasing.QUINT_EASE_OUT -> EASE_QUINT_OUT
    IconAnimEasing.CUBIC_EASE_OUT -> EASE_CUBIC_OUT
    IconAnimEasing.CUBIC_EASE_IN_OUT -> EASE_CUBIC_IN_OUT
    IconAnimEasing.LINEAR -> LinearEasing
}
