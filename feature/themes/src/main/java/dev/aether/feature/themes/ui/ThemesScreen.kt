package dev.aether.feature.themes.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherFilePickerBackend
import dev.aether.core.designsystem.components.AetherFilePickerSheet
import dev.aether.core.designsystem.components.AetherLargeTopAppBar
import dev.aether.core.designsystem.components.AetherTopBarIconButton
import dev.aether.core.designsystem.components.ConfirmBatchDeleteDialog
import dev.aether.core.designsystem.components.ConfirmDestructiveDialog
import dev.aether.core.designsystem.components.LocalAetherWindowMargin
import dev.aether.core.designsystem.components.QuietEmptyState
import dev.aether.core.designsystem.components.SelectionCheckBadge
import dev.aether.core.designsystem.components.SelectionDeleteBar
import dev.aether.core.designsystem.components.SelectionTopBar
import dev.aether.core.designsystem.components.ShizukuPillTone
import dev.aether.core.designsystem.components.ShizukuStatusPill
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileCombinedClick
import dev.aether.feature.themes.data.ThemeRepository
import dev.aether.feature.themes.guard.ThemeGuardState
import dev.aether.feature.themes.model.ThemeEngineConfig
import dev.aether.feature.themes.model.ThemePackage
import dev.aether.feature.themes.parser.MtzInspector
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.io.File

