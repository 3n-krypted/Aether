package dev.aether.feature.widgets.ui

import android.content.ClipboardManager
import android.content.ComponentName
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherFilePickerBackend
import dev.aether.core.designsystem.components.AetherFilePickerSheet
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.core.designsystem.components.CompactFrostedTopBar
import dev.aether.core.designsystem.components.ConfirmBatchDeleteSheet
import dev.aether.core.designsystem.components.HeaderIconButton
import dev.aether.core.designsystem.components.LargeHeaderTitle
import dev.aether.core.designsystem.components.QuietEmptyState
import dev.aether.core.designsystem.components.SelectionCheckBadge
import dev.aether.core.designsystem.components.SelectionDeleteBar
import dev.aether.core.designsystem.components.SelectionTopBar
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.core.designsystem.theme.tactileCombinedClick
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.media.MediaStateStore
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetStyleOverride
import kotlin.math.roundToInt
import dev.aether.feature.widgets.provider.WidgetUpdateScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private object WidgetCardPreviewCache {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)?.takeUnless { it.isRecycled }
    fun put(key: String, bmp: Bitmap) { cache.put(key, bmp) }
}

@Composable
fun WidgetsScreen(
    repository: WidgetRepository,
    onSelectWidget: (WidgetBundleRecord) -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    importEvents: SharedFlow<Unit>? = null,
    filePickerBackend: AetherFilePickerBackend? = null,
    onSelectionModeChange: (Boolean) -> Unit = {},
    replaceAppWidgetId: Int? = null,
    replaceSlotName: String? = null,
    onClearReplaceTarget: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val bundles by repository.bundles.collectAsStateWithLifecycle(initialValue = repository.lastBundles)
    val config by repository.config.collectAsStateWithLifecycle(initialValue = repository.lastConfig)

    val replaceSlot = remember(replaceSlotName) {
        replaceSlotName?.let { name -> WidgetSlot.entries.firstOrNull { it.name == name } }
    }
    var showEngineSheet by remember { mutableStateOf(false) }
    var showNotificationAccessSheet by remember { mutableStateOf(false) }
    var showAddActionSheet by remember { mutableStateOf(false) }
    var showCreateWidgetSheet by remember { mutableStateOf(false) }
    var showWidgetFilePickerSheet by remember { mutableStateOf(false) }
    var isCreatingWidget by remember { mutableStateOf(false) }
    var renderTick by remember { mutableLongStateOf(0L) }
    var mediaAccessEnabled by remember { mutableStateOf(MediaStateStore.isListenerEnabled(context)) }
    var exactAlarmEnabled by remember { mutableStateOf(WidgetUpdateScheduler.canScheduleExactAlarms(context)) }
    var hasMusicWidgets by remember { mutableStateOf(false) }
    var hasNotifWidgets by remember { mutableStateOf(false) }
    LaunchedEffect(bundles) {
        val (music, notif) = withContext(Dispatchers.IO) {
            var foundMusic = false
            var foundNotif = false
            for (b in bundles) {
                val raw = repository.readPresetJson(b) ?: continue
                if (!foundMusic && raw.contains("{{media_", ignoreCase = true)) foundMusic = true
                if (!foundNotif && raw.contains("{{notif_", ignoreCase = true)) foundNotif = true
                if (foundMusic && foundNotif) break
            }
            foundMusic to foundNotif
        }
        hasMusicWidgets = music
        hasNotifWidgets = notif
    }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val enabledNow = MediaStateStore.isListenerEnabled(context)
                mediaAccessEnabled = enabledNow
                exactAlarmEnabled = WidgetUpdateScheduler.canScheduleExactAlarms(context)
                if (enabledNow) {
                    MediaStateStore.requestRebindIfEnabled(context)
                    if (showNotificationAccessSheet) {
                        showNotificationAccessSheet = false
                        onBanner("Notification Access enabled", AetherBannerTone.SUCCESS)
                    }
                }
                if (exactAlarmEnabled && repository.lastConfig.liveTickEnabled) {
                    WidgetUpdateScheduler.syncMinuteAlarm(context, repository.dispatcher.hasAnyActiveWidgets())
                }
                renderTick++
                scope.launch {
                    delay(450L)
                    repository.refreshAllWidgets()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            renderTick++
        }
    }

    LaunchedEffect(bundles) {
        val validIds = bundles.mapTo(mutableSetOf()) { it.id }
        val pruned = selectedIds.intersect(validIds)
        if (pruned != selectedIds) selectedIds = pruned
        if (bundles.isEmpty() && selectionMode) {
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

    val handleWidgetUri: (Uri) -> Unit = { uri ->
        scope.launch {
            val res = repository.importFromUriWithReport(uri)
            res.onSuccess { outcome ->
                onBanner(outcome.summaryMessage, AetherBannerTone.SUCCESS)
            }.onFailure { err ->
                val detail = err.message?.take(180) ?: "Invalid widget file"
                onBanner("Import failed: $detail", AetherBannerTone.ERROR)
            }
        }
    }

    val widgetFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) handleWidgetUri(uri)
    }

    val launchImport = {
        if (filePickerBackend != null) {
            showWidgetFilePickerSheet = true
        } else {
            widgetFilePicker.launch(arrayOf("*/*"))
        }
    }

    val pasteFromClipboard: () -> Unit = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (clipText.isBlank()) {
            onBanner("Clipboard is empty", AetherBannerTone.ERROR)
        } else {
            scope.launch {
                val res = repository.importJsonStringWithReport(clipText)
                res.onSuccess { outcome ->
                    onBanner(outcome.summaryMessage, AetherBannerTone.SUCCESS)
                }.onFailure { err ->
                    val detail = err.message?.take(120) ?: "Invalid JSON"
                    onBanner("Paste failed: $detail", AetherBannerTone.ERROR)
                }
            }
        }
    }

    LaunchedEffect(importEvents) {
        importEvents?.collect {
            showAddActionSheet = true
        }
    }

    val openBackgroundAutostart = {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName
        val label = runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault("Aether")

        val candidates = listOf(
            Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
                putExtra("extra_pkgname", pkg)
                putExtra("package_name", pkg)
            },
            Intent("miui.intent.action.OP_AUTO_START").apply {
                setPackage("com.miui.securitycenter")
                putExtra("extra_pkgname", pkg)
                putExtra("package_name", pkg)
            },
            Intent().apply {
                component = ComponentName(
                    "com.miui.powerkeeper",
                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                )
                putExtra("package_name", pkg)
                putExtra("package_label", label)
            },
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", pkg, null)
            )
        )

        for (candidate in candidates) {
            val intent = candidate.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            val resolved = runCatching { pm.resolveActivity(intent, 0) != null }.getOrDefault(false)
            if (resolved && runCatching { appContext.startActivity(intent); true }.getOrDefault(false)) {
                break
            }
        }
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
                        title = "Widgets",
                        collapseProgress = { collapseProgress },
                        modifier = Modifier.padding(horizontal = 0.dp)
                    )
                }
            }

            if (!mediaAccessEnabled && (hasMusicWidgets || hasNotifWidgets) && !selectionMode) {
                item(key = "media_access_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(22.dp))
                            .tactileClick { showNotificationAccessSheet = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            BasicText(
                                text = if (hasNotifWidgets) "Notification Access Needed" else "Now Playing Access Needed",
                                style = AetherTypography.Caption.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            BasicText(
                                text = if (hasNotifWidgets) {
                                    "Enable Notification Access for live media & notification tokens"
                                } else {
                                    "Enable Notification Access for Aether to show live songs & controls"
                                },
                                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.Accent)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            BasicText(
                                text = "Enable",
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.OnAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            if (replaceAppWidgetId != null && replaceSlot != null && !selectionMode) {
                item(key = "replace_widget_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(AetherColors.SurfaceElevated)
                            .border(1.dp, AetherColors.Accent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            BasicText(
                                text = "Replacing ${replaceSlot.label} Widget",
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.Accent,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            BasicText(
                                text = "Tap any widget below to place it right there",
                                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .tactileClick(onClick = onClearReplaceTarget)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            BasicText(
                                text = "Cancel",
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.LabelPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }

            if (bundles.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillParentMaxHeight(0.68f)
                            .fillParentMaxWidth()
                    ) {
                        QuietEmptyState(
                            icon = Icons.Rounded.GridView,
                            title = "No Widgets",
                            onAction = { showAddActionSheet = true }
                        )
                    }
                }
            } else {
                items(
                    items = bundles,
                    key = { it.id }
                ) { bundle ->
                    val pinnedCount = config.instanceBindings.values.count { it == bundle.id }
                    val styleOverride = config.styleOverrides[bundle.id] ?: WidgetStyleOverride()
                    val badgeLabel = when {
                        pinnedCount > 1 -> "Pinned · $pinnedCount"
                        pinnedCount == 1 -> "Pinned"
                        else -> null
                    }
                    val isSelected = bundle.id in selectedIds

                    WidgetLivePreviewCard(
                        bundle = bundle,
                        statusBadge = badgeLabel,
                        isPinned = pinnedCount > 0,
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        repository = repository,
                        toggleStates = config.toggleStates,
                        styleOverride = styleOverride,
                        renderTick = renderTick,
                        onClick = {
                            if (selectionMode) {
                                toggleSelection(bundle.id)
                            } else if (replaceAppWidgetId != null && replaceSlot != null) {
                                val targetId = replaceAppWidgetId
                                val targetSlot = replaceSlot
                                onClearReplaceTarget()
                                scope.launch {
                                    repository.bindInstance(targetId, bundle.id, targetSlot)
                                    onBanner("Placed '${bundle.name}'", AetherBannerTone.SUCCESS)
                                }
                            } else {
                                onSelectWidget(bundle)
                            }
                        },
                        onLongClick = {
                            if (!selectionMode) {
                                selectionMode = true
                                selectedIds = setOf(bundle.id)
                            } else {
                                toggleSelection(bundle.id)
                            }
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
            val allSelected = bundles.isNotEmpty() && selectedIds.size == bundles.size
            SelectionTopBar(
                selectedCount = selectedIds.size,
                allSelected = allSelected,
                onToggleSelectAll = {
                    selectedIds = if (allSelected) emptySet() else bundles.mapTo(mutableSetOf()) { it.id }
                },
                onDone = exitSelection,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        } else {
            CompactFrostedTopBar(
                title = "Widgets",
                collapseProgress = { collapseProgress },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                HeaderIconButton(icon = Icons.Rounded.Tune, onClick = { showEngineSheet = true })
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

        WidgetEngineSheet(
            visible = showEngineSheet,
            config = config,
            mediaAccessEnabled = mediaAccessEnabled,
            exactAlarmEnabled = exactAlarmEnabled,
            onLiveTickChange = { enabled ->
                scope.launch { repository.setLiveTickEnabled(enabled) }
            },
            onOpenExactAlarm = {
                showEngineSheet = false
                WidgetUpdateScheduler.openExactAlarmSettings(context)
            },
            onOpenMediaAccess = {
                showEngineSheet = false
                if (mediaAccessEnabled) {
                    MediaStateStore.openListenerSettings(context)
                } else {
                    showNotificationAccessSheet = true
                }
            },
            onOpenAutostart = {
                showEngineSheet = false
                openBackgroundAutostart()
            },
            onCreateNewWidget = {
                showEngineSheet = false
                showCreateWidgetSheet = true
            },
            onExportAiSkill = {
                showEngineSheet = false
                scope.launch {
                    val res = repository.downloadAiSkillMarkdown()
                    res.onSuccess { savedPath ->
                        onBanner("Saved to $savedPath", AetherBannerTone.SUCCESS)
                    }.onFailure { err ->
                        onBanner(err.message ?: "Download failed", AetherBannerTone.ERROR)
                    }
                }
            },
            onPasteJson = {
                showEngineSheet = false
                pasteFromClipboard()
            },
            onRefreshAll = {
                scope.launch {
                    renderTick++
                    repository.refreshAllWidgets()
                    showEngineSheet = false
                    onBanner("Widgets refreshed", AetherBannerTone.INFO)
                }
            },
            onDismiss = { showEngineSheet = false }
        )

        NotificationAccessGuideSheet(
            visible = showNotificationAccessSheet,
            mediaAccessEnabled = mediaAccessEnabled,
            onOpenAppInfo = { MediaStateStore.openAppDetailsSettings(context) },
            onOpenNotificationAccess = { MediaStateStore.openListenerSettings(context) },
            onDismiss = { showNotificationAccessSheet = false }
        )

        val pinnedDeleteCount = remember(selectedIds, config.instanceBindings) {
            config.instanceBindings.values.count { it in selectedIds }
        }
        ConfirmBatchDeleteSheet(
            visible = showDeleteConfirm,
            count = selectedIds.size,
            singularLabel = "Widget",
            pluralLabel = "Widgets",
            warningText = when {
                pinnedDeleteCount == 1 -> "This widget is pinned on your home screen. It will show a \"Widget Removed\" card instead of switching to another widget."
                pinnedDeleteCount > 1 -> "$pinnedDeleteCount pinned instances on your home screen will show a \"Widget Removed\" card instead of switching to another widget."
                else -> null
            },
            onConfirm = {
                val idsToDelete = selectedIds.toList()
                showDeleteConfirm = false
                selectionMode = false
                selectedIds = emptySet()
                scope.launch {
                    repository.deleteMany(idsToDelete)
                    val label = if (idsToDelete.size == 1) "widget" else "widgets"
                    onBanner("Deleted ${idsToDelete.size} $label", AetherBannerTone.INFO)
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )

        AddWidgetActionSheet(
            visible = showAddActionSheet,
            onCreateNew = {
                showAddActionSheet = false
                showCreateWidgetSheet = true
            },
            onImportFile = {
                showAddActionSheet = false
                launchImport()
            },
            onPasteJson = {
                showAddActionSheet = false
                pasteFromClipboard()
            },
            onDismiss = { showAddActionSheet = false }
        )

        CreateWidgetSheet(
            visible = showCreateWidgetSheet,
            repository = repository,
            isCreating = isCreatingWidget,
            onCreate = { preset ->
                if (!isCreatingWidget) {
                    scope.launch {
                        isCreatingWidget = true
                        val res = repository.createNewBundle(preset)
                        isCreatingWidget = false
                        res.onSuccess { record ->
                            showCreateWidgetSheet = false
                            onBanner("Created '${record.name}'", AetherBannerTone.SUCCESS)
                            onSelectWidget(record)
                        }.onFailure { err ->
                            onBanner(err.message ?: "Could not create widget", AetherBannerTone.ERROR)
                        }
                    }
                }
            },
            onDismiss = { showCreateWidgetSheet = false }
        )

        AetherFilePickerSheet(
            visible = showWidgetFilePickerSheet,
            title = "Import Widget",
            allowedExtensions = setOf("aether", "json", "zip"),
            backend = filePickerBackend,
            onFileSelected = handleWidgetUri,
            onOpenSystemPicker = { widgetFilePicker.launch(arrayOf("*/*")) },
            onError = { msg -> onBanner(msg, AetherBannerTone.ERROR) },
            onDismiss = { showWidgetFilePickerSheet = false }
        )
    }
}

@Composable
private fun WidgetLivePreviewCard(
    bundle: WidgetBundleRecord,
    statusBadge: String?,
    isPinned: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    repository: WidgetRepository,
    toggleStates: Map<String, Boolean>,
    styleOverride: WidgetStyleOverride,
    renderTick: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recommendedSlot = remember(bundle.canvasWidth, bundle.canvasHeight) {
        WidgetSlot.recommendForCanvas(bundle.canvasWidth, bundle.canvasHeight)
    }
    val ratio = (recommendedSlot.defaultWidthDp.toFloat() / recommendedSlot.defaultHeightDp.toFloat())
        .coerceIn(0.45f, 4.2f)
    val presetStamp = remember(bundle.id, bundle.name, bundle.canvasWidth, bundle.canvasHeight, renderTick) {
        runCatching {
            val f = File(bundle.bundleDirPath, "preset.json")
            "${f.lastModified()}:${f.length()}"
        }.getOrDefault("0:0")
    }
    val cacheKey = "${bundle.id}|$presetStamp|${recommendedSlot.name}|${styleOverride.hashCode()}|${toggleStates.hashCode()}"
    val initialCached = remember(cacheKey) { WidgetCardPreviewCache.get(cacheKey) }
    var renderedBitmap by remember(bundle.id) { mutableStateOf(initialCached) }
    LaunchedEffect(cacheKey) {
        if (initialCached != null) {
            renderedBitmap = initialCached
        }
    }
    val imageAlpha by animateFloatAsState(
        targetValue = if (renderedBitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (initialCached != null) 0 else 160),
        label = "widgetCardAlpha"
    )

    LaunchedEffect(bundle.id, cacheKey, toggleStates, styleOverride, renderTick, ratio) {
        val next = withContext(Dispatchers.Default) {
            val preset = repository.loadPreset(bundle) ?: return@withContext null
            val targetW = 720
            val targetH = (targetW / ratio).roundToInt().coerceIn(170, 720)
            repository.renderer.render(
                preset = preset,
                bundleDir = File(bundle.bundleDirPath),
                targetWidthPx = targetW,
                targetHeightPx = targetH,
                toggleStates = toggleStates,
                styleOverride = styleOverride,
                fillTargetBounds = true,
                useCachedSnapshot = true
            )
        }
        if (next != null) {
            WidgetCardPreviewCache.put(cacheKey, next)
            renderedBitmap = next
        }
    }

    val shape = RoundedCornerShape(26.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AetherColors.SurfaceElevated)
            .border(
                width = if (isSelected) 2.dp else 0.5.dp,
                color = if (isSelected) AetherColors.Accent else AetherColors.Hairline,
                shape = shape
            )
            .tactileCombinedClick(onLongClick = onLongClick, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AetherColors.SurfaceLowest),
                contentAlignment = Alignment.Center
            ) {
                val bmp = renderedBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = imageAlpha }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BasicText(
                    text = bundle.name,
                    style = AetherTypography.BodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                if (statusBadge != null) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isPinned) AetherColors.Accent.copy(alpha = 0.16f) else AetherColors.SurfaceSecondary)
                            .border(
                                width = 0.5.dp,
                                color = if (isPinned) AetherColors.Accent.copy(alpha = 0.35f) else AetherColors.Hairline,
                                shape = CircleShape
                            )
                            .padding(horizontal = 11.dp, vertical = 4.dp)
                    ) {
                        BasicText(
                            text = statusBadge,
                            style = AetherTypography.Caption.copy(
                                color = if (isPinned) AetherColors.Accent else AetherColors.LabelSecondary,
                                fontWeight = if (isPinned) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }

        if (selectionMode && isSelected) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(AetherColors.SelectionTint)
            )
        }

        if (selectionMode) {
            SelectionCheckBadge(
                selected = isSelected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            )
        }
    }
}
