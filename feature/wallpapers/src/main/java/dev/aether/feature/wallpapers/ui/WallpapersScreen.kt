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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFrameMillis
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherLargeTopAppBar
import dev.aether.core.designsystem.components.AetherTopBarIconButton
import dev.aether.core.designsystem.components.ConfirmBatchDeleteDialog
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
    var isAetherWallpaperLive by remember { mutableStateOf(repository.isSystemAetherWallpaperActive()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAetherWallpaperLive = repository.isSystemAetherWallpaperActive()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(config?.activeWallpaperId) {
        isAetherWallpaperLive = repository.isSystemAetherWallpaperActive()
    }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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

    LaunchedEffect(selectionMode) {
        onSelectionModeChange(selectionMode)
    }
    DisposableEffect(Unit) {
        onDispose { onSelectionModeChange(false) }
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

    LaunchedEffect(importEvents) {
        importEvents?.collect {
            launchImport()
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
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
                if (items.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        val emptyHeight = (LocalConfiguration.current.screenHeightDp * 0.62f).dp
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(emptyHeight)
                        ) {
                            QuietEmptyState(
                                icon = Icons.Rounded.Wallpaper,
                                title = "No wallpapers",
                                subtitle = "Import photos or videos to set as a live wallpaper.",
                                onAction = launchImport
                            )
                        }
                    }
                } else {
                    items(
                        items = items,
                        key = { it.id }
                    ) { item ->
                        val isSelected = item.id in selectedIds
                        WallpaperGridCard(
                            item = item,
                            adjustments = config?.adjustmentsFor(item.id) ?: WallpaperAdjustments(),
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

        ConfirmBatchDeleteDialog(
            visible = showDeleteConfirm,
            count = selectedIds.size,
            singularLabel = "wallpaper",
            pluralLabel = "wallpapers",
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
    val stateParts = buildList {
        add(typeLabel)
        if (item.badge.isNotBlank()) add(item.badge)
        if (isActive) add("Active")
        if (isSelected) add("Selected")
    }.joinToString(", ")

    val request = remember(item.filePath, item.type) {
        ImageRequest.Builder(context)
            .data(File(item.filePath))
            .size(480, 820)
            .apply {
                if (item.type == WallpaperType.VIDEO) {
                    videoFrameMillis(500L)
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
            }
            .tactileCombinedClick(onLongClick = onLongClick, onClick = onClick)
    ) {
        val thumbColorFilter = remember(adjustments) {
            WallpaperColorMath.toComposeColorFilter(adjustments)
        }
        AsyncImage(
            model = request,
            imageLoader = imageLoader,
            contentDescription = null,
            colorFilter = thumbColorFilter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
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
