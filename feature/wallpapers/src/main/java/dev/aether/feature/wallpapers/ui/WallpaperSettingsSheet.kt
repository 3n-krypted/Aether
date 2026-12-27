package dev.aether.feature.wallpapers.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherConnectedRow
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherToggleRow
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
    AetherModalSheet(
        visible = visible,
        title = "Wallpaper",
        onDismiss = onDismiss
    ) {
        AetherSection {
            AetherActionRow(
                label = "Color adjustments",
                trailingText = if (adjustments.isDefault) "Default" else "Edited",
                showChevron = true,
                onClick = onOpenAdjustments
            )
            AetherDivider(startIndent = true)
            AetherConnectedRow(
                label = "Scale",
                options = listOf(ScaleMode.CROP to "Crop", ScaleMode.FIT to "Fit"),
                selected = config.scaleMode,
                onSelect = onScaleModeChange
            )
            if (mediaType == WallpaperType.VIDEO) {
                AetherDivider(startIndent = true)
                AetherToggleRow(
                    label = "Mute",
                    checked = config.muted,
                    onCheckedChange = onMutedChange
                )
                AetherDivider(startIndent = true)
                AetherToggleRow(
                    label = "Auto-pause",
                    checked = config.autoPause,
                    onCheckedChange = onAutoPauseChange
                )
                AetherDivider(startIndent = true)
                AetherToggleRow(
                    label = "Pause playback",
                    checked = config.manuallyPaused,
                    onCheckedChange = onManualPauseChange
                )
            }
        }

        if (mediaType == WallpaperType.VIDEO) {
            Spacer(modifier = Modifier.height(14.dp))
            AetherSection {
                AetherActionRow(
                    label = "Add Control Center tile",
                    labelColor = AetherColors.Accent,
                    onClick = onAddControlCenterTile
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        AetherSection {
            AetherActionRow(
                label = "Delete",
                labelColor = AetherColors.Red,
                onClick = onDelete
            )
        }
    }
}
