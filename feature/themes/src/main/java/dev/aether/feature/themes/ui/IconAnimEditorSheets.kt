package dev.aether.feature.themes.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherToggleRow
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.themes.studio.BuiltInIconAnimPresets
import dev.aether.feature.themes.studio.IconAnimDirection
import dev.aether.feature.themes.studio.IconAnimEasing
import dev.aether.feature.themes.studio.IconAnimMotion
import dev.aether.feature.themes.studio.IconAnimPreset
import dev.aether.feature.themes.studio.IconAnimPresetStore
import dev.aether.feature.themes.studio.MamlIconGenerator
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun IconAnimPresetStrip(
    presets: List<IconAnimPreset>,
    selectedId: String,
    onSelect: (IconAnimPreset) -> Unit,
    onDeleteCustom: ((IconAnimPreset) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { preset ->
            val selected = preset.id == selectedId
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) AetherColors.Accent else AetherColors.SurfaceTertiary)
                    .border(
                        width = 0.5.dp,
                        color = if (selected) AetherColors.Accent else AetherColors.Hairline,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .tactileClick(pressedScale = 0.95f) { onSelect(preset) }
                    .padding(start = 12.dp, end = if (!preset.isBuiltIn && onDeleteCustom != null) 6.dp else 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                BasicText(
                    text = preset.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.LabelEmphasis.copy(
                        color = if (selected) AetherColors.OnAccent else AetherColors.LabelPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                )
                if (!preset.isBuiltIn && onDeleteCustom != null) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background((if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary).copy(alpha = 0.16f))
                            .tactileClick(pressedScale = 0.9f) { onDeleteCustom(preset) },
                        contentAlignment = Alignment.Center
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.Close,
                            tint = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IconAnimQuickTweaks(
    preset: IconAnimPreset,
    showRecoilToggle: Boolean,
    onPresetChange: (IconAnimPreset) -> Unit,
    modifier: Modifier = Modifier,
    isParentScrolling: Boolean = false
) {
    val totalEndMs = remember(preset) { MamlIconGenerator.estimatedEndMs(preset) }
    val budgetMs = BuiltInIconAnimPresets.HYPEROS_CLOSE_WINDOW_MS
    val safeEndMs = BuiltInIconAnimPresets.SAFE_FIT_END_MS
    val windowStatusColor = when {
        totalEndMs > budgetMs -> AetherColors.Red
        totalEndMs > safeEndMs -> AetherColors.Orange
        else -> AetherColors.Green
    }
    val windowStatusText = when {
        totalEndMs > budgetMs -> "$totalEndMs / $budgetMs ms · May snap"
        totalEndMs > safeEndMs -> "$totalEndMs / $budgetMs ms · Tight"
        else -> "$totalEndMs / $budgetMs ms"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // HyperOS 4.0 hero_flight close window readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = "HyperOS Close Window",
                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(windowStatusColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                BasicText(
                    text = windowStatusText,
                    style = AetherTypography.MonoSmall.copy(
                        color = windowStatusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        // Duration
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "Duration",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                )
                BasicText(
                    text = "${preset.durationMs} ms",
                    style = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary)
                )
            }
            ExpressiveSlider(
                value = preset.durationMs.toFloat().coerceIn(150f, 750f),
                valueRange = 150f..750f,
                isParentScrolling = isParentScrolling,
                onValueChange = { v ->
                    val raw = preset.copy(durationMs = ((v / 10f).roundToInt() * 10).coerceIn(150, 750))
                    onPresetChange(MamlIconGenerator.fitDelayToHyperOsWindow(raw))
                }
            )
        }

        // Start Delay
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "Start Delay",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                )
                BasicText(
                    text = "${preset.delayMs} ms",
                    style = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary)
                )
            }
            ExpressiveSlider(
                value = preset.delayMs.toFloat(),
                valueRange = 0f..500f,
                isParentScrolling = isParentScrolling,
                onValueChange = { v ->
                    val raw = preset.copy(delayMs = ((v / 5f).roundToInt() * 5).coerceIn(0, 500))
                    onPresetChange(MamlIconGenerator.fitToHyperOsWindow(raw))
                }
            )
        }

        // Intensity
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "Intensity",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                )
                BasicText(
                    text = String.format(Locale.US, "%.2fx", preset.intensity),
                    style = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary)
                )
            }
            ExpressiveSlider(
                value = preset.intensity,
                valueRange = 0.3f..2.0f,
                isParentScrolling = isParentScrolling,
                onValueChange = { v ->
                    onPresetChange(preset.copy(intensity = ((v * 20f).roundToInt() / 20f).coerceIn(0.1f, 2.5f)))
                }
            )
        }

        // Easing chips
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText(
                text = "Easing",
                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconAnimEasing.entries.forEach { easing ->
                    val active = preset.easingEnum == easing
                    CompactFilterChip(
                        label = easing.label,
                        selected = active,
                        onClick = { onPresetChange(preset.withPrimaryEasing(easing.xmlValue)) }
                    )
                }
            }
        }

        // Direction chips (meaningful for translational motions/tracks)
        if (preset.hasTranslation) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    text = "Direction",
                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconAnimDirection.entries.forEach { dir ->
                        CompactFilterChip(
                            label = dir.label,
                            selected = preset.directionEnum == dir,
                            onClick = { onPresetChange(preset.withDirection(dir)) }
                        )
                    }
                }
            }
        }

        if (showRecoilToggle) {
            AetherToggleRow(
                label = "Subtle Base Recoil (Layered)",
                checked = preset.baseRecoil,
                onCheckedChange = { onPresetChange(preset.copy(baseRecoil = it)) }
            )
        }
    }
}

