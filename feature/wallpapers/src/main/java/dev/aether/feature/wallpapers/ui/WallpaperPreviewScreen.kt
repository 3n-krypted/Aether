package dev.aether.feature.wallpapers.ui

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Tonality
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.ConfirmDestructiveDialog
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.feature.wallpapers.data.WallpaperRepository
import dev.aether.feature.wallpapers.model.ScaleMode
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import dev.aether.feature.wallpapers.model.WallpaperConfig
import dev.aether.feature.wallpapers.model.WallpaperItem
import dev.aether.feature.wallpapers.model.WallpaperType
import dev.aether.feature.wallpapers.render.VideoGlSurfaceRenderer
import dev.aether.feature.wallpapers.render.WallpaperColorMath
import dev.aether.feature.wallpapers.service.AetherWallpaperService
import dev.aether.feature.wallpapers.service.WallpaperPauseTileService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun WallpaperPreviewScreen(
    item: WallpaperItem,
    config: WallpaperConfig,
    repository: WallpaperRepository,
    onClose: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()
    var showSettings by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAdjustments by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var suspendVideoPreview by remember { mutableStateOf(false) }
    var isLaunchingPicker by remember { mutableStateOf(false) }

    val storedAdjustments = remember(config.adjustmentsByWallpaperId, item.id) {
        config.adjustmentsFor(item.id)
    }
    var draftAdjustments by remember(item.id) { mutableStateOf(storedAdjustments) }
    LaunchedEffect(storedAdjustments) {
        if (!showAdjustments) {
            draftAdjustments = storedAdjustments
        }
    }

    val effectiveAdjustments = if (isComparingOriginal) WallpaperAdjustments() else draftAdjustments

    BackHandler(enabled = showAdjustments || showDeleteConfirm || showSettings) {
        when {
            showAdjustments -> {
                showAdjustments = false
                isComparingOriginal = false
                scope.launch { repository.setAdjustments(item.id, draftAdjustments) }
            }
            showDeleteConfirm -> showDeleteConfirm = false
            showSettings -> showSettings = false
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    suspendVideoPreview = false
                    isLaunchingPicker = false
                }
                Lifecycle.Event.ON_STOP -> {
                    suspendVideoPreview = true
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val liveWallpaperLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isLaunchingPicker = false
        scope.launch {
            val expectedComponent = ComponentName(context, AetherWallpaperService::class.java)
            val currentComponent = runCatching {
                WallpaperManager.getInstance(context).wallpaperInfo?.component
            }.getOrNull()

            if (result.resultCode == Activity.RESULT_OK || currentComponent == expectedComponent) {
                repository.commitActiveWallpaper(item.id)
                onBanner("Wallpaper applied", AetherBannerTone.SUCCESS)
                onClose()
            } else {
                repository.setPendingWallpaper(null)
                suspendVideoPreview = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AetherColors.Canvas)
    ) {
        when (item.type) {
            WallpaperType.VIDEO -> {
                if (!suspendVideoPreview) {
                    VideoTexturePreview(
                        filePath = item.filePath,
                        scaleMode = config.scaleMode,
                        muted = config.muted,
                        adjustments = effectiveAdjustments
                    )
                }
            }
            WallpaperType.PHOTO -> {
                val imageLoader = remember(context) { WallpaperImageLoader.get(context) }
                val photoColorFilter = remember(effectiveAdjustments) {
                    WallpaperColorMath.toComposeColorFilter(effectiveAdjustments)
                }
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(File(item.filePath))
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = null,
                    colorFilter = photoColorFilter,
                    contentScale = when (config.scaleMode) {
                        ScaleMode.CROP -> ContentScale.Crop
                        ScaleMode.FIT -> ContentScale.Fit
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Edge scrims preserve status bar, controls & Apply pill legibility over bright wallpapers
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(124.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.64f),
                            Color.Black.copy(alpha = 0.24f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(176.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.34f),
                            Color.Black.copy(alpha = 0.72f)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewGlassCircleButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = {
                    if (showAdjustments) {
                        showAdjustments = false
                        isComparingOriginal = false
                        scope.launch { repository.setAdjustments(item.id, draftAdjustments) }
                    } else {
                        onClose()
                    }
                }
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PreviewGlassCircleButton(
                    icon = Icons.Rounded.Tonality,
                    contentDescription = "Color adjustments",
                    active = showAdjustments,
                    showBadgeDot = !draftAdjustments.isDefault && !showAdjustments,
                    onClick = {
                        if (showAdjustments) {
                            showAdjustments = false
                            isComparingOriginal = false
                            scope.launch { repository.setAdjustments(item.id, draftAdjustments) }
                        } else {
                            showSettings = false
                            showAdjustments = true
                        }
                    }
                )
                PreviewGlassCircleButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Wallpaper settings",
                    onClick = {
                        if (showAdjustments) {
                            showAdjustments = false
                            isComparingOriginal = false
                            scope.launch { repository.setAdjustments(item.id, draftAdjustments) }
                        }
                        showSettings = true
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = !showAdjustments,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 26.dp),
            enter = fadeIn(AetherMotion.standardSpring()),
            exit = fadeOut(AetherMotion.standardSpring())
        ) {
            val previewCaption = remember(item.groupName, item.fileName, item.badge) {
                val role = WallpaperRepository.formatRoleLabel(item.fileName)
                val group = item.groupName?.trim()?.takeIf { it.isNotEmpty() }
                when {
                    group != null && role != null -> "$group · $role"
                    group != null -> group
                    else -> WallpaperRepository.formatDisplayLabel(item)
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = previewCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
                AetherButton(
                    label = if (isLaunchingPicker) "Opening…" else "Apply",
                    style = AetherButtonStyle.FILLED,
                    shadowElevation = 6.dp,
                    enabled = !isLaunchingPicker,
                    onClick = {
                        haptics.confirm()
                        scope.launch {
                            isLaunchingPicker = true
                            repository.setAdjustments(item.id, draftAdjustments)
                            // Release preview ExoPlayer before opening the live wallpaper picker
                            // so hardware video decoders are free for AetherWallpaperService.
                            if (item.type == WallpaperType.VIDEO) {
                                suspendVideoPreview = true
                            }
                            repository.setPendingWallpaper(item.id)
                            if (item.type == WallpaperType.VIDEO) {
                                delay(120L)
                            }
                            val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                                putExtra(
                                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                                    ComponentName(context, AetherWallpaperService::class.java)
                                )
                            }
                            runCatching { liveWallpaperLauncher.launch(intent) }
                                .onFailure {
                                    isLaunchingPicker = false
                                    repository.commitActiveWallpaper(item.id)
                                    onClose()
                                }
                        }
                    }
                )
            }
        }

        WallpaperAdjustmentsPanel(
            visible = showAdjustments,
            adjustments = draftAdjustments,
            isComparingOriginal = isComparingOriginal,
            onAdjustmentsChange = { next ->
                draftAdjustments = next
            },
            onAdjustmentsCommit = { committed ->
                scope.launch { repository.setAdjustments(item.id, committed) }
            },
            onCompareOriginalChange = { comparing ->
                isComparingOriginal = comparing
            },
            onResetAll = {
                val reset = WallpaperAdjustments()
                draftAdjustments = reset
                isComparingOriginal = false
                scope.launch { repository.resetAdjustments(item.id) }
            },
            onDone = {
                showAdjustments = false
                isComparingOriginal = false
                scope.launch { repository.setAdjustments(item.id, draftAdjustments) }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        WallpaperSettingsSheet(
            visible = showSettings,
            mediaType = item.type,
            config = config,
            adjustments = draftAdjustments,
            onOpenAdjustments = {
                showSettings = false
                showAdjustments = true
            },
            onScaleModeChange = { scope.launch { repository.setScaleMode(it) } },
            onMutedChange = { scope.launch { repository.setMuted(it) } },
            onAutoPauseChange = { scope.launch { repository.setAutoPause(it) } },
            onManualPauseChange = { paused ->
                scope.launch {
                    repository.setManuallyPaused(paused)
                    onBanner(
                        if (paused) "Live wallpaper paused" else "Live wallpaper playing",
                        AetherBannerTone.INFO
                    )
                }
            },
            onAddControlCenterTile = {
                showSettings = false
                WallpaperPauseTileService.requestAddTile(context) { msg, ok ->
                    onBanner(msg, if (ok) AetherBannerTone.SUCCESS else AetherBannerTone.INFO)
                }
            },
            onDelete = {
                showSettings = false
                showDeleteConfirm = true
            },
            onDismiss = { showSettings = false }
        )

        val isDeletingActive = remember(showDeleteConfirm, config.activeWallpaperId, item.id) {
            showDeleteConfirm &&
                config.activeWallpaperId == item.id &&
                repository.isSystemAetherWallpaperActive()
        }
        ConfirmDestructiveDialog(
            visible = showDeleteConfirm,
            title = "Delete wallpaper?",
            message = if (isDeletingActive) {
                "This wallpaper is currently active on your home screen. Deleting it will clear the active wallpaper."
            } else {
                "This will permanently remove the wallpaper from Aether."
            },
            confirmLabel = "Delete",
            onCancel = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    repository.delete(item.id)
                    onClose()
                }
            }
        )
    }
}

@Composable
private fun VideoTexturePreview(
    filePath: String,
    scaleMode: ScaleMode,
    muted: Boolean,
    adjustments: WallpaperAdjustments
) {
    val context = LocalContext.current
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var glRendererRef by remember { mutableStateOf<VideoGlSurfaceRenderer?>(null) }
    var glOutputSurfaceRef by remember { mutableStateOf<Surface?>(null) }
    var usingDirectFallback by remember { mutableStateOf(false) }

    val latestScaleMode by rememberUpdatedState(scaleMode)
    val latestAdjustments by rememberUpdatedState(adjustments)
    val latestVideoWidth by rememberUpdatedState(videoWidth)
    val latestVideoHeight by rememberUpdatedState(videoHeight)

    val exoPlayer = remember(filePath) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = if (muted) 0f else 1f
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(filePath))))
            prepare()
            playWhenReady = true
        }
    }

    LaunchedEffect(muted) {
        exoPlayer.volume = if (muted) 0f else 1f
    }

    LaunchedEffect(adjustments, glRendererRef) {
        glRendererRef?.updateAdjustments(adjustments)
    }

    LaunchedEffect(videoWidth, videoHeight, scaleMode, textureViewRef, glRendererRef, usingDirectFallback) {
        val renderer = glRendererRef
        if (renderer != null && !usingDirectFallback) {
            renderer.updateScaleMode(scaleMode)
            if (videoWidth > 0 && videoHeight > 0) {
                renderer.updateVideoSize(videoWidth, videoHeight)
            }
        } else if (usingDirectFallback) {
            textureViewRef?.let { tv ->
                applyTextureScale(tv, videoWidth, videoHeight, scaleMode)
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val effW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(0)
                videoWidth = effW
                videoHeight = videoSize.height
                if (effW > 0 && videoSize.height > 0) {
                    glRendererRef?.updateVideoSize(effW, videoSize.height)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.clearVideoSurface() }
            textureViewRef?.let { runCatching { exoPlayer.clearVideoTextureView(it) } }
            glRendererRef?.release()
            glRendererRef = null
            glOutputSurfaceRef?.release()
            glOutputSurfaceRef = null
            exoPlayer.release()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            TextureView(ctx).apply {
                textureViewRef = this
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        val outSurf = Surface(st)
                        glOutputSurfaceRef = outSurf
                        usingDirectFallback = false

                        val renderer = VideoGlSurfaceRenderer(
                            outputSurface = outSurf,
                            initialWidth = width,
                            initialHeight = height,
                            initialScaleMode = latestScaleMode,
                            initialAdjustments = latestAdjustments,
                            onInputSurfaceReady = { inputSurf ->
                                exoPlayer.setVideoSurface(inputSurf)
                                val vw = latestVideoWidth
                                val vh = latestVideoHeight
                                if (vw > 0 && vh > 0) {
                                    glRendererRef?.updateVideoSize(vw, vh)
                                }
                            },
                            onInitError = {
                                usingDirectFallback = true
                                glRendererRef?.release()
                                glRendererRef = null
                                glOutputSurfaceRef?.release()
                                glOutputSurfaceRef = null
                                exoPlayer.setVideoTextureView(this@apply)
                                applyTextureScale(this@apply, latestVideoWidth, latestVideoHeight, latestScaleMode)
                            }
                        )
                        glRendererRef = renderer
                        renderer.start()
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                        val renderer = glRendererRef
                        if (renderer != null && !usingDirectFallback) {
                            renderer.updateViewport(width, height)
                        } else {
                            applyTextureScale(this@apply, latestVideoWidth, latestVideoHeight, latestScaleMode)
                        }
                    }

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        runCatching { exoPlayer.clearVideoSurface() }
                        glRendererRef?.release()
                        glRendererRef = null
                        glOutputSurfaceRef?.release()
                        glOutputSurfaceRef = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        }
    )
}

private fun applyTextureScale(
    textureView: TextureView,
    videoWidth: Int,
    videoHeight: Int,
    scaleMode: ScaleMode
) {
    val viewW = textureView.width.toFloat()
    val viewH = textureView.height.toFloat()
    if (viewW <= 0f || viewH <= 0f || videoWidth <= 0 || videoHeight <= 0) return

    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val viewRatio = viewW / viewH

    val scaleX: Float
    val scaleY: Float
    when (scaleMode) {
        ScaleMode.CROP -> {
            if (videoRatio > viewRatio) {
                scaleX = videoRatio / viewRatio
                scaleY = 1f
            } else {
                scaleX = 1f
                scaleY = viewRatio / videoRatio
            }
        }
        ScaleMode.FIT -> {
            if (videoRatio > viewRatio) {
                scaleX = 1f
                scaleY = viewRatio / videoRatio
            } else {
                scaleX = videoRatio / viewRatio
                scaleY = 1f
            }
        }
    }

    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, viewW * 0.5f, viewH * 0.5f)
    }
    textureView.setTransform(matrix)
}

@Composable
private fun PreviewGlassCircleButton(
    icon: ImageVector,
    contentDescription: String? = null,
    active: Boolean = false,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = if (active) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.48f)
    val fgColor = if (active) MaterialTheme.colorScheme.onPrimary else Color.White

    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                tint = fgColor,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp)
            )
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 7.dp, end = 7.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}
