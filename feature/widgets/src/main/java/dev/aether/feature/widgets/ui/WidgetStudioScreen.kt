package dev.aether.feature.widgets.ui

import dev.aether.core.designsystem.components.ConfirmDestructiveSheet
import dev.aether.core.designsystem.components.DiscardChangesSheet
import androidx.compose.foundation.ScrollState
import android.app.WallpaperManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.graphics.Canvas as AndroidCanvas
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import dev.aether.feature.widgets.engine.CalendarStateReader
import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.engine.WeatherStateStore
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Grid4x4
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherFilePickerBackend
import dev.aether.core.designsystem.components.AetherFilePickerSheet
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosActionRow
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosPillButton
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.data.PinWidgetResult
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.engine.WidgetCanvasRenderer
import dev.aether.feature.widgets.model.WidgetAnchor
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetFontPreset
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetStyleClipboard
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.model.WidgetTapOverride
import dev.aether.feature.widgets.model.WidgetTextCasePreset
import dev.aether.feature.widgets.model.WidgetTextShadowPreset
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.PresetDecodeReport
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.WidgetPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private enum class StudioMode(val label: String) {
    QUICK_STYLE("Quick Style"),
    BUILD("Build")
}

private enum class StudioTab(val label: String) {
    STYLE("Style"),
    TYPE("Type"),
    LAYOUT("Layout")
}

private enum class BuilderTab(val label: String) {
    LAYERS("Layers"),
    EDIT("Edit"),
    POSITION("Pos"),
    TOUCH("Touch")
}

private enum class ImagePickTarget {
    NEW_IMAGE_LAYER,
    SELECTED_IMAGE_LAYER,
    SELECTED_SHAPE_FILL
}

private enum class FontPickTarget {
    GLOBAL_OVERRIDE,
    SELECTED_TEXT_LAYER
}

private val CURATED_ACCENTS = listOf(
    ColorSwatch("Default", null, null),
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
    ColorSwatch("Preset", null, null),
    ColorSwatch("White", "#FFFFFF", Color(0xFFFFFFFF)),
    ColorSwatch("Ivory", "#E1E0DC", Color(0xFFE1E0DC)),
    ColorSwatch("Silver", "#C7C7CC", Color(0xFFC7C7CC)),
    ColorSwatch("Muted", "#8E8E93", Color(0xFF8E8E93)),
    ColorSwatch("Obsidian", "#111113", Color(0xFF111113))
)

private val CURATED_BORDER_COLORS = listOf(
    ColorSwatch("Preset", null, null),
    ColorSwatch("Ivory", "#E1E0DC", Color(0xFFE1E0DC)),
    ColorSwatch("White", "#FFFFFF", Color(0xFFFFFFFF)),
    ColorSwatch("Steel", "#7C7D85", Color(0xFF7C7D85)),
    ColorSwatch("Graphite", "#3A3A40", Color(0xFF3A3A40)),
    ColorSwatch("Amber", "#E5B567", Color(0xFFE5B567))
)

