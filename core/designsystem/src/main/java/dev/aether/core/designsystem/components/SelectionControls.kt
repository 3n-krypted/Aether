package dev.aether.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.tactileClick

@Composable
fun SelectionCheckBadge(
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) AetherColors.Accent else AetherColors.BadgeScrim,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "checkBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) AetherColors.Accent else AetherColors.LabelPrimary.copy(alpha = 0.80f),
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "checkBorder"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 0.96f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "checkScale"
    )

    Box(
        modifier = modifier
            .size(26.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bgColor)
            .border(1.5.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            AetherIcon(
                imageVector = Icons.Rounded.Check,
                tint = AetherColors.OnAccent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun SelectionTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AetherColors.FrostedChrome)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .heightIn(min = 54.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .tactileClick(onClick = onToggleSelectAll),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicText(
                    text = if (allSelected) "Deselect All" else "Select All",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.Caption.copy(
                        color = AetherColors.Accent,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AetherColors.SurfaceSecondary)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "$selectedCount Selected",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.NavTitle
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .tactileClick(onClick = onDone),
                contentAlignment = Alignment.CenterEnd
            ) {
                BasicText(
                    text = "Done",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.Caption.copy(
                        color = AetherColors.OnAccent,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AetherColors.Accent)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(AetherColors.Hairline)
        )
    }
}

@Composable
fun SelectionDeleteBar(
    selectedCount: Int,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val enabled = selectedCount > 0
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        shape = RoundedCornerShape(28.dp),
        color = AetherColors.FloatingChrome,
        border = BorderStroke(1.dp, AetherColors.Hairline),
        shadowElevation = 14.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BasicText(
                text = if (selectedCount == 0) "Tap items to select" else "$selectedCount selected",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                style = AetherTypography.BodyMedium.copy(
                    color = if (enabled) AetherColors.LabelPrimary else AetherColors.LabelSecondary
                )
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .tactileClick(enabled = enabled, onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (enabled) AetherColors.Red else AetherColors.SurfaceTertiary)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        tint = if (enabled) AetherColors.OnError else AetherColors.LabelTertiary,
                        modifier = Modifier.size(17.dp)
                    )
                    BasicText(
                        text = if (enabled) "Delete ($selectedCount)" else "Delete",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Caption.copy(
                            color = if (enabled) AetherColors.OnError else AetherColors.LabelTertiary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ConfirmBatchDeleteSheet(
    visible: Boolean,
    count: Int,
    singularLabel: String,
    pluralLabel: String,
    warningText: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var cachedCount by remember { mutableIntStateOf(count) }
    if (visible && count > 0) {
        cachedCount = count
    }
    val displayCount = if (count > 0) count else cachedCount
    val label = if (displayCount == 1) singularLabel else pluralLabel
    IosModalSheet(
        visible = visible && count > 0,
        title = "Delete $displayCount $label?",
        onDismiss = onDismiss
    ) {
        if (!warningText.isNullOrBlank()) {
            BasicText(
                text = warningText,
                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
        IosGroupedSection {
            IosActionRow(
                label = "Delete $displayCount $label",
                labelColor = AetherColors.Red,
                onClick = onConfirm
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Cancel",
                labelColor = AetherColors.LabelPrimary,
                onClick = onDismiss
            )
        }
    }
}
