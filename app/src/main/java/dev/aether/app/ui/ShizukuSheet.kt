package dev.aether.app.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherValueRow
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.shizuku.SelfSetupReport
import dev.aether.core.shizuku.ShizukuBridge
import dev.aether.core.shizuku.ShizukuState
import kotlinx.coroutines.launch

@Composable
fun ShizukuSheet(
    visible: Boolean,
    state: ShizukuState,
    shizuku: ShizukuBridge,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var runningSetup by remember { mutableStateOf(false) }
    var setupReport by remember { mutableStateOf<SelfSetupReport?>(null) }

    AetherModalSheet(
        visible = visible,
        title = "Shizuku",
        onDismiss = onDismiss
    ) {
        val statusText = when (state) {
            is ShizukuState.Connected -> "Connected"
            ShizukuState.Connecting -> "Connecting"
            ShizukuState.Unauthorized -> "Unauthorized"
            ShizukuState.Unavailable -> "Inactive"
        }
        val statusDot = when (state) {
            is ShizukuState.Connected -> AetherColors.Green
            ShizukuState.Connecting, ShizukuState.Unauthorized -> AetherColors.Orange
            ShizukuState.Unavailable -> AetherColors.Outline
        }

        AetherSection {
            AetherValueRow(
                label = "Status",
                value = statusText,
                trailingDotColor = statusDot
            )
            if (state is ShizukuState.Connected) {
                AetherDivider(startIndent = true)
                AetherValueRow(
                    label = "UID",
                    value = state.uidLabel
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        AetherSection {
            when (state) {
                ShizukuState.Unauthorized -> {
                    AetherActionRow(
                        label = "Request permission",
                        labelColor = AetherColors.Accent,
                        onClick = { shizuku.requestPermission() }
                    )
                }
                ShizukuState.Unavailable, ShizukuState.Connecting -> {
                    AetherActionRow(
                        label = "Reconnect",
                        labelColor = AetherColors.Accent,
                        onClick = { shizuku.refreshStatus(showToastOnCheck = true) }
                    )
                }
                is ShizukuState.Connected -> {
                    AetherActionRow(
                        label = if (runningSetup) "Running…" else "Self-setup",
                        labelColor = AetherColors.Accent,
                        enabled = !runningSetup,
                        onClick = {
                            scope.launch {
                                runningSetup = true
                                try {
                                    setupReport = shizuku.runSelfSetup()
                                } finally {
                                    runningSetup = false
                                }
                            }
                        }
                    )
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Reconnect",
                        onClick = { shizuku.bindUserService() }
                    )
                }
            }
        }

        val report = setupReport
        if (report != null) {
            Spacer(modifier = Modifier.height(14.dp))
            AetherSection(title = "Self-setup report") {
                AetherValueRow(
                    label = "Battery whitelist",
                    value = if (report.batteryWhitelistOk) "Active" else "Failed",
                    trailingDotColor = if (report.batteryWhitelistOk) AetherColors.Green else AetherColors.Red
                )
                AetherDivider(startIndent = true)
                AetherValueRow(
                    label = "AppOps",
                    value = if (report.appOpsOk) "Active" else "Failed",
                    trailingDotColor = if (report.appOpsOk) AetherColors.Green else AetherColors.Red
                )
            }
        }
    }
}