@Composable
fun WidgetStudioScreen(
    bundle: WidgetBundleRecord,
    repository: WidgetRepository,
    activeWallpaperPath: String?,
    activeWallpaperIsVideo: Boolean,
    activeWallpaperColorMatrix: FloatArray? = null,
    onClose: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    onRevealSystemWallpaperChange: (Boolean) -> Unit = {},
    onFetchSystemWallpaperFile: (suspend () -> File?)? = null,
    wallpaperRefreshKey: Int = 0,
    filePickerBackend: AetherFilePickerBackend? = null,
    onDirtyChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()
    // Start from the config the widget list already loaded, so the first preview frame
    // uses the saved style instead of the default one (prevents a visible jump on open).
    val cachedConfig = remember(bundle.id) {
        repository.lastConfig.takeIf { it != WidgetEngineConfig() }
    }
    val configOrNull by repository.config.collectAsStateWithLifecycle(initialValue = cachedConfig)
    val config = configOrNull ?: WidgetEngineConfig()

    val savedOverride = config.styleOverrides[bundle.id] ?: WidgetStyleOverride()
    val pinnedCount = config.instanceBindings.values.count { it == bundle.id }
    val recommendedSlot = remember(bundle.id) {
        WidgetSlot.recommendForCanvas(bundle.canvasWidth, bundle.canvasHeight)
    }

    val cachedOverride = cachedConfig?.styleOverrides?.get(bundle.id) ?: WidgetStyleOverride()
    var draftOverride by remember(bundle.id) { mutableStateOf(cachedOverride) }
    var initializedFromStore by remember(bundle.id) { mutableStateOf(cachedConfig != null) }

    val autoOpenBuild = remember(bundle.id) {
        bundle.author.equals("Aether Studio", ignoreCase = true) &&
            (System.currentTimeMillis() - bundle.addedAtEpochMs) in 0L..15_000L
    }
    var studioMode by remember(bundle.id) {
        mutableStateOf(if (autoOpenBuild) StudioMode.BUILD else StudioMode.QUICK_STYLE)
    }
    var activeTab by remember(bundle.id) { mutableStateOf(StudioTab.STYLE) }
    var activeBuilderTab by remember(bundle.id) { mutableStateOf(BuilderTab.LAYERS) }
    var activeTool by remember(bundle.id) { mutableStateOf(IllustratorTool.SELECT) }
    var inspectorDetent by remember(bundle.id) { mutableStateOf(InspectorDetent.HALF) }
    var previewQuickStyleInBuild by remember(bundle.id) { mutableStateOf(false) }
    var preBakePreset by remember(bundle.id) { mutableStateOf<WidgetPreset?>(null) }
    var preBakeOverride by remember(bundle.id) { mutableStateOf<WidgetStyleOverride?>(null) }
    var showShapePicker by remember(bundle.id) { mutableStateOf(false) }
    var showSvgPicker by remember(bundle.id) { mutableStateOf(false) }
    var imagePickTarget by remember(bundle.id) { mutableStateOf(ImagePickTarget.SELECTED_IMAGE_LAYER) }
    var weatherCity by remember { mutableStateOf(WeatherStateStore.readCached(context).city) }
    var calendarGranted by remember { mutableStateOf(CalendarStateReader.hasPermission(context)) }
    var selectedPinSlot by remember(bundle.id) { mutableStateOf(recommendedSlot) }
    var displayName by remember(bundle.id, bundle.name) { mutableStateOf(bundle.name) }

    var showOverflowSheet by remember { mutableStateOf(false) }
    var showRenameSheet by remember { mutableStateOf(false) }
    var showAppPickerSheet by remember { mutableStateOf(false) }
    var activeFontPickTarget by remember { mutableStateOf<FontPickTarget?>(null) }
    var showJsonEditor by remember { mutableStateOf(false) }
    var jsonDraft by remember(bundle.id) { mutableStateOf("") }
    var jsonBaseline by remember(bundle.id) { mutableStateOf("") }

    LaunchedEffect(bundle.id, configOrNull) {
        val loadedConfig = configOrNull ?: return@LaunchedEffect
        if (!initializedFromStore) {
            val stored = loadedConfig.styleOverrides[bundle.id] ?: WidgetStyleOverride()
            draftOverride = stored
            initializedFromStore = true
        }
    }

    var renderTick by remember { mutableLongStateOf(0L) }

    var preset by remember(bundle.id) { mutableStateOf(repository.loadPreset(bundle)) }
    val builderState = remember(bundle.id) {
        WidgetBuilderState(
            initialPreset = preset ?: WidgetPreset(
                id = bundle.id,
                name = bundle.name,
                author = bundle.author
            )
        )
    }

    val styleDirty = initializedFromStore && draftOverride != savedOverride
    val hasUnsavedChanges = styleDirty || builderState.isDirty

    var showDiscardStudio by remember(bundle.id) { mutableStateOf(false) }
    var showDiscardJson by remember(bundle.id) { mutableStateOf(false) }
    var showResetStyleConfirm by remember(bundle.id) { mutableStateOf(false) }
    var showDeleteWidgetConfirm by remember(bundle.id) { mutableStateOf(false) }
    val jsonDirty = showJsonEditor && jsonDraft != jsonBaseline
    val isDirty = hasUnsavedChanges || jsonDirty
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }
    DisposableEffect(Unit) {
        onDispose { onDirtyChange(false) }
    }
    val requestClose = {
        if (hasUnsavedChanges) showDiscardStudio = true else onClose()
    }
    val requestCloseJson = {
        if (jsonDraft != jsonBaseline) showDiscardJson = true else showJsonEditor = false
    }

    val openJsonEditor = {
        val raw = repository.readPresetJson(bundle).orEmpty()
        val prettyBaseline = runCatching { PresetJson.prettyPrint(raw) }.getOrDefault(raw)
        val draftSource = if (builderState.isDirty) {
            runCatching {
                PresetJson.prettySerializer.encodeToString(WidgetPreset.serializer(), builderState.preset)
            }.getOrDefault(prettyBaseline)
        } else {
            prettyBaseline
        }
        jsonBaseline = prettyBaseline
        jsonDraft = draftSource
        showOverflowSheet = false
        showJsonEditor = true
    }

    BackHandler {
        when {
            showJsonEditor -> requestCloseJson()
            activeFontPickTarget != null -> activeFontPickTarget = null
            showAppPickerSheet -> showAppPickerSheet = false
            showRenameSheet -> showRenameSheet = false
            showOverflowSheet -> showOverflowSheet = false
            else -> requestClose()
        }
    }

    LaunchedEffect(Unit) {
        val weatherRes = WeatherStateStore.refreshIfStale(context)
        weatherRes.onSuccess { snap ->
            weatherCity = snap.city
            renderTick++
        }
        while (true) {
            delay(15_000L)
            renderTick++
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var wallpaperRefreshTick by remember { mutableIntStateOf(0) }
    var pausedSinceMount by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> pausedSinceMount = true
                Lifecycle.Event.ON_RESUME -> {
                    if (pausedSinceMount) {
                        pausedSinceMount = false
                        wallpaperRefreshTick++
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(context) {
        val wm = runCatching { WallpaperManager.getInstance(context.applicationContext) }.getOrNull()
        val handler = Handler(Looper.getMainLooper())
        val debouncedBump = Runnable { wallpaperRefreshTick++ }
        val listener = WallpaperManager.OnColorsChangedListener { _, which ->
            if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                handler.removeCallbacks(debouncedBump)
                handler.postDelayed(debouncedBump, 350L)
            }
        }
        if (wm != null) {
            runCatching { wm.addOnColorsChangedListener(listener, handler) }
        }
        onDispose {
            handler.removeCallbacks(debouncedBump)
            if (wm != null) {
                runCatching { wm.removeOnColorsChangedListener(listener) }
            }
        }
    }

    var wallpaperBitmap by remember(activeWallpaperPath, activeWallpaperIsVideo) { mutableStateOf<Bitmap?>(null) }
    var backdropLoadDone by remember(activeWallpaperPath, activeWallpaperIsVideo) { mutableStateOf(false) }
    LaunchedEffect(activeWallpaperPath, activeWallpaperIsVideo, wallpaperRefreshTick, wallpaperRefreshKey) {
        // Keep the existing preview backdrop visible during resume/system refreshes to avoid flicker.
        val loaded = withContext(Dispatchers.IO) {
            WallpaperPaletteExtractor.loadBackdropBitmap(
                context = context,
                activeWallpaperPath = activeWallpaperPath,
                activeWallpaperIsVideo = activeWallpaperIsVideo
            )
        }
        val old = wallpaperBitmap
        wallpaperBitmap = loaded
        backdropLoadDone = true
        old?.takeUnless { it.isRecycled || it === loaded }?.recycle()
    }

    val colorMatrixKey = remember(activeWallpaperColorMatrix) {
        activeWallpaperColorMatrix?.contentHashCode() ?: 0
    }
    var wallpaperPalette by remember { mutableStateOf(WallpaperColorPalette()) }
    LaunchedEffect(
        wallpaperBitmap,
        backdropLoadDone,
        colorMatrixKey,
        activeWallpaperPath,
        activeWallpaperIsVideo,
        wallpaperRefreshTick,
        wallpaperRefreshKey
    ) {
        if (!backdropLoadDone) return@LaunchedEffect
        val previewBmp = wallpaperBitmap
        val nextPalette = if (previewBmp != null && !previewBmp.isRecycled) {
            withContext(Dispatchers.Default) {
                WallpaperPaletteExtractor.extract(
                    context = context,
                    wallpaperBitmap = previewBmp,
                    colorMatrixValues = activeWallpaperColorMatrix
                )
            }
        } else {
            val sampledBmp = withContext(Dispatchers.IO) {
                WallpaperPaletteExtractor.loadPaletteBitmap(
                    context = context,
                    activeWallpaperPath = activeWallpaperPath,
                    activeWallpaperIsVideo = activeWallpaperIsVideo,
                    onFetchSystemWallpaperFile = onFetchSystemWallpaperFile
                )
            }
            try {
                withContext(Dispatchers.Default) {
                    WallpaperPaletteExtractor.extract(
                        context = context,
                        wallpaperBitmap = sampledBmp,
                        colorMatrixValues = activeWallpaperColorMatrix
                    )
                }
            } finally {
                sampledBmp?.takeUnless { it.isRecycled }?.recycle()
            }
        }
        wallpaperPalette = nextPalette
    }
    val useLiveSystemWallpaper = wallpaperBitmap == null && backdropLoadDone
    LaunchedEffect(useLiveSystemWallpaper) {
        onRevealSystemWallpaperChange(useLiveSystemWallpaper)
    }
    DisposableEffect(Unit) {
        onDispose {
            onRevealSystemWallpaperChange(false)
            wallpaperBitmap?.takeUnless { it.isRecycled }?.recycle()
        }
    }

    val slotAspect = (selectedPinSlot.defaultWidthDp.toFloat() / selectedPinSlot.defaultHeightDp.toFloat())
        .coerceIn(0.85f, 4.1f)
    val buildAspect = (
        builderState.preset.canvas.width.coerceAtLeast(1f) /
            builderState.preset.canvas.height.coerceAtLeast(1f)
        ).coerceIn(0.45f, 4.2f)
    val activeQuickPreset = if (builderState.isDirty) builderState.preset else preset
    var previewBitmap by remember(bundle.id) { mutableStateOf<Bitmap?>(null) }
    var buildPreviewBitmap by remember(bundle.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(bundle.id, studioMode, activeQuickPreset, selectedPinSlot, draftOverride, config.toggleStates, renderTick, initializedFromStore) {
        if (studioMode != StudioMode.QUICK_STYLE) return@LaunchedEffect
        // Never draw with the placeholder style while the saved one is still loading
        if (!initializedFromStore) return@LaunchedEffect
        val p = activeQuickPreset ?: return@LaunchedEffect
        val next = withContext(Dispatchers.Default) {
            val targetW = 900
            val targetH = (targetW / slotAspect).roundToInt().coerceIn(220, 900)
            repository.renderer.render(
                preset = p,
                bundleDir = File(bundle.bundleDirPath),
                targetWidthPx = targetW,
                targetHeightPx = targetH,
                toggleStates = config.toggleStates,
                styleOverride = draftOverride,
                fillTargetBounds = true,
                useCachedSnapshot = true
            )
        }
        previewBitmap = next
    }
    LaunchedEffect(
        bundle.id,
        studioMode,
        builderState.preset,
        config.toggleStates,
        renderTick,
        previewQuickStyleInBuild,
        draftOverride
    ) {
        if (studioMode != StudioMode.BUILD) return@LaunchedEffect
        val p = builderState.preset
        val activeBuildOverride = if (previewQuickStyleInBuild) draftOverride else WidgetStyleOverride()
        val next = withContext(Dispatchers.Default) {
            val aspect = (p.canvas.width.coerceAtLeast(1f) / p.canvas.height.coerceAtLeast(1f))
                .coerceIn(0.45f, 4.2f)
            val targetW = 900
            val targetH = (targetW / aspect).roundToInt().coerceIn(220, 900)
            repository.renderer.render(
                preset = p,
                bundleDir = File(bundle.bundleDirPath),
                targetWidthPx = targetW,
                targetHeightPx = targetH,
                toggleStates = config.toggleStates,
                styleOverride = activeBuildOverride,
                fillTargetBounds = false,
                useCachedSnapshot = true
            )
        }
        buildPreviewBitmap = next
    }

    val imageAssetPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val target = imagePickTarget
            scope.launch {
                val res = repository.importBundleImageAssetWithSize(bundle.id, uri)
                res.onSuccess { asset ->
                    when (target) {
                        ImagePickTarget.NEW_IMAGE_LAYER -> {
                            builderState.addImportedImageLayer(asset.relativePath, asset.width, asset.height)
                            activeBuilderTab = BuilderTab.EDIT
                            inspectorDetent = InspectorDetent.HALF
                        }
                        ImagePickTarget.SELECTED_IMAGE_LAYER -> {
                            builderState.updateSelectedLayer { layer ->
                                if (layer is ImageLayer) layer.copy(src = asset.relativePath) else layer
                            }
                        }
                        ImagePickTarget.SELECTED_SHAPE_FILL -> {
                            builderState.updateSelectedLayer { layer ->
                                if (layer is ShapeLayer) {
                                    layer.copy(
                                        fillImage = asset.relativePath,
                                        fillColor = null,
                                        fillGradient = null
                                    )
                                } else layer
                            }
                        }
                    }
                    renderTick++
                    onBanner("Photo imported to widget", AetherBannerTone.SUCCESS)
                }.onFailure { err ->
                    onBanner(err.message ?: "Failed to import image", AetherBannerTone.ERROR)
                }
            }
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        calendarGranted = granted
        if (granted) {
            renderTick++
            onBanner("Calendar access granted", AetherBannerTone.SUCCESS)
        } else {
            onBanner("Calendar permission denied", AetherBannerTone.INFO)
        }
    }

    val applyBuilderFontUri: (Uri) -> Unit = { uri ->
        scope.launch {
            val res = repository.importBundleFontAsset(bundle.id, uri)
            res.onSuccess { (relPath, fontName) ->
                builderState.updateSelectedLayer { layer ->
                    if (layer is TextLayer) layer.copy(font = relPath) else layer
                }
                onBanner("Applied font '$fontName' to text layer", AetherBannerTone.SUCCESS)
            }.onFailure { err ->
                onBanner(err.message ?: "Failed to import font", AetherBannerTone.ERROR)
            }
        }
    }

    val applyGlobalFontUri: (Uri) -> Unit = { uri ->
        scope.launch {
            val res = repository.importFontFromUri(uri)
            res.onSuccess { (path, fontName) ->
                val updated = draftOverride.copy(
                    fontPreset = WidgetFontPreset.CUSTOM,
                    customFontPath = path,
                    customFontName = fontName
                )
                draftOverride = updated
                repository.saveStyleOverride(bundle.id, updated)
                onBanner("Saved font '$fontName'", AetherBannerTone.SUCCESS)
            }.onFailure { err ->
                onBanner(err.message ?: "Failed to import font", AetherBannerTone.ERROR)
            }
        }
    }

    val builderFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) applyBuilderFontUri(uri)
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) applyGlobalFontUri(uri)
    }

    val saveAllPending: suspend (Boolean) -> Boolean = { showBanner ->
        var ok = true
        val hadPresetChanges = builderState.isDirty
        val hadStyleChanges = initializedFromStore && draftOverride != savedOverride

        if (hadPresetChanges) {
            val serialized = runCatching {
                PresetJson.prettySerializer.encodeToString(WidgetPreset.serializer(), builderState.preset)
            }.onFailure { err ->
                ok = false
                onBanner(err.message ?: "Failed to serialize widget", AetherBannerTone.ERROR)
            }.getOrNull()
            if (serialized != null) {
                val res = repository.updateBundlePresetJson(bundle.id, serialized)
                res.onSuccess { (updatedRecord, _) ->
                    val saved = repository.loadPreset(updatedRecord) ?: builderState.preset
                    preset = saved
                    displayName = updatedRecord.name
                    builderState.markSaved(saved)
                    renderTick++
                }.onFailure { err ->
                    ok = false
                    onBanner(err.message ?: "Failed to save widget", AetherBannerTone.ERROR)
                }
            }
        }

        if (ok && hadStyleChanges) {
            repository.saveStyleOverride(bundle.id, draftOverride)
        }

        if (ok) {
            preBakePreset = null
            preBakeOverride = null
        }

        if (ok && showBanner) {
            val msg = when {
                hadPresetChanges && pinnedCount > 0 -> "Saved widget & updated pinned"
                hadPresetChanges -> "Widget saved"
                pinnedCount > 0 -> "Saved & updated pinned widgets"
                else -> "Style saved"
            }
            onBanner(msg, AetherBannerTone.SUCCESS)
        }
        ok
    }

    val saveCurrentStyle: (Boolean) -> Unit = { showBanner ->
        scope.launch {
            saveAllPending(showBanner)
        }
    }

    val runAutoMatch: () -> Unit = {
        haptics.confirm()
        val hasBorderEnabled = (draftOverride.borderWidthDp ?: 0f) > 0.05f ||
            !draftOverride.borderColorHex.isNullOrBlank()
        draftOverride = draftOverride.copy(
            surfaceTintHex = wallpaperPalette.surfaceTints.firstOrNull()?.hex ?: draftOverride.surfaceTintHex,
            accentHex = wallpaperPalette.accents.firstOrNull()?.hex ?: draftOverride.accentHex,
            textColorHex = wallpaperPalette.textColors.firstOrNull()?.hex ?: draftOverride.textColorHex,
            borderColorHex = if (hasBorderEnabled) {
                wallpaperPalette.borderColors.firstOrNull()?.hex ?: draftOverride.borderColorHex
            } else {
                draftOverride.borderColorHex
            }
        )
        val bannerText = when (wallpaperPalette.tone) {
            WallpaperPaletteTone.MONOCHROME -> "Matched monochrome palette"
            WallpaperPaletteTone.NEUTRAL_ACCENT -> "Matched neutral palette with accent"
            WallpaperPaletteTone.COLORFUL -> "Matched palette to active wallpaper"
        }
        onBanner(bannerText, AetherBannerTone.SUCCESS)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (useLiveSystemWallpaper) Color.Transparent else AetherColors.Canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // Hide the stage under the JSON editor so it cannot show through a transparent overlay
                .graphicsLayer { alpha = if (showJsonEditor) 0f else 1f }
        ) {
            StudioStageSection(
                studioMode = studioMode,
                activeTab = activeTab,
                displayName = displayName,
                hasUnsavedChanges = hasUnsavedChanges,
                wallpaperBitmap = wallpaperBitmap,
                activeWallpaperColorMatrix = activeWallpaperColorMatrix,
                useLiveSystemWallpaper = useLiveSystemWallpaper,
                previewBitmap = previewBitmap,
                buildPreviewBitmap = buildPreviewBitmap,
                slotAspect = slotAspect,
                buildAspect = buildAspect,
                draftOverride = draftOverride,
                builderState = builderState,
                bundleId = bundle.id,
                selectedPinSlot = selectedPinSlot,
                onUpdateDraftOffset = { nextX, nextY ->
                    draftOverride = draftOverride.copy(offsetX = nextX, offsetY = nextY)
                },
                onClose = requestClose,
                onSave = {
                    haptics.confirm()
                    saveCurrentStyle(true)
                },
                onOpenOverflow = { showOverflowSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            // BOTTOM HALF: DRAGGABLE CONTEXTUAL INSPECTOR + FLOATING 5-TOOL DOCK (BUILD) OR QUICK STYLE CARD
            val density = LocalDensity.current
            val isImeVisible = WindowInsets.ime.getBottom(density) > 0
            val animatedInspectorHeight by animateDpAsState(
                targetValue = if (isImeVisible) 188.dp else inspectorDetent.heightDp,
                animationSpec = AetherMotion.standardSpring(),
                label = "inspectorDetentHeight"
            )
            val wallpaperSwatchHexes = remember(wallpaperPalette) {
                (wallpaperPalette.accents + wallpaperPalette.surfaceTints + wallpaperPalette.textColors)
                    .mapNotNull { it.hex }
                    .distinct()
                    .take(8)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(AetherColors.SurfaceElevated)
                    .border(
                        width = 0.5.dp,
                        color = AetherColors.Hairline,
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (studioMode == StudioMode.BUILD && !isImeVisible) {
                    // Draggable handle pill to cycle PEEK / HALF / EXPANDED
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                var accum = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { accum = 0f },
                                    onDragEnd = {
                                        if (accum < -36f) {
                                            inspectorDetent = when (inspectorDetent) {
                                                InspectorDetent.PEEK -> InspectorDetent.HALF
                                                InspectorDetent.HALF -> InspectorDetent.EXPANDED
                                                InspectorDetent.EXPANDED -> InspectorDetent.EXPANDED
                                            }
                                            haptics.tick()
                                        } else if (accum > 36f) {
                                            inspectorDetent = when (inspectorDetent) {
                                                InspectorDetent.EXPANDED -> InspectorDetent.HALF
                                                InspectorDetent.HALF -> InspectorDetent.PEEK
                                                InspectorDetent.PEEK -> InspectorDetent.PEEK
                                            }
                                            haptics.tick()
                                        }
                                    },
                                    onVerticalDrag = { _, dragAmount -> accum += dragAmount }
                                )
                            }
                            .tactileClick(pressedScale = 0.98f) {
                                inspectorDetent = when (inspectorDetent) {
                                    InspectorDetent.PEEK -> InspectorDetent.HALF
                                    InspectorDetent.HALF -> InspectorDetent.EXPANDED
                                    InspectorDetent.EXPANDED -> InspectorDetent.PEEK
                                }
                                haptics.tick()
                            }
                            .padding(vertical = 2.dp),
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
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioSegmentedBar(
                        tabs = StudioMode.entries,
                        selected = studioMode,
                        labelOf = { it.label },
                        onSelect = { next -> studioMode = next },
                        compact = studioMode == StudioMode.BUILD,
                        modifier = Modifier.weight(1f)
                    )
                    if (studioMode == StudioMode.BUILD) {
                        BuilderMiniToolbar(
                            canUndo = builderState.canUndo,
                            canRedo = builderState.canRedo,
                            snapEnabled = builderState.snapEnabled,
                            showTouchZones = builderState.showTouchZones,
                            onUndo = {
                                haptics.tick()
                                builderState.undo()
                                if (preBakePreset != null && preBakeOverride != null && builderState.preset == preBakePreset) {
                                    draftOverride = preBakeOverride!!
                                    preBakePreset = null
                                    preBakeOverride = null
                                    onBanner("Restored Quick Style override", AetherBannerTone.INFO)
                                }
                            },
                            onRedo = {
                                haptics.tick()
                                builderState.redo()
                            },
                            onToggleSnap = {
                                val next = !builderState.snapEnabled
                                haptics.toggle(next)
                                builderState.snapEnabled = next
                            },
                            onToggleZones = {
                                val next = !builderState.showTouchZones
                                haptics.toggle(next)
                                builderState.showTouchZones = next
                            },
                            onOpenJson = {
                                haptics.tick()
                                openJsonEditor()
                            }
                        )
                    }
                }

                if (studioMode == StudioMode.BUILD) {
                    if (inspectorDetent != InspectorDetent.PEEK) {
                        if (draftOverride.hasAnyVisualOverride()) {
                            QuickStyleActiveStrip(
                                isPreviewing = previewQuickStyleInBuild,
                                canBake = draftOverride.hasBakeableVisualOverride(),
                                onTogglePreview = {
                                    val next = !previewQuickStyleInBuild
                                    haptics.toggle(next)
                                    previewQuickStyleInBuild = next
                                },
                                onBake = {
                                    haptics.confirm()
                                    val snapshotPreset = builderState.preset
                                    val snapshotOverride = draftOverride
                                    scope.launch {
                                        val bakeResult = withContext(Dispatchers.IO) {
                                            QuickStyleBaker.bake(
                                                preset = snapshotPreset,
                                                styleOverride = snapshotOverride,
                                                bundleDir = File(bundle.bundleDirPath)
                                            )
                                        }
                                        preBakePreset = snapshotPreset
                                        preBakeOverride = snapshotOverride
                                        builderState.replacePresetUndoable(bakeResult.preset)
                                        draftOverride = bakeResult.remainingOverride
                                        previewQuickStyleInBuild = false
                                        renderTick++
                                        val keptNote = bakeResult.keptInQuickStyle
                                            .takeIf { it.isNotEmpty() }
                                            ?.joinToString("/")
                                        val msg = if (keptNote != null) {
                                            "Baked · $keptNote kept in Quick Style"
                                        } else {
                                            "Baked Quick Style to layers"
                                        }
                                        onBanner(msg, AetherBannerTone.SUCCESS)
                                    }
                                }
                            )
                        }
                        StudioSegmentedBar(
                            tabs = BuilderTab.entries,
                            selected = activeBuilderTab,
                            labelOf = { it.label },
                            onSelect = { activeBuilderTab = it },
                            compact = true
                        )
                    }

                    val controlsScrollState = remember(studioMode, activeTab, activeBuilderTab) { ScrollState(0) }
                    if (animatedInspectorHeight > 1.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(animatedInspectorHeight)
                                .verticalScroll(controlsScrollState),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            when (activeBuilderTab) {
                                BuilderTab.LAYERS -> BuilderLayersTab(
                                    state = builderState,
                                    onBanner = onBanner
                                )
                                BuilderTab.EDIT -> BuilderEditTab(
                                    state = builderState,
                                    isParentScrolling = controlsScrollState.isScrollInProgress,
                                    wallpaperColors = wallpaperSwatchHexes,
                                    onPickImage = {
                                        imagePickTarget = ImagePickTarget.SELECTED_IMAGE_LAYER
                                        imageAssetPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onPickShapeImage = {
                                        imagePickTarget = ImagePickTarget.SELECTED_SHAPE_FILL
                                        imageAssetPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onPickFont = {
                                        if (filePickerBackend != null) {
                                            activeFontPickTarget = FontPickTarget.SELECTED_TEXT_LAYER
                                        } else {
                                            builderFontPicker.launch(arrayOf("*/*"))
                                        }
                                    },
                                    weatherCity = weatherCity,
                                    calendarGranted = calendarGranted,
                                    onSetWeatherCity = { city ->
                                        scope.launch {
                                            val res = WeatherStateStore.setCityAndRefresh(context, city)
                                            res.onSuccess { snap ->
                                                weatherCity = snap.city
                                                renderTick++
                                                onBanner("Weather updated · ${snap.city}", AetherBannerTone.SUCCESS)
                                            }.onFailure { err ->
                                                onBanner(err.message ?: "City not found", AetherBannerTone.ERROR)
                                            }
                                        }
                                    },
                                    onRefreshWeather = {
                                        scope.launch {
                                            val res = WeatherStateStore.refreshIfStale(context, force = true)
                                            res.onSuccess { snap ->
                                                weatherCity = snap.city
                                                renderTick++
                                                onBanner("Weather refreshed", AetherBannerTone.SUCCESS)
                                            }.onFailure { err ->
                                                onBanner(err.message ?: "Weather refresh failed", AetherBannerTone.ERROR)
                                            }
                                        }
                                    },
                                    onRequestCalendarPermission = {
                                        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                    },
                                    hasQuickStyleOverride = !draftOverride.isDefault(),
                                    onClearQuickStyle = {
                                        haptics.confirm()
                                        draftOverride = WidgetStyleOverride()
                                        scope.launch {
                                            repository.resetStyleOverride(bundle.id)
                                            onBanner("Quick Style overrides cleared", AetherBannerTone.INFO)
                                        }
                                    },
                                    onBanner = onBanner
                                )
                                BuilderTab.POSITION -> BuilderPositionTab(
                                    state = builderState,
                                    isParentScrolling = controlsScrollState.isScrollInProgress
                                )
                                BuilderTab.TOUCH -> BuilderTouchTab(state = builderState)
                            }
                        }
                    }

                    if (!isImeVisible) {
                        IllustratorFloatingToolDock(
                            activeTool = activeTool,
                            onSelectTool = { tool ->
                                activeTool = tool
                                when (tool) {
                                    IllustratorTool.SELECT -> {
                                        inspectorDetent = if (inspectorDetent == InspectorDetent.PEEK) InspectorDetent.HALF else InspectorDetent.PEEK
                                    }
                                    IllustratorTool.SHAPE -> showShapePicker = true
                                    IllustratorTool.TEXT -> {
                                        builderState.addLayer(BuilderLayerKind.TEXT)
                                        activeBuilderTab = BuilderTab.EDIT
                                        inspectorDetent = InspectorDetent.HALF
                                        activeTool = IllustratorTool.SELECT
                                    }
                                    IllustratorTool.SVG -> showSvgPicker = true
                                    IllustratorTool.IMAGE -> {
                                        imagePickTarget = ImagePickTarget.NEW_IMAGE_LAYER
                                        imageAssetPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        activeTool = IllustratorTool.SELECT
                                    }
                                }
                            }
                        )
                    }
                } else {
                    StudioSegmentedBar(
                        tabs = StudioTab.entries,
                        selected = activeTab,
                        labelOf = { it.label },
                        onSelect = { activeTab = it }
                    )
                    val controlsScrollState = remember(studioMode, activeTab, activeBuilderTab) { ScrollState(0) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isImeVisible) 188.dp else 268.dp)
                            .verticalScroll(controlsScrollState),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickStyleControlsContent(
                            activeTab = activeTab,
                            preset = activeQuickPreset,
                            draftOverride = draftOverride,
                            selectedPinSlot = selectedPinSlot,
                            pinnedCount = pinnedCount,
                            slotAspect = slotAspect,
                            wallpaperPalette = wallpaperPalette,
                            isParentScrolling = controlsScrollState.isScrollInProgress,
                            onDraftChange = { draftOverride = it },
                            onSelectPinSlot = { selectedPinSlot = it },
                            onAutoMatch = runAutoMatch,
                            onPickFont = {
                                if (filePickerBackend != null) {
                                    activeFontPickTarget = FontPickTarget.GLOBAL_OVERRIDE
                                } else {
                                    fontPicker.launch(arrayOf("*/*"))
                                }
                            },
                            onOpenAppPicker = { showAppPickerSheet = true },
                            onBanner = onBanner
                        )
                    }
                }

                if (studioMode != StudioMode.BUILD && !isImeVisible) {
                    val isUpdateMode = hasUnsavedChanges && (pinnedCount > 0 || builderState.isDirty)
                    IosPillButton(
                        label = when {
                            isUpdateMode && builderState.isDirty && pinnedCount > 0 -> "Save & Update Pinned"
                            isUpdateMode && builderState.isDirty -> "Save Widget"
                            isUpdateMode -> "Save & Update Pinned"
                            else -> "Pin to Home Screen · ${selectedPinSlot.label}"
                        },
                        containerColor = AetherColors.Accent,
                        contentColor = AetherColors.OnAccent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        onClick = {
                            haptics.confirm()
                            if (isUpdateMode) {
                                saveCurrentStyle(true)
                            } else {
                                scope.launch {
                                    if (hasUnsavedChanges) {
                                        val savedOk = saveAllPending(false)
                                        if (!savedOk) return@launch
                                    }
                                    when (val res = repository.requestPinToHomeScreen(bundle, selectedPinSlot)) {
                                        is PinWidgetResult.Requested -> {
                                            onBanner("Pinning '$displayName' (${res.slot.label})…", AetherBannerTone.INFO)
                                        }
                                        is PinWidgetResult.Unsupported -> {
                                            onBanner(res.reason, AetherBannerTone.ERROR)
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }

        StudioOverflowMenuSheet(
            visible = showOverflowSheet,
            displayName = displayName,
            bundle = bundle,
            repository = repository,
            draftOverride = draftOverride,
            savedOverride = savedOverride,
            hasUnsavedChanges = hasUnsavedChanges,
            onDismiss = { showOverflowSheet = false },
            onApplyPastedStyle = { merged -> draftOverride = merged },
            onRequestResetStyle = { showResetStyleConfirm = true },
            onOpenJsonEditor = { openJsonEditor() },
            onOpenRename = { showRenameSheet = true },
            onSaveAllPending = { saveAllPending(false) },
            onRefresh = {
                renderTick++
                scope.launch { repository.refreshAllWidgets() }
            },
            onRequestDelete = { showDeleteWidgetConfirm = true },
            onBanner = onBanner
        )

        StudioAppPickerSheet(
            visible = showAppPickerSheet,
            selectedPackage = if (draftOverride.tapOverride == WidgetTapOverride.CUSTOM_APP) {
                draftOverride.customTapPackage
            } else {
                null
            },
            onSelectApp = { pkg, appLabel ->
                showAppPickerSheet = false
                draftOverride = draftOverride.copy(
                    tapOverride = WidgetTapOverride.CUSTOM_APP,
                    customTapPackage = pkg,
                    customTapLabel = appLabel
                )
                onBanner("Tap action set to $appLabel", AetherBannerTone.SUCCESS)
            },
            onDismiss = { showAppPickerSheet = false }
        )

        ShapeQuickPickerSheet(
            visible = showShapePicker,
            onPickShape = { shapeKind ->
                builderState.addShapeLayer(shapeKind)
                activeBuilderTab = BuilderTab.EDIT
                inspectorDetent = InspectorDetent.HALF
                activeTool = IllustratorTool.SELECT
            },
            onPickBlock = { block ->
                builderState.addPresetBlock(block)
                activeBuilderTab = BuilderTab.EDIT
                inspectorDetent = InspectorDetent.HALF
                activeTool = IllustratorTool.SELECT
            },
            onDismiss = {
                showShapePicker = false
                activeTool = IllustratorTool.SELECT
            }
        )

        SvgStudioPickerSheet(
            visible = showSvgPicker,
            onAddSvg = { pathData, vw, vh ->
                builderState.addPathLayer(pathData, vw, vh)
                activeBuilderTab = BuilderTab.EDIT
                inspectorDetent = InspectorDetent.HALF
                activeTool = IllustratorTool.SELECT
            },
            onDismiss = {
                showSvgPicker = false
                activeTool = IllustratorTool.SELECT
            }
        )

        StudioRenameSheet(
            visible = showRenameSheet,
            initialName = displayName,
            bundleId = bundle.id,
            repository = repository,
            onDismiss = { showRenameSheet = false },
            onRenamed = { updatedName ->
                displayName = updatedName
                onBanner("Renamed to '$updatedName'", AetherBannerTone.SUCCESS)
            },
            onBanner = onBanner
        )

        androidx.compose.animation.AnimatedVisibility(
            visible = showJsonEditor,
            enter = fadeIn(AetherMotion.standardSpring()),
            exit = fadeOut(AetherMotion.standardSpring())
        ) {
            WidgetJsonEditorOverlay(
                bundle = bundle,
                repository = repository,
                wallpaperBitmap = wallpaperBitmap,
                useLiveSystemWallpaper = useLiveSystemWallpaper,
                styleOverride = draftOverride,
                toggleStates = config.toggleStates,
                slotAspect = slotAspect,
                jsonDraft = jsonDraft,
                jsonBaseline = jsonBaseline,
                onJsonDraftChange = { jsonDraft = it },
                onClose = { requestCloseJson() },
                onSaved = { updatedRecord, skippedCount ->
                    val loaded = repository.loadPreset(updatedRecord)
                    preset = loaded
                    if (loaded != null) {
                        builderState.syncFromExternal(loaded, resetDirty = true)
                    }
                    displayName = updatedRecord.name
                    renderTick++
                    showJsonEditor = false
                    val msg = if (skippedCount > 0) {
                        "JSON saved · $skippedCount invalid layer skipped"
                    } else {
                        "Preset JSON saved & applied"
                    }
                    onBanner(msg, AetherBannerTone.SUCCESS)
                },
                onBanner = onBanner
            )
        }

        DiscardChangesSheet(
            visible = showDiscardStudio,
            onKeepEditing = { showDiscardStudio = false },
            onDiscard = {
                showDiscardStudio = false
                onClose()
            }
        )
        DiscardChangesSheet(
            visible = showDiscardJson,
            onKeepEditing = { showDiscardJson = false },
            onDiscard = {
                showDiscardJson = false
                showJsonEditor = false
            }
        )
        ConfirmDestructiveSheet(
            visible = showResetStyleConfirm,
            title = "Reset style?",
            message = "Restores all surface, border, typography, and layout overrides to preset defaults.",
            confirmLabel = "Reset Style",
            onCancel = { showResetStyleConfirm = false },
            onConfirm = {
                showResetStyleConfirm = false
                draftOverride = WidgetStyleOverride()
                scope.launch {
                    repository.resetStyleOverride(bundle.id)
                    onBanner("Style reset to preset default", AetherBannerTone.INFO)
                }
            }
        )
        ConfirmDestructiveSheet(
            visible = showDeleteWidgetConfirm,
            title = "Delete widget?",
            message = "'$displayName' will be permanently removed from Aether.",
            confirmLabel = "Delete Widget",
            onCancel = { showDeleteWidgetConfirm = false },
            onConfirm = {
                showDeleteWidgetConfirm = false
                scope.launch {
                    repository.deleteBundle(bundle.id)
                    onClose()
                }
            }
        )

        AetherFilePickerSheet(
            visible = activeFontPickTarget != null,
            title = "Import Font",
            allowedExtensions = setOf("ttf", "otf"),
            backend = filePickerBackend,
            onFileSelected = { uri ->
                when (activeFontPickTarget) {
                    FontPickTarget.SELECTED_TEXT_LAYER -> applyBuilderFontUri(uri)
                    FontPickTarget.GLOBAL_OVERRIDE -> applyGlobalFontUri(uri)
                    null -> Unit
                }
            },
            onOpenSystemPicker = {
                when (activeFontPickTarget) {
                    FontPickTarget.SELECTED_TEXT_LAYER -> builderFontPicker.launch(arrayOf("*/*"))
                    FontPickTarget.GLOBAL_OVERRIDE -> fontPicker.launch(arrayOf("*/*"))
                    null -> Unit
                }
            },
            onError = { msg -> onBanner(msg, AetherBannerTone.ERROR) },
            onDismiss = { activeFontPickTarget = null }
        )
    }
}

@Composable
private fun StudioStageSection(
    studioMode: StudioMode,
    activeTab: StudioTab,
    displayName: String,
    hasUnsavedChanges: Boolean,
    wallpaperBitmap: Bitmap?,
    activeWallpaperColorMatrix: FloatArray?,
    useLiveSystemWallpaper: Boolean,
    previewBitmap: Bitmap?,
    buildPreviewBitmap: Bitmap?,
    slotAspect: Float,
    buildAspect: Float,
    draftOverride: WidgetStyleOverride,
    builderState: WidgetBuilderState,
    bundleId: String,
    selectedPinSlot: WidgetSlot,
    onUpdateDraftOffset: (Float, Float) -> Unit,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onOpenOverflow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()
    val latestDraft by rememberUpdatedState(draftOverride)
    var isDraggingStage by remember { mutableStateOf(false) }
    var dragDeltaX by remember { mutableFloatStateOf(0f) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }
    var stageBoxSize by remember { mutableStateOf(IntSize.Zero) }

    Box(modifier = modifier) {
        StageBackdropCanvas(
            wallpaperBitmap = wallpaperBitmap,
            wallpaperColorMatrix = activeWallpaperColorMatrix,
            useLiveSystemWallpaper = useLiveSystemWallpaper,
            modifier = Modifier.fillMaxSize()
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 56.dp, bottom = 20.dp, start = 20.dp, end = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            if (studioMode == StudioMode.BUILD) {
                val availW = maxWidth.value.coerceAtLeast(1f)
                val availH = maxHeight.value.coerceAtLeast(1f)
                val fitW = if (availW / availH > buildAspect) {
                    (availH * buildAspect).dp
                } else {
                    availW.dp
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                if (zoom != 1f || builderState.canvasZoom > 1.02f) {
                                    val nextZoom = (builderState.canvasZoom * zoom).coerceIn(0.5f, 4.0f)
                                    builderState.canvasZoom = nextZoom
                                    if (nextZoom <= 1.01f && zoom < 1f) {
                                        builderState.canvasPanX = 0f
                                        builderState.canvasPanY = 0f
                                    } else {
                                        builderState.canvasPanX = (builderState.canvasPanX + pan.x).coerceIn(-600f, 600f)
                                        builderState.canvasPanY = (builderState.canvasPanY + pan.y).coerceIn(-600f, 600f)
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(fitW)
                            .aspectRatio(buildAspect)
                            .graphicsLayer {
                                scaleX = builderState.canvasZoom
                                scaleY = builderState.canvasZoom
                                translationX = builderState.canvasPanX
                                translationY = builderState.canvasPanY
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = buildPreviewBitmap
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = displayName,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        BuilderCanvasOverlay(
                            state = builderState,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Floating Zoom Reset & Grid pills at bottom-end of canvas
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val zoomPct = (builderState.canvasZoom * 100f).roundToInt()
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceElevated.copy(alpha = 0.88f))
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .tactileClick(pressedScale = 0.92f) {
                                    haptics.tick()
                                    builderState.resetViewport()
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            BasicText(
                                text = "$zoomPct%",
                                style = AetherTypography.Mono.copy(
                                    color = if (zoomPct == 100) AetherColors.LabelSecondary else AetherColors.Accent,
                                    fontSize = 11.sp
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (builderState.showGrid) AetherColors.Accent
                                    else AetherColors.SurfaceElevated.copy(alpha = 0.88f)
                                )
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .tactileClick(pressedScale = 0.92f) {
                                    val next = !builderState.showGrid
                                    haptics.toggle(next)
                                    builderState.showGrid = next
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            AetherIcon(
                                imageVector = Icons.Rounded.Grid4x4,
                                tint = if (builderState.showGrid) AetherColors.OnAccent else AetherColors.LabelSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(slotAspect)
                        .onSizeChanged { stageBoxSize = it }
                        .pointerInput(bundleId, selectedPinSlot) {
                            detectDragGestures(
                                onDragStart = {
                                    isDraggingStage = true
                                    dragDeltaX = 0f
                                    dragDeltaY = 0f
                                },
                                onDragEnd = {
                                    val w = stageBoxSize.width.toFloat().coerceAtLeast(1f)
                                    val h = stageBoxSize.height.toFloat().coerceAtLeast(1f)
                                    val cur = latestDraft
                                    val rawX = (cur.offsetX + dragDeltaX / w).coerceIn(-0.35f, 0.35f)
                                    val rawY = (cur.offsetY + dragDeltaY / h).coerceIn(-0.35f, 0.35f)
                                    val snappedX = if (abs(rawX) < 0.018f) 0f else rawX
                                    val snappedY = if (abs(rawY) < 0.018f) 0f else rawY
                                    dragDeltaX = 0f
                                    dragDeltaY = 0f
                                    isDraggingStage = false
                                    onUpdateDraftOffset(snappedX, snappedY)
                                },
                                onDragCancel = {
                                    dragDeltaX = 0f
                                    dragDeltaY = 0f
                                    isDraggingStage = false
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                val w = stageBoxSize.width.toFloat().coerceAtLeast(1f)
                                val h = stageBoxSize.height.toFloat().coerceAtLeast(1f)
                                val cur = latestDraft
                                val minDx = (-0.35f - cur.offsetX) * w
                                val maxDx = (0.35f - cur.offsetX) * w
                                val minDy = (-0.35f - cur.offsetY) * h
                                val maxDy = (0.35f - cur.offsetY) * h
                                val prevX = cur.offsetX + dragDeltaX / w
                                val prevY = cur.offsetY + dragDeltaY / h
                                var nextDx = (dragDeltaX + dragAmount.x).coerceIn(minDx, maxDx)
                                var nextDy = (dragDeltaY + dragAmount.y).coerceIn(minDy, maxDy)
                                val candX = cur.offsetX + nextDx / w
                                val candY = cur.offsetY + nextDy / h
                                if (abs(candX) < 0.018f) {
                                    nextDx = -cur.offsetX * w
                                    if (abs(prevX) >= 0.018f) haptics.tick()
                                }
                                if (abs(candY) < 0.018f) {
                                    nextDy = -cur.offsetY * h
                                    if (abs(prevY) >= 0.018f) haptics.tick()
                                }
                                dragDeltaX = nextDx
                                dragDeltaY = nextDy
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = dragDeltaX
                                    translationY = dragDeltaY
                                }
                        )
                    }

                    if (isDraggingStage || activeTab == StudioTab.LAYOUT) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRoundRect(
                                color = if (isDraggingStage) Color(0x75FFFFFF) else Color(0x36FFFFFF),
                                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                                style = Stroke(
                                    width = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                )
                            )
                            if (isDraggingStage) {
                                val cx = size.width * 0.5f
                                val cy = size.height * 0.5f
                                if (abs(draftOverride.offsetX) < 0.005f) {
                                    drawLine(
                                        color = AetherColors.Accent.copy(alpha = 0.78f),
                                        start = Offset(cx, 0f),
                                        end = Offset(cx, size.height),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                                if (abs(draftOverride.offsetY) < 0.005f) {
                                    drawLine(
                                        color = AetherColors.Accent.copy(alpha = 0.78f),
                                        start = Offset(0f, cy),
                                        end = Offset(size.width, cy),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Top Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StudioCircleButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                onClick = onClose
            )

            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 10.dp)
                    .clip(CircleShape)
                    .background(Color(0x88141416))
                    .border(0.5.dp, Color(0x28FFFFFF), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                BasicText(
                    text = displayName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.Caption.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(
                    visible = hasUnsavedChanges,
                    enter = fadeIn(AetherMotion.standardSpring()),
                    exit = fadeOut(AetherMotion.standardSpring())
                ) {
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(AetherColors.Accent)
                            .tactileClick(onClick = onSave)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = "Save",
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.OnAccent,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                StudioCircleButton(
                    icon = Icons.Rounded.MoreHoriz,
                    onClick = onOpenOverflow
                )
            }
        }
    }
}

@Composable
private fun QuickStyleControlsContent(
    activeTab: StudioTab,
    preset: WidgetPreset?,
    draftOverride: WidgetStyleOverride,
    selectedPinSlot: WidgetSlot,
    pinnedCount: Int,
    slotAspect: Float,
    wallpaperPalette: WallpaperColorPalette,
    isParentScrolling: Boolean,
    onDraftChange: (WidgetStyleOverride) -> Unit,
    onSelectPinSlot: (WidgetSlot) -> Unit,
    onAutoMatch: () -> Unit,
    onPickFont: () -> Unit,
    onOpenAppPicker: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    var showAccentHexInput by remember { mutableStateOf(false) }
    var accentHexText by remember { mutableStateOf(draftOverride.accentHex ?: "#FF6A2B") }

    var showSurfaceHexInput by remember { mutableStateOf(false) }
    var surfaceHexText by remember { mutableStateOf(draftOverride.surfaceTintHex ?: "#161B22") }

    var showTextHexInput by remember { mutableStateOf(false) }
    var textHexText by remember { mutableStateOf(draftOverride.textColorHex ?: "#E1E0DC") }

    var showBorderHexInput by remember { mutableStateOf(false) }
    var borderHexText by remember { mutableStateOf(draftOverride.borderColorHex ?: "#E1E0DC") }

    LaunchedEffect(draftOverride.accentHex) {
        draftOverride.accentHex?.let { accentHexText = it }
    }
    LaunchedEffect(draftOverride.surfaceTintHex) {
        draftOverride.surfaceTintHex?.let { surfaceHexText = it }
    }
    LaunchedEffect(draftOverride.textColorHex) {
        draftOverride.textColorHex?.let { textHexText = it }
    }
    LaunchedEffect(draftOverride.borderColorHex) {
        draftOverride.borderColorHex?.let { borderHexText = it }
    }

    when (activeTab) {
        StudioTab.STYLE -> {
            if (!wallpaperPalette.isEmpty) {
                WallpaperAutoMatchCard(
                    palette = wallpaperPalette,
                    onAutoMatch = onAutoMatch
                )
            }

            StudioSliderRow(
                label = "Background Opacity",
                valueLabel = "${(draftOverride.backgroundOpacity * 100f).roundToInt()}%",
                value = draftOverride.backgroundOpacity,
                valueRange = 0f..1f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    onDraftChange(draftOverride.copy(backgroundOpacity = next))
                }
            )

            StudioLabeledSection(label = "Surface") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WidgetSurfacePreset.entries.forEach { presetOption ->
                        StudioChip(
                            label = presetOption.label,
                            selected = draftOverride.surfacePreset == presetOption,
                            onClick = {
                                onDraftChange(draftOverride.copy(surfacePreset = presetOption))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            StudioColorRowSection(
                label = "Surface Tint",
                swatches = CURATED_SURFACE_TINTS,
                wallpaperSwatches = wallpaperPalette.surfaceTints,
                selectedHex = draftOverride.surfaceTintHex,
                showHexInput = showSurfaceHexInput,
                hexDraft = surfaceHexText,
                onSelectHex = { hex ->
                    showSurfaceHexInput = false
                    onDraftChange(draftOverride.copy(surfaceTintHex = hex))
                    if (hex != null) surfaceHexText = hex
                },
                onToggleHexInput = {
                    surfaceHexText = draftOverride.surfaceTintHex ?: "#161B22"
                    showSurfaceHexInput = !showSurfaceHexInput
                },
                onHexDraftChange = { surfaceHexText = it },
                onApplyHex = { normalized ->
                    if (normalized != null) {
                        surfaceHexText = normalized
                        onDraftChange(draftOverride.copy(surfaceTintHex = normalized))
                        showSurfaceHexInput = false
                    } else {
                        onBanner("Enter valid hex like #161B22", AetherBannerTone.ERROR)
                    }
                }
            )

            StudioColorRowSection(
                label = "Accent",
                swatches = CURATED_ACCENTS,
                wallpaperSwatches = wallpaperPalette.accents,
                selectedHex = draftOverride.accentHex,
                showHexInput = showAccentHexInput,
                hexDraft = accentHexText,
                onSelectHex = { hex ->
                    showAccentHexInput = false
                    onDraftChange(draftOverride.copy(accentHex = hex))
                    if (hex != null) accentHexText = hex
                },
                onToggleHexInput = {
                    accentHexText = draftOverride.accentHex ?: "#FF6A2B"
                    showAccentHexInput = !showAccentHexInput
                },
                onHexDraftChange = { accentHexText = it },
                onApplyHex = { normalized ->
                    if (normalized != null) {
                        accentHexText = normalized
                        onDraftChange(draftOverride.copy(accentHex = normalized))
                        showAccentHexInput = false
                    } else {
                        onBanner("Enter valid hex like #FF6A2B", AetherBannerTone.ERROR)
                    }
                }
            )

            val baseRadius = (preset?.canvas?.cornerRadius ?: 24f).coerceIn(0f, 48f)
            val radiusValue = (draftOverride.cornerRadius ?: baseRadius).coerceIn(0f, 48f)
            StudioSliderRow(
                label = "Corner Radius",
                valueLabel = if (draftOverride.cornerRadius == null) "Default" else "${radiusValue.roundToInt()}dp",
                value = radiusValue,
                valueRange = 0f..48f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    onDraftChange(draftOverride.copy(cornerRadius = next.roundToInt().toFloat()))
                }
            )

            val borderW = (draftOverride.borderWidthDp ?: 1.2f).coerceIn(0f, 3f)
            val borderWLabel = when {
                draftOverride.borderWidthDp == null -> "Preset"
                borderW <= 0.05f -> "Off"
                else -> String.format(Locale.US, "%.1fdp", borderW)
            }
            StudioSliderRow(
                label = "Card Border",
                valueLabel = borderWLabel,
                value = borderW,
                valueRange = 0f..3f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val snapped = (next * 10f).roundToInt() / 10f
                    onDraftChange(
                        draftOverride.copy(
                            borderWidthDp = if (snapped <= 0.05f) 0f else snapped
                        )
                    )
                }
            )

            if (draftOverride.borderWidthDp == null || borderW > 0.05f) {
                StudioColorRowSection(
                    label = "Border Color",
                    swatches = CURATED_BORDER_COLORS,
                    wallpaperSwatches = wallpaperPalette.borderColors,
                    selectedHex = draftOverride.borderColorHex,
                    showHexInput = showBorderHexInput,
                    hexDraft = borderHexText,
                    onSelectHex = { hex ->
                        showBorderHexInput = false
                        onDraftChange(
                            draftOverride.copy(
                                borderColorHex = hex,
                                borderOpacity = if (hex != null && !draftOverride.hasCustomBorder()) 0.36f else draftOverride.borderOpacity
                            )
                        )
                        if (hex != null) borderHexText = hex
                    },
                    onToggleHexInput = {
                        borderHexText = draftOverride.borderColorHex ?: "#E1E0DC"
                        showBorderHexInput = !showBorderHexInput
                    },
                    onHexDraftChange = { borderHexText = it },
                    onApplyHex = { normalized ->
                        if (normalized != null) {
                            borderHexText = normalized
                            onDraftChange(
                                draftOverride.copy(
                                    borderColorHex = normalized,
                                    borderOpacity = if (!draftOverride.hasCustomBorder()) 0.36f else draftOverride.borderOpacity
                                )
                            )
                            showBorderHexInput = false
                        } else {
                            onBanner("Enter valid hex like #E1E0DC", AetherBannerTone.ERROR)
                        }
                    }
                )

                StudioSliderRow(
                    label = "Border Opacity",
                    valueLabel = "${(draftOverride.borderOpacity * 100f).roundToInt()}%",
                    value = draftOverride.borderOpacity,
                    valueRange = 0.05f..1f,
                    isParentScrolling = isParentScrolling,
                    onValueChange = { next ->
                        onDraftChange(draftOverride.copy(borderOpacity = next))
                    }
                )
            }
        }

        StudioTab.TYPE -> {
            StudioLabeledSection(
                label = "Font",
                trailing = if (draftOverride.fontPreset == WidgetFontPreset.CUSTOM) {
                    draftOverride.customFontName ?: "Custom"
                } else {
                    draftOverride.fontPreset.label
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
                    ).forEach { fontOption ->
                        StudioChip(
                            label = fontOption.label,
                            selected = draftOverride.fontPreset == fontOption,
                            onClick = {
                                onDraftChange(draftOverride.copy(fontPreset = fontOption))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!draftOverride.customFontPath.isNullOrBlank()) {
                        StudioChip(
                            label = draftOverride.customFontName ?: "Custom Font",
                            selected = draftOverride.fontPreset == WidgetFontPreset.CUSTOM,
                            onClick = {
                                onDraftChange(draftOverride.copy(fontPreset = WidgetFontPreset.CUSTOM))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AetherColors.SurfaceElevated)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(10.dp))
                            .tactileClick(onClick = onPickFont)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.Add,
                            tint = AetherColors.Accent,
                            modifier = Modifier.size(15.dp)
                        )
                        BasicText(
                            text = "Import .ttf / .otf",
                            maxLines = 1,
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.Accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            StudioColorRowSection(
                label = "Text Color",
                swatches = CURATED_TEXT_COLORS,
                wallpaperSwatches = wallpaperPalette.textColors,
                selectedHex = draftOverride.textColorHex,
                showHexInput = showTextHexInput,
                hexDraft = textHexText,
                onSelectHex = { hex ->
                    showTextHexInput = false
                    onDraftChange(draftOverride.copy(textColorHex = hex))
                    if (hex != null) textHexText = hex
                },
                onToggleHexInput = {
                    textHexText = draftOverride.textColorHex ?: "#E1E0DC"
                    showTextHexInput = !showTextHexInput
                },
                onHexDraftChange = { textHexText = it },
                onApplyHex = { normalized ->
                    if (normalized != null) {
                        textHexText = normalized
                        onDraftChange(draftOverride.copy(textColorHex = normalized))
                        showTextHexInput = false
                    } else {
                        onBanner("Enter valid hex like #E1E0DC", AetherBannerTone.ERROR)
                    }
                }
            )

            StudioSliderRow(
                label = "Text Opacity",
                valueLabel = "${(draftOverride.textOpacity * 100f).roundToInt()}%",
                value = draftOverride.textOpacity,
                valueRange = 0.15f..1f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    onDraftChange(draftOverride.copy(textOpacity = next))
                }
            )

            StudioSliderRow(
                label = "Subtext Opacity",
                valueLabel = "${(draftOverride.secondaryTextDim * 100f).roundToInt()}%",
                value = draftOverride.secondaryTextDim,
                valueRange = 0.30f..1f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    onDraftChange(draftOverride.copy(secondaryTextDim = next))
                }
            )

            StudioLabeledSection(label = "Text Shadow") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WidgetTextShadowPreset.entries.forEach { shadowOpt ->
                        StudioChip(
                            label = shadowOpt.label,
                            selected = draftOverride.textShadowPreset == shadowOpt,
                            onClick = {
                                onDraftChange(draftOverride.copy(textShadowPreset = shadowOpt))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            val trackingVal = draftOverride.letterSpacingDelta.coerceIn(-0.15f, 0.15f)
            val trackingLabel = when {
                abs(trackingVal) < 0.005f -> "Preset"
                trackingVal > 0f -> String.format(Locale.US, "+%.2fem", trackingVal)
                else -> String.format(Locale.US, "%.2fem", trackingVal)
            }
            StudioSliderRow(
                label = "Letter Spacing",
                valueLabel = trackingLabel,
                value = trackingVal,
                valueRange = -0.15f..0.15f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val snapped = if (abs(next) < 0.008f) 0f else (next * 100f).roundToInt() / 100f
                    onDraftChange(draftOverride.copy(letterSpacingDelta = snapped))
                }
            )

            StudioLabeledSection(label = "Text Case") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WidgetTextCasePreset.entries.forEach { caseOpt ->
                        StudioChip(
                            label = caseOpt.label,
                            selected = draftOverride.textCasePreset == caseOpt,
                            onClick = {
                                onDraftChange(draftOverride.copy(textCasePreset = caseOpt))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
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
                            selected = draftOverride.use12HourClock == value,
                            onClick = {
                                onDraftChange(draftOverride.copy(use12HourClock = value))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        StudioTab.LAYOUT -> {
            StudioLabeledSection(
                label = "Pin Size",
                trailing = if (pinnedCount > 0) "$pinnedCount active" else null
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
                label = "Anchor Inside Pin",
                trailing = "Drag widget above to fine-tune"
            ) {
                val anchorRows = listOf(
                    listOf(WidgetAnchor.TOP_LEFT, WidgetAnchor.TOP_CENTER, WidgetAnchor.TOP_RIGHT),
                    listOf(WidgetAnchor.CENTER_LEFT, WidgetAnchor.CENTER, WidgetAnchor.CENTER_RIGHT),
                    listOf(WidgetAnchor.BOTTOM_LEFT, WidgetAnchor.BOTTOM_CENTER, WidgetAnchor.BOTTOM_RIGHT)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    anchorRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { anchor ->
                                StudioChip(
                                    label = anchor.shortLabel,
                                    selected = draftOverride.anchor == anchor,
                                    onClick = {
                                        onDraftChange(
                                            draftOverride.copy(
                                                anchor = anchor,
                                                offsetX = 0f,
                                                offsetY = 0f
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            StudioSliderRow(
                label = "Horizontal Nudge (X)",
                valueLabel = formatSignedPercent(draftOverride.offsetX),
                value = draftOverride.offsetX,
                valueRange = -0.35f..0.35f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val snapped = if (abs(next) < 0.015f) 0f else next
                    onDraftChange(draftOverride.copy(offsetX = snapped))
                }
            )

            StudioSliderRow(
                label = "Vertical Nudge (Y)",
                valueLabel = formatSignedPercent(draftOverride.offsetY),
                value = draftOverride.offsetY,
                valueRange = -0.35f..0.35f,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val snapped = if (abs(next) < 0.015f) 0f else next
                    onDraftChange(draftOverride.copy(offsetY = snapped))
                }
            )

            val isFreeformScale = preset?.let {
                WidgetCanvasRenderer.isFreeformScalable(it, draftOverride)
            } ?: false
            val maxScale = preset?.let {
                WidgetCanvasRenderer.maxScaleFor(it, draftOverride)
            } ?: WidgetCanvasRenderer.MAX_FRAMED_SCALE
            val clampedScale = draftOverride.contentScale
                .coerceIn(WidgetCanvasRenderer.MIN_SCALE, maxScale)

            StudioSliderRow(
                label = if (isFreeformScale) "Scale · Freeform" else "Scale / Inner Zoom",
                valueLabel = "${(clampedScale * 100f).roundToInt()}%",
                value = clampedScale,
                valueRange = WidgetCanvasRenderer.MIN_SCALE..maxScale,
                isParentScrolling = isParentScrolling,
                onValueChange = { next ->
                    val snapped = if (abs(next - 1f) < 0.025f) 1f else next
                    onDraftChange(draftOverride.copy(contentScale = snapped))
                }
            )

            val fitMaxTarget = preset?.let {
                WidgetCanvasRenderer.computeAutoFitMaxScale(it, slotAspect, draftOverride)
            } ?: maxScale
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StudioChip(
                    label = "75%",
                    selected = abs(clampedScale - 0.75f) < 0.02f,
                    onClick = { onDraftChange(draftOverride.copy(contentScale = 0.75f)) },
                    modifier = Modifier.weight(1f)
                )
                StudioChip(
                    label = "100%",
                    selected = abs(clampedScale - 1.0f) < 0.02f,
                    onClick = { onDraftChange(draftOverride.copy(contentScale = 1.0f)) },
                    modifier = Modifier.weight(1f)
                )
                StudioChip(
                    label = if (isFreeformScale) {
                        "Fit Max (${(fitMaxTarget * 100f).roundToInt()}%)"
                    } else {
                        "Max (${(maxScale * 100f).roundToInt()}%)"
                    },
                    selected = abs(clampedScale - fitMaxTarget) < 0.03f,
                    onClick = {
                        onDraftChange(draftOverride.copy(contentScale = fitMaxTarget))
                    },
                    modifier = Modifier.weight(1.4f)
                )
            }

            StudioLabeledSection(
                label = "On Tap Action",
                trailing = if (draftOverride.tapOverride == WidgetTapOverride.CUSTOM_APP) {
                    draftOverride.customTapLabel ?: draftOverride.customTapPackage
                } else {
                    null
                }
            ) {
                val tapRows = listOf(
                    listOf(WidgetTapOverride.PRESET, WidgetTapOverride.CLOCK, WidgetTapOverride.CALENDAR),
                    listOf(WidgetTapOverride.MUSIC, WidgetTapOverride.REFRESH, WidgetTapOverride.OPEN_AETHER)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tapRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { tapOption ->
                                StudioChip(
                                    label = tapOption.label,
                                    selected = draftOverride.tapOverride == tapOption,
                                    onClick = {
                                        onDraftChange(draftOverride.copy(tapOverride = tapOption))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    val isCustomApp = draftOverride.tapOverride == WidgetTapOverride.CUSTOM_APP
                    val customChipLabel = if (isCustomApp && !draftOverride.customTapLabel.isNullOrBlank()) {
                        "App · ${draftOverride.customTapLabel} (Change)"
                    } else {
                        "Choose Any Installed App…"
                    }
                    StudioChip(
                        label = customChipLabel,
                        selected = isCustomApp,
                        onClick = onOpenAppPicker,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioOverflowMenuSheet(
    visible: Boolean,
    displayName: String,
    bundle: WidgetBundleRecord,
    repository: WidgetRepository,
    draftOverride: WidgetStyleOverride,
    savedOverride: WidgetStyleOverride,
    hasUnsavedChanges: Boolean,
    onDismiss: () -> Unit,
    onApplyPastedStyle: (WidgetStyleOverride) -> Unit,
    onRequestResetStyle: () -> Unit,
    onOpenJsonEditor: () -> Unit,
    onOpenRename: () -> Unit,
    onSaveAllPending: suspend () -> Boolean,
    onRefresh: () -> Unit,
    onRequestDelete: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()

    IosModalSheet(
        visible = visible,
        title = displayName,
        onDismiss = onDismiss
    ) {
        val copiedStyle = WidgetStyleClipboard.copiedStyle
        val copiedSource = WidgetStyleClipboard.sourceName
        IosGroupedSection {
            IosActionRow(
                label = "Copy Style",
                labelColor = AetherColors.LabelPrimary,
                onClick = {
                    onDismiss()
                    haptics.tick()
                    WidgetStyleClipboard.copyFrom(draftOverride, displayName)
                    onBanner("Style copied from '$displayName'", AetherBannerTone.SUCCESS)
                }
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Paste Style",
                labelColor = if (copiedStyle != null) AetherColors.Accent else AetherColors.LabelTertiary,
                trailingText = copiedSource,
                enabled = copiedStyle != null,
                onClick = {
                    val src = WidgetStyleClipboard.copiedStyle ?: return@IosActionRow
                    onDismiss()
                    haptics.confirm()
                    val merged = draftOverride.applyVisualStyleFrom(src)
                    onApplyPastedStyle(merged)
                    val fromLabel = copiedSource?.let { " from '$it'" }.orEmpty()
                    onBanner("Pasted style$fromLabel", AetherBannerTone.SUCCESS)
                }
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Reset Style",
                labelColor = AetherColors.LabelPrimary,
                onClick = {
                    onDismiss()
                    if (draftOverride.isDefault() && savedOverride.isDefault()) {
                        onBanner("Style is already at preset default", AetherBannerTone.INFO)
                    } else {
                        onRequestResetStyle()
                    }
                }
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Edit JSON",
                labelColor = AetherColors.LabelPrimary,
                onClick = onOpenJsonEditor
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Copy Preset JSON",
                labelColor = AetherColors.LabelPrimary,
                onClick = {
                    onDismiss()
                    val raw = repository.readPresetJson(bundle)
                    if (raw != null) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText(displayName, raw))
                        onBanner("Preset JSON copied", AetherBannerTone.SUCCESS)
                    } else {
                        onBanner("Could not read preset.json", AetherBannerTone.ERROR)
                    }
                }
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Rename",
                labelColor = AetherColors.LabelPrimary,
                onClick = {
                    onDismiss()
                    onOpenRename()
                }
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Duplicate",
                labelColor = AetherColors.LabelPrimary,
                onClick = {
                    onDismiss()
                    haptics.confirm()
                    scope.launch {
                        if (hasUnsavedChanges) {
                            if (!onSaveAllPending()) return@launch
                        }
                        val res = repository.duplicateBundle(bundle.id)
                        res.onSuccess { copy ->
                            onBanner("Duplicated '${copy.name}'", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Duplicate failed", AetherBannerTone.ERROR)
                        }
                    }
                }
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Download .aether",
                labelColor = AetherColors.LabelPrimary,
                trailingText = "Downloads",
                onClick = {
                    onDismiss()
                    haptics.tick()
                    scope.launch {
                        if (hasUnsavedChanges) {
                            if (!onSaveAllPending()) return@launch
                        }
                        val res = repository.downloadBundleArchive(bundle.id)
                        res.onSuccess { savedPath ->
                            onBanner("Saved to $savedPath", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Download failed", AetherBannerTone.ERROR)
                        }
                    }
                }
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Refresh",
                onClick = {
                    onDismiss()
                    onRefresh()
                }
            )
            HairlineDivider(startIndent = true)
            IosActionRow(
                label = "Delete",
                labelColor = AetherColors.Red,
                onClick = {
                    onDismiss()
                    onRequestDelete()
                }
            )
        }
    }
}

@Composable
private fun StudioRenameSheet(
    visible: Boolean,
    initialName: String,
    bundleId: String,
    repository: WidgetRepository,
    onDismiss: () -> Unit,
    onRenamed: (String) -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()
    var renameDraft by remember(bundleId) { mutableStateOf(initialName) }

    LaunchedEffect(visible, initialName) {
        if (visible) {
            renameDraft = initialName
        }
    }

    IosModalSheet(
        visible = visible,
        title = "Rename Widget",
        onDismiss = onDismiss
    ) {
        IosGroupedSection {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicText(
                    text = "NAME",
                    style = AetherTypography.SectionTitle
                )
                BasicTextField(
                    value = renameDraft,
                    onValueChange = { if (it.length <= 48) renameDraft = it },
                    singleLine = true,
                    cursorBrush = SolidColor(AetherColors.Accent),
                    textStyle = AetherTypography.Body.copy(color = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AetherColors.SurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        IosGroupedSection {
            IosActionRow(
                label = "Save Name",
                labelColor = AetherColors.Accent,
                onClick = {
                    val candidate = renameDraft
                    onDismiss()
                    haptics.confirm()
                    scope.launch {
                        val res = repository.renameBundle(bundleId, candidate)
                        res.onSuccess { updated ->
                            onRenamed(updated.name)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Rename failed", AetherBannerTone.ERROR)
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun WidgetJsonEditorOverlay(
    bundle: WidgetBundleRecord,
    repository: WidgetRepository,
    wallpaperBitmap: Bitmap?,
    useLiveSystemWallpaper: Boolean,
    styleOverride: WidgetStyleOverride,
    toggleStates: Map<String, Boolean>,
    slotAspect: Float,
    jsonDraft: String,
    jsonBaseline: String,
    onJsonDraftChange: (String) -> Unit,
    onClose: () -> Unit,
    onSaved: (WidgetBundleRecord, Int) -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()

    var parsedReport by remember { mutableStateOf<PresetDecodeReport?>(null) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var liveBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showRevertConfirm by remember { mutableStateOf(false) }
    var previewStyled by remember { mutableStateOf(false) }
    val hasVisualOverride = remember(styleOverride) { styleOverride.hasAnyVisualOverride() }

    LaunchedEffect(jsonDraft, styleOverride, toggleStates, slotAspect, previewStyled) {
        delay(220L)
        val result = withContext(Dispatchers.Default) {
            runCatching { PresetJson.decodeWithRepair(jsonDraft) }
        }
        result.onSuccess { report ->
            parsedReport = report
            parseError = null
            val rendered = withContext(Dispatchers.Default) {
                val p = report.preset
                val aspect = (p.canvas.width / p.canvas.height.coerceAtLeast(1f)).coerceIn(0.85f, 3.8f)
                val targetW = 760
                val targetH = (targetW / aspect).roundToInt().coerceIn(180, 760)
                repository.renderer.render(
                    preset = p,
                    bundleDir = File(bundle.bundleDirPath),
                    targetWidthPx = targetW,
                    targetHeightPx = targetH,
                    toggleStates = toggleStates,
                    styleOverride = if (previewStyled) styleOverride else WidgetStyleOverride(),
                    fillTargetBounds = false,
                    useCachedSnapshot = true
                )
            }
            val old = liveBitmap
            liveBitmap = rendered
            old?.takeUnless { it.isRecycled }?.recycle()
        }.onFailure { err ->
            parsedReport = null
            parseError = err.message?.substringBefore("\n")?.take(110) ?: "Invalid JSON"
        }
    }

    DisposableEffect(Unit) {
        onDispose { liveBitmap?.takeUnless { it.isRecycled }?.recycle() }
    }

    val canSave = parsedReport != null && !isSaving

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (useLiveSystemWallpaper) Color.Transparent else AetherColors.Canvas)
            .imePadding()
            .pointerInput(Unit) {} // block touches from reaching the hidden stage
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AetherColors.Canvas)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StudioCircleButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                onClick = onClose
            )

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF1A1A1E))
                    .border(0.5.dp, AetherColors.Hairline, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                BasicText(
                    text = "Edit JSON",
                    style = AetherTypography.Caption.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(if (canSave) AetherColors.Accent else AetherColors.SurfaceSecondary)
                    .tactileClick(enabled = canSave) {
                        isSaving = true
                        haptics.confirm()
                        scope.launch {
                            val res = repository.updateBundlePresetJson(bundle.id, jsonDraft)
                            isSaving = false
                            res.onSuccess { (updated, skipped) ->
                                onSaved(updated, skipped)
                            }.onFailure { err ->
                                onBanner(err.message ?: "Failed to save JSON", AetherBannerTone.ERROR)
                            }
                        }
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = if (isSaving) "Saving…" else "Save",
                    style = AetherTypography.Caption.copy(
                        color = if (canSave) AetherColors.OnAccent else AetherColors.LabelTertiary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .then(
                    if (useLiveSystemWallpaper) {
                        Modifier
                    } else {
                        Modifier
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(20.dp))
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            StageBackdropCanvas(
                wallpaperBitmap = wallpaperBitmap,
                useLiveSystemWallpaper = useLiveSystemWallpaper,
                modifier = Modifier.fillMaxSize()
            )
            val bmp = liveBitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Live JSON Preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                )
            }
            if (hasVisualOverride) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(horizontal = if (useLiveSystemWallpaper) 24.dp else 10.dp, vertical = 10.dp)
                        .clip(CircleShape)
                        .background(Color(0xD9161619))
                        .border(0.5.dp, AetherColors.Hairline, CircleShape)
                        .tactileClick(pressedScale = 0.94f) {
                            haptics.toggle(!previewStyled)
                            previewStyled = !previewStyled
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AetherIcon(
                        imageVector = if (previewStyled) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        tint = if (previewStyled) AetherColors.Accent else AetherColors.LabelSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    BasicText(
                        text = if (previewStyled) "Styled" else "Raw",
                        style = AetherTypography.TabLabel.copy(
                            color = if (previewStyled) AetherColors.Accent else AetherColors.LabelSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(AetherColors.Canvas)
                .navigationBarsPadding()
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (parseError == null && parsedReport != null) AetherColors.Green else AetherColors.Red)
                )
                val statusLabel = when {
                    parseError != null -> parseError!!
                    parsedReport != null -> {
                        val r = parsedReport!!
                        if (r.skippedLayers > 0) {
                            "Valid · ${r.preset.layers.size} layers (${r.skippedLayers} skipped)"
                        } else {
                            "Valid · ${r.preset.layers.size} layers"
                        }
                    }
                    else -> "Parsing…"
                }
                BasicText(
                    text = statusLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.Caption.copy(
                        color = if (parseError != null) AetherColors.Red else AetherColors.LabelSecondary
                    )
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorActionPill(
                    label = "Format",
                    shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                    onClick = {
                        haptics.tick()
                        runCatching { PresetJson.prettyPrint(jsonDraft) }
                            .onSuccess { onJsonDraftChange(it) }
                            .onFailure { onBanner("Fix JSON syntax before formatting", AetherBannerTone.ERROR) }
                    }
                )
                EditorActionPill(
                    label = "Paste",
                    shape = RoundedCornerShape(6.dp),
                    onClick = {
                        haptics.tick()
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        val extracted = repository.extractWidgetJson(clip) ?: clip
                        if (extracted.isNotBlank()) {
                            val pretty = runCatching { PresetJson.prettyPrint(extracted) }.getOrDefault(extracted)
                            onJsonDraftChange(pretty)
                            onBanner("Pasted JSON into editor", AetherBannerTone.INFO)
                        } else {
                            onBanner("Clipboard is empty", AetherBannerTone.ERROR)
                        }
                    }
                )
                EditorActionPill(
                    label = "Revert",
                    shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 16.dp, bottomEnd = 16.dp),
                    onClick = {
                        haptics.tick()
                        if (jsonDraft != jsonBaseline) {
                            showRevertConfirm = true
                        }
                    }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(AetherColors.SurfaceLowest)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            BasicTextField(
                value = jsonDraft,
                onValueChange = onJsonDraftChange,
                cursorBrush = SolidColor(AetherColors.Accent),
                textStyle = AetherTypography.Mono.copy(
                    color = Color(0xFFEAEAEF),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        }

        ConfirmDestructiveSheet(
            visible = showRevertConfirm,
            title = "Revert JSON edits?",
            message = "Your unsaved JSON changes will be replaced with the last saved version.",
            confirmLabel = "Revert JSON",
            cancelLabel = "Keep Editing",
            onCancel = { showRevertConfirm = false },
            onConfirm = {
                showRevertConfirm = false
                onJsonDraftChange(jsonBaseline)
                onBanner("Reverted JSON to last saved version", AetherBannerTone.INFO)
            }
        )
    }
}

@Composable
private fun EditorActionPill(
    label: String,
    shape: RoundedCornerShape = RoundedCornerShape(14.dp),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(shape)
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, shape)
            .tactileClick(pressedScale = 0.95f, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = AetherTypography.TabLabel.copy(
                color = AetherColors.LabelPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun QuickStyleActiveStrip(
    isPreviewing: Boolean,
    canBake: Boolean,
    onTogglePreview: () -> Unit,
    onBake: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AetherIcon(
                imageVector = Icons.Rounded.AutoAwesome,
                tint = if (isPreviewing) AetherColors.Accent else AetherColors.LabelSecondary,
                modifier = Modifier.size(13.dp)
            )
            BasicText(
                text = if (isPreviewing) "Previewing Quick Style" else "Quick Style active · Raw",
                style = AetherTypography.TabLabel.copy(
                    color = if (isPreviewing) AetherColors.LabelPrimary else AetherColors.LabelSecondary,
                    fontWeight = FontWeight.Medium
                )
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isPreviewing) AetherColors.Accent.copy(alpha = 0.18f) else AetherColors.SurfaceTertiary)
                    .tactileClick(pressedScale = 0.92f, onClick = onTogglePreview),
                contentAlignment = Alignment.Center
            ) {
                AetherIcon(
                    imageVector = if (isPreviewing) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    tint = if (isPreviewing) AetherColors.Accent else AetherColors.LabelPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
            if (canBake) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AetherColors.Accent)
                        .tactileClick(pressedScale = 0.94f, onClick = onBake)
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = "Bake",
                        style = AetherTypography.TabLabel.copy(
                            color = AetherColors.OnAccent,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun WallpaperAutoMatchCard(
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
                text = "Wallpaper Palette",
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
                                .border(0.5.dp, Color(0x40FFFFFF), CircleShape)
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
private fun StudioColorRowSection(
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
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
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(
                        if (hexActive) AetherColors.Accent
                        else AetherColors.SurfaceSecondary
                    )
                    .border(0.5.dp, AetherColors.Hairline, CircleShape)
                    .tactileClick(onClick = onToggleHexInput)
                    .padding(horizontal = 11.dp),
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
                    textStyle = AetherTypography.Mono.copy(color = Color.White, fontSize = 13.sp),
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
private fun StageBackdropCanvas(
    wallpaperBitmap: Bitmap?,
    wallpaperColorMatrix: FloatArray? = null,
    useLiveSystemWallpaper: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bmp = wallpaperBitmap
    if (bmp != null && !bmp.isRecycled) {
        val filter = remember(wallpaperColorMatrix) {
            if (wallpaperColorMatrix != null && wallpaperColorMatrix.size == 20) {
                ColorFilter.colorMatrix(ColorMatrix(wallpaperColorMatrix))
            } else {
                null
            }
        }
        Box(modifier = modifier.background(Color.Black)) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                colorFilter = filter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x88000000), Color.Transparent)
                        )
                    )
            )
        }
    } else if (useLiveSystemWallpaper) {
        Box(modifier = modifier.background(Color.Transparent)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x70000000), Color.Transparent)
                        )
                    )
            )
        }
    } else {
        Box(
            modifier = modifier.background(
                Brush.verticalGradient(
                    listOf(Color(0xFF16161A), Color(0xFF0A0A0C))
                )
            )
        )
    }
}

@Composable
private fun StudioCircleButton(
    icon: ImageVector,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 11.dp else 19.dp,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "studioBtnCorner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "studioBtnScale"
    )
    val shape = RoundedCornerShape(corner)

    Box(
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Color(0xC2141418))
            .border(0.5.dp, AetherColors.Hairline, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = AetherColors.LabelPrimary),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        AetherIcon(
            imageVector = icon,
            tint = AetherColors.LabelPrimary,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun <T> StudioSegmentedBar(
    tabs: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val haptics = rememberAetherHaptics()
    val outerRadius = if (compact) 18.dp else 22.dp
    val pillRadius = if (compact) 14.dp else 18.dp
    val barHeight = if (compact) 30.dp else 36.dp
    val pad = if (compact) 3.dp else 4.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(outerRadius))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(outerRadius))
            .padding(pad)
    ) {
        val count = tabs.size.coerceAtLeast(1)
        val slotW = maxWidth / count
        val idx = tabs.indexOf(selected).coerceAtLeast(0)
        val pillOffset by animateDpAsState(
            targetValue = slotW * idx,
            animationSpec = AetherMotion.pillSpring(),
            label = "studioPillOffset"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(pillOffset.roundToPx(), 0) }
                .width(slotW)
                .height(barHeight)
                .clip(RoundedCornerShape(pillRadius))
                .background(AetherColors.Accent)
        )

        Row(modifier = Modifier.fillMaxWidth()) {
            tabs.forEach { tab ->
                val isSelected = tab == selected
                val fg by animateColorAsState(
                    targetValue = if (isSelected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                    animationSpec = AetherMotion.expressiveEffectsSpring(),
                    label = "studioTabFg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(barHeight)
                        .clip(RoundedCornerShape(pillRadius))
                        .tactileClick(pressedScale = 0.96f) {
                            if (!isSelected) {
                                haptics.tick()
                                onSelect(tab)
                            }
                        }
                        .padding(horizontal = if (compact) 4.dp else 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = labelOf(tab),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Caption.copy(
                            color = fg,
                            fontSize = if (compact) 11.sp else 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun BuilderMiniToolbar(
    canUndo: Boolean,
    canRedo: Boolean,
    snapEnabled: Boolean,
    showTouchZones: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleSnap: () -> Unit,
    onToggleZones: () -> Unit,
    onOpenJson: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        BuilderMiniIconButton(
            icon = Icons.AutoMirrored.Rounded.Undo,
            contentDescription = "Undo",
            enabled = canUndo,
            active = false,
            onClick = onUndo
        )
        BuilderMiniIconButton(
            icon = Icons.AutoMirrored.Rounded.Redo,
            contentDescription = "Redo",
            enabled = canRedo,
            active = false,
            onClick = onRedo
        )
        BuilderMiniIconButton(
            icon = Icons.Rounded.Straighten,
            contentDescription = "Snap",
            enabled = true,
            active = snapEnabled,
            onClick = onToggleSnap
        )
        BuilderMiniIconButton(
            icon = Icons.Rounded.TouchApp,
            contentDescription = "Zones",
            enabled = true,
            active = showTouchZones,
            onClick = onToggleZones
        )
        Box(
            modifier = Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AetherColors.SurfaceSecondary)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(10.dp))
                .tactileClick(pressedScale = 0.94f, onClick = onOpenJson)
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = "JSON",
                maxLines = 1,
                style = AetherTypography.TabLabel.copy(
                    color = AetherColors.LabelPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
private fun BuilderMiniIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    active: Boolean,
    onClick: () -> Unit
) {
    val bg = if (active) AetherColors.Accent else AetherColors.SurfaceSecondary
    val tint = when {
        active -> AetherColors.OnAccent
        enabled -> AetherColors.LabelPrimary
        else -> AetherColors.LabelTertiary.copy(alpha = 0.45f)
    }
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                width = 0.5.dp,
                color = if (active) Color.Transparent else AetherColors.Hairline,
                shape = RoundedCornerShape(10.dp)
            )
            .tactileClick(enabled = enabled, pressedScale = 0.92f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AetherIcon(
            imageVector = icon,
            tint = tint,
            contentDescription = contentDescription,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun StudioLabeledSection(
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
private fun StudioChip(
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
            .height(38.dp)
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
            .padding(horizontal = 10.dp),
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
private fun ColorDotButton(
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
                color = if (selected) AetherColors.Accent else Color(0x30FFFFFF),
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
                    color = Color.White.copy(alpha = 0.78f),
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    isParentScrolling: Boolean = false,
    onValueChange: (Float) -> Unit
) {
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
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
        IosSlider(
            value = value,
            valueRange = valueRange,
            isParentScrolling = isParentScrolling,
            onValueChange = onValueChange
        )
    }
}

@Composable
private fun IosSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isParentScrolling: Boolean = false
) {
    val isBipolar = valueRange.start < 0f && valueRange.endInclusive > 0f
    ExpressiveSlider(
        value = value,
        valueRange = valueRange,
        onValueChange = onValueChange,
        modifier = modifier,
        centerZero = isBipolar,
        hapticDetents = if (isBipolar) 0 else 10,
        isParentScrolling = isParentScrolling,
        allowTapToSeek = false
    )
}

private fun formatSignedPercent(offset: Float): String {
    val pct = (offset * 100f).roundToInt()
    return when {
        pct > 0 -> "+$pct%"
        else -> "$pct%"
    }
}

private fun normalizeHex(input: String): String? {
    val trimmed = input.trim().removePrefix("#")
    if (trimmed.length != 6 && trimmed.length != 8) return null
    if (!trimmed.all { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' }) return null
    return "#${trimmed.uppercase()}"
}
