package dev.aether.feature.widgets.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.components.AetherSwitch
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.engine.WidgetStyleApplier
import dev.aether.feature.widgets.model.WidgetFontPreset
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.model.WidgetTapOverride
import dev.aether.feature.widgets.model.WidgetTextCasePreset
import dev.aether.feature.widgets.schema.GradientSpec
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.WidgetCanvasPreset
import dev.aether.feature.widgets.schema.WidgetPreset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val CURATED_ACCENTS = listOf(
    ColorSwatch("White", "#FFFFFF", Color(0xFFFFFFFF)),
    ColorSwatch("Titanium", "#C8C8D0", Color(0xFFC8C8D0)),
    ColorSwatch("Orange", "#FF6A2B", Color(0xFFFF6A2B)),
    ColorSwatch("Emerald", "#30D158", Color(0xFF30D158)),
    ColorSwatch("Gold", "#D4AF37", Color(0xFFD4AF37)),
    ColorSwatch("Ice", "#5AC8FA", Color(0xFF5AC8FA))
)

private val CURATED_SURFACE_TINTS = listOf(
    ColorSwatch("Default", null, null),
    ColorSwatch("Charcoal", "#141416", Color(0xFF141416)),
    ColorSwatch("Espresso", "#1E1916", Color(0xFF1E1916)),
    ColorSwatch("Slate", "#161B22", Color(0xFF161B22)),
    ColorSwatch("Olive", "#181E18", Color(0xFF181E18)),
    ColorSwatch("Midnight", "#121624", Color(0xFF121624))
)

private val CURATED_TEXT_COLORS = listOf(
    ColorSwatch("White", "#FFFFFF", Color(0xFFFFFFFF)),
    ColorSwatch("Ivory", "#E1E0DC", Color(0xFFE1E0DC)),
    ColorSwatch("Silver", "#C7C7CC", Color(0xFFC7C7CC)),
    ColorSwatch("Muted", "#8E8E93", Color(0xFF8E8E93)),
    ColorSwatch("Obsidian", "#111113", Color(0xFF111113))
)

private val CURATED_BORDER_COLORS = listOf(
    ColorSwatch("Off", null, null),
    ColorSwatch("Ivory", "#E1E0DC", Color(0xFFE1E0DC)),
    ColorSwatch("White", "#FFFFFF", Color(0xFFFFFFFF)),
    ColorSwatch("Steel", "#7C7D85", Color(0xFF7C7D85)),
    ColorSwatch("Graphite", "#3A3A40", Color(0xFF3A3A40)),
    ColorSwatch("Amber", "#E5B567", Color(0xFFE5B567))
)

private val GRADIENT_START_HEXES = listOf(
    ColorSwatch("Charcoal", "#141416", Color(0xFF141416)),
    ColorSwatch("Black", "#000000", Color(0xFF000000)),
    ColorSwatch("Slate", "#161B22", Color(0xFF161B22)),
    ColorSwatch("Espresso", "#1E1916", Color(0xFF1E1916)),
    ColorSwatch("Ivory", "#E1E0DC", Color(0xFFE1E0DC))
)

private val GRADIENT_END_HEXES = listOf(
    ColorSwatch("Obsidian", "#0A0A0D", Color(0xFF0A0A0D)),
    ColorSwatch("Graphite", "#2A2A32", Color(0xFF2A2A32)),
    ColorSwatch("Midnight", "#121A2C", Color(0xFF121A2C)),
    ColorSwatch("Warm", "#2C221E", Color(0xFF2C221E)),
    ColorSwatch("Steel", "#4A4B54", Color(0xFF4A4B54))
)

