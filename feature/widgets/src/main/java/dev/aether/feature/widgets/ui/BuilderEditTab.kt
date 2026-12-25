package dev.aether.feature.widgets.ui

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosSwitch
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.engine.SvgPathParser
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.schema.GradientSpec
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.ShadowSpec
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private data class BuilderSwatch(
    val label: String,
    val hex: String?,
    val isTransparent: Boolean = false
)

private val GRADIENT_END_SWATCHES = listOf(
    BuilderSwatch("Obsidian", "#0A0A0D"),
    BuilderSwatch("Graphite", "#2A2A32"),
    BuilderSwatch("Midnight", "#121A2C"),
    BuilderSwatch("Warm", "#2C221E"),
    BuilderSwatch("Steel", "#4A4B54"),
    BuilderSwatch("Ivory", "#E1E0DC")
)

private val LAYER_COLOR_SWATCHES = listOf(
    BuilderSwatch("Ivory", "#E1E0DC"),
    BuilderSwatch("White", "#FFFFFF"),
    BuilderSwatch("Muted", "#989792"),
    BuilderSwatch("Graphite", "#26262C"),
    BuilderSwatch("Obsidian", "#0B0B0D"),
    BuilderSwatch("Orange", "#FF6A2B"),
    BuilderSwatch("Ice", "#5AC8FA"),
    BuilderSwatch("Green", "#7FD99B")
)

private val TEXT_FILL_SWATCHES = listOf(
    BuilderSwatch("Hollow", "#00000000", isTransparent = true),
    BuilderSwatch("Ivory", "#E1E0DC"),
    BuilderSwatch("White", "#FFFFFF"),
    BuilderSwatch("Muted", "#989792"),
    BuilderSwatch("Graphite", "#26262C"),
    BuilderSwatch("Obsidian", "#0B0B0D"),
    BuilderSwatch("Orange", "#FF6A2B"),
    BuilderSwatch("Ice", "#5AC8FA"),
    BuilderSwatch("Green", "#7FD99B")
)

private val SHADOW_COLOR_SWATCHES = listOf(
    BuilderSwatch("Soft Black", "#66000000"),
    BuilderSwatch("Deep Black", "#B3000000"),
    BuilderSwatch("Ivory Glow", "#88E1E0DC"),
    BuilderSwatch("White Glow", "#88FFFFFF"),
    BuilderSwatch("Orange Glow", "#88FF6A2B"),
    BuilderSwatch("Ice Glow", "#885AC8FA"),
    BuilderSwatch("Green Glow", "#887FD99B")
)

private val TRACK_COLOR_SWATCHES = listOf(
    BuilderSwatch("None", null),
    BuilderSwatch("Dark", "#FF2A2A30"),
    BuilderSwatch("Subtle", "#33FFFFFF"),
    BuilderSwatch("Smoke", "#22E1E0DC"),
    BuilderSwatch("Charcoal", "#FF1B1B1F")
)

private val TINT_SWATCHES = listOf(
    BuilderSwatch("None", null),
    BuilderSwatch("Ivory", "#E1E0DC"),
    BuilderSwatch("White", "#FFFFFF"),
    BuilderSwatch("Muted", "#989792"),
    BuilderSwatch("Orange", "#FF6A2B"),
    BuilderSwatch("Ice", "#5AC8FA"),
    BuilderSwatch("Green", "#7FD99B")
)

private val SHAPE_KINDS = listOf(
    "rect" to "Rect",
    "pill" to "Pill",
    "circle" to "Circle",
    "triangle" to "Triangle",
    "right_triangle" to "Right Tri",
    "hexagon" to "Hexagon",
    "slice" to "Slice",
    "arc" to "Arc",
    "bar" to "Bar",
    "line" to "Line"
)

private data class BlendModeGroup(
    val title: String,
    val modes: List<Pair<String, String>>
)

private val BLEND_MODE_GROUPS = listOf(
    BlendModeGroup(
        title = "Basic",
        modes = listOf(
            "normal" to "Normal",
            "clear" to "Cutout"
        )
    ),
    BlendModeGroup(
        title = "Darken",
        modes = listOf(
            "darken" to "Darken",
            "multiply" to "Multiply",
            "color_burn" to "Color Burn"
        )
    ),
    BlendModeGroup(
        title = "Lighten",
        modes = listOf(
            "lighten" to "Lighten",
            "screen" to "Screen",
            "color_dodge" to "Color Dodge",
            "plus" to "Plus (Add)"
        )
    ),
    BlendModeGroup(
        title = "Contrast",
        modes = listOf(
            "overlay" to "Overlay",
            "soft_light" to "Soft Light",
            "hard_light" to "Hard Light"
        )
    ),
    BlendModeGroup(
        title = "Comparative",
        modes = listOf(
            "difference" to "Difference",
            "exclusion" to "Exclusion"
        )
    ),
    BlendModeGroup(
        title = "Color (HSL)",
        modes = listOf(
            "hue" to "Hue",
            "saturation" to "Saturation",
            "color" to "Color",
            "luminosity" to "Luminosity"
        )
    )
)

private val BLEND_MODE_LABELS: Map<String, String> =
    BLEND_MODE_GROUPS.flatMap { it.modes }.toMap()

private fun blendModeLabel(id: String): String {
    val key = id.trim().lowercase(Locale.US).ifEmpty { "normal" }
    val normalized = when (key) {
        "cutout" -> "clear"
        "add", "linear_dodge" -> "plus"
        else -> key
    }
    return BLEND_MODE_LABELS[normalized] ?: "Normal"
}

private val GRADIENT_TYPES = listOf(
    "linear" to "Linear",
    "radial" to "Radial",
    "sweep" to "Sweep"
)

private val STROKE_CAPS = listOf(
    "round" to "Round",
    "butt" to "Butt",
    "square" to "Square"
)

private val PROGRESS_TOKENS = listOf(
    null to "None",
    "{{battery_pct}}" to "Battery",
    "{{ram_pct}}" to "RAM",
    "{{storage_pct}}" to "Storage",
    "{{media_pct}}" to "Media",
    "{{volume_media_pct}}" to "Volume",
    "{{brightness_pct}}" to "Brightness",
    "{{day_pct}}" to "Day",
    "{{month_pct}}" to "Month",
    "{{year_pct}}" to "Year"
)

private val TEXT_WEIGHTS = listOf(
    "light" to "Light",
    "normal" to "Normal",
    "medium" to "Medium",
    "semibold" to "Semibold",
    "bold" to "Bold",
    "mono" to "Mono"
)

private val TEXT_ALIGNS = listOf(
    "left" to "Left",
    "center" to "Center",
    "right" to "Right"
)

private val VERTICAL_ALIGNS = listOf(
    "top" to "Top",
    "center" to "Middle",
    "bottom" to "Bottom"
)

private val IMAGE_SCALES = listOf(
    "crop" to "Crop",
    "fit" to "Fit"
)

private val LocalBuilderQuickColors = compositionLocalOf<List<String>> { emptyList() }
private val LocalRecordRecentColor = compositionLocalOf<(String?) -> Unit> { {} }

@Composable
internal fun BuilderEditTab(
    state: WidgetBuilderState,
    isParentScrolling: Boolean,
    selectedPinSlot: WidgetSlot,
    pinnedCount: Int,
    wallpaperPalette: WallpaperColorPalette = WallpaperColorPalette(),
    customGlobalFontName: String? = null,
    customTapAppLabel: String? = null,
    onSelectPinSlot: (WidgetSlot) -> Unit = {},
    onAutoMatch: () -> Unit = {},
    onPickGlobalFont: () -> Unit = {},
    onOpenGlobalAppPicker: () -> Unit = {},
    onUseZonesForWholeWidget: () -> Unit = {},
    onPickImage: () -> Unit,
    onPickShapeImage: () -> Unit = {},
    onPickFont: () -> Unit = {},
    weatherCity: String = "",
    calendarGranted: Boolean = false,
    onSetWeatherCity: (String) -> Unit = {},
    onRefreshWeather: () -> Unit = {},
    onRequestCalendarPermission: () -> Unit = {},
    onBanner: (String, AetherBannerTone) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedPath = state.selectedPath
    val selectedLayer = state.selectedLayer
    val layerKey = selectedPath?.joinToString(".") ?: "canvas"
    var showTokenSheet by remember { mutableStateOf(false) }
    val wallpaperColors = remember(wallpaperPalette) {
        (wallpaperPalette.accents + wallpaperPalette.surfaceTints + wallpaperPalette.textColors)
            .mapNotNull { it.hex }
            .distinct()
            .take(8)
    }
    val mergedQuickColors = remember(state.recentColors, wallpaperColors) {
        (state.recentColors + wallpaperColors).distinct().take(10)
    }

    LaunchedEffect(layerKey, selectedLayer is TextLayer) {
        if (selectedLayer !is TextLayer) {
            showTokenSheet = false
        }
    }

    CompositionLocalProvider(
        LocalBuilderQuickColors provides mergedQuickColors,
        LocalRecordRecentColor provides { hex -> state.recordRecentColor(hex) }
    ) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val parentPath = selectedPath?.takeIf { it.size >= 2 }?.dropLast(1)
        val parentGroup = parentPath?.let { LayerTransformEngine.getLayerAtPath(state.preset, it) as? GroupLayer }
        if (parentPath != null && parentGroup != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AetherColors.SelectionTint)
                    .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BasicText(
                    text = "Editing item inside ${parentGroup.name.ifBlank { "Group" }}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.Caption.copy(
                        color = AetherColors.LabelPrimary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp
                    ),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AetherColors.SurfaceElevated)
                        .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.6f), CircleShape)
                        .tactileClick(pressedScale = 0.94f) {
                            state.selectPath(parentPath)
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    BasicText(
                        text = "Select Group",
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.Accent,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }

        when (selectedLayer) {
            null -> UnifiedWidgetStyleTab(
                state = state,
                selectedPinSlot = selectedPinSlot,
                pinnedCount = pinnedCount,
                wallpaperPalette = wallpaperPalette,
                customGlobalFontName = customGlobalFontName,
                customTapAppLabel = customTapAppLabel,
                isParentScrolling = isParentScrolling,
                onSelectPinSlot = onSelectPinSlot,
                onAutoMatch = onAutoMatch,
                onPickGlobalFont = onPickGlobalFont,
                onOpenGlobalAppPicker = onOpenGlobalAppPicker,
                onBanner = onBanner
            )

            is ShapeLayer -> ShapeEditSection(
                layer = selectedLayer,
                layerKey = layerKey,
                state = state,
                isParentScrolling = isParentScrolling,
                onPickShapeImage = onPickShapeImage,
                onUseZonesForWholeWidget = onUseZonesForWholeWidget,
                onBanner = onBanner
            )

            is TextLayer -> TextEditSection(
                layer = selectedLayer,
                layerKey = layerKey,
                state = state,
                isParentScrolling = isParentScrolling,
                onOpenTokenPicker = { showTokenSheet = true },
                onPickFont = onPickFont,
                onUseZonesForWholeWidget = onUseZonesForWholeWidget,
                onBanner = onBanner
            )

            is ImageLayer -> ImageEditSection(
                layer = selectedLayer,
                layerKey = layerKey,
                state = state,
                isParentScrolling = isParentScrolling,
                onPickImage = onPickImage,
                onUseZonesForWholeWidget = onUseZonesForWholeWidget,
                onBanner = onBanner
            )

            is PathLayer -> PathEditSection(
                layer = selectedLayer,
                layerKey = layerKey,
                state = state,
                isParentScrolling = isParentScrolling,
                onUseZonesForWholeWidget = onUseZonesForWholeWidget,
                onBanner = onBanner
            )

            is GroupLayer -> GroupEditSection(
                layer = selectedLayer,
                layerKey = layerKey,
                state = state,
                isParentScrolling = isParentScrolling,
                onUseZonesForWholeWidget = onUseZonesForWholeWidget,
                onBanner = onBanner
            )
        }
    }

    TokenPickerSheet(
        visible = showTokenSheet && selectedLayer is TextLayer,
        weatherCity = weatherCity,
        calendarGranted = calendarGranted,
        onSetWeatherCity = onSetWeatherCity,
        onRefreshWeather = onRefreshWeather,
        onRequestCalendarPermission = onRequestCalendarPermission,
        onInsertToken = { token ->
            showTokenSheet = false
            state.updateSelectedLayer { current ->
                if (current is TextLayer) {
                    val nextText = if (current.text.trim() == "Text") token else current.text + token
                    current.copy(text = nextText)
                } else {
                    current
                }
            }
        },
        onDismiss = { showTokenSheet = false }
    )
    }
}

