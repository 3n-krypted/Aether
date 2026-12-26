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
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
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
import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.schema.CycleStateAction
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.MediaNextAction
import dev.aether.feature.widgets.schema.MediaPlayPauseAction
import dev.aether.feature.widgets.schema.MediaPrevAction
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.RefreshWeatherAction
import dev.aether.feature.widgets.schema.ToggleAirplaneAction
import dev.aether.feature.widgets.schema.ToggleAutoBrightnessAction
import dev.aether.feature.widgets.schema.ToggleAutoRotateAction
import dev.aether.feature.widgets.schema.ToggleBluetoothAction
import dev.aether.feature.widgets.schema.ToggleDarkModeAction
import dev.aether.feature.widgets.schema.ToggleDataAction
import dev.aether.feature.widgets.schema.ToggleDndAction
import dev.aether.feature.widgets.schema.ToggleFlashlightAction
import dev.aether.feature.widgets.schema.ToggleLocationAction
import dev.aether.feature.widgets.schema.ToggleNfcAction
import dev.aether.feature.widgets.schema.TogglePowerSaveAction
import dev.aether.feature.widgets.schema.ToggleRingerAction
import dev.aether.feature.widgets.schema.ToggleStateAction
import dev.aether.feature.widgets.schema.ToggleWifiAction
import dev.aether.feature.widgets.schema.TouchAction
import dev.aether.feature.widgets.schema.VolumeDownAction
import dev.aether.feature.widgets.schema.VolumeUpAction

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
    TOGGLE_WIFI("Toggle Wi-Fi", Icons.Rounded.Wifi),
    TOGGLE_BLUETOOTH("Toggle Bluetooth", Icons.Rounded.Bluetooth),
    TOGGLE_DATA("Toggle Data", Icons.Rounded.CellTower),
    TOGGLE_FLASHLIGHT("Toggle Flashlight", Icons.Rounded.FlashlightOn),
    TOGGLE_AIRPLANE("Airplane Mode", Icons.Rounded.AirplanemodeActive),
    TOGGLE_DND("Do Not Disturb", Icons.Rounded.DoNotDisturbOn),
    TOGGLE_DARK_MODE("Dark Mode", Icons.Rounded.DarkMode),
    TOGGLE_POWER_SAVE("Battery Saver", Icons.Rounded.BatterySaver),
    TOGGLE_AUTO_ROTATE("Auto-Rotate", Icons.Rounded.ScreenRotation),
    TOGGLE_LOCATION("Location", Icons.Rounded.LocationOn),
    TOGGLE_NFC("NFC", Icons.Rounded.Nfc),
    TOGGLE_AUTO_BRIGHTNESS("Auto-Brightness", Icons.Rounded.BrightnessAuto),
    TOGGLE_RINGER("Ringer Mode", Icons.Rounded.NotificationsActive),
    CYCLE_STATE("Cycle State", Icons.Rounded.Loop),
    REFRESH_WEATHER("Refresh Weather", Icons.Rounded.WbSunny),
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
    is ToggleWifiAction -> TouchActionKind.TOGGLE_WIFI
    is ToggleBluetoothAction -> TouchActionKind.TOGGLE_BLUETOOTH
    is ToggleDataAction -> TouchActionKind.TOGGLE_DATA
    is ToggleFlashlightAction -> TouchActionKind.TOGGLE_FLASHLIGHT
    is ToggleAirplaneAction -> TouchActionKind.TOGGLE_AIRPLANE
    is ToggleDndAction -> TouchActionKind.TOGGLE_DND
    is ToggleDarkModeAction -> TouchActionKind.TOGGLE_DARK_MODE
    is TogglePowerSaveAction -> TouchActionKind.TOGGLE_POWER_SAVE
    is ToggleAutoRotateAction -> TouchActionKind.TOGGLE_AUTO_ROTATE
    is ToggleLocationAction -> TouchActionKind.TOGGLE_LOCATION
    is ToggleNfcAction -> TouchActionKind.TOGGLE_NFC
    is ToggleAutoBrightnessAction -> TouchActionKind.TOGGLE_AUTO_BRIGHTNESS
    is ToggleRingerAction -> TouchActionKind.TOGGLE_RINGER
    is CycleStateAction -> TouchActionKind.CYCLE_STATE
    is RefreshWeatherAction -> TouchActionKind.REFRESH_WEATHER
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
    is ToggleWifiAction -> "Toggle Wi-Fi"
    is ToggleBluetoothAction -> "Toggle Bluetooth"
    is ToggleDataAction -> "Toggle Mobile Data"
    is ToggleFlashlightAction -> "Toggle Flashlight"
    is ToggleAirplaneAction -> "Toggle Airplane Mode"
    is ToggleDndAction -> "Toggle DND"
    is ToggleDarkModeAction -> "Toggle Dark Mode"
    is TogglePowerSaveAction -> "Toggle Battery Saver"
    is ToggleAutoRotateAction -> "Toggle Auto-Rotate"
    is ToggleLocationAction -> "Toggle Location"
    is ToggleNfcAction -> "Toggle NFC"
    is ToggleAutoBrightnessAction -> "Toggle Auto-Brightness"
    is ToggleRingerAction -> "Cycle Ringer Mode"
    is CycleStateAction -> {
        val clean = key.trim()
        if (clean.isEmpty()) "Cycle State" else "Cycle · $clean (${count.coerceAtLeast(2)})"
    }
    is RefreshWeatherAction -> "Refresh Weather"
    is ToggleStateAction -> {
        val clean = key.trim()
        if (clean.isEmpty()) "Toggle State" else "Toggle · $clean"
    }
    is RefreshAction -> "Refresh"
}

