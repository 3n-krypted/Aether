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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosActionRow
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosPillButton
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.schema.WidgetCanvasPreset
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.schema.WidgetStarterTemplate
import dev.aether.feature.widgets.schema.WidgetTemplates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AddWidgetActionSheet(
    visible: Boolean,
    onCreateNew: () -> Unit,
    onImportFile: () -> Unit,
    onPasteJson: () -> Unit,
    onDismiss: () -> Unit
) {
    IosModalSheet(
        visible = visible,
        title = "Add Widget",
        onDismiss = onDismiss
    ) {
        IosGroupedSection {
            IosActionRow(
                label = "Create New Widget",
                labelColor = AetherColors.Accent,
                trailingText = "Studio",
                showChevron = true,
                onClick = onCreateNew
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Import File (.aether / .json / .zip)",
                labelColor = AetherColors.LabelPrimary,
                showChevron = true,
                onClick = onImportFile
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Smart Paste JSON from Clipboard",
                labelColor = AetherColors.LabelPrimary,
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

    LaunchedEffect(visible) {
        if (visible) {
            widgetName = ""
            selectedSize = WidgetCanvasPreset.SLOT_4X2
            selectedTemplate = WidgetStarterTemplate.MINIMAL_CLOCK
        }
    }

    val previewPreset = remember(selectedTemplate, selectedSize, widgetName) {
        WidgetTemplates.buildPreset(
            template = selectedTemplate,
            canvasPreset = selectedSize,
            customName = widgetName
        )
    }

    LaunchedEffect(visible, previewPreset) {
        if (!visible) return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            runCatching {
                repository.renderer.render(
                    preset = previewPreset,
                    bundleDir = context.cacheDir,
                    targetWidthPx = 680,
                    targetHeightPx = 380,
                    toggleStates = emptyMap(),
                    useCachedSnapshot = true
                )
            }.getOrNull()
        }
        if (rendered != null) {
            previewBitmap = rendered
        }
    }

    IosModalSheet(
        visible = visible,
        title = "Create Widget",
        onDismiss = { if (!isCreating) onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 590.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live starter preview stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(AetherColors.SurfaceLowest)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(22.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(114.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(999.dp))
                        .background(AetherColors.SurfaceSecondary.copy(alpha = 0.92f))
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    BasicText(
                        text = "${selectedSize.width.toInt()}×${selectedSize.height.toInt()}",
                        style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary)
                    )
                }
            }

            // Widget Name field
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    text = "NAME",
                    style = AetherTypography.SectionTitle,
                    modifier = Modifier.padding(start = 6.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (widgetName.isEmpty()) {
                        BasicText(
                            text = selectedTemplate.defaultName,
                            style = AetherTypography.Body.copy(color = AetherColors.LabelTertiary)
                        )
                    }
                    BasicTextField(
                        value = widgetName,
                        onValueChange = { next -> widgetName = next.take(48) },
                        singleLine = true,
                        textStyle = AetherTypography.Body.copy(color = AetherColors.LabelPrimary),
                        cursorBrush = SolidColor(AetherColors.Accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Canvas Size selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = "CANVAS SIZE",
                        style = AetherTypography.SectionTitle
                    )
                    BasicText(
                        text = selectedSize.subtitle,
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WidgetCanvasPreset.entries.forEach { sizeOption ->
                        val active = sizeOption == selectedSize
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) AetherColors.Accent else AetherColors.SurfaceSecondary
                                )
                                .border(
                                    width = 0.5.dp,
                                    color = if (active) AetherColors.Accent else AetherColors.Hairline,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .semantics(mergeDescendants = true) {
                                    role = Role.RadioButton
                                    this.selected = active
                                }
                                .tactileClick {
                                    haptics.tick()
                                    selectedSize = sizeOption
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = sizeOption.label,
                                style = AetherTypography.Caption.copy(
                                    color = if (active) AetherColors.OnAccent else AetherColors.LabelPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }

            // Starter Template 2x2 grid
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    text = "STARTER TEMPLATE",
                    style = AetherTypography.SectionTitle,
                    modifier = Modifier.padding(start = 6.dp)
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
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            IosPillButton(
                label = if (isCreating) "Creating…" else "Create & Open Studio",
                icon = Icons.Rounded.Add,
                containerColor = AetherColors.Accent,
                contentColor = AetherColors.OnAccent,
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
        WidgetStarterTemplate.MEDIA_DECK -> Icons.Rounded.MusicNote
        WidgetStarterTemplate.SYSTEM_PILL -> Icons.Rounded.Memory
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) AetherColors.SurfaceTertiary else AetherColors.SurfaceSecondary
            )
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) AetherColors.Accent else AetherColors.Hairline,
                shape = RoundedCornerShape(18.dp)
            )
            .tactileClick(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AetherIcon(
            imageVector = icon,
            tint = if (selected) AetherColors.Accent else AetherColors.LabelSecondary,
            modifier = Modifier.size(18.dp)
        )
        BasicText(
            text = template.title,
            style = AetherTypography.Caption.copy(
                fontSize = 13.5.sp,
                color = AetherColors.LabelPrimary,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        BasicText(
            text = template.subtitle,
            style = AetherTypography.TabLabel.copy(
                fontSize = 11.sp,
                color = AetherColors.LabelSecondary,
                fontWeight = FontWeight.Normal
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