@Composable
private fun ShapeEditSection(
    layer: ShapeLayer,
    layerKey: String,
    state: WidgetBuilderState,
    isParentScrolling: Boolean,
    onPickShapeImage: () -> Unit,
    onUseZonesForWholeWidget: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val kind = layer.shape.lowercase(Locale.US)
    val supportsGradient = kind != "line" && kind != "arc"
    val isProgressKind = kind == "arc" || kind == "bar" || kind == "slice"
    val supportsCorner = kind == "rect" || kind == "bar"
    val hasFillImage = supportsGradient && !layer.fillImage.isNullOrBlank()
    val gradientEnabled = supportsGradient && !hasFillImage && layer.fillGradient != null
    val solidFillMode = !gradientEnabled && !hasFillImage

    BuilderSection(title = "Shape") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SHAPE_KINDS.forEach { (id, label) ->
                BuilderChip(
                    label = label,
                    selected = kind == id,
                    onClick = {
                        state.updateSelectedLayer { current ->
                            if (current !is ShapeLayer) return@updateSelectedLayer current
                            when (id) {
                                "line" -> current.copy(
                                    shape = id,
                                    fillGradient = null,
                                    strokeColor = current.strokeColor ?: current.fillColor ?: "#E1E0DC",
                                    strokeWidth = current.strokeWidth.coerceAtLeast(2f)
                                )
                                "arc" -> current.copy(
                                    shape = id,
                                    fillGradient = null,
                                    strokeColor = current.strokeColor ?: current.fillColor ?: "#E1E0DC",
                                    strokeWidth = current.strokeWidth.coerceAtLeast(6f),
                                    trackColor = current.trackColor ?: "#FF2A2A30"
                                )
                                "bar" -> current.copy(
                                    shape = id,
                                    fillColor = current.fillColor ?: "#E1E0DC",
                                    trackColor = current.trackColor ?: "#FF2A2A30"
                                )
                                "slice" -> current.copy(
                                    shape = id,
                                    fillColor = current.fillColor ?: "#E1E0DC",
                                    sweepAngle = if (current.sweepAngle >= 360f) 270f else current.sweepAngle
                                )
                                "triangle", "right_triangle", "hexagon" -> current.copy(
                                    shape = id,
                                    fillColor = current.fillColor
                                        ?: if (current.strokeColor == null) "#E1E0DC" else null
                                )
                                else -> current.copy(shape = id)
                            }
                        }
                    }
                )
            }
        }
    }

    if (supportsGradient) {
        BuilderSection(title = "Fill Type") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BuilderChip(
                    label = "Color",
                    selected = solidFillMode,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.updateSelectedLayer { current ->
                            if (current !is ShapeLayer) return@updateSelectedLayer current
                            current.copy(
                                fillGradient = null,
                                fillImage = null,
                                fillColor = current.fillColor ?: "#FF2E2E36"
                            )
                        }
                    }
                )
                BuilderChip(
                    label = "Gradient",
                    selected = gradientEnabled,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.updateSelectedLayer { current ->
                            if (current !is ShapeLayer) return@updateSelectedLayer current
                            current.copy(
                                fillImage = null,
                                fillGradient = current.fillGradient ?: GradientSpec(
                                    type = "linear",
                                    angle = 135f,
                                    colors = listOf(current.fillColor ?: "#E1E0DC", "#3A3A44")
                                )
                            )
                        }
                    }
                )
                BuilderChip(
                    label = "Image",
                    selected = hasFillImage,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.updateSelectedLayer { current ->
                            if (current !is ShapeLayer) return@updateSelectedLayer current
                            current.copy(
                                fillColor = null,
                                fillGradient = null,
                                fillImage = current.fillImage ?: "{{media_art}}"
                            )
                        }
                    }
                )
            }
        }
    }

    if (solidFillMode) {
        BuilderColorSection(
            title = "Fill Color",
            currentHex = layer.fillColor,
            swatches = LAYER_COLOR_SWATCHES,
            nullable = true,
            ignoreAlphaForMatch = true,
            resetKey = "shape_fill_$layerKey",
            isParentScrolling = isParentScrolling,
            onBanner = onBanner,
            onSelectColor = { hex ->
                state.updateSelectedLayer { current ->
                    if (current !is ShapeLayer) return@updateSelectedLayer current
                    if (hex == null) {
                        current.copy(fillColor = null)
                    } else {
                        val curAlpha = extractHexAlpha(current.fillColor, 1f).let { if (it <= 0.005f) 1f else it }
                        current.copy(fillColor = withHexAlpha(hex, curAlpha))
                    }
                }
            },
            onApplyHex = { normalized ->
                state.updateSelectedLayer { current ->
                    if (current is ShapeLayer) current.copy(fillColor = normalized) else current
                }
            },
            onPreviewHex = { normalized ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is ShapeLayer) current.copy(fillColor = normalized) else current
                }
            },
            onCommitHex = { state.commitGestureTransaction() }
        )

        if (!layer.fillColor.isNullOrBlank()) {
            val fillAlpha = extractHexAlpha(layer.fillColor, 1f)
            BuilderSliderRow(
                label = "Fill Opacity",
                valueLabel = "${(fillAlpha * 100f).roundToInt()}%",
                value = fillAlpha,
                valueRange = 0f..1f,
                hapticDetents = 10,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is ShapeLayer && !current.fillColor.isNullOrBlank()) {
                            current.copy(fillColor = withHexAlpha(current.fillColor, next))
                        } else current
                    }
                },
                onValueChangeFinished = { state.commitGestureTransaction() }
            )
        }
    }

    if (gradientEnabled) {
        val grad = layer.fillGradient ?: GradientSpec(
            colors = listOf(layer.fillColor ?: "#E1E0DC", "#3A3A44")
        )
        val startHex = grad.colors.getOrNull(0) ?: (layer.fillColor ?: "#E1E0DC")
        val endHex = grad.colors.getOrNull(1) ?: "#3A3A44"

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BuilderSection(title = "Gradient Type") {
                GradientTypeRow(grad.type) { type ->
                    state.updateSelectedLayer { current ->
                        if (current !is ShapeLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: return@updateSelectedLayer current
                        current.copy(fillGradient = g.copy(type = type))
                    }
                }
            }
            BuilderSwatchStripSection(
                title = "Gradient Start",
                currentHex = startHex,
                swatches = LAYER_COLOR_SWATCHES,
                onSelect = { hex ->
                    if (hex == null) return@BuilderSwatchStripSection
                    state.updateSelectedLayer { current ->
                        if (current !is ShapeLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: GradientSpec(colors = listOf(hex, endHex))
                        current.copy(fillGradient = g.copy(colors = listOf(hex, g.colors.getOrElse(1) { endHex })))
                    }
                }
            )
            BuilderSwatchStripSection(
                title = "Gradient End",
                currentHex = endHex,
                swatches = GRADIENT_END_SWATCHES,
                onSelect = { hex ->
                    if (hex == null) return@BuilderSwatchStripSection
                    state.updateSelectedLayer { current ->
                        if (current !is ShapeLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: GradientSpec(colors = listOf(startHex, hex))
                        current.copy(fillGradient = g.copy(colors = listOf(g.colors.getOrElse(0) { startHex }, hex)))
                    }
                }
            )
            if (!grad.type.equals("radial", ignoreCase = true)) {
                BuilderSliderRow(
                    label = "Angle",
                    valueLabel = "${grad.angle.roundToInt()}°",
                    value = grad.angle.coerceIn(0f, 360f),
                    valueRange = 0f..360f,
                    hapticDetents = 12,
                    isParentScrolling = isParentScrolling,
                    onValueChange = { next ->
                        state.beginGestureTransaction()
                        state.updateSelectedLayer(inGesture = true) { current ->
                            if (current !is ShapeLayer) return@updateSelectedLayer current
                            val g = current.fillGradient ?: return@updateSelectedLayer current
                            current.copy(fillGradient = g.copy(angle = next.roundToInt().toFloat()))
                        }
                    },
                    onValueChangeFinished = { state.commitGestureTransaction() }
                )
            }
        }
    }

    if (hasFillImage) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BuilderSection(title = "Image Source") {
                val isMediaArt = layer.fillImage.equals("{{media_art}}", ignoreCase = true)
                val customName = layer.fillImage?.trim()
                    ?.takeIf { !isMediaArt && it.isNotBlank() }
                    ?.substringAfterLast('/')
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BuilderChip(
                        label = "Media Art",
                        selected = isMediaArt,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            state.updateSelectedLayer { current ->
                                if (current is ShapeLayer) current.copy(fillImage = "{{media_art}}", fillColor = null, fillGradient = null) else current
                            }
                        }
                    )
                    BuilderActionChip(
                        label = "Pick Photo…",
                        icon = Icons.Rounded.PhotoLibrary,
                        modifier = Modifier.weight(1f),
                        onClick = onPickShapeImage
                    )
                }
                if (!customName.isNullOrBlank()) {
                    BasicText(
                        text = customName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.LabelTertiary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp
                        ),
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                    )
                }
            }
        }
    }

    BuilderColorSection(
        title = "Stroke Color",
        currentHex = layer.strokeColor,
        swatches = LAYER_COLOR_SWATCHES,
        nullable = true,
        ignoreAlphaForMatch = true,
        resetKey = "shape_stroke_$layerKey",
        isParentScrolling = isParentScrolling,
        onBanner = onBanner,
        onSelectColor = { hex ->
            state.updateSelectedLayer { current ->
                if (current !is ShapeLayer) return@updateSelectedLayer current
                if (hex == null) {
                    current.copy(strokeColor = null)
                } else {
                    val curAlpha = extractHexAlpha(current.strokeColor, 1f).let { if (it <= 0.005f) 1f else it }
                    val nextWidth = if (current.strokeWidth <= 0f) 2f else current.strokeWidth
                    current.copy(
                        strokeColor = withHexAlpha(hex, curAlpha),
                        strokeWidth = nextWidth
                    )
                }
            }
        },
        onApplyHex = { normalized ->
            state.updateSelectedLayer { current ->
                if (current !is ShapeLayer) return@updateSelectedLayer current
                val nextWidth = if (current.strokeWidth <= 0f) 2f else current.strokeWidth
                current.copy(strokeColor = normalized, strokeWidth = nextWidth)
            }
        },
        onPreviewHex = { normalized ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current !is ShapeLayer) return@updateSelectedLayer current
                val nextWidth = if (current.strokeWidth <= 0f) 2f else current.strokeWidth
                current.copy(strokeColor = normalized, strokeWidth = nextWidth)
            }
        },
        onCommitHex = { state.commitGestureTransaction() }
    )

    BuilderSliderRow(
        label = "Stroke Width",
        valueLabel = "${formatOneDecimal(layer.strokeWidth)} dp",
        value = layer.strokeWidth.coerceIn(0f, 24f),
        valueRange = 0f..24f,
        hapticDetents = 12,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is ShapeLayer) {
                    val sw = roundHalf(next)
                    val nextColor = if (sw > 0f && current.strokeColor.isNullOrBlank()) "#E1E0DC" else current.strokeColor
                    current.copy(strokeWidth = sw, strokeColor = nextColor)
                } else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    if (!layer.strokeColor.isNullOrBlank() && layer.strokeWidth > 0f) {
        val strokeAlpha = extractHexAlpha(layer.strokeColor, 1f)
        BuilderSliderRow(
            label = "Stroke Opacity",
            valueLabel = "${(strokeAlpha * 100f).roundToInt()}%",
            value = strokeAlpha,
            valueRange = 0f..1f,
            hapticDetents = 10,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is ShapeLayer && !current.strokeColor.isNullOrBlank()) {
                        current.copy(strokeColor = withHexAlpha(current.strokeColor, next))
                    } else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )
    }

    if (isProgressKind) {
        BuilderColorSection(
            title = "Track Color",
            currentHex = layer.trackColor,
            swatches = TRACK_COLOR_SWATCHES,
            nullable = false,
            ignoreAlphaForMatch = false,
            resetKey = "shape_track_$layerKey",
            isParentScrolling = isParentScrolling,
            onBanner = onBanner,
            onSelectColor = { hex ->
                state.updateSelectedLayer { current ->
                    if (current is ShapeLayer) current.copy(trackColor = hex) else current
                }
            },
            onApplyHex = { normalized ->
                state.updateSelectedLayer { current ->
                    if (current is ShapeLayer) current.copy(trackColor = normalized) else current
                }
            },
            onPreviewHex = { normalized ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is ShapeLayer) current.copy(trackColor = normalized) else current
                }
            },
            onCommitHex = { state.commitGestureTransaction() }
        )

        BuilderSection(title = "Progress Token") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PROGRESS_TOKENS.forEach { (token, label) ->
                    val isSelected = if (token == null) {
                        layer.progressToken.isNullOrBlank()
                    } else {
                        layer.progressToken == token
                    }
                    BuilderChip(
                        label = label,
                        selected = isSelected,
                        onClick = {
                            state.updateSelectedLayer { current ->
                                if (current is ShapeLayer) current.copy(progressToken = token) else current
                            }
                        }
                    )
                }
            }
        }

        if (kind == "arc" || kind == "slice") {
            BuilderSliderRow(
                label = "Start Angle",
                valueLabel = "${layer.startAngle.roundToInt()}°",
                value = layer.startAngle.coerceIn(-180f, 180f),
                valueRange = -180f..180f,
                centerZero = true,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is ShapeLayer) {
                            current.copy(startAngle = next.roundToInt().toFloat())
                        } else current
                    }
                },
                onValueChangeFinished = { state.commitGestureTransaction() }
            )

            BuilderSliderRow(
                label = "Sweep Angle",
                valueLabel = "${layer.sweepAngle.roundToInt()}°",
                value = layer.sweepAngle.coerceIn(15f, 360f),
                valueRange = 15f..360f,
                hapticDetents = 11,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is ShapeLayer) {
                            current.copy(sweepAngle = next.roundToInt().toFloat())
                        } else current
                    }
                },
                onValueChangeFinished = { state.commitGestureTransaction() }
            )
        }
    }

    if (supportsCorner) {
        val maxCorner = (min(layer.width, layer.height) * 0.5f).coerceAtLeast(48f)
        BuilderSliderRow(
            label = "Corner Radius",
            valueLabel = "${layer.cornerRadius.roundToInt()} dp",
            value = layer.cornerRadius.coerceIn(0f, maxCorner),
            valueRange = 0f..maxCorner,
            hapticDetents = 12,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is ShapeLayer) current.copy(cornerRadius = next.roundToInt().toFloat()) else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )
    }

    BuilderSliderRow(
        label = "Opacity",
        valueLabel = "${(layer.alpha * 100f).roundToInt()}%",
        value = layer.alpha.coerceIn(0f, 1f),
        valueRange = 0f..1f,
        hapticDetents = 10,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is ShapeLayer) current.copy(alpha = next) else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    BuilderShadowSection(
        shadow = layer.shadow,
        resetKey = "shape_shadow_$layerKey",
        isParentScrolling = isParentScrolling,
        showOffsets = false,
        onBanner = onBanner,
        onToggle = { enabled ->
            state.updateSelectedLayer { current ->
                if (current is ShapeLayer) {
                    current.copy(
                        shadow = if (enabled) {
                            current.shadow ?: ShadowSpec(radius = 8f, dx = 0f, dy = 4f, color = "#66000000")
                        } else null
                    )
                } else current
            }
        },
        onUpdate = { transform ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is ShapeLayer) {
                    val base = current.shadow ?: ShadowSpec(radius = 8f, dx = 0f, dy = 4f, color = "#66000000")
                    current.copy(shadow = transform(base))
                } else current
            }
        },
        onCommit = { state.commitGestureTransaction() }
    )

    InlineLayerTapSection(
        state = state,
        defaultTapAction = state.preset.defaultTapAction,
        onUseZones = onUseZonesForWholeWidget
    )

    var shapeAdvancedExpanded by remember(layerKey) { mutableStateOf(false) }
    AdvancedDisclosureSection(
        expanded = shapeAdvancedExpanded,
        summary = if (hasFillImage) "Fill FX, stroke, blend, mask & rules" else "Stroke cap, dash, blend, mask & rules",
        onToggle = { shapeAdvancedExpanded = !shapeAdvancedExpanded }
    ) {
        if (hasFillImage) {
            BuilderSliderRow(
                label = "Fill Blur",
                valueLabel = if (layer.fillImageBlur < 0.5f) "Off" else "${layer.fillImageBlur.roundToInt()} dp",
                value = layer.fillImageBlur.coerceIn(0f, 32f),
                valueRange = 0f..32f,
                hapticDetents = 16,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is ShapeLayer) current.copy(fillImageBlur = next.roundToInt().toFloat()) else current
                    }
                },
                onValueChangeFinished = { state.commitGestureTransaction() }
            )
            BuilderSliderRow(
                label = "Fill Dim",
                valueLabel = "${(layer.fillImageDim * 100f).roundToInt()}%",
                value = layer.fillImageDim.coerceIn(0f, 1f),
                valueRange = 0f..1f,
                hapticDetents = 10,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is ShapeLayer) current.copy(fillImageDim = (next * 100f).roundToInt() / 100f) else current
                    }
                },
                onValueChangeFinished = { state.commitGestureTransaction() }
            )
            BuilderToggleRow(
                label = "Fill Black & White",
                checked = layer.fillImageGrayscale,
                onCheckedChange = { enabled ->
                    state.updateSelectedLayer { current ->
                        if (current is ShapeLayer) current.copy(fillImageGrayscale = enabled) else current
                    }
                }
            )
        }

        if (layer.strokeWidth > 0.05f && (!layer.strokeColor.isNullOrBlank() || layer.strokeGradient != null)) {
            BuilderSection(title = "Stroke Cap") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    STROKE_CAPS.forEach { (id, label) ->
                        BuilderChip(
                            label = label,
                            selected = layer.strokeCap.equals(id, ignoreCase = true),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                state.updateSelectedLayer { current ->
                                    if (current is ShapeLayer) current.copy(strokeCap = id) else current
                                }
                            }
                        )
                    }
                }
            }
        }

        if (kind == "arc" || kind == "bar") {
            BuilderToggleRow(
                label = "Segmented / Dotted",
                checked = layer.segments > 0,
                onCheckedChange = { enabled ->
                    state.updateSelectedLayer { current ->
                        if (current is ShapeLayer) current.copy(segments = if (enabled) 24 else 0) else current
                    }
                }
            )
            AnimatedVisibility(
                visible = layer.segments > 0,
                enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.standardSpring()),
                exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.standardSpring())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val count = layer.segments.coerceIn(4, 60)
                    BuilderSliderRow(
                        label = "Segments",
                        valueLabel = "$count",
                        value = count.toFloat(),
                        valueRange = 4f..60f,
                        hapticDetents = 14,
                        isParentScrolling = isParentScrolling,
                        onValueChange = { next ->
                            state.beginGestureTransaction()
                            state.updateSelectedLayer(inGesture = true) { current ->
                                if (current is ShapeLayer) current.copy(segments = next.roundToInt()) else current
                            }
                        },
                        onValueChangeFinished = { state.commitGestureTransaction() }
                    )
                    BuilderSliderRow(
                        label = "Segment Gap",
                        valueLabel = "${layer.segmentGap.roundToInt()} dp",
                        value = layer.segmentGap.coerceIn(0f, 24f),
                        valueRange = 0f..24f,
                        hapticDetents = 12,
                        isParentScrolling = isParentScrolling,
                        onValueChange = { next ->
                            state.beginGestureTransaction()
                            state.updateSelectedLayer(inGesture = true) { current ->
                                if (current is ShapeLayer) current.copy(segmentGap = next.roundToInt().toFloat()) else current
                            }
                        },
                        onValueChangeFinished = { state.commitGestureTransaction() }
                    )
                }
            }
        }

        if (layer.strokeWidth > 0.1f && (!layer.strokeColor.isNullOrBlank() || layer.strokeGradient != null)) {
            val isDashed = layer.strokeDash >= 1f
            BuilderToggleRow(
                label = "Dashed / Dotted Stroke",
                checked = isDashed,
                onCheckedChange = { enabled ->
                    state.updateSelectedLayer { current ->
                        if (current is ShapeLayer) {
                            current.copy(
                                strokeDash = if (enabled) (if (current.strokeDash >= 1f) current.strokeDash else 8f) else 0f,
                                strokeDashGap = if (enabled) (if (current.strokeDashGap >= 1f) current.strokeDashGap else 6f) else 0f
                            )
                        } else current
                    }
                }
            )
            AnimatedVisibility(
                visible = isDashed,
                enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.standardSpring()),
                exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.standardSpring())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BuilderSliderRow(
                        label = "Dash Length",
                        valueLabel = "${layer.strokeDash.roundToInt()} dp",
                        value = layer.strokeDash.coerceIn(1f, 36f),
                        valueRange = 1f..36f,
                        hapticDetents = 12,
                        isParentScrolling = isParentScrolling,
                        onValueChange = { next ->
                            state.beginGestureTransaction()
                            state.updateSelectedLayer(inGesture = true) { current ->
                                if (current is ShapeLayer) current.copy(strokeDash = next.roundToInt().toFloat()) else current
                            }
                        },
                        onValueChangeFinished = { state.commitGestureTransaction() }
                    )
                    BuilderSliderRow(
                        label = "Dash Gap",
                        valueLabel = "${layer.strokeDashGap.roundToInt()} dp",
                        value = layer.strokeDashGap.coerceIn(1f, 36f),
                        valueRange = 1f..36f,
                        hapticDetents = 12,
                        isParentScrolling = isParentScrolling,
                        onValueChange = { next ->
                            state.beginGestureTransaction()
                            state.updateSelectedLayer(inGesture = true) { current ->
                                if (current is ShapeLayer) current.copy(strokeDashGap = next.roundToInt().toFloat()) else current
                            }
                        },
                        onValueChangeFinished = { state.commitGestureTransaction() }
                    )
                }
            }
        }

        BlendModeSection(layer.blendMode) { mode ->
            state.updateSelectedLayer { current ->
                if (current is ShapeLayer) current.copy(blendMode = mode) else current
            }
        }

        BuilderSection(title = "Mask Mode") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "none" to "None",
                    "clip_next" to "Clip Next",
                    "clip_all" to "Clip All",
                    "invert_next" to "Cutout Next",
                    "invert_all" to "Cutout All"
                ).forEach { (id, label) ->
                    BuilderChip(
                        label = label,
                        selected = layer.maskMode.equals(id, ignoreCase = true),
                        onClick = {
                            state.updateSelectedLayer { current ->
                                if (current is ShapeLayer) current.copy(maskMode = id) else current
                            }
                        }
                    )
                }
            }
        }

        if (layer.shadow != null) {
            BuilderShadowOffsetsSection(
                shadow = layer.shadow,
                isParentScrolling = isParentScrolling,
                onUpdate = { transform ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is ShapeLayer && current.shadow != null) {
                            current.copy(shadow = transform(current.shadow))
                        } else current
                    }
                },
                onCommit = { state.commitGestureTransaction() }
            )
        }

        VisibilityFormulaSection(
            visibleWhen = layer.visibleWhen,
            onUpdate = { state.updateSelectedLayerVisibility(it) }
        )
    }
}

