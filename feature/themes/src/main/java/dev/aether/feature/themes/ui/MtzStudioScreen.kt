package dev.aether.feature.themes.ui

import dev.aether.core.designsystem.components.DiscardChangesDialog
import androidx.compose.ui.unit.IntOffset
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherFilePickerBackend
import dev.aether.core.designsystem.components.AetherFilePickerSheet
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.ExpressiveSlider
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherConnectedButtonGroup
import dev.aether.core.designsystem.components.SelectionCheckBadge
import dev.aether.core.designsystem.components.AetherSwitch
import dev.aether.core.designsystem.components.AetherToggleRow
import dev.aether.core.designsystem.components.ConfirmDestructiveDialog
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.themes.data.ThemeRepository
import dev.aether.feature.themes.model.ThemeEngineConfig
import dev.aether.feature.themes.model.ThemePackage
import dev.aether.feature.themes.studio.AttachableWidgetOption
import dev.aether.feature.themes.studio.BuiltInIconAnimPresets
import dev.aether.feature.themes.studio.FolderBgMode
import dev.aether.feature.themes.studio.IconAnimEdit
import dev.aether.feature.themes.studio.IconAnimEditorState
import dev.aether.feature.themes.studio.IconAnimPreset
import dev.aether.feature.themes.studio.IconAnimPresetStore
import dev.aether.feature.themes.studio.IconAnimState
import dev.aether.feature.themes.studio.MamlIconGenerator
import dev.aether.feature.themes.studio.MtzBundledWallpaperEntry
import dev.aether.feature.themes.studio.MtzIconEntry
import dev.aether.feature.themes.studio.MtzIconThumbCache
import dev.aether.feature.themes.studio.MtzModuleItem
import dev.aether.feature.themes.studio.MtzStudioEngine
import dev.aether.feature.themes.studio.MtzStudioWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private enum class MtzStudioTab(val label: String) {
    ICONS("Icons"),
    MODULES("Modules"),
    INFO("Info")
}

private enum class IconAnimFilter(val label: String) {
    ALL("All"),
    ANIMATED("Animated"),
    STATIC("Static")
}

private sealed interface PendingImageTarget {
    data class ReplaceOrAddIcon(val packageKey: String, val existingEntryPath: String?) : PendingImageTarget
    data class AnimBaseLayer(val entryPath: String, val packageKey: String) : PendingImageTarget
    data class AnimGlyphLayer(val entryPath: String, val packageKey: String) : PendingImageTarget
    data object IconPattern : PendingImageTarget
    data object FolderBackground : PendingImageTarget
    data object PreviewLauncher : PendingImageTarget
    data object HomeWallpaper : PendingImageTarget
    data object LockWallpaper : PendingImageTarget
}

private enum class SpecialAssetTarget {
    ICON_PATTERN,
    ICON_FOLDER
}

private data class GlyphColorPreset(val label: String, val hex: String) {
    val color: Color by lazy { Color(android.graphics.Color.parseColor(hex)) }
}

private val GLYPH_COLOR_PRESETS = listOf(
    GlyphColorPreset("White", "#FFFFFFFF"),
    GlyphColorPreset("Warm Ivory", "#FFE1E0DC"),
    GlyphColorPreset("Ash", "#FFB8B7B2"),
    GlyphColorPreset("Slate", "#FF636368"),
    GlyphColorPreset("Black", "#FF000000")
)

private fun sanitizeStageKey(raw: String): String =
    raw.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "icon" }

private class AppleG2SquircleShape(
    private val radiusRatio: Float,
    private val smoothing: Float
) : Shape {
    private var lastSide: Float = -1f
    private var lastOutline: Outline.Generic? = null

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = minOf(size.width, size.height).coerceAtLeast(1f)
        val cached = lastOutline
        if (cached != null && lastSide == side) return cached
        val built = Outline.Generic(
            MtzStudioEngine.buildAppleG2SquirclePath(side, radiusRatio, smoothing).asComposePath()
        )
        lastSide = side
        lastOutline = built
        return built
    }
}

internal val IconSquirclePreviewShape: Shape = AppleG2SquircleShape(
    radiusRatio = MtzStudioEngine.ICON_SQUIRCLE_RADIUS_RATIO,
    smoothing = MtzStudioEngine.ICON_SQUIRCLE_SMOOTHING
)

private val FolderMaskPreviewShape: Shape = AppleG2SquircleShape(
    radiusRatio = MtzStudioEngine.FOLDER_SQUIRCLE_RADIUS_RATIO,
    smoothing = MtzStudioEngine.FOLDER_SQUIRCLE_SMOOTHING
)

