package dev.aether.feature.widgets.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherConnectedRow
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherToggleRow
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetUpdateMode
import dev.aether.feature.widgets.provider.WidgetLiveSnapshot

@Composable
fun WidgetEngineSheet(
    visible: Boolean,
    config: WidgetEngineConfig,
    mediaAccessEnabled: Boolean,
    exactAlarmEnabled: Boolean = true,
    liveState: WidgetLiveSnapshot = WidgetLiveSnapshot(),
    hasActiveWidgets: Boolean = false,
    onUpdateModeChange: (WidgetUpdateMode) -> Unit = {},
    onPauseOnBatterySaverChange: (Boolean) -> Unit = {},
    onPauseInAppsChange: (Boolean) -> Unit = {},
    onTapAnimationsChange: (Boolean) -> Unit = {},
    onOpenExactAlarm: () -> Unit = {},
    onOpenMediaAccess: () -> Unit,
    onOpenAutostart: () -> Unit,
    onRefreshAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AetherModalSheet(
        visible = visible,
        title = "Widget settings",
        onDismiss = onDismiss
    ) {
        AetherSection(title = "Sync & permissions") {
            val mode = config.effectiveUpdateMode
            AetherConnectedRow(
                label = "Update mode",
                options = WidgetUpdateMode.entries.map { it to it.label },
                selected = mode,
                onSelect = onUpdateModeChange
            )
            val signalLabel = liveState.signalSource.shortLabel
            val (statusText, statusDot) = when (mode) {
                WidgetUpdateMode.OFF ->
                    "Manual refresh and 15-min fallback only" to null
                WidgetUpdateMode.STANDARD -> if (config.pauseInApps) {
                    "1-min clock + instant events · $signalLabel" to null
                } else {
                    "1-min clock + instant system events (battery, toggles, media, calendar)" to null
                }
                WidgetUpdateMode.REAL_TIME -> when {
                    !hasActiveWidgets ->
                        "Pin a widget to start live updates" to AetherColors.Outline
                    liveState.isStartRestricted ->
                        "Background start restricted — allow Background autostart" to AetherColors.Orange
                    liveState.isPausedBatterySaver ->
                        "Paused by Battery Saver (Standard events active)" to AetherColors.Orange
                    config.pauseInApps && liveState.isPausedInApp ->
                        "Paused while using apps · $signalLabel" to AetherColors.Outline
                    liveState.isRunning ->
                        if (config.pauseInApps) {
                            "Active · 1s clock & live vitals · $signalLabel" to AetherColors.Green
                        } else {
                            "Active · 1s clock & live vitals (pauses when screen is off)" to AetherColors.Green
                        }
                    else ->
                        "Starting live engine…" to AetherColors.Outline
                }
            }
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (statusDot != null) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDot)
                    )
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = mode != WidgetUpdateMode.OFF) {
                androidx.compose.foundation.layout.Column {
                    AetherDivider(startIndent = true)
                    AetherToggleRow(
                        label = "Pause in apps",
                        subtitle = "Uses wallpaper/Shizuku signal; flushes when you return home",
                        checked = config.pauseInApps,
                        onCheckedChange = onPauseInAppsChange
                    )
                }
            }
            AnimatedVisibility(visible = mode == WidgetUpdateMode.REAL_TIME) {
                androidx.compose.foundation.layout.Column {
                    AetherDivider(startIndent = true)
                    AetherToggleRow(
                        label = "Pause on Battery Saver",
                        subtitle = "Uses Standard events while Battery Saver is on",
                        checked = config.pauseLiveOnBatterySaver,
                        onCheckedChange = onPauseOnBatterySaverChange
                    )
                }
            }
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