@Composable
private fun TextEditSection(
    layer: TextLayer,
    layerKey: String,
    state: WidgetBuilderState,
    isParentScrolling: Boolean,
    onOpenTokenPicker: () -> Unit,
    onPickFont: () -> Unit,
    onUseZonesForWholeWidget: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val haptics = rememberAetherHaptics()

    val canSplitText = state.selectedChildIndex == null && layer.text.trim().length > 1
    BuilderSection(
        title = "Text",
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (canSplitText) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AetherColors.SurfaceTertiary)
                            .border(0.5.dp, AetherColors.Hairline, CircleShape)
                            .tactileClick(pressedScale = 0.94f) {
                                if (state.splitSelectedTextIntoGroup()) {
                                    haptics.confirm()
                                    onBanner("Split into editable group", AetherBannerTone.SUCCESS)
                                } else {
                                    onBanner("Need at least 2 parts to split", AetherBannerTone.INFO)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            tint = AetherColors.LabelPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                        BasicText(
                            text = "Split Text",
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.LabelPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AetherColors.SurfaceTertiary)
                        .border(0.5.dp, AetherColors.Hairline, CircleShape)
                        .tactileClick(pressedScale = 0.94f) {
                            haptics.tick()
                            onOpenTokenPicker()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.Add,
                        tint = AetherColors.Accent,
                        modifier = Modifier.size(13.dp)
                    )
                    BasicText(
                        text = "Token",
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.Accent,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp
                        )
                    )
                }
            }
        }
    ) {
        BasicTextField(
            value = layer.text,
            onValueChange = { next ->
                state.updateSelectedLayer { current ->
                    if (current is TextLayer) current.copy(text = next) else current
                }
            },
            textStyle = AetherTypography.Body.copy(color = AetherColors.LabelPrimary),
            cursorBrush = SolidColor(AetherColors.Accent),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp, max = 120.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AetherColors.SurfaceSecondary)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }

    BuilderSection(title = "Alignment") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TEXT_ALIGNS.forEach { (id, label) ->
                BuilderChip(
                    label = label,
                    selected = layer.align.equals(id, ignoreCase = true),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.updateSelectedLayer { current ->
                            if (current is TextLayer) current.copy(align = id) else current
                        }
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VERTICAL_ALIGNS.forEach { (id, label) ->
                BuilderChip(
                    label = label,
                    selected = layer.verticalAlign.equals(id, ignoreCase = true),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.updateSelectedLayer { current ->
                            if (current is TextLayer) current.copy(verticalAlign = id) else current
                        }
                    }
                )
            }
        }
    }

    val fillAlpha = extractHexAlpha(layer.color, 1f)
    val textGradEnabled = layer.fillGradient != null

    BuilderSection(title = "Fill Type") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BuilderChip(
                label = "Color",
                selected = !textGradEnabled,
                modifier = Modifier.weight(1f),
                onClick = {
                    state.updateSelectedLayer { current ->
                        if (current is TextLayer) current.copy(fillGradient = null) else current
                    }
                }
            )
            BuilderChip(
                label = "Gradient",
                selected = textGradEnabled,
                modifier = Modifier.weight(1f),
                onClick = {
                    state.updateSelectedLayer { current ->
                        if (current !is TextLayer) return@updateSelectedLayer current
                        val base = current.color.takeUnless { isTransparentHex(it) } ?: "#FF5AC8FA"
                        current.copy(
                            fillGradient = current.fillGradient ?: GradientSpec(
                                type = "linear",
                                angle = 135f,
                                colors = listOf(base, "#FF0A84FF")
                            )
                        )
                    }
                }
            )
        }
    }

    if (!textGradEnabled) {
        BuilderColorSection(
            title = "Fill Color",
            currentHex = layer.color,
            swatches = TEXT_FILL_SWATCHES,
            nullable = false,
            ignoreAlphaForMatch = true,
            resetKey = "text_color_$layerKey",
            isParentScrolling = isParentScrolling,
            onBanner = onBanner,
            onSelectColor = { hex ->
                if (hex == null) return@BuilderColorSection
                state.updateSelectedLayer { current ->
                    if (current !is TextLayer) return@updateSelectedLayer current
                    if (isTransparentHex(hex)) {
                        val outlineHex = current.strokeColor?.takeUnless { isTransparentHex(it) }
                            ?: current.color.takeUnless { isTransparentHex(it) }?.let { withHexAlpha(it, 1f) }
                            ?: "#E1E0DC"
                        current.copy(
                            color = "#00000000",
                            strokeColor = outlineHex,
                            strokeWidth = current.strokeWidth.coerceAtLeast(2f)
                        )
                    } else {
                        val preserveAlpha = if (fillAlpha <= 0.005f) 1f else fillAlpha
                        current.copy(color = withHexAlpha(hex, preserveAlpha))
                    }
                }
            },
            onApplyHex = { normalized ->
                state.updateSelectedLayer { current ->
                    if (current is TextLayer) current.copy(color = normalized) else current
                }
            },
            onPreviewHex = { normalized ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is TextLayer) current.copy(color = normalized) else current
                }
            },
            onCommitHex = { state.commitGestureTransaction() }
        )

        BuilderSliderRow(
            label = "Fill Opacity",
            valueLabel = "${(fillAlpha * 100f).roundToInt()}%",
            value = fillAlpha,
            valueRange = 0f..1f,
            hapticDetents = 10,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current !is TextLayer) return@updateSelectedLayer current
                    val baseHex = if (isTransparentHex(current.color) && next > 0.005f) {
                        current.strokeColor?.takeUnless { isTransparentHex(it) } ?: "#E1E0DC"
                    } else {
                        current.color
                    }
                    current.copy(color = withHexAlpha(baseHex, next))
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )
    } else {
        val grad = layer.fillGradient ?: GradientSpec(colors = listOf("#FF5AC8FA", "#FF0A84FF"))
        val startHex = grad.colors.getOrNull(0) ?: "#FF5AC8FA"
        val endHex = grad.colors.getOrNull(1) ?: "#FF0A84FF"
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BuilderSection(title = "Gradient Type") {
                GradientTypeRow(grad.type) { type ->
                    state.updateSelectedLayer { current ->
                        if (current !is TextLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: return@updateSelectedLayer current
                        current.copy(fillGradient = g.copy(type = type))
                    }
                }
            }
            BuilderSwatchStripSection(
                title = "Gradient Start",
                currentHex = startHex,
                swatches = LAYER_COLOR_SWATCHES,
                onSelect = { hex ->
                    if (hex == null) return@BuilderSwatchStripSection
                    state.updateSelectedLayer { current ->
                        if (current !is TextLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: GradientSpec(colors = listOf(hex, endHex))
                        current.copy(fillGradient = g.copy(colors = listOf(hex, g.colors.getOrElse(1) { endHex })))
                    }
                }
            )
            BuilderSwatchStripSection(
                title = "Gradient End",
                currentHex = endHex,
                swatches = GRADIENT_END_SWATCHES,
                onSelect = { hex ->
                    if (hex == null) return@BuilderSwatchStripSection
                    state.updateSelectedLayer { current ->
                        if (current !is TextLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: GradientSpec(colors = listOf(startHex, hex))
                        current.copy(fillGradient = g.copy(colors = listOf(g.colors.getOrElse(0) { startHex }, hex)))
                    }
                }
            )
            if (!grad.type.equals("radial", ignoreCase = true)) {
                BuilderSliderRow(
                    label = "Angle",
                    valueLabel = "${grad.angle.roundToInt()}°",
                    value = grad.angle.coerceIn(0f, 360f),
                    valueRange = 0f..360f,
                    hapticDetents = 12,
                    isParentScrolling = isParentScrolling,
                    onValueChange = { next ->
                        state.beginGestureTransaction()
                        state.updateSelectedLayer(inGesture = true) { current ->
                            if (current !is TextLayer) return@updateSelectedLayer current
                            val g = current.fillGradient ?: return@updateSelectedLayer current
                            current.copy(fillGradient = g.copy(angle = next.roundToInt().toFloat()))
                        }
                    },
                    onValueChangeFinished = { state.commitGestureTransaction() }
                )
            }
        }
    }

    BuilderColorSection(
        title = "Stroke Color",
        currentHex = layer.strokeColor,
        swatches = LAYER_COLOR_SWATCHES,
        nullable = true,
        ignoreAlphaForMatch = true,
        resetKey = "text_stroke_$layerKey",
        isParentScrolling = isParentScrolling,
        onBanner = onBanner,
        onSelectColor = { hex ->
            state.updateSelectedLayer { current ->
                if (current !is TextLayer) return@updateSelectedLayer current
                if (hex == null) {
                    current.copy(strokeColor = null, strokeWidth = 0f)
                } else {
                    val curAlpha = extractHexAlpha(current.strokeColor, 1f).let { if (it <= 0.005f) 1f else it }
                    val nextWidth = if (current.strokeWidth <= 0f) 2f else current.strokeWidth
                    current.copy(
                        strokeColor = withHexAlpha(hex, curAlpha),
                        strokeWidth = nextWidth
                    )
                }
            }
        },
        onApplyHex = { normalized ->
            state.updateSelectedLayer { current ->
                if (current !is TextLayer) return@updateSelectedLayer current
                val nextWidth = if (current.strokeWidth <= 0f) 2f else current.strokeWidth
                current.copy(strokeColor = normalized, strokeWidth = nextWidth)
            }
        },
        onPreviewHex = { normalized ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current !is TextLayer) return@updateSelectedLayer current
                val nextWidth = if (current.strokeWidth <= 0f) 2f else current.strokeWidth
                current.copy(strokeColor = normalized, strokeWidth = nextWidth)
            }
        },
        onCommitHex = { state.commitGestureTransaction() }
    )

    BuilderSliderRow(
        label = "Stroke Width",
        valueLabel = "${formatOneDecimal(layer.strokeWidth)} dp",
        value = layer.strokeWidth.coerceIn(0f, 12f),
        valueRange = 0f..12f,
        hapticDetents = 12,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current !is TextLayer) return@updateSelectedLayer current
                val sw = roundHalf(next)
                val nextColor = if (sw > 0f && current.strokeColor.isNullOrBlank()) "#E1E0DC" else current.strokeColor
                current.copy(strokeWidth = sw, strokeColor = nextColor)
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    if (!layer.strokeColor.isNullOrBlank() && layer.strokeWidth > 0f) {
        val strokeAlpha = extractHexAlpha(layer.strokeColor, 1f)
        BuilderSliderRow(
            label = "Stroke Opacity",
            valueLabel = "${(strokeAlpha * 100f).roundToInt()}%",
            value = strokeAlpha,
            valueRange = 0f..1f,
            hapticDetents = 10,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is TextLayer && !current.strokeColor.isNullOrBlank()) {
                        current.copy(strokeColor = withHexAlpha(current.strokeColor, next))
                    } else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )
    }

    val customFontName = layer.font?.trim()?.takeIf { it.isNotBlank() }?.substringAfterLast('/')
    BuilderSection(title = "Font") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BuilderActionChip(
                label = if (customFontName != null) "Font · $customFontName" else "Pick Font (Google Fonts / Local)",
                icon = Icons.Rounded.TextFields,
                modifier = Modifier.weight(1f),
                onClick = onPickFont
            )
            if (customFontName != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(13.dp))
                        .tactileClick(pressedScale = 0.92f) {
                            haptics.tick()
                            state.updateSelectedLayer { current ->
                                if (current is TextLayer) current.copy(font = null) else current
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.Close,
                        tint = AetherColors.LabelSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    BuilderSliderRow(
        label = "Font Size",
        valueLabel = "${layer.fontSize.roundToInt()} sp",
        value = layer.fontSize.coerceIn(8f, 220f),
        valueRange = 8f..220f,
        hapticDetents = 16,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is TextLayer) current.copy(fontSize = next.roundToInt().toFloat()) else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    BuilderSection(title = "Weight") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TEXT_WEIGHTS.forEach { (id, label) ->
                BuilderChip(
                    label = label,
                    selected = layer.fontWeight.equals(id, ignoreCase = true),
                    onClick = {
                        state.updateSelectedLayer { current ->
                            if (current is TextLayer) current.copy(fontWeight = id) else current
                        }
                    }
                )
            }
        }
    }

    BuilderSliderRow(
        label = "Opacity",
        valueLabel = "${(layer.alpha * 100f).roundToInt()}%",
        value = layer.alpha.coerceIn(0f, 1f),
        valueRange = 0f..1f,
        hapticDetents = 10,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is TextLayer) current.copy(alpha = next) else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    BuilderShadowSection(
        shadow = layer.shadow,
        resetKey = "text_shadow_$layerKey",
        isParentScrolling = isParentScrolling,
        showOffsets = false,
        onBanner = onBanner,
        onToggle = { enabled ->
            state.updateSelectedLayer { current ->
                if (current is TextLayer) {
                    current.copy(
                        shadow = if (enabled) {
                            current.shadow ?: ShadowSpec(radius = 6f, dx = 0f, dy = 2f, color = "#66000000")
                        } else null
                    )
                } else current
            }
        },
        onUpdate = { transform ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is TextLayer) {
                    val base = current.shadow ?: ShadowSpec(radius = 6f, dx = 0f, dy = 2f, color = "#66000000")
                    current.copy(shadow = transform(base))
                } else current
            }
        },
        onCommit = { state.commitGestureTransaction() }
    )

    InlineLayerTapSection(
        state = state,
        defaultTapAction = state.preset.defaultTapAction,
        onUseZones = onUseZonesForWholeWidget
    )

    var textAdvancedExpanded by remember(layerKey) { mutableStateOf(false) }
    AdvancedDisclosureSection(
        expanded = textAdvancedExpanded,
        summary = "Lines, spacing, case, curve, blend & mask",
        onToggle = { textAdvancedExpanded = !textAdvancedExpanded }
    ) {
        BuilderSection(title = "Max Lines") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1, 2, 3, 4).forEach { count ->
                    BuilderChip(
                        label = count.toString(),
                        selected = layer.maxLines == count,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            state.updateSelectedLayer { current ->
                                if (current is TextLayer) current.copy(maxLines = count) else current
                            }
                        }
                    )
                }
            }
        }

        BuilderSliderRow(
            label = "Letter Spacing",
            valueLabel = formatSignedDecimal(layer.letterSpacing),
            value = layer.letterSpacing.coerceIn(-0.1f, 0.3f),
            valueRange = -0.1f..0.3f,
            centerZero = true,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is TextLayer) {
                        val snapped = (next * 100f).roundToInt() / 100f
                        current.copy(letterSpacing = snapped)
                    } else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )

        BuilderSliderRow(
            label = "Line Spacing",
            valueLabel = "${String.format(Locale.US, "%.2f", layer.lineSpacingMultiplier)}×",
            value = layer.lineSpacingMultiplier.coerceIn(0.7f, 2.0f),
            valueRange = 0.7f..2.0f,
            hapticDetents = 13,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is TextLayer) {
                        val snapped = (next * 20f).roundToInt() / 20f
                        current.copy(lineSpacingMultiplier = snapped)
                    } else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )

        BuilderToggleRow(
            label = "Uppercase",
            checked = layer.uppercase,
            onCheckedChange = { enabled ->
                state.updateSelectedLayer { current ->
                    if (current is TextLayer) current.copy(uppercase = enabled) else current
                }
            }
        )

        BuilderSliderRow(
            label = "Curve Radius",
            valueLabel = if (kotlin.math.abs(layer.curveRadius) < 4f) "Flat" else "${layer.curveRadius.roundToInt()} dp",
            value = layer.curveRadius.coerceIn(-240f, 240f),
            valueRange = -240f..240f,
            centerZero = true,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is TextLayer) current.copy(curveRadius = if (kotlin.math.abs(next) < 4f) 0f else next.roundToInt().toFloat()) else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )

        BlendModeSection(layer.blendMode) { mode ->
            state.updateSelectedLayer { current ->
                if (current is TextLayer) current.copy(blendMode = mode) else current
            }
        }

        BuilderSection(title = "Mask Mode") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "none" to "None",
                    "clip_next" to "Clip Next",
                    "clip_all" to "Clip All",
                    "invert_next" to "Cutout Next",
                    "invert_all" to "Cutout All"
                ).forEach { (id, label) ->
                    BuilderChip(
                        label = label,
                        selected = layer.maskMode.equals(id, ignoreCase = true),
                        onClick = {
                            state.updateSelectedLayer { current ->
                                if (current is TextLayer) current.copy(maskMode = id) else current
                            }
                        }
                    )
                }
            }
        }

        if (layer.shadow != null) {
            BuilderShadowOffsetsSection(
                shadow = layer.shadow,
                isParentScrolling = isParentScrolling,
                onUpdate = { transform ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is TextLayer && current.shadow != null) {
                            current.copy(shadow = transform(current.shadow))
                        } else current
                    }
                },
                onCommit = { state.commitGestureTransaction() }
            )
        }

        VisibilityFormulaSection(
            visibleWhen = layer.visibleWhen,
            onUpdate = { state.updateSelectedLayerVisibility(it) }
        )
    }
}

