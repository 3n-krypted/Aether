package dev.aether.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.aether.app.update.ReleaseInfo
import dev.aether.app.update.UpdateUiState
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosPillButton
import dev.aether.core.designsystem.components.IosValueRow
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.tactileClick
import java.util.Locale

@Composable
fun UpdateAvailableSheet(
    visible: Boolean,
    state: UpdateUiState,
    currentVersionName: String,
    isShizukuConnected: Boolean,
    onUpdate: (ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onLater: () -> Unit,
    onSkipVersion: () -> Unit = onLater
) {
    val activeRelease = when (state) {
        is UpdateUiState.Available -> state.release
        is UpdateUiState.Downloading -> state.release
        is UpdateUiState.Verifying -> state.release
        is UpdateUiState.Installing -> state.release
        is UpdateUiState.Error -> state.release
        else -> null
    }
    var cachedRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    if (activeRelease != null) {
        cachedRelease = activeRelease
    }
    val release = activeRelease ?: cachedRelease

    val isDownloading = state is UpdateUiState.Downloading
    val isVerifying = state is UpdateUiState.Verifying
    val isInstalling = state is UpdateUiState.Installing
    val isBusy = isDownloading || isVerifying || isInstalling

    val errorMessage = when (state) {
        is UpdateUiState.Available -> state.errorMessage
        is UpdateUiState.Error -> state.message
        else -> null
    }
    val hasCachedApk = state is UpdateUiState.Available && !state.cachedApkPath.isNullOrBlank()

    IosModalSheet(
        visible = visible && release != null,
        title = "Update Available",
        onDismiss = {
            if (!isBusy) onLater()
        }
    ) {
        if (release != null) {
            IosGroupedSection {
                IosValueRow(
                    label = "Version",
                    value = "v${currentVersionName.removePrefix("v")} → ${release.tagName}",
                    valueColor = AetherColors.LabelPrimary
                )
                HairlineDivider(startIndent = true)
                IosValueRow(
                    label = "Install Mode",
                    value = if (isShizukuConnected) "Shizuku Auto-Install" else "Android Installer",
                    valueColor = if (isShizukuConnected) AetherColors.Green else AetherColors.LabelSecondary,
                    trailingDotColor = if (isShizukuConnected) AetherColors.Green else AetherColors.LabelTertiary
                )
                if (release.apkSizeBytes > 0L) {
                    HairlineDivider(startIndent = true)
                    IosValueRow(
                        label = "Size",
                        value = formatMegabytes(release.apkSizeBytes)
                    )
                }
            }

            if (release.changelog.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                IosGroupedSection(title = "What's New") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp, max = 180.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        BasicText(
                            text = release.changelog,
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.LabelPrimary.copy(alpha = 0.88f)
                            )
                        )
                    }
                }
            }

            if (isDownloading || isVerifying || isInstalling || !errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                IosGroupedSection {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (state) {
                            is UpdateUiState.Downloading -> {
                                val animatedProgress by animateFloatAsState(
                                    targetValue = state.progress.coerceIn(0f, 1f),
                                    animationSpec = AetherMotion.expressiveEffectsSpring(),
                                    label = "otaDownloadProgress"
                                )
                                val percent = (state.progress * 100f).toInt().coerceIn(0, 100)
                                val sizeLabel = if (state.totalBytes > 0L) {
                                    "${formatMegabytes(state.bytesDownloaded)} / ${formatMegabytes(state.totalBytes)}"
                                } else {
                                    formatMegabytes(state.bytesDownloaded)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BasicText(
                                        text = "Downloading… $percent%",
                                        style = AetherTypography.BodyMedium
                                    )
                                    BasicText(
                                        text = sizeLabel,
                                        style = AetherTypography.Caption
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(CircleShape)
                                        .background(AetherColors.SurfaceTertiary)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(animatedProgress.coerceAtLeast(0.02f))
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(AetherColors.Accent)
                                    )
                                }
                            }

                            is UpdateUiState.Verifying -> {
                                BasicText(
                                    text = "Verifying SHA-256 checksum…",
                                    style = AetherTypography.BodyMedium
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(CircleShape)
                                        .background(AetherColors.Accent.copy(alpha = 0.72f))
                                )
                            }

                            is UpdateUiState.Installing -> {
                                BasicText(
                                    text = if (state.viaShizuku) {
                                        "Installing silently via Shizuku…"
                                    } else {
                                        "Opening Android installer…"
                                    },
                                    style = AetherTypography.BodyMedium.copy(
                                        color = if (state.viaShizuku) AetherColors.Green else AetherColors.LabelPrimary
                                    )
                                )
                            }

                            else -> {
                                if (!errorMessage.isNullOrBlank()) {
                                    val isPermissionHint = state is UpdateUiState.Available &&
                                        state.needsUnknownSourcesPermission
                                    BasicText(
                                        text = errorMessage,
                                        style = AetherTypography.Caption.copy(
                                            color = if (isPermissionHint) AetherColors.Orange else AetherColors.Red
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IosPillButton(
                    label = if (isDownloading) "Cancel" else "Later",
                    containerColor = AetherColors.SurfaceTertiary,
                    contentColor = AetherColors.LabelPrimary,
                    enabled = !isVerifying && !isInstalling,
                    onClick = {
                        if (isDownloading) onCancelDownload() else onLater()
                    },
                    modifier = Modifier.weight(1f)
                )
                IosPillButton(
                    label = when {
                        isDownloading -> "Downloading…"
                        isVerifying -> "Verifying…"
                        isInstalling -> "Installing…"
                        hasCachedApk -> "Install Update"
                        else -> "Update"
                    },
                    containerColor = AetherColors.Accent,
                    contentColor = AetherColors.OnAccent,
                    enabled = !isBusy,
                    onClick = { onUpdate(release) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (!isBusy) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = "Skip this version",
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary),
                        modifier = Modifier
                            .clip(CircleShape)
                            .tactileClick(pressedScale = 0.96f, onClick = onSkipVersion)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
