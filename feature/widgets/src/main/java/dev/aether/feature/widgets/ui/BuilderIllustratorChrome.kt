package dev.aether.feature.widgets.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosPillButton
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.engine.SvgPathParser

internal enum class IllustratorTool(val label: String, val icon: ImageVector) {
    SELECT("Select", Icons.Rounded.NearMe),
    SHAPE("Shape", Icons.Rounded.Category),
    TEXT("Text", Icons.Rounded.TextFields),
    SVG("SVG", Icons.Rounded.Draw),
    IMAGE("Image", Icons.Rounded.Image)
}

internal enum class InspectorDetent(val heightDp: Dp) {
    PEEK(0.dp),
    HALF(252.dp),
    EXPANDED(410.dp)
}

@Composable
internal fun IllustratorFloatingToolDock(
    activeTool: IllustratorTool,
    onSelectTool: (IllustratorTool) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(AetherColors.SurfaceSecondary.copy(alpha = 0.96f))
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(22.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IllustratorTool.entries.forEach { tool ->
            val selected = tool == activeTool
            val bg by animateColorAsState(
                targetValue = if (selected) AetherColors.Accent else Color.Transparent,
                animationSpec = AetherMotion.expressiveEffectsSpring(),
                label = "dockBg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                animationSpec = AetherMotion.expressiveEffectsSpring(),
                label = "dockFg"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .tactileClick(pressedScale = 0.93f) {
                        haptics.tick()
                        onSelectTool(tool)
                    }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AetherIcon(
                    imageVector = tool.icon,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                BasicText(
                    text = tool.label,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    style = AetherTypography.Caption.copy(
                        color = fg,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShapeQuickPickerSheet(
    visible: Boolean,
    onPickShape: (String) -> Unit,
    onPickBlock: (BuilderBlockKind) -> Unit = {},
    onDismiss: () -> Unit
) {
    val haptics = rememberAetherHaptics()
    val shapes = remember {
        listOf(
            "rect" to "Rectangle",
            "pill" to "Pill",
            "circle" to "Circle",
            "triangle" to "Triangle",
            "right_triangle" to "Right Tri",
            "hexagon" to "Hexagon",
            "slice" to "Pie Slice",
            "arc" to "Ring Arc",
            "bar" to "Progress Bar",
            "line" to "Line"
        )
    }

    IosModalSheet(
        visible = visible,
        title = "Add Shape or Block",
        onDismiss = onDismiss
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            shapes.forEach { (id, label) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                        .tactileClick(pressedScale = 0.94f) {
                            haptics.confirm()
                            onPickShape(id)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = label,
                        style = AetherTypography.BodyMedium.copy(
                            color = AetherColors.LabelPrimary,
                            fontSize = 13.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        BasicText(
            text = "SMART BLOCKS",
            style = AetherTypography.SectionTitle,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BuilderBlockKind.entries.forEach { block ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(AetherColors.SelectionTint)
                        .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .tactileClick(pressedScale = 0.94f) {
                            haptics.confirm()
                            onPickBlock(block)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = block.label,
                        style = AetherTypography.BodyMedium.copy(
                            color = AetherColors.LabelPrimary,
                            fontSize = 12.5.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SvgStudioPickerSheet(
    visible: Boolean,
    onAddSvg: (pathData: String, viewBoxW: Float, viewBoxH: Float) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberAetherHaptics()
    var activeTab by remember { mutableStateOf(0) } // 0 = Presets, 1 = Paste SVG
    var searchQuery by remember { mutableStateOf("") }
    var pasteInput by remember { mutableStateOf("") }
    val parsedPaste = remember(pasteInput) { parseSvgSnippet(pasteInput) }

    IosModalSheet(
        visible = visible,
        title = "Add SVG / Vector Path",
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Vector Presets", "Paste SVG").forEachIndexed { idx, label ->
                val sel = activeTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) AetherColors.Accent else AetherColors.SurfaceSecondary)
                        .tactileClick(pressedScale = 0.95f) {
                            haptics.tick()
                            activeTab = idx
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = label,
                        style = AetherTypography.Caption.copy(
                            color = if (sel) AetherColors.OnAccent else AetherColors.LabelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (activeTab == 0) {
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = AetherTypography.Body.copy(color = AetherColors.LabelPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(AetherColors.Accent),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (searchQuery.isEmpty()) {
                            BasicText(
                                text = "Search icons (clock, bolt, star, sun…)",
                                style = AetherTypography.Body.copy(color = AetherColors.LabelTertiary, fontSize = 13.5.sp)
                            )
                        }
                        inner()
                    }
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
            val filtered = remember(searchQuery) {
                val q = searchQuery.trim()
                if (q.isEmpty()) SvgIconPresets.all
                else SvgIconPresets.all.filter { it.label.contains(q, ignoreCase = true) || it.id.contains(q, ignoreCase = true) }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filtered.forEach { preset ->
                        val previewPath = remember(preset.pathData) {
                            runCatching { SvgPathParser.parse(preset.pathData).asComposePath() }.getOrNull()
                        }
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                                .tactileClick(pressedScale = 0.93f) {
                                    haptics.confirm()
                                    onAddSvg(preset.pathData, 24f, 24f)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Canvas(modifier = Modifier.size(22.dp)) {
                                if (previewPath != null) {
                                    withTransform({
                                        scale(size.width / 24f, size.height / 24f, Offset.Zero)
                                    }) {
                                        drawPath(previewPath, color = AetherColors.LabelPrimary)
                                    }
                                }
                            }
                            BasicText(
                                text = preset.label,
                                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary, fontSize = 10.5.sp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        } else {
            BasicText(
                text = "Paste full <svg>...</svg> markup or raw path d=\"M...\" data:",
                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary, fontSize = 12.sp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            BasicTextField(
                value = pasteInput,
                onValueChange = { pasteInput = it },
                textStyle = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary, fontSize = 11.5.sp),
                cursorBrush = SolidColor(AetherColors.Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 108.dp, max = 180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            BasicText(
                text = when {
                    pasteInput.isBlank() -> "Waiting for SVG or path data…"
                    parsedPaste != null -> "Valid SVG · viewBox ${parsedPaste.viewBoxW.toInt()}×${parsedPaste.viewBoxH.toInt()}"
                    else -> "Could not find a valid path d=\"…\" or SVG command"
                },
                style = AetherTypography.Caption.copy(
                    color = if (parsedPaste != null) AetherColors.Accent else AetherColors.LabelTertiary,
                    fontSize = 11.5.sp
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            IosPillButton(
                label = "Add Vector Layer",
                enabled = parsedPaste != null,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val p = parsedPaste ?: return@IosPillButton
                    haptics.confirm()
                    onAddSvg(p.pathData, p.viewBoxW, p.viewBoxH)
                    pasteInput = ""
                    onDismiss()
                }
            )
        }
    }
}

@Composable
internal fun NudgeAndAlignBar(
    state: WidgetBuilderState,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    var largeStep by remember { mutableStateOf(false) }
    val step = if (largeStep) 10f else 1f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AetherColors.SurfaceElevated)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Align-to-Canvas + Fit/Center row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "L" to { state.alignSelectedLayerHorizontal("left") },
                "H•" to { state.alignSelectedLayerHorizontal("center") },
                "R" to { state.alignSelectedLayerHorizontal("right") },
                "T" to { state.alignSelectedLayerVertical("top") },
                "V•" to { state.alignSelectedLayerVertical("center") },
                "B" to { state.alignSelectedLayerVertical("bottom") }
            ).forEach { (lbl, act) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .tactileClick(pressedScale = 0.92f) { haptics.tick(); act() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = lbl,
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.LabelPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp
                        )
                    )
                }
            }
        }

        // Fit-to-Canvas, Center, and Nudge D-Pad
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Fit + Center pills
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .tactileClick(pressedScale = 0.94f) { haptics.confirm(); state.fitSelectedLayerToCanvas() }
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AetherIcon(Icons.Rounded.FitScreen, tint = AetherColors.LabelPrimary, modifier = Modifier.size(14.dp))
                BasicText("Fit", style = AetherTypography.Caption.copy(color = AetherColors.LabelPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .tactileClick(pressedScale = 0.94f) { haptics.tick(); state.centerSelectedLayer() }
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AetherIcon(Icons.Rounded.CenterFocusStrong, tint = AetherColors.LabelPrimary, modifier = Modifier.size(14.dp))
                BasicText("Center", style = AetherTypography.Caption.copy(color = AetherColors.LabelPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
            }

            Spacer(modifier = Modifier.weight(1f))

            // Step toggle ±1 / ±10
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (largeStep) AetherColors.Accent else AetherColors.SurfaceSecondary)
                    .tactileClick(pressedScale = 0.92f) { haptics.toggle(!largeStep); largeStep = !largeStep }
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                BasicText(
                    text = if (largeStep) "10px" else "1px",
                    style = AetherTypography.Caption.copy(
                        color = if (largeStep) AetherColors.OnAccent else AetherColors.LabelSecondary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                )
            }

            // Nudge arrows
            listOf(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft to (-step to 0f),
                Icons.Rounded.KeyboardArrowUp to (0f to -step),
                Icons.Rounded.KeyboardArrowDown to (0f to step),
                Icons.AutoMirrored.Rounded.KeyboardArrowRight to (step to 0f)
            ).forEach { (icon, delta) ->
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .tactileClick(pressedScale = 0.90f) {
                            haptics.tick()
                            state.nudgeSelectedLayer(delta.first, delta.second)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AetherIcon(icon, tint = AetherColors.LabelPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