@Composable
private fun ImageEditSection(
    layer: ImageLayer,
    layerKey: String,
    state: WidgetBuilderState,
    isParentScrolling: Boolean,
    onPickImage: () -> Unit,
    onUseZonesForWholeWidget: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val isMediaArt = layer.src.trim().equals("{{media_art}}", ignoreCase = true)
    val customAssetName = layer.src.trim()
        .takeIf { !isMediaArt && it.isNotBlank() }
        ?.substringAfterLast('/')

    BuilderSection(title = "Source") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BuilderChip(
                label = "Album Art",
                selected = isMediaArt,
                modifier = Modifier.weight(1f),
                onClick = {
                    state.updateSelectedLayer { current ->
                        if (current is ImageLayer) current.copy(src = "{{media_art}}") else current
                    }
                }
            )
            BuilderActionChip(
                label = "Pick Photo…",
                icon = Icons.Rounded.PhotoLibrary,
                modifier = Modifier.weight(1f),
                onClick = onPickImage
            )
        }
        if (!customAssetName.isNullOrBlank()) {
            BasicText(
                text = customAssetName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelTertiary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp
                ),
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
        }
    }

    BuilderSection(title = "Scale Type") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IMAGE_SCALES.forEach { (id, label) ->
                BuilderChip(
                    label = label,
                    selected = layer.scaleType.equals(id, ignoreCase = true),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        state.updateSelectedLayer { current ->
                            if (current is ImageLayer) current.copy(scaleType = id) else current
                        }
                    }
                )
            }
        }
    }

    BuilderSliderRow(
        label = "Corner Radius",
        valueLabel = "${layer.cornerRadius.roundToInt()} dp",
        value = layer.cornerRadius.coerceIn(0f, 64f),
        valueRange = 0f..64f,
        hapticDetents = 16,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is ImageLayer) current.copy(cornerRadius = next.roundToInt().toFloat()) else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    BuilderColorSection(
        title = "Tint",
        currentHex = layer.tint,
        swatches = TINT_SWATCHES,
        nullable = false,
        ignoreAlphaForMatch = false,
        resetKey = "image_tint_$layerKey",
        isParentScrolling = isParentScrolling,
        onBanner = onBanner,
        onSelectColor = { hex ->
            state.updateSelectedLayer { current ->
                if (current is ImageLayer) current.copy(tint = hex) else current
            }
        },
        onApplyHex = { normalized ->
            state.updateSelectedLayer { current ->
                if (current is ImageLayer) current.copy(tint = normalized) else current
            }
        },
        onPreviewHex = { normalized ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is ImageLayer) current.copy(tint = normalized) else current
            }
        },
        onCommitHex = { state.commitGestureTransaction() }
    )

    BuilderSliderRow(
        label = "Opacity",
        valueLabel = "${(layer.alpha * 100f).roundToInt()}%",
        value = layer.alpha.coerceIn(0f, 1f),
        valueRange = 0f..1f,
        hapticDetents = 10,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is ImageLayer) current.copy(alpha = next) else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    InlineLayerTapSection(
        state = state,
        defaultTapAction = state.preset.defaultTapAction,
        onUseZones = onUseZonesForWholeWidget
    )

    var imageAdvancedExpanded by remember(layerKey) { mutableStateOf(false) }
    AdvancedDisclosureSection(
        expanded = imageAdvancedExpanded,
        summary = "Blur, dim, B&W, blend & rules",
        onToggle = { imageAdvancedExpanded = !imageAdvancedExpanded }
    ) {
        BuilderSliderRow(
            label = "Backdrop Blur",
            valueLabel = if (layer.blurRadius < 0.5f) "Off" else "${layer.blurRadius.roundToInt()} dp",
            value = layer.blurRadius.coerceIn(0f, 32f),
            valueRange = 0f..32f,
            hapticDetents = 16,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is ImageLayer) current.copy(blurRadius = next.roundToInt().toFloat()) else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )

        BuilderSliderRow(
            label = "Dim Overlay",
            valueLabel = "${(layer.dimAmount * 100f).roundToInt()}%",
            value = layer.dimAmount.coerceIn(0f, 1f),
            valueRange = 0f..1f,
            hapticDetents = 10,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is ImageLayer) current.copy(dimAmount = (next * 100f).roundToInt() / 100f) else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )

        BuilderToggleRow(
            label = "Black & White",
            checked = layer.grayscale,
            onCheckedChange = { enabled ->
                state.updateSelectedLayer { current ->
                    if (current is ImageLayer) current.copy(grayscale = enabled) else current
                }
            }
        )

        BlendModeSection(layer.blendMode) { mode ->
            state.updateSelectedLayer { current ->
                if (current is ImageLayer) current.copy(blendMode = mode) else current
            }
        }

        VisibilityFormulaSection(
            visibleWhen = layer.visibleWhen,
            onUpdate = { state.updateSelectedLayerVisibility(it) }
        )
    }
}

