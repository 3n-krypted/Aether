package dev.aether.feature.widgets.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosActionRow
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosToggleRow
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.feature.widgets.model.WidgetEngineConfig

@Composable
fun WidgetEngineSheet(
    visible: Boolean,
    config: WidgetEngineConfig,
    mediaAccessEnabled: Boolean,
    aiConfigured: Boolean = false,
    onLiveTickChange: (Boolean) -> Unit,
    onOpenMediaAccess: () -> Unit,
    onOpenAutostart: () -> Unit,
    onCreateNewWidget: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onExportAiSkill: () -> Unit,
    onPasteJson: () -> Unit,
    onRefreshAll: () -> Unit,
    onDismiss: () -> Unit
) {
    IosModalSheet(
        visible = visible,
        title = "Widgets",
        onDismiss = onDismiss
    ) {
        IosGroupedSection(title = "Widget Studio") {
            IosActionRow(
                label = "Create New Widget",
                labelColor = AetherColors.Accent,
                showChevron = true,
                onClick = onCreateNewWidget
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        IosGroupedSection(title = "Sync & Permissions") {
            IosToggleRow(
                label = "Live 1-Min Clock Sync",
                checked = config.liveTickEnabled,
                onCheckedChange = onLiveTickChange
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Now Playing Access",
                labelColor = AetherColors.LabelPrimary,
                trailingText = if (mediaAccessEnabled) "Enabled" else "Enable",
                showChevron = true,
                onClick = onOpenMediaAccess
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Background Autostart",
                labelColor = AetherColors.LabelPrimary,
                showChevron = true,
                onClick = onOpenAutostart
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        IosGroupedSection(title = "AI & Import Tools") {
            IosActionRow(
                label = "Google AI Studio Key",
                labelColor = AetherColors.LabelPrimary,
                trailingText = if (aiConfigured) "Connected" else "Set up",
                showChevron = true,
                onClick = onOpenAiSettings
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Smart Paste JSON from Clipboard",
                labelColor = AetherColors.Accent,
                onClick = onPasteJson
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Download SKILL.md",
                labelColor = AetherColors.LabelPrimary,
                trailingText = "Downloads",
                onClick = onExportAiSkill
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        IosGroupedSection {
            IosActionRow(
                label = "Refresh All",
                onClick = onRefreshAll
            )
        }
    }
}