@Composable
internal fun UnifiedWidgetStyleTab(
    state: WidgetBuilderState,
    selectedPinSlot: WidgetSlot,
    pinnedCount: Int,
    wallpaperPalette: WallpaperColorPalette,
    customGlobalFontName: String?,
    customTapAppLabel: String?,
    isParentScrolling: Boolean,
    onSelectPinSlot: (WidgetSlot) -> Unit,
    onAutoMatch: () -> Unit,
    onPickGlobalFont: () -> Unit,
    onOpenGlobalAppPicker: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val preset = state.preset
    val activeSurface = QuickStyleBaker.detectSurfacePreset(preset)
    val bgOpacity = QuickStyleBaker.detectBackgroundOpacity(preset)
    val borderInfo = QuickStyleBaker.detectOuterBorder(preset)
    val candidateTintHexes = remember(wallpaperPalette) {
        (CURATED_SURFACE_TINTS + wallpaperPalette.surfaceTints).mapNotNull { it.hex }
    }
    val detectedTintHex = QuickStyleBaker.detectSurfaceTint(preset, candidateTintHexes)
    val detectedAccentHex = QuickStyleBaker.detectDominantAccent(preset)
    val detectedTextHex = QuickStyleBaker.detectDominantTextColor(preset)
    val detectedFontPreset = QuickStyleBaker.detectGlobalFont(preset)
    val detectedTextOpacity = QuickStyleBaker.detectGlobalTextOpacity(preset)
    val activeTapOverride = QuickStyleBaker.touchActionToTapOverride(preset.defaultTapAction)
    val currentClock12h = WidgetStyleApplier.parseClockFormat(preset.clockFormat)

    var showSurfaceHexInput by remember { mutableStateOf(false) }
    var surfaceHexDraft by remember { mutableStateOf(detectedTintHex ?: "#161B22") }
    var showAccentHexInput by remember { mutableStateOf(false) }
    var accentHexDraft by remember { mutableStateOf(detectedAccentHex ?: "#FF6A2B") }
    var showTextHexInput by remember { mutableStateOf(false) }
    var textHexDraft by remember { mutableStateOf(detectedTextHex ?: "#E1E0DC") }
    var showBorderHexInput by remember { mutableStateOf(false) }
    var borderHexDraft by remember { mutableStateOf(borderInfo?.colorHex ?: "#E1E0DC") }

    // Drag-start baselines so continuous sliders never compound edits or flood the undo stack.
    var bgOpacityBaseline by remember(state) { mutableStateOf<WidgetPreset?>(null) }
    var radiusBaseline by remember(state) { mutableStateOf<WidgetPreset?>(null) }
    var borderBaseline by remember(state) { mutableStateOf<WidgetPreset?>(null) }
    var borderDragColorHex by remember(state) { mutableStateOf<String?>(null) }
    var borderDragOpacity by remember(state) { mutableStateOf<Float?>(null) }
    var textOpacityBaseline by remember(state) { mutableStateOf<WidgetPreset?>(null) }
    var gradAngleBaseline by remember(state) { mutableStateOf<WidgetPreset?>(null) }

    var advancedExpanded by remember { mutableStateOf(false) }
    var scaleContentToFit by remember { mutableStateOf(true) }

    DisposableEffect(state) {
        onDispose {
            state.commitGestureTransaction()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!wallpaperPalette.isEmpty) {
            WallpaperAutoMatchCard(
                palette = wallpaperPalette,
                onAutoMatch = onAutoMatch
            )
        }

        // SURFACE CARD
        StyleSectionCard(title = "SURFACE") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WidgetSurfacePreset.entries.forEach { surfaceOpt ->
                    StudioChip(
                        label = surfaceOpt.label,
                        selected = activeSurface == surfaceOpt,
                        onClick = {
                            bgOpacityBaseline = null
                            state.replacePresetUndoable(
                                QuickStyleBaker.applySurfacePreset(state.preset, surfaceOpt)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            StudioColorRowSection(
                label = "Surface tint",
                swatches = CURATED_SURFACE_TINTS,
                wallpaperSwatches = wallpaperPalette.surfaceTints,
                selectedHex = detectedTintHex,
                showHexInput = showSurfaceHexInput,
                hexDraft = surfaceHexDraft,
                onSelectHex = { hex ->
                    showSurfaceHexInput = false
                    if (hex != null) surfaceHexDraft = hex
                    state.replacePresetUndoable(
                        QuickStyleBaker.applySurfaceTint(state.preset, hex)
                    )
                },
                onToggleHexInput = {
                    surfaceHexDraft = detectedTintHex ?: "#161B22"
                    showSurfaceHexInput = !showSurfaceHexInput
                },
                onHexDraftChange = { surfaceHexDraft = it },
                onApplyHex = { normalized ->
                    if (normalized != null) {
                        surfaceHexDraft = normalized
                        showSurfaceHexInput = false
                        state.replacePresetUndoable(
                            QuickStyleBaker.applySurfaceTint(state.preset, normalized)
                        )
                    } else {
                        onBanner("Enter valid hex like #161B22", AetherBannerTone.ERROR)
                    }
                }
            )

            val liveBgOpacity = bgOpacity
            StudioSliderRow(
                label = "Background opacity",
                valueLabel = "${(liveBgOpacity * 100f).roundToInt()}%",
                value = liveBgOpacity,
                valueRange = 0f..1f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val base = bgOpacityBaseline ?: state.preset.also { bgOpacityBaseline = it }
                    state.beginGestureTransaction()
                    state.replacePresetUndoable(
                        QuickStyleBaker.applyBackgroundOpacity(base, next),
                        inGesture = true
                    )
                },
                onValueChangeFinished = {
                    bgOpacityBaseline = null
                    state.commitGestureTransaction()
                }
            )

            val radiusVal = preset.canvas.cornerRadius.coerceIn(0f, 48f)
            StudioSliderRow(
                label = "Corner Radius",
                valueLabel = "${radiusVal.roundToInt()}dp",
                value = radiusVal,
                valueRange = 0f..48f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val base = radiusBaseline ?: state.preset.also { radiusBaseline = it }
                    state.beginGestureTransaction()
                    state.replacePresetUndoable(
                        QuickStyleBaker.applyCornerRadius(base, next.roundToInt().toFloat()),
                        inGesture = true
                    )
                },
                onValueChangeFinished = {
                    radiusBaseline = null
                    state.commitGestureTransaction()
                }
            )

            val borderW = (borderInfo?.strokeWidth ?: 0f).coerceIn(0f, 4f)
            val borderColorHex = borderInfo?.colorHex ?: "#E1E0DC"
            val borderOpacity = (borderInfo?.opacity ?: 0.36f).coerceIn(0.05f, 1f)
            StudioSliderRow(
                label = "Card Border",
                valueLabel = if (borderW <= 0.05f) "Off" else String.format(Locale.US, "%.1fdp", borderW),
                value = borderW,
                valueRange = 0f..4f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val snapped = (next * 10f).roundToInt() / 10f
                    val effW = if (snapped <= 0.05f) 0f else snapped
                    val base = borderBaseline ?: state.preset.also {
                        borderBaseline = it
                        borderDragColorHex = borderColorHex
                        borderDragOpacity = borderOpacity
                    }
                    state.beginGestureTransaction()
                    state.replacePresetUndoable(
                        QuickStyleBaker.applyCardBorder(
                            preset = base,
                            widthDp = effW,
                            colorHex = borderDragColorHex ?: borderColorHex,
                            opacity = borderDragOpacity ?: borderOpacity
                        ),
                        inGesture = true
                    )
                },
                onValueChangeFinished = {
                    borderBaseline = null
                    borderDragColorHex = null
                    borderDragOpacity = null
                    state.commitGestureTransaction()
                }
            )

            AnimatedVisibility(
                visible = borderInfo != null && borderW > 0.05f,
                enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.standardSpring()),
                exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.standardSpring())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioColorRowSection(
                        label = "Border Color",
                        swatches = CURATED_BORDER_COLORS,
                        wallpaperSwatches = wallpaperPalette.borderColors,
                        selectedHex = borderInfo?.colorHex,
                        showHexInput = showBorderHexInput,
                        hexDraft = borderHexDraft,
                        onSelectHex = { hex ->
                            showBorderHexInput = false
                            if (hex != null) borderHexDraft = hex
                            state.replacePresetUndoable(
                                QuickStyleBaker.applyCardBorder(
                                    preset = state.preset,
                                    widthDp = if (hex == null) 0f else borderW.coerceAtLeast(1f),
                                    colorHex = hex,
                                    opacity = borderOpacity.coerceAtLeast(0.25f)
                                )
                            )
                        },
                        onToggleHexInput = {
                            borderHexDraft = borderInfo?.colorHex ?: "#E1E0DC"
                            showBorderHexInput = !showBorderHexInput
                        },
                        onHexDraftChange = { borderHexDraft = it },
                        onApplyHex = { normalized ->
                            if (normalized != null) {
                                borderHexDraft = normalized
                                showBorderHexInput = false
                                state.replacePresetUndoable(
                                    QuickStyleBaker.applyCardBorder(
                                        preset = state.preset,
                                        widthDp = borderW.coerceAtLeast(1f),
                                        colorHex = normalized,
                                        opacity = borderOpacity.coerceAtLeast(0.25f)
                                    )
                                )
                            } else {
                                onBanner("Enter valid hex like #E1E0DC", AetherBannerTone.ERROR)
                            }
                        }
                    )

                    StudioSliderRow(
                        label = "Border Opacity",
                        valueLabel = "${(borderOpacity * 100f).roundToInt()}%",
                        value = borderOpacity,
                        valueRange = 0.05f..1f,
                        isParentScrolling = isParentScrolling,
                        onValueChange = { next ->
                            val base = borderBaseline ?: state.preset.also { borderBaseline = it }
                            state.beginGestureTransaction()
                            state.replacePresetUndoable(
                                QuickStyleBaker.applyCardBorder(
                                    preset = base,
                                    widthDp = borderW.coerceAtLeast(1f),
                                    colorHex = borderColorHex,
                                    opacity = next
                                ),
                                inGesture = true
                            )
                        },
                        onValueChangeFinished = {
                            borderBaseline = null
                            state.commitGestureTransaction()
                        }
                    )
                }
            }
        }

        // COLORS & TYPOGRAPHY CARD
        StyleSectionCard(title = "COLORS & TYPE") {
            StudioColorRowSection(
                label = "Global Accent",
                swatches = CURATED_ACCENTS,
                wallpaperSwatches = wallpaperPalette.accents,
                selectedHex = detectedAccentHex,
                showHexInput = showAccentHexInput,
                hexDraft = accentHexDraft,
                onSelectHex = { hex ->
                    showAccentHexInput = false
                    if (hex != null) {
                        accentHexDraft = hex
                        state.replacePresetUndoable(
                            QuickStyleBaker.applyGlobalAccent(state.preset, hex)
                        )
                    }
                },
                onToggleHexInput = {
                    accentHexDraft = detectedAccentHex ?: "#FF6A2B"
                    showAccentHexInput = !showAccentHexInput
                },
                onHexDraftChange = { accentHexDraft = it },
                onApplyHex = { normalized ->
                    if (normalized != null) {
                        accentHexDraft = normalized
                        showAccentHexInput = false
                        state.replacePresetUndoable(
                            QuickStyleBaker.applyGlobalAccent(state.preset, normalized)
                        )
                    } else {
                        onBanner("Enter valid hex like #FF6A2B", AetherBannerTone.ERROR)
                    }
                }
            )

            StudioColorRowSection(
                label = "Global Text Color",
                swatches = CURATED_TEXT_COLORS,
                wallpaperSwatches = wallpaperPalette.textColors,
                selectedHex = detectedTextHex,
                showHexInput = showTextHexInput,
                hexDraft = textHexDraft,
                onSelectHex = { hex ->
                    showTextHexInput = false
                    if (hex != null) {
                        textHexDraft = hex
                        state.replacePresetUndoable(
                            QuickStyleBaker.applyGlobalTextColor(state.preset, hex)
                        )
                    }
                },
                onToggleHexInput = {
                    textHexDraft = detectedTextHex ?: "#E1E0DC"
                    showTextHexInput = !showTextHexInput
                },
                onHexDraftChange = { textHexDraft = it },
                onApplyHex = { normalized ->
                    if (normalized != null) {
                        textHexDraft = normalized
                        showTextHexInput = false
                        state.replacePresetUndoable(
                            QuickStyleBaker.applyGlobalTextColor(state.preset, normalized)
                        )
                    } else {
                        onBanner("Enter valid hex like #E1E0DC", AetherBannerTone.ERROR)
                    }
                }
            )

            StudioLabeledSection(
                label = "Global Font",
                trailing = if (detectedFontPreset == WidgetFontPreset.CUSTOM && !customGlobalFontName.isNullOrBlank()) {
                    customGlobalFontName
                } else {
                    null
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        WidgetFontPreset.DEFAULT,
                        WidgetFontPreset.SANS,
                        WidgetFontPreset.LIGHT,
                        WidgetFontPreset.MONO
                    ).forEach { fontOpt ->
                        StudioChip(
                            label = fontOpt.label,
                            selected = detectedFontPreset == fontOpt,
                            onClick = {
                                state.replacePresetUndoable(
                                    QuickStyleBaker.applyGlobalFont(state.preset, fontOpt)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(11.dp))
                        .tactileClick(onClick = onPickGlobalFont)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.Add,
                        tint = AetherColors.Accent,
                        modifier = Modifier.size(16.dp)
                    )
                    BasicText(
                        text = if (detectedFontPreset == WidgetFontPreset.CUSTOM && !customGlobalFontName.isNullOrBlank()) {
                            "Custom · $customGlobalFontName"
                        } else {
                            "Import Font (Google / Local)"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.Accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            StudioLabeledSection(label = "Clock Format") {
                val clockOptions: List<Pair<Boolean?, String>> = listOf(
                    null to "Preset",
                    true to "12h",
                    false to "24h"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    clockOptions.forEach { (value, label) ->
                        StudioChip(
                            label = label,
                            selected = currentClock12h == value,
                            onClick = {
                                state.replacePresetUndoable(
                                    QuickStyleBaker.applyClockFormat(state.preset, value)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // PIN & TAP CARD
        StyleSectionCard(title = "PIN & TAP") {
            StudioLabeledSection(
                label = "Pin Size",
                trailing = if (pinnedCount > 0) "$pinnedCount pinned" else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WidgetSlot.entries.forEach { slot ->
                        StudioChip(
                            label = slot.label,
                            selected = selectedPinSlot == slot,
                            onClick = { onSelectPinSlot(slot) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            StudioLabeledSection(
                label = "On Tap (Whole Widget)",
                trailing = when (val act = preset.defaultTapAction) {
                    is LaunchAppAction -> customTapAppLabel ?: act.packageName
                    null -> "Per-layer zones"
                    else -> null
                }
            ) {
                val tapRows = listOf(
                    listOf(
                        WidgetTapOverride.PRESET to "Use Zones",
                        WidgetTapOverride.CLOCK to "Clock",
                        WidgetTapOverride.CALENDAR to "Calendar"
                    ),
                    listOf(
                        WidgetTapOverride.MUSIC to "Music",
                        WidgetTapOverride.REFRESH to "Refresh",
                        WidgetTapOverride.OPEN_AETHER to "Aether"
                    )
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tapRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { (opt, lbl) ->
                                StudioChip(
                                    label = lbl,
                                    selected = activeTapOverride == opt,
                                    onClick = {
                                        val action = QuickStyleBaker.tapOverrideToTouchAction(opt)
                                        state.replacePresetUndoable(
                                            QuickStyleBaker.applyDefaultTapAction(state.preset, action)
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    val isCustomApp = activeTapOverride == WidgetTapOverride.CUSTOM_APP
                    val currentPkg = (preset.defaultTapAction as? LaunchAppAction)?.packageName
                    val customChipLabel = if (isCustomApp) {
                        "App · ${customTapAppLabel ?: currentPkg ?: "Selected"} (Change)"
                    } else {
                        "Choose App…"
                    }
                    StudioChip(
                        label = customChipLabel,
                        selected = isCustomApp,
                        onClick = onOpenGlobalAppPicker,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // COLLAPSED ADVANCED SECTION
        AdvancedDisclosureSection(
            expanded = advancedExpanded,
            summary = "Canvas size, gradient, opacity & case",
            onToggle = { advancedExpanded = !advancedExpanded }
        ) {
            StudioLabeledSection(label = "Canvas Size Preset") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WidgetCanvasPreset.entries.forEach { sizePreset ->
                        val isSelected = abs(preset.canvas.width - sizePreset.width) <= 2f &&
                            abs(preset.canvas.height - sizePreset.height) <= 2f
                        StudioChip(
                            label = sizePreset.label,
                            selected = isSelected,
                            onClick = {
                                state.resizeCanvasPreset(sizePreset, scaleContentToFit = scaleContentToFit)
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioChip(
                        label = "Scale Content to Fit",
                        selected = scaleContentToFit,
                        onClick = { scaleContentToFit = true },
                        modifier = Modifier.weight(1f)
                    )
                    StudioChip(
                        label = "Keep Centered",
                        selected = !scaleContentToFit,
                        onClick = { scaleContentToFit = false },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Canvas Background Gradient
            val gradEnabled = preset.canvas.backgroundGradient != null
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BasicText(
                    text = "Canvas Background Gradient",
                    style = AetherTypography.Caption.copy(
                        color = AetherColors.LabelSecondary,
                        fontWeight = FontWeight.Medium
                    )
                )
                AetherSwitch(
                    checked = gradEnabled,
                    onCheckedChange = { enabled ->
                        state.updateCanvas { current ->
                            if (!enabled) {
                                current.copy(backgroundGradient = null)
                            } else {
                                val alpha = bgOpacity.let { if (it <= 0.01f) 1f else it }
                                val start = withHexAlpha(current.backgroundColor, alpha)
                                val end = withHexAlpha("#2A2A32", alpha)
                                current.copy(
                                    backgroundGradient = GradientSpec(
                                        type = "linear",
                                        angle = 135f,
                                        colors = listOf(start, end)
                                    )
                                )
                            }
                        }
                    }
                )
            }

            AnimatedVisibility(
                visible = gradEnabled,
                enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.standardSpring()),
                exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.standardSpring())
            ) {
                val grad = preset.canvas.backgroundGradient ?: GradientSpec(colors = listOf("#141416", "#2A2A32"))
                val startHex = grad.colors.getOrNull(0) ?: "#141416"
                val endHex = grad.colors.getOrNull(1) ?: "#2A2A32"
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("linear" to "Linear", "radial" to "Radial", "sweep" to "Sweep").forEach { (id, lbl) ->
                            StudioChip(
                                label = lbl,
                                selected = grad.type.equals(id, ignoreCase = true),
                                onClick = {
                                    state.updateCanvas { cur ->
                                        cur.backgroundGradient?.let { g ->
                                            cur.copy(backgroundGradient = g.copy(type = id))
                                        } ?: cur
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    StudioLabeledSection(label = "Gradient Start") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GRADIENT_START_HEXES.forEach { sw ->
                                ColorDotButton(
                                    swatch = sw,
                                    selected = sw.hex != null && startHex.endsWith(sw.hex.removePrefix("#"), ignoreCase = true),
                                    onClick = {
                                        val h = sw.hex ?: return@ColorDotButton
                                        val effA = bgOpacity.let { if (it <= 0.01f) 1f else it }
                                        val updated = withHexAlpha(h, effA)
                                        state.updateCanvas { cur ->
                                            val g = cur.backgroundGradient ?: return@updateCanvas cur
                                            cur.copy(backgroundGradient = g.copy(colors = listOf(updated, g.colors.getOrElse(1) { endHex })))
                                        }
                                    }
                                )
                            }
                        }
                    }
                    StudioLabeledSection(label = "Gradient End") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GRADIENT_END_HEXES.forEach { sw ->
                                ColorDotButton(
                                    swatch = sw,
                                    selected = sw.hex != null && endHex.endsWith(sw.hex.removePrefix("#"), ignoreCase = true),
                                    onClick = {
                                        val h = sw.hex ?: return@ColorDotButton
                                        val effA = bgOpacity.let { if (it <= 0.01f) 1f else it }
                                        val updated = withHexAlpha(h, effA)
                                        state.updateCanvas { cur ->
                                            val g = cur.backgroundGradient ?: return@updateCanvas cur
                                            cur.copy(backgroundGradient = g.copy(colors = listOf(g.colors.getOrElse(0) { startHex }, updated)))
                                        }
                                    }
                                )
                            }
                        }
                    }
                    if (!grad.type.equals("radial", ignoreCase = true)) {
                        StudioSliderRow(
                            label = "Gradient Angle",
                            valueLabel = "${grad.angle.roundToInt()}°",
                            value = grad.angle.coerceIn(0f, 360f),
                            valueRange = 0f..360f,
                            isParentScrolling = isParentScrolling,
                            onValueChange = { next ->
                                val base = gradAngleBaseline ?: state.preset.also { gradAngleBaseline = it }
                                val baseGrad = base.canvas.backgroundGradient ?: return@StudioSliderRow
                                state.beginGestureTransaction()
                                state.replacePresetUndoable(
                                    base.copy(
                                        canvas = base.canvas.copy(
                                            backgroundGradient = baseGrad.copy(angle = next.roundToInt().toFloat())
                                        )
                                    ),
                                    inGesture = true
                                )
                            },
                            onValueChangeFinished = {
                                gradAngleBaseline = null
                                state.commitGestureTransaction()
                            }
                        )
                    }
                }
            }

            StudioSliderRow(
                label = "Global Text Opacity",
                valueLabel = "${(detectedTextOpacity * 100f).roundToInt()}%",
                value = detectedTextOpacity,
                valueRange = 0.15f..1f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val base = textOpacityBaseline ?: state.preset.also { textOpacityBaseline = it }
                    state.beginGestureTransaction()
                    state.replacePresetUndoable(
                        QuickStyleBaker.applyGlobalTextOpacity(base, next),
                        inGesture = true
                    )
                },
                onValueChangeFinished = {
                    textOpacityBaseline = null
                    state.commitGestureTransaction()
                }
            )

            StudioLabeledSection(label = "Text Case (All Text Layers)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        WidgetTextCasePreset.UPPER to "UPPERCASE",
                        WidgetTextCasePreset.NORMAL to "Normal Case"
                    ).forEach { (caseOpt, label) ->
                        StudioChip(
                            label = label,
                            selected = false,
                            onClick = {
                                state.replacePresetUndoable(
                                    QuickStyleBaker.applyGlobalTextCase(state.preset, caseOpt)
                                )
                                onBanner("Applied $label to all text layers", AetherBannerTone.INFO)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StyleSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AetherColors.SurfaceSecondary.copy(alpha = 0.72f))
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BasicText(
            text = title,
            style = AetherTypography.SectionTitle.copy(
                fontSize = 10.5.sp,
                letterSpacing = 0.7.sp
            )
        )
        content()
    }
}

@Composable
internal fun AdvancedDisclosureSection(
    expanded: Boolean,
    summary: String? = null,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptics = rememberAetherHaptics()
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "advancedChevron"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AetherColors.SurfaceElevated)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .tactileClick(pressedScale = 0.985f) {
                    haptics.tick()
                    onToggle()
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                BasicText(
                    text = "Advanced",
                    style = AetherTypography.BodyMedium.copy(
                        color = AetherColors.LabelPrimary,
                        fontSize = 13.5.sp
                    )
                )
                if (!expanded && !summary.isNullOrBlank()) {
                    BasicText(
                        text = summary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.LabelTertiary,
                            fontSize = 11.sp
                        )
                    )
                }
            }
            AetherIcon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                tint = AetherColors.LabelSecondary,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(chevronRot)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.expressiveSpatialSpring()),
            exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.expressiveSpatialSpring())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(AetherColors.Hairline)
                )
                content()
            }
        }
    }
}

@Composable
internal fun WallpaperAutoMatchCard(
    palette: WallpaperColorPalette,
    onAutoMatch: () -> Unit
) {
    val previewDots = remember(palette) {
        listOfNotNull(
            palette.surfaceTints.firstOrNull()?.color,
            palette.accents.firstOrNull()?.color,
            palette.textColors.firstOrNull()?.color,
            palette.borderColors.firstOrNull()?.color
        )
    }
    val metaLabel = remember(palette.source, palette.tone) {
        when {
            palette.source == WallpaperPaletteSource.SYSTEM_FALLBACK &&
                palette.tone == WallpaperPaletteTone.MONOCHROME -> "Monochrome · System"
            palette.source == WallpaperPaletteSource.SYSTEM_FALLBACK -> "System fallback"
            palette.tone == WallpaperPaletteTone.MONOCHROME -> "Monochrome"
            palette.tone == WallpaperPaletteTone.NEUTRAL_ACCENT -> "Neutral + Accent"
            else -> "Sampled"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            BasicText(
                text = "Wallpaper palette",
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    previewDots.forEach { dotCol ->
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(dotCol)
                                .border(0.5.dp, AetherColors.Outline, CircleShape)
                        )
                    }
                }
                BasicText(
                    text = metaLabel,
                    style = AetherTypography.TabLabel.copy(
                        color = AetherColors.LabelSecondary,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(AetherColors.Accent)
                .tactileClick(pressedScale = 0.95f, onClick = onAutoMatch)
                .padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            AetherIcon(
                imageVector = Icons.Rounded.AutoAwesome,
                tint = AetherColors.OnAccent,
                modifier = Modifier.size(14.dp)
            )
            BasicText(
                text = "Auto Match",
                style = AetherTypography.TabLabel.copy(
                    color = AetherColors.OnAccent,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
internal fun StudioColorRowSection(
    label: String,
    swatches: List<ColorSwatch>,
    wallpaperSwatches: List<ColorSwatch> = emptyList(),
    selectedHex: String?,
    showHexInput: Boolean,
    hexDraft: String,
    onSelectHex: (String?) -> Unit,
    onToggleHexInput: () -> Unit,
    onHexDraftChange: (String) -> Unit,
    onApplyHex: (String?) -> Unit
) {
    val allSwatches = remember(swatches, wallpaperSwatches) { swatches + wallpaperSwatches }
    StudioLabeledSection(
        label = label,
        trailing = selectedHex?.uppercase() ?: "Preset"
    ) {
        val scrollState = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(end = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            swatches.forEach { swatch ->
                val isSelected = if (swatch.hex == null) {
                    selectedHex.isNullOrBlank()
                } else {
                    selectedHex.equals(swatch.hex, ignoreCase = true)
                }
                ColorDotButton(
                    swatch = swatch,
                    selected = isSelected,
                    onClick = { onSelectHex(swatch.hex) }
                )
            }

            if (wallpaperSwatches.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(AetherColors.Outline)
                )
                wallpaperSwatches.forEach { swatch ->
                    val isSelected = selectedHex.equals(swatch.hex, ignoreCase = true)
                    ColorDotButton(
                        swatch = swatch,
                        selected = isSelected,
                        onClick = { onSelectHex(swatch.hex) }
                    )
                }
            }

            val isCustomHexSelected = !selectedHex.isNullOrBlank() &&
                allSwatches.none { it.hex.equals(selectedHex, ignoreCase = true) }
            val hexActive = showHexInput || isCustomHexSelected
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .tactileClick(onClick = onToggleHexInput),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (hexActive) AetherColors.Accent
                            else AetherColors.SurfaceSecondary
                        )
                        .border(0.5.dp, AetherColors.Hairline, CircleShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = "#HEX",
                        style = AetherTypography.TabLabel.copy(
                            color = if (hexActive) AetherColors.OnAccent else AetherColors.LabelPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (hexActive) FontWeight.Bold else FontWeight.SemiBold
                        )
                    )
                }
            }
        }
            if (scrollState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .height(48.dp)
                        .background(
                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                listOf(Color.Transparent, AetherColors.SurfaceElevated)
                            )
                        )
                )
            }
        }

        if (showHexInput) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicTextField(
                    value = hexDraft,
                    onValueChange = { raw ->
                        if (raw.length <= 9) onHexDraftChange(raw.uppercase())
                    },
                    singleLine = true,
                    cursorBrush = SolidColor(AetherColors.Accent),
                    textStyle = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary, fontSize = 13.sp),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(AetherColors.Accent)
                        .tactileClick { onApplyHex(normalizeHex(hexDraft)) },
                    contentAlignment = Alignment.Center
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.Check,
                        tint = AetherColors.OnAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun StudioLabeledSection(
    label: String,
    trailing: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicText(
                text = label,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelSecondary,
                    fontWeight = FontWeight.Medium
                )
            )
            if (!trailing.isNullOrBlank()) {
                BasicText(
                    text = trailing,
                    style = AetherTypography.Caption.copy(
                        color = AetherColors.LabelTertiary
                    )
                )
            }
        }
        content()
    }
}

@Composable
internal fun StudioChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val bg by animateColorAsState(
        targetValue = if (selected) AetherColors.Accent else AetherColors.SurfaceSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "studioChipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "studioChipFg"
    )
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 9.dp
            selected -> 20.dp
            else -> 13.dp
        },
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "studioChipCorner"
    )
    val shape = RoundedCornerShape(corner)

    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(bg)
            .border(
                width = 0.5.dp,
                color = if (selected) Color.Transparent else AetherColors.Hairline,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = fg)
            ) {
                if (!selected) haptics.tick()
                onClick()
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.Caption.copy(
                color = fg,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        )
    }
}

@Composable
internal fun ColorDotButton(
    swatch: ColorSwatch,
    selected: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberAetherHaptics()
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) AetherColors.Accent else AetherColors.Outline,
                shape = CircleShape
            )
            .padding(3.dp)
            .clip(CircleShape)
            .background(swatch.color ?: AetherColors.SurfaceSecondary)
            .tactileClick(pressedScale = 0.92f) {
                if (!selected) haptics.tick()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (swatch.color == null) {
            BasicText(
                text = "×",
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelPrimary.copy(alpha = 0.78f),
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
internal fun StudioSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    isParentScrolling: Boolean = false,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {}
) {
    val isBipolar = valueRange.start < 0f && valueRange.endInclusive > 0f
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicText(
                text = label,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelSecondary,
                    fontWeight = FontWeight.Medium
                )
            )
            BasicText(
                text = valueLabel,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
        ExpressiveSlider(
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            centerZero = isBipolar,
            hapticDetents = if (isBipolar) 0 else 10,
            isParentScrolling = isParentScrolling,
            allowTapToSeek = false
        )
    }
}

internal fun normalizeHex(input: String): String? {
    val trimmed = input.trim().removePrefix("#")
    if (trimmed.length != 6 && trimmed.length != 8) return null
    if (!trimmed.all { it.isDigit() || it.uppercaseChar() in 'A'..'F' }) return null
    return "#${trimmed.uppercase()}"
}
