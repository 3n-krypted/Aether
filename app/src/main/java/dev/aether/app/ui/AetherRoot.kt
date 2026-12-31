package dev.aether.app.ui

import android.util.Log
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.app.AppContainer
import dev.aether.app.BuildConfig
import dev.aether.app.update.UpdateCheckOutcome
import dev.aether.app.update.UpdateUiState
import dev.aether.core.designsystem.components.AetherBannerState
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherModalSheetState
import dev.aether.core.designsystem.components.AetherNavItem
import dev.aether.core.designsystem.components.AetherNavigationScaffold
import dev.aether.core.designsystem.components.AetherStatusBanner
import dev.aether.core.designsystem.components.DiscardChangesDialog
import dev.aether.core.designsystem.components.ShizukuPillTone
import dev.aether.core.designsystem.theme.AetherAppearanceConfig
import dev.aether.core.designsystem.theme.AetherColorSource
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherThemeMode
import dev.aether.core.designsystem.theme.rememberReducedMotion
import dev.aether.core.shizuku.ShizukuState
import dev.aether.feature.themes.model.ThemePackage
import dev.aether.feature.themes.studio.AttachableWidgetOption
import dev.aether.feature.themes.ui.MtzStudioScreen
import dev.aether.feature.themes.ui.ThemeLinkedAssetsSummary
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

private enum class AetherTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    Wallpapers("Wallpapers", Icons.Outlined.Wallpaper, Icons.Rounded.Wallpaper),
    Widgets("Widgets", Icons.Outlined.GridView, Icons.Rounded.GridView),
    Themes("Themes", Icons.Outlined.Layers, Icons.Rounded.Layers)
}

private sealed interface MtzStudioTarget {
    data object CreateNew : MtzStudioTarget
    data class Edit(val theme: ThemePackage) : MtzStudioTarget
}

private sealed interface PendingOverlayClose {
    data object WidgetStudio : PendingOverlayClose
    data object MtzStudio : PendingOverlayClose
}

private val PREDICTIVE_BACK_CORNER_SHAPE = RoundedCornerShape(16.dp)

private fun Modifier.predictiveBackLayer(
    progressProvider: () -> Float,
    edgeProvider: () -> Int
): Modifier = graphicsLayer {
    val p = progressProvider().coerceIn(0f, 1f)
    if (p > 0.0001f) {
        val dir = if (edgeProvider() == BackEventCompat.EDGE_LEFT) 1f else -1f
        translationX = dir * size.width * p
        shape = PREDICTIVE_BACK_CORNER_SHAPE
        clip = true
        shadowElevation = (20f * (1f - p * 0.4f)).dp.toPx()
        alpha = 1f
    } else {
        translationX = 0f
        shape = RectangleShape
        clip = false
        shadowElevation = 0f
        alpha = 1f
    }
}

// Consumes unconsumed background touches in the Main pass so taps cannot bleed to tabs underneath.
private fun Modifier.consumeOverlayTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            event.changes.forEach { change ->
                if (!change.isConsumed) change.consume()
            }
        }
    }
}

