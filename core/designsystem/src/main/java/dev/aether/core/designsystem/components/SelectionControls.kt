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
import androidx.compose.ui.text.font.FontWeight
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
        targetValue = if (selected) AetherColors.Accent else Color(0x80000000),
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "checkBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) AetherColors.Accent else Color(0xCCF4F3EF),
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(54.dp)
                .padding(horizontal = 16.dp)
        ) {
            BasicText(
                text = if (allSelected) "Deselect All" else "Select All",
                style = AetherTypography.Caption.copy(
                    color = AetherColors.Accent,
                    fontWeight = FontWeight.Bold
                ),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clip(CircleShape)
                    .background(AetherColors.SurfaceSecondary)
                    .tactileClick(onClick = onToggleSelectAll)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
            BasicText(
                text = "$selectedCount Selected",
                style = AetherTypography.NavTitle,
                modifier = Modifier.align(Alignment.Center)
            )
            BasicText(
                text = "Done",
                style = AetherTypography.Caption.copy(
                    color = AetherColors.OnAccent,
                    fontWeight = FontWeight.Bold
                ),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clip(CircleShape)
                    .background(AetherColors.Accent)
                    .tactileClick(onClick = onDone)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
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
        color = Color(0xF517171B),
        border = BorderStroke(1.dp, AetherColors.Hairline),
        shadowElevation = 14.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicText(
                text = if (selectedCount == 0) "Tap items to select" else "$selectedCount selected",
                style = AetherTypography.BodyMedium.copy(
                    color = if (enabled) AetherColors.LabelPrimary else AetherColors.LabelSecondary
                )
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (enabled) AetherColors.Red else AetherColors.SurfaceTertiary)
                    .tactileClick(enabled = enabled, onClick = onDelete)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AetherIcon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    tint = if (enabled) Color(0xFF1A0808) else AetherColors.LabelTertiary,
                    modifier = Modifier.size(17.dp)
                )
                BasicText(
                    text = if (enabled) "Delete ($selectedCount)" else "Delete",
                    style = AetherTypography.Caption.copy(
                        color = if (enabled) Color(0xFF1A0808) else AetherColors.LabelTertiary,
                        fontWeight = FontWeight.Bold
                    )
                )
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
