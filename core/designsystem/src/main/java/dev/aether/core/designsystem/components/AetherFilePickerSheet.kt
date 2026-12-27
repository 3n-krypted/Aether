package dev.aether.core.designsystem.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AetherPickerFileItem(
    val name: String,
    val absolutePath: String,
    val parentLabel: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val extension: String,
    val contentUri: Uri? = null
)

data class AetherFilePickerBackend(
    val isShizukuConnected: Boolean = false,
    val scanFiles: suspend (extensions: Set<String>) -> List<AetherPickerFileItem>,
    val stageToUri: suspend (item: AetherPickerFileItem) -> Result<Uri>
)

private enum class PickerSortMode(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size")
}

@Composable
fun AetherFilePickerSheet(
    visible: Boolean,
    title: String,
    allowedExtensions: Set<String>,
    backend: AetherFilePickerBackend?,
    onFileSelected: (Uri) -> Unit,
    onOpenSystemPicker: () -> Unit,
    onError: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()

    val normalizedExts = remember(allowedExtensions) {
        allowedExtensions
            .map { it.trim().trimStart('.').lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()
    }
    val extSummary = remember(normalizedExts) {
        normalizedExts.sorted().joinToString(" · ") { ".$it" }
    }

    var query by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(PickerSortMode.NEWEST) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var isScanning by remember { mutableStateOf(false) }
    var stagingPath by remember { mutableStateOf<String?>(null) }
    var scannedItems by remember { mutableStateOf<List<AetherPickerFileItem>>(emptyList()) }

    LaunchedEffect(visible, normalizedExts, backend, refreshNonce) {
        if (!visible) return@LaunchedEffect
        query = ""
        stagingPath = null
        if (backend == null || normalizedExts.isEmpty()) {
            scannedItems = emptyList()
            isScanning = false
            return@LaunchedEffect
        }
        isScanning = true
        scannedItems = runCatching { backend.scanFiles(normalizedExts) }.getOrDefault(emptyList())
        isScanning = false
    }

    val filteredItems = remember(scannedItems, query, sortMode) {
        val q = query.trim().lowercase(Locale.US)
        val filtered = if (q.isEmpty()) {
            scannedItems
        } else {
            scannedItems.filter {
                it.name.lowercase(Locale.US).contains(q) ||
                    it.parentLabel.lowercase(Locale.US).contains(q)
            }
        }
        when (sortMode) {
            PickerSortMode.NEWEST -> filtered.sortedWith(
                compareByDescending<AetherPickerFileItem> { it.lastModifiedMs }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
            PickerSortMode.NAME -> filtered.sortedBy { it.name.lowercase(Locale.US) }
            PickerSortMode.SIZE -> filtered.sortedWith(
                compareByDescending<AetherPickerFileItem> { it.sizeBytes }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
        }
    }

    IosModalSheet(
        visible = visible,
        title = title,
        onDismiss = { if (stagingPath == null) onDismiss() }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Extension filter summary + count + refresh
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        BasicText(
                            text = extSummary.ifBlank { "Filtered" },
                            style = AetherTypography.TabLabel.copy(
                                color = AetherColors.Accent,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    BasicText(
                        text = when {
                            isScanning -> "Scanning…"
                            filteredItems.size == 1 -> "1 file"
                            else -> "${filteredItems.size} files"
                        },
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Refresh file list"
                        }
                        .tactileClick(enabled = !isScanning && stagingPath == null) {
                            haptics.tick()
                            refreshNonce++
                        },
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.Refresh,
                            tint = AetherColors.LabelSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(15.dp))
                    .padding(start = 12.dp, end = if (query.isNotEmpty()) 2.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AetherIcon(
                    imageVector = Icons.Rounded.Search,
                    tint = AetherColors.LabelTertiary,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        BasicText(
                            text = "Search files or folders…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AetherTypography.Body.copy(
                                color = AetherColors.LabelTertiary,
                                fontSize = 14.sp
                            )
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it.take(64) },
                        singleLine = true,
                        textStyle = AetherTypography.Body.copy(
                            color = AetherColors.LabelPrimary,
                            fontSize = 14.sp
                        ),
                        cursorBrush = SolidColor(AetherColors.Accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Clear search"
                            }
                            .tactileClick {
                                haptics.tick()
                                query = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceTertiary),
                            contentAlignment = Alignment.Center
                        ) {
                            AetherIcon(
                                imageVector = Icons.Rounded.Close,
                                tint = AetherColors.LabelSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Sort pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PickerSortMode.entries.forEach { mode ->
                    val active = mode == sortMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics(mergeDescendants = true) {
                                role = Role.Tab
                                this.selected = active
                            }
                            .tactileClick(pressedScale = 0.96f) {
                                if (!active) {
                                    haptics.tick()
                                    sortMode = mode
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) AetherColors.Accent else AetherColors.SurfaceSecondary)
                                .border(
                                    width = 0.5.dp,
                                    color = if (active) AetherColors.Accent else AetherColors.Hairline,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = mode.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = AetherTypography.Caption.copy(
                                    color = if (active) AetherColors.OnAccent else AetherColors.LabelSecondary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }
                }
            }

            // File list container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 120.dp, max = 320.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(AetherColors.SurfaceLowest)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(20.dp)),
                contentAlignment = if (isScanning || filteredItems.isEmpty()) Alignment.Center else Alignment.TopStart
            ) {
                when {
                    isScanning -> {
                        BasicText(
                            text = "Scanning storage for $extSummary…",
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.LabelSecondary,
                                textAlign = TextAlign.Center
                            ),
                            modifier = Modifier.padding(24.dp)
                        )
                    }

                    filteredItems.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val heading = if (query.isNotBlank()) {
                                "No matching files"
                            } else {
                                "No $extSummary files found"
                            }
                            val sub = when {
                                query.isNotBlank() -> "Try a shorter keyword or browse with the system picker."
                                backend?.isShizukuConnected == true -> "Checked Download, Documents, Aether, Fonts, MIUI & Telegram."
                                else -> "Connect Shizuku to scan all storage folders, or use Browse System Picker below."
                            }
                            BasicText(
                                text = heading,
                                style = AetherTypography.BodyMedium.copy(
                                    color = AetherColors.LabelPrimary,
                                    textAlign = TextAlign.Center
                                )
                            )
                            BasicText(
                                text = sub,
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.LabelSecondary,
                                    textAlign = TextAlign.Center
                                )
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(
                                items = filteredItems,
                                key = { it.absolutePath }
                            ) { item ->
                                val isStagingThis = stagingPath == item.absolutePath
                                PickerFileRow(
                                    item = item,
                                    isStaging = isStagingThis,
                                    enabled = stagingPath == null,
                                    onClick = {
                                        val activeBackend = backend ?: return@PickerFileRow
                                        haptics.confirm()
                                        stagingPath = item.absolutePath
                                        scope.launch {
                                            val res = activeBackend.stageToUri(item)
                                            stagingPath = null
                                            res.onSuccess { uri ->
                                                onDismiss()
                                                onFileSelected(uri)
                                            }.onFailure { err ->
                                                onError(err.message ?: "Could not open '${item.name}'")
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // System Picker fallback
            IosPillButton(
                label = "Browse System Picker",
                icon = Icons.Rounded.Folder,
                containerColor = AetherColors.SurfaceTertiary,
                contentColor = AetherColors.LabelPrimary,
                enabled = stagingPath == null,
                onClick = {
                    haptics.tick()
                    onDismiss()
                    onOpenSystemPicker()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PickerFileRow(
    item: AetherPickerFileItem,
    isStaging: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val badgeText = item.extension.uppercase(Locale.US).take(6).ifBlank { "FILE" }
    val metaLine = remember(item.parentLabel, item.sizeBytes, item.lastModifiedMs, isStaging) {
        if (isStaging) {
            "Opening file…"
        } else {
            val parts = mutableListOf<String>()
            if (item.parentLabel.isNotBlank()) parts += item.parentLabel
            if (item.sizeBytes > 0L) parts += formatPickerSize(item.sizeBytes)
            if (item.lastModifiedMs > 0L) parts += formatPickerDate(item.lastModifiedMs)
            parts.joinToString(" · ")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isStaging) AetherColors.SurfaceTertiary else AetherColors.SurfaceSecondary)
            .border(
                width = 0.5.dp,
                color = if (isStaging) AetherColors.Accent else AetherColors.Hairline,
                shape = RoundedCornerShape(14.dp)
            )
            .tactileClick(enabled = enabled, pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(AetherColors.SurfaceTertiary)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(9.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = badgeText,
                style = AetherTypography.TabLabel.copy(
                    color = AetherColors.Accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BasicText(
                text = item.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                )
            )
            BasicText(
                text = metaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.TabLabel.copy(
                    color = if (isStaging) AetherColors.Accent else AetherColors.LabelSecondary,
                    fontWeight = FontWeight.Normal,
                    fontSize = 11.sp
                )
            )
        }
    }
}

private fun formatPickerSize(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

private fun formatPickerDate(epochMs: Long): String {
    val diffMs = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    return when {
        mins < 2L -> "Just now"
        mins < 60L -> "${mins}m ago"
        hours < 24L -> "${hours}h ago"
        else -> SimpleDateFormat("MMM d", Locale.US).format(Date(epochMs))
    }
}
