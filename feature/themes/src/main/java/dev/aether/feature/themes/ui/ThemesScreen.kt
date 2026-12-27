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
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Tune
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
import dev.aether.core.designsystem.components.AetherFilePickerBackend
import dev.aether.core.designsystem.components.AetherFilePickerSheet
import dev.aether.core.designsystem.components.CompactFrostedTopBar
import dev.aether.core.designsystem.components.ConfirmBatchDeleteSheet
import dev.aether.core.designsystem.components.ConfirmDestructiveSheet
import dev.aether.core.designsystem.components.HeaderIconButton
import dev.aether.core.designsystem.components.LargeHeaderTitle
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
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ThemesScreen(
    repository: ThemeRepository,
    shizukuTone: ShizukuPillTone,
    onShizukuClick: () -> Unit,
    showShizukuPill: Boolean = shizukuTone != ShizukuPillTone.Connected,
    shizukuStatusLabel: String = when (shizukuTone) {
        ShizukuPillTone.Connected -> "Connected"
        ShizukuPillTone.Attention -> "Attention"
        ShizukuPillTone.Offline -> "Inactive"
    },
    onOpenMtzStudio: (ThemePackage?) -> Unit = {},
    updateStatusLabel: String = "",
    hasAvailableUpdate: Boolean = false,
    isCheckingUpdates: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    onThemeImported: suspend (ThemePackage) -> Pair<String, AetherBannerTone>? = { null },
    onRestoreThemeWidgets: (suspend (ThemePackage) -> Pair<String, AetherBannerTone>?)? = null,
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
        if (themes.any { it.previewPaths.isEmpty() }) {
            repository.backfillMissingPreviews()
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
            launchImport()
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
                activeApplyingId = null
                onBanner(res.message, if (res.isSuccess) AetherBannerTone.SUCCESS else AetherBannerTone.ERROR)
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

    val listState = rememberLazyListState()
    val collapsePx = with(LocalDensity.current) { 56.dp.toPx() }
    val collapseProgress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapsePx).coerceIn(0f, 1f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = if (selectionMode) 108.dp else 116.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 54.dp)
                ) {
                    LargeHeaderTitle(
                        title = "Themes",
                        collapseProgress = { collapseProgress },
                        horizontalPadding = 0.dp
                    )
                }
            }

            if (!guardState.isActive && themes.isNotEmpty() && !selectionMode) {
                item(key = "theme_guard_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(22.dp))
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .tactileClick(enabled = !isGuardToggling) {
                                handleToggleGuard(true)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            BasicText(
                                text = if (guardState.isPausedBySystem) {
                                    "Theme Guard Paused by OS"
                                } else {
                                    "Theme Guard Inactive"
                                },
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.LabelPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            BasicText(
                                text = if (guardState.isPausedBySystem) {
                                    "Tap to restart Guard & keep Battery set to No restrictions"
                                } else {
                                    "Tap to start silent background Guard (no Accessibility needed)"
                                },
                                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isGuardToggling) AetherColors.SurfaceSecondary else AetherColors.Accent)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            BasicText(
                                text = when {
                                    isGuardToggling -> "Enabling…"
                                    guardState.isPausedBySystem -> "Fix"
                                    else -> "Enable"
                                },
                                style = AetherTypography.Caption.copy(
                                    color = if (isGuardToggling) AetherColors.LabelSecondary else AetherColors.OnAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            if (themes.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillParentMaxHeight(0.68f)
                            .fillParentMaxWidth()
                    ) {
                        QuietEmptyState(
                            icon = Icons.Rounded.Layers,
                            title = "No Themes",
                            onAction = launchImport
                        )
                    }
                }
            } else {
                items(
                    items = themes,
                    key = { it.id }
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

        if (selectionMode) {
            val allSelected = themes.isNotEmpty() && selectedIds.size == themes.size
            SelectionTopBar(
                selectedCount = selectedIds.size,
                allSelected = allSelected,
                onToggleSelectAll = {
                    selectedIds = if (allSelected) emptySet() else themes.mapTo(mutableSetOf()) { it.id }
                },
                onDone = exitSelection,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        } else {
            CompactFrostedTopBar(
                title = "Themes",
                collapseProgress = { collapseProgress },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                // Single Row wrapper keeps spacing smooth when the pill collapses (no 8.dp snap)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedVisibility(
                        visible = showShizukuPill,
                        enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                            expandHorizontally(
                                animationSpec = AetherMotion.pillSpring(),
                                expandFrom = Alignment.End
                            ),
                        exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                            shrinkHorizontally(
                                animationSpec = AetherMotion.pillSpring(),
                                shrinkTowards = Alignment.End
                            )
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ShizukuStatusPill(tone = shizukuTone, onClick = onShizukuClick)
                        }
                    }
                    HeaderIconButton(
                        icon = Icons.Rounded.CloudDownload,
                        contentDescription = "Extract Store Theme",
                        onClick = openStoreThemes
                    )
                    HeaderIconButton(
                        icon = Icons.Rounded.Brush,
                        contentDescription = "New Icon Pack in MTZ Studio",
                        onClick = { onOpenMtzStudio(null) }
                    )
                    HeaderIconButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Themes & Guard settings",
                        onClick = { showConsoleSheet = true }
                    )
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
            shizukuStatusLabel = shizukuStatusLabel,
            onOpenShizuku = {
                showConsoleSheet = false
                onShizukuClick()
            },
            updateStatusLabel = updateStatusLabel,
            hasAvailableUpdate = hasAvailableUpdate,
            isCheckingUpdates = isCheckingUpdates,
            onCheckForUpdates = {
                showConsoleSheet = false
                onCheckForUpdates()
            },
            onToggleGuard = handleToggleGuard,
            onOpenGuardSettings = {
                showConsoleSheet = false
                ThemeGuardState.openNotificationChannelSettings(context)
            },
            onOpenBatterySettings = {
                showConsoleSheet = false
                ThemeGuardState.openAppBatterySettings(context)
            },
            onCreateNewIconPack = {
                showConsoleSheet = false
                onOpenMtzStudio(null)
            },
            onOpenThemeManager = {
                showConsoleSheet = false
                openThemeManager()
            },
            onCreateApplyMeCloneChange = { scope.launch { repository.setCreateApplyMeClone(it) } },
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

        ConfirmBatchDeleteSheet(
            visible = showDeleteConfirm,
            count = selectedIds.size,
            singularLabel = "Theme",
            pluralLabel = "Themes",
            onConfirm = {
                val idsToDelete = selectedIds.toList()
                showDeleteConfirm = false
                selectionMode = false
                selectedIds = emptySet()
                scope.launch {
                    repository.deleteMany(idsToDelete)
                    val label = if (idsToDelete.size == 1) "theme" else "themes"
                    onBanner("Deleted ${idsToDelete.size} $label", AetherBannerTone.INFO)
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )

        var lastDeleteThemeTitle by remember { mutableStateOf("") }
        pendingDeleteTheme?.title?.let { lastDeleteThemeTitle = it }
        ConfirmDestructiveSheet(
            visible = pendingDeleteTheme != null,
            title = "Delete theme?",
            message = if (lastDeleteThemeTitle.isNotBlank()) "'$lastDeleteThemeTitle' will be permanently removed from Aether." else "",
            confirmLabel = "Delete Theme",
            onCancel = { pendingDeleteTheme = null },
            onConfirm = {
                val target = pendingDeleteTheme ?: return@ConfirmDestructiveSheet
                pendingDeleteTheme = null
                scope.launch {
                    repository.delete(target.id)
                    onBanner("Deleted '${target.title}'", AetherBannerTone.INFO)
                }
            }
        )

        ConfirmDestructiveSheet(
            visible = showCleanConfirm,
            title = "Clean Aether themes?",
            message = "Removes all Aether-staged themes from Xiaomi Themes Manager.",
            confirmLabel = "Clean Staged Themes",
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
    val shape = RoundedCornerShape(26.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selectionMode && isSelected) AetherColors.SurfaceTertiary else AetherColors.SurfaceElevated)
            .border(
                width = if (isSelected) 2.dp else 0.5.dp,
                color = if (isSelected) AetherColors.Accent else AetherColors.Hairline,
                shape = shape
            )
            .tactileCombinedClick(onLongClick = onLongClick, onClick = onClick)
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
                BasicText(
                    text = theme.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.BodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                BasicText(
                    text = theme.author.ifBlank { "Unknown Author" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.Caption
                )
            }

            if (selectionMode) {
                SelectionCheckBadge(selected = isSelected)
            } else {
                val applyInteraction = remember { MutableInteractionSource() }
                val applyPressed by applyInteraction.collectIsPressedAsState()
                val applyCorner by animateDpAsState(
                    targetValue = if (applyPressed && !isApplying) 10.dp else 18.dp,
                    animationSpec = AetherMotion.expressiveSpatialSpring(),
                    label = "applyBtnCorner"
                )
                val applyShape = RoundedCornerShape(applyCorner)
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = applyInteraction,
                            indication = null,
                            enabled = !isApplying,
                            role = Role.Button,
                            onClick = onApply
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(applyShape)
                            .background(if (isApplying) AetherColors.SurfaceSecondary else AetherColors.Accent)
                            .indication(applyInteraction, ripple(color = AetherColors.OnAccent))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = if (isApplying) "Applying…" else "Apply",
                            style = AetherTypography.Caption.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (isApplying) AetherColors.LabelSecondary else AetherColors.OnAccent
                            )
                        )
                    }
                }
            }
        }

        if (theme.previewPaths.isNotEmpty()) {
            ThemePreviewStrip(
                previewPaths = theme.previewPaths,
                itemWidth = 78.dp,
                itemHeight = 150.dp,
                cornerRadius = 16.dp
            )
        }

        if (theme.modules.isNotEmpty()) {
            val sortedModules = remember(theme.modules) {
                val order = listOf(
                    "Icons", "Wallpaper", "Lockscreen", "Widgets", "Clock",
                    "SystemUI", "Launcher", "Fonts", "Settings", "Dialer",
                    "Messages", "Framework", "Boot"
                )
                theme.modules.sortedWith(
                    compareBy<String> {
                        val idx = order.indexOf(it)
                        if (idx >= 0) idx else order.size
                    }.thenBy { it }
                )
            }
            BasicText(
                text = sortedModules.joinToString(" · "),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.Caption.copy(
                    color = AetherColors.LabelSecondary
                ),
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}
