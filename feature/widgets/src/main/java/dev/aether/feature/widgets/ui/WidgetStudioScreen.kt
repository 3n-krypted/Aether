package dev.aether.feature.widgets.ui

import dev.aether.core.designsystem.components.ConfirmDestructiveSheet
import dev.aether.core.designsystem.components.DiscardChangesSheet
import androidx.compose.foundation.ScrollState
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.core.designsystem.components.AetherBannerTone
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
import dev.aether.feature.widgets.schema.PresetDecodeReport
import dev.aether.feature.widgets.schema.PresetJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private enum class StudioTab(val label: String) {
    STYLE("Style"),
    TYPE("Type"),
    LAYOUT("Layout")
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

    var activeTab by remember(bundle.id) { mutableStateOf(StudioTab.STYLE) }
    var selectedPinSlot by remember(bundle.id) { mutableStateOf(recommendedSlot) }
    var displayName by remember(bundle.id, bundle.name) { mutableStateOf(bundle.name) }

    var showOverflowSheet by remember { mutableStateOf(false) }
    var showRenameSheet by remember { mutableStateOf(false) }
    var showAppPickerSheet by remember { mutableStateOf(false) }
    var showAiAssistantSheet by remember { mutableStateOf(false) }
    var showAiSettingsSheet by remember { mutableStateOf(false) }
    var lastAiUndoJson by remember(bundle.id) { mutableStateOf<String?>(null) }
    var showJsonEditor by remember { mutableStateOf(false) }
    var jsonDraft by remember(bundle.id) { mutableStateOf("") }
    var jsonBaseline by remember(bundle.id) { mutableStateOf("") }
    var renameDraft by remember(bundle.id) { mutableStateOf(bundle.name) }

    var showAccentHexInput by remember { mutableStateOf(false) }
    var accentHexText by remember(bundle.id) { mutableStateOf(cachedOverride.accentHex ?: "#FF6A2B") }

    var showSurfaceHexInput by remember { mutableStateOf(false) }
    var surfaceHexText by remember(bundle.id) { mutableStateOf(cachedOverride.surfaceTintHex ?: "#161B22") }

    var showTextHexInput by remember { mutableStateOf(false) }
    var textHexText by remember(bundle.id) { mutableStateOf(cachedOverride.textColorHex ?: "#E1E0DC") }

    var showBorderHexInput by remember { mutableStateOf(false) }
    var borderHexText by remember(bundle.id) { mutableStateOf(cachedOverride.borderColorHex ?: "#E1E0DC") }

    LaunchedEffect(bundle.id, configOrNull) {
        val loadedConfig = configOrNull ?: return@LaunchedEffect
        if (!initializedFromStore) {
            val stored = loadedConfig.styleOverrides[bundle.id] ?: WidgetStyleOverride()
            draftOverride = stored
            accentHexText = stored.accentHex ?: "#FF6A2B"
            surfaceHexText = stored.surfaceTintHex ?: "#161B22"
            textHexText = stored.textColorHex ?: "#E1E0DC"
            borderHexText = stored.borderColorHex ?: "#E1E0DC"
            initializedFromStore = true
        }
    }

    var isDraggingStage by remember { mutableStateOf(false) }
    var dragDeltaX by remember { mutableFloatStateOf(0f) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }
    var stageBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var renderTick by remember { mutableLongStateOf(0L) }

    val hasUnsavedChanges = initializedFromStore && draftOverride != savedOverride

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
        val pretty = runCatching { PresetJson.prettyPrint(raw) }.getOrDefault(raw)
        jsonDraft = pretty
        jsonBaseline = pretty
        showOverflowSheet = false
        showJsonEditor = true
    }

    BackHandler {
        when {
            showAiSettingsSheet -> showAiSettingsSheet = false
            showAiAssistantSheet -> showAiAssistantSheet = false
            showJsonEditor -> requestCloseJson()
            showAppPickerSheet -> showAppPickerSheet = false
            showRenameSheet -> showRenameSheet = false
            showOverflowSheet -> showOverflowSheet = false
            else -> requestClose()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            renderTick++
        }
    }

    var wallpaperBitmap by remember(activeWallpaperPath, activeWallpaperIsVideo) { mutableStateOf<Bitmap?>(null) }
    var backdropLoadDone by remember(activeWallpaperPath, activeWallpaperIsVideo) { mutableStateOf(false) }
    LaunchedEffect(activeWallpaperPath, activeWallpaperIsVideo) {
        backdropLoadDone = false
        val loaded = withContext(Dispatchers.IO) {
            if (!activeWallpaperPath.isNullOrBlank()) {
                val file = File(activeWallpaperPath)
                if (file.exists()) {
                    return@withContext if (activeWallpaperIsVideo) {
                        loadVideoBackdropFrame(file)
                    } else {
                        loadPhotoBackdrop(file)
                    }
                }
            }
            loadSystemWallpaperBitmap(context)
        }
        val old = wallpaperBitmap
        wallpaperBitmap = loaded
        backdropLoadDone = true
        old?.takeUnless { it.isRecycled }?.recycle()
    }

    val colorMatrixKey = remember(activeWallpaperColorMatrix) {
        activeWallpaperColorMatrix?.contentHashCode() ?: 0
    }
    var wallpaperPalette by remember { mutableStateOf(WallpaperColorPalette()) }
    LaunchedEffect(wallpaperBitmap, backdropLoadDone, colorMatrixKey) {
        if (!backdropLoadDone) return@LaunchedEffect
        val bmp = wallpaperBitmap
        wallpaperPalette = withContext(Dispatchers.Default) {
            WallpaperPaletteExtractor.extract(
                context = context,
                wallpaperBitmap = bmp,
                colorMatrixValues = activeWallpaperColorMatrix
            )
        }
    }
    val aiSettings by repository.aiStore.settings
        .collectAsStateWithLifecycle(initialValue = repository.aiStore.lastSettings)
    var aiMatch by remember(wallpaperBitmap, colorMatrixKey) { mutableStateOf<WallpaperMatch?>(null) }
    var isAiMatching by remember(bundle.id) { mutableStateOf(false) }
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
    var preset by remember(bundle.id) { mutableStateOf(repository.loadPreset(bundle)) }
    var previewBitmap by remember(bundle.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(bundle.id, preset, selectedPinSlot, draftOverride, config.toggleStates, renderTick, initializedFromStore) {
        // Never draw with the placeholder style while the saved one is still loading
        if (!initializedFromStore) return@LaunchedEffect
        val p = preset ?: return@LaunchedEffect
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
        val old = previewBitmap
        previewBitmap = next
        old?.takeUnless { it.isRecycled }?.recycle()
    }
    DisposableEffect(bundle.id) {
        onDispose { previewBitmap?.takeUnless { it.isRecycled }?.recycle() }
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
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
    }

    val saveCurrentStyle: (Boolean) -> Unit = { showBanner ->
        scope.launch {
            repository.saveStyleOverride(bundle.id, draftOverride)
            if (showBanner) {
                val msg = if (pinnedCount > 0) "Saved & updated pinned widgets" else "Style saved"
                onBanner(msg, AetherBannerTone.SUCCESS)
            }
        }
    }

    val latestDraft by rememberUpdatedState(draftOverride)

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
            // TOP HALF: LIVE WALLPAPER STAGE (DRAGGABLE TO NUDGE INSIDE PINNED SLOT)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                StageBackdropCanvas(
                    wallpaperBitmap = wallpaperBitmap,
                    wallpaperColorMatrix = activeWallpaperColorMatrix,
                    useLiveSystemWallpaper = useLiveSystemWallpaper,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 56.dp, bottom = 20.dp, start = 20.dp, end = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(slotAspect)
                            .onSizeChanged { stageBoxSize = it }
                            .pointerInput(bundle.id, selectedPinSlot) {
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
                                        draftOverride = cur.copy(offsetX = snappedX, offsetY = snappedY)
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
                        onClick = requestClose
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
                                    .tactileClick {
                                        haptics.confirm()
                                        saveCurrentStyle(true)
                                    }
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
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = {
                                haptics.tick()
                                showAiAssistantSheet = true
                            }
                        )

                        StudioCircleButton(
                            icon = Icons.Rounded.MoreHoriz,
                            onClick = { showOverflowSheet = true }
                        )
                    }
                }

            }

            // BOTTOM HALF: COMPACT 3-TAB M3E CONTROL CARD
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
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StudioSegmentedBar(
                    tabs = StudioTab.entries,
                    selected = activeTab,
                    onSelect = { activeTab = it }
                )

                // A new state per tab starts at the top on the very first frame
                val controlsScrollState = remember(activeTab) { ScrollState(0) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(268.dp)
                        .verticalScroll(controlsScrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (activeTab) {
                        StudioTab.STYLE -> {
                            if (!wallpaperPalette.isEmpty) {
                                WallpaperAutoMatchCard(
                                    palette = wallpaperPalette,
                                    useAi = aiSettings.hasApiKey && wallpaperBitmap != null,
                                    isMatching = isAiMatching,
                                    onAutoMatch = onAutoMatch@{
                                        if (isAiMatching) return@onAutoMatch
                                        haptics.confirm()
                                        val local = WallpaperMatch(
                                            surfaceTintHex = wallpaperPalette.surfaceTints.firstOrNull()?.hex,
                                            accentHex = wallpaperPalette.accents.firstOrNull()?.hex,
                                            textColorHex = wallpaperPalette.textColors.firstOrNull()?.hex,
                                            borderColorHex = wallpaperPalette.borderColors.firstOrNull()?.hex
                                        )
                                        val applyMatch: (WallpaperMatch) -> Unit = { match ->
                                            draftOverride = draftOverride.copy(
                                                surfaceTintHex = match.surfaceTintHex ?: draftOverride.surfaceTintHex,
                                                accentHex = match.accentHex ?: draftOverride.accentHex,
                                                textColorHex = match.textColorHex ?: draftOverride.textColorHex,
                                                borderColorHex = match.borderColorHex ?: draftOverride.borderColorHex,
                                                borderWidthDp = draftOverride.borderWidthDp ?: 1.2f,
                                                borderOpacity = if (draftOverride.borderWidthDp == null && draftOverride.borderColorHex == null) 0.32f else draftOverride.borderOpacity
                                            )
                                            match.surfaceTintHex?.let { surfaceHexText = it }
                                            match.accentHex?.let { accentHexText = it }
                                            match.textColorHex?.let { textHexText = it }
                                            match.borderColorHex?.let { borderHexText = it }
                                        }
                                        val bmp = wallpaperBitmap
                                        val cached = aiMatch
                                        if (!aiSettings.hasApiKey || bmp == null) {
                                            applyMatch(local)
                                            onBanner("Matched palette to active wallpaper", AetherBannerTone.SUCCESS)
                                        } else if (cached != null) {
                                            applyMatch(cached)
                                            onBanner("AI matched palette to wallpaper", AetherBannerTone.SUCCESS)
                                        } else {
                                            isAiMatching = true
                                            val before = draftOverride
                                            val settings = aiSettings
                                            scope.launch {
                                                // The request runs on its own so the wait can be cut short
                                                val request = async(Dispatchers.IO) {
                                                    WallpaperAiMatcher.match(settings, bmp, activeWallpaperColorMatrix)
                                                }
                                                val result = withTimeoutOrNull(20_000L) { request.await() }
                                                if (result == null) request.cancel()
                                                isAiMatching = false
                                                val now = draftOverride
                                                val colorsEdited = now.surfaceTintHex != before.surfaceTintHex ||
                                                    now.accentHex != before.accentHex ||
                                                    now.textColorHex != before.textColorHex ||
                                                    now.borderColorHex != before.borderColorHex
                                                val match = result?.getOrNull()
                                                if (match != null) aiMatch = match
                                                if (colorsEdited) {
                                                    onBanner("Kept your color changes", AetherBannerTone.INFO)
                                                } else if (match != null) {
                                                    applyMatch(match)
                                                    onBanner("AI matched palette to wallpaper", AetherBannerTone.SUCCESS)
                                                } else {
                                                    applyMatch(local)
                                                    val reason = result?.exceptionOrNull()?.message ?: "AI took too long."
                                                    onBanner("Used on-device colors. $reason", AetherBannerTone.INFO)
                                                }
                                            }
                                        }
                                    }
                                )
                            }

                            StudioSliderRow(
                                label = "Background Opacity",
                                valueLabel = "${(draftOverride.backgroundOpacity * 100f).roundToInt()}%",
                                value = draftOverride.backgroundOpacity,
                                valueRange = 0f..1f,
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    draftOverride = draftOverride.copy(backgroundOpacity = next)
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
                                                draftOverride = draftOverride.copy(surfacePreset = presetOption)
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
                                    draftOverride = draftOverride.copy(surfaceTintHex = hex)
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
                                        draftOverride = draftOverride.copy(surfaceTintHex = normalized)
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
                                    draftOverride = draftOverride.copy(accentHex = hex)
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
                                        draftOverride = draftOverride.copy(accentHex = normalized)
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
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    draftOverride = draftOverride.copy(cornerRadius = next.roundToInt().toFloat())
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
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    val snapped = (next * 10f).roundToInt() / 10f
                                    draftOverride = draftOverride.copy(
                                        borderWidthDp = if (snapped <= 0.05f) 0f else snapped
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
                                        draftOverride = draftOverride.copy(
                                            borderColorHex = hex,
                                            borderOpacity = if (hex != null && !draftOverride.hasCustomBorder()) 0.36f else draftOverride.borderOpacity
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
                                            draftOverride = draftOverride.copy(
                                                borderColorHex = normalized,
                                                borderOpacity = if (!draftOverride.hasCustomBorder()) 0.36f else draftOverride.borderOpacity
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
                                    isParentScrolling = controlsScrollState.isScrollInProgress,
                                    onValueChange = { next ->
                                        draftOverride = draftOverride.copy(borderOpacity = next)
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
                                                draftOverride = draftOverride.copy(fontPreset = fontOption)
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
                                                draftOverride = draftOverride.copy(fontPreset = WidgetFontPreset.CUSTOM)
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
                                            .tactileClick { fontPicker.launch(arrayOf("*/*")) }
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
                                    draftOverride = draftOverride.copy(textColorHex = hex)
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
                                        draftOverride = draftOverride.copy(textColorHex = normalized)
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
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    draftOverride = draftOverride.copy(textOpacity = next)
                                }
                            )

                            StudioSliderRow(
                                label = "Subtext Opacity",
                                valueLabel = "${(draftOverride.secondaryTextDim * 100f).roundToInt()}%",
                                value = draftOverride.secondaryTextDim,
                                valueRange = 0.30f..1f,
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    draftOverride = draftOverride.copy(secondaryTextDim = next)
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
                                                draftOverride = draftOverride.copy(textShadowPreset = shadowOpt)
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
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    val snapped = if (abs(next) < 0.008f) 0f else (next * 100f).roundToInt() / 100f
                                    draftOverride = draftOverride.copy(letterSpacingDelta = snapped)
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
                                                draftOverride = draftOverride.copy(textCasePreset = caseOpt)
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
                                                draftOverride = draftOverride.copy(use12HourClock = value)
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
                                            onClick = { selectedPinSlot = slot },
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
                                                        draftOverride = draftOverride.copy(
                                                            anchor = anchor,
                                                            offsetX = 0f,
                                                            offsetY = 0f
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
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    val snapped = if (abs(next) < 0.015f) 0f else next
                                    draftOverride = draftOverride.copy(offsetX = snapped)
                                }
                            )

                            StudioSliderRow(
                                label = "Vertical Nudge (Y)",
                                valueLabel = formatSignedPercent(draftOverride.offsetY),
                                value = draftOverride.offsetY,
                                valueRange = -0.35f..0.35f,
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    val snapped = if (abs(next) < 0.015f) 0f else next
                                    draftOverride = draftOverride.copy(offsetY = snapped)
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
                                isParentScrolling = controlsScrollState.isScrollInProgress,
                                onValueChange = { next ->
                                    val snapped = if (abs(next - 1f) < 0.025f) 1f else next
                                    draftOverride = draftOverride.copy(contentScale = snapped)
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
                                    onClick = { draftOverride = draftOverride.copy(contentScale = 0.75f) },
                                    modifier = Modifier.weight(1f)
                                )
                                StudioChip(
                                    label = "100%",
                                    selected = abs(clampedScale - 1.0f) < 0.02f,
                                    onClick = { draftOverride = draftOverride.copy(contentScale = 1.0f) },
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
                                        draftOverride = draftOverride.copy(contentScale = fitMaxTarget)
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
                                                        draftOverride = draftOverride.copy(tapOverride = tapOption)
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
                                        onClick = { showAppPickerSheet = true },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                val isUpdateMode = hasUnsavedChanges && pinnedCount > 0
                IosPillButton(
                    label = if (isUpdateMode) {
                        "Save & Update Pinned"
                    } else {
                        "Pin to Home Screen · ${selectedPinSlot.label}"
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
                                    repository.saveStyleOverride(bundle.id, draftOverride)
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

        // Floating Top-Right Overflow Menu Sheet
        IosModalSheet(
            visible = showOverflowSheet,
            title = displayName,
            onDismiss = { showOverflowSheet = false }
        ) {
            val copiedStyle = WidgetStyleClipboard.copiedStyle
            val copiedSource = WidgetStyleClipboard.sourceName
            IosGroupedSection {
                IosActionRow(
                    label = "Copy Style",
                    labelColor = AetherColors.LabelPrimary,
                    onClick = {
                        showOverflowSheet = false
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
                        showOverflowSheet = false
                        haptics.confirm()
                        val merged = draftOverride.applyVisualStyleFrom(src)
                        draftOverride = merged
                        accentHexText = merged.accentHex ?: "#FF6A2B"
                        surfaceHexText = merged.surfaceTintHex ?: "#161B22"
                        textHexText = merged.textColorHex ?: "#E1E0DC"
                        borderHexText = merged.borderColorHex ?: "#E1E0DC"
                        val fromLabel = copiedSource?.let { " from '$it'" }.orEmpty()
                        onBanner("Pasted style$fromLabel", AetherBannerTone.SUCCESS)
                    }
                )
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Reset Style",
                    labelColor = AetherColors.LabelPrimary,
                    onClick = {
                        showOverflowSheet = false
                        if (draftOverride.isDefault() && savedOverride.isDefault()) {
                            onBanner("Style is already at preset default", AetherBannerTone.INFO)
                        } else {
                            showResetStyleConfirm = true
                        }
                    }
                )
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "AI Widget Studio",
                    labelColor = AetherColors.Accent,
                    onClick = {
                        showOverflowSheet = false
                        showAiAssistantSheet = true
                    }
                )
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Google AI Studio Key",
                    labelColor = AetherColors.LabelPrimary,
                    onClick = {
                        showOverflowSheet = false
                        showAiSettingsSheet = true
                    }
                )
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Edit JSON",
                    labelColor = AetherColors.LabelPrimary,
                    onClick = { openJsonEditor() }
                )
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Copy Preset JSON",
                    labelColor = AetherColors.LabelPrimary,
                    onClick = {
                        showOverflowSheet = false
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
                        showOverflowSheet = false
                        renameDraft = displayName
                        showRenameSheet = true
                    }
                )
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Duplicate",
                    labelColor = AetherColors.LabelPrimary,
                    onClick = {
                        showOverflowSheet = false
                        haptics.confirm()
                        scope.launch {
                            if (hasUnsavedChanges) {
                                repository.saveStyleOverride(bundle.id, draftOverride)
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
                        showOverflowSheet = false
                        haptics.tick()
                        scope.launch {
                            if (hasUnsavedChanges) {
                                repository.saveStyleOverride(bundle.id, draftOverride)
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
                        showOverflowSheet = false
                        renderTick++
                        scope.launch { repository.refreshAllWidgets() }
                    }
                )
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Delete",
                    labelColor = AetherColors.Red,
                    onClick = {
                        showOverflowSheet = false
                        showDeleteWidgetConfirm = true
                    }
                )
            }
        }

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

        IosModalSheet(
            visible = showRenameSheet,
            title = "Rename Widget",
            onDismiss = { showRenameSheet = false }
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
                        showRenameSheet = false
                        haptics.confirm()
                        scope.launch {
                            val res = repository.renameBundle(bundle.id, candidate)
                            res.onSuccess { updated ->
                                displayName = updated.name
                                onBanner("Renamed to '${updated.name}'", AetherBannerTone.SUCCESS)
                            }.onFailure { err ->
                                onBanner(err.message ?: "Rename failed", AetherBannerTone.ERROR)
                            }
                        }
                    }
                )
            }
        }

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
                    preset = repository.loadPreset(updatedRecord)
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
                showAccentHexInput = false
                showSurfaceHexInput = false
                showTextHexInput = false
                showBorderHexInput = false
                scope.launch {
                    repository.resetStyleOverride(bundle.id)
                    onBanner("Style reset to preset default", AetherBannerTone.INFO)
                }
            }
        )
        val aiPaletteSummary = remember(wallpaperPalette) {
            WallpaperPaletteExtractor.formatSummary(wallpaperPalette)
        }

        WidgetAiAssistantSheet(
            visible = showAiAssistantSheet,
            repository = repository,
            currentBundle = bundle,
            currentPresetJson = remember(bundle.id, renderTick) { repository.readPresetJson(bundle) },
            wallpaperBitmap = wallpaperBitmap,
            paletteSummary = aiPaletteSummary,
            styleOverride = draftOverride,
            toggleStates = config.toggleStates,
            canUndoLastAiEdit = lastAiUndoJson != null,
            onUndoLastAiEdit = {
                val prevJson = lastAiUndoJson ?: return@WidgetAiAssistantSheet
                scope.launch {
                    val res = repository.updateBundlePresetJson(bundle.id, prevJson)
                    res.onSuccess { (updatedRecord, _) ->
                        lastAiUndoJson = null
                        preset = repository.loadPreset(updatedRecord)
                        displayName = updatedRecord.name
                        renderTick++
                        showAiAssistantSheet = false
                        onBanner("Reverted last AI edit", AetherBannerTone.INFO)
                    }.onFailure { err ->
                        onBanner(err.message ?: "Undo failed", AetherBannerTone.ERROR)
                    }
                }
            },
            onOpenAiSettings = {
                showAiSettingsSheet = true
            },
            onApplyToCurrent = { newJson ->
                val snapshotBefore = repository.readPresetJson(bundle)
                scope.launch {
                    val res = repository.updateBundlePresetJson(bundle.id, newJson)
                    res.onSuccess { (updatedRecord, skippedCount) ->
                        if (!snapshotBefore.isNullOrBlank()) {
                            lastAiUndoJson = snapshotBefore
                        }
                        preset = repository.loadPreset(updatedRecord)
                        displayName = updatedRecord.name
                        renderTick++
                        showAiAssistantSheet = false
                        val msg = if (skippedCount > 0) {
                            "AI edit applied · $skippedCount layer skipped"
                        } else {
                            "AI edit applied"
                        }
                        onBanner(msg, AetherBannerTone.SUCCESS)
                    }.onFailure { err ->
                        onBanner(err.message ?: "Apply failed", AetherBannerTone.ERROR)
                    }
                }
            },
            onOpenInJsonEditor = { generatedJson ->
                val raw = repository.readPresetJson(bundle).orEmpty()
                val prettyBase = runCatching { PresetJson.prettyPrint(raw) }.getOrDefault(raw)
                jsonBaseline = prettyBase
                jsonDraft = generatedJson
                showAiAssistantSheet = false
                showJsonEditor = true
            },
            onSavedNewWidget = { created, _ ->
                showAiAssistantSheet = false
                onBanner("Saved new widget '${created.name}' to library", AetherBannerTone.SUCCESS)
            },
            onBanner = onBanner,
            onDismiss = { showAiAssistantSheet = false }
        )

        AiStudioSettingsSheet(
            visible = showAiSettingsSheet,
            store = repository.aiStore,
            onBanner = onBanner,
            onDismiss = { showAiSettingsSheet = false }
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

    LaunchedEffect(jsonDraft, styleOverride, toggleStates, slotAspect) {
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
                    styleOverride = styleOverride,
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
private fun WallpaperAutoMatchCard(
    palette: WallpaperColorPalette,
    useAi: Boolean,
    isMatching: Boolean,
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
                text = if (useAi) "Wallpaper Palette · AI" else "Wallpaper Palette",
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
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
                text = if (isMatching) "Matching…" else "Auto Match",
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
private fun StudioSegmentedBar(
    tabs: List<StudioTab>,
    selected: StudioTab,
    onSelect: (StudioTab) -> Unit
) {
    val haptics = rememberAetherHaptics()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(22.dp))
            .padding(4.dp)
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
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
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
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .tactileClick(pressedScale = 0.96f) {
                            if (!isSelected) {
                                haptics.tick()
                                onSelect(tab)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = tab.label,
                        style = AetherTypography.Caption.copy(
                            color = fg,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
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

private fun loadSystemWallpaperBitmap(context: Context): Bitmap? {
    return runCatching {
        val wm = WallpaperManager.getInstance(context.applicationContext)
        // If a live wallpaper is active (e.g. HyperOS Super Wallpaper), return null so FLAG_SHOW_WALLPAPER renders it live
        if (wm.wallpaperInfo != null) return@runCatching null
        val drawable = wm.drawable ?: return@runCatching null
        val maxDim = 1080
        if (drawable is BitmapDrawable) {
            val src = drawable.bitmap ?: return@runCatching null
            if (src.isRecycled) return@runCatching null
            val w = src.width.coerceAtLeast(1)
            val h = src.height.coerceAtLeast(1)
            val scale = if (maxOf(w, h) > maxDim) maxDim.toFloat() / maxOf(w, h).toFloat() else 1f
            val outW = (w * scale).roundToInt().coerceAtLeast(1)
            val outH = (h * scale).roundToInt().coerceAtLeast(1)
            if (outW == w && outH == h) {
                src.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                Bitmap.createScaledBitmap(src, outW, outH, true)
            }
        } else {
            val rawW = drawable.intrinsicWidth.takeIf { it > 0 } ?: 720
            val rawH = drawable.intrinsicHeight.takeIf { it > 0 } ?: 1280
            val scale = if (maxOf(rawW, rawH) > maxDim) maxDim.toFloat() / maxOf(rawW, rawH).toFloat() else 1f
            val outW = (rawW * scale).roundToInt().coerceAtLeast(1)
            val outH = (rawH * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { created ->
                val canvas = AndroidCanvas(created)
                drawable.setBounds(0, 0, outW, outH)
                drawable.draw(canvas)
            }
        }
    }.getOrNull()
}

private fun loadPhotoBackdrop(file: File): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxDim = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > 1280) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()
}

private fun loadVideoBackdropFrame(file: File): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.getFrameAtTime(0L)
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}
