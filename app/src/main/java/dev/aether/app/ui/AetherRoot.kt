package dev.aether.app.ui

import dev.aether.core.designsystem.components.DiscardChangesSheet
import kotlinx.coroutines.flow.first
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.app.AppContainer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import dev.aether.app.BuildConfig
import dev.aether.app.update.UpdateCheckOutcome
import dev.aether.app.update.UpdateUiState
import dev.aether.core.designsystem.components.AetherBannerState
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.BottomTabItem
import dev.aether.core.designsystem.components.FrostedStatusBanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import dev.aether.core.designsystem.components.FrostedBottomBar
import dev.aether.core.designsystem.components.ShizukuPillTone
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.shizuku.ShizukuState
import dev.aether.feature.themes.model.ThemePackage
import dev.aether.feature.themes.studio.AttachableWidgetOption
import dev.aether.feature.themes.ui.MtzStudioScreen
import dev.aether.feature.themes.ui.ThemesScreen
import dev.aether.feature.wallpapers.model.WallpaperConfig
import dev.aether.feature.wallpapers.model.WallpaperItem
import dev.aether.feature.wallpapers.model.WallpaperType
import dev.aether.feature.wallpapers.render.WallpaperColorMath
import dev.aether.feature.wallpapers.ui.WallpaperPreviewScreen
import dev.aether.feature.wallpapers.ui.WallpapersScreen
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.ui.WidgetStudioScreen
import dev.aether.feature.widgets.ui.WidgetsScreen

private enum class AetherTab(val label: String, val icon: ImageVector) {
    Wallpapers("Wallpapers", Icons.Rounded.Wallpaper),
    Widgets("Widgets", Icons.Rounded.GridView),
    Themes("Themes", Icons.Rounded.Layers)
}

private sealed interface MtzStudioTarget {
    data object CreateNew : MtzStudioTarget
    data class Edit(val theme: ThemePackage) : MtzStudioTarget
}