@Composable
private fun CompactFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AetherColors.LabelPrimary else AetherColors.SurfaceTertiary)
            .tactileClick(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            style = AetherTypography.TabLabel.copy(
                color = if (selected) AetherColors.SurfaceLowest else AetherColors.LabelPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}

@Composable
fun IconAnimBulkSheet(
    visible: Boolean,
    presets: List<IconAnimPreset>,
    sampleIconBitmap: Bitmap?,
    baseBitmap: Bitmap? = null,
    glyphBitmap: Bitmap? = null,
    layered: Boolean = false,
    animatedCount: Int,
    staticCount: Int,
    initialDraftPreset: IconAnimPreset? = null,
    onEditorStateChange: ((IconAnimPreset) -> Unit)? = null,
    onCommitEditorState: ((IconAnimPreset) -> Unit)? = null,
    onSaveCustomPreset: (IconAnimPreset) -> Unit,
    onDeleteCustomPreset: (IconAnimPreset) -> Unit,
    onApplyToStatic: (IconAnimPreset) -> Unit,
    onApplyToAll: (IconAnimPreset) -> Unit,
    onRemoveAll: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftPreset by remember {
        mutableStateOf(
            initialDraftPreset
                ?.takeIf { saved -> presets.any { it.id == saved.id } }
                ?.let { MamlIconGenerator.fitDelayToHyperOsWindow(it) }
                ?: presets.firstOrNull()
                ?: BuiltInIconAnimPresets.DEFAULT
        )
    }
    var userEditedDraft by remember { mutableStateOf(false) }
    var replayTick by remember { mutableIntStateOf(0) }
    var savingName by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    LaunchedEffect(visible) {
        if (visible) {
            draftPreset = initialDraftPreset
                ?.takeIf { saved -> presets.any { it.id == saved.id } }
                ?.let { MamlIconGenerator.fitDelayToHyperOsWindow(it) }
                ?: presets.firstOrNull()
                ?: BuiltInIconAnimPresets.DEFAULT
            userEditedDraft = false
            replayTick = 0
            savingName = false
            nameDraft = ""
            scrollState.scrollTo(0)
        }
    }
    LaunchedEffect(initialDraftPreset, presets) {
        if (visible && !userEditedDraft && initialDraftPreset != null && presets.any { it.id == initialDraftPreset.id }) {
            draftPreset = MamlIconGenerator.fitDelayToHyperOsWindow(initialDraftPreset)
        }
    }

    AetherModalSheet(
        visible = visible,
        title = "Icon Motion Presets",
        onDismiss = {
            onCommitEditorState?.invoke(draftPreset)
            onDismiss()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                IconAnimPreviewBox(
                    preset = draftPreset,
                    iconBitmap = sampleIconBitmap,
                    baseBitmap = baseBitmap,
                    glyphBitmap = glyphBitmap,
                    layered = layered,
                    size = 64.dp,
                    replayToken = replayTick
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BasicText(
                        text = draftPreset.name,
                        style = AetherTypography.BodyMedium.copy(
                            color = AetherColors.LabelPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    BasicText(
                        text = "$animatedCount animated · $staticCount static · ${if (layered) "Layered" else "Single"} · 512×512",
                        style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary)
                    )
                }
                ReplayAnimPill(onClick = { replayTick++ })
            }

            AetherSection {
                AetherToggleRow(
                    label = "Enable Icon Animations",
                    checked = animatedCount > 0,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            onApplyToAll(draftPreset)
                        } else {
                            onRemoveAll()
                        }
                    }
                )
            }

            IconAnimPresetStrip(
                presets = presets,
                selectedId = draftPreset.id,
                onSelect = {
                    userEditedDraft = true
                    draftPreset = it
                    onCommitEditorState?.invoke(it)
                    replayTick++
                },
                onDeleteCustom = { custom ->
                    onDeleteCustomPreset(custom)
                    if (draftPreset.id == custom.id) {
                        userEditedDraft = true
                        val fallback = presets.firstOrNull { it.id != custom.id } ?: BuiltInIconAnimPresets.DEFAULT
                        draftPreset = fallback
                        onCommitEditorState?.invoke(fallback)
                    }
                }
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = AetherColors.SurfaceSecondary,
                border = BorderStroke(0.5.dp, AetherColors.Hairline)
            ) {
                IconAnimQuickTweaks(
                    preset = draftPreset,
                    showRecoilToggle = true,
                    isParentScrolling = scrollState.isScrollInProgress,
                    onPresetChange = { next ->
                        val discreteChange = next.id != draftPreset.id ||
                            next.direction != draftPreset.direction ||
                            next.easing != draftPreset.easing ||
                            next.baseRecoil != draftPreset.baseRecoil
                        userEditedDraft = true
                        draftPreset = next
                        onEditorStateChange?.invoke(next)
                        if (discreteChange) {
                            replayTick++
                        }
                    },
                    modifier = Modifier.padding(14.dp)
                )
            }

            if (savingName) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (nameDraft.isEmpty()) {
                            BasicText(
                                text = "Preset name (e.g. Snappy Pop)",
                                style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                            )
                        }
                        BasicTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            singleLine = true,
                            cursorBrush = SolidColor(AetherColors.Accent),
                            textStyle = AetherTypography.Caption.copy(color = AetherColors.LabelPrimary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    AetherButton(
                        label = "Save",
                        compact = true,
                        style = AetherButtonStyle.FILLED,
                        enabled = nameDraft.isNotBlank(),
                        onClick = {
                            val cleanName = nameDraft.trim()
                            val saved = draftPreset.copy(
                                id = IconAnimPresetStore.slugifyName(cleanName),
                                name = cleanName,
                                isBuiltIn = false
                            )
                            onSaveCustomPreset(saved)
                            userEditedDraft = true
                            draftPreset = saved
                            onCommitEditorState?.invoke(saved)
                            nameDraft = ""
                            savingName = false
                        }
                    )
                }
            } else {
                AetherButton(
                    label = "Save as Custom Preset",
                    icon = Icons.Rounded.BookmarkAdd,
                    style = AetherButtonStyle.TONAL,
                    compact = true,
                    onClick = { savingName = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            AetherSection {
                AetherActionRow(
                    label = "Apply to Static Icons Only ($staticCount)",
                    labelColor = AetherColors.Accent,
                    showChevron = true,
                    onClick = {
                        onCommitEditorState?.invoke(draftPreset)
                        onApplyToStatic(draftPreset)
                        onDismiss()
                    }
                )
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Apply to All Icons (Overwrite ${animatedCount + staticCount})",
                    labelColor = AetherColors.LabelPrimary,
                    showChevron = true,
                    onClick = {
                        onCommitEditorState?.invoke(draftPreset)
                        onApplyToAll(draftPreset)
                        onDismiss()
                    }
                )
                if (animatedCount > 0) {
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Remove All Animations ($animatedCount)",
                        labelColor = AetherColors.Red,
                        onClick = {
                            onRemoveAll()
                            onDismiss()
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
fun MamlRawXmlEditorSheet(
    visible: Boolean,
    title: String,
    initialXml: String,
    resetXml: String,
    onSaveXml: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var xmlDraft by remember { mutableStateOf(initialXml) }
    var validation by remember { mutableStateOf<Result<Int>?>(null) }
    var isValidating by remember { mutableStateOf(false) }
    LaunchedEffect(visible, initialXml) {
        if (visible) {
            xmlDraft = initialXml
            validation = withContext(Dispatchers.Default) {
                MamlIconGenerator.validateManifestXml(initialXml)
            }
            isValidating = false
        }
    }
    LaunchedEffect(xmlDraft, visible) {
        if (!visible) return@LaunchedEffect
        isValidating = true
        if (xmlDraft != initialXml) delay(120L)
        validation = withContext(Dispatchers.Default) {
            MamlIconGenerator.validateManifestXml(xmlDraft)
        }
        isValidating = false
    }

    AetherModalSheet(
        visible = visible,
        title = title,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val resolvedValidation = validation
            val isValid = resolvedValidation?.isSuccess == true
            val isError = resolvedValidation?.isFailure == true
            val statusText = when {
                resolvedValidation == null -> "Validating MAML XML…"
                isValid && isValidating -> "Valid MAML <Icon> · checking changes…"
                isValid -> "Valid MAML <Icon> · canvas ${resolvedValidation.getOrNull()}×${resolvedValidation.getOrNull()}"
                else -> "XML error: ${resolvedValidation.exceptionOrNull()?.message ?: "Invalid syntax"}"
            }
            BasicText(
                text = statusText,
                style = AetherTypography.TabLabel.copy(
                    color = when {
                        isValid -> AetherColors.Green
                        isError -> AetherColors.Red
                        else -> AetherColors.LabelSecondary
                    }
                )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AetherColors.SurfaceLowest)
                    .border(
                        width = 0.5.dp,
                        color = if (isError) AetherColors.Red else AetherColors.Hairline,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                BasicTextField(
                    value = xmlDraft,
                    onValueChange = { xmlDraft = it },
                    cursorBrush = SolidColor(AetherColors.Accent),
                    textStyle = AetherTypography.MonoSmall.copy(
                        color = AetherColors.LabelPrimary
                    ),
                    modifier = Modifier.widthIn(min = 320.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AetherButton(
                    label = "Reset Preset",
                    style = AetherButtonStyle.OUTLINED,
                    onClick = { xmlDraft = resetXml },
                    modifier = Modifier.weight(1f)
                )
                AetherButton(
                    label = "Save XML",
                    style = AetherButtonStyle.FILLED,
                    enabled = isValid,
                    onClick = {
                        onSaveXml(xmlDraft)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
