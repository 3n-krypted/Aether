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
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosActionRow
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosValueRow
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

    IosModalSheet(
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
            ShizukuState.Unavailable -> AetherColors.LabelTertiary
        }

        IosGroupedSection {
            IosValueRow(
                label = "Status",
                value = statusText,
                trailingDotColor = statusDot
            )
            if (state is ShizukuState.Connected) {
                HairlineDivider(startIndent = true)
                IosValueRow(
                    label = "UID",
                    value = state.uidLabel
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        IosGroupedSection {
            when (state) {
                ShizukuState.Unauthorized -> {
                    IosActionRow(
                        label = "Request Permission",
                        onClick = { shizuku.requestPermission() }
                    )
                }
                ShizukuState.Unavailable, ShizukuState.Connecting -> {
                    IosActionRow(
                        label = "Reconnect",
                        onClick = { shizuku.refreshStatus(showToastOnCheck = true) }
                    )
                }
                is ShizukuState.Connected -> {
                    IosActionRow(
                        label = if (runningSetup) "Running…" else "Self-Setup",
                        enabled = !runningSetup,
                        onClick = {
                            scope.launch {
                                runningSetup = true
                                setupReport = shizuku.runSelfSetup()
                                runningSetup = false
                            }
                        }
                    )
                    HairlineDivider(startIndent = true)
                    IosActionRow(
                        label = "Reconnect",
                        labelColor = AetherColors.LabelPrimary,
                        onClick = { shizuku.bindUserService() }
                    )
                }
            }
        }

        val report = setupReport
        if (report != null) {
            Spacer(modifier = Modifier.height(14.dp))
            IosGroupedSection {
                IosValueRow(
                    label = "Battery Whitelist",
                    value = if (report.batteryWhitelistOk) "Active" else "Failed",
                    trailingDotColor = if (report.batteryWhitelistOk) AetherColors.Green else AetherColors.Red
                )
                HairlineDivider(startIndent = true)
                IosValueRow(
                    label = "AppOps",
                    value = if (report.appOpsOk) "Active" else "Failed",
                    trailingDotColor = if (report.appOpsOk) AetherColors.Green else AetherColors.Red
                )
            }
        }
    }
}
