package dev.aether.feature.widgets.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ToggleOn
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosSwitch
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.MediaNextAction
import dev.aether.feature.widgets.schema.MediaPlayPauseAction
import dev.aether.feature.widgets.schema.MediaPrevAction
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.ToggleStateAction
import dev.aether.feature.widgets.schema.TouchAction
import dev.aether.feature.widgets.schema.TouchZone
import dev.aether.feature.widgets.schema.VolumeDownAction
import dev.aether.feature.widgets.schema.VolumeUpAction
import kotlin.math.roundToInt

private enum class TouchActionKind(
    val label: String,
    val icon: ImageVector
) {
    LAUNCH_APP("Launch App", Icons.Rounded.Apps),
    MEDIA_PLAY_PAUSE("Media Play/Pause", Icons.Rounded.PlayArrow),
    MEDIA_NEXT("Media Next", Icons.Rounded.SkipNext),
    MEDIA_PREV("Media Prev", Icons.Rounded.SkipPrevious),
    OPEN_MEDIA_APP("Open Media App", Icons.Rounded.MusicNote),
    VOLUME_UP("Volume Up", Icons.AutoMirrored.Rounded.VolumeUp),
    VOLUME_DOWN("Volume Down", Icons.AutoMirrored.Rounded.VolumeDown),
    OPEN_URI("Open URI", Icons.Rounded.Link),
    TOGGLE_STATE("Toggle State", Icons.Rounded.ToggleOn),
    REFRESH("Refresh", Icons.Rounded.Refresh)
}

private fun TouchAction.toKind(): TouchActionKind = when (this) {
    is LaunchAppAction -> TouchActionKind.LAUNCH_APP
    is MediaPlayPauseAction -> TouchActionKind.MEDIA_PLAY_PAUSE
    is MediaNextAction -> TouchActionKind.MEDIA_NEXT
    is MediaPrevAction -> TouchActionKind.MEDIA_PREV
    is OpenMediaAppAction -> TouchActionKind.OPEN_MEDIA_APP
    is VolumeUpAction -> TouchActionKind.VOLUME_UP
    is VolumeDownAction -> TouchActionKind.VOLUME_DOWN
    is OpenUriAction -> TouchActionKind.OPEN_URI
    is ToggleStateAction -> TouchActionKind.TOGGLE_STATE
    is RefreshAction -> TouchActionKind.REFRESH
}

private fun TouchAction.displayLabel(appLabels: Map<String, String>): String = when (this) {
    is LaunchAppAction -> {
        val label = appLabels[packageName] ?: packageName.ifBlank { "Unset" }
        "Launch · $label"
    }
    is MediaPlayPauseAction -> "Media Play/Pause"
    is MediaNextAction -> "Media Next"
    is MediaPrevAction -> "Media Prev"
    is OpenMediaAppAction -> "Open Media App"
    is VolumeUpAction -> "Volume Up"
    is VolumeDownAction -> "Volume Down"
    is OpenUriAction -> {
        val clean = uri.trim()
        if (clean.isEmpty()) "Open URI" else "Open URI · $clean"
    }
    is ToggleStateAction -> {
        val clean = key.trim()
        if (clean.isEmpty()) "Toggle State" else "Toggle · $clean"
    }
    is RefreshAction -> "Refresh"
}

