package dev.aether.feature.widgets.ui

import android.os.Build
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosActionRow
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosToggleRow
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.feature.widgets.model.WidgetEngineConfig

@Composable
fun WidgetEngineSheet(
    visible: Boolean,
    config: WidgetEngineConfig,
    mediaAccessEnabled: Boolean,
    exactAlarmEnabled: Boolean = true,
    onLiveTickChange: (Boolean) -> Unit,
    onTapAnimationsChange: (Boolean) -> Unit = {},
    onOpenExactAlarm: () -> Unit = {},
    onOpenMediaAccess: () -> Unit,
    onOpenAutostart: () -> Unit,
    onCreateNewWidget: () -> Unit = {},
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
            IosToggleRow(
                label = "Tap Animations",
                checked = config.tapAnimationsEnabled,
                onCheckedChange = onTapAnimationsChange
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Exact Clock Alarm",
                    labelColor = AetherColors.LabelPrimary,
                    trailingText = if (exactAlarmEnabled) "Enabled" else "Enable",
                    showChevron = true,
                    onClick = onOpenExactAlarm
                )
            }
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

        IosGroupedSection(title = "Import Tools") {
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

@Composable
fun NotificationAccessGuideSheet(
    visible: Boolean,
    mediaAccessEnabled: Boolean,
    onOpenAppInfo: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val showRestrictedStep = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !mediaAccessEnabled

    IosModalSheet(
        visible = visible,
        title = "Notification Access",
        onDismiss = onDismiss
    ) {
        BasicText(
            text = "Used only for Now Playing controls, album art, and notif_* widget tokens.",
            style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (showRestrictedStep) {
            IosGroupedSection(title = "1. Allow Restricted Settings") {
                BasicText(
                    text = "If Aether is grayed out, tap ⋮ (top right) → Allow restricted settings.",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Open App Info",
                    labelColor = AetherColors.Accent,
                    showChevron = true,
                    onClick = onOpenAppInfo
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }

        IosGroupedSection(
            title = if (showRestrictedStep) "2. Enable Notification Access" else "Enable Notification Access"
        ) {
            if (!mediaAccessEnabled) {
                BasicText(
                    text = "Select Aether, wait for the system prompt, then tap OK.",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
                HairlineDivider(startIndent = true)
            }
            IosActionRow(
                label = "Open Notification Access",
                labelColor = if (mediaAccessEnabled) AetherColors.LabelPrimary else AetherColors.Accent,
                trailingText = if (mediaAccessEnabled) "Enabled" else null,
                showChevron = true,
                onClick = onOpenNotificationAccess
            )
        }
    }
}