data class ThemeLinkedAssetsSummary(
    val widgetCount: Int = 0,
    val pinnedWidgetCount: Int = 0,
    val wallpaperCount: Int = 0,
    val hasActiveWallpaper: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemesScreen(
    repository: ThemeRepository,
    shizukuTone: ShizukuPillTone,
    onShizukuClick: () -> Unit,
    showShizukuPill: Boolean = shizukuTone != ShizukuPillTone.Connected,
    onOpenSettings: () -> Unit = {},
    settingsNeedsAttention: Boolean = false,
    bottomContentPadding: Dp = 0.dp,
    onOpenMtzStudio: (ThemePackage?) -> Unit = {},
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    onThemeImported: suspend (ThemePackage) -> Pair<String, AetherBannerTone>? = { null },
    onThemeApplied: (suspend (ThemePackage) -> String?)? = null,
    onRestoreThemeWidgets: (suspend (ThemePackage) -> Pair<String, AetherBannerTone>?)? = null,
    onRestoreThemeLiveWallpapers: (suspend (ThemePackage) -> Pair<String, AetherBannerTone>?)? = null,
    linkedAssetsForThemes: (Set<String>) -> ThemeLinkedAssetsSummary = { ThemeLinkedAssetsSummary() },
    onDeleteThemes: (suspend (themeIds: List<String>, deleteWidgets: Boolean, deleteWallpapers: Boolean) -> Pair<String, AetherBannerTone>?)? = null,
    importEvents: SharedFlow<Unit>? = null,
    filePickerBackend: AetherFilePickerBackend? = null,
    onSelectionModeChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()
    val themes by repository.themes.collectAsStateWithLifecycle(initialValue = repository.lastThemes)
    val config by repository.config.collectAsStateWithLifecycle(initialValue = repository.lastConfig)
    val consoleEntries by repository.stagingEngine.console.collectAsStateWithLifecycle()
    val isBusy by repository.stagingEngine.isBusy.collectAsStateWithLifecycle()
    val guardState by ThemeGuardState.state.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        ThemeGuardState.ensureRunningIfEnabled(context)
        ThemeGuardState.refresh(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ThemeGuardState.ensureRunningIfEnabled(context)
                ThemeGuardState.refresh(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var selectedTheme by remember { mutableStateOf<ThemePackage?>(null) }
    var pendingDeleteTheme by remember { mutableStateOf<ThemePackage?>(null) }
    var showCleanConfirm by remember { mutableStateOf(false) }
    var activeApplyingId by remember { mutableStateOf<String?>(null) }
    var isGuardToggling by remember { mutableStateOf(false) }
    var showConsoleSheet by remember { mutableStateOf(false) }
    var showAddThemeSheet by remember { mutableStateOf(false) }
    var showMtzPickerSheet by remember { mutableStateOf(false) }
    var showStoreThemesSheet by remember { mutableStateOf(false) }
    var isScanningStore by remember { mutableStateOf(false) }
    var storeThemeEntries by remember { mutableStateOf<List<dev.aether.feature.themes.engine.StoreThemeEntry>>(emptyList()) }
    var storeScanError by remember { mutableStateOf<String?>(null) }
    var extractingStoreLocalId by remember { mutableStateOf<String?>(null) }
    var extractProgressText by remember { mutableStateOf("") }

    val refreshStoreThemes: () -> Unit = {
        scope.launch {
            isScanningStore = true
            storeScanError = null
            val res = repository.scanStoreThemes(config)
            isScanningStore = false
            res.onSuccess { list ->
                storeThemeEntries = list
            }.onFailure { err ->
                storeScanError = err.message ?: "Failed to scan Theme Store folder"
            }
        }
    }

    val openStoreThemes: () -> Unit = {
        if (shizukuTone != ShizukuPillTone.Connected) {
            onBanner("Shizuku is not connected. Tap Shizuku pill to connect.", AetherBannerTone.INFO)
            onShizukuClick()
        } else {
            showStoreThemesSheet = true
            refreshStoreThemes()
        }
    }

    val handleToggleGuard: (Boolean) -> Unit = { enable ->
        if (!isGuardToggling) {
            scope.launch {
                isGuardToggling = true
                val res = repository.setThemeGuardEnabled(enable)
                isGuardToggling = false
                if (res.isSuccess) {
                    haptics.confirm()
                    onBanner(
                        res.message,
                        if (enable) AetherBannerTone.SUCCESS else AetherBannerTone.INFO
                    )
                } else {
                    onBanner(res.message, AetherBannerTone.INFO)
                    if (res.fallbackToSettings) {
                        ThemeGuardState.openAppBatterySettings(context)
                    }
                }
            }
        }
    }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(themes.size) {
        if (themes.isNotEmpty() && repository.backfillMissingPreviews()) {
            ThemePreviewBitmapCache.invalidateAll()
        }
    }

    LaunchedEffect(themes) {
        val validIds = themes.mapTo(mutableSetOf()) { it.id }
        val pruned = selectedIds.intersect(validIds)
        if (pruned != selectedIds) selectedIds = pruned
        if (themes.isEmpty() && selectionMode) {
            selectionMode = false
            selectedIds = emptySet()
            showDeleteConfirm = false
        }
    }

    val exitSelection = {
        selectionMode = false
        selectedIds = emptySet()
        showDeleteConfirm = false
    }

    val toggleSelection: (String) -> Unit = { id ->
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    LaunchedEffect(selectionMode) {
        onSelectionModeChange(selectionMode)
    }
    DisposableEffect(Unit) {
        onDispose { onSelectionModeChange(false) }
    }

    BackHandler(enabled = selectionMode, onBack = exitSelection)

    val handleMtzUri: (Uri) -> Unit = { uri ->
        scope.launch {
            val res = repository.importMtz(uri)
            res.onSuccess { theme ->
                val bannerOverride = runCatching { onThemeImported(theme) }.getOrNull()
                if (bannerOverride != null) {
                    onBanner(bannerOverride.first, bannerOverride.second)
                } else {
                    onBanner("Imported '${theme.title}'", AetherBannerTone.SUCCESS)
                }
            }.onFailure {
                onBanner("Failed to import MTZ file", AetherBannerTone.ERROR)
            }
        }
    }

    val mtzPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) handleMtzUri(uri)
    }

    val launchImport = {
        if (filePickerBackend != null) {
            showMtzPickerSheet = true
        } else {
            mtzPicker.launch(arrayOf("*/*"))
        }
    }

    LaunchedEffect(importEvents) {
        importEvents?.collect {
            showAddThemeSheet = true
        }
    }

    val handleApplyTheme: (ThemePackage) -> Unit = { theme ->
        if (shizukuTone != ShizukuPillTone.Connected) {
            onBanner("Shizuku is not connected. Tap Shizuku pill to connect.", AetherBannerTone.INFO)
            onShizukuClick()
        } else {
            scope.launch {
                activeApplyingId = theme.id
                val res = repository.stagingEngine.stageTheme(theme, config)
                val swapSummary = if (res.isSuccess && config.autoSwitchWidgetsWithTheme && !config.dryRun) {
                    runCatching { onThemeApplied?.invoke(theme) }.getOrNull()
                } else {
                    null
                }
                activeApplyingId = null
                val msg = if (!swapSummary.isNullOrBlank()) "${res.message} · $swapSummary" else res.message
                onBanner(msg, if (res.isSuccess) AetherBannerTone.SUCCESS else AetherBannerTone.ERROR)
            }
        }
    }

    val openThemeManager = {
        val openedDirect = runCatching {
            val directIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("theme://zhuti.xiaomi.com/list?category=Theme&miback=true")
            ).apply {
                setClassName(
                    "com.android.thememanager",
                    "com.android.thememanager.activity.ThemeTabActivity"
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(directIntent)
            true
        }.getOrDefault(false)

        if (!openedDirect) {
            runCatching {
                val fallback = context.packageManager.getLaunchIntentForPackage("com.android.thememanager")
                if (fallback != null) {
                    context.startActivity(fallback)
                } else {
                    onBanner("Xiaomi Themes app not found", AetherBannerTone.INFO)
                }
            }.onFailure {
                onBanner("Could not open Themes app", AetherBannerTone.INFO)
            }
        }
        Unit
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { themes.isNotEmpty() }
    )
    LaunchedEffect(themes.isEmpty()) {
        if (themes.isEmpty()) {
            scrollBehavior.state.heightOffset = 0f
        }
    }
    val listState = rememberLazyListState()
    var seenThemeIds by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(themes) {
        val currentIds = themes.mapTo(mutableSetOf()) { it.id }
        val prev = seenThemeIds
        val newTopId = themes.firstOrNull()?.id
        if (prev != null && newTopId != null && newTopId !in prev) {
            if (prev.isEmpty()) {
                androidx.compose.runtime.withFrameNanos { }
            }
            scrollBehavior.state.heightOffset = 0f
            listState.animateScrollToItem(0)
        }
        seenThemeIds = currentIds
    }
    val windowMargin = LocalAetherWindowMargin.current

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                if (selectionMode) {
                    val allSelected = themes.isNotEmpty() && selectedIds.size == themes.size
                    SelectionTopBar(
                        selectedCount = selectedIds.size,
                        allSelected = allSelected,
                        onToggleSelectAll = {
                            selectedIds = if (allSelected) emptySet() else themes.mapTo(mutableSetOf()) { it.id }
                        },
                        onDone = exitSelection
                    )
                } else {
                    AetherLargeTopAppBar(
                        title = "Themes",
                        scrollBehavior = scrollBehavior
                    ) {
                        AnimatedVisibility(
                            visible = showShizukuPill,
                            enter = fadeIn(AetherMotion.defaultEffectsSpring()) +
                                expandHorizontally(
                                    animationSpec = AetherMotion.pillSpring(),
                                    expandFrom = Alignment.End
                                ),
                            exit = fadeOut(AetherMotion.fastEffectsSpring()) +
                                shrinkHorizontally(
                                    animationSpec = AetherMotion.pillSpring(),
                                    shrinkTowards = Alignment.End
                                )
                        ) {
                            ShizukuStatusPill(tone = shizukuTone, onClick = onShizukuClick)
                        }
                        AetherTopBarIconButton(
                            icon = Icons.Rounded.Tune,
                            contentDescription = "Guard and staging settings",
                            onClick = { showConsoleSheet = true }
                        )
                        AetherTopBarIconButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            showBadgeDot = settingsNeedsAttention,
                            onClick = onOpenSettings
                        )
                    }
                }
            }
        ) { innerPadding ->
        if (themes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = bottomContentPadding
                    )
            ) {
                QuietEmptyState(
                    icon = Icons.Outlined.Layers,
                    title = "No themes",
                    subtitle = "Tap + to import or create a theme"
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
                contentPadding = PaddingValues(
                    start = windowMargin,
                    end = windowMargin,
                    top = 8.dp,
                    bottom = bottomContentPadding + if (selectionMode) 104.dp else 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!guardState.isActive && !selectionMode) {
                    item(key = "theme_guard_banner", contentType = "guard_banner") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = AetherMotion.standardSpring(),
                                    placementSpec = AetherMotion.offsetSpring(),
                                    fadeOutSpec = AetherMotion.standardSpring()
                                )
                                .clip(RoundedCornerShape(20.dp))
                                .tactileClick(enabled = !isGuardToggling) {
                                    handleToggleGuard(true)
                                },
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (guardState.isPausedBySystem) {
                                            "Theme Guard paused by OS"
                                        } else {
                                            "Theme Guard inactive"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = if (guardState.isPausedBySystem) {
                                            "Tap to restart Guard & keep Battery set to No restrictions"
                                        } else {
                                            "Start silent background Guard (no Accessibility needed)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                AetherButton(
                                    label = when {
                                        isGuardToggling -> "Enabling…"
                                        guardState.isPausedBySystem -> "Fix"
                                        else -> "Enable"
                                    },
                                    style = AetherButtonStyle.FILLED,
                                    compact = true,
                                    enabled = !isGuardToggling,
                                    onClick = { handleToggleGuard(true) }
                                )
                            }
                        }
                    }
                }
                items(
                    items = themes,
                    key = { it.id },
                    contentType = { "theme_card" }
                ) { theme ->
                    val isSelected = theme.id in selectedIds
                    ThemePreviewCard(
                        theme = theme,
                        isApplying = isBusy && activeApplyingId == theme.id,
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        onClick = {
                            if (selectionMode) {
                                toggleSelection(theme.id)
                            } else {
                                selectedTheme = theme
                            }
                        },
                        onLongClick = {
                            if (!selectionMode) {
                                selectionMode = true
                                selectedIds = setOf(theme.id)
                            } else {
                                toggleSelection(theme.id)
                            }
                        },
                        onApply = {
                            haptics.confirm()
                            handleApplyTheme(theme)
                        },
                        modifier = Modifier.animateItem(
                            fadeInSpec = AetherMotion.standardSpring(),
                            placementSpec = AetherMotion.offsetSpring(),
                            fadeOutSpec = AetherMotion.standardSpring()
                        )
                    )
                }
            }
        }
        }

        AnimatedVisibility(
            visible = selectionMode,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(AetherMotion.standardSpring()) + slideInVertically(AetherMotion.offsetSpring()) { it / 2 },
            exit = fadeOut(AetherMotion.standardSpring()) + slideOutVertically(AetherMotion.offsetSpring()) { it / 2 }
        ) {
            SelectionDeleteBar(
                selectedCount = selectedIds.size,
                onDelete = { showDeleteConfirm = true }
            )
        }

        StoreThemesSheet(
            visible = showStoreThemesSheet,
            isScanning = isScanningStore,
            entries = storeThemeEntries,
            errorMessage = storeScanError,
            extractingLocalId = extractingStoreLocalId,
            extractProgress = extractProgressText,
            onRefresh = refreshStoreThemes,
            onImportTheme = { entry ->
                if (extractingStoreLocalId == null) {
                    scope.launch {
                        extractingStoreLocalId = entry.localId
                        extractProgressText = "Starting extraction…"
                        val res = repository.extractAndImportStoreTheme(entry) { msg ->
                            extractProgressText = msg
                        }
                        extractingStoreLocalId = null
                        extractProgressText = ""
                        res.onSuccess { (pkg, report) ->
                            showStoreThemesSheet = false
                            haptics.confirm()
                            val skippedNote = if (report.skippedModules.isNotEmpty()) {
                                " (${report.skippedModules.size} protected skipped)"
                            } else {
                                ""
                            }
                            onBanner(
                                "Imported '${pkg.title}' · ${report.includedModules.size} modules$skippedNote",
                                AetherBannerTone.SUCCESS
                            )
                        }.onFailure { err ->
                            onBanner(err.message ?: "Failed to extract theme", AetherBannerTone.ERROR)
                        }
                    }
                }
            },
            onDismiss = { showStoreThemesSheet = false }
        )

        ThemeDetailSheet(
            theme = selectedTheme,
            isBusy = isBusy,
            onStage = {
                val target = selectedTheme ?: return@ThemeDetailSheet
                selectedTheme = null
                handleApplyTheme(target)
            },
            onEditInStudio = {
                val target = selectedTheme ?: return@ThemeDetailSheet
                selectedTheme = null
                onOpenMtzStudio(target)
            },
            onRestoreWidgets = onRestoreThemeWidgets?.let { restoreFn ->
                {
                    val target = selectedTheme ?: return@let
                    selectedTheme = null
                    scope.launch {
                        val banner = runCatching { restoreFn(target) }.getOrNull()
                        if (banner != null) {
                            onBanner(banner.first, banner.second)
                        } else {
                            onBanner("Failed to restore bundled widgets", AetherBannerTone.ERROR)
                        }
                    }
                }
            },
            onRestoreLiveWallpapers = onRestoreThemeLiveWallpapers?.let { restoreFn ->
                {
                    val target = selectedTheme ?: return@let
                    selectedTheme = null
                    scope.launch {
                        val banner = runCatching { restoreFn(target) }.getOrNull()
                        if (banner != null) {
                            onBanner(banner.first, banner.second)
                        } else {
                            onBanner("Failed to restore bundled wallpapers", AetherBannerTone.ERROR)
                        }
                    }
                }
            },
            onDownloadMtz = {
                val target = selectedTheme ?: return@ThemeDetailSheet
                selectedTheme = null
                scope.launch {
                    val res = repository.downloadMtzFile(File(target.filePath), target.title)
                    res.onSuccess { savedPath ->
                        onBanner("Saved to $savedPath", AetherBannerTone.SUCCESS)
                    }.onFailure { err ->
                        onBanner(err.message ?: "Download failed", AetherBannerTone.ERROR)
                    }
                }
            },
            onDelete = {
                val target = selectedTheme ?: return@ThemeDetailSheet
                selectedTheme = null
                pendingDeleteTheme = target
            },
            onDismiss = { selectedTheme = null }
        )

        ThemeConsoleSheet(
            visible = showConsoleSheet,
            config = config,
            guardState = guardState,
            isGuardToggling = isGuardToggling,
            consoleEntries = consoleEntries,
            isBusy = isBusy,
            onToggleGuard = handleToggleGuard,
            onOpenGuardSettings = {
                showConsoleSheet = false
                ThemeGuardState.openNotificationChannelSettings(context)
            },
            onOpenBatterySettings = {
                showConsoleSheet = false
                ThemeGuardState.openAppBatterySettings(context)
            },
            onOpenThemeManager = {
                showConsoleSheet = false
                openThemeManager()
            },
            onCreateApplyMeCloneChange = { scope.launch { repository.setCreateApplyMeClone(it) } },
            onAutoSwitchWidgetsChange = { scope.launch { repository.setAutoSwitchWidgetsWithTheme(it) } },
            onCleanAetherThemes = {
                showCleanConfirm = true
            },
            onCopyConsole = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Aether Console", repository.stagingEngine.exportConsoleText()))
                onBanner("Console log copied", AetherBannerTone.SUCCESS)
            },
            onClearConsole = { repository.stagingEngine.clearConsole() },
            onDismiss = { showConsoleSheet = false }
        )

        var batchDeleteWidgetsChecked by remember(showDeleteConfirm) { mutableStateOf(false) }
        var batchDeleteWallpapersChecked by remember(showDeleteConfirm) { mutableStateOf(false) }
        val batchLinked = remember(showDeleteConfirm, selectedIds) {
            if (showDeleteConfirm && selectedIds.isNotEmpty()) {
                linkedAssetsForThemes(selectedIds)
            } else {
                ThemeLinkedAssetsSummary()
            }
        }
        ConfirmBatchDeleteDialog(
            visible = showDeleteConfirm,
            count = selectedIds.size,
            singularLabel = "theme",
            pluralLabel = "themes",
            extraContent = if (batchLinked.widgetCount > 0 || batchLinked.wallpaperCount > 0) {
                {
                    ThemeDeleteLinkedCheckboxes(
                        summary = batchLinked,
                        deleteWidgetsChecked = batchDeleteWidgetsChecked,
                        deleteWallpapersChecked = batchDeleteWallpapersChecked,
                        onDeleteWidgetsChange = { batchDeleteWidgetsChecked = it },
                        onDeleteWallpapersChange = { batchDeleteWallpapersChecked = it }
                    )
                }
            } else null,
            onConfirm = {
                val idsToDelete = selectedIds.toList()
                val delWidgets = batchDeleteWidgetsChecked && batchLinked.widgetCount > 0
                val delWallpapers = batchDeleteWallpapersChecked && batchLinked.wallpaperCount > 0
                showDeleteConfirm = false
                selectionMode = false
                selectedIds = emptySet()
                scope.launch {
                    val customBanner = onDeleteThemes?.invoke(idsToDelete, delWidgets, delWallpapers)
                    if (customBanner != null) {
                        onBanner(customBanner.first, customBanner.second)
                    } else {
                        repository.deleteMany(idsToDelete)
                        val label = if (idsToDelete.size == 1) "theme" else "themes"
                        onBanner("Deleted ${idsToDelete.size} $label", AetherBannerTone.INFO)
                    }
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )

        var lastDeleteThemeTitle by remember { mutableStateOf("") }
        pendingDeleteTheme?.title?.let { lastDeleteThemeTitle = it }
        var singleDeleteWidgetsChecked by remember(pendingDeleteTheme?.id) { mutableStateOf(false) }
        var singleDeleteWallpapersChecked by remember(pendingDeleteTheme?.id) { mutableStateOf(false) }
        val singleLinked = remember(pendingDeleteTheme?.id) {
            val id = pendingDeleteTheme?.id
            if (id != null) linkedAssetsForThemes(setOf(id)) else ThemeLinkedAssetsSummary()
        }
        ConfirmDestructiveDialog(
            visible = pendingDeleteTheme != null,
            title = "Delete theme?",
            message = if (lastDeleteThemeTitle.isNotBlank()) "'$lastDeleteThemeTitle' will be permanently removed from Aether." else "",
            confirmLabel = "Delete",
            extraContent = if (singleLinked.widgetCount > 0 || singleLinked.wallpaperCount > 0) {
                {
                    ThemeDeleteLinkedCheckboxes(
                        summary = singleLinked,
                        deleteWidgetsChecked = singleDeleteWidgetsChecked,
                        deleteWallpapersChecked = singleDeleteWallpapersChecked,
                        onDeleteWidgetsChange = { singleDeleteWidgetsChecked = it },
                        onDeleteWallpapersChange = { singleDeleteWallpapersChecked = it }
                    )
                }
            } else null,
            onCancel = { pendingDeleteTheme = null },
            onConfirm = {
                val target = pendingDeleteTheme ?: return@ConfirmDestructiveDialog
                val delWidgets = singleDeleteWidgetsChecked && singleLinked.widgetCount > 0
                val delWallpapers = singleDeleteWallpapersChecked && singleLinked.wallpaperCount > 0
                pendingDeleteTheme = null
                scope.launch {
                    val customBanner = onDeleteThemes?.invoke(listOf(target.id), delWidgets, delWallpapers)
                    if (customBanner != null) {
                        onBanner(customBanner.first, customBanner.second)
                    } else {
                        repository.delete(target.id)
                        onBanner("Deleted '${target.title}'", AetherBannerTone.INFO)
                    }
                }
            }
        )

        ConfirmDestructiveDialog(
            visible = showCleanConfirm,
            title = "Clean Aether themes?",
            message = "Removes all Aether-staged themes from Xiaomi Themes Manager.",
            confirmLabel = "Clean staged",
            onCancel = { showCleanConfirm = false },
            onConfirm = {
                showCleanConfirm = false
                scope.launch {
                    val res = repository.stagingEngine.cleanAetherThemes(config)
                    onBanner(res.message, if (res.isSuccess) AetherBannerTone.SUCCESS else AetherBannerTone.ERROR)
                }
            }
        )

        AetherFilePickerSheet(
            visible = showMtzPickerSheet,
            title = "Import Theme",
            allowedExtensions = setOf("mtz"),
            backend = filePickerBackend,
            onFileSelected = handleMtzUri,
            onOpenSystemPicker = { mtzPicker.launch(arrayOf("*/*")) },
            onError = { msg -> onBanner(msg, AetherBannerTone.ERROR) },
            onDismiss = { showMtzPickerSheet = false }
        )

        AddThemeActionSheet(
            visible = showAddThemeSheet,
            shizukuConnected = shizukuTone == ShizukuPillTone.Connected,
            onCreateNew = {
                showAddThemeSheet = false
                onOpenMtzStudio(null)
            },
            onImportFile = {
                showAddThemeSheet = false
                launchImport()
            },
            onExtractStore = {
                showAddThemeSheet = false
                openStoreThemes()
            },
            onDismiss = { showAddThemeSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePreviewCard(
    theme: ThemePackage,
    isApplying: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (isSelected) {
                    Modifier.border(width = 2.5.dp, color = MaterialTheme.colorScheme.primary, shape = shape)
                } else {
                    Modifier
                }
            )
            .tactileCombinedClick(onLongClick = onLongClick, onClick = onClick),
        shape = shape,
        color = if (selectionMode && isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {}
            ) {
                Text(
                    text = theme.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = theme.author.ifBlank { "Unknown Author" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (selectionMode) {
                SelectionCheckBadge(selected = isSelected)
            } else {
                AetherButton(
                    label = if (isApplying) "Applying…" else "Apply",
                    style = AetherButtonStyle.FILLED,
                    compact = true,
                    enabled = !isApplying,
                    onClick = onApply
                )
            }
        }

        if (theme.previewPaths.isNotEmpty()) {
            ThemePreviewStrip(
                previewPaths = theme.previewPaths,
                itemWidth = 78.dp,
                itemHeight = 150.dp,
                cornerRadius = 12.dp
            )
        }

        if (theme.modules.isNotEmpty()) {
            val sortedModules = remember(theme.modules) {
                MtzInspector.sortModules(theme.modules)
            }
            Text(
                text = sortedModules.joinToString(" · "),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
        }
    }
}

@Composable
private fun ThemeDeleteLinkedCheckboxes(
    summary: ThemeLinkedAssetsSummary,
    deleteWidgetsChecked: Boolean,
    deleteWallpapersChecked: Boolean,
    onDeleteWidgetsChange: (Boolean) -> Unit,
    onDeleteWallpapersChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (summary.widgetCount > 0) {
            val wLabel = if (summary.widgetCount == 1) "1 linked widget" else "${summary.widgetCount} linked widgets"
            val wNote = when {
                summary.pinnedWidgetCount == 1 -> "1 pinned widget will show \"Widget Removed\""
                summary.pinnedWidgetCount > 1 -> "${summary.pinnedWidgetCount} pinned widgets will show \"Widget Removed\""
                else -> "Keep unchecked to preserve edits"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .semantics(mergeDescendants = true) { role = Role.Checkbox }
                    .clickable { onDeleteWidgetsChange(!deleteWidgetsChecked) }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = deleteWidgetsChecked,
                    onCheckedChange = null
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Also delete $wLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = wNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (summary.pinnedWidgetCount > 0 && deleteWidgetsChecked) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
        if (summary.wallpaperCount > 0) {
            val wpLabel = if (summary.wallpaperCount == 1) "1 linked wallpaper" else "${summary.wallpaperCount} linked wallpapers"
            val wpNote = if (summary.hasActiveWallpaper) {
                "Currently active wallpaper will be cleared"
            } else {
                "Keep unchecked to keep in Wallpapers"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .semantics(mergeDescendants = true) { role = Role.Checkbox }
                    .clickable { onDeleteWallpapersChange(!deleteWallpapersChecked) }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = deleteWallpapersChecked,
                    onCheckedChange = null
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Also delete $wpLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = wpNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (summary.hasActiveWallpaper && deleteWallpapersChecked) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
