package dev.aether.feature.wallpapers.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import android.os.Build
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.video.videoFrameMillis
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherGroupHeaderRow
import dev.aether.core.designsystem.components.AetherLargeTopAppBar
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherTopBarIconButton
import dev.aether.core.designsystem.components.ConfirmBatchDeleteDialog
import dev.aether.core.designsystem.components.ConfirmDestructiveDialog
import dev.aether.core.designsystem.components.LocalAetherWindowMargin
import dev.aether.core.designsystem.components.QuietEmptyState
import dev.aether.core.designsystem.components.SelectionCheckBadge
import dev.aether.core.designsystem.components.SelectionDeleteBar
import dev.aether.core.designsystem.components.SelectionTopBar
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.tactileCombinedClick
import dev.aether.feature.wallpapers.data.WallpaperRepository
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import dev.aether.feature.wallpapers.model.WallpaperItem
import dev.aether.feature.wallpapers.model.WallpaperType
import dev.aether.feature.wallpapers.render.WallpaperColorMath
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpapersScreen(
    repository: WallpaperRepository,
    onSelectWallpaper: (WallpaperItem) -> Unit,
    onOpenSettings: () -> Unit = {},
    settingsNeedsAttention: Boolean = false,
    bottomContentPadding: Dp = 0.dp,
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> },
    importEvents: SharedFlow<Unit>? = null,
    onSelectionModeChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val items by repository.items.collectAsStateWithLifecycle(initialValue = repository.lastItems)
    val config by repository.config.collectAsStateWithLifecycle(initialValue = repository.lastConfig)
    val imageLoader = remember(context) { WallpaperImageLoader.get(context) }
    var isAetherWallpaperLive by remember { mutableStateOf(repository.lastSystemActive) }
    var resumeRefreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(config?.activeWallpaperId, resumeRefreshTick) {
        isAetherWallpaperLive = repository.checkSystemAetherWallpaperActive()
    }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var expandedGroupsOverlay by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var groupMenuTarget by remember { mutableStateOf<Pair<String, List<WallpaperItem>>?>(null) }
    var renameGroupTarget by remember { mutableStateOf<String?>(null) }
    var renameGroupDraft by remember { mutableStateOf("") }
    var deleteGroupTarget by remember { mutableStateOf<Pair<String, List<WallpaperItem>>?>(null) }

    LaunchedEffect(config?.expandedGroups) {
        val persisted = config?.expandedGroups ?: return@LaunchedEffect
        if (expandedGroupsOverlay.isNotEmpty()) {
            val pending = expandedGroupsOverlay.filter { (key, value) ->
                persisted[key] != value
            }
            if (pending.size != expandedGroupsOverlay.size) {
                expandedGroupsOverlay = pending
            }
        }
    }

    val (groupedSections, ungroupedItems) = remember(items) {
        val grouped = linkedMapOf<String, MutableList<WallpaperItem>>()
        val ungrouped = mutableListOf<WallpaperItem>()
        for (item in items) {
            val g = item.groupName?.trim()?.takeIf { it.isNotEmpty() }
            if (g == null) {
                ungrouped.add(item)
            } else {
                grouped.getOrPut(g) { mutableListOf() }.add(item)
            }
        }
        val sections = grouped.entries.map { (name, list) ->
            val immutable = list.toList()
            WallpaperGroupSection(
                name = name,
                items = immutable,
                ids = immutable.mapTo(mutableSetOf()) { it.id }
            )
        }
        sections to ungrouped.toList()
    }
    val defaultGroupExpanded = groupedSections.size == 1

    LaunchedEffect(items) {
        val validIds = items.mapTo(mutableSetOf()) { it.id }
        val pruned = selectedIds.intersect(validIds)
        if (pruned != selectedIds) selectedIds = pruned
        if (items.isEmpty() && selectionMode) {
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

    val latestOnSelectionModeChange by rememberUpdatedState(onSelectionModeChange)
    LaunchedEffect(selectionMode) {
        latestOnSelectionModeChange(selectionMode)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnSelectionModeChange(false) }
    }

    BackHandler(enabled = selectionMode, onBack = exitSelection)

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = repository.importFromUri(uri)
                res.onSuccess {
                    onBanner("Wallpaper imported", AetherBannerTone.SUCCESS)
                }.onFailure { err ->
                    onBanner(err.message ?: "Failed to import wallpaper", AetherBannerTone.ERROR)
                }
            }
        }
    }

    val launchImport = {
        pickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
    }

    val latestLaunchImport by rememberUpdatedState(launchImport)
    LaunchedEffect(importEvents) {
        importEvents?.collect {
            latestLaunchImport()
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { items.isNotEmpty() }
    )
    LaunchedEffect(items.isEmpty()) {
        if (items.isEmpty()) {
            scrollBehavior.state.heightOffset = 0f
        }
    }
    val gridState = rememberLazyGridState()
    val windowMargin = LocalAetherWindowMargin.current

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                if (selectionMode) {
                    val allSelected = items.isNotEmpty() && selectedIds.size == items.size
                    SelectionTopBar(
                        selectedCount = selectedIds.size,
                        allSelected = allSelected,
                        onToggleSelectAll = {
                            selectedIds = if (allSelected) emptySet() else items.mapTo(mutableSetOf()) { it.id }
                        },
                        onDone = exitSelection
                    )
                } else {
                    AetherLargeTopAppBar(
                        title = "Wallpapers",
                        scrollBehavior = scrollBehavior
                    ) {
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
            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = innerPadding.calculateTopPadding(),
                            bottom = bottomContentPadding
                        )
                ) {
                    // Wait for the first DataStore emission so cold start never flashes empty state.
                    if (config != null) {
                        QuietEmptyState(
                            icon = Icons.Outlined.Wallpaper,
                            title = "No wallpapers",
                            subtitle = "Tap + to import photos or videos"
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding()),
                    contentPadding = PaddingValues(
                        start = windowMargin,
                        end = windowMargin,
                        top = 8.dp,
                        bottom = bottomContentPadding + if (selectionMode) 104.dp else 96.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (section in groupedSections) {
                        val groupName = section.name
                        val groupItems = section.items
                        val groupIds = section.ids
                        val isExpanded = expandedGroupsOverlay[groupName]
                            ?: config?.expandedGroups?.get(groupName)
                            ?: defaultGroupExpanded
                        val selectedInGroup = groupIds.count { it in selectedIds }
                        val allInGroupSelected = groupIds.isNotEmpty() && selectedInGroup == groupIds.size
                        val hasActiveInGroup = isAetherWallpaperLive &&
                            config?.activeWallpaperId in groupIds
                        val countLabel = if (groupItems.size == 1) "1 wallpaper" else "${groupItems.size} wallpapers"
                        val subtitle = buildString {
                            append(countLabel)
                            if (selectionMode && selectedInGroup > 0) {
                                append(" · $selectedInGroup selected")
                            } else if (hasActiveInGroup) {
                                append(" · Active")
                            }
                        }

                        item(
                            key = "group_header::$groupName",
                            contentType = "group_header",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            AetherGroupHeaderRow(
                                title = groupName,
                                subtitle = subtitle,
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
                            items(
                                items = groupItems,
                                key = { it.id },
                                contentType = { "wallpaper_card" }
                            ) { item ->
                                val isSelected = item.id in selectedIds
                                WallpaperGridCard(
                                    item = item,
                                    adjustments = config?.adjustmentsFor(item.id) ?: DEFAULT_ADJUSTMENTS,
                                    isActive = isAetherWallpaperLive && config?.activeWallpaperId == item.id,
                                    selectionMode = selectionMode,
                                    isSelected = isSelected,
                                    imageLoader = imageLoader,
                                    onClick = {
                                        if (selectionMode) {
                                            toggleSelection(item.id)
                                        } else {
                                            onSelectWallpaper(item)
                                        }
                                    },
                                    onLongClick = {
                                        if (!selectionMode) {
                                            selectionMode = true
                                            selectedIds = setOf(item.id)
                                        } else {
                                            toggleSelection(item.id)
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

                    if (ungroupedItems.isNotEmpty() && groupedSections.isNotEmpty()) {
                        item(
                            key = "group_spacer::ungrouped",
                            contentType = "group_spacer",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }

                    items(
                        items = ungroupedItems,
                        key = { it.id },
                        contentType = { "wallpaper_card" }
                    ) { item ->
                        val isSelected = item.id in selectedIds
                        WallpaperGridCard(
                            item = item,
                            adjustments = config?.adjustmentsFor(item.id) ?: DEFAULT_ADJUSTMENTS,
                            isActive = isAetherWallpaperLive && config?.activeWallpaperId == item.id,
                            selectionMode = selectionMode,
                            isSelected = isSelected,
                            imageLoader = imageLoader,
                            onClick = {
                                if (selectionMode) {
                                    toggleSelection(item.id)
                                } else {
                                    onSelectWallpaper(item)
                                }
                            },
                            onLongClick = {
                                if (!selectionMode) {
                                    selectionMode = true
                                    selectedIds = setOf(item.id)
                                } else {
                                    toggleSelection(item.id)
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

        val menuTarget = groupMenuTarget
        val lastMenuTarget = remember { LastNonNull<Pair<String, List<WallpaperItem>>>() }
        if (menuTarget != null) {
            lastMenuTarget.value = menuTarget
        }
        val displayMenuTarget = menuTarget ?: lastMenuTarget.value
        AetherModalSheet(
            visible = menuTarget != null,
            title = displayMenuTarget?.first.orEmpty(),
            onDismiss = { groupMenuTarget = null }
        ) {
            if (displayMenuTarget != null) {
                val (gName, gItems) = displayMenuTarget
                val countLabel = if (gItems.size == 1) "1 wallpaper" else "${gItems.size} wallpapers"
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                AetherSection {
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
                Spacer(modifier = Modifier.height(14.dp))
                AetherSection {
                    AetherActionRow(
                        label = "Delete group",
                        labelColor = AetherColors.Red,
                        onClick = {
                            groupMenuTarget = null
                            deleteGroupTarget = gName to gItems
                        }
                    )
                }
            }
        }

        val activeRenameGroup = renameGroupTarget
        val lastRenameGroup = remember { LastNonNull<String>() }
        if (activeRenameGroup != null) {
            lastRenameGroup.value = activeRenameGroup
        }
        val displayRenameGroup = activeRenameGroup ?: lastRenameGroup.value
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
                            val res = repository.renameWallpaperGroup(displayRenameGroup, trimmed)
                            res.onSuccess { renamedCount ->
                                if (renamedCount > 0) {
                                    onBanner("Renamed group to '$trimmed'", AetherBannerTone.SUCCESS)
                                }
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

        val activeDeleteGroup = deleteGroupTarget
        val lastDeleteGroup = remember { LastNonNull<Pair<String, List<WallpaperItem>>>() }
        if (activeDeleteGroup != null) {
            lastDeleteGroup.value = activeDeleteGroup
        }
        val displayDeleteGroup = activeDeleteGroup ?: lastDeleteGroup.value
        val deleteGroupCount = displayDeleteGroup?.second?.size ?: 0
        val deleteGroupHasActive = isAetherWallpaperLive &&
            displayDeleteGroup?.second?.any { it.id == config?.activeWallpaperId } == true
        val deleteGroupLabel = if (deleteGroupCount == 1) "wallpaper" else "wallpapers"
        ConfirmDestructiveDialog(
            visible = activeDeleteGroup != null,
            title = "Delete '${displayDeleteGroup?.first.orEmpty()}'?",
            message = buildString {
                append("This permanently removes $deleteGroupCount $deleteGroupLabel from Aether.")
                if (deleteGroupHasActive) {
                    append("\n\nThe currently active wallpaper is in this group and will be cleared.")
                }
            },
            confirmLabel = "Delete group",
            onCancel = { deleteGroupTarget = null },
            onConfirm = {
                val target = deleteGroupTarget ?: return@ConfirmDestructiveDialog
                deleteGroupTarget = null
                val ids = target.second.map { it.id }
                scope.launch {
                    repository.deleteMany(ids)
                    val label = if (ids.size == 1) "wallpaper" else "wallpapers"
                    onBanner("Deleted ${ids.size} $label", AetherBannerTone.INFO)
                }
            }
        )

        val deletingActiveInBatch = isAetherWallpaperLive &&
            config?.activeWallpaperId in selectedIds
        ConfirmBatchDeleteDialog(
            visible = showDeleteConfirm,
            count = selectedIds.size,
            singularLabel = "wallpaper",
            pluralLabel = "wallpapers",
            warningText = if (deletingActiveInBatch) {
                "Your currently active wallpaper is selected. Deleting it will clear the active wallpaper."
            } else {
                null
            },
            onConfirm = {
                val idsToDelete = selectedIds.toList()
                showDeleteConfirm = false
                selectionMode = false
                selectedIds = emptySet()
                scope.launch {
                    repository.deleteMany(idsToDelete)
                    val label = if (idsToDelete.size == 1) "wallpaper" else "wallpapers"
                    onBanner("Deleted ${idsToDelete.size} $label", AetherBannerTone.INFO)
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

private val DEFAULT_ADJUSTMENTS = WallpaperAdjustments()

private data class WallpaperGroupSection(
    val name: String,
    val items: List<WallpaperItem>,
    val ids: Set<String>
)

private class LastNonNull<T>(var value: T? = null)

@Composable
private fun WallpaperGridCard(
    item: WallpaperItem,
    adjustments: WallpaperAdjustments,
    isActive: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    imageLoader: coil3.ImageLoader,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(20.dp)
    val typeLabel = if (item.type == WallpaperType.VIDEO) "Video wallpaper" else "Photo wallpaper"
    val displayLabel = remember(item.fileName, item.badge) {
        WallpaperRepository.formatDisplayLabel(item)
    }
    val roleLabel = remember(item.fileName) {
        WallpaperRepository.formatRoleLabel(item.fileName)
    }
    val stateParts = remember(displayLabel, item.groupName, roleLabel, typeLabel, item.badge, isActive, isSelected) {
        buildList {
            add(displayLabel)
            if (!item.groupName.isNullOrBlank()) add("Group ${item.groupName}")
            if (!roleLabel.isNullOrBlank() && !displayLabel.contains("($roleLabel)", ignoreCase = true)) {
                add(roleLabel)
            }
            add(typeLabel)
            if (item.badge.isNotBlank()) add(item.badge)
            if (isActive) add("Active")
            if (isSelected) add("Selected")
        }.joinToString(", ")
    }

    val request = remember(context, item.filePath, item.type) {
        ImageRequest.Builder(context)
            .data(File(item.filePath))
            .size(
                WallpaperImageLoader.THUMB_WIDTH_PX,
                WallpaperImageLoader.THUMB_HEIGHT_PX
            )
            .precision(Precision.INEXACT)
            .memoryCacheKey(WallpaperImageLoader.thumbCacheKey(item.filePath, item.type))
            .apply {
                if (item.type == WallpaperType.VIDEO) {
                    videoFrameMillis(WallpaperImageLoader.VIDEO_THUMB_FRAME_MS)
                }
            }
            .build()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(9f / 15.5f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(
                if (isSelected) {
                    Modifier.border(width = 2.5.dp, color = MaterialTheme.colorScheme.primary, shape = shape)
                } else {
                    Modifier.border(width = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape = shape)
                }
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = stateParts
                if (selectionMode) {
                    selected = isSelected
                }
            }
            .tactileCombinedClick(onLongClick = onLongClick, onClick = onClick)
    ) {
        val thumbColorFilter = remember(adjustments) {
            WallpaperColorMath.toComposeColorFilter(adjustments)
        }
        val thumbBlurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && adjustments.isBlurEnabled) {
            val blurDp = with(LocalDensity.current) {
                (adjustments.blur * WallpaperAdjustments.MAX_BLUR_RADIUS_PX * 0.30f).toDp()
            }
            Modifier.blur(radius = blurDp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
        } else {
            Modifier
        }
        AsyncImage(
            model = request,
            imageLoader = imageLoader,
            contentDescription = null,
            colorFilter = thumbColorFilter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().then(thumbBlurMod)
        )

        // Subtle scrims keep badges legible over bright or busy wallpapers
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(64.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.56f))
                    )
                )
        )

        if (selectionMode && isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AetherColors.SelectionTint)
            )
        }

        if (selectionMode) {
            SelectionCheckBadge(
                selected = isSelected,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(CircleShape)
                .background(AetherColors.BadgeScrim)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = item.badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }

        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Active",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
