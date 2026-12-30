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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherGroupHeaderRow
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.AetherLargeTopAppBar
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherTopBarIconButton
import dev.aether.core.designsystem.components.ConfirmBatchDeleteDialog
import dev.aether.core.designsystem.components.LocalAetherIsWideScreen
import dev.aether.core.designsystem.components.LocalAetherWindowMargin
import dev.aether.core.designsystem.components.QuietEmptyState
import dev.aether.core.designsystem.components.SelectionCheckBadge
import dev.aether.core.designsystem.components.SelectionDeleteBar
import dev.aether.core.designsystem.components.SelectionTopBar
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.rememberReducedMotion
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.core.designsystem.theme.tactileCombinedClick
import dev.aether.feature.widgets.data.PinWidgetResult
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.media.MediaStateStore
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetStyleOverride
import kotlin.math.roundToInt
import dev.aether.feature.widgets.provider.WidgetUpdateScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal enum class WidgetPreviewStage { NONE, DARK, LIGHT }

internal data class CachedWidgetPreview(
    val bitmap: Bitmap,
    val stage: WidgetPreviewStage
)

internal fun pruneConfirmedGroupOverrides(
    overlay: Map<String, Boolean>,
    persisted: Map<String, Boolean>
): Map<String, Boolean> {
    if (overlay.isEmpty()) return overlay
    val next = overlay.filter { (key, value) -> persisted[key] != value }
    return if (next.size == overlay.size) overlay else next
}

