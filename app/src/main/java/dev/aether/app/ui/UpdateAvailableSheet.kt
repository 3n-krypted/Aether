package dev.aether.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aether.app.update.ReleaseInfo
import dev.aether.app.update.UpdateUiState
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherValueRow
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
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

    AetherModalSheet(
        visible = visible && release != null,
        title = "Update available",
        dismissible = !isBusy,
        onDismiss = {
            if (!isBusy) onLater()
        }
    ) {
        if (release != null) {
            AetherSection {
                AetherValueRow(
                    label = "Version",
                    value = "v${currentVersionName.removePrefix("v")} → ${release.tagName}",
                    valueColor = MaterialTheme.colorScheme.onSurface
                )
                AetherDivider(startIndent = true)
                AetherValueRow(
                    label = "Install mode",
                    value = if (isShizukuConnected) "Shizuku auto-install" else "Android installer",
                    valueColor = if (isShizukuConnected) AetherColors.Green else MaterialTheme.colorScheme.onSurfaceVariant,
                    trailingDotColor = if (isShizukuConnected) AetherColors.Green else MaterialTheme.colorScheme.outline
                )
                if (release.apkSizeBytes > 0L) {
                    AetherDivider(startIndent = true)
                    AetherValueRow(
                        label = "Size",
                        value = formatMegabytes(release.apkSizeBytes)
                    )
                }
            }

            if (release.changelog.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                AetherSection(title = "What's new") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp, max = 180.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = release.changelog,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (isDownloading || isVerifying || isInstalling || !errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                AetherSection {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (state) {
                            is UpdateUiState.Downloading -> {
                                val animatedProgress by animateFloatAsState(
                                    targetValue = state.progress.coerceIn(0f, 1f),
                                    animationSpec = AetherMotion.defaultEffectsSpring(),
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
                                    Text(
                                        text = "Downloading… $percent%",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = sizeLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            is UpdateUiState.Verifying -> {
                                Text(
                                    text = "Verifying SHA-256 checksum…",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            is UpdateUiState.Installing -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                    Text(
                                        text = if (state.viaShizuku) {
                                            "Installing silently via Shizuku…"
                                        } else {
                                            "Opening Android installer…"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (state.viaShizuku) AetherColors.Green else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            else -> {
                                if (!errorMessage.isNullOrBlank()) {
                                    val isPermissionHint = state is UpdateUiState.Available &&
                                        state.needsUnknownSourcesPermission
                                    Text(
                                        text = errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isPermissionHint) AetherColors.Orange else MaterialTheme.colorScheme.error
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
                AetherButton(
                    label = if (isDownloading) "Cancel" else "Later",
                    style = AetherButtonStyle.TONAL,
                    enabled = !isVerifying && !isInstalling,
                    onClick = {
                        if (isDownloading) onCancelDownload() else onLater()
                    },
                    modifier = Modifier.weight(1f)
                )
                AetherButton(
                    label = when {
                        isDownloading -> "Downloading…"
                        isVerifying -> "Verifying…"
                        isInstalling -> "Installing…"
                        hasCachedApk -> "Install update"
                        else -> "Update"
                    },
                    style = AetherButtonStyle.FILLED,
                    enabled = !isBusy,
                    onClick = { onUpdate(release) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (!isBusy) {
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(
                        onClick = onSkipVersion,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Skip this version",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
