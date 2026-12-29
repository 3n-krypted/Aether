package dev.aether.core.designsystem.components

import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.LocalAetherPalette
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Material 3 Expressive Slider with scroll-safe gesture disambiguation:
 * - Never consumes or mutates on ACTION_DOWN; yields immediately to vertical/diagonal scroll
 * - Ignores fling-stop taps (requireUnconsumed = true) and enforces post-scroll cooldown
 * - Handle-aware horizontal lock: snappier when grabbing near the thumb, stricter across the track
 * - Chunky 12dp pill track with clean gap around the morphing vertical pill handle
 */
@Composable
fun ExpressiveSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: () -> Unit = {},
    centerZero: Boolean = false,
    spectrumColors: List<Color>? = null,
    hapticDetents: Int = 0,
    isParentScrolling: Boolean = false,
    allowTapToSeek: Boolean = true
) {
    val haptics = rememberAetherHaptics()
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    var trackWidthPx by remember { mutableIntStateOf(1) }
    var isDragging by remember { mutableStateOf(false) }
    var lastScrollActiveMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isParentScrolling) {
        if (isParentScrolling || lastScrollActiveMs > 0L) {
            lastScrollActiveMs = SystemClock.elapsedRealtime()
        }
    }

    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestParentScrolling by rememberUpdatedState(isParentScrolling)
    val latestAllowTap by rememberUpdatedState(allowTapToSeek)

    val handleWidth by animateDpAsState(
        targetValue = if (isDragging) 2.6.dp else 4.dp,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "sliderHandleW"
    )
    val handleHeight by animateDpAsState(
        targetValue = if (isDragging) 32.dp else 28.dp,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "sliderHandleH"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.coerceIn(valueRange),
                    range = valueRange
                )
                setProgress { target ->
                    val clamped = target.coerceIn(valueRange)
                    latestOnChange(clamped)
                    latestOnFinished()
                    true
                }
            }
            .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(valueRange, centerZero, hapticDetents) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (latestParentScrolling) return@awaitEachGesture

                    val pad = 8.dp.toPx()
                    val usable = (trackWidthPx.toFloat() - pad * 2f).coerceAtLeast(1f)
                    val currentFraction = ((latestValue - valueRange.start) / span).coerceIn(0f, 1f)
                    val currentThumbX = pad + usable * currentFraction
                    val nearThumb = abs(down.position.x - currentThumbX) <= 28.dp.toPx()

                    val touchSlop = viewConfiguration.touchSlop
                    val horizontalLockSlop = if (nearThumb) touchSlop * 0.72f else touchSlop * 1.25f
                    val verticalYieldSlop = touchSlop * 0.50f
                    val horizontalBias = if (nearThumb) 1.25f else 1.55f
                    val maxTapDist = (touchSlop * 0.45f).coerceAtMost(6.dp.toPx())
                    val downTimeMs = down.uptimeMillis

                    var prevWasZero = centerZero && abs(latestValue) < span * 0.002f
                    var lastDetent = if (hapticDetents > 0) {
                        (currentFraction * hapticDetents).roundToInt()
                    } else -1

                    fun mapXToValue(x: Float): Float {
                        val rawFrac = ((x - pad) / usable).coerceIn(0f, 1f)
                        val effectiveFrac = if (centerZero && abs(rawFrac - 0.5f) < 0.022f) 0.5f else rawFrac
                        return valueRange.start + effectiveFrac * span
                    }

                    fun emit(x: Float, forceTick: Boolean = false) {
                        val mapped = mapXToValue(x)
                        if (centerZero) {
                            val nowZero = abs(mapped) < span * 0.002f
                            if ((nowZero && !prevWasZero) || forceTick) {
                                haptics.tick()
                            }
                            prevWasZero = nowZero
                        } else if (hapticDetents > 0) {
                            val f = ((mapped - valueRange.start) / span).coerceIn(0f, 1f)
                            val detent = (f * hapticDetents).roundToInt()
                            if (detent != lastDetent || forceTick) {
                                lastDetent = detent
                                haptics.tick()
                            }
                        } else if (forceTick) {
                            haptics.tick()
                        }
                        latestOnChange(mapped)
                    }

                    var dragLocked = false
                    var didModify = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            if (!dragLocked) {
                                if (change.isConsumed || latestParentScrolling) {
                                    break
                                }

                                val dx = change.position.x - down.position.x
                                val dy = change.position.y - down.position.y
                                val absDx = abs(dx)
                                val absDy = abs(dy)

                                if (!change.pressed) {
                                    val elapsed = change.uptimeMillis - downTimeMs
                                    val distSq = dx * dx + dy * dy
                                    val scrollCooldownOk =
                                        (SystemClock.elapsedRealtime() - lastScrollActiveMs) >= 260L
                                    if (
                                        latestAllowTap &&
                                        !latestParentScrolling &&
                                        scrollCooldownOk &&
                                        elapsed in 0L..240L &&
                                        distSq <= maxTapDist * maxTapDist
                                    ) {
                                        change.consume()
                                        emit(change.position.x, forceTick = true)
                                        didModify = true
                                    }
                                    break
                                }

                                // Yield cleanly to vertical or diagonal scroll
                                if (absDy >= verticalYieldSlop && absDy >= absDx * 0.80f) {
                                    break
                                }

                                // Claim horizontal drag only on clear horizontal intent
                                if (absDx >= horizontalLockSlop && absDx > absDy * horizontalBias) {
                                    dragLocked = true
                                    isDragging = true
                                    change.consume()
                                    emit(change.position.x, forceTick = !centerZero)
                                    didModify = true
                                }
                            } else {
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                if (change.isConsumed) {
                                    break
                                }
                                change.consume()
                                emit(change.position.x)
                                didModify = true
                            }
                        }
                    } finally {
                        isDragging = false
                        if (didModify) {
                            latestOnFinished()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val palette = LocalAetherPalette.current
        val trackPath = remember { Path() }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            val padX = 8.dp.toPx()
            val trackStart = padX
            val trackEnd = (size.width - padX).coerceAtLeast(trackStart + 1f)
            val usableW = (trackEnd - trackStart).coerceAtLeast(1f)
            val centerY = size.height * 0.5f

            val trackH = 12.dp.toPx()
            val trackTop = centerY - trackH * 0.5f
            val trackBottom = centerY + trackH * 0.5f
            val outerR = trackH * 0.5f
            val innerR = 2.5.dp.toPx()

            val thumbX = trackStart + usableW * fraction
            val centerX = trackStart + usableW * 0.5f

            val hW = handleWidth.toPx()
            val hH = handleHeight.toPx()
            val gap = 4.5.dp.toPx()
            val gapLeft = (thumbX - hW * 0.5f - gap).coerceIn(trackStart, trackEnd)
            val gapRight = (thumbX + hW * 0.5f + gap).coerceIn(trackStart, trackEnd)

            fun drawTrackSegment(
                left: Float,
                right: Float,
                leftR: Float,
                rightR: Float,
                color: Color? = null,
                brush: Brush? = null,
                alpha: Float = 1f
            ) {
                val w = right - left
                if (w <= 0.75f) return
                val lR = leftR.coerceAtMost(w * 0.5f)
                val rR = rightR.coerceAtMost(w * 0.5f)
                trackPath.reset()
                trackPath.addRoundRect(
                    RoundRect(
                        rect = Rect(left, trackTop, right, trackBottom),
                        topLeft = CornerRadius(lR, lR),
                        bottomLeft = CornerRadius(lR, lR),
                        topRight = CornerRadius(rR, rR),
                        bottomRight = CornerRadius(rR, rR)
                    )
                )
                if (brush != null) {
                    drawPath(path = trackPath, brush = brush, alpha = alpha)
                } else if (color != null) {
                    drawPath(path = trackPath, color = color, alpha = alpha)
                }
            }

            val inactiveColor = palette.SurfaceHighest
            val activeColor = palette.Accent

            if (spectrumColors != null && spectrumColors.size >= 2) {
                val spectrumBrush = Brush.horizontalGradient(
                    colors = spectrumColors,
                    startX = trackStart,
                    endX = trackEnd
                )
                drawTrackSegment(
                    left = trackStart,
                    right = gapLeft,
                    leftR = outerR,
                    rightR = innerR,
                    brush = spectrumBrush,
                    alpha = 0.86f
                )
                drawTrackSegment(
                    left = gapRight,
                    right = trackEnd,
                    leftR = innerR,
                    rightR = outerR,
                    brush = spectrumBrush,
                    alpha = 0.86f
                )
            } else if (centerZero) {
                drawTrackSegment(
                    left = trackStart,
                    right = gapLeft,
                    leftR = outerR,
                    rightR = innerR,
                    color = inactiveColor
                )
                drawTrackSegment(
                    left = gapRight,
                    right = trackEnd,
                    leftR = innerR,
                    rightR = outerR,
                    color = inactiveColor
                )

                if (thumbX > centerX + 0.5f && gapLeft > centerX) {
                    drawTrackSegment(
                        left = centerX,
                        right = gapLeft,
                        leftR = 2.dp.toPx(),
                        rightR = innerR,
                        color = activeColor
                    )
                } else if (thumbX < centerX - 0.5f && gapRight < centerX) {
                    drawTrackSegment(
                        left = gapRight,
                        right = centerX,
                        leftR = innerR,
                        rightR = 2.dp.toPx(),
                        color = activeColor
                    )
                }

                val dotR = 2.dp.toPx()
                if (gapLeft - trackStart > 10.dp.toPx()) {
                    drawCircle(
                        color = palette.SliderDotSubtle,
                        radius = dotR,
                        center = Offset(trackStart + outerR, centerY)
                    )
                }
                if (trackEnd - gapRight > 10.dp.toPx()) {
                    drawCircle(
                        color = palette.SliderDotSubtle,
                        radius = dotR,
                        center = Offset(trackEnd - outerR, centerY)
                    )
                }
            } else {
                drawTrackSegment(
                    left = trackStart,
                    right = gapLeft,
                    leftR = outerR,
                    rightR = innerR,
                    color = activeColor
                )
                drawTrackSegment(
                    left = gapRight,
                    right = trackEnd,
                    leftR = innerR,
                    rightR = outerR,
                    color = inactiveColor
                )
                if (trackEnd - gapRight > 10.dp.toPx()) {
                    drawCircle(
                        color = palette.SliderDot,
                        radius = 2.dp.toPx(),
                        center = Offset(trackEnd - outerR, centerY)
                    )
                }
            }

            if (centerZero && abs(thumbX - centerX) > hW + gap + 3.dp.toPx()) {
                drawCircle(
                    color = if (spectrumColors != null) palette.OnAccent.copy(alpha = 0.80f) else palette.LabelPrimary.copy(alpha = 0.72f),
                    radius = 2.dp.toPx(),
                    center = Offset(centerX, centerY)
                )
            }

            val handleColor = if (spectrumColors != null) palette.LabelPrimary else palette.Accent
            val handleTop = centerY - hH * 0.5f
            val handleCorner = CornerRadius(hW * 0.5f, hW * 0.5f)
            drawRoundRect(
                color = palette.HandleShadow,
                topLeft = Offset(thumbX - hW * 0.5f - 1.dp.toPx(), handleTop - 1.dp.toPx()),
                size = Size(hW + 2.dp.toPx(), hH + 2.dp.toPx()),
                cornerRadius = CornerRadius(hW * 0.5f + 1.dp.toPx(), hW * 0.5f + 1.dp.toPx())
            )
            drawRoundRect(
                color = handleColor,
                topLeft = Offset(thumbX - hW * 0.5f, handleTop),
                size = Size(hW, hH),
                cornerRadius = handleCorner
            )
        }
    }
}
