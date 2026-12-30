package dev.aether.feature.widgets.ui

import android.Manifest
import android.app.WallpaperManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Grid4x4
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherFilePickerBackend
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.AetherModalSheetState
import dev.aether.core.designsystem.components.ConfirmDestructiveDialog
import dev.aether.core.designsystem.components.DiscardChangesDialog
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.data.PinWidgetResult
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.engine.CalendarStateReader
import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.engine.SystemSnapshot
import dev.aether.feature.widgets.engine.TokenResolver
import dev.aether.feature.widgets.engine.WeatherStateStore
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetFontPreset
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.engine.AetherUriCatalog
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PresetDecodeReport
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

internal fun resolveBundleChildSafe(bundleDir: File, relativePath: String): File? {
    var normalized = relativePath.trim().replace('\\', '/')
    while (normalized.startsWith("/") || normalized.startsWith("./")) {
        normalized = normalized.removePrefix("/").removePrefix("./")
    }
    if (normalized.isEmpty()) return null
    return runCatching {
        val root = bundleDir.canonicalFile
        val target = File(root, normalized).canonicalFile
        if (target.path.startsWith(root.path + File.separator)) target else null
    }.getOrNull()
}

internal fun replaceJsonFontPath(rawJson: String, fromRel: String, toRel: String): String {
    val escapedFrom = fromRel.replace("/", "\\/")
    val escapedTo = toRel.replace("/", "\\/")
    val fieldPattern = Regex(
        """"font"(\s*:\s*)"(${Regex.escape(fromRel)}|${Regex.escape(escapedFrom)})""""
    )
    return fieldPattern.replace(rawJson) { match ->
        val sep = match.groupValues[1]
        val matchedValue = match.groupValues[2]
        val replacement = if (matchedValue == escapedFrom && fromRel != escapedFrom) escapedTo else toRel
        """"font"$sep"$replacement""""
    }
}