@Composable
fun MtzStudioScreen(
    sourceTheme: ThemePackage?,
    repository: ThemeRepository,
    isShizukuConnected: Boolean,
    onClose: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    onDirtyChange: (Boolean) -> Unit = {},
    onBusyChange: (Boolean) -> Unit = {},
    filePickerBackend: AetherFilePickerBackend? = null,
    availableWidgets: List<AttachableWidgetOption> = emptyList(),
    onExportWidgetsForAttach: (suspend (List<String>, File) -> Result<List<Pair<String, String>>>)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()
    val allThemes by repository.themes.collectAsStateWithLifecycle(initialValue = repository.lastThemes)
    val engineConfig by repository.config.collectAsStateWithLifecycle(initialValue = repository.lastConfig)

    var workspace by remember(sourceTheme?.id) { mutableStateOf<MtzStudioWorkspace?>(null) }
    val updateWorkspace: ((MtzStudioWorkspace) -> MtzStudioWorkspace) -> Unit = { transform ->
        workspace?.let { cur ->
            workspace = transform(cur)
        }
    }
    var loadError by remember(sourceTheme?.id) { mutableStateOf<String?>(null) }
    var hasChanges by remember(sourceTheme?.id) { mutableStateOf(sourceTheme == null) }
    var activeTab by remember(sourceTheme?.id) { mutableStateOf(MtzStudioTab.ICONS) }
    val iconsGridState = rememberLazyGridState()
    // An untouched new pack has nothing to lose, so remember how it started
    var blankWorkspace by remember(sourceTheme?.id) { mutableStateOf<MtzStudioWorkspace?>(null) }
    var showDiscard by remember(sourceTheme?.id) { mutableStateOf(false) }
    var isBuilding by remember { mutableStateOf(false) }
    var buildStatus by remember { mutableStateOf("") }

    val isDirty = hasChanges && workspace != null && workspace != blankWorkspace
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }
    LaunchedEffect(isBuilding) { onBusyChange(isBuilding) }
    DisposableEffect(Unit) {
        onDispose {
            onDirtyChange(false)
            onBusyChange(false)
        }
    }
    val requestClose = {
        if (!isBuilding) {
            if (isDirty) showDiscard = true else onClose()
        }
    }

    var iconQuery by remember { mutableStateOf("") }
    var iconAnimFilter by remember { mutableStateOf(IconAnimFilter.ALL) }
    val animPresetsFile = remember(context) { IconAnimPresetStore.presetsFile(context) }
    var animPresets by remember(animPresetsFile) { mutableStateOf(BuiltInIconAnimPresets.ALL) }
    val animEditorStateFile = remember(context) { IconAnimPresetStore.editorStateFile(context) }
    var animEditorState by remember(animEditorStateFile) {
        mutableStateOf(IconAnimEditorState())
    }
    var animEditorDirty by remember(animEditorStateFile) { mutableStateOf(false) }
    LaunchedEffect(animPresetsFile, animEditorStateFile) {
        val (loadedPresets, loadedState) = withContext(Dispatchers.IO) {
            IconAnimPresetStore.loadAllPresets(animPresetsFile) to
                IconAnimPresetStore.loadEditorState(animEditorStateFile)
        }
        animPresets = loadedPresets
        if (!animEditorDirty && animEditorState.lastPreset == null && loadedState.lastPreset != null) {
            animEditorState = loadedState
        }
    }
    val commitAnimEditorState: (IconAnimPreset?) -> Unit = { preset ->
        val next = IconAnimEditorState(lastPreset = preset)
        animEditorState = next
        animEditorDirty = false
        scope.launch(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            IconAnimPresetStore.saveEditorState(animEditorStateFile, next)
        }
    }
    LaunchedEffect(animEditorState, animEditorDirty) {
        if (!animEditorDirty) return@LaunchedEffect
        delay(150)
        val snapshot = animEditorState
        withContext(Dispatchers.IO) {
            IconAnimPresetStore.saveEditorState(animEditorStateFile, snapshot)
        }
        animEditorDirty = false
    }
    var showBulkAnimSheet by remember { mutableStateOf(false) }
    var rawXmlEditorIconKey by remember { mutableStateOf<String?>(null) }
    var rawXmlInitial by remember { mutableStateOf("") }
    var rawXmlReset by remember { mutableStateOf("") }
    var showUnthemedCard by remember { mutableStateOf(false) }
    var applySquircleOnPick by remember { mutableStateOf(true) }
    var applyPatternSquircleOnPick by remember { mutableStateOf(true) }
    var applyFolderMaskOnPick by remember { mutableStateOf(true) }
    var selectedIconKey by remember { mutableStateOf<String?>(null) }
    var selectedSpecialAsset by remember { mutableStateOf<SpecialAssetTarget?>(null) }
    var specialAssetInlineNotice by remember { mutableStateOf<String?>(null) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showOverflowSheet by remember { mutableStateOf(false) }
    var showMixThemePicker by remember { mutableStateOf(false) }
    var showWidgetAttachPicker by remember { mutableStateOf(false) }
    var selectedAttachWidgetIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isAttachingWidgets by remember { mutableStateOf(false) }
    var showAetherWallpapersSheet by remember { mutableStateOf(false) }
    var showClearWallpapersConfirm by remember { mutableStateOf(false) }
    var replaceWallpaperTargetId by remember { mutableStateOf<String?>(null) }
    var isBusyWallpapers by remember { mutableStateOf(false) }
    var mixTargetTheme by remember { mutableStateOf<ThemePackage?>(null) }
    var mixTargetModules by remember { mutableStateOf<List<MtzModuleItem>>(emptyList()) }
    var isLoadingMixModules by remember { mutableStateOf(false) }
    var mixLoadJob by remember { mutableStateOf<Job?>(null) }
    var rawXmlLoadJob by remember { mutableStateOf<Job?>(null) }

    var pendingImageTarget by remember { mutableStateOf<PendingImageTarget?>(null) }
    var filePickerImageTarget by remember { mutableStateOf<PendingImageTarget?>(null) }
    var imageVersionTick by remember { mutableIntStateOf(0) }

    val workDir = remember(sourceTheme?.id) {
        repository.createStudioWorkDir(sourceTheme?.id ?: "new_pack")
    }

    LaunchedEffect(sourceTheme?.id) {
        MtzIconThumbCache.clear()
        loadError = null
        workspace = null
        if (sourceTheme == null) {
            val blank = MtzStudioEngine.createBlankWorkspace(workDir)
            blankWorkspace = blank
            workspace = blank
            hasChanges = true
        } else {
            val res = MtzStudioEngine.loadWorkspace(sourceTheme, workDir)
            res.onSuccess { ws ->
                workspace = ws
                hasChanges = false
            }.onFailure { err ->
                loadError = err.message ?: "Could not inspect .mtz archive"
            }
        }
    }

    val latestSourceIconsZipRef = remember { arrayOf<File?>(null) }
    latestSourceIconsZipRef[0] = workspace?.sourceIconsZipFile
    DisposableEffect(workDir) {
        onDispose {
            mixLoadJob?.cancel()
            rawXmlLoadJob?.cancel()
            latestSourceIconsZipRef[0]?.let { MtzStudioEngine.releaseZip(it) }
            MtzIconThumbCache.clear()
            repository.scheduleDeleteDir(workDir)
        }
    }

    val handlePickedImageUri: (Uri, PendingImageTarget) -> Unit = { uri, target ->
        val ws = workspace
        if (ws != null) {
            scope.launch {
                val stamp = System.currentTimeMillis()
                when (target) {
                    is PendingImageTarget.ReplaceOrAddIcon -> {
                        val safeKey = sanitizeStageKey(target.packageKey)
                        val outFile = File(ws.workDir, "staged_icon_${safeKey}_$stamp.png")
                        val res = MtzStudioEngine.prepareIconPng(
                            context = context,
                            sourceUri = uri,
                            destFile = outFile,
                            targetSizePx = 512,
                            applySquircleMask = applySquircleOnPick
                        )
                        res.onSuccess { saved ->
                            val latestWs = workspace ?: return@onSuccess
                            val entryPath = target.existingEntryPath ?: "${latestWs.drawableDir}/${target.packageKey}.png"
                            val existingIdx = latestWs.icons.indexOfFirst { it.entryPath == entryPath }
                            val updatedIcons = if (existingIdx >= 0) {
                                latestWs.icons.toMutableList().apply {
                                    val cur = this[existingIdx]
                                    this[existingIdx] = cur.copy(
                                        overrideFilePath = saved.absolutePath,
                                        deleted = false
                                    )
                                }
                            } else {
                                val defaultAnim = if (latestWs.sourceTheme == null) {
                                    IconAnimEdit(
                                        state = IconAnimState.GENERATED,
                                        preset = BuiltInIconAnimPresets.DEFAULT,
                                        layered = false,
                                        canvasSize = BuiltInIconAnimPresets.DEFAULT_CANVAS_SIZE
                                    )
                                } else {
                                    null
                                }
                                (latestWs.icons + MtzIconEntry(
                                    entryPath = entryPath,
                                    packageKey = target.packageKey,
                                    sizeBytes = saved.length(),
                                    overrideFilePath = saved.absolutePath,
                                    deleted = false,
                                    isNew = true,
                                    hasAnimatedConflict = target.packageKey in latestWs.animatedPackages,
                                    removeAnimatedConflict = target.packageKey in latestWs.animatedPackages,
                                    animation = defaultAnim
                                )).sortedBy { it.packageKey.lowercase(Locale.US) }
                            }

                            val hasIconsMod = latestWs.modules.any { it.key == "icons" }
                            val updatedMods = if (hasIconsMod) {
                                latestWs.modules.map { if (it.key == "icons") it.copy(included = true) else it }
                            } else {
                                listOf(
                                    MtzModuleItem(
                                        key = "icons",
                                        displayName = "Icons",
                                        isNestedZip = true,
                                        isFolderPrefix = false,
                                        sizeBytes = saved.length(),
                                        included = true
                                    )
                                ) + latestWs.modules
                            }

                            workspace = latestWs.copy(icons = updatedIcons, modules = updatedMods)
                            hasChanges = true
                            imageVersionTick++
                            haptics.confirm()
                            onBanner("Updated ${target.packageKey}.png (512×512)", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to process icon PNG", AetherBannerTone.ERROR)
                        }
                    }

                    PendingImageTarget.IconPattern -> {
                        val outFile = File(ws.workDir, "staged_pattern_$stamp.png")
                        val res = MtzStudioEngine.prepareIconPng(
                            context = context,
                            sourceUri = uri,
                            destFile = outFile,
                            targetSizePx = 512,
                            applySquircleMask = applyPatternSquircleOnPick
                        )
                        res.onSuccess { saved ->
                            val latestWs = workspace ?: return@onSuccess
                            workspace = latestWs.copy(
                                iconPatternFilePath = saved.absolutePath,
                                iconPatternModified = true
                            )
                            hasChanges = true
                            imageVersionTick++
                            haptics.confirm()
                            onBanner("Updated icon_pattern.png (512×512)", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to update icon pattern", AetherBannerTone.ERROR)
                        }
                    }

                    PendingImageTarget.FolderBackground -> {
                        val outFile = File(ws.workDir, "staged_folder_$stamp.png")
                        val res = MtzStudioEngine.prepareIconPng(
                            context = context,
                            sourceUri = uri,
                            destFile = outFile,
                            targetSizePx = 900,
                            applySquircleMask = applyFolderMaskOnPick,
                            squircleRadiusRatio = MtzStudioEngine.FOLDER_SQUIRCLE_RADIUS_RATIO,
                            squircleSmoothing = MtzStudioEngine.FOLDER_SQUIRCLE_SMOOTHING
                        )
                        res.onSuccess { saved ->
                            val currentWs = workspace ?: return@onSuccess
                            val oldOriginal = currentWs.folderBgOriginalFilePath
                            if (!oldOriginal.isNullOrBlank() && oldOriginal != saved.absolutePath) {
                                val oldFile = File(oldOriginal)
                                if (oldFile.name.startsWith("staged_folder_") && oldFile.parentFile == currentWs.workDir) {
                                    runCatching { oldFile.delete() }
                                }
                            }
                            workspace = currentWs.copy(
                                folderBgFilePath = saved.absolutePath,
                                folderBgModified = true,
                                folderBgMode = FolderBgMode.ORIGINAL,
                                folderBgOriginalFilePath = saved.absolutePath
                            )
                            hasChanges = true
                            imageVersionTick++
                            haptics.confirm()
                            onBanner("Updated all 4 folder slots (900×900)", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to update folder background", AetherBannerTone.ERROR)
                        }
                    }

                    PendingImageTarget.PreviewLauncher -> {
                        val outFile = File(ws.workDir, "staged_preview_$stamp.jpg")
                        val res = MtzStudioEngine.prepareJpegAsset(context, uri, outFile, 1080, 2400)
                        res.onSuccess { saved ->
                            val latestWs = workspace ?: return@onSuccess
                            workspace = latestWs.copy(
                                previewFilePath = saved.absolutePath,
                                previewModified = true,
                                previewCleared = false
                            )
                            hasChanges = true
                            imageVersionTick++
                            onBanner("Updated launcher preview", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to update preview", AetherBannerTone.ERROR)
                        }
                    }

                    PendingImageTarget.HomeWallpaper -> {
                        val outFile = File(ws.workDir, "staged_home_wp_$stamp.jpg")
                        val res = MtzStudioEngine.prepareJpegAsset(context, uri, outFile, 1220, 2712)
                        res.onSuccess { saved ->
                            val latestWs = workspace ?: return@onSuccess
                            val hasWpMod = latestWs.modules.any { it.key == "wallpaper" }
                            val updatedMods = if (hasWpMod) {
                                latestWs.modules.map { if (it.key == "wallpaper") it.copy(included = true) else it }
                            } else {
                                latestWs.modules + MtzModuleItem("wallpaper", "Wallpapers", false, true, saved.length(), true)
                            }
                            workspace = latestWs.copy(
                                homeWallpaperFilePath = saved.absolutePath,
                                homeWallpaperModified = true,
                                homeWallpaperCleared = false,
                                modules = updatedMods
                            )
                            hasChanges = true
                            imageVersionTick++
                            onBanner("Updated home wallpaper", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to update wallpaper", AetherBannerTone.ERROR)
                        }
                    }

                    PendingImageTarget.LockWallpaper -> {
                        val outFile = File(ws.workDir, "staged_lock_wp_$stamp.jpg")
                        val res = MtzStudioEngine.prepareJpegAsset(context, uri, outFile, 1220, 2712)
                        res.onSuccess { saved ->
                            val latestWs = workspace ?: return@onSuccess
                            val hasWpMod = latestWs.modules.any { it.key == "wallpaper" }
                            val updatedMods = if (hasWpMod) {
                                latestWs.modules.map { if (it.key == "wallpaper") it.copy(included = true) else it }
                            } else {
                                latestWs.modules + MtzModuleItem("wallpaper", "Wallpapers", false, true, saved.length(), true)
                            }
                            workspace = latestWs.copy(
                                lockWallpaperFilePath = saved.absolutePath,
                                lockWallpaperModified = true,
                                lockWallpaperCleared = false,
                                modules = updatedMods
                            )
                            hasChanges = true
                            imageVersionTick++
                            onBanner("Updated lock wallpaper", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to update lock wallpaper", AetherBannerTone.ERROR)
                        }
                    }

                    is PendingImageTarget.AnimBaseLayer -> {
                        val safeKey = sanitizeStageKey(target.packageKey)
                        val outFile = File(ws.workDir, "staged_anim_base_${safeKey}_$stamp.png")
                        val res = MtzStudioEngine.prepareIconPng(
                            context = context,
                            sourceUri = uri,
                            destFile = outFile,
                            targetSizePx = 512,
                            applySquircleMask = applySquircleOnPick
                        )
                        res.onSuccess { saved ->
                            val latestWs = workspace ?: return@onSuccess
                            workspace = latestWs.copy(
                                icons = latestWs.icons.map { icon ->
                                    if (icon.entryPath != target.entryPath) icon else {
                                        val curAnim = icon.animation ?: IconAnimEdit()
                                        icon.copy(
                                            animation = curAnim.copy(
                                                state = IconAnimState.GENERATED,
                                                layered = true,
                                                baseFilePath = saved.absolutePath
                                            )
                                        )
                                    }
                                },
                                animModified = true
                            )
                            hasChanges = true
                            imageVersionTick++
                            haptics.confirm()
                            onBanner("Attached base layer (1.png) for ${target.packageKey}", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to prepare base layer", AetherBannerTone.ERROR)
                        }
                    }

                    is PendingImageTarget.AnimGlyphLayer -> {
                        val safeKey = sanitizeStageKey(target.packageKey)
                        val outFile = File(ws.workDir, "staged_anim_glyph_${safeKey}_$stamp.png")
                        val res = MtzStudioEngine.prepareIconPng(
                            context = context,
                            sourceUri = uri,
                            destFile = outFile,
                            targetSizePx = 512,
                            applySquircleMask = false
                        )
                        res.onSuccess { saved ->
                            val latestWs = workspace ?: return@onSuccess
                            workspace = latestWs.copy(
                                icons = latestWs.icons.map { icon ->
                                    if (icon.entryPath != target.entryPath) icon else {
                                        val curAnim = icon.animation ?: IconAnimEdit()
                                        icon.copy(
                                            animation = curAnim.copy(
                                                state = IconAnimState.GENERATED,
                                                layered = true,
                                                glyphFilePath = saved.absolutePath
                                            )
                                        )
                                    }
                                },
                                animModified = true
                            )
                            hasChanges = true
                            imageVersionTick++
                            haptics.confirm()
                            onBanner("Attached glyph layer (2.png) for ${target.packageKey}", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to prepare glyph layer", AetherBannerTone.ERROR)
                        }
                    }
                }
            }
        }
    }

    val galleryImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pendingImageTarget
        pendingImageTarget = null
        if (uri != null && target != null) {
            handlePickedImageUri(uri, target)
        }
    }

    val systemDocumentImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = pendingImageTarget
        pendingImageTarget = null
        if (uri != null && target != null) {
            handlePickedImageUri(uri, target)
        }
    }

    val launchImagePick: (PendingImageTarget) -> Unit = { target ->
        pendingImageTarget = target
        galleryImagePicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchFileImagePick: (PendingImageTarget) -> Unit = { target ->
        if (filePickerBackend != null) {
            filePickerImageTarget = target
        } else {
            pendingImageTarget = target
            systemDocumentImagePicker.launch(arrayOf("image/png", "image/webp", "image/jpeg"))
        }
    }

    val addBundledWallpapersPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val ws = workspace ?: return@rememberLauncherForActivityResult
        scope.launch {
            isBusyWallpapers = true
            var workingEntries = ws.bundledWallpapers
            var added = 0
            var lastErr: String? = null
            for (uri in uris) {
                val res = MtzStudioEngine.importBundledWallpaperFromUri(
                    context = context,
                    uri = uri,
                    workDir = ws.workDir,
                    existingEntries = workingEntries
                )
                res.onSuccess { entry ->
                    workingEntries = workingEntries + entry
                    added++
                }.onFailure { err ->
                    lastErr = err.message ?: "Failed to add wallpaper"
                }
            }
            if (added > 0) {
                val finalEntries = workingEntries
                updateWorkspace { cur ->
                    cur.copy(
                        bundledWallpapers = finalEntries,
                        bundledWallpapersModified = true,
                        modules = MtzStudioEngine.syncBundledWallpapersModule(cur.modules, finalEntries)
                    )
                }
                hasChanges = true
                haptics.confirm()
                val label = if (added == 1) "1 wallpaper" else "$added wallpapers"
                val msg = if (lastErr != null) "Added $label · skipped: $lastErr" else "Added $label to aether_wallpapers/"
                onBanner(msg, if (lastErr != null) AetherBannerTone.INFO else AetherBannerTone.SUCCESS)
            } else if (lastErr != null) {
                onBanner(lastErr!!, AetherBannerTone.ERROR)
            }
            isBusyWallpapers = false
        }
    }

    val replaceBundledWallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetId = replaceWallpaperTargetId
        replaceWallpaperTargetId = null
        if (uri == null || targetId == null) return@rememberLauncherForActivityResult
        val ws = workspace ?: return@rememberLauncherForActivityResult
        val existing = ws.bundledWallpapers.firstOrNull { it.id == targetId && !it.deleted }
            ?: return@rememberLauncherForActivityResult
        scope.launch {
            isBusyWallpapers = true
            val res = MtzStudioEngine.importBundledWallpaperFromUri(
                context = context,
                uri = uri,
                workDir = ws.workDir,
                existingEntries = ws.bundledWallpapers,
                replacingEntry = existing
            )
            res.onSuccess { updated ->
                updateWorkspace { cur ->
                    val nextEntries = cur.bundledWallpapers.map { if (it.id == targetId) updated else it }
                    cur.copy(
                        bundledWallpapers = nextEntries,
                        bundledWallpapersModified = true,
                        modules = MtzStudioEngine.syncBundledWallpapersModule(cur.modules, nextEntries)
                    )
                }
                hasChanges = true
                haptics.confirm()
                onBanner("Replaced with ${updated.fileName}", AetherBannerTone.SUCCESS)
            }.onFailure { err ->
                onBanner(err.message ?: "Failed to replace wallpaper", AetherBannerTone.ERROR)
            }
            isBusyWallpapers = false
        }
    }

    fun executeBuildAndSave(saveAsNew: Boolean, applyAfterSave: Boolean, exportOnly: Boolean) {
        val ws = workspace ?: return
        if (isBuilding) return
        scope.launch {
            isBuilding = true
            buildStatus = "Packing .mtz…"
            val tempTarget = File(ws.workDir, "export_${System.currentTimeMillis()}.mtz")
            val buildRes = MtzStudioEngine.buildMtzArchive(ws, tempTarget) { status ->
                buildStatus = status
            }
            buildRes.onFailure { err ->
                runCatching { tempTarget.delete() }
                isBuilding = false
                onBanner(err.message ?: "Failed to build .mtz", AetherBannerTone.ERROR)
                return@launch
            }

            if (exportOnly) {
                buildStatus = "Saving to Downloads/Aether…"
                val dlRes = repository.downloadMtzFile(tempTarget, ws.metadata.title)
                runCatching { tempTarget.delete() }
                isBuilding = false
                dlRes.onSuccess { path ->
                    haptics.confirm()
                    onBanner("Exported to $path", AetherBannerTone.SUCCESS)
                }.onFailure { err ->
                    onBanner(err.message ?: "Export failed", AetherBannerTone.ERROR)
                }
                return@launch
            }

            buildStatus = "Updating Themes library…"
            val saveRes = repository.saveStudioMtz(
                sourceThemeId = ws.sourceTheme?.id,
                builtFile = tempTarget,
                titleHint = ws.metadata.title,
                saveAsNew = saveAsNew
            )
            runCatching { tempTarget.delete() }
            saveRes.onSuccess { savedPkg ->
                hasChanges = false
                haptics.confirm()
                if (applyAfterSave && isShizukuConnected) {
                    buildStatus = "Staging '${savedPkg.title}' to HyperOS…"
                    val stageRes = repository.stagingEngine.stageTheme(savedPkg, engineConfig)
                    isBuilding = false
                    onBanner(
                        stageRes.message,
                        if (stageRes.isSuccess) AetherBannerTone.SUCCESS else AetherBannerTone.ERROR
                    )
                    if (stageRes.isSuccess) onClose()
                } else {
                    isBuilding = false
                    val actionWord = if (saveAsNew || ws.sourceTheme == null) "Saved new .mtz" else "Saved"
                    onBanner("$actionWord '${savedPkg.title}'", AetherBannerTone.SUCCESS)
                    onClose()
                }
            }.onFailure { err ->
                isBuilding = false
                onBanner(err.message ?: "Failed to save .mtz", AetherBannerTone.ERROR)
            }
        }
    }

    BackHandler(
        enabled = isBuilding ||
            filePickerImageTarget != null ||
            showDiscard ||
            rawXmlEditorIconKey != null ||
            showBulkAnimSheet ||
            showOverflowSheet ||
            showWidgetAttachPicker ||
            mixTargetTheme != null ||
            showMixThemePicker ||
            selectedSpecialAsset != null ||
            selectedIconKey != null ||
            showAppPicker
    ) {
        when {
            isBuilding -> Unit
            filePickerImageTarget != null -> filePickerImageTarget = null
            showDiscard -> showDiscard = false
            rawXmlEditorIconKey != null -> rawXmlEditorIconKey = null
            showBulkAnimSheet -> showBulkAnimSheet = false
            showOverflowSheet -> showOverflowSheet = false
            showWidgetAttachPicker -> if (!isAttachingWidgets) showWidgetAttachPicker = false
            mixTargetTheme != null -> {
                mixLoadJob?.cancel()
                mixLoadJob = null
                isLoadingMixModules = false
                mixTargetTheme = null
                mixTargetModules = emptyList()
            }
            showMixThemePicker -> {
                mixLoadJob?.cancel()
                mixLoadJob = null
                isLoadingMixModules = false
                showMixThemePicker = false
            }
            selectedSpecialAsset != null -> selectedSpecialAsset = null
            selectedIconKey != null -> selectedIconKey = null
            showAppPicker -> showAppPicker = false
        }
    }

    val ws = workspace

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AetherColors.Canvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MtzStudioIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = { if (!isBuilding) requestClose() }
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicText(
                        text = ws?.metadata?.title?.ifBlank { "MTZ Studio" } ?: "MTZ Studio",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.NavTitle,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isDirty) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(AetherColors.Accent)
                        )
                    }
                }

                MtzStudioIconButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "More options",
                    onClick = { if (!isBuilding) showOverflowSheet = true }
                )

                if (ws != null && isDirty) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .tactileClick(enabled = !isBuilding) {
                                executeBuildAndSave(
                                    saveAsNew = ws.sourceTheme == null,
                                    applyAfterSave = false,
                                    exportOnly = false
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(AetherColors.Accent)
                                .padding(horizontal = 15.dp),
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
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
            ) {
                MtzStudioSegmentedBar(
                    tabs = MtzStudioTab.entries,
                    selected = activeTab,
                    onSelect = { activeTab = it }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    loadError != null -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BasicText(
                                text = "Could not open .mtz",
                                style = AetherTypography.NavTitle
                            )
                            BasicText(
                                text = loadError.orEmpty(),
                                style = AetherTypography.Caption,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }

                    ws == null -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                            BasicText(
                                text = if (sourceTheme == null) "Preparing workspace…" else "Inspecting .mtz structure…",
                                style = AetherTypography.Caption
                            )
                        }
                    }

                    else -> {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                fadeIn(AetherMotion.tabFadeIn()) togetherWith fadeOut(AetherMotion.tabFadeOut())
                            },
                            label = "mtzTabContent"
                        ) { tab ->
                            when (tab) {
                                MtzStudioTab.ICONS -> MtzIconsTab(
                                    workspace = ws,
                                    gridState = iconsGridState,
                                    query = iconQuery,
                                    onQueryChange = { iconQuery = it },
                                    animFilter = iconAnimFilter,
                                    onAnimFilterChange = { iconAnimFilter = it },
                                    onOpenBulkMotion = { showBulkAnimSheet = true },
                                    showUnthemedCard = showUnthemedCard,
                                    onToggleUnthemedCard = { showUnthemedCard = !showUnthemedCard },
                                    imageVersionTick = imageVersionTick,
                                    onAddIconClick = { showAppPicker = true },
                                    onIconClick = { selectedIconKey = it.entryPath },
                                    onReplacePattern = { selectedSpecialAsset = SpecialAssetTarget.ICON_PATTERN },
                                    onReplaceFolder = { selectedSpecialAsset = SpecialAssetTarget.ICON_FOLDER },
                                    onTransformChange = { nextCfg ->
                                        updateWorkspace { cur ->
                                            cur.copy(transformConfig = nextCfg.copy(isModified = true))
                                        }
                                        hasChanges = true
                                    }
                                )

                                MtzStudioTab.MODULES -> MtzModulesTab(
                                    workspace = ws,
                                    canMixFromLibrary = allThemes.any { it.id != ws.sourceTheme?.id },
                                    canAttachWidgets = availableWidgets.isNotEmpty() && onExportWidgetsForAttach != null,
                                    onToggleModule = { modKey, included ->
                                        updateWorkspace { cur ->
                                            cur.copy(
                                                modules = cur.modules.map {
                                                    if (it.key == modKey) it.copy(included = included) else it
                                                }
                                            )
                                        }
                                        hasChanges = true
                                    },
                                    onOpenMixPicker = { showMixThemePicker = true },
                                    onOpenWidgetAttachPicker = {
                                        selectedAttachWidgetIds = emptySet()
                                        showWidgetAttachPicker = true
                                    },
                                    onOpenWallpapersSheet = { showAetherWallpapersSheet = true }
                                )

                                MtzStudioTab.INFO -> MtzInfoTab(
                                    workspace = ws,
                                    imageVersionTick = imageVersionTick,
                                    onMetadataChange = { nextMeta ->
                                        updateWorkspace { cur -> cur.copy(metadata = nextMeta) }
                                        hasChanges = true
                                    },
                                    onReplacePreview = { launchImagePick(PendingImageTarget.PreviewLauncher) },
                                    onClearPreview = {
                                        updateWorkspace { cur ->
                                            cur.copy(
                                                previewFilePath = null,
                                                previewModified = true,
                                                previewCleared = true
                                            )
                                        }
                                        hasChanges = true
                                        onBanner("Launcher preview removed", AetherBannerTone.INFO)
                                    },
                                    onReplaceHomeWp = { launchImagePick(PendingImageTarget.HomeWallpaper) },
                                    onReplaceLockWp = { launchImagePick(PendingImageTarget.LockWallpaper) },
                                    onMatchLockToHome = {
                                        val homePath = workspace?.homeWallpaperFilePath
                                        if (!homePath.isNullOrBlank()) {
                                            updateWorkspace { cur ->
                                                cur.copy(
                                                    lockWallpaperFilePath = homePath,
                                                    lockWallpaperModified = true,
                                                    lockWallpaperCleared = false
                                                )
                                            }
                                            hasChanges = true
                                            imageVersionTick++
                                            onBanner("Lock wallpaper matched to Home", AetherBannerTone.INFO)
                                        }
                                    },
                                    onClearWallpapers = {
                                        updateWorkspace { cur ->
                                            cur.copy(
                                                homeWallpaperFilePath = null,
                                                homeWallpaperModified = true,
                                                homeWallpaperCleared = true,
                                                lockWallpaperFilePath = null,
                                                lockWallpaperModified = true,
                                                lockWallpaperCleared = true
                                            )
                                        }
                                        hasChanges = true
                                        onBanner("Bundled wallpapers removed", AetherBannerTone.INFO)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (ws != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = AetherColors.SurfaceElevated,
                    border = BorderStroke(0.5.dp, AetherColors.Hairline),
                    shadowElevation = 14.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val primaryLabel = when {
                            isShizukuConnected -> if (ws.sourceTheme == null) "Save & apply pack" else "Save & apply theme"
                            ws.sourceTheme == null -> "Save pack to library"
                            else -> "Save changes"
                        }
                        AetherButton(
                            label = primaryLabel,
                            containerColor = AetherColors.Accent,
                            contentColor = AetherColors.OnAccent,
                            enabled = !isBuilding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            onClick = {
                                executeBuildAndSave(
                                    saveAsNew = ws.sourceTheme == null,
                                    applyAfterSave = isShizukuConnected,
                                    exportOnly = false
                                )
                            }
                        )

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(AetherColors.SurfaceTertiary)
                                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Export .mtz"
                                }
                                .tactileClick(enabled = !isBuilding) {
                                    executeBuildAndSave(
                                        saveAsNew = false,
                                        applyAfterSave = false,
                                        exportOnly = true
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            AetherIcon(
                                imageVector = Icons.Rounded.Download,
                                tint = AetherColors.LabelPrimary,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        val selectedIcon = ws?.icons?.firstOrNull { it.entryPath == selectedIconKey }
        var lastSelectedIcon by remember(sourceTheme?.id) { mutableStateOf<MtzIconEntry?>(null) }
        if (selectedIcon != null) {
            lastSelectedIcon = selectedIcon
        }
        val displayIcon = selectedIcon ?: lastSelectedIcon
        if (ws != null && displayIcon != null) {
            MtzIconEditorSheet(
                visible = selectedIcon != null,
                sourceIconsZip = ws.sourceIconsZipFile,
                icon = displayIcon,
                presets = animPresets,
                applySquircle = applySquircleOnPick,
                onApplySquircleChange = { applySquircleOnPick = it },
                onToggleUpdateVariants = { enabled ->
                    updateWorkspace { cur ->
                        cur.copy(
                            icons = cur.icons.map {
                                if (it.entryPath == displayIcon.entryPath) it.copy(updateRelatedActivities = enabled) else it
                            }
                        )
                    }
                    hasChanges = true
                },
                onToggleRemoveAnimated = { enabled ->
                    updateWorkspace { cur ->
                        cur.copy(
                            icons = cur.icons.map {
                                if (it.entryPath == displayIcon.entryPath) it.copy(removeAnimatedConflict = enabled) else it
                            }
                        )
                    }
                    hasChanges = true
                },
                onUpdateAnimation = { nextEdit ->
                    updateWorkspace { cur ->
                        cur.copy(
                            icons = cur.icons.map {
                                if (it.entryPath == displayIcon.entryPath) it.copy(animation = nextEdit) else it
                            },
                            animModified = true
                        )
                    }
                    hasChanges = true
                },
                onSaveCustomPreset = { custom ->
                    scope.launch {
                        val updated = withContext(Dispatchers.IO) {
                            IconAnimPresetStore.saveCustomPreset(animPresetsFile, custom)
                        }
                        animPresets = updated
                        haptics.confirm()
                        onBanner("Saved preset \"${custom.name}\"", AetherBannerTone.SUCCESS)
                    }
                },
                onDeleteCustomPreset = { custom ->
                    scope.launch {
                        val updated = withContext(Dispatchers.IO) {
                            IconAnimPresetStore.deleteCustomPreset(animPresetsFile, custom.id)
                        }
                        animPresets = updated
                        if (animEditorState.lastPreset?.id == custom.id) {
                            commitAnimEditorState(BuiltInIconAnimPresets.DEFAULT)
                        }
                        onBanner("Deleted preset \"${custom.name}\"", AetherBannerTone.INFO)
                    }
                },
                onPickBaseLayer = {
                    val path = displayIcon.entryPath
                    val pkg = displayIcon.packageKey
                    selectedIconKey = null
                    launchFileImagePick(PendingImageTarget.AnimBaseLayer(path, pkg))
                },
                onPickGlyphLayer = {
                    val path = displayIcon.entryPath
                    val pkg = displayIcon.packageKey
                    selectedIconKey = null
                    launchFileImagePick(PendingImageTarget.AnimGlyphLayer(path, pkg))
                },
                onOpenRawXml = { curAnim ->
                    val targetIcon = displayIcon
                    val currentWsDir = ws.workDir
                    val sourceZip = ws.sourceIconsZipFile
                    val generated = MamlIconGenerator.generateManifest(curAnim.preset, curAnim.layered, curAnim.canvasSize)
                    selectedIconKey = null
                    rawXmlLoadJob?.cancel()
                    rawXmlLoadJob = scope.launch {
                        val existing = if (curAnim.state == IconAnimState.RAW_XML && !curAnim.customManifestXml.isNullOrBlank()) {
                            curAnim.customManifestXml
                        } else if (curAnim.state == IconAnimState.EXISTING) {
                            MtzStudioEngine.loadExistingAnimManifest(sourceZip, targetIcon.packageKey, curAnim.sourcePackageDir)
                        } else {
                            null
                        }
                        if (workspace?.workDir == currentWsDir) {
                            rawXmlInitial = existing ?: generated
                            rawXmlReset = generated
                            rawXmlEditorIconKey = targetIcon.entryPath
                        }
                    }
                },
                onReplacePng = {
                    val pkg = displayIcon.packageKey
                    val path = displayIcon.entryPath
                    selectedIconKey = null
                    launchImagePick(PendingImageTarget.ReplaceOrAddIcon(pkg, path))
                },
                onReplaceFromFiles = {
                    val pkg = displayIcon.packageKey
                    val path = displayIcon.entryPath
                    selectedIconKey = null
                    launchFileImagePick(PendingImageTarget.ReplaceOrAddIcon(pkg, path))
                },
                onDownloadPng = {
                    val targetIcon = displayIcon
                    val themeTitle = ws.metadata.title
                    val sourceZip = ws.sourceIconsZipFile
                    selectedIconKey = null
                    scope.launch {
                        val res = repository.downloadPngToDownloads(
                            themeTitle = themeTitle,
                            fileName = "${targetIcon.packageKey}.png"
                        ) { output ->
                            MtzStudioEngine.copyIconEntryToStream(sourceZip, targetIcon, output)
                        }
                        res.onSuccess { savedPath ->
                            haptics.confirm()
                            onBanner("Saved to $savedPath", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Download failed", AetherBannerTone.ERROR)
                        }
                    }
                },
                onDeleteIcon = {
                    updateWorkspace { cur ->
                        cur.copy(
                            icons = cur.icons.map {
                                if (it.entryPath == displayIcon.entryPath) it.copy(deleted = true) else it
                            }
                        )
                    }
                    hasChanges = true
                    selectedIconKey = null
                    onBanner("Marked ${displayIcon.packageKey}.png for removal", AetherBannerTone.INFO)
                },
                onDismiss = { selectedIconKey = null }
            )
        }

        if (ws != null) {
            val iconSummary = remember(ws.icons) {
                val active = ws.icons.filterNot { it.deleted }
                val animCount = active.count { it.animation?.isActive == true }
                val sample = active.firstOrNull { it.animation?.layered == true } ?: active.firstOrNull()
                Triple(active.size, animCount, sample)
            }
            val animatedCount = iconSummary.second
            val staticCount = iconSummary.first - animatedCount
            val sampleIcon = iconSummary.third
            val sampleLayered = sampleIcon?.animation?.layered == true
            var sampleThumb by remember(ws.sourceIconsZipFile, sampleIcon?.entryPath, sampleIcon?.overrideFilePath) {
                mutableStateOf<Bitmap?>(sampleIcon?.let { MtzStudioEngine.peekIconThumb(ws.sourceIconsZipFile, it) })
            }
            var sampleBaseBmp by remember(ws.sourceIconsZipFile, sampleIcon?.entryPath, sampleIcon?.animation?.baseFilePath) {
                mutableStateOf<Bitmap?>(
                    sampleIcon?.takeIf { sampleLayered }?.let {
                        MtzStudioEngine.peekAnimLayerThumb(
                            sourceIconsZipFile = ws.sourceIconsZipFile,
                            packageKey = it.packageKey,
                            layerFileName = "1.png",
                            overridePath = it.animation?.baseFilePath,
                            sourceDir = it.animation?.sourcePackageDir
                        )
                    }
                )
            }
            var sampleGlyphBmp by remember(ws.sourceIconsZipFile, sampleIcon?.entryPath, sampleIcon?.animation?.glyphFilePath) {
                mutableStateOf<Bitmap?>(
                    sampleIcon?.takeIf { sampleLayered }?.let {
                        MtzStudioEngine.peekAnimLayerThumb(
                            sourceIconsZipFile = ws.sourceIconsZipFile,
                            packageKey = it.packageKey,
                            layerFileName = "2.png",
                            overridePath = it.animation?.glyphFilePath,
                            sourceDir = it.animation?.sourcePackageDir
                        )
                    }
                )
            }
            LaunchedEffect(showBulkAnimSheet, ws.sourceIconsZipFile, sampleIcon?.entryPath, sampleIcon?.overrideFilePath, sampleIcon?.animation?.baseFilePath, sampleIcon?.animation?.glyphFilePath, sampleLayered) {
                if (showBulkAnimSheet && sampleIcon != null) {
                    val curWsDir = ws.workDir
                    val loadedThumb = MtzStudioEngine.loadIconThumb(ws.sourceIconsZipFile, sampleIcon, 256)
                    if (workspace?.workDir == curWsDir) {
                        sampleThumb = loadedThumb
                    }
                    if (sampleLayered) {
                        val loadedBase = MtzStudioEngine.loadAnimLayerThumb(
                            sourceIconsZipFile = ws.sourceIconsZipFile,
                            packageKey = sampleIcon.packageKey,
                            layerFileName = "1.png",
                            overridePath = sampleIcon.animation?.baseFilePath,
                            sourceDir = sampleIcon.animation?.sourcePackageDir
                        )
                        val loadedGlyph = MtzStudioEngine.loadAnimLayerThumb(
                            sourceIconsZipFile = ws.sourceIconsZipFile,
                            packageKey = sampleIcon.packageKey,
                            layerFileName = "2.png",
                            overridePath = sampleIcon.animation?.glyphFilePath,
                            sourceDir = sampleIcon.animation?.sourcePackageDir
                        )
                        if (workspace?.workDir == curWsDir) {
                            sampleBaseBmp = loadedBase
                            sampleGlyphBmp = loadedGlyph
                        }
                    } else {
                        sampleBaseBmp = null
                        sampleGlyphBmp = null
                    }
                }
            }

            IconAnimBulkSheet(
                visible = showBulkAnimSheet,
                presets = animPresets,
                sampleIconBitmap = sampleThumb,
                baseBitmap = sampleBaseBmp,
                glyphBitmap = sampleGlyphBmp,
                layered = sampleLayered,
                animatedCount = animatedCount,
                staticCount = staticCount,
                initialDraftPreset = animEditorState.lastPreset,
                onEditorStateChange = { preset ->
                    animEditorState = IconAnimEditorState(lastPreset = preset)
                    animEditorDirty = true
                },
                onCommitEditorState = { preset ->
                    commitAnimEditorState(preset)
                },
                onSaveCustomPreset = { custom ->
                    scope.launch {
                        val updated = withContext(Dispatchers.IO) {
                            IconAnimPresetStore.saveCustomPreset(animPresetsFile, custom)
                        }
                        animPresets = updated
                        haptics.confirm()
                        onBanner("Saved preset \"${custom.name}\"", AetherBannerTone.SUCCESS)
                    }
                },
                onDeleteCustomPreset = { custom ->
                    scope.launch {
                        val updated = withContext(Dispatchers.IO) {
                            IconAnimPresetStore.deleteCustomPreset(animPresetsFile, custom.id)
                        }
                        animPresets = updated
                        if (animEditorState.lastPreset?.id == custom.id) {
                            commitAnimEditorState(BuiltInIconAnimPresets.DEFAULT)
                        }
                        onBanner("Deleted preset \"${custom.name}\"", AetherBannerTone.INFO)
                    }
                },
                onApplyToStatic = { preset ->
                    var count = 0
                    updateWorkspace { cur ->
                        cur.copy(
                            icons = cur.icons.map { icon ->
                                if (icon.deleted || icon.animation?.isActive == true) icon else {
                                    count++
                                    icon.copy(
                                        animation = IconAnimEdit(
                                            state = IconAnimState.GENERATED,
                                            preset = preset,
                                            layered = false,
                                            canvasSize = BuiltInIconAnimPresets.DEFAULT_CANVAS_SIZE
                                        )
                                    )
                                }
                            },
                            animModified = true
                        )
                    }
                    hasChanges = true
                    haptics.confirm()
                    onBanner("Applied \"${preset.name}\" to $count static icon(s)", AetherBannerTone.SUCCESS)
                },
                onApplyToAll = { preset ->
                    var count = 0
                    updateWorkspace { cur ->
                        cur.copy(
                            icons = cur.icons.map { icon ->
                                if (icon.deleted) icon else {
                                    count++
                                    val prev = icon.animation
                                    icon.copy(
                                        animation = IconAnimEdit(
                                            state = IconAnimState.GENERATED,
                                            preset = preset,
                                            layered = prev?.layered == true,
                                            baseFilePath = prev?.baseFilePath,
                                            glyphFilePath = prev?.glyphFilePath,
                                            sourcePackageDir = prev?.sourcePackageDir,
                                            canvasSize = BuiltInIconAnimPresets.DEFAULT_CANVAS_SIZE
                                        )
                                    )
                                }
                            },
                            animModified = true
                        )
                    }
                    hasChanges = true
                    haptics.confirm()
                    onBanner("Applied \"${preset.name}\" to $count icon(s)", AetherBannerTone.SUCCESS)
                },
                onRemoveAll = {
                    updateWorkspace { cur ->
                        cur.copy(
                            icons = cur.icons.map { icon ->
                                val curAnim = icon.animation
                                if (curAnim == null || !curAnim.isActive) icon else icon.copy(animation = curAnim.copy(state = IconAnimState.REMOVED))
                            },
                            animModified = true
                        )
                    }
                    hasChanges = true
                    onBanner("Removed all icon animations", AetherBannerTone.INFO)
                },
                onDismiss = { showBulkAnimSheet = false }
            )

            val xmlTargetIcon = ws.icons.firstOrNull { it.entryPath == rawXmlEditorIconKey }
            MamlRawXmlEditorSheet(
                visible = xmlTargetIcon != null,
                title = "${xmlTargetIcon?.packageKey?.substringAfterLast('.').orEmpty()} · manifest.xml",
                initialXml = rawXmlInitial,
                resetXml = rawXmlReset,
                onSaveXml = { nextXml ->
                    val target = xmlTargetIcon ?: return@MamlRawXmlEditorSheet
                    val prev = target.animation ?: IconAnimEdit()
                    updateWorkspace { cur ->
                        cur.copy(
                            icons = cur.icons.map { icon ->
                                if (icon.entryPath != target.entryPath) icon else icon.copy(
                                    animation = prev.copy(
                                        state = IconAnimState.RAW_XML,
                                        customManifestXml = nextXml
                                    )
                                )
                            },
                            animModified = true
                        )
                    }
                    hasChanges = true
                    haptics.confirm()
                    onBanner("Updated manifest.xml for ${target.packageKey}", AetherBannerTone.SUCCESS)
                },
                onDismiss = { rawXmlEditorIconKey = null }
            )
        }

        val activeSpecialAsset = selectedSpecialAsset
        var lastSpecialAsset by remember(sourceTheme?.id) { mutableStateOf<SpecialAssetTarget?>(null) }
        if (activeSpecialAsset != null) {
            lastSpecialAsset = activeSpecialAsset
        }
        val displaySpecialAsset = activeSpecialAsset ?: lastSpecialAsset
        if (ws != null && displaySpecialAsset != null) {
            val isPattern = displaySpecialAsset == SpecialAssetTarget.ICON_PATTERN
            val assetTitle = if (isPattern) "Unthemed Base" else "Folder BG (×4)"
            val assetFileName = if (isPattern) "icon_pattern.png" else "icon_folder.png"
            val folderMode = ws.folderBgMode
            val assetFilePath = if (isPattern) ws.iconPatternFilePath else ws.folderBgFilePath
            val assetSubtitle = when {
                !isPattern && folderMode == FolderBgMode.TRANSPARENT -> "900×900 transparent PNG · 4 slots"
                !isPattern && folderMode == FolderBgMode.NATIVE -> "Removed from .mtz · HyperOS system folder"
                assetFilePath.isNullOrBlank() -> if (isPattern) "Not set in this .mtz" else "Not set · tap Replace to add a PNG"
                isPattern -> "512×512 PNG · unthemed mask base"
                else -> "900×900 PNG · synced to 4 folder slots"
            }
            MtzSpecialAssetSheet(
                visible = activeSpecialAsset != null,
                title = assetTitle,
                fileName = assetFileName,
                subtitle = assetSubtitle,
                filePath = assetFilePath,
                placeholderIcon = if (isPattern) Icons.Rounded.Layers else Icons.Rounded.Folder,
                previewShape = if (isPattern) IconSquirclePreviewShape else FolderMaskPreviewShape,
                imageVersionTick = imageVersionTick,
                folderBgMode = if (isPattern) null else folderMode,
                inlineNotice = if (isPattern) null else specialAssetInlineNotice,
                onFolderBgModeChange = if (isPattern) null else { nextMode ->
                    scope.launch {
                        val currentWs = workspace ?: return@launch
                        when (nextMode) {
                            FolderBgMode.ORIGINAL -> {
                                val origPath = currentWs.folderBgOriginalFilePath
                                    ?.takeIf { File(it).isFile }
                                val isBackToInitial =
                                    currentWs.initialFolderBgMode == FolderBgMode.ORIGINAL &&
                                        origPath == currentWs.initialFolderBgFilePath
                                val nextModified = origPath != null && !isBackToInitial
                                workspace = currentWs.copy(
                                    folderBgFilePath = origPath,
                                    folderBgModified = nextModified,
                                    folderBgMode = FolderBgMode.ORIGINAL
                                )
                                specialAssetInlineNotice = if (origPath == null) {
                                    "No original folder PNG in this .mtz — pick one below to add it."
                                } else {
                                    null
                                }
                                hasChanges = hasChanges || nextModified
                                imageVersionTick++
                                haptics.confirm()
                            }

                            FolderBgMode.TRANSPARENT -> {
                                val transparentFile = File(currentWs.workDir, "staged_transparent_folder.png")
                                val res = MtzStudioEngine.createTransparentFolderPng(transparentFile)
                                res.onSuccess { saved ->
                                    val latestWs = workspace ?: return@onSuccess
                                    val isBackToInitial = latestWs.initialFolderBgMode == FolderBgMode.TRANSPARENT
                                    workspace = latestWs.copy(
                                        folderBgFilePath = saved.absolutePath,
                                        folderBgModified = !isBackToInitial,
                                        folderBgMode = FolderBgMode.TRANSPARENT
                                    )
                                    specialAssetInlineNotice = null
                                    hasChanges = hasChanges || !isBackToInitial
                                    imageVersionTick++
                                    haptics.confirm()
                                }.onFailure { err ->
                                    specialAssetInlineNotice = err.message ?: "Failed to create transparent folder PNG"
                                }
                            }

                            FolderBgMode.NATIVE -> {
                                val isBackToInitial = currentWs.initialFolderBgMode == FolderBgMode.NATIVE
                                workspace = currentWs.copy(
                                    folderBgFilePath = null,
                                    folderBgModified = !isBackToInitial,
                                    folderBgMode = FolderBgMode.NATIVE
                                )
                                specialAssetInlineNotice = null
                                hasChanges = hasChanges || !isBackToInitial
                                imageVersionTick++
                                haptics.confirm()
                            }
                        }
                    }
                },
                maskLabel = if (isPattern) "Apply Squircle Mask on Replace" else "Apply Folder Mask on Replace",
                applyMask = if (isPattern) applyPatternSquircleOnPick else applyFolderMaskOnPick,
                onApplyMaskChange = { enabled ->
                    if (isPattern) {
                        applyPatternSquircleOnPick = enabled
                    } else {
                        applyFolderMaskOnPick = enabled
                    }
                },
                onReplacePng = {
                    selectedSpecialAsset = null
                    specialAssetInlineNotice = null
                    launchImagePick(
                        if (isPattern) PendingImageTarget.IconPattern else PendingImageTarget.FolderBackground
                    )
                },
                onReplaceFromFiles = {
                    selectedSpecialAsset = null
                    specialAssetInlineNotice = null
                    launchFileImagePick(
                        if (isPattern) PendingImageTarget.IconPattern else PendingImageTarget.FolderBackground
                    )
                },
                onDownloadPng = {
                    val path = assetFilePath ?: return@MtzSpecialAssetSheet
                    val themeTitle = ws.metadata.title
                    selectedSpecialAsset = null
                    specialAssetInlineNotice = null
                    scope.launch {
                        val file = File(path)
                        val res = repository.downloadPngToDownloads(
                            themeTitle = themeTitle,
                            fileName = assetFileName
                        ) { output ->
                            require(file.isFile && file.length() > 0L) { "$assetFileName not found" }
                            file.inputStream().use { input ->
                                input.copyTo(output, bufferSize = 32 * 1024)
                            }
                        }
                        res.onSuccess { savedPath ->
                            haptics.confirm()
                            onBanner("Saved to $savedPath", AetherBannerTone.SUCCESS)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Download failed", AetherBannerTone.ERROR)
                        }
                    }
                },
                onDismiss = {
                    selectedSpecialAsset = null
                    specialAssetInlineNotice = null
                }
            )
        }

        val activeFilePickerTarget = filePickerImageTarget
        AetherFilePickerSheet(
            visible = activeFilePickerTarget != null,
            title = "Choose Image File",
            allowedExtensions = setOf("png", "webp", "jpg", "jpeg"),
            backend = filePickerBackend,
            onFileSelected = { uri ->
                val target = filePickerImageTarget
                filePickerImageTarget = null
                if (target != null) handlePickedImageUri(uri, target)
            },
            onOpenSystemPicker = {
                val target = filePickerImageTarget
                filePickerImageTarget = null
                if (target != null) {
                    pendingImageTarget = target
                    systemDocumentImagePicker.launch(arrayOf("image/png", "image/webp", "image/jpeg"))
                }
            },
            onError = { msg -> onBanner(msg, AetherBannerTone.ERROR) },
            onDismiss = { filePickerImageTarget = null }
        )

        MtzAppPickerSheet(
            visible = showAppPicker,
            themedPackages = remember(ws?.icons) {
                ws?.icons?.filterNot { it.deleted }?.mapTo(hashSetOf()) { it.packageKey }.orEmpty()
            },
            onSelectPackage = { pkg, _ ->
                showAppPicker = false
                val existingPath = ws?.icons?.firstOrNull { it.packageKey == pkg }?.entryPath
                launchImagePick(PendingImageTarget.ReplaceOrAddIcon(pkg, existingPath))
            },
            onDismiss = { showAppPicker = false }
        )

        AetherModalSheet(
            visible = showMixThemePicker || mixTargetTheme != null,
            title = mixTargetTheme?.title ?: "Import Module From…",
            onDismiss = {
                mixLoadJob?.cancel()
                mixLoadJob = null
                isLoadingMixModules = false
                mixTargetTheme = null
                mixTargetModules = emptyList()
                showMixThemePicker = false
            }
        ) {
            val otherThemes = remember(allThemes, ws?.sourceTheme?.id) {
                allThemes.filter { it.id != ws?.sourceTheme?.id }
            }
            AnimatedContent(
                targetState = mixTargetTheme,
                transitionSpec = {
                    (fadeIn(AetherMotion.tabFadeIn()) togetherWith fadeOut(AetherMotion.tabFadeOut())) using null
                },
                label = "mixThemeSheetContent"
            ) { targetTheme ->
                if (targetTheme == null) {
                    if (otherThemes.isEmpty()) {
                        BasicText(
                            text = "Import at least one other .mtz into Aether to mix modules.",
                            style = AetherTypography.Caption,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        AetherSection {
                            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                                itemsIndexed(
                                    items = otherThemes,
                                    key = { _, item -> item.id },
                                    contentType = { _, _ -> "mix_theme_row" }
                                ) { idx, candidate ->
                                    AetherActionRow(
                                        label = candidate.title,
                                        labelColor = AetherColors.LabelPrimary,
                                        trailingText = "${candidate.modules.size} mod",
                                        showChevron = true,
                                        onClick = {
                                            if (mixTargetTheme != null) return@AetherActionRow
                                            mixLoadJob?.cancel()
                                            mixTargetTheme = candidate
                                            mixTargetModules = emptyList()
                                            isLoadingMixModules = true
                                            mixLoadJob = scope.launch {
                                                val mods = MtzStudioEngine.inspectExternalModules(candidate)
                                                if (mixTargetTheme?.id == candidate.id) {
                                                    mixTargetModules = mods
                                                    isLoadingMixModules = false
                                                }
                                            }
                                        }
                                    )
                                    if (idx < otherThemes.lastIndex) {
                                        AetherDivider(startIndent = true)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AetherButton(
                            label = "Back to themes",
                            style = AetherButtonStyle.OUTLINED,
                            compact = true,
                            onClick = {
                                mixLoadJob?.cancel()
                                mixLoadJob = null
                                isLoadingMixModules = false
                                mixTargetTheme = null
                                mixTargetModules = emptyList()
                            }
                        )
                        when {
                            isLoadingMixModules -> {
                                BasicText(
                                    text = "Reading modules…",
                                    style = AetherTypography.Caption,
                                    modifier = Modifier.padding(vertical = 18.dp)
                                )
                            }
                            mixTargetModules.isEmpty() -> {
                                BasicText(
                                    text = "No importable modules found in this .mtz.",
                                    style = AetherTypography.Caption,
                                    modifier = Modifier.padding(vertical = 18.dp)
                                )
                            }
                            else -> {
                                AetherSection(title = "Tap a module to mix in (byte-for-byte)") {
                                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                                        itemsIndexed(
                                            items = mixTargetModules,
                                            key = { _, item -> item.key },
                                            contentType = { _, _ -> "mix_module_row" }
                                        ) { idx, extMod ->
                                            AetherActionRow(
                                                label = extMod.displayName,
                                                labelColor = AetherColors.Accent,
                                                trailingText = MtzStudioEngine.formatBytes(extMod.sizeBytes),
                                                onClick = {
                                                    if (mixTargetTheme?.id != targetTheme.id) return@AetherActionRow
                                                    mixLoadJob?.cancel()
                                                    mixLoadJob = null
                                                    isLoadingMixModules = false
                                                    val isAetherWp = extMod.key.equals("aether_wallpapers", ignoreCase = true)
                                                    val mixedWpEntries = if (isAetherWp && !extMod.externalSourceMtzPath.isNullOrBlank()) {
                                                        MtzStudioEngine.loadBundledWallpapersFromMtz(File(extMod.externalSourceMtzPath))
                                                    } else null
                                                    updateWorkspace { cur ->
                                                        val baseMods = cur.modules.filterNot { it.key == extMod.key } + extMod
                                                        if (mixedWpEntries != null) {
                                                            cur.copy(
                                                                modules = MtzStudioEngine.syncBundledWallpapersModule(
                                                                    baseMods,
                                                                    mixedWpEntries,
                                                                    externalSourceTitle = extMod.externalSourceTitle
                                                                ),
                                                                bundledWallpapers = mixedWpEntries,
                                                                bundledWallpapersModified = false
                                                            )
                                                        } else {
                                                            cur.copy(modules = baseMods)
                                                        }
                                                    }
                                                    hasChanges = true
                                                    mixTargetTheme = null
                                                    mixTargetModules = emptyList()
                                                    showMixThemePicker = false
                                                    haptics.confirm()
                                                    onBanner(
                                                        "Mixed ${extMod.displayName} from '${extMod.externalSourceTitle}'",
                                                        AetherBannerTone.SUCCESS
                                                    )
                                                }
                                            )
                                            if (idx < mixTargetModules.lastIndex) {
                                                AetherDivider(startIndent = true)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AetherModalSheet(
            visible = showWidgetAttachPicker,
            title = "Attach Widgets",
            onDismiss = {
                if (!isAttachingWidgets) showWidgetAttachPicker = false
            }
        ) {
            if (availableWidgets.isEmpty()) {
                BasicText(
                    text = "No widgets in your Aether library yet.",
                    style = AetherTypography.Caption,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                BasicText(
                    text = "Selected widgets merge into aether_widgets/ without affecting Xiaomi theme modules.",
                    style = AetherTypography.Caption,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                AetherSection {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(
                            items = availableWidgets,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "attach_widget_row" }
                        ) { idx, opt ->
                            val isSelected = opt.id in selectedAttachWidgetIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactileClick {
                                        if (!isAttachingWidgets) {
                                            selectedAttachWidgetIds = if (isSelected) {
                                                selectedAttachWidgetIds - opt.id
                                            } else {
                                                selectedAttachWidgetIds + opt.id
                                            }
                                        }
                                    }
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    BasicText(
                                        text = opt.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = AetherTypography.BodyMedium
                                    )
                                    BasicText(
                                        text = opt.subtitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = AetherTypography.Caption
                                    )
                                }
                                SelectionCheckBadge(selected = isSelected)
                            }
                            if (idx < availableWidgets.lastIndex) {
                                AetherDivider(startIndent = true)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                val count = selectedAttachWidgetIds.size
                AetherButton(
                    label = when {
                        isAttachingWidgets -> "Bundling…"
                        count == 0 -> "Select Widgets"
                        count == 1 -> "Attach 1 Widget"
                        else -> "Attach $count Widgets"
                    },
                    containerColor = AetherColors.Accent,
                    contentColor = AetherColors.OnAccent,
                    enabled = count > 0 && !isAttachingWidgets && onExportWidgetsForAttach != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    onClick = {
                        val curWs = workspace ?: return@AetherButton
                        val exportFn = onExportWidgetsForAttach ?: return@AetherButton
                        val chosenIds = selectedAttachWidgetIds.toList()
                        scope.launch {
                            isAttachingWidgets = true
                            val stageDir = File(curWs.workDir, "attached_widgets_${System.currentTimeMillis()}")
                            val res = exportFn(chosenIds, stageDir)
                            isAttachingWidgets = false
                            res.onSuccess { exported ->
                                if (exported.isEmpty()) {
                                    onBanner("No widgets attached", AetherBannerTone.INFO)
                                    return@onSuccess
                                }
                                val latestWs = workspace ?: return@onSuccess
                                val mergedArchives = latestWs.attachedWidgetArchives + exported
                                val addedBytes = exported.sumOf { (_, p) -> File(p).length().coerceAtLeast(0L) }
                                val existingMod = latestWs.modules.firstOrNull { it.key.equals("aether_widgets", ignoreCase = true) }
                                val totalBytes = (existingMod?.sizeBytes ?: 0L) + addedBytes
                                val existingCountHint = existingMod?.subtitleOverride
                                    ?.let { Regex("^(\\d+)\\s+widget").find(it)?.groupValues?.get(1)?.toIntOrNull() }
                                    ?: 0
                                val combinedLabelCount = existingCountHint + exported.size
                                val wLabel = if (combinedLabelCount == 1) "1 widget" else "$combinedLabelCount widgets"
                                val sizeLabel = MtzStudioEngine.formatBytes(totalBytes)
                                val updatedMod = (existingMod ?: MtzModuleItem(
                                    key = "aether_widgets",
                                    displayName = "Aether Widgets",
                                    isNestedZip = false,
                                    isFolderPrefix = true,
                                    sizeBytes = 0L,
                                    included = true,
                                    badgeLabel = "AETHER"
                                )).copy(
                                    sizeBytes = totalBytes,
                                    included = true,
                                    badgeLabel = "AETHER",
                                    subtitleOverride = "$wLabel · $sizeLabel · Aether only"
                                )
                                val updatedModules = latestWs.modules.filterNot {
                                    it.key.equals("aether_widgets", ignoreCase = true)
                                } + updatedMod
                                workspace = latestWs.copy(
                                    modules = updatedModules,
                                    attachedWidgetArchives = mergedArchives
                                )
                                hasChanges = true
                                showWidgetAttachPicker = false
                                selectedAttachWidgetIds = emptySet()
                                haptics.confirm()
                                val msgLabel = if (exported.size == 1) "1 widget" else "${exported.size} widgets"
                                onBanner("Attached $msgLabel to aether_widgets/", AetherBannerTone.SUCCESS)
                            }.onFailure { err ->
                                onBanner(err.message ?: "Failed to attach widgets", AetherBannerTone.ERROR)
                            }
                        }
                    }
                )
            }
        }

        AetherModalSheet(
            visible = showOverflowSheet,
            title = ws?.metadata?.title ?: "MTZ Studio",
            onDismiss = { showOverflowSheet = false }
        ) {
            AetherSection {
                if (ws?.sourceTheme != null) {
                    AetherActionRow(
                        label = "Save over current .mtz",
                        labelColor = AetherColors.Accent,
                        onClick = {
                            showOverflowSheet = false
                            executeBuildAndSave(saveAsNew = false, applyAfterSave = false, exportOnly = false)
                        }
                    )
                    AetherDivider(startIndent = true)
                }
                AetherActionRow(
                    label = "Save as new .mtz in library",
                    labelColor = AetherColors.LabelPrimary,
                    onClick = {
                        showOverflowSheet = false
                        executeBuildAndSave(saveAsNew = true, applyAfterSave = false, exportOnly = false)
                    }
                )
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Export .mtz to Downloads",
                    labelColor = AetherColors.LabelPrimary,
                    trailingText = "Downloads/Aether",
                    onClick = {
                        showOverflowSheet = false
                        executeBuildAndSave(saveAsNew = false, applyAfterSave = false, exportOnly = true)
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = isBuilding,
            enter = fadeIn(AetherMotion.expressiveEffectsSpring()),
            exit = fadeOut(AetherMotion.expressiveEffectsSpring())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AetherColors.Scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = AetherColors.SurfaceSecondary,
                    border = BorderStroke(0.5.dp, AetherColors.Hairline),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BasicText(
                            text = "Building .mtz",
                            style = AetherTypography.NavTitle
                        )
                        BasicText(
                            text = buildStatus.ifBlank { "Writing STORED archive…" },
                            style = AetherTypography.Caption
                        )
                    }
                }
            }
        }

        AetherWallpapersSheet(
            visible = showAetherWallpapersSheet && ws != null,
            workspace = ws,
            isBusy = isBusyWallpapers,
            onDismiss = {
                if (!isBusyWallpapers) showAetherWallpapersSheet = false
            },
            onAdd = {
                if (!isBusyWallpapers) {
                    addBundledWallpapersPicker.launch(arrayOf("image/*", "video/*"))
                }
            },
            onDownloadAll = {
                val activeWs = workspace ?: return@AetherWallpapersSheet
                if (isBusyWallpapers) return@AetherWallpapersSheet
                scope.launch {
                    isBusyWallpapers = true
                    val safeSlug = activeWs.metadata.title
                        .trim()
                        .replace(Regex("[^A-Za-z0-9._-]+"), "_")
                        .trim('_')
                        .ifBlank { "Aether_Theme" }
                    val zipName = "${safeSlug}_aether_wallpapers.zip"
                    val res = repository.downloadAssetToDownloads(
                        themeTitle = activeWs.metadata.title,
                        fileName = zipName,
                        mimeType = "application/zip"
                    ) { out ->
                        MtzStudioEngine.writeBundledWallpapersZip(activeWs, out)
                    }
                    isBusyWallpapers = false
                    res.onSuccess { path ->
                        haptics.confirm()
                        onBanner("Saved $path", AetherBannerTone.SUCCESS)
                    }.onFailure { err ->
                        onBanner(err.message ?: "Download failed", AetherBannerTone.ERROR)
                    }
                }
            },
            onClearAll = {
                if (!isBusyWallpapers) showClearWallpapersConfirm = true
            },
            onDownloadItem = { entry ->
                val activeWs = workspace ?: return@AetherWallpapersSheet
                if (isBusyWallpapers) return@AetherWallpapersSheet
                scope.launch {
                    isBusyWallpapers = true
                    val res = repository.downloadAssetToDownloads(
                        themeTitle = activeWs.metadata.title,
                        fileName = entry.fileName,
                        mimeType = MtzStudioEngine.mimeTypeForWallpaperFileName(entry.fileName)
                    ) { out ->
                        MtzStudioEngine.streamBundledWallpaperTo(activeWs, entry, out)
                    }
                    isBusyWallpapers = false
                    res.onSuccess { path ->
                        haptics.confirm()
                        onBanner("Saved $path", AetherBannerTone.SUCCESS)
                    }.onFailure { err ->
                        onBanner(err.message ?: "Download failed", AetherBannerTone.ERROR)
                    }
                }
            },
            onReplaceItem = { entry ->
                if (!isBusyWallpapers) {
                    replaceWallpaperTargetId = entry.id
                    replaceBundledWallpaperPicker.launch(arrayOf("image/*", "video/*"))
                }
            },
            onDeleteItem = { entry ->
                if (!isBusyWallpapers) {
                    updateWorkspace { cur ->
                        val nextEntries = if (entry.isNew) {
                            cur.bundledWallpapers.filterNot { it.id == entry.id }
                        } else {
                            cur.bundledWallpapers.map {
                                if (it.id == entry.id) it.copy(deleted = true) else it
                            }
                        }
                        cur.copy(
                            bundledWallpapers = nextEntries,
                            bundledWallpapersModified = true,
                            modules = MtzStudioEngine.syncBundledWallpapersModule(cur.modules, nextEntries)
                        )
                    }
                    hasChanges = true
                    haptics.confirm()
                    onBanner("Removed ${entry.fileName} (save .mtz to apply)", AetherBannerTone.INFO)
                }
            }
        )

        ConfirmDestructiveDialog(
            visible = showClearWallpapersConfirm,
            title = "Clear Aether Wallpapers?",
            message = "Removes all bundled photos and live videos from aether_wallpapers/. Native Home/Lock wallpapers stay untouched.",
            confirmLabel = "Clear all",
            icon = Icons.Rounded.DeleteOutline,
            onCancel = { showClearWallpapersConfirm = false },
            onConfirm = {
                showClearWallpapersConfirm = false
                updateWorkspace { cur ->
                    val nextEntries = cur.bundledWallpapers
                        .filterNot { it.isNew }
                        .map { it.copy(deleted = true) }
                    cur.copy(
                        bundledWallpapers = nextEntries,
                        bundledWallpapersModified = true,
                        modules = MtzStudioEngine.syncBundledWallpapersModule(cur.modules, nextEntries)
                    )
                }
                hasChanges = true
                haptics.confirm()
                onBanner("Cleared aether_wallpapers/ (save .mtz to apply)", AetherBannerTone.INFO)
            }
        )

        DiscardChangesDialog(
            visible = showDiscard,
            onKeepEditing = { showDiscard = false },
            onDiscard = {
                showDiscard = false
                onClose()
            }
        )
    }
}

@Composable
private fun MtzIconsTab(
    workspace: MtzStudioWorkspace,
    gridState: LazyGridState,
    query: String,
    onQueryChange: (String) -> Unit,
    animFilter: IconAnimFilter,
    onAnimFilterChange: (IconAnimFilter) -> Unit,
    onOpenBulkMotion: () -> Unit,
    showUnthemedCard: Boolean,
    onToggleUnthemedCard: () -> Unit,
    imageVersionTick: Int,
    onAddIconClick: () -> Unit,
    onIconClick: (MtzIconEntry) -> Unit,
    onReplacePattern: () -> Unit,
    onReplaceFolder: () -> Unit,
    onTransformChange: (dev.aether.feature.themes.studio.MtzTransformConfig) -> Unit
) {
    val nonDeletedIcons = remember(workspace.icons) { workspace.icons.filterNot { it.deleted } }
    val animatedCount = remember(nonDeletedIcons) { nonDeletedIcons.count { it.animation?.isActive == true } }
    val staticCount = nonDeletedIcons.size - animatedCount
    val visibleIcons = remember(nonDeletedIcons, query, animFilter) {
        val q = query.trim()
        nonDeletedIcons.filter { icon ->
            val matchesQuery = q.isEmpty() || icon.packageKey.contains(q, ignoreCase = true)
            val isAnim = icon.animation?.isActive == true
            val matchesAnim = when (animFilter) {
                IconAnimFilter.ALL -> true
                IconAnimFilter.ANIMATED -> isAnim
                IconAnimFilter.STATIC -> !isAnim
            }
            matchesQuery && matchesAnim
        }
    }

    var patternThumb by remember(workspace.iconPatternFilePath) {
        mutableStateOf<Bitmap?>(MtzStudioEngine.peekDiskThumb(workspace.iconPatternFilePath, 144))
    }
    var folderThumb by remember(workspace.folderBgFilePath) {
        mutableStateOf<Bitmap?>(MtzStudioEngine.peekDiskThumb(workspace.folderBgFilePath, 144))
    }
    LaunchedEffect(workspace.iconPatternFilePath, imageVersionTick) {
        val path = workspace.iconPatternFilePath
        patternThumb = if (path.isNullOrBlank()) null else MtzStudioEngine.loadDiskThumb(path, 144)
    }
    LaunchedEffect(workspace.folderBgFilePath, imageVersionTick) {
        val path = workspace.folderBgFilePath
        folderThumb = if (path.isNullOrBlank()) null else MtzStudioEngine.loadDiskThumb(path, 144)
    }

    var customHexDraft by remember(workspace.transformConfig.glyphColorHex) {
        mutableStateOf(workspace.transformConfig.glyphColorHex)
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "icons_search_bar", span = { GridItemSpan(3) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                        .padding(start = 12.dp, end = if (query.isNotEmpty()) 2.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.Search,
                        tint = AetherColors.LabelSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            BasicText(
                                text = "Search ${nonDeletedIcons.size} icons…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.LabelTertiary,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            cursorBrush = SolidColor(AetherColors.Accent),
                            textStyle = AetherTypography.Caption.copy(color = AetherColors.LabelPrimary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Clear search"
                                }
                                .tactileClick { onQueryChange("") },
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

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AetherColors.Accent)
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .tactileClick(pressedScale = 0.95f, onClick = onAddIconClick)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.Add,
                        tint = AetherColors.OnAccent,
                        modifier = Modifier.size(17.dp)
                    )
                    BasicText(
                        text = "Add",
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.OnAccent,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        item(key = "anim_filter_bar", span = { GridItemSpan(3) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconAnimFilter.entries.forEach { mode ->
                        val active = animFilter == mode
                        val label = when (mode) {
                            IconAnimFilter.ALL -> "All (${nonDeletedIcons.size})"
                            IconAnimFilter.ANIMATED -> "Animated ($animatedCount)"
                            IconAnimFilter.STATIC -> "Static ($staticCount)"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) AetherColors.LabelPrimary else AetherColors.SurfaceSecondary)
                                .border(
                                    width = 0.5.dp,
                                    color = if (active) AetherColors.LabelPrimary else AetherColors.Hairline,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .tactileClick(pressedScale = 0.95f) { onAnimFilterChange(mode) }
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = label,
                                maxLines = 1,
                                style = AetherTypography.TabLabel.copy(
                                    color = if (active) AetherColors.SurfaceLowest else AetherColors.LabelPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(AetherColors.SurfaceTertiary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .tactileClick(pressedScale = 0.95f, onClick = onOpenBulkMotion)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        tint = AetherColors.Accent,
                        modifier = Modifier.size(14.dp)
                    )
                    BasicText(
                        text = "Motion",
                        style = AetherTypography.TabLabel.copy(
                            color = AetherColors.LabelPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        item(key = "unthemed_folder_card", span = { GridItemSpan(3) }) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = AetherColors.SurfaceElevated,
                border = BorderStroke(0.5.dp, AetherColors.Hairline)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tactileClick(pressedScale = 0.98f, onClick = onToggleUnthemedCard)
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            BasicText(
                                text = "Unthemed Mask, Folder & Transform",
                                style = AetherTypography.BodyMedium
                            )
                            BasicText(
                                text = "Icon mask · 4 folder slots · ${workspace.transformConfig.scalePercent}% scale",
                                style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary)
                            )
                        }
                        AetherIcon(
                            imageVector = if (showUnthemedCard) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            tint = AetherColors.LabelSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showUnthemedCard,
                        enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                            expandVertically(AetherMotion.expressiveSpatialSpring()),
                        exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                            shrinkVertically(AetherMotion.expressiveSpatialSpring())
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AetherDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SpecialAssetTile(
                                    title = "Unthemed Base",
                                    subtitle = "512×512 PNG",
                                    bitmap = patternThumb,
                                    placeholderIcon = Icons.Rounded.Layers,
                                    previewShape = IconSquirclePreviewShape,
                                    onClick = onReplacePattern,
                                    modifier = Modifier.weight(1f)
                                )
                                SpecialAssetTile(
                                    title = "Folder BG (×4)",
                                    subtitle = when (workspace.folderBgMode) {
                                        FolderBgMode.ORIGINAL -> "900×900 PNG"
                                        FolderBgMode.TRANSPARENT -> "Transparent"
                                        FolderBgMode.NATIVE -> "System"
                                    },
                                    bitmap = folderThumb,
                                    placeholderIcon = Icons.Rounded.Folder,
                                    previewShape = FolderMaskPreviewShape,
                                    folderBgMode = workspace.folderBgMode,
                                    onClick = onReplaceFolder,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            val tCfg = workspace.transformConfig
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                BasicText(
                                    text = "Transform Unthemed Icons",
                                    style = AetherTypography.Caption.copy(color = AetherColors.LabelPrimary)
                                )
                                AetherSwitch(
                                    checked = tCfg.enabled,
                                    onCheckedChange = { onTransformChange(tCfg.copy(enabled = it)) }
                                )
                            }

                            if (tCfg.enabled) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        BasicText(
                                            text = "Unthemed Icon Scale",
                                            style = AetherTypography.Caption
                                        )
                                        BasicText(
                                            text = "${tCfg.scalePercent}%",
                                            style = AetherTypography.Mono.copy(color = AetherColors.Accent)
                                        )
                                    }
                                    ExpressiveSlider(
                                        value = tCfg.scalePercent.toFloat(),
                                        valueRange = 45f..85f,
                                        isParentScrolling = gridState.isScrollInProgress,
                                        allowTapToSeek = false,
                                        hapticDetents = 8,
                                        onValueChange = { v ->
                                            onTransformChange(tCfg.copy(scalePercent = v.roundToInt()))
                                        }
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    BasicText(
                                        text = "Monochrome Glyph Filter",
                                        style = AetherTypography.Caption.copy(color = AetherColors.LabelPrimary)
                                    )
                                    AetherSwitch(
                                        checked = tCfg.monochromeGlyph,
                                        onCheckedChange = { onTransformChange(tCfg.copy(monochromeGlyph = it)) }
                                    )
                                }

                                if (tCfg.monochromeGlyph) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            BasicText(text = "Glyph Tint", style = AetherTypography.Caption)
                                            BasicText(
                                                text = tCfg.glyphColorHex,
                                                style = AetherTypography.Mono.copy(color = AetherColors.LabelSecondary)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            GLYPH_COLOR_PRESETS.forEach { preset ->
                                                val parsed = preset.color
                                                val swatchLum = 0.299f * parsed.red + 0.587f * parsed.green + 0.114f * parsed.blue
                                                val selected = tCfg.glyphColorHex.equals(preset.hex, ignoreCase = true)
                                                val ringColor = when {
                                                    selected -> AetherColors.Accent
                                                    swatchLum < 0.15f -> AetherColors.DarkSwatchRim
                                                    else -> AetherColors.Hairline
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .semantics(mergeDescendants = true) {
                                                            role = Role.RadioButton
                                                            this.selected = selected
                                                            contentDescription = preset.label
                                                        }
                                                        .tactileClick {
                                                            customHexDraft = preset.hex
                                                            onTransformChange(tCfg.copy(glyphColorHex = preset.hex))
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(30.dp)
                                                            .clip(CircleShape)
                                                            .border(
                                                                width = if (selected) 2.dp else 1.dp,
                                                                color = ringColor,
                                                                shape = CircleShape
                                                            )
                                                            .padding(3.dp)
                                                            .clip(CircleShape)
                                                            .background(parsed)
                                                    )
                                                }
                                            }
                                        }
                                        val fallbackDraftColor = AetherColors.LabelPrimary
                                        val draftPreviewColor = remember(customHexDraft, fallbackDraftColor) {
                                            runCatching {
                                                Color(android.graphics.Color.parseColor(MtzStudioEngine.normalizeArgbHex(customHexDraft)))
                                            }.getOrDefault(fallbackDraftColor)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(AetherColors.SurfaceSecondary)
                                                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
                                                .padding(start = 12.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(draftPreviewColor)
                                                    .border(1.dp, AetherColors.DarkSwatchRim, CircleShape)
                                            )
                                            BasicTextField(
                                                value = customHexDraft,
                                                onValueChange = { raw ->
                                                    if (raw.length <= 9) customHexDraft = raw.uppercase(Locale.US)
                                                },
                                                singleLine = true,
                                                cursorBrush = SolidColor(AetherColors.Accent),
                                                textStyle = AetherTypography.Mono.copy(
                                                    color = AetherColors.LabelPrimary
                                                ),
                                                modifier = Modifier.weight(1f)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .semantics(mergeDescendants = true) {
                                                        role = Role.Button
                                                        contentDescription = "Apply hex color"
                                                    }
                                                    .tactileClick {
                                                        val norm = MtzStudioEngine.normalizeArgbHex(customHexDraft)
                                                        customHexDraft = norm
                                                        onTransformChange(tCfg.copy(glyphColorHex = norm))
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AetherIcon(
                                                    imageVector = Icons.Rounded.Check,
                                                    tint = AetherColors.Accent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (visibleIcons.isEmpty()) {
            item(key = "icons_empty", span = { GridItemSpan(3) }) {
                val trimmedQuery = query.trim()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BasicText(
                        text = if (trimmedQuery.isEmpty()) {
                            "No app icons yet"
                        } else {
                            "No icons matching \"$trimmedQuery\""
                        },
                        style = AetherTypography.NavTitle.copy(
                            color = AetherColors.LabelSecondary,
                            textAlign = TextAlign.Center
                        )
                    )
                    BasicText(
                        text = if (trimmedQuery.isEmpty()) {
                            "Tap + Add to map any installed app to a 512×512\u00A0PNG."
                        } else {
                            "Try a shorter package name or clear your search filter."
                        },
                        style = AetherTypography.Caption.copy(textAlign = TextAlign.Center)
                    )
                    if (trimmedQuery.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        AetherButton(
                            label = "Clear search",
                            containerColor = AetherColors.SurfaceSecondary,
                            contentColor = AetherColors.LabelPrimary,
                            onClick = { onQueryChange("") }
                        )
                    }
                }
            }
        } else {
            items(
                items = visibleIcons,
                key = { it.entryPath },
                contentType = { "icon_tile" }
            ) { icon ->
                MtzIconGridTile(
                    sourceIconsZip = workspace.sourceIconsZipFile,
                    icon = icon,
                    onClick = { onIconClick(icon) }
                )
            }
        }
    }
}

@Composable
private fun SpecialAssetTile(
    title: String,
    subtitle: String,
    bitmap: Bitmap?,
    placeholderIcon: ImageVector,
    previewShape: Shape = IconSquirclePreviewShape,
    folderBgMode: FolderBgMode? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTransparentPreview = folderBgMode == FolderBgMode.TRANSPARENT
    val isNativePreview = folderBgMode == FolderBgMode.NATIVE
    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
            .semantics(mergeDescendants = true) { role = Role.Button }
            .tactileClick(pressedScale = 0.96f, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val isDarkGlyph = remember(bitmap) { MtzStudioEngine.isDarkTransparentGlyph(bitmap) }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(previewShape)
                .background(if (isDarkGlyph) AetherColors.LightPreviewBackdrop else AetherColors.SurfaceLowest)
                .border(
                    width = if (isTransparentPreview) 1.dp else 0.5.dp,
                    color = when {
                        isTransparentPreview -> AetherColors.Accent.copy(alpha = 0.55f)
                        isDarkGlyph -> AetherColors.LightPreviewBorder
                        else -> AetherColors.Hairline
                    },
                    shape = previewShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isTransparentPreview) {
                AlphaCheckerboard(modifier = Modifier.fillMaxSize(), cellDp = 8f)
                AetherIcon(
                    imageVector = placeholderIcon,
                    tint = AetherColors.Accent.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            } else if (isNativePreview) {
                AetherIcon(
                    imageVector = placeholderIcon,
                    tint = AetherColors.LabelSecondary,
                    modifier = Modifier.size(18.dp)
                )
            } else if (bitmap != null && !bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AetherIcon(
                    imageVector = placeholderIcon,
                    tint = AetherColors.LabelTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            BasicText(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            BasicText(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.TabLabel.copy(color = AetherColors.LabelTertiary)
            )
        }
    }
}

@Composable
private fun MtzIconGridTile(
    sourceIconsZip: File?,
    icon: MtzIconEntry,
    onClick: () -> Unit
) {
    var thumb by remember(sourceIconsZip, icon.entryPath, icon.overrideFilePath) {
        mutableStateOf<Bitmap?>(MtzStudioEngine.peekIconThumb(sourceIconsZip, icon))
    }
    LaunchedEffect(sourceIconsZip, icon.entryPath, icon.overrideFilePath) {
        if (thumb == null) {
            MtzStudioEngine.loadIconThumb(sourceIconsZip, icon, 144)?.let { thumb = it }
        }
    }

    val isEdited = icon.overrideFilePath != null || icon.isNew
    val shortName = remember(icon.packageKey) {
        icon.packageKey.substringAfterLast('.').ifBlank { icon.packageKey }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AetherColors.SurfaceElevated)
            .border(
                width = if (isEdited) 1.dp else 0.5.dp,
                color = if (isEdited) AetherColors.Accent.copy(alpha = 0.65f) else AetherColors.Hairline,
                shape = RoundedCornerShape(20.dp)
            )
            .tactileClick(pressedScale = 0.95f, onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        val isDarkGlyph = remember(thumb) { MtzStudioEngine.isDarkTransparentGlyph(thumb) }
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(IconSquirclePreviewShape)
                .background(if (isDarkGlyph) AetherColors.LightPreviewBackdrop else AetherColors.SurfaceLowest)
                .border(
                    width = 0.5.dp,
                    color = if (isDarkGlyph) AetherColors.LightPreviewBorder else AetherColors.Hairline,
                    shape = IconSquirclePreviewShape
                ),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumb
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                )
            }
            if (icon.animation?.isActive == true) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(AetherColors.Accent)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = "ANIM",
                        style = AetherTypography.TabLabel.copy(
                            color = AetherColors.OnAccent,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            } else if (icon.hasAnimatedConflict) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(AetherColors.Orange),
                    contentAlignment = Alignment.Center
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.WarningAmber,
                        tint = AetherColors.OnAccent,
                        modifier = Modifier.size(10.dp)
                    )
                }
            } else if (isEdited) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(AetherColors.Accent)
                )
            }
        }

        BasicText(
            text = shortName,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.LabelEmphasis.copy(
                color = AetherColors.LabelPrimary,
                textAlign = TextAlign.Center
            )
        )
        if (!icon.packageKey.equals(shortName, ignoreCase = true)) {
            BasicText(
                text = icon.packageKey,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.TabLabel.copy(
                    color = AetherColors.LabelTertiary,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center
                )
            )
        }
    }
}

@Composable
private fun MtzIconEditorSheet(
    visible: Boolean,
    sourceIconsZip: File?,
    icon: MtzIconEntry,
    presets: List<IconAnimPreset>,
    applySquircle: Boolean,
    onApplySquircleChange: (Boolean) -> Unit,
    onToggleUpdateVariants: (Boolean) -> Unit,
    onToggleRemoveAnimated: (Boolean) -> Unit,
    onUpdateAnimation: (IconAnimEdit) -> Unit,
    onSaveCustomPreset: (IconAnimPreset) -> Unit,
    onDeleteCustomPreset: (IconAnimPreset) -> Unit,
    onPickBaseLayer: () -> Unit,
    onPickGlyphLayer: () -> Unit,
    onOpenRawXml: (IconAnimEdit) -> Unit,
    onReplacePng: () -> Unit,
    onReplaceFromFiles: () -> Unit,
    onDownloadPng: () -> Unit,
    onDeleteIcon: () -> Unit,
    onDismiss: () -> Unit
) {
    var previewBmp by remember(icon.entryPath, icon.overrideFilePath) {
        mutableStateOf<Bitmap?>(MtzStudioEngine.peekIconThumb(sourceIconsZip, icon))
    }
    var animBaseBmp by remember(icon.entryPath, icon.animation?.baseFilePath) {
        mutableStateOf<Bitmap?>(
            icon.animation?.takeIf { it.layered }?.let { anim ->
                MtzStudioEngine.peekAnimLayerThumb(
                    sourceIconsZipFile = sourceIconsZip,
                    packageKey = icon.packageKey,
                    layerFileName = "1.png",
                    overridePath = anim.baseFilePath,
                    sourceDir = anim.sourcePackageDir
                )
            }
        )
    }
    var animGlyphBmp by remember(icon.entryPath, icon.animation?.glyphFilePath) {
        mutableStateOf<Bitmap?>(
            icon.animation?.takeIf { it.layered }?.let { anim ->
                MtzStudioEngine.peekAnimLayerThumb(
                    sourceIconsZipFile = sourceIconsZip,
                    packageKey = icon.packageKey,
                    layerFileName = "2.png",
                    overridePath = anim.glyphFilePath,
                    sourceDir = anim.sourcePackageDir
                )
            }
        )
    }
    var replayTick by remember(icon.entryPath) { mutableIntStateOf(0) }
    var showAnimTweaks by remember(icon.entryPath) { mutableStateOf(false) }
    var savingPreset by remember(icon.entryPath) { mutableStateOf(false) }
    var presetNameDraft by remember(icon.entryPath) { mutableStateOf("") }
    val sheetScrollState = rememberScrollState()

    val anim = icon.animation ?: IconAnimEdit()
    var draftAnim by remember(icon.entryPath, anim) { mutableStateOf(anim) }
    val activePreset = draftAnim.preset
    val flushDraftIfDirty: () -> Unit = {
        if (draftAnim != anim) {
            onUpdateAnimation(draftAnim)
        }
    }
    LaunchedEffect(draftAnim, visible) {
        if (!visible || draftAnim == anim) return@LaunchedEffect
        delay(150L)
        if (draftAnim != anim) {
            onUpdateAnimation(draftAnim)
        }
    }

    LaunchedEffect(visible, sourceIconsZip, icon.entryPath, icon.overrideFilePath) {
        if (!visible) return@LaunchedEffect
        previewBmp = MtzStudioEngine.loadIconThumb(sourceIconsZip, icon, 256)
    }
    LaunchedEffect(visible, sourceIconsZip, icon.entryPath, icon.animation?.baseFilePath, icon.animation?.glyphFilePath, icon.animation?.layered) {
        if (!visible) return@LaunchedEffect
        if (icon.animation?.layered == true) {
            animBaseBmp = MtzStudioEngine.loadAnimLayerThumb(
                sourceIconsZipFile = sourceIconsZip,
                packageKey = icon.packageKey,
                layerFileName = "1.png",
                overridePath = icon.animation.baseFilePath,
                sourceDir = icon.animation.sourcePackageDir
            )
            animGlyphBmp = MtzStudioEngine.loadAnimLayerThumb(
                sourceIconsZipFile = sourceIconsZip,
                packageKey = icon.packageKey,
                layerFileName = "2.png",
                overridePath = icon.animation.glyphFilePath,
                sourceDir = icon.animation.sourcePackageDir
            )
        } else {
            animBaseBmp = null
            animGlyphBmp = null
        }
    }

    AetherModalSheet(
        visible = visible,
        title = icon.packageKey.substringAfterLast('.'),
        onDismiss = {
            flushDraftIfDirty()
            onDismiss()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(sheetScrollState),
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
                if (anim.isActive) {
                    IconAnimPreviewBox(
                        preset = activePreset,
                        iconBitmap = previewBmp,
                        baseBitmap = animBaseBmp,
                        glyphBitmap = animGlyphBmp,
                        layered = anim.layered,
                        size = 64.dp,
                        replayToken = replayTick
                    )
                } else {
                    val isDarkGlyph = remember(previewBmp) { MtzStudioEngine.isDarkTransparentGlyph(previewBmp) }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(IconSquirclePreviewShape)
                            .background(if (isDarkGlyph) AetherColors.LightPreviewBackdrop else AetherColors.SurfaceLowest)
                            .border(
                                width = 0.5.dp,
                                color = if (isDarkGlyph) AetherColors.LightPreviewBorder else AetherColors.Hairline,
                                shape = IconSquirclePreviewShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = previewBmp
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BasicText(
                        text = "${icon.packageKey}.png",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary)
                    )
                    BasicText(
                        text = if (anim.isActive) {
                            "Motion: ${activePreset.name} · ${if (anim.layered) "Layered" else "Single"}"
                        } else {
                            icon.entryPath.substringBeforeLast('/') + " · 512×512 RGBA"
                        },
                        style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary)
                    )
                }
                if (anim.isActive) {
                    ReplayAnimPill(onClick = { replayTick++ })
                }
            }

            // Icon Animation (HyperOS fancy_icons) section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = AetherColors.SurfaceSecondary,
                border = BorderStroke(0.5.dp, AetherColors.Hairline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AetherIcon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                tint = if (anim.isActive) AetherColors.Accent else AetherColors.LabelSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            BasicText(
                                text = "App-Close Animation",
                                style = AetherTypography.BodyMedium.copy(
                                    color = AetherColors.LabelPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicText(
                                text = draftAnim.statusLabel(),
                                style = AetherTypography.TabLabel.copy(
                                    color = if (draftAnim.isActive) AetherColors.Accent else AetherColors.LabelTertiary
                                )
                            )
                            AetherSwitch(
                                checked = draftAnim.isActive,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        val next = draftAnim.copy(
                                            state = IconAnimState.GENERATED,
                                            preset = if (draftAnim.state == IconAnimState.REMOVED || draftAnim.state == IconAnimState.NONE) {
                                                activePreset
                                            } else {
                                                draftAnim.preset
                                            },
                                            canvasSize = BuiltInIconAnimPresets.DEFAULT_CANVAS_SIZE
                                        )
                                        draftAnim = next
                                        onUpdateAnimation(next)
                                        replayTick++
                                    } else {
                                        val next = draftAnim.copy(state = IconAnimState.REMOVED)
                                        draftAnim = next
                                        onUpdateAnimation(next)
                                    }
                                }
                            )
                        }
                    }

                    IconAnimPresetStrip(
                        presets = presets,
                        selectedId = if (draftAnim.isActive) activePreset.id else "",
                        onSelect = { chosen ->
                            val next = draftAnim.copy(
                                state = IconAnimState.GENERATED,
                                preset = chosen,
                                canvasSize = BuiltInIconAnimPresets.DEFAULT_CANVAS_SIZE
                            )
                            draftAnim = next
                            onUpdateAnimation(next)
                            replayTick++
                        },
                        onDeleteCustom = onDeleteCustomPreset
                    )

                    if (draftAnim.isActive) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AetherButton(
                                label = if (showAnimTweaks) "Hide Tweaks" else "Tweak",
                                style = AetherButtonStyle.TONAL,
                                compact = true,
                                onClick = { showAnimTweaks = !showAnimTweaks },
                                modifier = Modifier.weight(1f)
                            )
                            AetherButton(
                                label = "Advanced XML",
                                icon = Icons.Rounded.Code,
                                style = AetherButtonStyle.OUTLINED,
                                compact = true,
                                onClick = {
                                    flushDraftIfDirty()
                                    onOpenRawXml(draftAnim)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (showAnimTweaks) {
                            IconAnimQuickTweaks(
                                preset = activePreset,
                                showRecoilToggle = draftAnim.layered,
                                isParentScrolling = sheetScrollState.isScrollInProgress,
                                onPresetChange = { tweaked ->
                                    val discreteChange = tweaked.id != activePreset.id ||
                                        tweaked.direction != activePreset.direction ||
                                        tweaked.easing != activePreset.easing ||
                                        tweaked.baseRecoil != activePreset.baseRecoil
                                    val next = draftAnim.copy(
                                        state = IconAnimState.GENERATED,
                                        preset = tweaked
                                    )
                                    draftAnim = next
                                    if (discreteChange) {
                                        onUpdateAnimation(next)
                                        replayTick++
                                    }
                                }
                            )

                            if (savingPreset) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(AetherColors.SurfaceLowest)
                                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (presetNameDraft.isEmpty()) {
                                            BasicText(
                                                text = "Custom preset name",
                                                style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                                            )
                                        }
                                        BasicTextField(
                                            value = presetNameDraft,
                                            onValueChange = { presetNameDraft = it },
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
                                        enabled = presetNameDraft.isNotBlank(),
                                        onClick = {
                                            val nm = presetNameDraft.trim()
                                            val saved = activePreset.copy(
                                                id = IconAnimPresetStore.slugifyName(nm),
                                                name = nm,
                                                isBuiltIn = false
                                            )
                                            onSaveCustomPreset(saved)
                                            val next = draftAnim.copy(state = IconAnimState.GENERATED, preset = saved)
                                            draftAnim = next
                                            onUpdateAnimation(next)
                                            presetNameDraft = ""
                                            savingPreset = false
                                        }
                                    )
                                }
                            } else {
                                AetherButton(
                                    label = "Save as Custom Preset",
                                    icon = Icons.Rounded.BookmarkAdd,
                                    style = AetherButtonStyle.TONAL,
                                    compact = true,
                                    onClick = { savingPreset = true },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Optional layered mode controls (base 1.png + transparent glyph 2.png)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AetherButton(
                                label = if (anim.baseFilePath != null || (anim.layered && anim.sourcePackageDir != null)) "Base ✓" else "Base 1.png",
                                style = AetherButtonStyle.OUTLINED,
                                compact = true,
                                onClick = onPickBaseLayer,
                                modifier = Modifier.weight(1f)
                            )
                            AetherButton(
                                label = if (anim.glyphFilePath != null || (anim.layered && anim.sourcePackageDir != null)) "Glyph ✓" else "Glyph 2.png",
                                style = AetherButtonStyle.OUTLINED,
                                compact = true,
                                onClick = onPickGlyphLayer,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        AetherActionRow(
                            label = "Remove Animation",
                            labelColor = AetherColors.Red,
                            onClick = {
                                onUpdateAnimation(anim.copy(state = IconAnimState.REMOVED))
                            }
                        )
                    }
                }
            }

            AetherSection {
                AetherToggleRow(
                    label = "Apply Squircle Mask on Replace",
                    checked = applySquircle,
                    onCheckedChange = onApplySquircleChange
                )
                if (icon.relatedActivityPaths.isNotEmpty()) {
                    AetherDivider(startIndent = true)
                    AetherToggleRow(
                        label = "Sync ${icon.relatedActivityPaths.size} Activity Variant(s)",
                        checked = icon.updateRelatedActivities,
                        onCheckedChange = onToggleUpdateVariants
                    )
                }
                if (icon.hasAnimatedConflict && !anim.isActive) {
                    AetherDivider(startIndent = true)
                    AetherToggleRow(
                        label = "Remove Animated Icon Conflict",
                        checked = icon.removeAnimatedConflict,
                        onCheckedChange = onToggleRemoveAnimated
                    )
                }
            }

            AetherSection {
                AetherActionRow(
                    label = "Replace from Gallery",
                    labelColor = AetherColors.Accent,
                    showChevron = true,
                    onClick = onReplacePng
                )
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Choose from Files",
                    labelColor = AetherColors.LabelPrimary,
                    showChevron = true,
                    onClick = onReplaceFromFiles
                )
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Download PNG",
                    labelColor = AetherColors.LabelPrimary,
                    trailingText = "Downloads",
                    onClick = onDownloadPng
                )
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Remove Icon from Pack",
                    labelColor = AetherColors.Red,
                    onClick = onDeleteIcon
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun AlphaCheckerboard(
    modifier: Modifier = Modifier,
    cellDp: Float = 8f
) {
    val lightColor = AetherColors.SurfaceLowest
    val darkColor = AetherColors.SurfaceTertiary
    Canvas(modifier = modifier) {
        val cellPx = (cellDp * density).coerceAtLeast(4f)
        val cols = ceil(size.width / cellPx).toInt()
        val rows = ceil(size.height / cellPx).toInt()
        drawRect(color = lightColor)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if ((r + c) % 2 == 1) {
                    drawRect(
                        color = darkColor,
                        topLeft = Offset(c * cellPx, r * cellPx),
                        size = Size(cellPx, cellPx)
                    )
                }
            }
        }
    }
}

@Composable
private fun MtzSpecialAssetSheet(
    visible: Boolean,
    title: String,
    fileName: String,
    subtitle: String,
    filePath: String?,
    placeholderIcon: ImageVector,
    previewShape: Shape = IconSquirclePreviewShape,
    imageVersionTick: Int,
    folderBgMode: FolderBgMode? = null,
    inlineNotice: String? = null,
    onFolderBgModeChange: ((FolderBgMode) -> Unit)? = null,
    maskLabel: String,
    applyMask: Boolean,
    onApplyMaskChange: (Boolean) -> Unit,
    onReplacePng: () -> Unit,
    onReplaceFromFiles: () -> Unit,
    onDownloadPng: () -> Unit,
    onDismiss: () -> Unit
) {
    val isTransparentPreview = folderBgMode == FolderBgMode.TRANSPARENT
    val isNativePreview = folderBgMode == FolderBgMode.NATIVE
    val allowReplaceActions = folderBgMode == null || folderBgMode == FolderBgMode.ORIGINAL
    var previewBmp by remember(filePath) {
        mutableStateOf<Bitmap?>(MtzStudioEngine.peekDiskThumb(filePath, 256))
    }
    var hasFile by remember(filePath) { mutableStateOf(false) }
    LaunchedEffect(visible, filePath, imageVersionTick) {
        if (!visible) return@LaunchedEffect
        if (filePath.isNullOrBlank()) {
            previewBmp = null
            hasFile = false
        } else {
            val loaded = MtzStudioEngine.loadDiskThumb(filePath, 256)
            val exists = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                File(filePath).isFile
            }
            previewBmp = loaded
            hasFile = exists
        }
    }

    AetherModalSheet(
        visible = visible,
        title = title,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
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
                val isDarkGlyph = remember(previewBmp) { MtzStudioEngine.isDarkTransparentGlyph(previewBmp) }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(previewShape)
                        .background(if (isDarkGlyph) AetherColors.LightPreviewBackdrop else AetherColors.SurfaceLowest)
                        .border(
                            width = if (isTransparentPreview) 1.dp else 0.5.dp,
                            color = when {
                                isTransparentPreview -> AetherColors.Accent.copy(alpha = 0.55f)
                                isDarkGlyph -> AetherColors.LightPreviewBorder
                                else -> AetherColors.Hairline
                            },
                            shape = previewShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBmp
                    if (isTransparentPreview) {
                        AlphaCheckerboard(modifier = Modifier.fillMaxSize(), cellDp = 8f)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AetherColors.SurfaceElevated.copy(alpha = 0.88f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            BasicText(
                                text = "Alpha",
                                maxLines = 1,
                                style = AetherTypography.TabLabel.copy(
                                    color = AetherColors.Accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    } else if (isNativePreview) {
                        BasicText(
                            text = "System",
                            maxLines = 1,
                            style = AetherTypography.TabLabel.copy(
                                color = AetherColors.LabelSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    } else if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AetherIcon(
                            imageVector = placeholderIcon,
                            tint = AetherColors.LabelTertiary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BasicText(
                        text = fileName,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary)
                    )
                    BasicText(
                        text = subtitle,
                        style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary)
                    )
                }
            }

            if (folderBgMode != null && onFolderBgModeChange != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AetherConnectedButtonGroup(
                        options = FolderBgMode.entries.map { it to it.label },
                        selected = folderBgMode,
                        onSelect = onFolderBgModeChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                    BasicText(
                        text = when (folderBgMode) {
                            FolderBgMode.ORIGINAL -> "Uses the folder PNG from this .mtz or your last custom replace."
                            FolderBgMode.TRANSPARENT -> "Applies a 900×900 transparent PNG to all 4 folder slots."
                            FolderBgMode.NATIVE -> "Removes folder PNGs so HyperOS uses its system folder."
                        },
                        style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            if (!inlineNotice.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AetherColors.Accent.copy(alpha = 0.12f))
                        .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.WarningAmber,
                        tint = AetherColors.Accent,
                        modifier = Modifier.size(16.dp)
                    )
                    BasicText(
                        text = inlineNotice,
                        style = AetherTypography.TabLabel.copy(color = AetherColors.LabelPrimary)
                    )
                }
            }

            if (allowReplaceActions) {
                AetherSection {
                    AetherToggleRow(
                        label = maskLabel,
                        checked = applyMask,
                        onCheckedChange = onApplyMaskChange
                    )
                }

                AetherSection {
                    AetherActionRow(
                        label = "Replace from Gallery",
                        labelColor = AetherColors.Accent,
                        showChevron = true,
                        onClick = onReplacePng
                    )
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Choose from Files",
                        labelColor = AetherColors.LabelPrimary,
                        showChevron = true,
                        onClick = onReplaceFromFiles
                    )
                    if (hasFile) {
                        AetherDivider(startIndent = true)
                        AetherActionRow(
                            label = "Download PNG",
                            labelColor = AetherColors.LabelPrimary,
                            trailingText = "Downloads",
                            onClick = onDownloadPng
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MtzModulesTab(
    workspace: MtzStudioWorkspace,
    canMixFromLibrary: Boolean,
    canAttachWidgets: Boolean,
    onToggleModule: (String, Boolean) -> Unit,
    onOpenMixPicker: () -> Unit,
    onOpenWidgetAttachPicker: () -> Unit,
    onOpenWallpapersSheet: () -> Unit
) {
    val activeWallpaperCount = remember(workspace.bundledWallpapers) {
        workspace.bundledWallpapers.count { !it.deleted }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AetherSection(title = "Included Modules (Toggle to Strip)") {
            if (workspace.modules.isEmpty()) {
                BasicText(
                    text = "No modules detected yet. Add icons or import a module below.",
                    style = AetherTypography.Caption,
                    modifier = Modifier.padding(18.dp)
                )
            } else {
                workspace.modules.forEachIndexed { idx, mod ->
                    if (idx > 0) AetherDivider(startIndent = true)
                    val isWallpapersMod = mod.key.equals("aether_wallpapers", ignoreCase = true)
                    val rowModifier = if (isWallpapersMod) {
                        Modifier
                            .fillMaxWidth()
                            .tactileClick(pressedScale = 0.99f, onClick = onOpenWallpapersSheet)
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                    }
                    Row(
                        modifier = rowModifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                BasicText(
                                    text = mod.displayName,
                                    style = AetherTypography.BodyMedium
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (mod.badgeLabel != null) AetherColors.Accent.copy(alpha = 0.16f)
                                            else AetherColors.SurfaceTertiary
                                        )
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    BasicText(
                                        text = mod.badgeLabel ?: if (mod.isNestedZip) "ZIP" else "DIR",
                                        style = AetherTypography.TabLabel.copy(
                                            color = if (mod.badgeLabel != null) AetherColors.Accent else AetherColors.LabelSecondary
                                        )
                                    )
                                }
                            }
                            val sub = mod.subtitleOverride ?: buildString {
                                append(mod.key)
                                append(" · ")
                                append(MtzStudioEngine.formatBytes(mod.sizeBytes))
                                if (!mod.externalSourceTitle.isNullOrBlank()) {
                                    append(" · from ${mod.externalSourceTitle}")
                                }
                            }
                            BasicText(
                                text = if (isWallpapersMod) "$sub · Tap to manage" else sub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = AetherTypography.TabLabel.copy(
                                    color = if (isWallpapersMod || !mod.externalSourceTitle.isNullOrBlank()) {
                                        AetherColors.Accent
                                    } else {
                                        AetherColors.LabelTertiary
                                    },
                                    fontWeight = FontWeight.Normal
                                )
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        AetherSwitch(
                            checked = mod.included,
                            onCheckedChange = { onToggleModule(mod.key, it) }
                        )
                    }
                }
            }
        }

        AetherSection(title = "Module Mixer") {
            AetherActionRow(
                label = "Import Module from Another .mtz",
                labelColor = if (canMixFromLibrary) AetherColors.Accent else AetherColors.LabelTertiary,
                showChevron = canMixFromLibrary,
                enabled = canMixFromLibrary,
                onClick = onOpenMixPicker
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Attach Widgets from Library",
                labelColor = if (canAttachWidgets) AetherColors.Accent else AetherColors.LabelTertiary,
                trailingText = "aether_widgets",
                showChevron = canAttachWidgets,
                enabled = canAttachWidgets,
                onClick = onOpenWidgetAttachPicker
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = if (activeWallpaperCount > 0) "Manage Aether Wallpapers" else "Add Aether Wallpapers",
                labelColor = AetherColors.Accent,
                trailingText = if (activeWallpaperCount > 0) "$activeWallpaperCount · manage" else "aether_wallpapers",
                showChevron = true,
                onClick = onOpenWallpapersSheet
            )
        }

        BasicText(
            text = "Untouched modules, compiled .9.png assets, and MAML lockscreens are copied byte-for-byte with original compression intact.",
            style = AetherTypography.TabLabel.copy(
                color = AetherColors.LabelTertiary,
                fontWeight = FontWeight.Normal
            ),
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun AetherWallpapersSheet(
    visible: Boolean,
    workspace: MtzStudioWorkspace?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onDownloadAll: () -> Unit,
    onClearAll: () -> Unit,
    onDownloadItem: (MtzBundledWallpaperEntry) -> Unit,
    onReplaceItem: (MtzBundledWallpaperEntry) -> Unit,
    onDeleteItem: (MtzBundledWallpaperEntry) -> Unit
) {
    val activeEntries = remember(workspace?.bundledWallpapers) {
        workspace?.bundledWallpapers?.filterNot { it.deleted }.orEmpty()
    }
    val totalBytes = remember(activeEntries) { activeEntries.sumOf { it.sizeBytes.coerceAtLeast(0L) } }
    val videoCount = remember(activeEntries) { activeEntries.count { it.isVideo } }
    val photoCount = activeEntries.size - videoCount

    AetherModalSheet(
        visible = visible && workspace != null,
        title = "Aether Wallpapers",
        onDismiss = onDismiss
    ) {
        if (workspace != null) {
            val summary = buildString {
                val countLabel = if (activeEntries.size == 1) "1 file" else "${activeEntries.size} files"
                append(countLabel)
                if (videoCount > 0 || photoCount > 0) {
                    val parts = buildList {
                        if (photoCount > 0) add("$photoCount photo")
                        if (videoCount > 0) add("$videoCount video")
                    }
                    append(" (${parts.joinToString(", ")})")
                }
                append(" · ")
                append(MtzStudioEngine.formatBytes(totalBytes))
                append(" / 150 MB")
            }
            BasicText(
                text = summary,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelSecondary,
                    fontFeatureSettings = "tnum"
                ),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AetherButton(
                    label = if (isBusy) "Working…" else "Add",
                    style = AetherButtonStyle.FILLED,
                    compact = true,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onClick = onAdd
                )
                AetherButton(
                    label = "Download all",
                    style = AetherButtonStyle.OUTLINED,
                    compact = true,
                    enabled = !isBusy && activeEntries.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    onClick = onDownloadAll
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (activeEntries.isEmpty()) {
                AetherSection {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.Wallpaper,
                            tint = AetherColors.LabelTertiary,
                            modifier = Modifier.size(26.dp)
                        )
                        BasicText(
                            text = "No bundled wallpapers yet",
                            style = AetherTypography.BodyMedium
                        )
                        BasicText(
                            text = "Add photos (≤20 MB) or live videos (≤50 MB) to bundle inside aether_wallpapers/.",
                            style = AetherTypography.TabLabel.copy(
                                color = AetherColors.LabelTertiary,
                                fontWeight = FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            } else {
                AetherSection(title = "Bundled Files (aether_wallpapers/)") {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(
                            items = activeEntries,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "bundled_wallpaper_row" }
                        ) { idx, entry ->
                            if (idx > 0) AetherDivider(startIndent = true)
                            BundledWallpaperRow(
                                workspace = workspace,
                                entry = entry,
                                enabled = !isBusy,
                                onDownload = { onDownloadItem(entry) },
                                onReplace = { onReplaceItem(entry) },
                                onDelete = { onDeleteItem(entry) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                AetherSection {
                    AetherActionRow(
                        label = "Clear all wallpapers",
                        labelColor = if (!isBusy) AetherColors.Red else AetherColors.LabelTertiary,
                        enabled = !isBusy,
                        onClick = onClearAll
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            BasicText(
                text = "Downloads save to Downloads/Aether/<Theme>/. Replacing keeps the original filename stem (updating extension only when switching photo ↔ video).",
                style = AetherTypography.TabLabel.copy(
                    color = AetherColors.LabelTertiary,
                    fontWeight = FontWeight.Normal
                ),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun BundledWallpaperRow(
    workspace: MtzStudioWorkspace,
    entry: MtzBundledWallpaperEntry,
    enabled: Boolean,
    onDownload: () -> Unit,
    onReplace: () -> Unit,
    onDelete: () -> Unit
) {
    var thumb by remember(entry.id, entry.overrideFilePath, entry.sizeBytes) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(entry.id, entry.overrideFilePath, entry.sizeBytes) {
        thumb = MtzStudioEngine.loadBundledWallpaperThumb(workspace, entry, maxDimPx = 160)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(AetherColors.SurfaceTertiary)
                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = entry.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AetherIcon(
                    imageVector = if (entry.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Image,
                    tint = AetherColors.LabelTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (entry.isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.PlayArrow,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BasicText(
                text = entry.fileName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.BodyMedium
            )
            val status = when {
                entry.isNew -> " · New"
                !entry.overrideFilePath.isNullOrBlank() -> " · Replaced"
                else -> ""
            }
            val kind = if (entry.isVideo) "Video" else "Photo"
            BasicText(
                text = "$kind · ${MtzStudioEngine.formatBytes(entry.sizeBytes)}$status",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.TabLabel.copy(
                    color = if (entry.isNew || !entry.overrideFilePath.isNullOrBlank()) {
                        AetherColors.Accent
                    } else {
                        AetherColors.LabelTertiary
                    },
                    fontWeight = FontWeight.Normal,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Download ${entry.fileName}"
                    }
                    .then(if (enabled) Modifier.tactileClick(pressedScale = 0.9f, onClick = onDownload) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                AetherIcon(
                    imageVector = Icons.Rounded.Download,
                    tint = if (enabled) AetherColors.LabelSecondary else AetherColors.LabelTertiary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Replace ${entry.fileName}"
                    }
                    .then(if (enabled) Modifier.tactileClick(pressedScale = 0.9f, onClick = onReplace) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                AetherIcon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    tint = if (enabled) AetherColors.Accent else AetherColors.LabelTertiary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Delete ${entry.fileName}"
                    }
                    .then(if (enabled) Modifier.tactileClick(pressedScale = 0.9f, onClick = onDelete) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                AetherIcon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    tint = if (enabled) AetherColors.Red else AetherColors.LabelTertiary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun MtzInfoTab(
    workspace: MtzStudioWorkspace,
    imageVersionTick: Int,
    onMetadataChange: (dev.aether.feature.themes.studio.MtzMetadata) -> Unit,
    onReplacePreview: () -> Unit,
    onClearPreview: () -> Unit,
    onReplaceHomeWp: () -> Unit,
    onReplaceLockWp: () -> Unit,
    onMatchLockToHome: () -> Unit,
    onClearWallpapers: () -> Unit
) {
    val meta = workspace.metadata
    var previewBmp by remember(workspace.previewFilePath) {
        mutableStateOf<Bitmap?>(MtzStudioEngine.peekDiskThumb(workspace.previewFilePath, 320))
    }
    var homeWpBmp by remember(workspace.homeWallpaperFilePath) {
        mutableStateOf<Bitmap?>(MtzStudioEngine.peekDiskThumb(workspace.homeWallpaperFilePath, 320))
    }
    var lockWpBmp by remember(workspace.lockWallpaperFilePath) {
        mutableStateOf<Bitmap?>(MtzStudioEngine.peekDiskThumb(workspace.lockWallpaperFilePath, 320))
    }

    LaunchedEffect(workspace.previewFilePath, imageVersionTick) {
        val path = workspace.previewFilePath
        previewBmp = if (path.isNullOrBlank()) null else MtzStudioEngine.loadDiskThumb(path, 320)
    }
    LaunchedEffect(workspace.homeWallpaperFilePath, imageVersionTick) {
        val path = workspace.homeWallpaperFilePath
        homeWpBmp = if (path.isNullOrBlank()) null else MtzStudioEngine.loadDiskThumb(path, 320)
    }
    LaunchedEffect(workspace.lockWallpaperFilePath, imageVersionTick) {
        val path = workspace.lockWallpaperFilePath
        lockWpBmp = if (path.isNullOrBlank()) null else MtzStudioEngine.loadDiskThumb(path, 320)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AetherSection(title = "description.xml Metadata") {
            StudioTextFieldRow(
                label = "Theme Title",
                value = meta.title,
                onValueChange = { onMetadataChange(meta.copy(title = it)) }
            )
            AetherDivider(startIndent = true)
            StudioTextFieldRow(
                label = "Author / Designer",
                value = meta.author,
                onValueChange = { onMetadataChange(meta.copy(author = it, designer = it)) }
            )
            AetherDivider(startIndent = true)
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    StudioTextFieldRow(
                        label = "Version",
                        value = meta.version,
                        onValueChange = { onMetadataChange(meta.copy(version = it)) }
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    StudioTextFieldRow(
                        label = "Adapter",
                        value = meta.miuiAdapterVersion,
                        onValueChange = { onMetadataChange(meta.copy(miuiAdapterVersion = it)) }
                    )
                }
            }
            AetherDivider(startIndent = true)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(text = "HyperOS UI Version", style = AetherTypography.Caption)
                    BasicText(
                        text = "uiVersion ${meta.uiVersion}",
                        style = AetherTypography.Mono.copy(color = AetherColors.Accent)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("15", "16", "17", "18").forEach { ver ->
                        val selected = meta.uiVersion == ver
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .semantics(mergeDescendants = true) {
                                    role = Role.RadioButton
                                    this.selected = selected
                                }
                                .tactileClick { onMetadataChange(meta.copy(uiVersion = ver)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(if (selected) 17.dp else 12.dp))
                                    .background(if (selected) AetherColors.Accent else AetherColors.SurfaceElevated)
                                    .border(
                                        0.5.dp,
                                        if (selected) Color.Transparent else AetherColors.Hairline,
                                        RoundedCornerShape(if (selected) 17.dp else 12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = ver,
                                    style = AetherTypography.Caption.copy(
                                        color = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        AetherSection(title = "Preview & Wallpapers") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VerticalAssetPreviewCard(
                    title = "Preview",
                    bitmap = previewBmp,
                    onClick = onReplacePreview,
                    modifier = Modifier.weight(1f)
                )
                VerticalAssetPreviewCard(
                    title = "Home WP",
                    bitmap = homeWpBmp,
                    onClick = onReplaceHomeWp,
                    modifier = Modifier.weight(1f)
                )
                VerticalAssetPreviewCard(
                    title = "Lock WP",
                    bitmap = lockWpBmp,
                    onClick = onReplaceLockWp,
                    modifier = Modifier.weight(1f)
                )
            }
            if (!workspace.homeWallpaperFilePath.isNullOrBlank()) {
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Use Home Wallpaper for Lock Screen",
                    labelColor = AetherColors.LabelPrimary,
                    onClick = onMatchLockToHome
                )
            }
            if (previewBmp != null) {
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Remove Launcher Preview",
                    labelColor = AetherColors.LabelSecondary,
                    onClick = onClearPreview
                )
            }
            if (homeWpBmp != null || lockWpBmp != null) {
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Remove Bundled Wallpapers",
                    labelColor = AetherColors.Red,
                    onClick = onClearWallpapers
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun StudioTextFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BasicText(text = label, style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(AetherColors.Accent),
            textStyle = AetherTypography.BodyMedium.copy(color = AetherColors.LabelPrimary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun VerticalAssetPreviewCard(
    title: String,
    bitmap: Bitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(AetherColors.SurfaceElevated)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
            .tactileClick(pressedScale = 0.96f, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(11.dp))
                .background(AetherColors.SurfaceLowest),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null && !bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AetherIcon(
                    imageVector = Icons.Rounded.Image,
                    tint = AetherColors.LabelTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        BasicText(
            text = title,
            style = AetherTypography.TabLabel.copy(color = AetherColors.LabelPrimary)
        )
    }
}

@Composable
private fun MtzStudioIconButton(
    icon: ImageVector,
    contentDescription: String? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 11.dp else 19.dp,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "mtzBtnCorner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = AetherMotion.expressiveSpatialSpring(),
        label = "mtzBtnScale"
    )
    val shape = RoundedCornerShape(corner)

    Box(
        modifier = Modifier
            .size(48.dp)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(AetherColors.SurfaceSecondary)
                .border(0.5.dp, AetherColors.Hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            AetherIcon(
                imageVector = icon,
                tint = AetherColors.LabelPrimary,
                contentDescription = contentDescription,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun MtzStudioSegmentedBar(
    tabs: List<MtzStudioTab>,
    selected: MtzStudioTab,
    onSelect: (MtzStudioTab) -> Unit
) {
    AetherConnectedButtonGroup(
        options = tabs.map { it to it.label },
        selected = selected,
        onSelect = onSelect,
        modifier = Modifier.fillMaxWidth()
    )
}