@Composable
private fun PathEditSection(
    layer: PathLayer,
    layerKey: String,
    state: WidgetBuilderState,
    isParentScrolling: Boolean,
    onUseZonesForWholeWidget: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val haptics = rememberAetherHaptics()
    val parsedIcons = remember(SvgIconPresets.all) {
        SvgIconPresets.all.map { preset ->
            val composePath = runCatching {
                SvgPathParser.parse(preset.pathData).asComposePath()
            }.getOrElse { Path() }
            preset to composePath
        }
    }

    BuilderSection(title = "Icons") {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            parsedIcons.chunked(4).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { (preset, composePath) ->
                        val isSelected = layer.pathData.trim() == preset.pathData.trim()
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) AetherColors.Accent else AetherColors.SurfaceSecondary,
                            animationSpec = AetherMotion.expressiveEffectsSpring(),
                            label = "iconTileBg"
                        )
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) AetherColors.OnAccent else AetherColors.LabelPrimary,
                            animationSpec = AetherMotion.expressiveEffectsSpring(),
                            label = "iconTileTint"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(bg)
                                .border(
                                    width = 0.5.dp,
                                    color = if (isSelected) Color.Transparent else AetherColors.Hairline,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .tactileClick(pressedScale = 0.94f) {
                                    if (!isSelected) haptics.tick()
                                    state.updateSelectedLayer { current ->
                                        if (current is PathLayer) {
                                            current.copy(
                                                pathData = preset.pathData,
                                                viewportWidth = 24f,
                                                viewportHeight = 24f
                                            )
                                        } else current
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(22.dp)) {
                                val scale = size.minDimension / 24f
                                val tx = (size.width - 24f * scale) * 0.5f
                                val ty = (size.height - 24f * scale) * 0.5f
                                withTransform({
                                    translate(left = tx, top = ty)
                                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                                }) {
                                    if (layer.fillColor != null || layer.strokeWidth <= 0f) {
                                        drawPath(path = composePath, color = tint)
                                    } else {
                                        drawPath(
                                            path = composePath,
                                            color = tint,
                                            style = Stroke(
                                                width = (layer.strokeWidth / scale.coerceAtLeast(0.01f)).coerceIn(1f, 3f),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    repeat(4 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    val fillGradientEnabled = layer.fillGradient != null
    BuilderSection(title = "Fill Type") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BuilderChip(
                label = "Color",
                selected = !fillGradientEnabled,
                modifier = Modifier.weight(1f),
                onClick = {
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        current.copy(
                            fillGradient = null,
                            fillColor = current.fillColor ?: "#FFE1E0DC"
                        )
                    }
                }
            )
            BuilderChip(
                label = "Gradient",
                selected = fillGradientEnabled,
                modifier = Modifier.weight(1f),
                onClick = {
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        current.copy(
                            fillGradient = current.fillGradient ?: GradientSpec(
                                type = "linear",
                                angle = 135f,
                                colors = listOf(current.fillColor ?: "#FFE1E0DC", "#3A3A44")
                            )
                        )
                    }
                }
            )
        }
    }

    if (!fillGradientEnabled) {
        BuilderColorSection(
            title = "Fill Color",
            currentHex = layer.fillColor,
            swatches = LAYER_COLOR_SWATCHES,
            nullable = true,
            ignoreAlphaForMatch = true,
            resetKey = "path_fill_$layerKey",
            isParentScrolling = isParentScrolling,
            onBanner = onBanner,
            onSelectColor = { hex ->
                state.updateSelectedLayer { current ->
                    if (current !is PathLayer) return@updateSelectedLayer current
                    if (hex == null) {
                        current.copy(fillColor = null)
                    } else {
                        val curAlpha = extractHexAlpha(current.fillColor, 1f).let { if (it <= 0.005f) 1f else it }
                        current.copy(fillColor = withHexAlpha(hex, curAlpha))
                    }
                }
            },
            onApplyHex = { normalized ->
                state.updateSelectedLayer { current ->
                    if (current is PathLayer) current.copy(fillColor = normalized) else current
                }
            },
            onPreviewHex = { normalized ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is PathLayer) current.copy(fillColor = normalized) else current
                }
            },
            onCommitHex = { state.commitGestureTransaction() }
        )

        if (!layer.fillColor.isNullOrBlank()) {
            val fillAlpha = extractHexAlpha(layer.fillColor, 1f)
            BuilderSliderRow(
                label = "Fill Opacity",
                valueLabel = "${(fillAlpha * 100f).roundToInt()}%",
                value = fillAlpha,
                valueRange = 0f..1f,
                hapticDetents = 10,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is PathLayer && !current.fillColor.isNullOrBlank()) {
                            current.copy(fillColor = withHexAlpha(current.fillColor, next))
                        } else current
                    }
                },
                onValueChangeFinished = { state.commitGestureTransaction() }
            )
        }
    } else {
        val grad = layer.fillGradient ?: GradientSpec(
            colors = listOf(layer.fillColor ?: "#FFE1E0DC", "#3A3A44")
        )
        val startHex = grad.colors.getOrNull(0) ?: (layer.fillColor ?: "#FFE1E0DC")
        val endHex = grad.colors.getOrNull(1) ?: "#3A3A44"

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BuilderSection(title = "Gradient Type") {
                GradientTypeRow(grad.type) { type ->
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: return@updateSelectedLayer current
                        current.copy(fillGradient = g.copy(type = type))
                    }
                }
            }
            BuilderSwatchStripSection(
                title = "Gradient Start",
                currentHex = startHex,
                swatches = LAYER_COLOR_SWATCHES,
                onSelect = { hex ->
                    if (hex == null) return@BuilderSwatchStripSection
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: GradientSpec(colors = listOf(hex, endHex))
                        current.copy(fillGradient = g.copy(colors = listOf(hex, g.colors.getOrElse(1) { endHex })))
                    }
                }
            )
            BuilderSwatchStripSection(
                title = "Gradient End",
                currentHex = endHex,
                swatches = GRADIENT_END_SWATCHES,
                onSelect = { hex ->
                    if (hex == null) return@BuilderSwatchStripSection
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        val g = current.fillGradient ?: GradientSpec(colors = listOf(startHex, hex))
                        current.copy(fillGradient = g.copy(colors = listOf(g.colors.getOrElse(0) { startHex }, hex)))
                    }
                }
            )
            if (!grad.type.equals("radial", ignoreCase = true)) {
                BuilderSliderRow(
                    label = "Angle",
                    valueLabel = "${grad.angle.roundToInt()}°",
                    value = grad.angle.coerceIn(0f, 360f),
                    valueRange = 0f..360f,
                    hapticDetents = 12,
                    isParentScrolling = isParentScrolling,
                    onValueChange = { next ->
                        state.beginGestureTransaction()
                        state.updateSelectedLayer(inGesture = true) { current ->
                            if (current !is PathLayer) return@updateSelectedLayer current
                            val g = current.fillGradient ?: return@updateSelectedLayer current
                            current.copy(fillGradient = g.copy(angle = next.roundToInt().toFloat()))
                        }
                    },
                    onValueChangeFinished = { state.commitGestureTransaction() }
                )
            }
        }
    }

    val strokeGradientEnabled = layer.strokeGradient != null
    BuilderSection(title = "Stroke Type") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BuilderChip(
                label = "Color",
                selected = !strokeGradientEnabled,
                modifier = Modifier.weight(1f),
                onClick = {
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        current.copy(strokeGradient = null)
                    }
                }
            )
            BuilderChip(
                label = "Gradient",
                selected = strokeGradientEnabled,
                modifier = Modifier.weight(1f),
                onClick = {
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        val nextWidth = if (current.strokeWidth <= 0f) 2f else current.strokeWidth
                        current.copy(
                            strokeWidth = nextWidth,
                            strokeGradient = current.strokeGradient ?: GradientSpec(
                                type = "linear",
                                angle = 135f,
                                colors = listOf(current.strokeColor ?: "#FFE1E0DC", "#3A3A44")
                            )
                        )
                    }
                }
            )
        }
    }

    if (!strokeGradientEnabled) {
        BuilderColorSection(
            title = "Stroke Color",
            currentHex = layer.strokeColor,
            swatches = LAYER_COLOR_SWATCHES,
            nullable = true,
            ignoreAlphaForMatch = true,
            resetKey = "path_stroke_$layerKey",
            isParentScrolling = isParentScrolling,
            onBanner = onBanner,
            onSelectColor = { hex ->
                state.updateSelectedLayer { current ->
                    if (current !is PathLayer) return@updateSelectedLayer current
                    if (hex == null) {
                        current.copy(strokeColor = null)
                    } else {
                        val curAlpha = extractHexAlpha(current.strokeColor, 1f).let { if (it <= 0.005f) 1f else it }
                        val nextWidth = if (current.strokeWidth <= 0f) 1.5f else current.strokeWidth
                        current.copy(strokeColor = withHexAlpha(hex, curAlpha), strokeWidth = nextWidth)
                    }
                }
            },
            onApplyHex = { normalized ->
                state.updateSelectedLayer { current ->
                    if (current !is PathLayer) return@updateSelectedLayer current
                    val nextWidth = if (current.strokeWidth <= 0f) 1.5f else current.strokeWidth
                    current.copy(strokeColor = normalized, strokeWidth = nextWidth)
                }
            },
            onPreviewHex = { normalized ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current !is PathLayer) return@updateSelectedLayer current
                    val nextWidth = if (current.strokeWidth <= 0f) 1.5f else current.strokeWidth
                    current.copy(strokeColor = normalized, strokeWidth = nextWidth)
                }
            },
            onCommitHex = { state.commitGestureTransaction() }
        )
    } else {
        val sGrad = layer.strokeGradient ?: GradientSpec(
            colors = listOf(layer.strokeColor ?: "#FFE1E0DC", "#3A3A44")
        )
        val sStart = sGrad.colors.getOrNull(0) ?: (layer.strokeColor ?: "#FFE1E0DC")
        val sEnd = sGrad.colors.getOrNull(1) ?: "#3A3A44"

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BuilderSection(title = "Stroke Gradient Type") {
                GradientTypeRow(sGrad.type) { type ->
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        val g = current.strokeGradient ?: return@updateSelectedLayer current
                        current.copy(strokeGradient = g.copy(type = type))
                    }
                }
            }
            BuilderSwatchStripSection(
                title = "Stroke Start",
                currentHex = sStart,
                swatches = LAYER_COLOR_SWATCHES,
                onSelect = { hex ->
                    if (hex == null) return@BuilderSwatchStripSection
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        val g = current.strokeGradient ?: GradientSpec(colors = listOf(hex, sEnd))
                        current.copy(strokeGradient = g.copy(colors = listOf(hex, g.colors.getOrElse(1) { sEnd })))
                    }
                }
            )
            BuilderSwatchStripSection(
                title = "Stroke End",
                currentHex = sEnd,
                swatches = GRADIENT_END_SWATCHES,
                onSelect = { hex ->
                    if (hex == null) return@BuilderSwatchStripSection
                    state.updateSelectedLayer { current ->
                        if (current !is PathLayer) return@updateSelectedLayer current
                        val g = current.strokeGradient ?: GradientSpec(colors = listOf(sStart, hex))
                        current.copy(strokeGradient = g.copy(colors = listOf(g.colors.getOrElse(0) { sStart }, hex)))
                    }
                }
            )
            if (!sGrad.type.equals("radial", ignoreCase = true)) {
                BuilderSliderRow(
                    label = "Stroke Angle",
                    valueLabel = "${sGrad.angle.roundToInt()}°",
                    value = sGrad.angle.coerceIn(0f, 360f),
                    valueRange = 0f..360f,
                    hapticDetents = 12,
                    isParentScrolling = isParentScrolling,
                    onValueChange = { next ->
                        state.beginGestureTransaction()
                        state.updateSelectedLayer(inGesture = true) { current ->
                            if (current !is PathLayer) return@updateSelectedLayer current
                            val g = current.strokeGradient ?: return@updateSelectedLayer current
                            current.copy(strokeGradient = g.copy(angle = next.roundToInt().toFloat()))
                        }
                    },
                    onValueChangeFinished = { state.commitGestureTransaction() }
                )
            }
        }
    }

    BuilderSliderRow(
        label = "Stroke Width",
        valueLabel = "${formatOneDecimal(layer.strokeWidth)} dp",
        value = layer.strokeWidth.coerceIn(0f, 24f),
        valueRange = 0f..24f,
        hapticDetents = 12,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is PathLayer) {
                    val sw = roundHalf(next)
                    val nextColor = if (sw > 0f && current.strokeColor.isNullOrBlank() && current.strokeGradient == null) "#E1E0DC" else current.strokeColor
                    current.copy(strokeWidth = sw, strokeColor = nextColor)
                } else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    if (!strokeGradientEnabled && !layer.strokeColor.isNullOrBlank() && layer.strokeWidth > 0f) {
        val strokeAlpha = extractHexAlpha(layer.strokeColor, 1f)
        BuilderSliderRow(
            label = "Stroke Opacity",
            valueLabel = "${(strokeAlpha * 100f).roundToInt()}%",
            value = strokeAlpha,
            valueRange = 0f..1f,
            hapticDetents = 10,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is PathLayer && !current.strokeColor.isNullOrBlank()) {
                        current.copy(strokeColor = withHexAlpha(current.strokeColor, next))
                    } else current
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )
    }

    BuilderSliderRow(
        label = "Opacity",
        valueLabel = "${(layer.alpha * 100f).roundToInt()}%",
        value = layer.alpha.coerceIn(0f, 1f),
        valueRange = 0f..1f,
        hapticDetents = 10,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is PathLayer) current.copy(alpha = next) else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    BuilderShadowSection(
        shadow = layer.shadow,
        resetKey = "path_shadow_$layerKey",
        isParentScrolling = isParentScrolling,
        showOffsets = false,
        onBanner = onBanner,
        onToggle = { enabled ->
            state.updateSelectedLayer { current ->
                if (current is PathLayer) {
                    current.copy(
                        shadow = if (enabled) {
                            current.shadow ?: ShadowSpec(radius = 6f, dx = 0f, dy = 2f, color = "#66000000")
                        } else null
                    )
                } else current
            }
        },
        onUpdate = { transform ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is PathLayer) {
                    val base = current.shadow ?: ShadowSpec(radius = 6f, dx = 0f, dy = 2f, color = "#66000000")
                    current.copy(shadow = transform(base))
                } else current
            }
        },
        onCommit = { state.commitGestureTransaction() }
    )

    InlineLayerTapSection(
        state = state,
        defaultTapAction = state.preset.defaultTapAction,
        onUseZones = onUseZonesForWholeWidget
    )

    var pathAdvancedExpanded by remember(layerKey) { mutableStateOf(false) }
    AdvancedDisclosureSection(
        expanded = pathAdvancedExpanded,
        summary = "SVG path, stroke cap, dash, blend & mask",
        onToggle = { pathAdvancedExpanded = !pathAdvancedExpanded }
    ) {
        BuilderSection(title = "SVG Path Data") {
            BasicTextField(
                value = layer.pathData,
                onValueChange = { next ->
                    state.updateSelectedLayer { current ->
                        if (current is PathLayer) current.copy(pathData = next) else current
                    }
                },
                textStyle = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary),
                cursorBrush = SolidColor(AetherColors.Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 74.dp, max = 140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }

        if (layer.strokeWidth > 0.05f && (!layer.strokeColor.isNullOrBlank() || layer.strokeGradient != null)) {
            BuilderSection(title = "Stroke Cap") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    STROKE_CAPS.forEach { (id, label) ->
                        BuilderChip(
                            label = label,
                            selected = layer.strokeCap.equals(id, ignoreCase = true),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                state.updateSelectedLayer { current ->
                                    if (current is PathLayer) current.copy(strokeCap = id) else current
                                }
                            }
                        )
                    }
                }
            }

            val isDashed = layer.strokeDash >= 1f
            BuilderToggleRow(
                label = "Dashed / Dotted Stroke",
                checked = isDashed,
                onCheckedChange = { enabled ->
                    state.updateSelectedLayer { current ->
                        if (current is PathLayer) {
                            current.copy(
                                strokeDash = if (enabled) (if (current.strokeDash >= 1f) current.strokeDash else 8f) else 0f,
                                strokeDashGap = if (enabled) (if (current.strokeDashGap >= 1f) current.strokeDashGap else 6f) else 0f
                            )
                        } else current
                    }
                }
            )
            AnimatedVisibility(
                visible = isDashed,
                enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.standardSpring()),
                exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.standardSpring())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BuilderSliderRow(
                        label = "Dash Length",
                        valueLabel = "${layer.strokeDash.roundToInt()} dp",
                        value = layer.strokeDash.coerceIn(1f, 36f),
                        valueRange = 1f..36f,
                        hapticDetents = 12,
                        isParentScrolling = isParentScrolling,
                        onValueChange = { next ->
                            state.beginGestureTransaction()
                            state.updateSelectedLayer(inGesture = true) { current ->
                                if (current is PathLayer) current.copy(strokeDash = next.roundToInt().toFloat()) else current
                            }
                        },
                        onValueChangeFinished = { state.commitGestureTransaction() }
                    )
                    BuilderSliderRow(
                        label = "Dash Gap",
                        valueLabel = "${layer.strokeDashGap.roundToInt()} dp",
                        value = layer.strokeDashGap.coerceIn(1f, 36f),
                        valueRange = 1f..36f,
                        hapticDetents = 12,
                        isParentScrolling = isParentScrolling,
                        onValueChange = { next ->
                            state.beginGestureTransaction()
                            state.updateSelectedLayer(inGesture = true) { current ->
                                if (current is PathLayer) current.copy(strokeDashGap = next.roundToInt().toFloat()) else current
                            }
                        },
                        onValueChangeFinished = { state.commitGestureTransaction() }
                    )
                }
            }
        }

        BlendModeSection(layer.blendMode) { mode ->
            state.updateSelectedLayer { current ->
                if (current is PathLayer) current.copy(blendMode = mode) else current
            }
        }

        BuilderSection(title = "Mask Mode") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "none" to "None",
                    "clip_next" to "Clip Next",
                    "clip_all" to "Clip All",
                    "invert_next" to "Cutout Next",
                    "invert_all" to "Cutout All"
                ).forEach { (id, label) ->
                    BuilderChip(
                        label = label,
                        selected = layer.maskMode.equals(id, ignoreCase = true),
                        onClick = {
                            state.updateSelectedLayer { current ->
                                if (current is PathLayer) current.copy(maskMode = id) else current
                            }
                        }
                    )
                }
            }
        }

        if (layer.shadow != null) {
            BuilderShadowOffsetsSection(
                shadow = layer.shadow,
                isParentScrolling = isParentScrolling,
                onUpdate = { transform ->
                    state.beginGestureTransaction()
                    state.updateSelectedLayer(inGesture = true) { current ->
                        if (current is PathLayer && current.shadow != null) {
                            current.copy(shadow = transform(current.shadow))
                        } else current
                    }
                },
                onCommit = { state.commitGestureTransaction() }
            )
        }

        VisibilityFormulaSection(
            visibleWhen = layer.visibleWhen,
            onUpdate = { state.updateSelectedLayerVisibility(it) }
        )
    }
}