@Composable
fun AetherRoot(
    container: AppContainer,
    routeRequestSeq: Long = 0L,
    routeTargetTab: Int = 0,
    externalBannerSeq: Long = 0L,
    externalBannerMessage: String = "",
    externalBannerTone: AetherBannerTone = AetherBannerTone.INFO,
    replaceAppWidgetId: Int? = null,
    replaceSlotName: String? = null,
    onClearReplaceTarget: () -> Unit = {},
    onRevealSystemWallpaperChange: (Boolean) -> Unit = {}
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showShizukuSheet by remember { mutableStateOf(false) }
    var previewWallpaper by remember { mutableStateOf<WallpaperItem?>(null) }
    var lastPreviewWallpaper by remember { mutableStateOf<WallpaperItem?>(null) }
    if (previewWallpaper != null) lastPreviewWallpaper = previewWallpaper
    var studioWidget by remember { mutableStateOf<WidgetBundleRecord?>(null) }
    var lastStudioWidget by remember { mutableStateOf<WidgetBundleRecord?>(null) }
    if (studioWidget != null) lastStudioWidget = studioWidget
    var mtzStudioTarget by remember { mutableStateOf<MtzStudioTarget?>(null) }
    var lastMtzStudioTarget by remember { mutableStateOf<MtzStudioTarget?>(null) }
    if (mtzStudioTarget != null) lastMtzStudioTarget = mtzStudioTarget
    var isSelectionModeActive by remember { mutableStateOf(false) }
    val wallpaperImportEvents = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val widgetImportEvents = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val themeImportEvents = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }

    var studioDirty by remember { mutableStateOf(false) }
    var studioBusy by remember { mutableStateOf(false) }
    var pendingRouteTab by remember { mutableStateOf<Int?>(null) }
    val applyRoute: (Int) -> Unit = { tab ->
        selectedTabIndex = tab.coerceIn(0, AetherTab.entries.lastIndex)
        previewWallpaper = null
        studioWidget = null
        mtzStudioTarget = null
        showShizukuSheet = false
        isSelectionModeActive = false
    }
    var banner by remember { mutableStateOf<AetherBannerState?>(null) }
    var bannerSeq by remember { mutableLongStateOf(1L) }
    val showBanner: (String, AetherBannerTone) -> Unit = { msg, tone ->
        banner = AetherBannerState(id = bannerSeq++, message = msg, tone = tone)
    }
    LaunchedEffect(routeRequestSeq) {
        if (routeRequestSeq > 0L) {
            when {
                studioBusy -> showBanner("Wait for .mtz build to finish", AetherBannerTone.INFO)
                studioDirty -> pendingRouteTab = routeTargetTab
                else -> applyRoute(routeTargetTab)
            }
        }
    }
    LaunchedEffect(externalBannerSeq) {
        if (externalBannerSeq > 0L && externalBannerMessage.isNotBlank()) {
            showBanner(externalBannerMessage, externalBannerTone)
        }
    }
    LaunchedEffect(banner?.id) {
        val current = banner ?: return@LaunchedEffect
        delay(2400L)
        if (banner?.id == current.id) banner = null
    }
    val tabStateHolder = rememberSaveableStateHolder()

    LaunchedEffect(Unit) {
        container.widgets.bundles.first()
        container.widgets.config.first()
        container.themes.themes.first()
        container.themes.config.first()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val shizukuState by container.shizuku.state.collectAsStateWithLifecycle()
    val updateState by container.updater.state.collectAsStateWithLifecycle()
    val showUpdateSheet by container.updater.showSheet.collectAsStateWithLifecycle()
    val wallpaperItems by container.wallpapers.items.collectAsStateWithLifecycle(initialValue = emptyList())
    val wallpaperConfig by container.wallpapers.config.collectAsStateWithLifecycle(
        initialValue = WallpaperConfig()
    )

    LaunchedEffect(Unit) {
        container.updater.cleanupOldApks()
        container.updater.checkForUpdates(manual = false)
    }

    LaunchedEffect(shizukuState) {
        if (shizukuState is ShizukuState.Connected) {
            container.themes.cleanupLegacyAccessibilityGuard()
        }
    }

    val hasAvailableUpdate = updateState is UpdateUiState.Available ||
        updateState is UpdateUiState.Downloading ||
        updateState is UpdateUiState.Verifying ||
        updateState is UpdateUiState.Installing
    val isCheckingUpdates = updateState is UpdateUiState.Checking
    val updateStatusLabel = when (val s = updateState) {
        is UpdateUiState.Available -> s.release.tagName
        is UpdateUiState.Downloading -> "${(s.progress * 100f).toInt().coerceIn(0, 100)}%"
        is UpdateUiState.Verifying -> "Verifying"
        is UpdateUiState.Installing -> "Installing"
        UpdateUiState.Checking -> "Checking"
        else -> "v${BuildConfig.VERSION_NAME}"
    }

    var isAetherWallpaperLive by remember {
        mutableStateOf(container.wallpapers.isSystemAetherWallpaperActive())
    }
    var revealSystemWallpaper by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAetherWallpaperLive = container.wallpapers.isSystemAetherWallpaperActive()
                scope.launch {
                    container.updater.checkForUpdates(manual = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(previewWallpaper, studioWidget, mtzStudioTarget) {
        if (previewWallpaper != null || studioWidget != null || mtzStudioTarget != null) {
            isSelectionModeActive = false
        }
    }
    LaunchedEffect(wallpaperConfig.activeWallpaperId, studioWidget) {
        isAetherWallpaperLive = container.wallpapers.isSystemAetherWallpaperActive()
        if (studioWidget == null && revealSystemWallpaper) {
            revealSystemWallpaper = false
            onRevealSystemWallpaperChange(false)
        }
    }

    val activeWallpaper = remember(wallpaperItems, wallpaperConfig.activeWallpaperId, isAetherWallpaperLive) {
        if (!isAetherWallpaperLive) {
            null
        } else {
            wallpaperItems.firstOrNull { it.id == wallpaperConfig.activeWallpaperId }
        }
    }

    val activeWallpaperColorMatrix = remember(activeWallpaper?.id, wallpaperConfig.adjustmentsByWallpaperId) {
        val adj = activeWallpaper?.let { wallpaperConfig.adjustmentsFor(it.id) }
        if (adj != null && !adj.isDefault) {
            WallpaperColorMath.buildColorMatrixValues(adj)
        } else {
            null
        }
    }

    val pillTone = when (shizukuState) {
        is ShizukuState.Connected -> ShizukuPillTone.Connected
        ShizukuState.Connecting, ShizukuState.Unauthorized -> ShizukuPillTone.Attention
        ShizukuState.Unavailable -> ShizukuPillTone.Offline
    }
    val showShizukuPill = shizukuState == ShizukuState.Unauthorized ||
        shizukuState == ShizukuState.Unavailable
    val shizukuStatusLabel = when (shizukuState) {
        is ShizukuState.Connected -> "Connected"
        ShizukuState.Connecting -> "Connecting"
        ShizukuState.Unauthorized -> "Unauthorized"
        ShizukuState.Unavailable -> "Inactive"
    }

    val rootAppContext = LocalContext.current.applicationContext
    val isShizukuConnected = shizukuState is ShizukuState.Connected
    val filePickerBackend = remember(rootAppContext, isShizukuConnected) {
        AetherFileScanner.createBackend(
            context = rootAppContext,
            shizuku = container.shizuku,
            isShizukuConnected = isShizukuConnected
        )
    }

    val tabs = remember { AetherTab.entries }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tabs[selectedTabIndex],
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (revealSystemWallpaper) 0f else 1f },
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val enterSlide = slideInHorizontally(AetherMotion.tabSlide()) { w ->
                    if (forward) (w * 0.06f).toInt() else -(w * 0.06f).toInt()
                }
                val exitSlide = slideOutHorizontally(AetherMotion.tabSlide()) { w ->
                    if (forward) -(w * 0.04f).toInt() else (w * 0.04f).toInt()
                }
                (fadeIn(animationSpec = AetherMotion.tabFadeIn()) + enterSlide) togetherWith
                    (fadeOut(animationSpec = AetherMotion.tabFadeOut()) + exitSlide)
            },
            label = "tabContent"
        ) { tab ->
            tabStateHolder.SaveableStateProvider(key = tab.name) {
                when (tab) {
                    AetherTab.Wallpapers -> WallpapersScreen(
                        repository = container.wallpapers,
                        onSelectWallpaper = { previewWallpaper = it },
                        onBanner = showBanner,
                        importEvents = wallpaperImportEvents,
                        onSelectionModeChange = { isSelectionModeActive = it }
                    )

                    AetherTab.Widgets -> WidgetsScreen(
                        repository = container.widgets,
                        onSelectWidget = { studioWidget = it },
                        onBanner = showBanner,
                        importEvents = widgetImportEvents,
                        filePickerBackend = filePickerBackend,
                        onSelectionModeChange = { isSelectionModeActive = it },
                        replaceAppWidgetId = replaceAppWidgetId,
                        replaceSlotName = replaceSlotName,
                        onClearReplaceTarget = onClearReplaceTarget
                    )

                    AetherTab.Themes -> ThemesScreen(
                        repository = container.themes,
                        shizukuTone = pillTone,
                        showShizukuPill = showShizukuPill,
                        shizukuStatusLabel = shizukuStatusLabel,
                        onShizukuClick = {
                            container.shizuku.refreshStatus(showToastOnCheck = true)
                            showShizukuSheet = true
                        },
                        onOpenMtzStudio = { pkg ->
                            mtzStudioTarget = if (pkg == null) {
                                MtzStudioTarget.CreateNew
                            } else {
                                MtzStudioTarget.Edit(pkg)
                            }
                        },
                        updateStatusLabel = updateStatusLabel,
                        hasAvailableUpdate = hasAvailableUpdate,
                        isCheckingUpdates = isCheckingUpdates,
                        onCheckForUpdates = {
                            if (container.updater.openUpdateSheetIfAvailable()) {
                                return@ThemesScreen
                            }
                            scope.launch {
                                when (val outcome = container.updater.checkForUpdates(manual = true)) {
                                    is UpdateCheckOutcome.UpdateAvailable -> Unit
                                    UpdateCheckOutcome.UpToDate,
                                    UpdateCheckOutcome.NoReleasesYet ->
                                        showBanner(
                                            "Aether v${BuildConfig.VERSION_NAME} is up to date",
                                            AetherBannerTone.SUCCESS
                                        )
                                    is UpdateCheckOutcome.Failed ->
                                        showBanner(outcome.message, AetherBannerTone.ERROR)
                                    UpdateCheckOutcome.SkippedCooldown -> Unit
                                }
                            }
                        },
                        onBanner = showBanner,
                        onThemeImported = { theme ->
                            importBundledThemeWidgetsBanner(container, theme.title, File(theme.filePath))
                        },
                        onRestoreThemeWidgets = { theme ->
                            importBundledThemeWidgetsBanner(
                                container = container,
                                themeTitle = theme.title,
                                mtzFile = File(theme.filePath),
                                isRestore = true
                            )
                        },
                        importEvents = themeImportEvents,
                        filePickerBackend = filePickerBackend,
                        onSelectionModeChange = { isSelectionModeActive = it }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = !isSelectionModeActive,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { alpha = if (revealSystemWallpaper) 0f else 1f },
            enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                slideInVertically(AetherMotion.offsetSpring()) { it / 2 },
            exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                slideOutVertically(AetherMotion.offsetSpring()) { it / 2 }
        ) {
            FrostedBottomBar(
                items = remember { tabs.map { BottomTabItem(it.label, it.icon) } },
                selectedIndex = selectedTabIndex,
                onSelect = {
                    isSelectionModeActive = false
                    selectedTabIndex = it
                },
                fabIcon = Icons.Rounded.Add,
                fabContentDescription = when (tabs[selectedTabIndex]) {
                    AetherTab.Wallpapers -> "Import Wallpaper"
                    AetherTab.Widgets -> "Import Widget"
                    AetherTab.Themes -> "Import Theme"
                },
                onFabClick = {
                    if (previewWallpaper == null && studioWidget == null && mtzStudioTarget == null && !isSelectionModeActive) {
                        when (tabs[selectedTabIndex]) {
                            AetherTab.Wallpapers -> wallpaperImportEvents.tryEmit(Unit)
                            AetherTab.Widgets -> widgetImportEvents.tryEmit(Unit)
                            AetherTab.Themes -> themeImportEvents.tryEmit(Unit)
                        }
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = previewWallpaper != null,
            // Full-screen overlay: stop taps in empty areas from reaching the screen behind it
            modifier = Modifier.pointerInput(Unit) {},
            enter = fadeIn(AetherMotion.standardSpring()) + scaleIn(
                initialScale = 0.96f,
                animationSpec = AetherMotion.standardSpring()
            ),
            exit = fadeOut(AetherMotion.standardSpring()) + scaleOut(
                targetScale = 0.96f,
                animationSpec = AetherMotion.standardSpring()
            )
        ) {
            lastPreviewWallpaper?.let { item ->
                WallpaperPreviewScreen(
                    item = item,
                    config = wallpaperConfig,
                    repository = container.wallpapers,
                    onClose = { previewWallpaper = null },
                    onBanner = showBanner
                )
            }
        }

        AnimatedVisibility(
            visible = studioWidget != null,
            // Full-screen overlay: stop taps in empty areas from reaching the screen behind it
            modifier = Modifier.pointerInput(Unit) {},
            enter = fadeIn(AetherMotion.standardSpring()) + scaleIn(
                initialScale = 0.96f,
                animationSpec = AetherMotion.standardSpring()
            ),
            exit = fadeOut(AetherMotion.standardSpring()) + scaleOut(
                targetScale = 0.96f,
                animationSpec = AetherMotion.standardSpring()
            )
        ) {
            lastStudioWidget?.let { bundle ->
                val appContext = LocalContext.current.applicationContext
                WidgetStudioScreen(
                    bundle = bundle,
                    repository = container.widgets,
                    activeWallpaperPath = activeWallpaper?.filePath,
                    activeWallpaperIsVideo = activeWallpaper?.type == WallpaperType.VIDEO,
                    activeWallpaperColorMatrix = activeWallpaperColorMatrix,
                    onClose = {
                        revealSystemWallpaper = false
                        onRevealSystemWallpaperChange(false)
                        studioWidget = null
                    },
                    onBanner = showBanner,
                    onDirtyChange = { studioDirty = it },
                    onRevealSystemWallpaperChange = { show ->
                        revealSystemWallpaper = show
                        onRevealSystemWallpaperChange(show)
                    },
                    wallpaperRefreshKey = if (shizukuState is ShizukuState.Connected) 1 else 0,
                    filePickerBackend = filePickerBackend,
                    onFetchSystemWallpaperFile = {
                        if (shizukuState !is ShizukuState.Connected) return@WidgetStudioScreen null
                        val cacheRoot = appContext.externalCacheDir ?: return@WidgetStudioScreen null
                        val tmpOut = File(cacheRoot, "aether_wp_palette_tmp.img")
                        val candidates = listOf(
                            "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.jpg",
                            "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.png",
                            "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.jpeg",
                            "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.webp"
                        )
                        for (src in candidates) {
                            val res = container.shizuku.copyFile(src, tmpOut.absolutePath)
                            if (res.isSuccess && tmpOut.exists() && tmpOut.length() > 0L) {
                                return@WidgetStudioScreen tmpOut
                            }
                        }
                        runCatching { tmpOut.delete() }
                        null
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = mtzStudioTarget != null,
            // Full-screen overlay: stop taps in empty areas from reaching the screen behind it
            modifier = Modifier.pointerInput(Unit) {},
            enter = fadeIn(AetherMotion.standardSpring()) + scaleIn(
                initialScale = 0.96f,
                animationSpec = AetherMotion.standardSpring()
            ),
            exit = fadeOut(AetherMotion.standardSpring()) + scaleOut(
                targetScale = 0.96f,
                animationSpec = AetherMotion.standardSpring()
            )
        ) {
            lastMtzStudioTarget?.let { target ->
                val studioBundles by container.widgets.bundles.collectAsStateWithLifecycle(
                    initialValue = container.widgets.lastBundles
                )
                val attachableWidgets = remember(studioBundles) {
                    studioBundles.map { b ->
                        val sizePart = "${b.canvasWidth.toInt()}×${b.canvasHeight.toInt()}"
                        val sub = if (!b.groupName.isNullOrBlank()) "${b.groupName} · $sizePart" else sizePart
                        AttachableWidgetOption(id = b.id, name = b.name, subtitle = sub)
                    }
                }
                MtzStudioScreen(
                    sourceTheme = (target as? MtzStudioTarget.Edit)?.theme,
                    repository = container.themes,
                    isShizukuConnected = shizukuState is ShizukuState.Connected,
                    onClose = { mtzStudioTarget = null },
                    onBanner = showBanner,
                    onDirtyChange = { studioDirty = it },
                    onBusyChange = { studioBusy = it },
                    filePickerBackend = filePickerBackend,
                    availableWidgets = attachableWidgets,
                    onExportWidgetsForAttach = { ids, stageDir ->
                        container.widgets.exportBundlesForMtzAttach(ids, stageDir)
                    }
                )
            }
        }

        val bannerBottomOffset = when {
            mtzStudioTarget != null -> 88.dp
            previewWallpaper != null -> 84.dp
            studioWidget != null -> 24.dp
            else -> 90.dp
        }
        FrostedStatusBanner(
            banner = banner,
            bottomOffset = bannerBottomOffset,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        DiscardChangesSheet(
            visible = pendingRouteTab != null,
            onKeepEditing = { pendingRouteTab = null },
            onDiscard = {
                if (studioBusy) {
                    pendingRouteTab = null
                    showBanner("Wait for .mtz build to finish", AetherBannerTone.INFO)
                    return@DiscardChangesSheet
                }
                val tab = pendingRouteTab
                pendingRouteTab = null
                studioDirty = false
                if (tab != null) {
                    onRevealSystemWallpaperChange(false)
                    revealSystemWallpaper = false
                    applyRoute(tab)
                }
            }
        )

        ShizukuSheet(
            visible = showShizukuSheet,
            state = shizukuState,
            shizuku = container.shizuku,
            onDismiss = { showShizukuSheet = false }
        )

        UpdateAvailableSheet(
            visible = showUpdateSheet,
            state = updateState,
            currentVersionName = BuildConfig.VERSION_NAME,
            isShizukuConnected = shizukuState is ShizukuState.Connected,
            onUpdate = { release -> container.updater.installCachedOrDownload(release) },
            onCancelDownload = { container.updater.cancelDownload() },
            onLater = { container.updater.dismissSheet(rememberDismissal = false) },
            onSkipVersion = { container.updater.dismissSheet(rememberDismissal = true) }
        )
    }
}

internal suspend fun importBundledThemeWidgetsBanner(
    container: AppContainer,
    themeTitle: String,
    mtzFile: File,
    isRestore: Boolean = false
): Pair<String, AetherBannerTone> {
    val result = container.widgets.importBundledWidgetsFromMtz(mtzFile, groupName = themeTitle)
    val summary = result.getOrElse { err ->
        val detail = err.message?.take(60)?.takeIf { it.isNotBlank() }
            ?: if (isRestore) "restore failed" else "widget import failed"
        return (if (isRestore) detail else "Imported '$themeTitle' · $detail") to AetherBannerTone.ERROR
    }

    if (isRestore) {
        val parts = mutableListOf<String>()
        if (summary.importedCount > 0) {
            val wLabel = if (summary.importedCount == 1) "1 widget" else "${summary.importedCount} widgets"
            parts.add("Restored $wLabel from '$themeTitle'")
        }
        if (summary.duplicateCount > 0) {
            if (summary.importedCount == 0) {
                val wLabel = if (summary.duplicateCount == 1) "1 widget" else "${summary.duplicateCount} widgets"
                parts.add("All $wLabel from '$themeTitle' already in library")
            } else {
                parts.add("${summary.duplicateCount} already in library")
            }
        }
        if (summary.skippedCount > 0) {
            parts.add("${summary.skippedCount} skipped")
        }
        if (parts.isEmpty()) {
            return "No bundled widgets found in '$themeTitle'" to AetherBannerTone.INFO
        }
        val tone = if (summary.importedCount > 0) AetherBannerTone.SUCCESS else AetherBannerTone.INFO
        return parts.joinToString(" · ") to tone
    }

    val parts = mutableListOf<String>()
    if (summary.importedCount > 0) {
        val wLabel = if (summary.importedCount == 1) "1 widget" else "${summary.importedCount} widgets"
        parts.add("+ $wLabel")
    }
    if (summary.duplicateCount > 0) {
        parts.add("${summary.duplicateCount} already in library")
    }
    if (summary.skippedCount > 0) {
        parts.add("${summary.skippedCount} skipped")
    }

    if (parts.isEmpty()) {
        return "Imported '$themeTitle'" to AetherBannerTone.SUCCESS
    }
    val message = if (summary.importedCount > 0 && parts.size == 1) {
        "Imported '$themeTitle' ${parts.first()}"
    } else if (summary.importedCount > 0) {
        "Imported '$themeTitle' ${parts.first()} · ${parts.drop(1).joinToString(" · ")}"
    } else {
        "Imported '$themeTitle' · ${parts.joinToString(" · ")}"
    }
    val tone = if (summary.importedCount > 0) AetherBannerTone.SUCCESS else AetherBannerTone.INFO
    return message to tone
}
