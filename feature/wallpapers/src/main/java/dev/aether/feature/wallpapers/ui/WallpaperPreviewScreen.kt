package dev.aether.feature.wallpapers.ui

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Tonality
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.video.videoFrameMillis
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.ConfirmDestructiveDialog
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.rememberReducedMotion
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

@Composable
fun WallpaperPreviewScreen(
    item: WallpaperItem,
    config: WallpaperConfig,
    repository: WallpaperRepository,
    onClose: () -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()
    val reducedMotion = rememberReducedMotion()
    val imageLoader = remember(context) { WallpaperImageLoader.get(context) }

    // Always force light (white) system bar icons over the opaque Color.Black preview stage + scrims,
    // and restore the prior Light/Dark appearance once the preview exits composition.
    DisposableEffect(view, context) {
        val window = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?.window
            ?: generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<Activity>()
                .firstOrNull()
                ?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            val prevLightStatus = controller.isAppearanceLightStatusBars
            val prevLightNav = controller.isAppearanceLightNavigationBars
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            onDispose {
                controller.isAppearanceLightStatusBars = prevLightStatus
                controller.isAppearanceLightNavigationBars = prevLightNav
            }
        } else {
            onDispose {}
        }
    }

    var showSettings by remember(item.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember(item.id) { mutableStateOf(false) }
    var showAdjustments by remember(item.id) { mutableStateOf(false) }
    var isComparingOriginal by remember(item.id) { mutableStateOf(false) }
    var suspendVideoPreview by remember(item.id) { mutableStateOf(false) }
    var isLifecyclePaused by remember { mutableStateOf(false) }
    var hasFirstVideoFrame by remember(item.id) { mutableStateOf(false) }
    var isLaunchingPicker by remember(item.id) { mutableStateOf(false) }
    var pendingApplyItemId by remember(item.id) { mutableStateOf<String?>(null) }
    var isDeletingActive by remember(item.id) { mutableStateOf(false) }

    val storedAdjustments = remember(config.adjustmentsByWallpaperId, item.id) {
        config.adjustmentsFor(item.id)
    }
    var draftAdjustments by remember(item.id) { mutableStateOf(storedAdjustments) }
    LaunchedEffect(storedAdjustments) {
        if (!showAdjustments) {
            draftAdjustments = storedAdjustments
        }
    }

    LaunchedEffect(showDeleteConfirm, config.activeWallpaperId, item.id) {
        isDeletingActive = if (showDeleteConfirm && config.activeWallpaperId == item.id) {
            repository.checkSystemAetherWallpaperActive()
        } else {
            false
        }
    }

    val effectiveAdjustments = if (isComparingOriginal) WallpaperAdjustments() else draftAdjustments
    val mediaColorFilter = remember(effectiveAdjustments) {
        WallpaperColorMath.toComposeColorFilter(effectiveAdjustments)
    }
    val mediaContentScale = when (config.scaleMode) {
        ScaleMode.CROP -> ContentScale.Crop
        ScaleMode.FIT -> ContentScale.Fit
    }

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
                    isLifecyclePaused = false
                    isLaunchingPicker = false
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isLifecyclePaused = true
                }
                Lifecycle.Event.ON_STOP -> {
                    suspendVideoPreview = true
                    isLifecyclePaused = true
                    hasFirstVideoFrame = false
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
        val appliedId = pendingApplyItemId ?: item.id
        pendingApplyItemId = null
        isLaunchingPicker = false
        scope.launch {
            val isSystemActive = withContext(Dispatchers.IO) {
                repository.isSystemAetherWallpaperActive()
            }
            if (result.resultCode == Activity.RESULT_OK || isSystemActive) {
                repository.commitActiveWallpaper(appliedId)
                onBanner("Wallpaper applied", AetherBannerTone.SUCCESS)
                onClose()
            } else {
                repository.setPendingWallpaper(null)
                suspendVideoPreview = false
            }
        }
    }

    // Always use an opaque black stage so Light mode never flashes white behind transitions,
    // cold video init, or ScaleMode.FIT letterboxing (matching AetherWallpaperService).
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when (item.type) {
            WallpaperType.VIDEO -> {
                val posterRequest = remember(context, item.filePath, item.type) {
                    val key = WallpaperImageLoader.thumbCacheKey(item.filePath, item.type)
                    ImageRequest.Builder(context)
                        .data(File(item.filePath))
                        .size(
                            WallpaperImageLoader.THUMB_WIDTH_PX,
                            WallpaperImageLoader.THUMB_HEIGHT_PX
                        )
                        .precision(Precision.INEXACT)
                        .memoryCacheKey(key)
                        .videoFrameMillis(WallpaperImageLoader.VIDEO_THUMB_FRAME_MS)
                        .crossfade(false)
                        .build()
                }
                if (!suspendVideoPreview) {
                    key(item.filePath) {
                        VideoTexturePreview(
                            filePath = item.filePath,
                            scaleMode = config.scaleMode,
                            muted = config.muted,
                            play = !isLifecyclePaused,
                            adjustments = effectiveAdjustments,
                            onFirstFrameRendered = { hasFirstVideoFrame = true },
                            onSurfaceReset = { hasFirstVideoFrame = false }
                        )
                    }
                }
                // Keep the cached grid thumbnail seamlessly on top until GL/Exo swaps frame 0,
                // and snap it back instantly whenever preview decoding is suspended.
                AnimatedVisibility(
                    visible = suspendVideoPreview || !hasFirstVideoFrame,
                    enter = EnterTransition.None,
                    exit = if (reducedMotion) {
                        ExitTransition.None
                    } else {
                        fadeOut(animationSpec = tween(durationMillis = 180))
                    }
                ) {
                    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && effectiveAdjustments.isBlurEnabled) {
                        val blurDp = with(LocalDensity.current) {
                            (effectiveAdjustments.blur * WallpaperAdjustments.MAX_BLUR_RADIUS_PX).toDp()
                        }
                        Modifier.blur(radius = blurDp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                    } else {
                        Modifier
                    }
                    AsyncImage(
                        model = posterRequest,
                        imageLoader = imageLoader,
                        contentDescription = null,
                        colorFilter = mediaColorFilter,
                        contentScale = mediaContentScale,
                        modifier = Modifier.fillMaxSize().then(blurMod)
                    )
                }
            }
            WallpaperType.PHOTO -> {
                val photoRequest = remember(context, item.filePath, item.type) {
                    val dm = context.resources.displayMetrics
                    val maxDim = max(dm.widthPixels, dm.heightPixels).coerceIn(1440, 2880)
                    val thumbKey = WallpaperImageLoader.thumbCacheKey(item.filePath, item.type)
                    ImageRequest.Builder(context)
                        .data(File(item.filePath))
                        .size(maxDim, maxDim)
                        .precision(Precision.INEXACT)
                        .placeholderMemoryCacheKey(thumbKey)
                        .crossfade(false)
                        .build()
                }
                val photoBlurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && effectiveAdjustments.isBlurEnabled) {
                    val blurDp = with(LocalDensity.current) {
                        (effectiveAdjustments.blur * WallpaperAdjustments.MAX_BLUR_RADIUS_PX).toDp()
                    }
                    Modifier.blur(radius = blurDp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                } else {
                    Modifier
                }
                AsyncImage(
                    model = photoRequest,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    colorFilter = mediaColorFilter,
                    contentScale = mediaContentScale,
                    modifier = Modifier.fillMaxSize().then(photoBlurMod)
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
                    icon = Icons.Rounded.BlurOn,
                    contentDescription = if (draftAdjustments.isBlurEnabled) "Disable blur" else "Blur 30%",
                    active = draftAdjustments.isBlurEnabled,
                    showBadgeDot = draftAdjustments.isBlurEnabled,
                    onClick = {
                        haptics.tick()
                        val nextBlur = if (draftAdjustments.isBlurEnabled) {
                            0f
                        } else {
                            WallpaperAdjustments.DEFAULT_BLUR_AMOUNT
                        }
                        val next = draftAdjustments.copy(blur = nextBlur)
                        draftAdjustments = next
                        scope.launch { repository.setAdjustments(item.id, next) }
                    }
                )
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
                            pendingApplyItemId = item.id
                            repository.setAdjustments(item.id, draftAdjustments)
                            // Release preview ExoPlayer before opening the live wallpaper picker
                            // so hardware video decoders are free for AetherWallpaperService.
                            if (item.type == WallpaperType.VIDEO) {
                                suspendVideoPreview = true
                                hasFirstVideoFrame = false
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
                                    pendingApplyItemId = null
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
                // Stop preview decoding before deleting the underlying file so exit slide stays clean.
                if (item.type == WallpaperType.VIDEO) {
                    suspendVideoPreview = true
                    hasFirstVideoFrame = false
                }
                scope.launch {
                    repository.delete(item.id)
                    onClose()
                }
            }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoTexturePreview(
    filePath: String,
    scaleMode: ScaleMode,
    muted: Boolean,
    play: Boolean,
    adjustments: WallpaperAdjustments,
    onFirstFrameRendered: () -> Unit,
    onSurfaceReset: () -> Unit
) {
    val appContext = LocalContext.current.applicationContext
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var glRendererRef by remember { mutableStateOf<VideoGlSurfaceRenderer?>(null) }
    var glOutputSurfaceRef by remember { mutableStateOf<Surface?>(null) }
    var usingDirectFallback by remember { mutableStateOf(false) }
    val playerReleased = remember { AtomicBoolean(false) }

    val latestScaleMode by rememberUpdatedState(scaleMode)
    val latestAdjustments by rememberUpdatedState(adjustments)
    val latestVideoWidth by rememberUpdatedState(videoWidth)
    val latestVideoHeight by rememberUpdatedState(videoHeight)
    val latestUsingDirectFallback by rememberUpdatedState(usingDirectFallback)
    val latestOnFirstFrame by rememberUpdatedState(onFirstFrameRendered)
    val latestOnSurfaceReset by rememberUpdatedState(onSurfaceReset)

    val exoPlayer = remember(filePath) {
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setEnableDecoderFallback(true)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(appContext, renderersFactory)
            .build()
            .apply {
                setAudioAttributes(audioAttributes, false)
                setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (muted) 0f else 1f
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(filePath))))
                prepare()
                playWhenReady = play
            }
    }

    LaunchedEffect(muted) {
        val targetVolume = if (muted) 0f else 1f
        if (!playerReleased.get() && exoPlayer.volume != targetVolume) {
            exoPlayer.volume = targetVolume
        }
    }

    LaunchedEffect(play) {
        if (!playerReleased.get() && exoPlayer.playWhenReady != play) {
            exoPlayer.playWhenReady = play
        }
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
            override fun onRenderedFirstFrame() {
                if (!playerReleased.get() && latestUsingDirectFallback) {
                    latestOnFirstFrame()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!playerReleased.get()) {
                    latestOnSurfaceReset()
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (playerReleased.get()) return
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
            // Release ExoPlayer first so MediaCodec stops producing frames before EGL teardown.
            playerReleased.set(true)
            runCatching { exoPlayer.removeListener(listener) }
            runCatching { exoPlayer.clearVideoSurface() }
            textureViewRef?.let { runCatching { exoPlayer.clearVideoTextureView(it) } }
            runCatching { exoPlayer.release() }
            glRendererRef?.release()
            glRendererRef = null
            glOutputSurfaceRef?.release()
            glOutputSurfaceRef = null
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            TextureView(ctx).apply {
                textureViewRef = this
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        if (playerReleased.get()) return
                        val outSurf = Surface(st)
                        glOutputSurfaceRef = outSurf
                        usingDirectFallback = false
                        var rendererRef: VideoGlSurfaceRenderer? = null

                        val renderer = VideoGlSurfaceRenderer(
                            outputSurface = outSurf,
                            initialWidth = width,
                            initialHeight = height,
                            initialScaleMode = latestScaleMode,
                            initialAdjustments = latestAdjustments,
                            onInputSurfaceReady = { inputSurf ->
                                if (playerReleased.get() || glRendererRef !== rendererRef) {
                                    return@VideoGlSurfaceRenderer
                                }
                                exoPlayer.setVideoSurface(inputSurf)
                                val vw = latestVideoWidth
                                val vh = latestVideoHeight
                                if (vw > 0 && vh > 0) {
                                    rendererRef?.updateVideoSize(vw, vh)
                                }
                            },
                            onInitError = {
                                if (playerReleased.get() || glRendererRef !== rendererRef) {
                                    return@VideoGlSurfaceRenderer
                                }
                                usingDirectFallback = true
                                glRendererRef?.release()
                                glRendererRef = null
                                glOutputSurfaceRef?.release()
                                glOutputSurfaceRef = null
                                exoPlayer.setVideoTextureView(this@apply)
                                applyTextureScale(this@apply, latestVideoWidth, latestVideoHeight, latestScaleMode)
                            },
                            onFirstFrameRendered = {
                                if (!playerReleased.get() && glRendererRef === rendererRef) {
                                    latestOnFirstFrame()
                                }
                            }
                        )
                        rendererRef = renderer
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
                        latestOnSurfaceReset()
                        if (!playerReleased.get()) {
                            runCatching { exoPlayer.clearVideoSurface() }
                            runCatching { exoPlayer.clearVideoTextureView(this@apply) }
                        }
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
    val viewW = textureView.width
    val viewH = textureView.height
    if (viewW <= 0 || viewH <= 0 || videoWidth <= 0 || videoHeight <= 0) return

    val (scaleX, scaleY) = VideoGlSurfaceRenderer.computeScaleFactors(
        viewW = viewW,
        viewH = viewH,
        vidW = videoWidth,
        vidH = videoHeight,
        mode = scaleMode
    )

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
