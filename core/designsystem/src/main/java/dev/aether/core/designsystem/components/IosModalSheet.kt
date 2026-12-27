package dev.aether.core.designsystem.components

import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberReducedMotion
import dev.aether.core.designsystem.theme.tactileClick
import kotlinx.coroutines.launch

object AetherModalSheetState {
    var activeSheetCount by mutableIntStateOf(0)
        internal set

    val isAnySheetOpen: Boolean
        get() = activeSheetCount > 0
}

@Composable
fun IosModalSheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val progress = remember { Animatable(0f, visibilityThreshold = 0.0002f) }
    val dragOffsetY = remember { Animatable(0f) }
    var mounted by remember { mutableStateOf(false) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var displayTitle by remember { mutableStateOf(title) }
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()

    if (visible && title.isNotBlank()) {
        displayTitle = title
    }

    LaunchedEffect(visible, reducedMotion) {
        if (visible) {
            if (!mounted) {
                dragOffsetY.snapTo(0f)
                progress.snapTo(0f)
                mounted = true
            } else {
                if (reducedMotion) {
                    dragOffsetY.snapTo(0f)
                } else {
                    launch {
                        dragOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 520f
                            )
                        )
                    }
                }
            }
            if (reducedMotion) {
                progress.snapTo(1f)
            } else {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 460f,
                        visibilityThreshold = 0.0002f
                    )
                )
            }
        } else if (mounted) {
            if (reducedMotion) {
                progress.snapTo(0f)
            } else {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 190,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            dragOffsetY.snapTo(0f)
            mounted = false
        }
    }

    if (!visible && !mounted) return

    DisposableEffect(Unit) {
        AetherModalSheetState.activeSheetCount++
        onDispose {
            AetherModalSheetState.activeSheetCount =
                (AetherModalSheetState.activeSheetCount - 1).coerceAtLeast(0)
        }
    }

    Dialog(
        onDismissRequest = { if (visible) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Disable Android Dialog's static FLAG_DIM_BEHIND & system window fade so only
        // Compose's synchronized GPU scrim renders (prevents double-dim snap on dismiss).
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                w.setDimAmount(0f)
                w.setWindowAnimations(0)
                val curMode = w.attributes.softInputMode
                if ((curMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST) != WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) {
                    val stateBits = curMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE
                    @Suppress("DEPRECATION")
                    w.setSoftInputMode(stateBits or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                }
            }
        }

        val density = LocalDensity.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val imeInsets = WindowInsets.ime
        val bottomInsets = WindowInsets.navigationBars.union(imeInsets)
        val isImeVisible = imeInsets.getBottom(density) > 0

        LaunchedEffect(visible) {
            if (!visible && imeInsets.getBottom(density) > 0) {
                keyboardController?.hide()
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val h = sheetHeightPx.coerceAtLeast(1f)
                        val dragFade = (1f - (dragOffsetY.value / (h * 1.15f))).coerceIn(0f, 1f)
                        alpha = (progress.value * dragFade).coerceIn(0f, 1f)
                    }
                    .background(AetherColors.Scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = visible,
                        onClick = onDismiss
                    )
            )

            val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 12.dp)
                    .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                    .draggable(
                        orientation = Orientation.Vertical,
                        enabled = visible,
                        state = rememberDraggableState { delta ->
                            scope.launch {
                                dragOffsetY.snapTo((dragOffsetY.value + delta).coerceAtLeast(0f))
                            }
                        },
                        onDragStopped = { velocity ->
                            if (dragOffsetY.value > 170f || velocity > 850f) {
                                onDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = 520f
                                        )
                                    )
                                }
                            }
                        }
                    )
                    .graphicsLayer {
                        val h = size.height.coerceAtLeast(1f)
                        val baseSlideY = (1f - progress.value) * h
                        translationY = (baseSlideY + dragOffsetY.value).coerceAtLeast(0f)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = shape,
                color = AetherColors.SurfaceElevated,
                border = BorderStroke(0.5.dp, AetherColors.Hairline),
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(bottomInsets)
                        .padding(horizontal = 20.dp)
                        .padding(
                            top = if (isImeVisible) 10.dp else 12.dp,
                            bottom = if (isImeVisible) 12.dp else 24.dp
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(AetherColors.LabelTertiary)
                    )
                    Spacer(modifier = Modifier.height(if (isImeVisible) 4.dp else 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BasicText(
                            text = displayTitle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            style = AetherTypography.NavTitle.copy(fontSize = 20.sp, lineHeight = 25.sp)
                        )
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Close"
                                }
                                .tactileClick(enabled = visible, onClick = onDismiss),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(AetherColors.SurfaceSecondary),
                                contentAlignment = Alignment.Center
                            ) {
                                AetherIcon(
                                    imageVector = Icons.Rounded.Close,
                                    tint = AetherColors.LabelSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(if (isImeVisible) 8.dp else 12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        content = content
                    )
                }
            }
        }
    }
}