internal fun rollbackCommittedFont(
    bundleDir: File,
    stagedRel: String,
    finalRel: String,
    backupFile: File?
): Boolean {
    val stagedFile = resolveBundleChildSafe(bundleDir, stagedRel)
    val finalFile = resolveBundleChildSafe(bundleDir, finalRel)
    var keepBackup = false
    val restored = runCatching {
        if (stagedFile == null || finalFile == null || !finalFile.exists()) return@runCatching false
        stagedFile.parentFile?.mkdirs()
        if (stagedFile.exists()) stagedFile.delete()
        val movedBack = finalFile.renameTo(stagedFile) || run {
            finalFile.copyTo(stagedFile, overwrite = true)
            finalFile.delete()
            true
        }
        if (!movedBack) return@runCatching false
        if (backupFile != null && backupFile.exists()) {
            val restoredBackup = if (backupFile.isFile) {
                if (finalFile.exists()) finalFile.delete()
                backupFile.renameTo(finalFile) || runCatching {
                    backupFile.copyTo(finalFile, overwrite = true)
                    backupFile.delete()
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (!restoredBackup) {
                keepBackup = true
                runCatching {
                    if (!stagedFile.renameTo(finalFile)) {
                        stagedFile.copyTo(finalFile, overwrite = true)
                        stagedFile.delete()
                    }
                }
                return@runCatching false
            }
        }
        true
    }.getOrDefault(false)
    if (!restored && !keepBackup && backupFile != null && (finalFile == null || finalFile.exists())) {
        runCatching { if (backupFile.exists()) backupFile.delete() }
    }
    return restored
}

private data class StagedFontCommitBatch(
    val committedPairs: List<Pair<String, String>> = emptyList(),
    val alreadyCommittedPairs: List<Pair<String, String>> = emptyList(),
    val unreferencedStaged: List<String> = emptyList(),
    val failedCommits: List<Pair<String, String>> = emptyList(),
    val backupFiles: MutableMap<Pair<String, String>, File> = mutableMapOf()
) {
    val rewriteTargets: List<Pair<String, String>>
        get() = committedPairs + alreadyCommittedPairs
}

private suspend fun commitStagedFontsWithBackup(
    bundleDir: File,
    stagedSnapshot: List<Pair<String, String>>,
    referencedFonts: Set<String>
): StagedFontCommitBatch {
    if (stagedSnapshot.isEmpty()) return StagedFontCommitBatch()
    val toCommit = mutableListOf<Pair<String, String>>()
    val unreferencedStaged = mutableListOf<String>()
    for (pair in stagedSnapshot) {
        if (pair.first in referencedFonts) toCommit.add(pair) else unreferencedStaged.add(pair.first)
    }
    if (toCommit.isEmpty()) {
        return StagedFontCommitBatch(unreferencedStaged = unreferencedStaged)
    }
    val committedPairs = mutableListOf<Pair<String, String>>()
    val alreadyCommittedPairs = mutableListOf<Pair<String, String>>()
    val failedCommits = mutableListOf<Pair<String, String>>()
    val backupFiles = mutableMapOf<Pair<String, String>, File>()
    withContext(NonCancellable + Dispatchers.IO) {
        for (pair in toCommit) {
            val stagedFile = resolveBundleChildSafe(bundleDir, pair.first)
            val finalFile = resolveBundleChildSafe(bundleDir, pair.second)
            if (stagedFile == null || finalFile == null) {
                failedCommits.add(pair)
                continue
            }
            if (!stagedFile.exists()) {
                if (finalFile.exists()) {
                    alreadyCommittedPairs.add(pair)
                } else {
                    failedCommits.add(pair)
                }
                continue
            }
            var backupReady = true
            if (finalFile.exists()) {
                val backup = runCatching {
                    val bak = File(finalFile.parentFile, ".bak_${System.nanoTime()}_${finalFile.name}")
                    finalFile.copyTo(bak, overwrite = true)
                    bak
                }.getOrNull()
                if (backup != null) {
                    backupFiles[pair] = backup
                } else {
                    backupReady = false
                }
            }
            if (backupReady && QuickStyleBaker.commitStagedFont(bundleDir, pair.first, pair.second)) {
                committedPairs.add(pair)
            } else {
                backupFiles.remove(pair)?.let { bak ->
                    runCatching { if (bak.exists()) bak.delete() }
                }
                failedCommits.add(pair)
            }
        }
    }
    return StagedFontCommitBatch(
        committedPairs = committedPairs,
        alreadyCommittedPairs = alreadyCommittedPairs,
        unreferencedStaged = unreferencedStaged,
        failedCommits = failedCommits,
        backupFiles = backupFiles
    )
}

private suspend fun rollbackStagedFontBatch(
    bundleDir: File,
    batch: StagedFontCommitBatch
): List<Pair<String, String>> {
    if (batch.committedPairs.isEmpty() && batch.alreadyCommittedPairs.isEmpty()) {
        if (batch.backupFiles.isNotEmpty()) {
            withContext(NonCancellable + Dispatchers.IO) {
                batch.backupFiles.values.forEach { bak -> runCatching { if (bak.exists()) bak.delete() } }
            }
        }
        return emptyList()
    }
    val irreversiblyCommitted = mutableListOf<Pair<String, String>>()
    withContext(NonCancellable + Dispatchers.IO) {
        for (pair in batch.committedPairs.asReversed()) {
            val rolledBack = rollbackCommittedFont(
                bundleDir = bundleDir,
                stagedRel = pair.first,
                finalRel = pair.second,
                backupFile = batch.backupFiles.remove(pair)
            )
            val finalExists = resolveBundleChildSafe(bundleDir, pair.second)?.exists() == true
            if (!rolledBack && finalExists) {
                irreversiblyCommitted.add(pair)
            }
        }
        for (pair in batch.alreadyCommittedPairs) {
            if (resolveBundleChildSafe(bundleDir, pair.second)?.exists() == true) {
                irreversiblyCommitted.add(pair)
            }
        }
        batch.backupFiles.values.forEach { bak -> runCatching { if (bak.exists()) bak.delete() } }
    }
    return irreversiblyCommitted
}

private enum class UnifiedStudioTab(val label: String) {
    STYLE("Style"),
    MOVE("Move"),
    LAYERS("Layers"),
    TAP("Tap")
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
    effectiveRevealSystemWallpaper: Boolean = false,
    onFetchSystemWallpaperFile: (suspend () -> File?)? = null,
    wallpaperRefreshKey: Int = 0,
    filePickerBackend: AetherFilePickerBackend? = null,
    onDirtyChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()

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

    var initializedFromStore by remember(bundle.id) { mutableStateOf(cachedConfig != null) }
    var migrationChecked by remember(bundle.id) { mutableStateOf(false) }
    var migratedFromLegacy by remember(bundle.id) { mutableStateOf(false) }
    val pendingStagedFonts = remember(bundle.id) { mutableStateListOf<Pair<String, String>>() }

    var activeTab by remember(bundle.id) { mutableStateOf(UnifiedStudioTab.STYLE) }
    var activeTool by remember(bundle.id) { mutableStateOf(IllustratorTool.SELECT) }
    var inspectorDetent by remember(bundle.id) { mutableStateOf(InspectorDetent.HALF) }
    var showVectorInsertSheet by remember(bundle.id) { mutableStateOf(false) }
    var imagePickTarget by remember(bundle.id) { mutableStateOf(ImagePickTarget.SELECTED_IMAGE_LAYER) }
    var weatherCity by remember { mutableStateOf(WeatherStateStore.readCached(context).city) }
    var calendarGranted by remember { mutableStateOf(CalendarStateReader.hasPermission(context)) }
    var selectedPinSlot by remember(bundle.id) { mutableStateOf(recommendedSlot) }
    var displayName by remember(bundle.id, bundle.name) { mutableStateOf(bundle.name) }
    var customGlobalFontName by remember(bundle.id) { mutableStateOf<String?>(null) }
    var customTapAppLabel by remember(bundle.id) { mutableStateOf<String?>(null) }

    var showOverflowSheet by remember { mutableStateOf(false) }
    var showRenameSheet by remember { mutableStateOf(false) }
    var showAppPickerSheet by remember { mutableStateOf(false) }
    var showUriPickerSheet by remember { mutableStateOf(false) }
    var activeFontPickTarget by remember { mutableStateOf<FontPickTarget?>(null) }
    var showJsonEditor by remember { mutableStateOf(false) }
    var jsonDraft by remember(bundle.id) { mutableStateOf("") }
    var jsonBaseline by remember(bundle.id) { mutableStateOf("") }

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

    LaunchedEffect(bundle.id, configOrNull) {
        if (configOrNull != null && !initializedFromStore) {
            initializedFromStore = true
        }
    }

    // Safe auto-migration: flatten any legacy Quick Style override into the in-memory draft ONLY.
    // Disk preset.json and legacy style_override.json / DataStore entry remain untouched until Save.
    LaunchedEffect(bundle.id, initializedFromStore, migrationChecked) {
        if (!initializedFromStore || migrationChecked) return@LaunchedEffect
        val loadedPreset = preset ?: run {
            migrationChecked = true
            return@LaunchedEffect
        }
        migrationChecked = true
        if (!savedOverride.isDefault()) {
            val targetAspect = (selectedPinSlot.defaultWidthDp.toFloat() / selectedPinSlot.defaultHeightDp.toFloat())
                .coerceIn(0.45f, 4.2f)
            val bundleDir = File(bundle.bundleDirPath)
            val migrated = withContext(Dispatchers.IO) {
                QuickStyleBaker.migrateLegacyOverrideToPreset(
                    preset = loadedPreset,
                    override = savedOverride,
                    bundleDir = bundleDir,
                    targetAspect = targetAspect,
                    stageCustomFont = true
                )
            }
            if (migrated.stagedFontRelPath != null && migrated.stagedFontFinalRelPath != null) {
                pendingStagedFonts.add(migrated.stagedFontRelPath to migrated.stagedFontFinalRelPath)
            }
            if (savedOverride.fontPreset == WidgetFontPreset.CUSTOM) {
                if (migrated.bakedCustomFont && !savedOverride.customFontName.isNullOrBlank()) {
                    customGlobalFontName = savedOverride.customFontName
                } else if (!migrated.bakedCustomFont) {
                    onBanner(
                        "Legacy custom font file missing · re-import in Style before saving",
                        AetherBannerTone.ERROR
                    )
                }
            }
            if (!savedOverride.customTapLabel.isNullOrBlank()) {
                customTapAppLabel = savedOverride.customTapLabel
            }
            builderState.syncFromExternal(migrated.preset, resetDirty = false)
            migratedFromLegacy = true
            renderTick++
        }
    }

    DisposableEffect(bundle.id) {
        val bundleDir = File(bundle.bundleDirPath)
        onDispose {
            val leftover = pendingStagedFonts.toList()
            pendingStagedFonts.clear()
            if (leftover.isNotEmpty()) {
                CoroutineScope(Dispatchers.IO).launch {
                    leftover.forEach { (stagedRel, _) ->
                        QuickStyleBaker.deleteStagedFont(bundleDir, stagedRel)
                    }
                }
            }
        }
    }

    val hasUnsavedChanges = builderState.isDirty || migratedFromLegacy

    var showDiscardStudio by remember(bundle.id) { mutableStateOf(false) }
    var showDiscardJson by remember(bundle.id) { mutableStateOf(false) }
    var showDeleteWidgetConfirm by remember(bundle.id) { mutableStateOf(false) }
    val jsonDirty = showJsonEditor && jsonDraft != jsonBaseline
    val isDirty = hasUnsavedChanges || jsonDirty
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }
    DisposableEffect(Unit) { onDispose { onDirtyChange(false) } }

    val requestClose = {
        if (hasUnsavedChanges) showDiscardStudio = true else onClose()
    }
    val requestCloseJson = {
        if (jsonDraft != jsonBaseline) showDiscardJson = true else showJsonEditor = false
    }

    val openJsonEditor = {
        val raw = repository.readPresetJson(bundle).orEmpty()
        val prettyDisk = runCatching { PresetJson.prettyPrint(raw) }.getOrDefault(raw)
        val source = if (builderState.isDirty) {
            runCatching {
                PresetJson.prettySerializer.encodeToString(WidgetPreset.serializer(), builderState.preset)
            }.getOrDefault(prettyDisk)
        } else {
            prettyDisk
        }
        jsonBaseline = source
        jsonDraft = source
        showOverflowSheet = false
        showJsonEditor = true
    }

    BackHandler(
        enabled = showJsonEditor ||
            activeFontPickTarget != null ||
            showAppPickerSheet ||
            showUriPickerSheet ||
            showRenameSheet ||
            showOverflowSheet
    ) {
        when {
            showJsonEditor -> requestCloseJson()
            activeFontPickTarget != null -> activeFontPickTarget = null
            showAppPickerSheet -> showAppPickerSheet = false
            showUriPickerSheet -> showUriPickerSheet = false
            showRenameSheet -> showRenameSheet = false
            showOverflowSheet -> showOverflowSheet = false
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

    val latestFetchSystemWallpaperFile by rememberUpdatedState(onFetchSystemWallpaperFile)
    val initialBackdrop = remember(activeWallpaperPath, activeWallpaperIsVideo) {
        WallpaperPaletteExtractor.peekCachedBackdrop(activeWallpaperPath, activeWallpaperIsVideo)
    }
    var wallpaperBitmap by remember(activeWallpaperPath, activeWallpaperIsVideo) {
        mutableStateOf(initialBackdrop.second)
    }
    var backdropLoadDone by remember(activeWallpaperPath, activeWallpaperIsVideo) {
        mutableStateOf(initialBackdrop.first)
    }
    LaunchedEffect(activeWallpaperPath, activeWallpaperIsVideo, wallpaperRefreshTick, wallpaperRefreshKey) {
        val loaded = withContext(Dispatchers.IO) {
            val key = WallpaperPaletteExtractor.computeBackdropCacheKey(activeWallpaperPath, activeWallpaperIsVideo)
            val bmp = WallpaperPaletteExtractor.loadBackdropBitmap(
                context = context,
                activeWallpaperPath = activeWallpaperPath,
                activeWallpaperIsVideo = activeWallpaperIsVideo,
                onFetchSystemWallpaperFile = latestFetchSystemWallpaperFile
            )
            if (bmp != null || activeWallpaperPath != null) {
                WallpaperPaletteExtractor.storeCachedBackdrop(key, bmp)
            }
            bmp
        }
        if (wallpaperBitmap !== loaded) {
            wallpaperBitmap = loaded
        }
        if (!backdropLoadDone) {
            backdropLoadDone = true
        }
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
        val fromPreview = if (previewBmp != null && !previewBmp.isRecycled) {
            withContext(Dispatchers.Default) {
                WallpaperPaletteExtractor.extract(
                    context = context,
                    wallpaperBitmap = previewBmp,
                    colorMatrixValues = activeWallpaperColorMatrix,
                    allowSystemColorsFallback = false
                )
            }
        } else {
            null
        }
        val nextPalette = if (fromPreview != null && !fromPreview.isEmpty) {
            Log.d("AetherWpPalette", "Extracted palette from loaded backdrop bitmap (${previewBmp?.width}x${previewBmp?.height})")
            fromPreview
        } else {
            Log.d("AetherWpPalette", "Backdrop bitmap unavailable or empty palette (hasBmp=${previewBmp != null}); falling back to loadPaletteBitmap")
            val sampledBmp = withContext(Dispatchers.IO) {
                WallpaperPaletteExtractor.loadPaletteBitmap(
                    context = context,
                    activeWallpaperPath = activeWallpaperPath,
                    activeWallpaperIsVideo = activeWallpaperIsVideo,
                    onFetchSystemWallpaperFile = latestFetchSystemWallpaperFile
                )
            }
            if (sampledBmp != null && !sampledBmp.isRecycled && wallpaperBitmap == null) {
                wallpaperBitmap = sampledBmp
                val key = withContext(Dispatchers.IO) {
                    WallpaperPaletteExtractor.computeBackdropCacheKey(activeWallpaperPath, activeWallpaperIsVideo)
                }
                WallpaperPaletteExtractor.storeCachedBackdrop(key, sampledBmp)
            }
            try {
                withContext(Dispatchers.Default) {
                    WallpaperPaletteExtractor.extract(
                        context = context,
                        wallpaperBitmap = sampledBmp,
                        colorMatrixValues = activeWallpaperColorMatrix,
                        allowSystemColorsFallback = true
                    )
                }
            } finally {
                if (sampledBmp !== wallpaperBitmap) {
                    sampledBmp?.takeUnless { it.isRecycled }?.recycle()
                }
            }
        }
        wallpaperPalette = nextPalette
    }
    // Fall back to settled FLAG_SHOW_WALLPAPER reveal only when no static backdrop bitmap is decoded.
    val useLiveSystemWallpaper = wallpaperBitmap == null && backdropLoadDone
    LaunchedEffect(useLiveSystemWallpaper) {
        onRevealSystemWallpaperChange(useLiveSystemWallpaper)
    }
    DisposableEffect(Unit) {
        onDispose {
            onRevealSystemWallpaperChange(false)
        }
    }

    val canvasAspect = (
        builderState.preset.canvas.width.coerceAtLeast(1f) /
            builderState.preset.canvas.height.coerceAtLeast(1f)
        ).coerceIn(0.45f, 4.2f)
    var stagePreviewBitmap by remember(bundle.id) {
        mutableStateOf(WidgetCardPreviewCache.peekLatestForBundle(bundle.id)?.bitmap)
    }
    var stageSnapshot by remember(bundle.id) { mutableStateOf<SystemSnapshot?>(null) }
    LaunchedEffect(bundle.id, builderState.preset, config.toggleStates, config.cycleStates, renderTick) {
        val p = builderState.preset
        val (snap, next) = withContext(Dispatchers.Default) {
            val captured = repository.tokenResolver.captureSnapshot(
                toggleStates = config.toggleStates,
                cycleStates = config.cycleStates
            )
            val (targetW, targetH) = computeStudioPreviewDimensions(p.canvas.width, p.canvas.height)
            val bmp = repository.renderer.render(
                preset = p,
                bundleDir = File(bundle.bundleDirPath),
                targetWidthPx = targetW,
                targetHeightPx = targetH,
                toggleStates = config.toggleStates,
                styleOverride = WidgetStyleOverride(),
                fillTargetBounds = false,
                useCachedSnapshot = false,
                snapshotOverride = captured,
                cycleStates = config.cycleStates
            )
            captured to bmp
        }
        stageSnapshot = snap
        stagePreviewBitmap = next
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
                            activeTab = UnifiedStudioTab.STYLE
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

    val applyLayerFontUri: (Uri) -> Unit = { uri ->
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
            val res = repository.stageBundleFontAsset(bundle.id, uri)
            res.onSuccess { (stagedRel, finalRel, fontName) ->
                pendingStagedFonts.add(stagedRel to finalRel)
                customGlobalFontName = fontName
                builderState.replacePresetUndoable(
                    QuickStyleBaker.applyGlobalFont(
                        preset = builderState.preset,
                        fontPreset = WidgetFontPreset.CUSTOM,
                        customFontRelPath = stagedRel
                    )
                )
                onBanner("Applied '$fontName' to all text layers · Save to keep", AetherBannerTone.SUCCESS)
            }.onFailure { err ->
                onBanner(err.message ?: "Failed to import font", AetherBannerTone.ERROR)
            }
        }
    }

    val layerFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) applyLayerFontUri(uri) }

    val globalFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) applyGlobalFontUri(uri) }

    val saveAllPending: suspend (Boolean) -> Boolean = { showBanner ->
        var ok = true
        val bundleDir = File(bundle.bundleDirPath)
        val shouldClearLegacy = migratedFromLegacy || !savedOverride.isDefault()

        val stagedSnapshot = pendingStagedFonts.toList().distinct()
        var presetToSave = builderState.preset
        val activeFonts = QuickStyleBaker.collectReferencedFonts(presetToSave)
        val historyFonts = builderState.collectReferencedFontsInHistory()
        val batch = commitStagedFontsWithBackup(
            bundleDir = bundleDir,
            stagedSnapshot = stagedSnapshot,
            referencedFonts = activeFonts
        )
        if (batch.rewriteTargets.isNotEmpty()) {
            for ((stagedRel, finalRel) in batch.rewriteTargets) {
                presetToSave = QuickStyleBaker.replaceFontPath(presetToSave, stagedRel, finalRel)
            }
        }

        val serialized = runCatching {
            PresetJson.prettySerializer.encodeToString(WidgetPreset.serializer(), presetToSave)
        }.onFailure { err ->
            ok = false
            onBanner(err.message ?: "Failed to serialize widget", AetherBannerTone.ERROR)
        }.getOrNull()

        val res = if (serialized != null) {
            if (shouldClearLegacy) {
                repository.updatePresetAndClearLegacyOverride(bundle.id, serialized)
            } else {
                repository.updateBundlePresetJson(bundle.id, serialized)
            }
        } else {
            Result.failure(IllegalStateException("Serialization failed"))
        }

        if (res.isSuccess) {
            withContext(NonCancellable + Dispatchers.IO) {
                batch.backupFiles.values.forEach { bak -> runCatching { if (bak.exists()) bak.delete() } }
                batch.unreferencedStaged.filter { it !in historyFonts }.forEach {
                    QuickStyleBaker.deleteStagedFont(bundleDir, it)
                }
            }
            for ((stagedRel, finalRel) in batch.rewriteTargets) {
                builderState.replaceFontPathInHistory(stagedRel, finalRel)
            }
            val keepStaged = (batch.failedCommits + stagedSnapshot.filter {
                it.first in batch.unreferencedStaged && it.first in historyFonts
            }).toSet()
            if (stagedSnapshot.isNotEmpty()) {
                val snapshotSet = stagedSnapshot.toSet()
                pendingStagedFonts.removeAll { it in snapshotSet && it !in keepStaged }
            }
            res.onSuccess { (updatedRecord, _) ->
                val saved = repository.loadPreset(updatedRecord) ?: presetToSave
                preset = saved
                displayName = updatedRecord.name
                builderState.markSaved(saved)
                migratedFromLegacy = false
                renderTick++
            }
        } else {
            ok = false
            val irreversiblyCommitted = rollbackStagedFontBatch(bundleDir, batch)
            if (irreversiblyCommitted.isNotEmpty()) {
                pendingStagedFonts.removeAll { it in irreversiblyCommitted }
                for ((stagedRel, finalRel) in irreversiblyCommitted) {
                    builderState.replaceFontPathInHistory(stagedRel, finalRel)
                }
            }
            if (serialized != null) {
                res.exceptionOrNull()?.let { err ->
                    onBanner(err.message ?: "Failed to save widget", AetherBannerTone.ERROR)
                }
            }
        }

        if (ok && showBanner) {
            val msg = if (pinnedCount > 0) "Saved widget & updated pinned" else "Widget saved"
            onBanner(msg, AetherBannerTone.SUCCESS)
        }
        ok
    }

    val runAutoMatch: () -> Unit = {
        haptics.confirm()
        val existingBorder = QuickStyleBaker.detectOuterBorder(builderState.preset)
        val nextPreset = QuickStyleBaker.applyWallpaperPalette(
            preset = builderState.preset,
            surfaceTintHex = wallpaperPalette.surfaceTints.firstOrNull()?.hex,
            accentHex = wallpaperPalette.accents.firstOrNull()?.hex,
            textColorHex = wallpaperPalette.textColors.firstOrNull()?.hex,
            borderColorHex = if (existingBorder != null) wallpaperPalette.borderColors.firstOrNull()?.hex else null
        )
        builderState.replacePresetUndoable(nextPreset)
        val bannerText = when (wallpaperPalette.tone) {
            WallpaperPaletteTone.MONOCHROME -> "Matched monochrome palette"
            WallpaperPaletteTone.NEUTRAL_ACCENT -> "Matched neutral palette with accent"
            WallpaperPaletteTone.COLORFUL -> "Matched palette to active wallpaper"
        }
        onBanner(bannerText, AetherBannerTone.SUCCESS)
    }

    val handlePinWidget: () -> Unit = {
        haptics.confirm()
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (effectiveRevealSystemWallpaper) Color.Transparent else AetherColors.Canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (showJsonEditor) 0f else 1f }
        ) {
            StudioStageSection(
                displayName = displayName,
                hasUnsavedChanges = hasUnsavedChanges,
                selectedPinSlot = selectedPinSlot,
                wallpaperBitmap = wallpaperBitmap,
                activeWallpaperColorMatrix = activeWallpaperColorMatrix,
                useLiveSystemWallpaper = effectiveRevealSystemWallpaper,
                stagePreviewBitmap = stagePreviewBitmap,
                stageSnapshot = stageSnapshot,
                tokenResolver = repository.tokenResolver,
                canvasAspect = canvasAspect,
                builderState = builderState,
                onClose = requestClose,
                onSave = {
                    haptics.confirm()
                    scope.launch { saveAllPending(true) }
                },
                onPin = handlePinWidget,
                onOpenOverflow = { showOverflowSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            val density = LocalDensity.current
            val rawImeBottomPx = WindowInsets.ime.getBottom(density)
            val isModalOverlayOpen = AetherModalSheetState.isAnySheetOpen || showJsonEditor
            var suppressImeAfterModal by remember { mutableStateOf(false) }
            var lastRawImeBottomPx by remember { mutableIntStateOf(0) }
            LaunchedEffect(isModalOverlayOpen, rawImeBottomPx) {
                val grew = rawImeBottomPx > lastRawImeBottomPx
                lastRawImeBottomPx = rawImeBottomPx
                when {
                    isModalOverlayOpen -> suppressImeAfterModal = true
                    rawImeBottomPx == 0 || grew -> suppressImeAfterModal = false
                    suppressImeAfterModal -> {
                        delay(450L)
                        suppressImeAfterModal = false
                    }
                }
            }
            val ignoreStudioIme = isModalOverlayOpen || suppressImeAfterModal
            val isImeVisible = !ignoreStudioIme && rawImeBottomPx > 0
            val studioBottomInsets = if (ignoreStudioIme) {
                WindowInsets.navigationBars
            } else {
                WindowInsets.navigationBars.union(WindowInsets.ime)
            }
            val animatedInspectorHeight by animateDpAsState(
                targetValue = if (isImeVisible) 188.dp else inspectorDetent.heightDp,
                animationSpec = AetherMotion.standardSpring(),
                label = "inspectorDetentHeight"
            )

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
                    .windowInsetsPadding(studioBottomInsets)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isImeVisible) {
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

                // Subtle auto-migration banner (only shown until Save)
                AnimatedVisibility(
                    visible = migratedFromLegacy && hasUnsavedChanges && inspectorDetent != InspectorDetent.PEEK,
                    enter = fadeIn(AetherMotion.standardSpring()),
                    exit = fadeOut(AetherMotion.standardSpring())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AetherColors.SelectionTint)
                            .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            tint = AetherColors.Accent,
                            modifier = Modifier.size(13.dp)
                        )
                        BasicText(
                            text = "Synced legacy Quick Style · Save to apply",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AetherTypography.TabLabel.copy(
                                color = AetherColors.LabelPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }

                // Target Pill + compact action toolbar (keeps Style · Move · Layers full width & crisp on 360–390dp phones)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioTargetPillRow(
                        state = builderState,
                        onClearToWidget = {
                            haptics.tick()
                            builderState.updateMultiSelectMode(false)
                            builderState.selectLayer(null)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    StudioMiniToolbar(
                        canUndo = builderState.canUndo,
                        canRedo = builderState.canRedo,
                        snapEnabled = builderState.snapEnabled,
                        showTouchZones = builderState.showTouchZones,
                        onUndo = {
                            haptics.tick()
                            builderState.undo()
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

                // Full-width unified 4-tab segmented control
                StudioSegmentedBar(
                    tabs = UnifiedStudioTab.entries,
                    selected = activeTab,
                    labelOf = { it.label },
                    onSelect = { next ->
                        activeTab = next
                        if (inspectorDetent == InspectorDetent.PEEK) {
                            inspectorDetent = InspectorDetent.HALF
                        }
                    },
                    compact = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (inspectorDetent != InspectorDetent.PEEK && animatedInspectorHeight > 1.dp) {
                    val selectedKey = builderState.selectedPath?.joinToString(".")
                    val styleScrollState = remember(bundle.id, selectedKey) { ScrollState(0) }
                    val moveScrollState = remember(bundle.id, selectedKey) { ScrollState(0) }
                    val tapScrollState = remember(bundle.id, selectedKey) { ScrollState(0) }
                    val layersScrollState = rememberScrollState()

                    if (activeTab == UnifiedStudioTab.LAYERS) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(animatedInspectorHeight)
                        ) {
                            BuilderLayersTab(
                                state = builderState,
                                scrollState = layersScrollState,
                                stageSnapshot = stageSnapshot,
                                tokenResolver = repository.tokenResolver,
                                onBanner = onBanner,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (layersScrollState.canScrollForward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, AetherColors.SurfaceElevated)
                                            )
                                        )
                                )
                            }
                        }
                    } else {
                        val activeScrollState = when (activeTab) {
                            UnifiedStudioTab.STYLE -> styleScrollState
                            UnifiedStudioTab.MOVE -> moveScrollState
                            UnifiedStudioTab.TAP -> tapScrollState
                            UnifiedStudioTab.LAYERS -> styleScrollState
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(animatedInspectorHeight)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(activeScrollState)
                                    .padding(bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                            when (activeTab) {
                                UnifiedStudioTab.STYLE -> BuilderEditTab(
                                    state = builderState,
                                    isParentScrolling = activeScrollState.isScrollInProgress,
                                    selectedPinSlot = selectedPinSlot,
                                    pinnedCount = pinnedCount,
                                    wallpaperPalette = wallpaperPalette,
                                    customGlobalFontName = customGlobalFontName,
                                    onSelectPinSlot = { selectedPinSlot = it },
                                    onAutoMatch = runAutoMatch,
                                    onPickGlobalFont = {
                                        activeFontPickTarget = FontPickTarget.GLOBAL_OVERRIDE
                                    },
                                    onPickImage = {
                                        imagePickTarget = ImagePickTarget.SELECTED_IMAGE_LAYER
                                        imageAssetPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onPickShapeImage = {
                                        imagePickTarget = ImagePickTarget.SELECTED_SHAPE_FILL
                                        imageAssetPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onPickFont = {
                                        activeFontPickTarget = FontPickTarget.SELECTED_TEXT_LAYER
                                    },
                                    onSplitText = {
                                        val bDir = File(bundle.bundleDirPath)
                                        val snap = stageSnapshot
                                        val p = builderState.preset
                                        builderState.splitSelectedTextIntoGroup(
                                            resolveTypeface = { textLayer ->
                                                repository.renderer.resolveLayerTypeface(bDir, textLayer.font, textLayer.fontWeight)
                                            },
                                            resolvePartText = snap?.let { liveSnap ->
                                                { part ->
                                                    repository.tokenResolver.resolveTemplate(
                                                        template = part,
                                                        snapshot = liveSnap,
                                                        globals = p.globals,
                                                        canvasWidth = p.canvas.width,
                                                        canvasHeight = p.canvas.height
                                                    )
                                                }
                                            }
                                        )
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
                                    onBanner = onBanner
                                )

                                UnifiedStudioTab.MOVE -> BuilderPositionTab(
                                    state = builderState,
                                    isParentScrolling = activeScrollState.isScrollInProgress,
                                    onBanner = onBanner
                                )

                                UnifiedStudioTab.TAP -> StudioTapTab(
                                    state = builderState,
                                    customTapAppLabel = customTapAppLabel,
                                    onOpenGlobalAppPicker = { showAppPickerSheet = true },
                                    onOpenGlobalUriPicker = { showUriPickerSheet = true },
                                    onUseZonesForWholeWidget = {
                                        haptics.confirm()
                                        customTapAppLabel = null
                                        builderState.replacePresetUndoable(
                                            QuickStyleBaker.applyDefaultTapAction(builderState.preset, null)
                                        )
                                        onBanner("Using per-layer touch zones", AetherBannerTone.INFO)
                                    }
                                )

                                UnifiedStudioTab.LAYERS -> Unit
                            }
                            }
                            if (activeScrollState.canScrollForward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, AetherColors.SurfaceElevated)
                                            )
                                        )
                                )
                            }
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
                                    inspectorDetent = if (inspectorDetent == InspectorDetent.PEEK) {
                                        InspectorDetent.HALF
                                    } else {
                                        InspectorDetent.PEEK
                                    }
                                }
                                IllustratorTool.SHAPES -> showVectorInsertSheet = true
                                IllustratorTool.TEXT -> {
                                    builderState.addLayer(BuilderLayerKind.TEXT)
                                    activeTab = UnifiedStudioTab.STYLE
                                    inspectorDetent = InspectorDetent.HALF
                                    activeTool = IllustratorTool.SELECT
                                }
                                IllustratorTool.IMAGE -> {
                                    imagePickTarget = ImagePickTarget.NEW_IMAGE_LAYER
                                    imageAssetPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    activeTool = IllustratorTool.SELECT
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
            hasUnsavedChanges = hasUnsavedChanges,
            onDismiss = { showOverflowSheet = false },
            onOpenJsonEditor = { openJsonEditor() },
            onOpenRename = { showRenameSheet = true },
            onSaveAllPending = { saveAllPending(false) },
            onRequestDelete = { showDeleteWidgetConfirm = true },
            onBanner = onBanner
        )

        StudioAppPickerSheet(
            visible = showAppPickerSheet,
            selectedPackage = (builderState.preset.defaultTapAction as? LaunchAppAction)?.packageName,
            onSelectApp = { pkg, appLabel ->
                showAppPickerSheet = false
                customTapAppLabel = appLabel
                builderState.replacePresetUndoable(
                    QuickStyleBaker.applyDefaultTapAction(builderState.preset, LaunchAppAction(pkg))
                )
                onBanner("On Tap set to $appLabel", AetherBannerTone.SUCCESS)
            },
            onDismiss = { showAppPickerSheet = false }
        )

        val currentGlobalUriAction = builderState.preset.defaultTapAction as? OpenUriAction
        UriShortcutPickerSheet(
            visible = showUriPickerSheet,
            initialUri = currentGlobalUriAction?.uri.orEmpty(),
            initialFallbackUri = currentGlobalUriAction?.fallbackUri,
            onSelectUri = { uri, fallbackUri ->
                showUriPickerSheet = false
                val label = AetherUriCatalog.resolveDisplayLabel(uri)
                builderState.replacePresetUndoable(
                    QuickStyleBaker.applyDefaultTapAction(
                        builderState.preset,
                        OpenUriAction(uri = uri, fallbackUri = fallbackUri)
                    )
                )
                onBanner("On Tap set to $label", AetherBannerTone.SUCCESS)
            },
            onClearUri = {
                showUriPickerSheet = false
                builderState.replacePresetUndoable(
                    QuickStyleBaker.applyDefaultTapAction(builderState.preset, null)
                )
                onBanner("Deep Link removed — using zones", AetherBannerTone.INFO)
            },
            onDismiss = { showUriPickerSheet = false }
        )

        VectorInsertSheet(
            visible = showVectorInsertSheet,
            onPickShape = { shapeKind ->
                builderState.addShapeLayer(shapeKind)
                activeTab = UnifiedStudioTab.STYLE
                inspectorDetent = InspectorDetent.HALF
                activeTool = IllustratorTool.SELECT
            },
            onAddSvg = { pathData, vw, vh ->
                builderState.addPathLayer(pathData, vw, vh)
                activeTab = UnifiedStudioTab.STYLE
                inspectorDetent = InspectorDetent.HALF
                activeTool = IllustratorTool.SELECT
            },
            onPickBlock = { block ->
                builderState.addPresetBlock(block)
                activeTab = UnifiedStudioTab.STYLE
                inspectorDetent = InspectorDetent.HALF
                activeTool = IllustratorTool.SELECT
            },
            onDismiss = {
                showVectorInsertSheet = false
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

        AnimatedVisibility(
            visible = showJsonEditor,
            enter = fadeIn(AetherMotion.standardSpring()),
            exit = fadeOut(AetherMotion.standardSpring())
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Sibling backdrop consumes unconsumed touches so taps never bleed into invisible Studio controls.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    event.changes.forEach { if (!it.isConsumed) it.consume() }
                                }
                            }
                        }
                )
                WidgetJsonEditorOverlay(
                    bundle = bundle,
                    repository = repository,
                    wallpaperBitmap = wallpaperBitmap,
                    useLiveSystemWallpaper = useLiveSystemWallpaper,
                toggleStates = config.toggleStates,
                jsonDraft = jsonDraft,
                jsonBaseline = jsonBaseline,
                onJsonDraftChange = { jsonDraft = it },
                onClose = { requestCloseJson() },
                onCommitJson = { rawJson ->
                    val bundleDir = File(bundle.bundleDirPath)
                    val stagedSnapshot = pendingStagedFonts.toList().distinct()
                    var jsonToSave = rawJson
                    var batch = StagedFontCommitBatch()
                    var encodeError: Throwable? = null
                    if (stagedSnapshot.isNotEmpty()) {
                        val decodedReport = runCatching { PresetJson.decodeWithRepair(rawJson) }.getOrNull()
                        if (decodedReport != null) {
                            val referenced = QuickStyleBaker.collectReferencedFonts(decodedReport.preset)
                            batch = commitStagedFontsWithBackup(
                                bundleDir = bundleDir,
                                stagedSnapshot = stagedSnapshot,
                                referencedFonts = referenced
                            )
                            val rewriteTargets = batch.rewriteTargets
                            if (rewriteTargets.isNotEmpty()) {
                                var textRewritten = rawJson
                                var missedAny = false
                                for ((stagedRel, finalRel) in rewriteTargets) {
                                    val nextText = replaceJsonFontPath(textRewritten, stagedRel, finalRel)
                                    if (nextText == textRewritten) missedAny = true
                                    textRewritten = nextText
                                }
                                if (!missedAny) {
                                    jsonToSave = textRewritten
                                } else {
                                    var rewritten = decodedReport.preset
                                    for ((stagedRel, finalRel) in rewriteTargets) {
                                        rewritten = QuickStyleBaker.replaceFontPath(rewritten, stagedRel, finalRel)
                                    }
                                    val encodedRes = runCatching {
                                        PresetJson.prettySerializer.encodeToString(WidgetPreset.serializer(), rewritten)
                                    }
                                    val encoded = encodedRes.getOrNull()
                                    if (encoded != null) {
                                        jsonToSave = encoded
                                    } else {
                                        encodeError = encodedRes.exceptionOrNull()
                                            ?: IllegalStateException("Failed to serialize JSON after font commit")
                                    }
                                }
                            }
                        }
                    }

                    val shouldClearLegacy = migratedFromLegacy || !savedOverride.isDefault()
                    val res: Result<Pair<WidgetBundleRecord, Int>> = if (encodeError != null) {
                        Result.failure(encodeError)
                    } else if (shouldClearLegacy) {
                        repository.updatePresetAndClearLegacyOverride(bundle.id, jsonToSave)
                    } else {
                        repository.updateBundlePresetJson(bundle.id, jsonToSave)
                    }

                    if (res.isSuccess) {
                        withContext(NonCancellable + Dispatchers.IO) {
                            batch.backupFiles.values.forEach { bak -> runCatching { if (bak.exists()) bak.delete() } }
                            batch.unreferencedStaged.forEach { QuickStyleBaker.deleteStagedFont(bundleDir, it) }
                        }
                        if (stagedSnapshot.isNotEmpty()) {
                            val snapshotSet = stagedSnapshot.toSet()
                            val failedSet = batch.failedCommits.toSet()
                            pendingStagedFonts.removeAll { it in snapshotSet && it !in failedSet }
                        }
                    } else {
                        val irreversiblyCommitted = rollbackStagedFontBatch(bundleDir, batch)
                        if (irreversiblyCommitted.isNotEmpty()) {
                            pendingStagedFonts.removeAll { it in irreversiblyCommitted }
                            var updatedDraft = jsonDraft
                            for ((stagedRel, finalRel) in irreversiblyCommitted) {
                                updatedDraft = replaceJsonFontPath(updatedDraft, stagedRel, finalRel)
                                builderState.replaceFontPathInHistory(stagedRel, finalRel)
                            }
                            if (updatedDraft != jsonDraft) {
                                jsonDraft = updatedDraft
                            }
                        }
                    }
                    res
                },
                onSaved = { updatedRecord, skippedCount ->
                    val loaded = repository.loadPreset(updatedRecord)
                    preset = loaded
                    if (loaded != null) {
                        builderState.syncFromExternal(loaded, resetDirty = true)
                    }
                    migratedFromLegacy = false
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
        }

        DiscardChangesDialog(
            visible = showDiscardStudio,
            onKeepEditing = { showDiscardStudio = false },
            onDiscard = {
                showDiscardStudio = false
                onClose()
            }
        )
        DiscardChangesDialog(
            visible = showDiscardJson,
            onKeepEditing = { showDiscardJson = false },
            onDiscard = {
                showDiscardJson = false
                showJsonEditor = false
            }
        )
        ConfirmDestructiveDialog(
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

        WidgetFontLibrarySheet(
            visible = activeFontPickTarget != null,
            backend = filePickerBackend,
            onFileSelected = { uri ->
                when (activeFontPickTarget) {
                    FontPickTarget.SELECTED_TEXT_LAYER -> applyLayerFontUri(uri)
                    FontPickTarget.GLOBAL_OVERRIDE -> applyGlobalFontUri(uri)
                    null -> Unit
                }
            },
            onOpenSystemPicker = {
                when (activeFontPickTarget) {
                    FontPickTarget.SELECTED_TEXT_LAYER -> layerFontPicker.launch(arrayOf("*/*"))
                    FontPickTarget.GLOBAL_OVERRIDE -> globalFontPicker.launch(arrayOf("*/*"))
                    null -> Unit
                }
            },
            onError = { msg -> onBanner(msg, AetherBannerTone.ERROR) },
            onDismiss = { activeFontPickTarget = null }
        )
    }
}

@Composable
private fun StudioTargetPillRow(
    state: WidgetBuilderState,
    onClearToWidget: () -> Unit,
    modifier: Modifier = Modifier
) {
    val target = state.activeTransformTarget
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        when (target) {
            TransformTarget.AllContent -> {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, CircleShape)
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(AetherColors.Accent)
                    )
                    BasicText(
                        text = "Widget (All)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.TabLabel.copy(
                            color = AetherColors.LabelPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            is TransformTarget.Single -> {
                val layer = LayerTransformEngine.getLayerAtPath(state.preset, target.path)
                val name = if (layer != null) {
                    state.layerDisplayName(layer, target.path.last())
                } else {
                    "Layer"
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(CircleShape)
                        .background(AetherColors.SelectionTint)
                        .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.5f), CircleShape)
                        .tactileClick(pressedScale = 0.96f, onClick = onClearToWidget)
                        .padding(start = 11.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    BasicText(
                        text = name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.TabLabel.copy(
                            color = AetherColors.LabelPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    AetherIcon(
                        imageVector = Icons.Rounded.Close,
                        tint = AetherColors.Accent,
                        contentDescription = "Back to Widget (All)",
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            is TransformTarget.Multi -> {
                val count = target.paths.size
                Row(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(CircleShape)
                        .background(AetherColors.SelectionTint)
                        .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.5f), CircleShape)
                        .tactileClick(pressedScale = 0.96f, onClick = onClearToWidget)
                        .padding(start = 11.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    BasicText(
                        text = "$count layers",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.TabLabel.copy(
                            color = AetherColors.LabelPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    AetherIcon(
                        imageVector = Icons.Rounded.Close,
                        tint = AetherColors.Accent,
                        contentDescription = "Clear selection",
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioStageSection(
    displayName: String,
    hasUnsavedChanges: Boolean,
    selectedPinSlot: WidgetSlot,
    wallpaperBitmap: Bitmap?,
    activeWallpaperColorMatrix: FloatArray?,
    useLiveSystemWallpaper: Boolean,
    stagePreviewBitmap: Bitmap?,
    stageSnapshot: SystemSnapshot?,
    tokenResolver: TokenResolver,
    canvasAspect: Float,
    builderState: WidgetBuilderState,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onPin: () -> Unit,
    onOpenOverflow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAetherHaptics()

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
            val availW = maxWidth.value.coerceAtLeast(1f)
            val availH = maxHeight.value.coerceAtLeast(1f)
            val fitW = if (availW / availH > canvasAspect) {
                (availH * canvasAspect).dp
            } else {
                availW.dp
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(builderState) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (zoom != 1f || builderState.canvasZoom > 1.02f) {
                                val nextZoom = (builderState.canvasZoom * zoom).coerceIn(0.5f, 4.0f)
                                builderState.canvasZoom = nextZoom
                                if (nextZoom <= 1.01f && zoom < 1f) {
                                    builderState.canvasPanX = 0f
                                    builderState.canvasPanY = 0f
                                } else {
                                    val maxPanX = max(size.width * 0.5f * (nextZoom - 0.5f), 240f)
                                    val maxPanY = max(size.height * 0.5f * (nextZoom - 0.5f), 240f)
                                    builderState.canvasPanX = (builderState.canvasPanX + pan.x).coerceIn(-maxPanX, maxPanX)
                                    builderState.canvasPanY = (builderState.canvasPanY + pan.y).coerceIn(-maxPanY, maxPanY)
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(fitW)
                        .aspectRatio(canvasAspect)
                        .graphicsLayer {
                            scaleX = builderState.canvasZoom
                            scaleY = builderState.canvasZoom
                            translationX = builderState.canvasPanX
                            translationY = builderState.canvasPanY
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = stagePreviewBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = displayName,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    BuilderCanvasOverlay(
                        state = builderState,
                        stageSnapshot = stageSnapshot,
                        tokenResolver = tokenResolver,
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
                            style = AetherTypography.MonoSmall.copy(
                                color = if (zoomPct == 100) AetherColors.LabelSecondary else AetherColors.Accent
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
        }

        // Top Header: [←] · [Widget Name] · [Save | Pin] · [...]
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
                contentDescription = "Back",
                onClick = onClose
            )

            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 10.dp)
                    .clip(CircleShape)
                    .background(AetherColors.OverlayPill)
                    .border(0.5.dp, AetherColors.Outline, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                BasicText(
                    text = displayName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.Caption.copy(
                        color = AetherColors.LabelPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val ctaBg by animateColorAsState(
                    targetValue = AetherColors.Accent,
                    animationSpec = AetherMotion.expressiveEffectsSpring(),
                    label = "studioCtaBg"
                )
                val ctaFg by animateColorAsState(
                    targetValue = AetherColors.OnAccent,
                    animationSpec = AetherMotion.expressiveEffectsSpring(),
                    label = "studioCtaFg"
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .tactileClick(onClick = if (hasUnsavedChanges) onSave else onPin),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(ctaBg)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = if (hasUnsavedChanges) "Save" else "Pin ${selectedPinSlot.label}",
                            maxLines = 1,
                            softWrap = false,
                            style = AetherTypography.Caption.copy(
                                color = ctaFg,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                StudioCircleButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "More options",
                    onClick = onOpenOverflow
                )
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
    hasUnsavedChanges: Boolean,
    onDismiss: () -> Unit,
    onOpenJsonEditor: () -> Unit,
    onOpenRename: () -> Unit,
    onSaveAllPending: suspend () -> Boolean,
    onRequestDelete: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()

    AetherModalSheet(
        visible = visible,
        title = displayName,
        onDismiss = onDismiss
    ) {
        AetherSection {
            AetherActionRow(
                label = "Edit JSON",
                labelColor = AetherColors.LabelPrimary,
                onClick = onOpenJsonEditor
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Copy preset JSON",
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
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Rename",
                labelColor = AetherColors.LabelPrimary,
                onClick = {
                    onDismiss()
                    onOpenRename()
                }
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Duplicate",
                labelColor = AetherColors.LabelPrimary,
                onClick = {
                    onDismiss()
                    haptics.confirm()
                    scope.launch {
                        if (hasUnsavedChanges && !onSaveAllPending()) return@launch
                        val res = repository.duplicateBundle(bundle.id)
                        res.onSuccess { copy ->
                            onBanner("Duplicated '${copy.name}'", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Duplicate failed", AetherBannerTone.ERROR)
                        }
                    }
                }
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Download .aether",
                labelColor = AetherColors.LabelPrimary,
                trailingText = "Downloads",
                onClick = {
                    onDismiss()
                    haptics.tick()
                    scope.launch {
                        if (hasUnsavedChanges && !onSaveAllPending()) return@launch
                        val res = repository.downloadBundleArchive(bundle.id)
                        res.onSuccess { savedPath ->
                            onBanner("Saved to $savedPath", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Download failed", AetherBannerTone.ERROR)
                        }
                    }
                }
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        AetherSection {
            AetherActionRow(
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
        if (visible) renameDraft = initialName
    }

    AetherModalSheet(
        visible = visible,
        title = "Rename widget",
        onDismiss = onDismiss
    ) {
        val submitRename: () -> Unit = {
            val trimmed = renameDraft.trim()
            if (trimmed.isNotEmpty()) {
                onDismiss()
                haptics.confirm()
                scope.launch {
                    val res = repository.renameBundle(bundleId, trimmed)
                    res.onSuccess { updated ->
                        onRenamed(updated.name)
                    }.onFailure { err ->
                        onBanner(err.message ?: "Rename failed", AetherBannerTone.ERROR)
                    }
                }
            }
        }
        OutlinedTextField(
            value = renameDraft,
            onValueChange = { renameDraft = it.take(48) },
            label = { Text("Widget name") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submitRename() }),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        AetherButton(
            label = "Save name",
            style = AetherButtonStyle.FILLED,
            enabled = renameDraft.trim().isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
            onClick = submitRename
        )
    }
}

@Composable
private fun WidgetJsonEditorOverlay(
    bundle: WidgetBundleRecord,
    repository: WidgetRepository,
    wallpaperBitmap: Bitmap?,
    useLiveSystemWallpaper: Boolean,
    toggleStates: Map<String, Boolean>,
    jsonDraft: String,
    jsonBaseline: String,
    onJsonDraftChange: (String) -> Unit,
    onClose: () -> Unit,
    onCommitJson: suspend (String) -> Result<Pair<WidgetBundleRecord, Int>>,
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

    LaunchedEffect(jsonDraft, toggleStates) {
        delay(220L)
        val result = withContext(Dispatchers.Default) {
            runCatching { PresetJson.decodeWithRepair(jsonDraft) }
        }
        result.onSuccess { report ->
            parsedReport = report
            parseError = null
            val rendered = withContext(Dispatchers.Default) {
                val p = report.preset
                val aspect = (p.canvas.width.coerceAtLeast(1f) / p.canvas.height.coerceAtLeast(1f))
                    .coerceIn(0.45f, 4.2f)
                val targetW: Int
                val targetH: Int
                if (aspect >= 1f) {
                    targetW = 760
                    targetH = (760f / aspect).roundToInt().coerceIn(181, 760)
                } else {
                    targetH = 760
                    targetW = (760f * aspect).roundToInt().coerceIn(342, 760)
                }
                repository.renderer.render(
                    preset = p,
                    bundleDir = File(bundle.bundleDirPath),
                    targetWidthPx = targetW,
                    targetHeightPx = targetH,
                    toggleStates = toggleStates,
                    styleOverride = WidgetStyleOverride(),
                    fillTargetBounds = false,
                    useCachedSnapshot = true
                )
            }
            liveBitmap = rendered
        }.onFailure { err ->
            parsedReport = null
            parseError = err.message?.substringBefore("\n")?.take(110) ?: "Invalid JSON"
        }
    }

    val canSave = parsedReport != null && !isSaving

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AetherColors.Canvas)
            .imePadding()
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
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                BasicText(
                    text = "Edit JSON",
                    style = AetherTypography.Caption.copy(
                        color = AetherColors.LabelPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(CircleShape)
                    .background(if (canSave) AetherColors.Accent else AetherColors.SurfaceSecondary)
                    .tactileClick(enabled = canSave) {
                        isSaving = true
                        haptics.confirm()
                        scope.launch {
                            val res = onCommitJson(jsonDraft)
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
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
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
                            val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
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
                        color = AetherColors.LabelPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        ConfirmDestructiveDialog(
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
            .heightIn(min = 48.dp)
            .tactileClick(pressedScale = 0.95f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(AetherColors.SurfaceSecondary)
                .border(0.5.dp, AetherColors.Hairline, shape)
                .padding(horizontal = 11.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = label,
                style = AetherTypography.TabLabel.copy(
                    color = AetherColors.LabelPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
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
        Box(modifier = modifier.background(AetherColors.Canvas)) {
            val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                colorFilter = filter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                AetherColors.Canvas.copy(alpha = if (AetherColors.IsDark) 0.58f else 0.80f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    } else if (useLiveSystemWallpaper) {
        Box(modifier = modifier.background(Color.Transparent)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                AetherColors.Canvas.copy(alpha = if (AetherColors.IsDark) 0.52f else 0.78f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    } else {
        Box(
            modifier = modifier.background(
                Brush.verticalGradient(
                    listOf(AetherColors.SurfaceElevated, AetherColors.SurfaceLowest)
                )
            )
        )
    }
}

@Composable
private fun StudioCircleButton(
    icon: ImageVector,
    contentDescription: String? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 12.dp else 20.dp,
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
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(AetherColors.OverlayPill)
                .border(1.dp, AetherColors.Outline.copy(alpha = 0.5f), shape),
            contentAlignment = Alignment.Center
        ) {
            AetherIcon(
                imageVector = icon,
                tint = AetherColors.LabelPrimary,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp)
            )
        }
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
    val barHeight = if (compact) 38.dp else 40.dp
    val pad = if (compact) 3.dp else 4.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(outerRadius))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(outerRadius))
            .padding(pad),
        contentAlignment = Alignment.CenterStart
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
                        .heightIn(min = 44.dp)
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
                            fontSize = if (compact) AetherTypography.TabLabel.fontSize else AetherTypography.Caption.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioMiniToolbar(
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
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        StudioMiniIconButton(
            icon = Icons.AutoMirrored.Rounded.Undo,
            contentDescription = "Undo",
            enabled = canUndo,
            active = false,
            onClick = onUndo
        )
        StudioMiniIconButton(
            icon = Icons.AutoMirrored.Rounded.Redo,
            contentDescription = "Redo",
            enabled = canRedo,
            active = false,
            onClick = onRedo
        )
        StudioMiniIconButton(
            icon = Icons.Rounded.Straighten,
            contentDescription = "Snap",
            enabled = true,
            active = snapEnabled,
            onClick = onToggleSnap
        )
        StudioMiniIconButton(
            icon = Icons.Rounded.TouchApp,
            contentDescription = "Zones",
            enabled = true,
            active = showTouchZones,
            onClick = onToggleZones
        )
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .tactileClick(pressedScale = 0.94f, onClick = onOpenJson),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "JSON",
                    maxLines = 1,
                    style = AetherTypography.TabLabel.copy(
                        color = AetherColors.LabelPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun StudioMiniIconButton(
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
            .size(width = 44.dp, height = 48.dp)
            .tactileClick(enabled = enabled, pressedScale = 0.92f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .border(
                    width = 0.5.dp,
                    color = if (active) Color.Transparent else AetherColors.Hairline,
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            AetherIcon(
                imageVector = icon,
                tint = tint,
                contentDescription = contentDescription,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

private fun computeStudioPreviewDimensions(canvasW: Float, canvasH: Float): Pair<Int, Int> {
    val aspect = (canvasW.coerceAtLeast(1f) / canvasH.coerceAtLeast(1f)).coerceIn(0.45f, 4.2f)
    return if (aspect >= 1f) {
        val w = 1200
        w to (w / aspect).roundToInt().coerceIn(280, 1200)
    } else {
        val h = 1200
        (h * aspect).roundToInt().coerceIn(500, 1200) to h
    }
}