@Composable
internal fun InlineLayerTapSection(
    state: WidgetBuilderState,
    defaultTapAction: TouchAction?,
    onUseZones: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()

    val selectedIdx = state.selectedLayerIndex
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
    var cycleKeyDraft by remember { mutableStateOf("") }

    val linkedAction = linkedZone?.action
    LaunchedEffect(linkedZone?.id, linkedAction) {
        when (linkedAction) {
            is OpenUriAction -> uriDraft = linkedAction.uri
            is ToggleStateAction -> toggleKeyDraft = linkedAction.key
            is CycleStateAction -> cycleKeyDraft = linkedAction.key
            else -> Unit
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = AetherMotion.expressiveSpatialSpring()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (defaultTapAction != null) {
                val targetLabel = when (defaultTapAction) {
                    is LaunchAppAction -> selectedAppLabels[defaultTapAction.packageName] ?: defaultTapAction.packageName
                    else -> QuickStyleBaker.touchActionToTapOverride(defaultTapAction).label
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AetherColors.SelectionTint)
                        .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.TouchApp,
                            tint = AetherColors.Accent,
                            modifier = Modifier.padding(top = 2.dp).size(16.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            BasicText(
                                text = "Whole-widget tap is active",
                                style = AetherTypography.BodyMedium.copy(
                                    color = AetherColors.LabelPrimary,
                                    fontSize = 13.sp
                                )
                            )
                            BasicText(
                                text = "Taps open '$targetLabel' instead of per-layer zones.",
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.LabelSecondary,
                                    fontSize = 11.5.sp
                                )
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .background(AetherColors.Accent)
                            .tactileClick(pressedScale = 0.96f, onClick = onUseZones)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = "Use Zones",
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.OnAccent,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            IosGroupedSection(title = "On Tap") {
                val subtitle = when {
                    !hasSelection -> "Select a layer first"
                    isLinked && linkedZone != null -> linkedZone.action.displayLabel(selectedAppLabels)
                    isEditingChild -> "Off · links to parent '${selectedLayerName ?: "Group"}'"
                    else -> "Off · not interactive"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        BasicText(
                            text = "Layer Tap Action",
                            style = AetherTypography.BodyMedium.copy(
                                color = AetherColors.LabelPrimary,
                                fontSize = 13.5.sp
                            )
                        )
                        BasicText(
                            text = subtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AetherTypography.Caption.copy(
                                color = if (isLinked) AetherColors.Green else AetherColors.LabelTertiary,
                                fontSize = 11.5.sp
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

                if (hasSelection && linkedZone != null) {
                    val zone = linkedZone
                    val activeKind = zone.action.toKind()

                    HairlineDivider(startIndent = false)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                                TouchActionKind.TOGGLE_WIFI ->
                                                    state.updateSelectedLayerTouchAction(ToggleWifiAction)
                                                TouchActionKind.TOGGLE_BLUETOOTH ->
                                                    state.updateSelectedLayerTouchAction(ToggleBluetoothAction)
                                                TouchActionKind.TOGGLE_DATA ->
                                                    state.updateSelectedLayerTouchAction(ToggleDataAction)
                                                TouchActionKind.TOGGLE_FLASHLIGHT ->
                                                    state.updateSelectedLayerTouchAction(ToggleFlashlightAction)
                                                TouchActionKind.TOGGLE_AIRPLANE ->
                                                    state.updateSelectedLayerTouchAction(ToggleAirplaneAction)
                                                TouchActionKind.TOGGLE_DND ->
                                                    state.updateSelectedLayerTouchAction(ToggleDndAction)
                                                TouchActionKind.TOGGLE_DARK_MODE ->
                                                    state.updateSelectedLayerTouchAction(ToggleDarkModeAction)
                                                TouchActionKind.TOGGLE_POWER_SAVE ->
                                                    state.updateSelectedLayerTouchAction(TogglePowerSaveAction)
                                                TouchActionKind.TOGGLE_AUTO_ROTATE ->
                                                    state.updateSelectedLayerTouchAction(ToggleAutoRotateAction)
                                                TouchActionKind.TOGGLE_LOCATION ->
                                                    state.updateSelectedLayerTouchAction(ToggleLocationAction)
                                                TouchActionKind.TOGGLE_NFC ->
                                                    state.updateSelectedLayerTouchAction(ToggleNfcAction)
                                                TouchActionKind.TOGGLE_AUTO_BRIGHTNESS ->
                                                    state.updateSelectedLayerTouchAction(ToggleAutoBrightnessAction)
                                                TouchActionKind.TOGGLE_RINGER ->
                                                    state.updateSelectedLayerTouchAction(ToggleRingerAction)
                                                TouchActionKind.CYCLE_STATE -> {
                                                    if (zone.action !is CycleStateAction) {
                                                        val initial = cycleKeyDraft.trim().ifEmpty { "tab" }
                                                        cycleKeyDraft = initial
                                                        state.updateSelectedLayerTouchAction(CycleStateAction(initial, 3))
                                                    }
                                                }
                                                TouchActionKind.REFRESH_WEATHER ->
                                                    state.updateSelectedLayerTouchAction(RefreshWeatherAction)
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

                            is CycleStateAction -> {
                                InlineParameterEditor(
                                    label = "Cycle Key",
                                    value = cycleKeyDraft,
                                    placeholder = "tab",
                                    committedValue = current.key,
                                    keyboardType = KeyboardType.Ascii,
                                    onValueChange = { cycleKeyDraft = it },
                                    onApply = {
                                        val clean = cycleKeyDraft.trim()
                                        if (clean.isNotEmpty()) {
                                            haptics.confirm()
                                            cycleKeyDraft = clean
                                            state.updateSelectedLayerTouchAction(
                                                CycleStateAction(clean, current.count.coerceAtLeast(2))
                                            )
                                        }
                                    }
                                )
                            }

                            else -> Unit
                        }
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