@Composable
internal fun BuilderTouchTab(
    state: WidgetBuilderState,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()

    val selectedIdx = state.selectedLayerIndex
    val selectedLayer = state.selectedLayer
    val isEditingChild = state.selectedChildIndex != null
    val selectedRootLayer = state.selectedRootLayer
    val hasSelection = selectedIdx != null && selectedRootLayer != null
    val selectedLayerName = if (selectedIdx != null && selectedRootLayer != null) {
        state.layerDisplayName(selectedRootLayer, selectedIdx)
    } else {
        null
    }

    val isLinked = selectedIdx != null && selectedRootLayer != null && state.isLayerLinkedToTouchZone(selectedIdx)
    val linkedZone = if (selectedIdx != null && selectedRootLayer != null) {
        state.linkedTouchZoneFor(selectedIdx)
    } else {
        null
    }

    var showAppPicker by remember { mutableStateOf(false) }
    var selectedAppLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var uriDraft by remember { mutableStateOf("") }
    var toggleKeyDraft by remember { mutableStateOf("") }

    val linkedAction = linkedZone?.action
    LaunchedEffect(linkedZone?.id, linkedAction) {
        when (linkedAction) {
            is OpenUriAction -> uriDraft = linkedAction.uri
            is ToggleStateAction -> toggleKeyDraft = linkedAction.key
            else -> Unit
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = AetherMotion.expressiveSpatialSpring()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Link toggle card
            IosGroupedSection {
                val subtitle = when {
                    !hasSelection -> "Select a layer in Layers or on the canvas"
                    isLinked && isEditingChild -> "Linked to parent group '${selectedLayerName ?: "Group"}'"
                    isLinked -> "Linked to '${selectedLayerName ?: "Layer"}' · moves with layer"
                    isEditingChild -> "Off · tap zone attaches to parent group '${selectedLayerName ?: "Group"}'"
                    else -> "Off · layer is not interactive"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        BasicText(
                            text = "Link Tap Action to Selected Layer",
                            style = AetherTypography.BodyMedium.copy(
                                color = if (hasSelection) {
                                    AetherColors.LabelPrimary
                                } else {
                                    AetherColors.LabelSecondary
                                }
                            )
                        )
                        BasicText(
                            text = subtitle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = AetherTypography.Caption.copy(
                                color = if (isLinked) {
                                    AetherColors.Green
                                } else {
                                    AetherColors.LabelTertiary
                                }
                            )
                        )
                    }

                    IosSwitch(
                        checked = isLinked,
                        enabled = hasSelection,
                        onCheckedChange = { checked ->
                            if (hasSelection) {
                                state.setSelectedLayerTouchLinked(checked)
                            }
                        }
                    )
                }
            }

            // 2. Action picker (shown when selected layer is linked)
            if (hasSelection && linkedZone != null) {
                val zone = linkedZone
                val activeKind = zone.action.toKind()

                IosGroupedSection(title = "Tap Action") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val rows = remember { TouchActionKind.entries.chunked(2) }
                        rows.forEach { rowKinds ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowKinds.forEach { kind ->
                                    val isSelected = kind == activeKind
                                    TouchActionChip(
                                        kind = kind,
                                        selected = isSelected,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            haptics.tick()
                                            when (kind) {
                                                TouchActionKind.LAUNCH_APP -> showAppPicker = true
                                                TouchActionKind.MEDIA_PLAY_PAUSE ->
                                                    state.updateSelectedLayerTouchAction(MediaPlayPauseAction)
                                                TouchActionKind.MEDIA_NEXT ->
                                                    state.updateSelectedLayerTouchAction(MediaNextAction)
                                                TouchActionKind.MEDIA_PREV ->
                                                    state.updateSelectedLayerTouchAction(MediaPrevAction)
                                                TouchActionKind.OPEN_MEDIA_APP ->
                                                    state.updateSelectedLayerTouchAction(OpenMediaAppAction)
                                                TouchActionKind.VOLUME_UP ->
                                                    state.updateSelectedLayerTouchAction(VolumeUpAction)
                                                TouchActionKind.VOLUME_DOWN ->
                                                    state.updateSelectedLayerTouchAction(VolumeDownAction)
                                                TouchActionKind.OPEN_URI -> {
                                                    if (zone.action !is OpenUriAction) {
                                                        val initial = uriDraft.trim()
                                                        state.updateSelectedLayerTouchAction(OpenUriAction(initial))
                                                    }
                                                }
                                                TouchActionKind.TOGGLE_STATE -> {
                                                    if (zone.action !is ToggleStateAction) {
                                                        val initial = toggleKeyDraft.trim().ifEmpty { "toggle_1" }
                                                        toggleKeyDraft = initial
                                                        state.updateSelectedLayerTouchAction(ToggleStateAction(initial))
                                                    }
                                                }
                                                TouchActionKind.REFRESH ->
                                                    state.updateSelectedLayerTouchAction(RefreshAction)
                                            }
                                        }
                                    )
                                }
                                if (rowKinds.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        // Action-specific configuration detail
                        when (val current = zone.action) {
                            is LaunchAppAction -> {
                                val resolvedLabel = selectedAppLabels[current.packageName]
                                    ?: current.packageName
                                LaunchAppDetailCard(
                                    label = resolvedLabel,
                                    packageName = current.packageName,
                                    onChangeClick = {
                                        haptics.tick()
                                        showAppPicker = true
                                    }
                                )
                            }

                            is OpenUriAction -> {
                                InlineParameterEditor(
                                    label = "Destination URI",
                                    value = uriDraft,
                                    placeholder = "https://...",
                                    committedValue = current.uri,
                                    keyboardType = KeyboardType.Uri,
                                    onValueChange = { uriDraft = it },
                                    onApply = {
                                        val clean = uriDraft.trim()
                                        if (clean.isNotEmpty()) {
                                            haptics.confirm()
                                            uriDraft = clean
                                            state.updateSelectedLayerTouchAction(OpenUriAction(clean))
                                        }
                                    }
                                )
                            }

                            is ToggleStateAction -> {
                                InlineParameterEditor(
                                    label = "State Key",
                                    value = toggleKeyDraft,
                                    placeholder = "toggle_1",
                                    committedValue = current.key,
                                    keyboardType = KeyboardType.Ascii,
                                    onValueChange = { toggleKeyDraft = it },
                                    onApply = {
                                        val clean = toggleKeyDraft.trim()
                                        if (clean.isNotEmpty()) {
                                            haptics.confirm()
                                            toggleKeyDraft = clean
                                            state.updateSelectedLayerTouchAction(ToggleStateAction(clean))
                                        }
                                    }
                                )
                            }

                            else -> Unit
                        }
                    }
                }
            }

            // 3. All touch zones list
            IosGroupedSection(title = "All Touch Zones") {
                val zones = state.preset.touchZones
                if (zones.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicText(
                            text = "No touch zones configured",
                            style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                        )
                    }
                } else {
                    zones.forEachIndexed { index, zone ->
                        if (index > 0) {
                            HairlineDivider(startIndent = true)
                        }
                        TouchZoneRow(
                            zone = zone,
                            appLabels = selectedAppLabels,
                            onDelete = {
                                haptics.tick()
                                state.removeTouchZone(zone.id)
                            }
                        )
                    }
                }
            }
        }

        StudioAppPickerSheet(
            visible = showAppPicker,
            selectedPackage = (linkedZone?.action as? LaunchAppAction)?.packageName,
            onSelectApp = { packageName, label ->
                selectedAppLabels = selectedAppLabels + (packageName to label)
                showAppPicker = false
                haptics.confirm()
                state.updateSelectedLayerTouchAction(LaunchAppAction(packageName))
            },
            onDismiss = { showAppPicker = false }
        )
    }
}

