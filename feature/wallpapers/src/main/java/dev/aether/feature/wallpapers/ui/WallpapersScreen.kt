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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Wallpaper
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFrameMillis
import dev.aether.core.designsystem.components.AetherBannerTone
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
import dev.aether.core.designsystem.theme.tactileCombinedClick
import dev.aether.feature.wallpapers.data.WallpaperRepository
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import dev.aether.feature.wallpapers.model.WallpaperItem
import dev.aether.feature.wallpapers.render.WallpaperColorMath
import dev.aether.feature.wallpapers.model.WallpaperType
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun WallpapersScreen(
    repository: WallpaperRepository,
    onSelectWallpaper: (WallpaperItem) -> Unit,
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
                scope.launch {
                    isAetherWallpaperLive = repository.syncActiveStateWithSystem()
                }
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
            scope.launch { repository.importFromUri(uri) }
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

    val gridState = rememberLazyGridState()
    val collapsePx = with(LocalDensity.current) { 56.dp.toPx() }
    val collapseProgress by remember {
        derivedStateOf {
            if (gridState.firstVisibleItemIndex > 0) 1f
            else (gridState.firstVisibleItemScrollOffset / collapsePx).coerceIn(0f, 1f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = if (selectionMode) 108.dp else 116.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "header", span = { GridItemSpan(2) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 54.dp)
                ) {
                    LargeHeaderTitle(
                        title = "Wallpapers",
                        collapseProgress = { collapseProgress },
                        horizontalPadding = 0.dp
                    )
                }
            }

            if (items.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(2) }) {
                    val emptyHeight = (LocalConfiguration.current.screenHeightDp * 0.68f).dp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(emptyHeight)
                    ) {
                        QuietEmptyState(
                            icon = Icons.Rounded.Wallpaper,
                            title = "No Wallpapers",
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

        if (selectionMode) {
            val allSelected = items.isNotEmpty() && selectedIds.size == items.size
            SelectionTopBar(
                selectedCount = selectedIds.size,
                allSelected = allSelected,
                onToggleSelectAll = {
                    selectedIds = if (allSelected) emptySet() else items.mapTo(mutableSetOf()) { it.id }
                },
                onDone = exitSelection,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        } else {
            CompactFrostedTopBar(
                title = "Wallpapers",
                collapseProgress = { collapseProgress },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {}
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

        ConfirmBatchDeleteSheet(
            visible = showDeleteConfirm,
            count = selectedIds.size,
            singularLabel = "Wallpaper",
            pluralLabel = "Wallpapers",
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
    val shape = RoundedCornerShape(24.dp)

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
            .background(AetherColors.SurfaceElevated)
            .border(
                width = if (isSelected) 2.dp else 0.5.dp,
                color = if (isSelected) AetherColors.Accent else AetherColors.Hairline,
                shape = shape
            )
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
                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            BasicText(
                text = item.badge,
                style = AetherTypography.TabLabel.copy(
                    color = AetherColors.LabelPrimary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp
                )
            )
        }

        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(AetherColors.Accent)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                BasicText(
                    text = "Active",
                    style = AetherTypography.TabLabel.copy(
                        color = AetherColors.OnAccent,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}
