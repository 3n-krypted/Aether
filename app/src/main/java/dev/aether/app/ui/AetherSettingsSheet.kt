package dev.aether.app.ui

import android.os.Build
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
import dev.aether.core.designsystem.components.AetherValueRow
import dev.aether.core.designsystem.theme.AetherAppearanceConfig
import dev.aether.core.designsystem.theme.AetherColorSource
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherThemeMode

@Composable
fun AetherSettingsSheet(
    visible: Boolean,
    appearance: AetherAppearanceConfig,
    shizukuStatusLabel: String,
    shizukuNeedsAttention: Boolean,
    updateStatusLabel: String,
    hasAvailableUpdate: Boolean,
    isCheckingUpdates: Boolean,
    onThemeModeChange: (AetherThemeMode) -> Unit,
    onColorSourceChange: (AetherColorSource) -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenAetherEngine: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDismiss: () -> Unit
) {
    AetherModalSheet(
        visible = visible,
        title = "Settings",
        onDismiss = onDismiss
    ) {
        AetherSection(title = "Appearance") {
            AetherConnectedRow(
                label = "Theme",
                options = AetherThemeMode.entries.map { it to it.label },
                selected = appearance.themeMode,
                onSelect = onThemeModeChange
            )
            AetherDivider(startIndent = true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AetherConnectedRow(
                    label = "Color",
                    options = AetherColorSource.entries.map { it to it.label },
                    selected = appearance.colorSource,
                    onSelect = onColorSourceChange,
                    stackVertically = true
                )
            } else {
                AetherValueRow(
                    label = "Color",
                    value = "Material Mono"
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        AetherSection(title = "System") {
            val shizukuDot = when {
                shizukuStatusLabel.equals("Connected", ignoreCase = true) -> AetherColors.Green
                shizukuNeedsAttention -> AetherColors.Orange
                else -> AetherColors.Outline
            }
            AetherActionRow(
                label = "Shizuku",
                trailingText = shizukuStatusLabel,
                trailingDotColor = shizukuDot,
                showChevron = true,
                onClick = {
                    onDismiss()
                    onOpenShizuku()
                }
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Aether Engine",
                trailingText = "Widgets & themes",
                showChevron = true,
                onClick = {
                    onDismiss()
                    onOpenAetherEngine()
                }
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = when {
                    isCheckingUpdates -> "Checking for updates…"
                    hasAvailableUpdate -> "Update available"
                    else -> "App updates"
                },
                labelColor = if (hasAvailableUpdate) AetherColors.Accent else AetherColors.LabelPrimary,
                trailingText = updateStatusLabel.ifBlank { null },
                trailingDotColor = if (hasAvailableUpdate) AetherColors.Accent else null,
                showChevron = !isCheckingUpdates,
                enabled = !isCheckingUpdates,
                onClick = {
                    onDismiss()
                    onCheckForUpdates()
                }
            )
        }
    }
}
