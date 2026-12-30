package dev.aether.feature.widgets.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherConnectedButtonGroup
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.schema.WidgetCanvasPreset
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.schema.WidgetStarterTemplate
import dev.aether.feature.widgets.schema.WidgetTemplates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun AddWidgetActionSheet(
    visible: Boolean,
    onCreateNew: () -> Unit,
    onImportFile: () -> Unit,
    onPasteJson: () -> Unit,
    onDismiss: () -> Unit
) {
    AetherModalSheet(
        visible = visible,
        title = "Add widget",
        onDismiss = onDismiss
    ) {
        AetherSection {
            AetherActionRow(
                label = "Create new widget",
                labelColor = AetherColors.Accent,
                trailingText = "Studio",
                showChevron = true,
                onClick = onCreateNew
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Import file (.aether / .json / .zip)",
                showChevron = true,
                onClick = onImportFile
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Smart paste JSON from clipboard",
                showChevron = true,
                onClick = onPasteJson
            )
        }
    }
}

@Composable
fun CreateWidgetSheet(
    visible: Boolean,
    repository: WidgetRepository,
    isCreating: Boolean = false,
    onCreate: (WidgetPreset) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberAetherHaptics()

    var widgetName by remember { mutableStateOf("") }
    var selectedSize by remember { mutableStateOf(WidgetCanvasPreset.SLOT_4X2) }
    var selectedTemplate by remember { mutableStateOf(WidgetStarterTemplate.MINIMAL_CLOCK) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(visible) {
        if (visible) {
            widgetName = ""
            selectedSize = WidgetCanvasPreset.SLOT_4X2
            selectedTemplate = WidgetStarterTemplate.MINIMAL_CLOCK
            previewTick = 0L
            previewBitmap = null
        }
    }

    LaunchedEffect(visible, selectedTemplate) {
        if (!visible || selectedTemplate != WidgetStarterTemplate.LIVE_ANALOG_CLOCK) return@LaunchedEffect
        while (true) {
            delay(1000L)
            previewTick++
        }
    }

    val previewPreset = remember(selectedTemplate, selectedSize, widgetName) {
        WidgetTemplates.buildPreset(
            template = selectedTemplate,
            canvasPreset = selectedSize,
            customName = widgetName
        )
    }

    LaunchedEffect(visible, previewPreset, previewTick) {
        if (!visible) return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            runCatching {
                val aspect = (selectedSize.width / selectedSize.height.coerceAtLeast(1f)).coerceIn(0.45f, 4.2f)
                val targetW: Int
                val targetH: Int
                if (aspect >= 1f) {
                    targetW = 680
                    targetH = (680f / aspect).roundToInt().coerceIn(160, 680)
                } else {
                    targetH = 680
                    targetW = (680f * aspect).roundToInt().coerceIn(160, 680)
                }
                repository.renderer.render(
                    preset = previewPreset,
                    bundleDir = context.cacheDir,
                    targetWidthPx = targetW,
                    targetHeightPx = targetH,
                    toggleStates = emptyMap(),
                    useCachedSnapshot = selectedTemplate != WidgetStarterTemplate.LIVE_ANALOG_CLOCK
                )
            }.getOrNull()
        }
        if (rendered != null) {
            previewBitmap = rendered
        }
    }

    AetherModalSheet(
        visible = visible,
        title = "Create widget",
        onDismiss = { if (!isCreating) onDismiss() }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${selectedSize.width.toInt()}×${selectedSize.height.toInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = widgetName,
                    onValueChange = { next -> widgetName = next.take(48) },
                    label = { Text("Name") },
                    placeholder = { Text(selectedTemplate.defaultName) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Canvas size",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = selectedSize.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AetherConnectedButtonGroup(
                        options = WidgetCanvasPreset.entries.map { it to it.label },
                        selected = selectedSize,
                        onSelect = { selectedSize = it },
                        itemHorizontalPadding = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Starter template",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    val rows = WidgetStarterTemplate.entries.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowTemplates ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowTemplates.forEach { template ->
                                    StarterTemplateCard(
                                        template = template,
                                        selected = template == selectedTemplate,
                                        onClick = {
                                            haptics.tick()
                                            selectedTemplate = template
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowTemplates.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
            }

            Spacer(modifier = Modifier.height(12.dp))

            AetherButton(
                label = if (isCreating) "Creating…" else "Create & open Studio",
                icon = Icons.Rounded.Add,
                style = AetherButtonStyle.FILLED,
                enabled = !isCreating,
                onClick = {
                    haptics.confirm()
                    onCreate(previewPreset)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun StarterTemplateCard(
    template: WidgetStarterTemplate,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon: ImageVector = when (template) {
        WidgetStarterTemplate.BLANK -> Icons.Rounded.CropSquare
        WidgetStarterTemplate.MINIMAL_CLOCK -> Icons.Rounded.Schedule
        WidgetStarterTemplate.LIVE_ANALOG_CLOCK -> Icons.Rounded.WatchLater
        WidgetStarterTemplate.MEDIA_DECK -> Icons.Rounded.MusicNote
        WidgetStarterTemplate.SYSTEM_PILL -> Icons.Rounded.Memory
        WidgetStarterTemplate.WEATHER -> Icons.Rounded.WbSunny
        WidgetStarterTemplate.CALENDAR_AGENDA -> Icons.Rounded.CalendarToday
        WidgetStarterTemplate.QUICK_CONTROLS -> Icons.Rounded.GridView
    }
    val shape = RoundedCornerShape(16.dp)

    Surface(
        modifier = modifier
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
            }
            .tactileClick(onClick = onClick),
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = template.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = template.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