@Composable
private fun BuilderShadowSection(
    shadow: ShadowSpec?,
    resetKey: String,
    isParentScrolling: Boolean,
    showOffsets: Boolean = true,
    onBanner: (String, AetherBannerTone) -> Unit,
    onToggle: (Boolean) -> Unit,
    onUpdate: ((ShadowSpec) -> ShadowSpec) -> Unit,
    onCommit: () -> Unit
) {
    val enabled = shadow != null
    BuilderToggleRow(
        label = "Drop Shadow / Glow",
        checked = enabled,
        onCheckedChange = onToggle
    )

    AnimatedVisibility(
        visible = enabled,
        enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.standardSpring()),
        exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.standardSpring())
    ) {
        val current = shadow ?: ShadowSpec(radius = 8f, dx = 0f, dy = 4f, color = "#66000000")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AetherColors.SurfaceElevated)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BuilderColorSection(
                title = "Shadow Color",
                currentHex = current.color,
                swatches = SHADOW_COLOR_SWATCHES,
                nullable = false,
                ignoreAlphaForMatch = false,
                resetKey = resetKey,
                isParentScrolling = isParentScrolling,
                onBanner = onBanner,
                onSelectColor = { hex ->
                    if (hex != null) {
                        onUpdate { it.copy(color = hex) }
                        onCommit()
                    }
                },
                onApplyHex = { normalized ->
                    onUpdate { it.copy(color = normalized) }
                    onCommit()
                },
                onPreviewHex = { normalized ->
                    onUpdate { it.copy(color = normalized) }
                },
                onCommitHex = onCommit
            )
            BuilderSliderRow(
                label = "Shadow Radius",
                valueLabel = "${current.radius.roundToInt()} dp",
                value = current.radius.coerceIn(0f, 24f),
                valueRange = 0f..24f,
                hapticDetents = 12,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    onUpdate { it.copy(radius = next.roundToInt().toFloat()) }
                },
                onValueChangeFinished = onCommit
            )
            if (showOffsets) {
                BuilderShadowOffsetsSection(
                    shadow = current,
                    isParentScrolling = isParentScrolling,
                    onUpdate = onUpdate,
                    onCommit = onCommit
                )
            }
        }
    }
}

@Composable
private fun BuilderShadowOffsetsSection(
    shadow: ShadowSpec,
    isParentScrolling: Boolean,
    onUpdate: ((ShadowSpec) -> ShadowSpec) -> Unit,
    onCommit: () -> Unit
) {
    BuilderSliderRow(
        label = "Shadow X Offset",
        valueLabel = "${if (shadow.dx > 0f) "+" else ""}${shadow.dx.roundToInt()} dp",
        value = shadow.dx.coerceIn(-12f, 12f),
        valueRange = -12f..12f,
        centerZero = true,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            onUpdate { it.copy(dx = next.roundToInt().toFloat()) }
        },
        onValueChangeFinished = onCommit
    )
    BuilderSliderRow(
        label = "Shadow Y Offset",
        valueLabel = "${if (shadow.dy > 0f) "+" else ""}${shadow.dy.roundToInt()} dp",
        value = shadow.dy.coerceIn(-12f, 12f),
        valueRange = -12f..12f,
        centerZero = true,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            onUpdate { it.copy(dy = next.roundToInt().toFloat()) }
        },
        onValueChangeFinished = onCommit
    )
}

