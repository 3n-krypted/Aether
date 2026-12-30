package dev.aether.core.designsystem.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.rememberAetherHaptics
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

    LaunchedEffect(visible) {
        if (visible) {
            query = ""
            stagingPath = null
        }
    }

    LaunchedEffect(visible, normalizedExts, backend, refreshNonce) {
        if (!visible) return@LaunchedEffect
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

    AetherModalSheet(
        visible = visible,
        title = title,
        dismissible = stagingPath == null,
        onDismiss = { if (stagingPath == null) onDismiss() }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = extSummary.ifBlank { "Filtered" },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Text(
                        text = when {
                            isScanning -> "Scanning…"
                            filteredItems.size == 1 -> "1 file"
                            else -> "${filteredItems.size} files"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    enabled = !isScanning && stagingPath == null,
                    onClick = {
                        haptics.tick()
                        refreshNonce++
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh file list",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(start = 16.dp, end = if (query.isNotEmpty()) 4.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search files or folders…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it.take(64) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            query = ""
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AetherConnectedButtonGroup(
                options = PickerSortMode.entries.map { it to it.label },
                selected = sortMode,
                onSelect = { sortMode = it },
                modifier = Modifier.fillMaxWidth()
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 140.dp, max = 320.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = if (isScanning || filteredItems.isEmpty()) Alignment.Center else Alignment.TopStart
            ) {
                when {
                    isScanning -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                            Text(
                                text = "Scanning storage for $extSummary…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    filteredItems.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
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
                                else -> "Connect Shizuku to scan all storage folders, or use Browse system picker below."
                            }
                            Text(
                                text = heading,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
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
                                key = { it.absolutePath },
                                contentType = { "file_row" }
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
                                            val res = try {
                                                runCatching { activeBackend.stageToUri(item) }
                                                    .getOrElse { err ->
                                                        if (err is kotlinx.coroutines.CancellationException) throw err
                                                        Result.failure(err)
                                                    }
                                            } finally {
                                                stagingPath = null
                                            }
                                            res.onSuccess { uri ->
                                                onFileSelected(uri)
                                                onDismiss()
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

            AetherButton(
                label = "Browse system picker",
                icon = Icons.Rounded.Folder,
                style = AetherButtonStyle.TONAL,
                enabled = stagingPath == null,
                onClick = {
                    haptics.tick()
                    onOpenSystemPicker()
                    onDismiss()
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (isStaging) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isStaging) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isStaging) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isStaging) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = metaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isStaging) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (isStaging) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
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

private val PICKER_DATE_FORMAT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM d", Locale.US)
}

private fun formatPickerDate(epochMs: Long): String {
    val diffMs = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    return when {
        mins < 2L -> "Just now"
        mins < 60L -> "${mins}m ago"
        hours < 24L -> "${hours}h ago"
        else -> PICKER_DATE_FORMAT.get()?.format(Date(epochMs)).orEmpty()
    }
}