@Composable
private fun TouchActionChip(
    kind: TouchActionKind,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) AetherColors.Accent else AetherColors.SurfaceElevated,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "touchActionBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) AetherColors.OnAccent else AetherColors.LabelPrimary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "touchActionContent"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) AetherColors.Accent else AetherColors.Hairline,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "touchActionBorder"
    )

    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(0.5.dp, borderColor, RoundedCornerShape(14.dp))
            .tactileClick(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AetherIcon(
            imageVector = kind.icon,
            tint = if (selected) contentColor else AetherColors.LabelSecondary,
            modifier = Modifier.size(16.dp)
        )
        BasicText(
            text = kind.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.Caption.copy(
                color = contentColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}

@Composable
private fun LaunchAppDetailCard(
    label: String,
    packageName: String,
    onChangeClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(AetherColors.SurfaceElevated)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
            .tactileClick(pressedScale = 0.98f, onClick = onChangeClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BasicText(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.BodyMedium.copy(color = AetherColors.LabelPrimary)
            )
            if (label != packageName && packageName.isNotBlank()) {
                BasicText(
                    text = packageName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.Mono.copy(
                        color = AetherColors.LabelTertiary,
                        fontSize = 11.sp
                    )
                )
            }
        }
        BasicText(
            text = "Change",
            style = AetherTypography.Caption.copy(
                color = AetherColors.Accent,
                fontWeight = FontWeight.SemiBold
            )
        )
        AetherIcon(
            imageVector = Icons.Rounded.ChevronRight,
            tint = AetherColors.LabelSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun InlineParameterEditor(
    label: String,
    value: String,
    placeholder: String,
    committedValue: String,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    onApply: () -> Unit
) {
    val trimmed = value.trim()
    val canApply = trimmed.isNotEmpty()
    val hasChanges = trimmed != committedValue.trim()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BasicText(
            text = label.uppercase(),
            style = AetherTypography.TabLabel.copy(
                color = AetherColors.LabelTertiary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            ),
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    BasicText(
                        text = placeholder,
                        style = AetherTypography.Mono.copy(color = AetherColors.LabelTertiary)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    cursorBrush = SolidColor(AetherColors.Accent),
                    textStyle = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onApply() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        when {
                            canApply && hasChanges -> AetherColors.Accent
                            canApply -> AetherColors.SurfaceTertiary
                            else -> AetherColors.SurfaceTertiary.copy(alpha = 0.5f)
                        }
                    )
                    .tactileClick(enabled = canApply, pressedScale = 0.95f, onClick = onApply)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "Apply",
                    style = AetherTypography.Caption.copy(
                        color = when {
                            canApply && hasChanges -> AetherColors.OnAccent
                            canApply -> AetherColors.LabelPrimary
                            else -> AetherColors.LabelTertiary
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

@Composable
private fun TouchZoneRow(
    zone: TouchZone,
    appLabels: Map<String, String>,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(AetherColors.Green)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BasicText(
                text = zone.action.displayLabel(appLabels),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.BodyMedium.copy(
                    color = AetherColors.LabelPrimary,
                    fontSize = 14.sp
                )
            )
            BasicText(
                text = "X ${zone.x.roundToInt()} · Y ${zone.y.roundToInt()} · ${zone.width.roundToInt()}×${zone.height.roundToInt()}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.Mono.copy(
                    color = AetherColors.LabelTertiary,
                    fontSize = 11.sp
                )
            )
        }

        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .tactileClick(pressedScale = 0.9f, onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            AetherIcon(
                imageVector = Icons.Rounded.DeleteOutline,
                tint = AetherColors.Red,
                contentDescription = "Remove touch zone",
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