@Composable
private fun BuilderColorSection(
    title: String,
    currentHex: String?,
    swatches: List<BuilderSwatch>,
    nullable: Boolean,
    ignoreAlphaForMatch: Boolean,
    resetKey: String,
    isParentScrolling: Boolean = false,
    onBanner: (String, AetherBannerTone) -> Unit,
    onSelectColor: (String?) -> Unit,
    onApplyHex: (String) -> Unit,
    onPreviewHex: ((String) -> Unit)? = null,
    onCommitHex: (() -> Unit)? = null
) {
    val haptics = rememberAetherHaptics()
    var showHexInput by remember(resetKey) { mutableStateOf(false) }
    var showHsbPicker by remember(resetKey) { mutableStateOf(false) }
    var hexDraft by remember(resetKey) { mutableStateOf(currentHex ?: "#E1E0DC") }
    var hsbH by remember(resetKey) { mutableStateOf(210f) }
    var hsbS by remember(resetKey) { mutableStateOf(0.5f) }
    var hsbV by remember(resetKey) { mutableStateOf(0.9f) }
    var lastEmittedHex by remember(resetKey) { mutableStateOf<String?>(null) }

    fun syncHsbFromHex(hex: String?) {
        val parsed = dev.aether.feature.widgets.engine.WidgetCanvasRenderer.parseColorOrNull(hex) ?: return
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(parsed, hsv)
        if (hsv[1] > 0.005f && hsv[2] > 0.005f) {
            hsbH = hsv[0]
        }
        hsbS = hsv[1]
        hsbV = hsv[2]
    }

    fun emitHsbColor() {
        val existingAlpha = if (!currentHex.isNullOrBlank() && !isTransparentHex(currentHex)) {
            (extractHexAlpha(currentHex, 1f) * 255f).roundToInt().coerceIn(0, 255)
        } else {
            255
        }
        val argb = android.graphics.Color.HSVToColor(existingAlpha, floatArrayOf(hsbH, hsbS, hsbV))
        val hex = String.format(Locale.US, "#%08X", argb)
        lastEmittedHex = hex
        hexDraft = hex
        if (onPreviewHex != null) {
            onPreviewHex(hex)
        } else {
            onApplyHex(hex)
        }
    }

    LaunchedEffect(currentHex, showHexInput, showHsbPicker) {
        if (!showHexInput && !currentHex.isNullOrBlank()) {
            hexDraft = currentHex
        }
        if (showHsbPicker && !currentHex.equals(lastEmittedHex, ignoreCase = true)) {
            syncHsbFromHex(currentHex)
        }
    }

    val effectiveSwatches = remember(swatches, nullable) {
        if (nullable && swatches.none { it.hex == null }) {
            listOf(BuilderSwatch("None", null)) + swatches
        } else {
            swatches
        }
    }

    val quickColors = LocalBuilderQuickColors.current
    val recordColor = LocalRecordRecentColor.current

    fun submitHex() {
        val normalized = normalizeBuilderHex(hexDraft)
        if (normalized == null) {
            onBanner("Enter valid hex like #E1E0DC", AetherBannerTone.ERROR)
        } else {
            haptics.confirm()
            recordColor(normalized)
            onApplyHex(normalized)
            showHexInput = false
        }
    }

    val mergedSwatches = remember(effectiveSwatches, quickColors) {
        val existing = effectiveSwatches.mapNotNull { it.hex?.uppercase(Locale.US) }.toSet()
        val extras = quickColors.mapNotNull { hex ->
            val norm = normalizeBuilderHex(hex) ?: return@mapNotNull null
            if (norm in existing) null
            else BuilderSwatch(norm, norm)
        }
        if (extras.isEmpty()) effectiveSwatches else effectiveSwatches + extras
    }

    BuilderSection(
        title = title,
        trailingContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (showHsbPicker) AetherColors.Accent else AetherColors.SurfaceSecondary
                        )
                        .border(
                            0.5.dp,
                            if (showHsbPicker) Color.Transparent else AetherColors.Hairline,
                            CircleShape
                        )
                        .tactileClick(pressedScale = 0.94f) {
                            haptics.tick()
                            showHsbPicker = !showHsbPicker
                            if (showHsbPicker) {
                                showHexInput = false
                                syncHsbFromHex(currentHex)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    BasicText(
                        text = "HSB",
                        style = AetherTypography.Caption.copy(
                            color = if (showHsbPicker) AetherColors.OnAccent else AetherColors.LabelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (showHexInput) AetherColors.Accent else AetherColors.SurfaceSecondary
                        )
                        .border(
                            0.5.dp,
                            if (showHexInput) Color.Transparent else AetherColors.Hairline,
                            CircleShape
                        )
                        .tactileClick(pressedScale = 0.94f) {
                            haptics.tick()
                            showHexInput = !showHexInput
                            if (showHexInput) {
                                showHsbPicker = false
                                if (!currentHex.isNullOrBlank()) {
                                    hexDraft = currentHex
                                }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    BasicText(
                        text = "#HEX",
                        style = AetherTypography.Caption.copy(
                            color = if (showHexInput) AetherColors.OnAccent else AetherColors.LabelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            mergedSwatches.forEach { swatch ->
                val isSelected = matchesSwatchHex(
                    current = currentHex,
                    swatchHex = swatch.hex,
                    ignoreAlphaForOpaque = ignoreAlphaForMatch
                )
                BuilderSwatchDot(
                    swatch = swatch,
                    selected = isSelected,
                    onClick = {
                        recordColor(swatch.hex)
                        onSelectColor(swatch.hex)
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showHsbPicker,
            enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.standardSpring()),
            exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.standardSpring())
        ) {
            val liveArgb = android.graphics.Color.HSVToColor(255, floatArrayOf(hsbH, hsbS, hsbV))
            val liveHex = String.format(Locale.US, "#%06X", liveArgb and 0xFFFFFF)
            val hueSpectrumColors = remember {
                listOf(
                    Color(0xFFFF0000),
                    Color(0xFFFFFF00),
                    Color(0xFF00FF00),
                    Color(0xFF00FFFF),
                    Color(0xFF0000FF),
                    Color(0xFFFF00FF),
                    Color(0xFFFF0000)
                )
            }
            val previewV = hsbV.coerceAtLeast(0.15f)
            val satSpectrumColors = remember(hsbH, previewV) {
                listOf(
                    Color(android.graphics.Color.HSVToColor(255, floatArrayOf(hsbH, 0f, previewV))),
                    Color(android.graphics.Color.HSVToColor(255, floatArrayOf(hsbH, 1f, previewV)))
                )
            }
            val valSpectrumColors = remember(hsbH, hsbS) {
                listOf(
                    Color.Black,
                    Color(android.graphics.Color.HSVToColor(255, floatArrayOf(hsbH, hsbS, 1f)))
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(liveArgb))
                            .border(0.5.dp, AetherColors.Outline, CircleShape)
                    )
                    BasicText(
                        text = liveHex,
                        style = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary, fontSize = 12.sp)
                    )
                }
                BuilderSliderRow(
                    label = "Hue",
                    valueLabel = "${hsbH.roundToInt()}°",
                    value = hsbH.coerceIn(0f, 360f),
                    valueRange = 0f..360f,
                    spectrumColors = hueSpectrumColors,
                    isParentScrolling = isParentScrolling,
                    onValueChange = {
                        hsbH = it
                        if (hsbS < 0.08f) hsbS = 0.65f
                        if (hsbV < 0.08f) hsbV = 0.85f
                        emitHsbColor()
                    },
                    onValueChangeFinished = {
                        onCommitHex?.invoke()
                        recordColor(hexDraft)
                    }
                )
                BuilderSliderRow(
                    label = "Saturation",
                    valueLabel = "${(hsbS * 100f).roundToInt()}%",
                    value = hsbS.coerceIn(0f, 1f),
                    valueRange = 0f..1f,
                    spectrumColors = satSpectrumColors,
                    isParentScrolling = isParentScrolling,
                    onValueChange = {
                        hsbS = it
                        emitHsbColor()
                    },
                    onValueChangeFinished = {
                        onCommitHex?.invoke()
                        recordColor(hexDraft)
                    }
                )
                BuilderSliderRow(
                    label = "Brightness",
                    valueLabel = "${(hsbV * 100f).roundToInt()}%",
                    value = hsbV.coerceIn(0f, 1f),
                    valueRange = 0f..1f,
                    spectrumColors = valSpectrumColors,
                    isParentScrolling = isParentScrolling,
                    onValueChange = {
                        hsbV = it
                        emitHsbColor()
                    },
                    onValueChangeFinished = {
                        onCommitHex?.invoke()
                        recordColor(hexDraft)
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showHexInput,
            enter = fadeIn(AetherMotion.expressiveEffectsSpring()) + expandVertically(AetherMotion.standardSpring()),
            exit = fadeOut(AetherMotion.expressiveEffectsSpring()) + shrinkVertically(AetherMotion.standardSpring())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val previewColor = parseComposeColorOrNull(normalizeBuilderHex(hexDraft))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(previewColor ?: AetherColors.SurfaceElevated)
                        .border(0.5.dp, AetherColors.Outline, CircleShape)
                )
                BasicTextField(
                    value = hexDraft,
                    onValueChange = { if (it.length <= 9) hexDraft = it },
                    singleLine = true,
                    cursorBrush = SolidColor(AetherColors.Accent),
                    textStyle = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitHex() }),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(AetherColors.Accent)
                        .tactileClick(pressedScale = 0.94f) { submitHex() }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    BasicText(
                        text = "Apply",
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.OnAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun BuilderSwatchStripSection(
    title: String,
    currentHex: String?,
    swatches: List<BuilderSwatch>,
    ignoreAlphaForMatch: Boolean = false,
    onSelect: (String?) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        BasicText(
            text = title,
            style = AetherTypography.Caption.copy(
                color = AetherColors.LabelSecondary,
                fontWeight = FontWeight.Medium
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            swatches.forEach { swatch ->
                val isSelected = matchesSwatchHex(
                    current = currentHex,
                    swatchHex = swatch.hex,
                    ignoreAlphaForOpaque = ignoreAlphaForMatch
                )
                BuilderSwatchDot(
                    swatch = swatch,
                    selected = isSelected,
                    onClick = { onSelect(swatch.hex) }
                )
            }
        }
    }
}

@Composable
private fun BuilderSwatchDot(
    swatch: BuilderSwatch,
    selected: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberAetherHaptics()
    val parsedColor = remember(swatch.hex) { parseComposeColorOrNull(swatch.hex) }
    val isNoneOrTransparent = swatch.hex == null || swatch.isTransparent

    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) AetherColors.Accent else Color(0x30FFFFFF),
                shape = CircleShape
            )
            .padding(3.dp)
            .clip(CircleShape)
            .background(if (isNoneOrTransparent) AetherColors.SurfaceElevated else (parsedColor ?: AetherColors.SurfaceSecondary))
            .tactileClick(pressedScale = 0.92f) {
                if (!selected) haptics.tick()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (swatch.hex == null) {
            BasicText(
                text = "×",
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelPrimary.copy(alpha = 0.8f),
                    fontWeight = FontWeight.Bold
                )
            )
        } else if (swatch.isTransparent) {
            Canvas(modifier = Modifier.size(22.dp)) {
                drawLine(
                    color = AetherColors.Red.copy(alpha = 0.85f),
                    start = Offset(4f, size.height - 4f),
                    end = Offset(size.width - 4f, 4f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun GroupEditSection(
    layer: GroupLayer,
    layerKey: String,
    state: WidgetBuilderState,
    isParentScrolling: Boolean,
    onUseZonesForWholeWidget: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val haptics = rememberAetherHaptics()

    BuilderSection(title = "Group Name") {
        BasicTextField(
            value = layer.name,
            onValueChange = { next ->
                state.updateSelectedLayer { current ->
                    if (current is GroupLayer) current.copy(name = next) else current
                }
            },
            singleLine = true,
            textStyle = AetherTypography.Body.copy(color = AetherColors.LabelPrimary),
            cursorBrush = SolidColor(AetherColors.Accent),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AetherColors.SurfaceSecondary)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }

    BuilderSection(title = "Auto-Stack Layout") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("free" to "Free", "row" to "Row", "column" to "Column").forEach { (id, label) ->
                BuilderChip(
                    label = label,
                    selected = layer.layoutMode.equals(id, ignoreCase = true),
                    modifier = Modifier.weight(1f),
                    onClick = { state.updateSelectedGroupLayout(layoutMode = id) }
                )
            }
        }
    }

    if (!layer.layoutMode.equals("free", ignoreCase = true)) {
        BuilderSliderRow(
            label = "Spacing",
            valueLabel = "${layer.spacing.roundToInt()} dp",
            value = layer.spacing.coerceIn(0f, 48f),
            valueRange = 0f..48f,
            hapticDetents = 12,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedGroupLayout(spacing = next.roundToInt().toFloat(), inGesture = true)
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )
        BuilderSection(title = "Align Items") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("start" to "Start", "center" to "Center", "end" to "End").forEach { (id, label) ->
                    BuilderChip(
                        label = label,
                        selected = layer.alignItems.equals(id, ignoreCase = true),
                        modifier = Modifier.weight(1f),
                        onClick = { state.updateSelectedGroupLayout(alignItems = id) }
                    )
                }
            }
        }
    }

    BuilderSliderRow(
        label = "Group Opacity",
        valueLabel = "${(layer.alpha * 100f).roundToInt()}%",
        value = layer.alpha.coerceIn(0f, 1f),
        valueRange = 0f..1f,
        hapticDetents = 10,
        isParentScrolling = isParentScrolling,
        onValueChange = { next ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is GroupLayer) current.copy(alpha = next) else current
            }
        },
        onValueChangeFinished = { state.commitGestureTransaction() }
    )

    BuilderColorSection(
        title = "Shared Tint Override",
        currentHex = layer.tintColor,
        swatches = LAYER_COLOR_SWATCHES,
        nullable = true,
        ignoreAlphaForMatch = true,
        resetKey = "group_tint_$layerKey",
        isParentScrolling = isParentScrolling,
        onBanner = onBanner,
        onSelectColor = { hex ->
            state.updateSelectedLayer { current ->
                if (current is GroupLayer) current.copy(tintColor = hex) else current
            }
        },
        onApplyHex = { normalized ->
            state.updateSelectedLayer { current ->
                if (current is GroupLayer) current.copy(tintColor = normalized) else current
            }
        },
        onPreviewHex = { normalized ->
            state.beginGestureTransaction()
            state.updateSelectedLayer(inGesture = true) { current ->
                if (current is GroupLayer) current.copy(tintColor = normalized) else current
            }
        },
        onCommitHex = { state.commitGestureTransaction() }
    )

    BuilderActionChip(
        label = "Ungroup ${layer.children.size} Layers",
        icon = Icons.Rounded.Layers,
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            if (state.ungroupSelectedLayer()) {
                haptics.confirm()
                onBanner("Group ungrouped", AetherBannerTone.INFO)
            }
        }
    )

    InlineLayerTapSection(
        state = state,
        defaultTapAction = state.preset.defaultTapAction,
        onUseZones = onUseZonesForWholeWidget
    )

    var groupAdvancedExpanded by remember(layerKey) { mutableStateOf(false) }
    AdvancedDisclosureSection(
        expanded = groupAdvancedExpanded,
        summary = "Blend mode, shared stroke & rules",
        onToggle = { groupAdvancedExpanded = !groupAdvancedExpanded }
    ) {
        BlendModeSection(layer.blendMode) { mode ->
            state.updateSelectedLayer { current ->
                if (current is GroupLayer) current.copy(blendMode = mode) else current
            }
        }

        BuilderColorSection(
            title = "Shared Stroke Color",
            currentHex = layer.sharedStrokeColor,
            swatches = LAYER_COLOR_SWATCHES,
            nullable = true,
            ignoreAlphaForMatch = true,
            resetKey = "group_stroke_$layerKey",
            isParentScrolling = isParentScrolling,
            onBanner = onBanner,
            onSelectColor = { hex ->
                state.updateSelectedLayer { current ->
                    if (current is GroupLayer) {
                        current.copy(
                            sharedStrokeColor = hex,
                            sharedStrokeWidth = if (hex != null) (current.sharedStrokeWidth ?: 2f) else null
                        )
                    } else current
                }
            },
            onApplyHex = { normalized ->
                state.updateSelectedLayer { current ->
                    if (current is GroupLayer) {
                        current.copy(
                            sharedStrokeColor = normalized,
                            sharedStrokeWidth = current.sharedStrokeWidth ?: 2f
                        )
                    } else current
                }
            },
            onPreviewHex = { normalized ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current is GroupLayer) {
                        current.copy(
                            sharedStrokeColor = normalized,
                            sharedStrokeWidth = current.sharedStrokeWidth ?: 2f
                        )
                    } else current
                }
            },
            onCommitHex = { state.commitGestureTransaction() }
        )

        BuilderSliderRow(
            label = "Shared Stroke Width",
            valueLabel = layer.sharedStrokeWidth?.let { "${formatOneDecimal(it)} dp" } ?: "Off",
            value = (layer.sharedStrokeWidth ?: 0f).coerceIn(0f, 12f),
            valueRange = 0f..12f,
            hapticDetents = 12,
            isParentScrolling = isParentScrolling,
            onValueChange = { next ->
                state.beginGestureTransaction()
                state.updateSelectedLayer(inGesture = true) { current ->
                    if (current !is GroupLayer) return@updateSelectedLayer current
                    val sw = roundHalf(next)
                    if (sw <= 0.05f) {
                        current.copy(sharedStrokeWidth = null)
                    } else {
                        current.copy(
                            sharedStrokeWidth = sw,
                            sharedStrokeColor = current.sharedStrokeColor ?: "#FFE1E0DC"
                        )
                    }
                }
            },
            onValueChangeFinished = { state.commitGestureTransaction() }
        )

        VisibilityFormulaSection(
            visibleWhen = layer.visibleWhen,
            onUpdate = { state.updateSelectedLayerVisibility(it) }
        )
    }
}

@Composable
private fun VisibilityFormulaSection(
    visibleWhen: String?,
    onUpdate: (String?) -> Unit
) {
    val current = visibleWhen.orEmpty()
    val playingExpr = "\$if(mi(state)=PLAYING, 1, 0)\$"
    val chargingExpr = "\$if(bi(charging)=1, 1, 0)\$"
    BuilderSection(title = "Visibility Rule") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BuilderChip(
                label = "Always",
                selected = current.isBlank(),
                onClick = { onUpdate(null) }
            )
            BuilderChip(
                label = "When Playing",
                selected = current == playingExpr,
                onClick = { onUpdate(playingExpr) }
            )
            BuilderChip(
                label = "When Charging",
                selected = current == chargingExpr,
                onClick = { onUpdate(chargingExpr) }
            )
        }
        if (current.isNotBlank()) {
            BasicTextField(
                value = current,
                onValueChange = { onUpdate(it) },
                singleLine = true,
                textStyle = AetherTypography.Mono.copy(
                    color = AetherColors.LabelPrimary,
                    fontSize = 11.5.sp
                ),
                cursorBrush = SolidColor(AetherColors.Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun BlendModeSection(selected: String, onSelect: (String) -> Unit) {
    var sheetOpen by remember { mutableStateOf(false) }
    val normalizedSelected = remember(selected) {
        val k = selected.trim().lowercase(Locale.US).ifEmpty { "normal" }
        when (k) {
            "cutout" -> "clear"
            "add", "linear_dodge" -> "plus"
            else -> k
        }
    }
    val isNormal = normalizedSelected == "normal"
    val currentLabel = blendModeLabel(normalizedSelected)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AetherColors.SurfaceElevated)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
            .tactileClick(pressedScale = 0.985f) { sheetOpen = true }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        BasicText(
            text = "Blend Mode",
            style = AetherTypography.BodyMedium.copy(color = AetherColors.LabelPrimary)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BasicText(
                text = currentLabel,
                style = AetherTypography.Caption.copy(
                    color = if (isNormal) AetherColors.LabelSecondary else AetherColors.Accent,
                    fontWeight = if (isNormal) FontWeight.Normal else FontWeight.SemiBold
                )
            )
            AetherIcon(
                imageVector = Icons.Rounded.ChevronRight,
                tint = AetherColors.LabelTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    if (sheetOpen) {
        BlendModeLivePickerSheet(
            selected = normalizedSelected,
            onSelect = onSelect,
            onDismiss = { sheetOpen = false }
        )
    }
}

/** Scrimless bottom-docked sheet so the widget canvas above stays fully visible while live-testing modes. */
@Composable
private fun BlendModeLivePickerSheet(
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberAetherHaptics()
    val scope = rememberCoroutineScope()
    val dragOffsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(1f) }
    val enterOffset = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        enterOffset.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
        )
    }

    val animateDismiss: () -> Unit = {
        scope.launch {
            enterOffset.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)
            )
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = animateDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                w.setDimAmount(0f)
                w.setWindowAnimations(0)
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val maxSheetHeight = (maxHeight * 0.48f).coerceIn(280.dp, 420.dp)

            // Transparent tap-outside area keeps the canvas completely crisp & bright
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = animateDismiss
                    )
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .onSizeChanged { sheetHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                    .graphicsLayer {
                        translationY = enterOffset.value * sheetHeightPx + dragOffsetY.value
                    }
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            scope.launch {
                                dragOffsetY.snapTo((dragOffsetY.value + delta).coerceAtLeast(0f))
                            }
                        },
                        onDragStopped = { velocity ->
                            if (dragOffsetY.value > sheetHeightPx * 0.28f || velocity > 900f) {
                                animateDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                }
                            }
                        }
                    ),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = AetherColors.SurfaceElevated,
                border = BorderStroke(0.5.dp, AetherColors.Hairline),
                shadowElevation = 20.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(AetherColors.LabelTertiary.copy(alpha = 0.45f))
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BasicText(
                            text = "Blend Mode",
                            style = AetherTypography.NavTitle.copy(
                                fontSize = 20.sp,
                                lineHeight = 25.sp,
                                color = AetherColors.LabelPrimary
                            )
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .tactileClick(pressedScale = 0.94f, onClick = animateDismiss)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = "Done",
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.Accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    HairlineDivider()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BLEND_MODE_GROUPS.forEach { group ->
                            IosGroupedSection(title = group.title) {
                                group.modes.forEachIndexed { idx, (id, label) ->
                                    val isSelected = selected == id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = ripple(color = AetherColors.Accent.copy(alpha = 0.14f))
                                            ) {
                                                if (!isSelected) {
                                                    haptics.tick()
                                                    onSelect(id)
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        BasicText(
                                            text = label,
                                            style = AetherTypography.BodyMedium.copy(
                                                color = if (isSelected) AetherColors.Accent else AetherColors.LabelPrimary,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        )
                                        if (isSelected) {
                                            AetherIcon(
                                                imageVector = Icons.Rounded.Check,
                                                tint = AetherColors.Accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    if (idx < group.modes.lastIndex) {
                                        HairlineDivider(startIndent = true)
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun GradientTypeRow(selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GRADIENT_TYPES.forEach { (id, label) ->
            BuilderChip(
                label = label,
                selected = selected.equals(id, ignoreCase = true),
                modifier = Modifier.weight(1f),
                onClick = { onSelect(id) }
            )
        }
    }
}

@Composable
private fun BuilderSection(
    title: String,
    trailingContent: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicText(
                text = title,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelSecondary,
                    fontWeight = FontWeight.Medium
                )
            )
            trailingContent?.invoke()
        }
        content()
    }
}

@Composable
private fun BuilderToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        BasicText(
            text = label,
            style = AetherTypography.Body.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium
            )
        )
        IosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun BuilderSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    centerZero: Boolean = false,
    spectrumColors: List<Color>? = null,
    hapticDetents: Int = 0,
    isParentScrolling: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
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
            centerZero = centerZero,
            spectrumColors = spectrumColors,
            hapticDetents = if (centerZero) 0 else hapticDetents,
            isParentScrolling = isParentScrolling,
            allowTapToSeek = false
        )
    }
}

@Composable
private fun BuilderChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 12.dp
) {
    val haptics = rememberAetherHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val bg by animateColorAsState(
        targetValue = if (selected) AetherColors.Accent else AetherColors.SurfaceSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "builderChipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
        animationSpec = AetherMotion.expressiveEffectsSpring(),
        label = "builderChipFg"
    )
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 9.dp
            selected -> 20.dp
            else -> 13.dp
        },
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "builderChipCorner"
    )
    val shape = RoundedCornerShape(corner)

    Box(
        modifier = modifier
            .height(36.dp)
            .widthIn(min = 52.dp)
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
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.Caption.copy(
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun BuilderActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val shape = RoundedCornerShape(13.dp)
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, shape)
            .tactileClick(pressedScale = 0.95f) {
                haptics.tick()
                onClick()
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        AetherIcon(
            imageVector = icon,
            tint = AetherColors.Accent,
            modifier = Modifier.size(15.dp)
        )
        BasicText(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.Caption.copy(
                color = AetherColors.LabelPrimary,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

private fun isTransparentHex(hex: String?): Boolean {
    if (hex.isNullOrBlank()) return false
    val color = parseComposeColorOrNull(hex) ?: return false
    return color.alpha <= 0.004f
}

private fun matchesSwatchHex(
    current: String?,
    swatchHex: String?,
    ignoreAlphaForOpaque: Boolean = false
): Boolean {
    if (swatchHex == null) return current.isNullOrBlank()
    if (current.isNullOrBlank()) return false
    if (isTransparentHex(swatchHex)) return isTransparentHex(current)
    if (isTransparentHex(current)) return false
    val curColor = parseComposeColorOrNull(current)
        ?: return current.equals(swatchHex, ignoreCase = true)
    val swColor = parseComposeColorOrNull(swatchHex)
        ?: return current.equals(swatchHex, ignoreCase = true)
    val rgbMatches = curColor.red == swColor.red &&
        curColor.green == swColor.green &&
        curColor.blue == swColor.blue
    return if (ignoreAlphaForOpaque) rgbMatches else (rgbMatches && curColor.alpha == swColor.alpha)
}

private fun roundHalf(value: Float): Float = (value * 2f).roundToInt() / 2f

private fun formatOneDecimal(value: Float): String {
    val rounded = roundHalf(value)
    return if (rounded % 1f == 0f) {
        rounded.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", rounded)
    }
}

private fun formatSignedDecimal(value: Float): String {
    val rounded = (value * 100f).roundToInt() / 100f
    return when {
        abs(rounded) < 0.001f -> "0.00"
        rounded > 0f -> String.format(Locale.US, "+%.2f", rounded)
        else -> String.format(Locale.US, "%.2f", rounded)
    }
}
