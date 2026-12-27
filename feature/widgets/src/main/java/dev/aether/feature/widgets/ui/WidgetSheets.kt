package dev.aether.feature.widgets.ui

import android.os.Build
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherToggleRow
import dev.aether.core.designsystem.theme.AetherColors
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
    AetherModalSheet(
        visible = visible,
        title = "Widget settings",
        onDismiss = onDismiss
    ) {
        AetherSection(title = "Widget Studio") {
            AetherActionRow(
                label = "Create new widget",
                labelColor = AetherColors.Accent,
                showChevron = true,
                onClick = onCreateNewWidget
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        AetherSection(title = "Sync & permissions") {
            AetherToggleRow(
                label = "Live 1-min clock sync",
                checked = config.liveTickEnabled,
                onCheckedChange = onLiveTickChange
            )
            AetherDivider(startIndent = true)
            AetherToggleRow(
                label = "Tap animations",
                checked = config.tapAnimationsEnabled,
                onCheckedChange = onTapAnimationsChange
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Exact clock alarm",
                    trailingText = if (exactAlarmEnabled) "Enabled" else "Enable",
                    showChevron = true,
                    onClick = onOpenExactAlarm
                )
            }
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Now Playing access",
                trailingText = if (mediaAccessEnabled) "Enabled" else "Enable",
                showChevron = true,
                onClick = onOpenMediaAccess
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Background autostart",
                showChevron = true,
                onClick = onOpenAutostart
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        AetherSection(title = "Import tools") {
            AetherActionRow(
                label = "Smart paste JSON from clipboard",
                labelColor = AetherColors.Accent,
                showChevron = true,
                onClick = onPasteJson
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Download SKILL.md",
                trailingText = "Downloads",
                onClick = onExportAiSkill
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        AetherSection {
            AetherActionRow(
                label = "Refresh all",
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

    AetherModalSheet(
        visible = visible,
        title = "Notification access",
        onDismiss = onDismiss
    ) {
        Text(
            text = "Used only for Now Playing controls, album art, and notif_* widget tokens.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (showRestrictedStep) {
            AetherSection(title = "1. Allow restricted settings") {
                Text(
                    text = "If Aether is grayed out, tap ⋮ (top right) → Allow restricted settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Open app info",
                    labelColor = AetherColors.Accent,
                    showChevron = true,
                    onClick = onOpenAppInfo
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }

        AetherSection(
            title = if (showRestrictedStep) "2. Enable notification access" else "Enable notification access"
        ) {
            if (!mediaAccessEnabled) {
                Text(
                    text = "Select Aether, wait for the system prompt, then tap OK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
                AetherDivider(startIndent = true)
            }
            AetherActionRow(
                label = "Open notification access",
                labelColor = if (mediaAccessEnabled) MaterialTheme.colorScheme.onSurface else AetherColors.Accent,
                trailingText = if (mediaAccessEnabled) "Enabled" else null,
                showChevron = true,
                onClick = onOpenNotificationAccess
            )
        }
    }
}
