package dev.aether.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.rememberReducedMotion
import kotlinx.coroutines.CancellationException

object AetherModalSheetState {
    var activeSheetCount by mutableIntStateOf(0)
        internal set

    val isAnySheetOpen: Boolean
        get() = activeSheetCount > 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AetherModalSheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val latestVisible by rememberUpdatedState(visible)
    var isMounted by remember { mutableStateOf(visible) }
    var cachedTitle by remember { mutableStateOf(title) }
    if (visible) {
        isMounted = true
        if (title.isNotBlank()) {
            cachedTitle = title
        }
    }
    if (!isMounted) return

    DisposableEffect(Unit) {
        AetherModalSheetState.activeSheetCount++
        onDispose {
            AetherModalSheetState.activeSheetCount =
                (AetherModalSheetState.activeSheetCount - 1).coerceAtLeast(0)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var hasShownOnce by remember { mutableStateOf(false) }

    LaunchedEffect(visible, reducedMotion) {
        if (visible) {
            if (hasShownOnce && sheetState.targetValue != SheetValue.Expanded) {
                runCatching { sheetState.show() }
            }
            hasShownOnce = true
        } else {
            if (!reducedMotion) {
                try {
                    if (sheetState.currentValue != SheetValue.Hidden ||
                        sheetState.targetValue != SheetValue.Hidden
                    ) {
                        sheetState.hide()
                    }
                } catch (ce: CancellationException) {
                    if (latestVisible) throw ce
                } catch (_: Throwable) {
                    // Always finish unmounting even if the underlying dialog window already closed.
                }
            }
            if (!latestVisible) {
                isMounted = false
            }
        }
    }

    val displayTitle = if (visible && title.isNotBlank()) title else cachedTitle

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 640.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        // Compose BOM 2025.12.01 (Material 3 1.4.0) applies contentWindowInsets inside Surface's
        // outer Column and consumes them. Restricting to Bottom safeDrawing unions navigationBars,
        // ime, and bottom cutout with zero double bottom padding and no bogus status-bar gap on short sheets.
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                content = content
            )
        }
    }
}