internal object WidgetCardPreviewCache {
    private val maxCacheKb: Int = minOf(
        48 * 1024,
        (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceAtLeast(16 * 1024)
    )
    private val cache = object : LruCache<String, CachedWidgetPreview>(maxCacheKb) {
        override fun sizeOf(key: String, value: CachedWidgetPreview): Int =
            (value.bitmap.byteCount / 1024).coerceAtLeast(1)
    }
    private val latestKeyByBundle = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun get(key: String): CachedWidgetPreview? = cache.get(key)?.takeUnless { it.bitmap.isRecycled }

    fun put(bundleId: String, key: String, entry: CachedWidgetPreview) {
        cache.put(key, entry)
        latestKeyByBundle[bundleId] = key
    }

    fun peekLatestForBundle(bundleId: String): CachedWidgetPreview? {
        val key = latestKeyByBundle[bundleId] ?: return null
        return get(key)
    }
}

private fun detectWidgetPreviewStage(bmp: Bitmap): WidgetPreviewStage {
    val w = bmp.width
    val h = bmp.height
    if (w < 4 || h < 4 || bmp.isRecycled) return WidgetPreviewStage.NONE

    var totalSamples = 0
    var transparentSamples = 0
    var lumSum = 0.0
    var opaqueCount = 0
    val stepX = (w / 16).coerceAtLeast(1)
    val stepY = (h / 16).coerceAtLeast(1)
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val px = bmp.getPixel(x, y)
            val a = android.graphics.Color.alpha(px)
            totalSamples++
            if (a < 32) {
                transparentSamples++
            } else if (a >= 128) {
                val r = android.graphics.Color.red(px)
                val g = android.graphics.Color.green(px)
                val b = android.graphics.Color.blue(px)
                lumSum += (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
                opaqueCount++
            }
            x += stepX
        }
        y += stepY
    }
    if (totalSamples == 0 || opaqueCount == 0) return WidgetPreviewStage.NONE
    // Only stage genuinely transparent/floating widgets (e.g. Minimal Clock ~85% clear),
    // never opaque rounded-corner cards whose 4 corner cutouts are transparent (~5-12%).
    if (transparentSamples.toFloat() / totalSamples < 0.40f) return WidgetPreviewStage.NONE
    return if ((lumSum / opaqueCount) >= 0.52) WidgetPreviewStage.DARK else WidgetPreviewStage.LIGHT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetsScreen(
    repository: WidgetRepository,
    onSelectWidget: (WidgetBundleRecord) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenAetherEngine: () -> Unit = {},
    settingsNeedsAttention: Boolean = false,
    bottomContentPadding: Dp = 0.dp,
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
    val haptics = rememberAetherHaptics()
    val bundles by repository.bundles.collectAsStateWithLifecycle(initialValue = repository.lastBundles)
    val config by repository.config.collectAsStateWithLifecycle(initialValue = repository.lastConfig)

    val replaceSlot = remember(replaceSlotName) {
        replaceSlotName?.let { name -> WidgetSlot.entries.firstOrNull { it.name == name } }
    }
    var activePinningId by remember { mutableStateOf<String?>(null) }
    var showEngineSheet by remember { mutableStateOf(false) }
    var showNotificationAccessSheet by remember { mutableStateOf(false) }
    var showAddActionSheet by remember { mutableStateOf(false) }
    var showCreateWidgetSheet by remember { mutableStateOf(false) }
    var showWidgetFilePickerSheet by remember { mutableStateOf(false) }
    var isCreatingWidget by remember { mutableStateOf(false) }
    var renderTick by remember { mutableLongStateOf(0L) }
    var mediaAccessEnabled by remember { mutableStateOf(MediaStateStore.isListenerEnabled(context)) }
    var exactAlarmEnabled by remember { mutableStateOf(WidgetUpdateScheduler.canScheduleExactAlarms(context)) }
    val liveState by dev.aether.feature.widgets.provider.WidgetLiveState.state.collectAsStateWithLifecycle()
    var hasActiveWidgets by remember { mutableStateOf(false) }
    var hasMusicWidgets by remember { mutableStateOf(false) }
    var hasNotifWidgets by remember { mutableStateOf(false) }
    val tokenScanCache = remember { mutableMapOf<String, Triple<String, Boolean, Boolean>>() }
    LaunchedEffect(Unit) {
        hasActiveWidgets = withContext(Dispatchers.IO) {
            repository.dispatcher.hasAnyActiveWidgets()
        }
    }
    LaunchedEffect(bundles) {
        val (music, notif) = withContext(Dispatchers.IO) {
            val activeIds = bundles.mapTo(mutableSetOf()) { it.id }
            tokenScanCache.keys.retainAll(activeIds)
            var foundMusic = false
            var foundNotif = false
            for (b in bundles) {
                val presetFile = File(b.bundleDirPath, "preset.json")
                val stamp = "${presetFile.lastModified()}:${presetFile.length()}"
                val cached = tokenScanCache[b.id]
                val (bMusic, bNotif) = if (cached != null && cached.first == stamp) {
                    cached.second to cached.third
                } else {
                    val raw = repository.readPresetJson(b)
                    val m = raw?.contains("{{media_", ignoreCase = true) == true
                    val n = raw?.contains("{{notif_", ignoreCase = true) == true
                    tokenScanCache[b.id] = Triple(stamp, m, n)
                    m to n
                }
                if (bMusic) foundMusic = true
                if (bNotif) foundNotif = true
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
    var expandedGroupsOverlay by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var groupMenuTarget by remember { mutableStateOf<Pair<String, List<WidgetBundleRecord>>?>(null) }
    var renameGroupTarget by remember { mutableStateOf<String?>(null) }
    var renameGroupDraft by remember { mutableStateOf("") }
    var resumeRefreshJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(config.expandedGroups) {
        val pruned = pruneConfirmedGroupOverrides(expandedGroupsOverlay, config.expandedGroups)
        if (pruned !== expandedGroupsOverlay) {
            expandedGroupsOverlay = pruned
        }
    }

    val groupedSections = remember(bundles) {
        val grouped = linkedMapOf<String, MutableList<WidgetBundleRecord>>()
        for (bundle in bundles) {
            val g = bundle.groupName?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            grouped.getOrPut(g) { mutableListOf() }.add(bundle)
        }
        grouped.entries.map { it.key to it.value.toList() }
    }
    val ungroupedBundles = remember(bundles) {
        bundles.filter { it.groupName.isNullOrBlank() }
    }
    val defaultGroupExpanded = groupedSections.size == 1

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
                renderTick++
                resumeRefreshJob?.cancel()
                resumeRefreshJob = scope.launch {
                    val activeNow = withContext(Dispatchers.IO) {
                        repository.dispatcher.hasAnyActiveWidgets()
                    }
                    hasActiveWidgets = activeNow
                    if (repository.lastConfig.effectiveUpdateMode != dev.aether.feature.widgets.model.WidgetUpdateMode.OFF) {
                        WidgetUpdateScheduler.syncUpdateEngine(context, repository.lastConfig, activeNow)
                    }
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
            val now = System.currentTimeMillis()
            val waitMs = (60_000L - (now % 60_000L)).coerceIn(1_000L, 60_000L)
            delay(waitMs)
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
        val clipText = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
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

    val handlePinWidget: (WidgetBundleRecord, WidgetSlot) -> Unit = { bundle, slot ->
        if (activePinningId == null) {
            haptics.confirm()
            scope.launch {
                activePinningId = bundle.id
                try {
                    when (val res = repository.requestPinToHomeScreen(bundle, slot)) {
                        is PinWidgetResult.Requested -> {
                            onBanner("Pinning '${bundle.name}' (${res.slot.label})…", AetherBannerTone.INFO)
                        }
                        is PinWidgetResult.Unsupported -> {
                            onBanner(res.reason, AetherBannerTone.ERROR)
                        }
                    }
                } finally {
                    activePinningId = null
                }
            }
        }
    }

    val handlePlaceWidget: (WidgetBundleRecord) -> Unit = { bundle ->
        val targetId = replaceAppWidgetId
        val targetSlot = replaceSlot
        if (targetId != null && targetSlot != null) {
            haptics.confirm()
            onClearReplaceTarget()
            scope.launch {
                repository.bindInstance(targetId, bundle.id, targetSlot)
                onBanner("Placed '${bundle.name}'", AetherBannerTone.SUCCESS)
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { bundles.isNotEmpty() }
    )
    LaunchedEffect(bundles.isEmpty()) {
        if (bundles.isEmpty()) {
            scrollBehavior.state.heightOffset = 0f
        }
    }
    val listState = rememberLazyListState()
    val windowMargin = LocalAetherWindowMargin.current
    val isWideScreen = LocalAetherIsWideScreen.current
    val renderReplaceBanner: @Composable () -> Unit = {
        if (replaceAppWidgetId != null && replaceSlot != null && !selectionMode) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Choose ${replaceSlot.label} widget",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Tap any widget below to place it on your home screen",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    AetherButton(
                        label = "Cancel",
                        style = AetherButtonStyle.OUTLINED,
                        compact = true,
                        onClick = onClearReplaceTarget
                    )
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                if (selectionMode) {
                    val allSelected = bundles.isNotEmpty() && selectedIds.size == bundles.size
                    SelectionTopBar(
                        selectedCount = selectedIds.size,
                        allSelected = allSelected,
                        onToggleSelectAll = {
                            selectedIds = if (allSelected) emptySet() else bundles.mapTo(mutableSetOf()) { it.id }
                        },
                        onDone = exitSelection
                    )
                } else {
                    AetherLargeTopAppBar(
                        title = "Widgets",
                        scrollBehavior = scrollBehavior
                    ) {
                        AetherTopBarIconButton(
                            icon = Icons.Rounded.Tune,
                            contentDescription = "Widget settings",
                            onClick = { showEngineSheet = true }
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
        if (bundles.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = bottomContentPadding
                    )
            ) {
                if (replaceAppWidgetId != null && replaceSlot != null && !selectionMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = windowMargin, vertical = 8.dp)
                    ) {
                        renderReplaceBanner()
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    QuietEmptyState(
                        icon = Icons.Outlined.GridView,
                        title = "No widgets",
                        subtitle = "Tap + to create or import a widget"
                    )
                }
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
            val columns = when {
                isWideScreen && maxWidth >= 700.dp -> 3
                isWideScreen -> 2
                else -> 1
            }
            val compactWide = isWideScreen
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = windowMargin,
                    end = windowMargin,
                    top = if (compactWide) 0.dp else 8.dp,
                    bottom = bottomContentPadding + if (selectionMode) 104.dp else 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(if (compactWide) 10.dp else 16.dp)
            ) {
                if (!mediaAccessEnabled && (hasMusicWidgets || hasNotifWidgets) && !selectionMode) {
                    item(key = "media_access_banner") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .tactileClick { showNotificationAccessSheet = true },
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
                                        text = if (hasNotifWidgets) "Notification access needed" else "Now Playing access needed",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = if (hasNotifWidgets) {
                                            "Enable Notification Access for live media & notification tokens"
                                        } else {
                                            "Enable Notification Access for live songs & controls"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                AetherButton(
                                    label = "Enable",
                                    style = AetherButtonStyle.FILLED,
                                    compact = true,
                                    onClick = { showNotificationAccessSheet = true }
                                )
                            }
                        }
                    }
                }

                if (replaceAppWidgetId != null && replaceSlot != null && !selectionMode) {
                    item(key = "replace_widget_banner", contentType = "banner") {
                        renderReplaceBanner()
                    }
                }
                val pinnedCountsByBundleId = config.instanceBindings.values.groupingBy { it }.eachCount()
                val renderWidgetCard: @Composable (WidgetBundleRecord, Modifier) -> Unit = { bundle, itemModifier ->
                    val pinnedCount = pinnedCountsByBundleId[bundle.id] ?: 0
                    val styleOverride = config.styleOverrides[bundle.id] ?: WidgetStyleOverride()
                    val isReplaceMode = replaceAppWidgetId != null && replaceSlot != null
                    val isSelected = bundle.id in selectedIds

                    WidgetLivePreviewCard(
                        bundle = bundle,
                        pinnedCount = pinnedCount,
                        isReplaceMode = isReplaceMode,
                        isPinning = activePinningId == bundle.id,
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        compactWide = compactWide,
                        repository = repository,
                        toggleStates = config.toggleStates,
                        styleOverride = styleOverride,
                        renderTick = renderTick,
                        onClick = {
                            if (selectionMode) {
                                toggleSelection(bundle.id)
                            } else if (isReplaceMode) {
                                handlePlaceWidget(bundle)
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
                        onPin = { slot ->
                            if (isReplaceMode) {
                                handlePlaceWidget(bundle)
                            } else {
                                handlePinWidget(bundle, slot)
                            }
                        },
                        modifier = itemModifier
                    )
                }

                val emitCardItems: (String, List<WidgetBundleRecord>) -> Unit = { sectionKey, sectionBundles ->
                    if (columns == 1) {
                        items(
                            items = sectionBundles,
                            key = { it.id },
                            contentType = { "widget_card" }
                        ) { bundle ->
                            renderWidgetCard(
                                bundle,
                                Modifier.animateItem(
                                    fadeInSpec = AetherMotion.standardSpring(),
                                    placementSpec = AetherMotion.offsetSpring(),
                                    fadeOutSpec = AetherMotion.standardSpring()
                                )
                            )
                        }
                    } else {
                        val rows = sectionBundles.chunked(columns)
                        items(
                            items = rows,
                            key = { row -> "row::$sectionKey::${row.first().id}" },
                            contentType = { "widget_card_row" }
                        ) { rowBundles ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = AetherMotion.standardSpring(),
                                        placementSpec = AetherMotion.offsetSpring(),
                                        fadeOutSpec = AetherMotion.standardSpring()
                                    ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowBundles.forEach { bundle ->
                                    renderWidgetCard(bundle, Modifier.weight(1f))
                                }
                                repeat(columns - rowBundles.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                for ((groupName, groupItems) in groupedSections) {
                    val isExpanded = expandedGroupsOverlay[groupName]
                        ?: config.expandedGroups[groupName]
                        ?: defaultGroupExpanded
                    val groupIds = groupItems.mapTo(mutableSetOf()) { it.id }
                    val selectedInGroup = groupIds.count { it in selectedIds }
                    val allInGroupSelected = groupIds.isNotEmpty() && selectedInGroup == groupIds.size
                    val pinnedInGroup = groupItems.count { b -> (pinnedCountsByBundleId[b.id] ?: 0) > 0 }

                    val countLabel = if (groupItems.size == 1) "1 widget" else "${groupItems.size} widgets"
                    val groupSubtitle = buildString {
                        append(countLabel)
                        if (selectionMode && selectedInGroup > 0) {
                            append(" · $selectedInGroup selected")
                        } else if (pinnedInGroup > 0) {
                            append(" · $pinnedInGroup pinned")
                        }
                    }

                    item(key = "group_header::$groupName", contentType = "group_header") {
                        AetherGroupHeaderRow(
                            title = groupName,
                            subtitle = groupSubtitle,
                            isExpanded = isExpanded,
                            selectionMode = selectionMode,
                            hasSelection = selectedInGroup > 0,
                            allSelected = allInGroupSelected,
                            onToggleExpand = {
                                val next = !isExpanded
                                expandedGroupsOverlay = expandedGroupsOverlay + (groupName to next)
                                scope.launch { repository.setGroupExpanded(groupName, next) }
                            },
                            onToggleSelectGroup = {
                                selectedIds = if (allInGroupSelected) {
                                    selectedIds - groupIds
                                } else {
                                    selectedIds + groupIds
                                }
                            },
                            onOpenGroupMenu = {
                                groupMenuTarget = groupName to groupItems
                            },
                            onLongPressHeader = {
                                if (!selectionMode) {
                                    selectionMode = true
                                    selectedIds = groupIds
                                } else {
                                    selectedIds = if (allInGroupSelected) {
                                        selectedIds - groupIds
                                    } else {
                                        selectedIds + groupIds
                                    }
                                }
                            },
                            modifier = Modifier.animateItem(
                                fadeInSpec = AetherMotion.standardSpring(),
                                placementSpec = AetherMotion.offsetSpring(),
                                fadeOutSpec = AetherMotion.standardSpring()
                            )
                        )
                    }

                    if (isExpanded) {
                        emitCardItems(groupName, groupItems)
                    }
                }

                if (ungroupedBundles.isNotEmpty()) {
                    emitCardItems("__ungrouped__", ungroupedBundles)
                }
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

        LaunchedEffect(showEngineSheet) {
            if (showEngineSheet) {
                hasActiveWidgets = repository.dispatcher.hasAnyActiveWidgets()
            }
        }

        WidgetEngineSheet(
            visible = showEngineSheet,
            config = config,
            mediaAccessEnabled = mediaAccessEnabled,
            exactAlarmEnabled = exactAlarmEnabled,
            liveState = liveState,
            hasActiveWidgets = hasActiveWidgets,
            onUpdateModeChange = { mode ->
                scope.launch {
                    hasActiveWidgets = repository.dispatcher.hasAnyActiveWidgets()
                    repository.setUpdateMode(mode)
                }
            },
            onPauseOnBatterySaverChange = { pause ->
                scope.launch { repository.setPauseLiveOnBatterySaver(pause) }
            },
            onPauseInAppsChange = { pause ->
                scope.launch { repository.setPauseInApps(pause) }
            },
            onTapAnimationsChange = { enabled ->
                scope.launch { repository.setTapAnimationsEnabled(enabled) }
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

        val menuTarget = groupMenuTarget
        var lastMenuTarget by remember { mutableStateOf<Pair<String, List<WidgetBundleRecord>>?>(null) }
        if (menuTarget != null) {
            lastMenuTarget = menuTarget
        }
        val displayMenuTarget = menuTarget ?: lastMenuTarget
        AetherModalSheet(
            visible = menuTarget != null,
            title = displayMenuTarget?.first.orEmpty(),
            onDismiss = { groupMenuTarget = null }
        ) {
            if (displayMenuTarget != null) {
                val (gName, gItems) = displayMenuTarget
                val countLabel = if (gItems.size == 1) "1 widget" else "${gItems.size} widgets"
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                AetherSection {
                    AetherActionRow(
                        label = "Export group as .zip",
                        labelColor = AetherColors.Accent,
                        trailingText = "Downloads",
                        onClick = {
                            groupMenuTarget = null
                            scope.launch {
                                val res = repository.exportWidgetGroupPackToDownloads(gName)
                                res.onSuccess { savedPath ->
                                    onBanner("Saved to $savedPath", AetherBannerTone.SUCCESS)
                                }.onFailure { err ->
                                    onBanner(err.message ?: "Export failed", AetherBannerTone.ERROR)
                                }
                            }
                        }
                    )
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Rename group",
                        onClick = {
                            groupMenuTarget = null
                            renameGroupDraft = gName
                            renameGroupTarget = gName
                        }
                    )
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Select all in group",
                        onClick = {
                            groupMenuTarget = null
                            selectionMode = true
                            selectedIds = gItems.mapTo(mutableSetOf()) { it.id }
                        }
                    )
                }
            }
        }

        val activeRenameGroup = renameGroupTarget
        var lastRenameGroup by remember { mutableStateOf<String?>(null) }
        if (activeRenameGroup != null) {
            lastRenameGroup = activeRenameGroup
        }
        val displayRenameGroup = activeRenameGroup ?: lastRenameGroup
        AetherModalSheet(
            visible = activeRenameGroup != null,
            title = "Rename group",
            onDismiss = { renameGroupTarget = null }
        ) {
            if (displayRenameGroup != null) {
                val submitRename: () -> Unit = {
                    val trimmed = renameGroupDraft.trim()
                    if (trimmed.isNotEmpty()) {
                        renameGroupTarget = null
                        scope.launch {
                            val res = repository.renameWidgetGroup(displayRenameGroup, trimmed)
                            res.onSuccess {
                                onBanner("Renamed group to '$trimmed'", AetherBannerTone.SUCCESS)
                            }.onFailure { err ->
                                onBanner(err.message ?: "Rename failed", AetherBannerTone.ERROR)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = renameGroupDraft,
                    onValueChange = { renameGroupDraft = it.take(48) },
                    label = { Text("Group name") },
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
                    enabled = renameGroupDraft.trim().isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = submitRename
                )
            }
        }

        val pinnedDeleteCount = remember(selectedIds, config.instanceBindings) {
            config.instanceBindings.values.count { it in selectedIds }
        }
        ConfirmBatchDeleteDialog(
            visible = showDeleteConfirm,
            count = selectedIds.size,
            singularLabel = "widget",
            pluralLabel = "widgets",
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
    pinnedCount: Int,
    isReplaceMode: Boolean,
    isPinning: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    compactWide: Boolean = false,
    repository: WidgetRepository,
    toggleStates: Map<String, Boolean>,
    styleOverride: WidgetStyleOverride,
    renderTick: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPin: (WidgetSlot) -> Unit,
    modifier: Modifier = Modifier
) {
    val recommendedSlot = remember(bundle.canvasWidth, bundle.canvasHeight) {
        WidgetSlot.recommendForCanvas(bundle.canvasWidth, bundle.canvasHeight)
    }
    val ratio = remember(bundle.canvasWidth, bundle.canvasHeight, recommendedSlot) {
        val rawRatio = if (bundle.canvasWidth > 0f && bundle.canvasHeight > 0f) {
            bundle.canvasWidth / bundle.canvasHeight
        } else {
            recommendedSlot.defaultWidthDp.toFloat() / recommendedSlot.defaultHeightDp.toFloat()
        }
        rawRatio.coerceIn(0.45f, 4.2f)
    }
    val initialCached = remember(bundle.id) { WidgetCardPreviewCache.peekLatestForBundle(bundle.id) }
    var renderedPreview by remember(bundle.id) { mutableStateOf(initialCached) }
    var lastRenderedKey by remember(bundle.id) { mutableStateOf<String?>(null) }
    val hasInitialPreview = remember(bundle.id) { initialCached != null }
    val imageAlpha by animateFloatAsState(
        targetValue = if (renderedPreview != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (hasInitialPreview) 0 else 140),
        label = "widgetCardAlpha"
    )

    val toggleHash = remember(toggleStates) { toggleStates.hashCode() }
    val styleHash = remember(styleOverride) { styleOverride.hashCode() }
    LaunchedEffect(bundle.id, bundle.bundleDirPath, recommendedSlot, ratio, styleHash, toggleHash, renderTick) {
        val (cacheKey, renderKey, cachedHit) = withContext(Dispatchers.IO) {
            val f = File(bundle.bundleDirPath, "preset.json")
            val stamp = "${f.lastModified()}:${f.length()}"
            val cKey = "${bundle.id}|$stamp|${recommendedSlot.name}|$ratio|$styleHash|$toggleHash"
            val rKey = "$cKey|$renderTick"
            Triple(cKey, rKey, WidgetCardPreviewCache.get(cKey))
        }
        if (cachedHit != null) {
            renderedPreview = cachedHit
            if (lastRenderedKey == renderKey) return@LaunchedEffect
        }
        val next = withContext(Dispatchers.Default) {
            val preset = repository.loadPreset(bundle) ?: return@withContext null
            val targetW = 720
            val targetH = (targetW / ratio).roundToInt().coerceIn(170, 1280)
            val bmp = repository.renderer.render(
                preset = preset,
                bundleDir = File(bundle.bundleDirPath),
                targetWidthPx = targetW,
                targetHeightPx = targetH,
                toggleStates = toggleStates,
                styleOverride = styleOverride,
                fillTargetBounds = true,
                useCachedSnapshot = true
            ) ?: return@withContext null
            CachedWidgetPreview(bmp, detectWidgetPreviewStage(bmp))
        }
        if (next != null) {
            WidgetCardPreviewCache.put(bundle.id, cacheKey, next)
            renderedPreview = next
            lastRenderedKey = renderKey
        }
    }

    val shape = RoundedCornerShape(20.dp)
    val isPinned = pinnedCount > 0
    val subtitle = when {
        pinnedCount > 1 -> "${recommendedSlot.label} · Pinned ×$pinnedCount"
        pinnedCount == 1 -> "${recommendedSlot.label} · Pinned"
        else -> recommendedSlot.label
    }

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
            .semantics { role = Role.Button }
            .tactileCombinedClick(onLongClick = onLongClick, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compactWide) 12.dp else 16.dp,
                    vertical = if (compactWide) 10.dp else 16.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (compactWide) 8.dp else 14.dp)
        ) {
            val stageColor = when (renderedPreview?.stage ?: WidgetPreviewStage.NONE) {
                WidgetPreviewStage.DARK -> AetherColors.DarkPreviewBackdrop
                WidgetPreviewStage.LIGHT -> AetherColors.LightWidgetStageBackdrop
                WidgetPreviewStage.NONE -> Color.Transparent
            }
            val stageContent: @Composable () -> Unit = {
                val bmp = renderedPreview?.bitmap
                if (bmp != null && !bmp.isRecycled) {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = imageAlpha }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                }
            }
            if (compactWide) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                            .then(
                                if (stageColor != Color.Transparent) {
                                    Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(stageColor)
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                } else {
                                    Modifier.padding(2.dp)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        stageContent()
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .then(
                            if (stageColor != Color.Transparent) {
                                Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(stageColor)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            } else {
                                Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    stageContent()
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compactWide) 2.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compactWide) 8.dp else 12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = bundle.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = if (compactWide) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = if (isPinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                if (!selectionMode) {
                    val useSolidAccent = isReplaceMode || !isPinned
                    val pinLabel = when {
                        isReplaceMode -> "Place"
                        isPinning -> "Pinning…"
                        isPinned -> "Pin +"
                        else -> "Pin"
                    }
                    AetherButton(
                        label = pinLabel,
                        style = if (useSolidAccent) AetherButtonStyle.FILLED else AetherButtonStyle.TONAL,
                        compact = true,
                        enabled = !isPinning,
                        onClick = { onPin(recommendedSlot) }
                    )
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
}
