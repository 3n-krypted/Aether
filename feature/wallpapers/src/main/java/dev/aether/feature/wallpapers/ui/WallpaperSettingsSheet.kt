package dev.aether.feature.wallpapers.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosActionRow
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosSegmentedRow
import dev.aether.core.designsystem.components.IosToggleRow
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.feature.wallpapers.model.ScaleMode
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import dev.aether.feature.wallpapers.model.WallpaperConfig
import dev.aether.feature.wallpapers.model.WallpaperType

@Composable
fun WallpaperSettingsSheet(
    visible: Boolean,
    mediaType: WallpaperType,
    config: WallpaperConfig,
    adjustments: WallpaperAdjustments,
    onOpenAdjustments: () -> Unit,
    onScaleModeChange: (ScaleMode) -> Unit,
    onMutedChange: (Boolean) -> Unit,
    onAutoPauseChange: (Boolean) -> Unit,
    onManualPauseChange: (Boolean) -> Unit,
    onAddControlCenterTile: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    IosModalSheet(
        visible = visible,
        title = "Wallpaper",
        onDismiss = onDismiss
    ) {
        IosGroupedSection {
            IosActionRow(
                label = "Color Adjustments",
                labelColor = AetherColors.LabelPrimary,
                trailingText = if (adjustments.isDefault) "Default" else "Edited",
                showChevron = true,
                onClick = onOpenAdjustments
            )
            HairlineDivider(startIndent = true)
            IosSegmentedRow(
                label = "Scale",
                options = listOf(ScaleMode.CROP to "Crop", ScaleMode.FIT to "Fit"),
                selected = config.scaleMode,
                onSelect = onScaleModeChange
            )
            if (mediaType == WallpaperType.VIDEO) {
                HairlineDivider(startIndent = true)
                IosToggleRow(
                    label = "Mute",
                    checked = config.muted,
                    onCheckedChange = onMutedChange
                )
                HairlineDivider(startIndent = true)
                IosToggleRow(
                    label = "Auto-Pause",
                    checked = config.autoPause,
                    onCheckedChange = onAutoPauseChange
                )
                HairlineDivider(startIndent = true)
                IosToggleRow(
                    label = "Pause Playback",
                    checked = config.manuallyPaused,
                    onCheckedChange = onManualPauseChange
                )
            }
        }

        if (mediaType == WallpaperType.VIDEO) {
            Spacer(modifier = Modifier.height(14.dp))
            IosGroupedSection {
                IosActionRow(
                    label = "Add Control Center Tile",
                    labelColor = AetherColors.Accent,
                    onClick = onAddControlCenterTile
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        IosGroupedSection {
            IosActionRow(
                label = "Delete",
                labelColor = AetherColors.Red,
                onClick = onDelete
            )
        }
    }
}