@Composable
fun AetherRoot(
    container: AppContainer,
    appearance: AetherAppearanceConfig = AetherAppearanceConfig(),
    onThemeModeChange: (AetherThemeMode) -> Unit = {},
    onColorSourceChange: (AetherColorSource) -> Unit = {},
    routeRequestSeq: Long = 0L,
    routeTargetTab: Int = 0,
    externalBannerSeq: Long = 0L,
    externalBannerMessage: String = "",
    externalBannerTone: AetherBannerTone = AetherBannerTone.INFO,
    replaceAppWidgetId: Int? = null,
    replaceSlotName: String? = null,
    onClearReplaceTarget: () -> Unit = {},
    isWindowTranslucent: Boolean = false,
    onRevealSystemWallpaperChange: (Boolean) -> Unit = {}
) {
    val reducedMotion = rememberReducedMotion()
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showShizukuSheet by remember { mutableStateOf(false) }
    var showAetherEngineSheet by remember { mutableStateOf(false) }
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
    var revealSystemWallpaper by remember { mutableStateOf(false) }
    var widgetOverlaySettled by remember { mutableStateOf(false) }
    val wallpaperImportEvents = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val widgetImportEvents = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val themeImportEvents = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }

    var studioDirty by remember { mutableStateOf(false) }
    var studioBusy by remember { mutableStateOf(false) }
    var pendingRouteTab by remember { mutableStateOf<Int?>(null) }
    var pendingOverlayClose by remember { mutableStateOf<PendingOverlayClose?>(null) }
    val previewBackProgress = remember { Animatable(0f) }
    var previewBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var previewBackCommitted by remember { mutableStateOf(false) }
    val widgetBackProgress = remember { Animatable(0f) }
    var widgetBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var widgetBackCommitted by remember { mutableStateOf(false) }
    val mtzBackProgress = remember { Animatable(0f) }
    var mtzBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var mtzBackCommitted by remember { mutableStateOf(false) }
    val widgetBackIdle by remember {
        derivedStateOf { widgetBackProgress.value <= 0.0001f }
    }
    // Only reveal the live system wallpaper while Widget Studio is settled and not animating/swiping.
    val effectiveRevealSystemWallpaper = revealSystemWallpaper &&
        studioWidget != null &&
        widgetOverlaySettled &&
        widgetBackIdle &&
        !widgetBackCommitted
    val clearWindowCanvas = effectiveRevealSystemWallpaper && isWindowTranslucent
    val latestOnRevealWallpaper by rememberUpdatedState(onRevealSystemWallpaperChange)
    LaunchedEffect(effectiveRevealSystemWallpaper) {
        latestOnRevealWallpaper(effectiveRevealSystemWallpaper)
    }
    var pendingAfterSheetJob by remember { mutableStateOf<Job?>(null) }
    val applyRoute: (Int) -> Unit = remember(container.updater) {
        { tab ->
            pendingAfterSheetJob?.cancel()
            pendingAfterSheetJob = null
            selectedTabIndex = tab.coerceIn(0, AetherTab.entries.lastIndex)
            previewWallpaper = null
            studioWidget = null
            mtzStudioTarget = null
            studioDirty = false
            showShizukuSheet = false
            showSettingsSheet = false
            showAetherEngineSheet = false
            container.updater.dismissSheet(rememberDismissal = false)
            isSelectionModeActive = false
            if (revealSystemWallpaper) {
                revealSystemWallpaper = false
                latestOnRevealWallpaper(false)
            }
        }
    }
    var banner by remember { mutableStateOf<AetherBannerState?>(null) }
    var bannerSeq by remember { mutableLongStateOf(1L) }
    val showBanner: (String, AetherBannerTone) -> Unit = remember {
        { msg, tone ->
            banner = AetherBannerState(id = bannerSeq++, message = msg, tone = tone)
        }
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
        container.updater.cleanupOldApks()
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
    val themePackages by container.themes.themes.collectAsStateWithLifecycle(
        initialValue = container.themes.lastThemes
    )
    val widgetBundles by container.widgets.bundles.collectAsStateWithLifecycle(
        initialValue = container.widgets.lastBundles
    )
    val widgetConfig by container.widgets.config.collectAsStateWithLifecycle(
        initialValue = container.widgets.lastConfig
    )
    var lastBackfillFingerprint by remember { mutableStateOf("") }
    LaunchedEffect(themePackages) {
        if (themePackages.isEmpty()) return@LaunchedEffect
        val fingerprint = themePackages.joinToString("|") { "${it.id}:${it.title}:${it.fileSizeBytes}" }
        if (fingerprint == lastBackfillFingerprint) return@LaunchedEffect
        lastBackfillFingerprint = fingerprint
        container.widgets.backfillThemeLinks(themePackages.map { it.id to it.title })
        container.wallpapers.backfillThemeLinks(
            themePackages.map { Triple(it.id, it.title, File(it.filePath)) }
        )
    }

    var shizukuWallpaperEpoch by remember { mutableIntStateOf(0) }
    LaunchedEffect(shizukuState) {
        if (shizukuState is ShizukuState.Connected) {
            shizukuWallpaperEpoch++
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

    var isAetherWallpaperLive by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isAetherWallpaperLive = withContext(Dispatchers.IO) {
            container.wallpapers.isSystemAetherWallpaperActive()
        }
    }

    // Single lifecycle-scoped update check (deduplicates cold-start double call)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    isAetherWallpaperLive = withContext(Dispatchers.IO) {
                        container.wallpapers.isSystemAetherWallpaperActive()
                    }
                    container.updater.checkForUpdates(manual = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(previewWallpaper) {
        if (previewWallpaper != null) {
            isSelectionModeActive = false
            previewBackCommitted = false
            previewBackProgress.snapTo(0f)
        }
    }
    LaunchedEffect(studioWidget) {
        if (studioWidget != null) {
            isSelectionModeActive = false
            widgetBackCommitted = false
            widgetBackProgress.snapTo(0f)
        }
    }
    LaunchedEffect(mtzStudioTarget) {
        if (mtzStudioTarget != null) {
            isSelectionModeActive = false
            mtzBackCommitted = false
            mtzBackProgress.snapTo(0f)
        }
    }
    LaunchedEffect(wallpaperConfig.activeWallpaperId, studioWidget) {
        isAetherWallpaperLive = withContext(Dispatchers.IO) {
            container.wallpapers.isSystemAetherWallpaperActive()
        }
        if (studioWidget == null && revealSystemWallpaper) {
            revealSystemWallpaper = false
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
    val settingsNeedsAttention = hasAvailableUpdate || showShizukuPill

    val runAfterActiveSheetCloses: (() -> Unit) -> Unit = remember(scope) {
        { action ->
            pendingAfterSheetJob?.cancel()
            if (!AetherModalSheetState.isAnySheetOpen) {
                pendingAfterSheetJob = null
                action()
            } else {
                pendingAfterSheetJob = scope.launch {
                    val closed = withTimeoutOrNull(350L) {
                        snapshotFlow { AetherModalSheetState.activeSheetCount }.first { it == 0 }
                        true
                    } == true
                    if (closed && AetherModalSheetState.activeSheetCount == 0) {
                        action()
                    }
                    pendingAfterSheetJob = null
                }
            }
        }
    }

    val handleOpenShizuku: () -> Unit = remember(container.shizuku) {
        {
            container.shizuku.refreshStatus(showToastOnCheck = true)
            showShizukuSheet = true
        }
    }

    val handleCheckForUpdates: () -> Unit = remember(container.updater, scope) {
        {
            if (!container.updater.openUpdateSheetIfAvailable()) {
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
            }
        }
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
    val navItems = remember { tabs.map { AetherNavItem(it.label, it.icon, it.selectedIcon) } }
    val hasOpenOverlay = previewWallpaper != null || studioWidget != null || mtzStudioTarget != null
    val showNavChrome = !isSelectionModeActive
    val latestPreviewOpen by rememberUpdatedState(previewWallpaper != null)
    val latestStudioOpen by rememberUpdatedState(studioWidget != null)
    val latestMtzOpen by rememberUpdatedState(mtzStudioTarget != null)
    val activeBackProgressProvider: () -> Float = remember {
        {
            when {
                latestPreviewOpen -> previewBackProgress.value
                latestStudioOpen -> widgetBackProgress.value
                latestMtzOpen -> mtzBackProgress.value
                else -> 0f
            }.coerceIn(0f, 1f)
        }
    }
    val activeBackEdgeProvider: () -> Int = remember {
        {
            when {
                latestPreviewOpen -> previewBackEdge
                latestStudioOpen -> widgetBackEdge
                latestMtzOpen -> mtzBackEdge
                else -> BackEventCompat.EDGE_LEFT
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (clearWindowCanvas) {
                    // Explicitly clear the translucent buffer each frame so moving elements never smear.
                    Modifier.drawBehind {
                        drawRect(color = Color.Transparent, blendMode = BlendMode.Clear)
                    }
                } else {
                    Modifier.background(MaterialTheme.colorScheme.surface)
                }
            )
    ) {
        AetherNavigationScaffold(
            items = navItems,
            selectedIndex = selectedTabIndex,
            onSelect = {
                pendingAfterSheetJob?.cancel()
                pendingAfterSheetJob = null
                isSelectionModeActive = false
                selectedTabIndex = it
            },
            showChrome = showNavChrome,
            fabIcon = Icons.Rounded.Add,
            fabContentDescription = when (tabs[selectedTabIndex]) {
                AetherTab.Wallpapers -> "Import wallpaper"
                AetherTab.Widgets -> "Add widget"
                AetherTab.Themes -> "Add theme"
            },
            onFabClick = {
                if (!hasOpenOverlay && !isSelectionModeActive) {
                    when (tabs[selectedTabIndex]) {
                        AetherTab.Wallpapers -> wallpaperImportEvents.tryEmit(Unit)
                        AetherTab.Widgets -> widgetImportEvents.tryEmit(Unit)
                        AetherTab.Themes -> themeImportEvents.tryEmit(Unit)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (hasOpenOverlay) {
                        Modifier
                            .clearAndSetSemantics {}
                            .focusProperties { canFocus = false }
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    alpha = if (clearWindowCanvas) 0f else 1f
                    val p = if (!reducedMotion && hasOpenOverlay) activeBackProgressProvider() else 0f
                    if (p > 0.0001f) {
                        if (activeBackEdgeProvider() == BackEventCompat.EDGE_LEFT) {
                            translationX = -size.width * 0.16f * (1f - p)
                            scaleX = 1f
                            scaleY = 1f
                        } else {
                            val s = 0.985f + 0.015f * p
                            translationX = 0f
                            scaleX = s
                            scaleY = s
                        }
                    } else {
                        translationX = 0f
                        scaleX = 1f
                        scaleY = 1f
                    }
                }
        ) { navPadding ->
            val bottomPadding = navPadding.calculateBottomPadding()
            AnimatedContent(
                targetState = tabs[selectedTabIndex],
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface),
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(120)) togetherWith fadeOut(tween(80))
                    } else {
                        // Sequential M3 fade-through avoids overlapping top bars and card ghosting on tab switches.
                        val forward = targetState.ordinal >= initialState.ordinal
                        val enterSlide = slideInHorizontally(AetherMotion.tabSlide()) { w ->
                            if (forward) (w * 0.04f).toInt() else -(w * 0.04f).toInt()
                        }
                        (fadeIn(animationSpec = tween(durationMillis = 180, delayMillis = 60, easing = FastOutSlowInEasing)) + enterSlide) togetherWith
                            fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing))
                    }
                },
                label = "tabContent"
            ) { tab ->
                tabStateHolder.SaveableStateProvider(key = tab.name) {
                    when (tab) {
                        AetherTab.Wallpapers -> WallpapersScreen(
                            repository = container.wallpapers,
                            onSelectWallpaper = { item ->
                                runAfterActiveSheetCloses { previewWallpaper = item }
                            },
                            onOpenSettings = { showSettingsSheet = true },
                            settingsNeedsAttention = settingsNeedsAttention,
                            bottomContentPadding = bottomPadding,
                            onBanner = showBanner,
                            importEvents = wallpaperImportEvents,
                            onSelectionModeChange = { isSelectionModeActive = it }
                        )

                        AetherTab.Widgets -> WidgetsScreen(
                            repository = container.widgets,
                            onSelectWidget = { widget ->
                                runAfterActiveSheetCloses { studioWidget = widget }
                            },
                            onOpenSettings = { showSettingsSheet = true },
                            onOpenAetherEngine = { showAetherEngineSheet = true },
                            settingsNeedsAttention = settingsNeedsAttention,
                            bottomContentPadding = bottomPadding,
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
                            onShizukuClick = handleOpenShizuku,
                            onOpenSettings = { showSettingsSheet = true },
                            settingsNeedsAttention = settingsNeedsAttention,
                            bottomContentPadding = bottomPadding,
                            onOpenMtzStudio = { pkg ->
                                runAfterActiveSheetCloses {
                                    mtzStudioTarget = if (pkg == null) {
                                        MtzStudioTarget.CreateNew
                                    } else {
                                        MtzStudioTarget.Edit(pkg)
                                    }
                                }
                            },
                            onBanner = showBanner,
                            onThemeImported = { theme ->
                                importBundledThemeExtrasBanner(
                                    container = container,
                                    themeTitle = theme.title,
                                    mtzFile = File(theme.filePath),
                                    sourceThemeId = theme.id
                                )
                            },
                            onThemeApplied = { theme ->
                                val swap = container.widgets.switchPinnedWidgetsForTheme(theme.id)
                                when {
                                    swap.swappedCount <= 0 -> null
                                    swap.unmatchedCount > 0 ->
                                        "Swapped ${swap.swappedCount}/${swap.totalPinnedCount} widgets"
                                    else ->
                                        "Swapped ${swap.swappedCount} ${if (swap.swappedCount == 1) "widget" else "widgets"}"
                                }
                            },
                            onRestoreThemeWidgets = { theme ->
                                importBundledThemeWidgetsBanner(
                                    container = container,
                                    themeTitle = theme.title,
                                    mtzFile = File(theme.filePath),
                                    sourceThemeId = theme.id,
                                    isRestore = true
                                )
                            },
                            onRestoreThemeLiveWallpapers = { theme ->
                                importBundledThemeLiveWallpapersBanner(
                                    container = container,
                                    themeTitle = theme.title,
                                    mtzFile = File(theme.filePath),
                                    sourceThemeId = theme.id,
                                    isRestore = true
                                )
                            },
                            linkedAssetsForThemes = { targetThemeIds ->
                                val linkedWidgets = widgetBundles.filter { it.sourceThemeId in targetThemeIds }
                                val linkedWidgetIds = linkedWidgets.mapTo(mutableSetOf()) { it.id }
                                val pinnedCount = widgetConfig.instanceBindings.values.count { it in linkedWidgetIds }
                                val linkedWallpapers = wallpaperItems.filter { it.sourceThemeId in targetThemeIds }
                                val hasActiveWp = isAetherWallpaperLive &&
                                    linkedWallpapers.any { it.id == wallpaperConfig.activeWallpaperId }
                                ThemeLinkedAssetsSummary(
                                    widgetCount = linkedWidgets.size,
                                    pinnedWidgetCount = pinnedCount,
                                    wallpaperCount = linkedWallpapers.size,
                                    hasActiveWallpaper = hasActiveWp
                                )
                            },
                            onDeleteThemes = { themeIds, deleteWidgets, deleteWallpapers ->
                                val idSet = themeIds.toSet()
                                val deletedTitles = themePackages.filter { it.id in idSet }.map { it.title }
                                val widgetIdsToDelete = if (deleteWidgets) {
                                    widgetBundles.filter { it.sourceThemeId in idSet }.map { it.id }
                                } else emptyList()
                                val wallpaperIdsToDelete = if (deleteWallpapers) {
                                    wallpaperItems.filter { it.sourceThemeId in idSet }.map { it.id }
                                } else emptyList()
                                container.themes.deleteMany(idSet)
                                if (widgetIdsToDelete.isNotEmpty()) {
                                    container.widgets.deleteMany(widgetIdsToDelete)
                                }
                                if (wallpaperIdsToDelete.isNotEmpty()) {
                                    container.wallpapers.deleteMany(wallpaperIdsToDelete)
                                }
                                val parts = mutableListOf<String>()
                                if (themeIds.size == 1 && deletedTitles.size == 1) {
                                    parts.add("Deleted '${deletedTitles.first()}'")
                                } else {
                                    val tLabel = if (themeIds.size == 1) "theme" else "themes"
                                    parts.add("Deleted ${themeIds.size} $tLabel")
                                }
                                if (widgetIdsToDelete.isNotEmpty()) {
                                    val wLabel = if (widgetIdsToDelete.size == 1) "1 widget" else "${widgetIdsToDelete.size} widgets"
                                    parts.add(wLabel)
                                }
                                if (wallpaperIdsToDelete.isNotEmpty()) {
                                    val wpLabel = if (wallpaperIdsToDelete.size == 1) "1 live wallpaper" else "${wallpaperIdsToDelete.size} live wallpapers"
                                    parts.add(wpLabel)
                                }
                                parts.joinToString(" · ") to AetherBannerTone.INFO
                            },
                            importEvents = themeImportEvents,
                            filePickerBackend = filePickerBackend,
                            onSelectionModeChange = { isSelectionModeActive = it }
                        )
                    }
                }
            }
        }

        if (!clearWindowCanvas && hasOpenOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = activeBackProgressProvider()
                        if (p > 0.0001f && p < 1f) {
                            drawRect(color = Color.Black.copy(alpha = 0.36f * (1f - p)))
                        }
                    }
            )
        }

        AnimatedVisibility(
            visible = previewWallpaper != null,
            enter = if (reducedMotion) {
                fadeIn()
            } else {
                slideInHorizontally(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)) { it }
            },
            exit = if (reducedMotion) {
                fadeOut()
            } else if (previewBackCommitted) {
                ExitTransition.None
            } else {
                slideOutHorizontally(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) { it }
            }
        ) {
            DisposableEffect(Unit) {
                onDispose {
                    if (previewWallpaper == null) {
                        lastPreviewWallpaper = null
                    }
                }
            }
            lastPreviewWallpaper?.let { item ->
                // Placed before the overlay composable so inner sub-panel BackHandlers sit above it in OnBackPressedDispatcher.
                PredictiveBackHandler(
                    enabled = previewWallpaper != null && !AetherModalSheetState.isAnySheetOpen
                ) { progress ->
                    try {
                        progress.collect { backEvent ->
                            previewBackEdge = backEvent.swipeEdge
                            if (!reducedMotion) {
                                previewBackProgress.snapTo((backEvent.progress * 0.85f).coerceIn(0f, 0.85f))
                            }
                        }
                        if (!reducedMotion && previewBackProgress.value > 0f) {
                            previewBackProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                            )
                            previewBackCommitted = true
                        }
                        previewWallpaper = null
                    } catch (ce: CancellationException) {
                        scope.launch {
                            if (reducedMotion) {
                                previewBackProgress.snapTo(0f)
                            } else {
                                previewBackProgress.animateTo(0f, AetherMotion.defaultSpatialSpring())
                            }
                        }
                        throw ce
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .predictiveBackLayer(
                            progressProvider = { previewBackProgress.value },
                            edgeProvider = { previewBackEdge }
                        )
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    // Sibling backdrop catcher prevents bleed-through without intercepting child Final pass.
                    Box(modifier = Modifier.matchParentSize().consumeOverlayTouches())
                    WallpaperPreviewScreen(
                        item = item,
                        config = wallpaperConfig,
                        repository = container.wallpapers,
                        onClose = { previewWallpaper = null },
                        onBanner = showBanner
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = studioWidget != null,
            enter = if (reducedMotion) {
                fadeIn()
            } else {
                slideInHorizontally(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)) { it }
            },
            exit = if (reducedMotion) {
                fadeOut()
            } else if (widgetBackCommitted) {
                ExitTransition.None
            } else {
                slideOutHorizontally(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) { it }
            }
        ) {
            val isWidgetSettled = transition.currentState == EnterExitState.Visible &&
                transition.targetState == EnterExitState.Visible
            LaunchedEffect(isWidgetSettled) {
                widgetOverlaySettled = isWidgetSettled
            }
            DisposableEffect(Unit) {
                onDispose {
                    widgetOverlaySettled = false
                    if (studioWidget == null) {
                        lastStudioWidget = null
                    }
                }
            }
            lastStudioWidget?.let { bundle ->
                val appContext = LocalContext.current.applicationContext
                PredictiveBackHandler(
                    enabled = studioWidget != null && !AetherModalSheetState.isAnySheetOpen
                ) { progress ->
                    try {
                        progress.collect { backEvent ->
                            widgetBackEdge = backEvent.swipeEdge
                            if (!reducedMotion) {
                                val factor = if (studioDirty) 0.22f else 0.85f
                                widgetBackProgress.snapTo((backEvent.progress * factor).coerceIn(0f, factor))
                            }
                        }
                        if (studioDirty) {
                            scope.launch {
                                if (reducedMotion) {
                                    widgetBackProgress.snapTo(0f)
                                } else {
                                    widgetBackProgress.animateTo(0f, AetherMotion.defaultSpatialSpring())
                                }
                            }
                            pendingOverlayClose = PendingOverlayClose.WidgetStudio
                        } else {
                            if (!reducedMotion && widgetBackProgress.value > 0f) {
                                widgetBackProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                                )
                                widgetBackCommitted = true
                            }
                            revealSystemWallpaper = false
                            onRevealSystemWallpaperChange(false)
                            studioWidget = null
                        }
                    } catch (ce: CancellationException) {
                        scope.launch {
                            if (reducedMotion) {
                                widgetBackProgress.snapTo(0f)
                            } else {
                                widgetBackProgress.animateTo(0f, AetherMotion.defaultSpatialSpring())
                            }
                        }
                        throw ce
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .predictiveBackLayer(
                            progressProvider = { widgetBackProgress.value },
                            edgeProvider = { widgetBackEdge }
                        )
                        .background(
                            if (clearWindowCanvas) Color.Transparent else MaterialTheme.colorScheme.surface
                        )
                ) {
                    Box(modifier = Modifier.matchParentSize().consumeOverlayTouches())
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
                        },
                        effectiveRevealSystemWallpaper = clearWindowCanvas,
                        wallpaperRefreshKey = shizukuWallpaperEpoch,
                        filePickerBackend = filePickerBackend,
                        onFetchSystemWallpaperFile = {
                            withContext(Dispatchers.IO) {
                                if (shizukuState !is ShizukuState.Connected) {
                                    Log.d("AetherWpPalette", "Shizuku not connected; skipping privileged wallpaper copy")
                                    return@withContext null
                                }
                                val cacheRoot = appContext.externalCacheDir ?: return@withContext null
                                val tmpOut = File(cacheRoot, "aether_wp_palette_tmp.img")
                                runCatching { if (tmpOut.exists()) tmpOut.delete() }
                                // Mirror WallpaperPaletteExtractor.XIAOMI_HOME_WALLPAPER_CANDIDATES
                                val candidates = listOf(
                                    "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.jpg",
                                    "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.png",
                                    "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.jpeg",
                                    "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper.webp",
                                    "/data/system/theme_magic/users/0/wallpaper/image/home_wallpaper",
                                    "/data/system/theme_magic/users/0/wallpaper/home_wallpaper.jpg",
                                    "/data/system/theme_magic/users/0/wallpaper/home_wallpaper.png",
                                    "/data/system/users/0/wallpaper_orig",
                                    "/data/system/users/0/wallpaper"
                                )
                                val copyErrors = mutableListOf<String>()
                                for (src in candidates) {
                                    val res = container.shizuku.copyFile(src, tmpOut.absolutePath)
                                    if (res.isSuccess && tmpOut.exists() && tmpOut.length() > 0L) {
                                        Log.d("AetherWpPalette", "Shizuku copyFile succeeded: $src (${tmpOut.length()} B)")
                                        return@withContext tmpOut
                                    }
                                    if (res.stderr.isNotBlank()) {
                                        copyErrors.add("$src=${res.stderr.trim().take(80)}")
                                    }
                                }
                                Log.w(
                                    "AetherWpPalette",
                                    "Shizuku copyFile missed all ${candidates.size} candidates; trying shell fallback (${copyErrors.take(3).joinToString("; ")})"
                                )
                                val outQuoted = "'" + tmpOut.absolutePath.replace("'", "'\\''") + "'"
                                val candidateChecks = candidates.joinToString(" ") { path ->
                                    "'" + path.replace("'", "'\\''") + "'"
                                }
                                val script = buildString {
                                    append("OUT=").append(outQuoted).append("; ")
                                    append("for f in ").append(candidateChecks)
                                    append(" /data/system/theme_magic/users/0/wallpaper/image/home_wallpaper*; do ")
                                    append("if [ -f \"\$f\" ] && [ -s \"\$f\" ]; then ")
                                    append("cp -f \"\$f\" \"\$OUT\" && chmod 644 \"\$OUT\" && echo \"COPIED:\$f\" && ls -l \"\$OUT\" && exit 0; ")
                                    append("fi; done; ")
                                    append("ls -la /data/system/theme_magic/users/0/wallpaper/ /data/system/theme_magic/users/0/wallpaper/image/ /data/system/users/0/wallpaper* 2>&1; ")
                                    append("exit 1")
                                }
                                val shellRes = container.shizuku.execShell(script)
                                Log.d(
                                    "AetherWpPalette",
                                    "Shizuku shell fallback exit=${shellRes.exitCode} size=${tmpOut.length()} " +
                                        "stdout=${shellRes.stdout.trim().take(400)} stderr=${shellRes.stderr.trim().take(200)}"
                                )
                                if (shellRes.isSuccess && tmpOut.exists() && tmpOut.length() > 0L) {
                                    return@withContext tmpOut
                                }
                                runCatching { tmpOut.delete() }
                                null
                            }
                        }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = mtzStudioTarget != null,
            enter = if (reducedMotion) {
                fadeIn()
            } else {
                slideInHorizontally(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)) { it }
            },
            exit = if (reducedMotion) {
                fadeOut()
            } else if (mtzBackCommitted) {
                ExitTransition.None
            } else {
                slideOutHorizontally(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) { it }
            }
        ) {
            DisposableEffect(Unit) {
                onDispose {
                    if (mtzStudioTarget == null) {
                        lastMtzStudioTarget = null
                    }
                }
            }
            lastMtzStudioTarget?.let { target ->
                val attachableWidgets = remember(widgetBundles) {
                    widgetBundles.map { b ->
                        val sizePart = "${b.canvasWidth.toInt()}×${b.canvasHeight.toInt()}"
                        val sub = if (!b.groupName.isNullOrBlank()) "${b.groupName} · $sizePart" else sizePart
                        AttachableWidgetOption(id = b.id, name = b.name, subtitle = sub)
                    }
                }
                PredictiveBackHandler(
                    enabled = mtzStudioTarget != null && !AetherModalSheetState.isAnySheetOpen
                ) { progress ->
                    try {
                        progress.collect { backEvent ->
                            mtzBackEdge = backEvent.swipeEdge
                            if (!reducedMotion && !studioBusy) {
                                val factor = if (studioDirty) 0.22f else 0.85f
                                mtzBackProgress.snapTo((backEvent.progress * factor).coerceIn(0f, factor))
                            }
                        }
                        when {
                            studioBusy -> {
                                mtzBackProgress.snapTo(0f)
                                showBanner("Wait for .mtz build to finish", AetherBannerTone.INFO)
                            }
                            studioDirty -> {
                                scope.launch {
                                    if (reducedMotion) {
                                        mtzBackProgress.snapTo(0f)
                                    } else {
                                        mtzBackProgress.animateTo(0f, AetherMotion.defaultSpatialSpring())
                                    }
                                }
                                pendingOverlayClose = PendingOverlayClose.MtzStudio
                            }
                            else -> {
                                if (!reducedMotion && mtzBackProgress.value > 0f) {
                                    mtzBackProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                                    )
                                    mtzBackCommitted = true
                                }
                                mtzStudioTarget = null
                            }
                        }
                    } catch (ce: CancellationException) {
                        scope.launch {
                            if (reducedMotion) {
                                mtzBackProgress.snapTo(0f)
                            } else {
                                mtzBackProgress.animateTo(0f, AetherMotion.defaultSpatialSpring())
                            }
                        }
                        throw ce
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .predictiveBackLayer(
                            progressProvider = { mtzBackProgress.value },
                            edgeProvider = { mtzBackEdge }
                        )
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Box(modifier = Modifier.matchParentSize().consumeOverlayTouches())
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
        }

        val bannerBottomOffset = when {
            mtzStudioTarget != null -> 88.dp
            previewWallpaper != null -> 92.dp
            studioWidget != null -> 24.dp
            isSelectionModeActive -> 92.dp
            else -> 104.dp
        }
        AetherStatusBanner(
            banner = banner,
            bottomOffset = bannerBottomOffset,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        DiscardChangesDialog(
            visible = pendingRouteTab != null || pendingOverlayClose != null,
            onKeepEditing = {
                pendingRouteTab = null
                pendingOverlayClose = null
            },
            onDiscard = {
                if (studioBusy) {
                    pendingRouteTab = null
                    pendingOverlayClose = null
                    showBanner("Wait for .mtz build to finish", AetherBannerTone.INFO)
                    return@DiscardChangesDialog
                }
                val tab = pendingRouteTab
                val closeTarget = pendingOverlayClose
                pendingRouteTab = null
                pendingOverlayClose = null
                studioDirty = false
                when {
                    tab != null -> applyRoute(tab)
                    closeTarget == PendingOverlayClose.WidgetStudio -> {
                        revealSystemWallpaper = false
                        onRevealSystemWallpaperChange(false)
                        studioWidget = null
                    }
                    closeTarget == PendingOverlayClose.MtzStudio -> {
                        mtzStudioTarget = null
                    }
                }
            }
        )

        AetherSettingsSheet(
            visible = showSettingsSheet,
            appearance = appearance,
            shizukuStatusLabel = shizukuStatusLabel,
            shizukuNeedsAttention = showShizukuPill,
            updateStatusLabel = updateStatusLabel,
            hasAvailableUpdate = hasAvailableUpdate,
            isCheckingUpdates = isCheckingUpdates,
            onThemeModeChange = onThemeModeChange,
            onColorSourceChange = onColorSourceChange,
            onOpenShizuku = { runAfterActiveSheetCloses(handleOpenShizuku) },
            onOpenAetherEngine = { runAfterActiveSheetCloses { showAetherEngineSheet = true } },
            onCheckForUpdates = { runAfterActiveSheetCloses(handleCheckForUpdates) },
            onDismiss = { showSettingsSheet = false }
        )

        AetherEngineSheet(
            visible = showAetherEngineSheet,
            onBanner = showBanner,
            onDismiss = { showAetherEngineSheet = false }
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
    sourceThemeId: String? = null,
    isRestore: Boolean = false
): Pair<String, AetherBannerTone> {
    val result = container.widgets.importBundledWidgetsFromMtz(
        mtzFile = mtzFile,
        groupName = themeTitle,
        sourceThemeId = sourceThemeId
    )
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

internal suspend fun importBundledThemeLiveWallpapersBanner(
    container: AppContainer,
    themeTitle: String,
    mtzFile: File,
    sourceThemeId: String? = null,
    isRestore: Boolean = false
): Pair<String, AetherBannerTone> {
    val result = container.wallpapers.importBundledLiveWallpapersFromMtz(
        mtzFile = mtzFile,
        themeTitle = themeTitle,
        sourceThemeId = sourceThemeId
    )
    val summary = result.getOrElse { err ->
        val detail = err.message?.take(60)?.takeIf { it.isNotBlank() }
            ?: if (isRestore) "restore failed" else "wallpaper import failed"
        return (if (isRestore) detail else "Imported '$themeTitle' · $detail") to AetherBannerTone.ERROR
    }

    val isVideoOnly = summary.importedCount > 0 && summary.importedImageCount == 0
    if (isRestore) {
        val parts = mutableListOf<String>()
        if (summary.importedCount > 0) {
            val noun = if (isVideoOnly) "live wallpaper" else "wallpaper"
            val label = if (summary.importedCount == 1) "1 $noun" else "${summary.importedCount} ${noun}s"
            parts.add("Restored $label from '$themeTitle'")
        }
        if (summary.duplicateCount > 0) {
            if (summary.importedCount == 0) {
                val label = if (summary.duplicateCount == 1) "1 wallpaper" else "${summary.duplicateCount} wallpapers"
                parts.add("All $label from '$themeTitle' already in library")
            } else {
                parts.add("${summary.duplicateCount} already in library")
            }
        }
        if (summary.skippedCount > 0) {
            parts.add("${summary.skippedCount} skipped")
        }
        if (parts.isEmpty()) {
            return "No bundled wallpapers found in '$themeTitle'" to AetherBannerTone.INFO
        }
        val tone = if (summary.importedCount > 0) AetherBannerTone.SUCCESS else AetherBannerTone.INFO
        return parts.joinToString(" · ") to tone
    }

    val parts = mutableListOf<String>()
    if (summary.importedCount > 0) {
        val noun = if (isVideoOnly) "live wallpaper" else "wallpaper"
        val label = if (summary.importedCount == 1) "1 $noun" else "${summary.importedCount} ${noun}s"
        parts.add("+ $label")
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

internal suspend fun importBundledThemeExtrasBanner(
    container: AppContainer,
    themeTitle: String,
    mtzFile: File,
    sourceThemeId: String? = null
): Pair<String, AetherBannerTone> {
    val widgetRes = container.widgets.importBundledWidgetsFromMtz(
        mtzFile = mtzFile,
        groupName = themeTitle,
        sourceThemeId = sourceThemeId
    )
    val liveRes = container.wallpapers.importBundledLiveWallpapersFromMtz(
        mtzFile = mtzFile,
        themeTitle = themeTitle,
        sourceThemeId = sourceThemeId
    )

    val addedParts = mutableListOf<String>()
    val noteParts = mutableListOf<String>()
    var hasError = false
    var importedAny = false

    widgetRes.onSuccess { s ->
        if (s.importedCount > 0) {
            importedAny = true
            addedParts.add(if (s.importedCount == 1) "+ 1 widget" else "+ ${s.importedCount} widgets")
        }
        if (s.duplicateCount > 0) noteParts.add("${s.duplicateCount} widget(s) in library")
        if (s.skippedCount > 0) noteParts.add("${s.skippedCount} widget(s) skipped")
    }.onFailure { err ->
        hasError = true
        noteParts.add(err.message?.take(48)?.takeIf { it.isNotBlank() } ?: "widget import failed")
    }

    liveRes.onSuccess { s ->
        if (s.importedCount > 0) {
            importedAny = true
            val isVideoOnly = s.importedImageCount == 0
            val noun = if (isVideoOnly) "live wallpaper" else "wallpaper"
            addedParts.add(if (s.importedCount == 1) "+ 1 $noun" else "+ ${s.importedCount} ${noun}s")
        }
        if (s.duplicateCount > 0) noteParts.add("${s.duplicateCount} wallpaper(s) in library")
        if (s.skippedCount > 0) noteParts.add("${s.skippedCount} wallpaper(s) skipped")
    }.onFailure { err ->
        hasError = true
        noteParts.add(err.message?.take(48)?.takeIf { it.isNotBlank() } ?: "wallpaper import failed")
    }

    val allParts = addedParts + noteParts
    if (allParts.isEmpty()) {
        return "Imported '$themeTitle'" to AetherBannerTone.SUCCESS
    }
    val message = if (addedParts.isNotEmpty() && noteParts.isEmpty()) {
        "Imported '$themeTitle' ${addedParts.joinToString(" · ")}"
    } else if (addedParts.isNotEmpty()) {
        "Imported '$themeTitle' ${addedParts.joinToString(" · ")} · ${noteParts.joinToString(" · ")}"
    } else {
        "Imported '$themeTitle' · ${noteParts.joinToString(" · ")}"
    }
    val tone = when {
        hasError && !importedAny -> AetherBannerTone.ERROR
        importedAny -> AetherBannerTone.SUCCESS
        else -> AetherBannerTone.INFO
    }
    return message to tone
}
