package dev.aether.feature.wallpapers.service

import android.app.WallpaperColors
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.wallpapers.data.WallpaperRepository
import dev.aether.feature.wallpapers.model.ScaleMode
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import dev.aether.feature.wallpapers.model.WallpaperConfig
import dev.aether.feature.wallpapers.model.WallpaperItem
import dev.aether.feature.wallpapers.model.WallpaperType
import dev.aether.feature.wallpapers.render.VideoGlSurfaceRenderer
import dev.aether.feature.wallpapers.render.WallpaperBlurHelper
import dev.aether.feature.wallpapers.render.WallpaperColorMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.min

class AetherWallpaperService : WallpaperService() {

    private val repository: WallpaperRepository by lazy {
        WallpaperRepository(
            context = applicationContext,
            directories = AppDirectories(applicationContext),
            preferences = PreferencesStore(applicationContext)
        )
    }

    override fun onCreateEngine(): Engine = AetherEngine()

    private inner class AetherEngine : Engine() {

        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val drawMatrix = Matrix()

        private var exoPlayer: ExoPlayer? = null
        private var glRenderer: VideoGlSurfaceRenderer? = null
        private var glOutputSurface: Surface? = null
        private var glInputSurface: Surface? = null
        private var directFallbackSurface: Surface? = null
        private var glInitFailedForSurface: Boolean = false

        private var currentBitmap: Bitmap? = null
        private var currentBlurredBitmap: Bitmap? = null
        private var cachedBlurKey: String = ""
        private var currentPhotoJob: Job? = null
        private var colorExtractJob: Job? = null
        private var formatFlipJob: Job? = null

        @Volatile private var cachedWallpaperColors: WallpaperColors? = null
        @Volatile private var cachedColorsKey: String = ""

        private var activeItem: WallpaperItem? = null
        private var currentConfig: WallpaperConfig = WallpaperConfig()
        private var currentAdjustments: WallpaperAdjustments = WallpaperAdjustments()
        private var loadedFilePath: String? = null

        private var hasLoadedState = false
        private var surfaceReady = false
        private var surfaceUsedByCanvas = false
        private var surfaceUsedByGl = false
        private var formatFlipAttempted = false
        private var retriedAfterError = false
        private var currentPixelFormat = PixelFormat.OPAQUE
        private var surfaceWidth = 0
        private var surfaceHeight = 0

        override fun onComputeColors(): WallpaperColors? = cachedWallpaperColors

        private val playerListener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                retriedAfterError = false
                Log.i(TAG, "First video frame rendered: $loadedFilePath (preview=$isPreview)")
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val effW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
                    glRenderer?.updateVideoSize(effW, videoSize.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "ExoPlayer error (${error.errorCodeName}) for $loadedFilePath", error)
                if (!retriedAfterError && surfaceReady && activeItem?.type == WallpaperType.VIDEO) {
                    retriedAfterError = true
                    val failedPath = activeItem?.filePath
                    releasePlayerAndGl()
                    engineScope.launch {
                        delay(250L)
                        if (surfaceReady && activeItem?.filePath == failedPath) {
                            bindCurrentMedia()
                        }
                    }
                }
            }
        }

        private fun shouldPlayVideo(visible: Boolean, config: WallpaperConfig): Boolean {
            if (!isPreview && config.manuallyPaused) return false
            return visible || !config.autoPause
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            if (!isPreview) {
                activeLiveEngineCount.incrementAndGet()
                WallpaperPauseTileService.requestSync(applicationContext)
            }
            engineScope.launch {
                combine(repository.items, repository.config) { items, config ->
                    val targetId = if (isPreview) {
                        config.pendingWallpaperId ?: config.activeWallpaperId
                    } else {
                        config.activeWallpaperId ?: config.pendingWallpaperId
                    }
                    val targetItem = items.firstOrNull { it.id == targetId }
                    targetItem to config
                }.collect { (item, config) ->
                    applyState(item, config)
                }
            }
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceReady = true
            surfaceUsedByCanvas = false
            surfaceUsedByGl = false
            formatFlipAttempted = false
            glInitFailedForSurface = false
            glOutputSurface = null
            directFallbackSurface = null
            val frame = holder.surfaceFrame
            surfaceWidth = frame.width()
            surfaceHeight = frame.height()
            bindCurrentMedia()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceWidth = width
            surfaceHeight = height
            val item = activeItem ?: return
            when (item.type) {
                WallpaperType.PHOTO -> drawStaticPhoto()
                WallpaperType.VIDEO -> {
                    val surface = holder.surface
                    if (surface != null && surface.isValid) {
                        val renderer = glRenderer
                        if (renderer != null && glOutputSurface === surface) {
                            renderer.updateViewport(width, height)
                        } else if (glInitFailedForSurface && exoPlayer != null) {
                            if (directFallbackSurface !== surface) {
                                exoPlayer?.setVideoSurface(surface)
                                directFallbackSurface = surface
                            }
                        } else {
                            bindCurrentMedia()
                        }
                    }
                }
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            if (!isPreview) {
                WallpaperVisibilityBridge.onVisibilityChanged?.invoke(visible)
            }
            val item = activeItem ?: return
            when (item.type) {
                WallpaperType.VIDEO -> {
                    if (!surfaceReady) return
                    val player = exoPlayer
                    if (player == null) {
                        if (visible) bindCurrentMedia()
                        return
                    }
                    if (visible) {
                        if (player.playbackState == Player.STATE_IDLE) {
                            player.prepare()
                        }
                        player.playWhenReady = shouldPlayVideo(visible = true, config = currentConfig)
                        glRenderer?.requestRender()
                    } else if (currentConfig.autoPause || (!isPreview && currentConfig.manuallyPaused)) {
                        player.playWhenReady = false
                    }
                }
                WallpaperType.PHOTO -> {
                    if (visible) drawStaticPhoto()
                }
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            formatFlipJob?.cancel()
            formatFlipJob = null
            surfaceReady = false
            surfaceUsedByCanvas = false
            surfaceUsedByGl = false
            glInitFailedForSurface = false
            releasePlayerAndGl()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            if (!isPreview) {
                val remaining = activeLiveEngineCount.updateAndGet { (it - 1).coerceAtLeast(0) }
                if (remaining == 0) {
                    WallpaperVisibilityBridge.onVisibilityChanged?.invoke(null)
                }
                val appCtx = applicationContext
                val repo = repository
                cleanupJob?.cancel()
                cleanupJob = cleanupScope.launch {
                    delay(350L)
                    repo.syncActiveStateWithSystem()
                    WallpaperPauseTileService.requestSync(appCtx)
                }
            }
            formatFlipJob?.cancel()
            formatFlipJob = null
            colorExtractJob?.cancel()
            colorExtractJob = null
            releasePlayerAndGl()
            releaseBitmap()
            engineScope.cancel()
            super.onDestroy()
        }

        private fun refreshWallpaperColors(item: WallpaperItem?, adjustments: WallpaperAdjustments) {
            if (item == null) {
                if (cachedColorsKey.isNotEmpty() || cachedWallpaperColors != null) {
                    cachedColorsKey = ""
                    cachedWallpaperColors = null
                    runCatching { notifyColorsChanged() }
                }
                return
            }
            val key = "${item.filePath}|${item.type}|${adjustments.hashCode()}"
            if (key == cachedColorsKey && cachedWallpaperColors != null) return
            cachedColorsKey = key
            colorExtractJob?.cancel()
            colorExtractJob = engineScope.launch {
                val computed = withContext(Dispatchers.IO) {
                    computeWallpaperColors(item, adjustments)
                }
                if (cachedColorsKey != key) return@launch
                if (computed != null) {
                    cachedWallpaperColors = computed
                    Log.d(
                        TAG,
                        "Computed WallpaperColors for ${item.fileName}: primary=#${Integer.toHexString(computed.primaryColor.toArgb())}"
                    )
                    runCatching { notifyColorsChanged() }
                }
            }
        }

        private fun computeWallpaperColors(item: WallpaperItem, adjustments: WallpaperAdjustments): WallpaperColors? {
            val file = File(item.filePath)
            if (!file.exists()) return null
            val raw = when (item.type) {
                WallpaperType.PHOTO -> decodeSampledBitmap(item.filePath, reqWidth = 128, reqHeight = 128)
                WallpaperType.VIDEO -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(item.filePath)
                        retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: retriever.getFrameAtTime(0L)
                    } catch (_: Throwable) {
                        null
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            } ?: return null

            var scaled: Bitmap? = null
            var filtered: Bitmap? = null
            return try {
                val maxSide = max(raw.width, raw.height).coerceAtLeast(1)
                val targetW = if (maxSide > 128) ((raw.width * 128f) / maxSide).toInt().coerceAtLeast(16) else raw.width
                val targetH = if (maxSide > 128) ((raw.height * 128f) / maxSide).toInt().coerceAtLeast(16) else raw.height
                scaled = if (targetW != raw.width || targetH != raw.height) {
                    Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                } else {
                    raw
                }
                val colorFilter = WallpaperColorMath.toAndroidColorFilter(adjustments)
                val sourceForColors = if (colorFilter != null) {
                    val out = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(out)
                    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { this.colorFilter = colorFilter }
                    canvas.drawBitmap(scaled, 0f, 0f, paint)
                    filtered = out
                    out
                } else {
                    scaled
                }
                WallpaperColors.fromBitmap(sourceForColors)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to compute WallpaperColors for ${item.fileName}: ${t.message}")
                null
            } finally {
                if (filtered != null && filtered !== scaled && filtered !== raw) filtered.recycle()
                if (scaled != null && scaled !== raw) scaled.recycle()
                raw.recycle()
            }
        }

        @OptIn(UnstableApi::class)
        private fun applyState(item: WallpaperItem?, config: WallpaperConfig) {
            val wasLoaded = hasLoadedState
            val itemChanged = !wasLoaded || item?.filePath != activeItem?.filePath || item?.type != activeItem?.type
            val scaleChanged = config.scaleMode != currentConfig.scaleMode
            val nextAdjustments = config.adjustmentsFor(item?.id)
            val adjustmentsChanged = nextAdjustments != currentAdjustments

            hasLoadedState = true
            activeItem = item
            currentConfig = config
            currentAdjustments = nextAdjustments

            if (itemChanged || adjustmentsChanged) {
                refreshWallpaperColors(item, nextAdjustments)
            }

            if (!surfaceReady) return

            if (item == null) {
                releasePlayerAndGl()
                releaseBitmap()
                if (surfaceUsedByCanvas && !surfaceUsedByGl) {
                    drawBlackCanvas()
                }
                return
            }

            if (itemChanged || (item.type == WallpaperType.VIDEO && exoPlayer == null && glRenderer == null)) {
                formatFlipAttempted = false
                bindCurrentMedia()
            } else {
                when (item.type) {
                    WallpaperType.VIDEO -> {
                        if (scaleChanged) {
                            glRenderer?.updateScaleMode(config.scaleMode)
                        }
                        if (adjustmentsChanged) {
                            glRenderer?.updateAdjustments(nextAdjustments)
                        }
                        exoPlayer?.apply {
                            val targetVolume = if (config.muted) 0f else 1f
                            if (volume != targetVolume) volume = targetVolume
                            if (scaleChanged) {
                                setVideoScalingMode(toExoScalingMode(config.scaleMode))
                            }
                            val shouldPlay = shouldPlayVideo(visible = isVisible, config = config)
                            if (shouldPlay && playbackState == Player.STATE_IDLE) {
                                prepare()
                            }
                            if (playWhenReady != shouldPlay) {
                                playWhenReady = shouldPlay
                            }
                        }
                    }
                    WallpaperType.PHOTO -> {
                        if (scaleChanged || adjustmentsChanged) {
                            drawStaticPhoto()
                        }
                    }
                }
            }
        }

        @OptIn(UnstableApi::class)
        private fun bindCurrentMedia() {
            if (!surfaceReady || !hasLoadedState) return

            val item = activeItem
            if (item == null || !File(item.filePath).exists()) {
                releasePlayerAndGl()
                releaseBitmap()
                if (surfaceUsedByCanvas && !surfaceUsedByGl) {
                    drawBlackCanvas()
                }
                return
            }

            when (item.type) {
                WallpaperType.VIDEO -> {
                    releaseBitmap()
                    val holder = surfaceHolder
                    val surface = holder.surface
                    if (surface == null || !surface.isValid) return

                    // After lockCanvas() runs for a Photo, Android locks that Surface to NATIVE_WINDOW_API_CPU,
                    // blocking EGL/MediaCodec. Flip pixel format once so WindowManager recreates a fresh Surface.
                    if (surfaceUsedByCanvas && !formatFlipAttempted) {
                        requestSurfaceFormatFlip(holder)
                        return
                    }

                    if (!glInitFailedForSurface) {
                        bindVideoWithGl(item, surface)
                    } else {
                        bindVideoDirectFallback(item, surface)
                    }
                }

                WallpaperType.PHOTO -> {
                    releasePlayerAndGl()
                    val holder = surfaceHolder
                    // Symmetrically flip pixel format if this Surface was previously bound to EGL/MediaCodec.
                    if (surfaceUsedByGl && !formatFlipAttempted) {
                        requestSurfaceFormatFlip(holder)
                        return
                    }
                    loadedFilePath = item.filePath
                    loadAndDrawPhoto(item.filePath)
                }
            }
        }

        private fun requestSurfaceFormatFlip(holder: SurfaceHolder) {
            formatFlipAttempted = true
            currentPixelFormat = if (currentPixelFormat == PixelFormat.OPAQUE) {
                PixelFormat.RGBX_8888
            } else {
                PixelFormat.OPAQUE
            }
            Log.i(TAG, "Flipping Surface pixel format to switch producer cleanly")
            runCatching { holder.setFormat(currentPixelFormat) }
            formatFlipJob?.cancel()
            formatFlipJob = engineScope.launch {
                delay(200L)
                if (surfaceReady) {
                    bindCurrentMedia()
                }
            }
        }

        @OptIn(UnstableApi::class)
        private fun bindVideoWithGl(item: WallpaperItem, outputSurface: Surface) {
            formatFlipJob?.cancel()
            formatFlipJob = null
            val existingRenderer = glRenderer
            if (existingRenderer != null && glOutputSurface === outputSurface) {
                existingRenderer.updateViewport(surfaceWidth, surfaceHeight)
                existingRenderer.updateScaleMode(currentConfig.scaleMode)
                existingRenderer.updateAdjustments(currentAdjustments)
                val readyInput = glInputSurface
                if (readyInput != null && readyInput.isValid) {
                    prepareAndPlayOnSurface(item, readyInput)
                }
                return
            }

            releasePlayerAndGl()
            surfaceUsedByGl = true
            glOutputSurface = outputSurface

            var rendererRef: VideoGlSurfaceRenderer? = null
            val renderer = VideoGlSurfaceRenderer(
                outputSurface = outputSurface,
                initialWidth = surfaceWidth.takeIf { it > 0 } ?: 1080,
                initialHeight = surfaceHeight.takeIf { it > 0 } ?: 2400,
                initialScaleMode = currentConfig.scaleMode,
                initialAdjustments = currentAdjustments,
                onInputSurfaceReady = { inputSurf ->
                    if (!surfaceReady || glOutputSurface !== outputSurface || glRenderer !== rendererRef) {
                        return@VideoGlSurfaceRenderer
                    }
                    glInputSurface = inputSurf
                    activeItem?.takeIf { it.type == WallpaperType.VIDEO }?.let { current ->
                        prepareAndPlayOnSurface(current, inputSurf)
                    }
                },
                onInitError = { err ->
                    Log.w(TAG, "GL renderer unavailable, falling back to direct video surface: ${err.message}")
                    if (surfaceReady && glOutputSurface === outputSurface && glRenderer === rendererRef) {
                        glInitFailedForSurface = true
                        releasePlayerAndGl()
                        activeItem?.takeIf { it.type == WallpaperType.VIDEO }?.let { current ->
                            bindVideoDirectFallback(current, outputSurface)
                        }
                    }
                }
            )
            rendererRef = renderer
            glRenderer = renderer
            renderer.start()
        }

        @OptIn(UnstableApi::class)
        private fun bindVideoDirectFallback(item: WallpaperItem, surface: Surface) {
            formatFlipJob?.cancel()
            formatFlipJob = null
            surfaceUsedByGl = true
            directFallbackSurface = surface
            prepareAndPlayOnSurface(item, surface)
        }

        @OptIn(UnstableApi::class)
        private fun prepareAndPlayOnSurface(item: WallpaperItem, targetSurface: Surface) {
            val player = exoPlayer ?: createPlayer().also { exoPlayer = it }
            player.repeatMode = Player.REPEAT_MODE_ONE
            player.volume = if (currentConfig.muted) 0f else 1f
            player.setVideoScalingMode(toExoScalingMode(currentConfig.scaleMode))
            player.setVideoSurface(targetSurface)

            val existingSize = player.videoSize
            if (existingSize.width > 0 && existingSize.height > 0) {
                val effW = (existingSize.width * existingSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
                glRenderer?.updateVideoSize(effW, existingSize.height)
            }

            if (loadedFilePath != item.filePath) {
                retriedAfterError = false
                loadedFilePath = item.filePath
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(item.filePath))))
                player.prepare()
            } else if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.playWhenReady = shouldPlayVideo(visible = isVisible, config = currentConfig)
        }

        @OptIn(UnstableApi::class)
        private fun createPlayer(): ExoPlayer {
            val renderersFactory = DefaultRenderersFactory(applicationContext)
                .setEnableDecoderFallback(true)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()

            return ExoPlayer.Builder(applicationContext, renderersFactory)
                .build()
                .apply {
                    setAudioAttributes(audioAttributes, false)
                    setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
                    addListener(playerListener)
                }
        }

        private fun loadAndDrawPhoto(path: String) {
            formatFlipJob?.cancel()
            formatFlipJob = null
            currentPhotoJob?.cancel()
            val reqW = surfaceWidth.takeIf { it > 0 } ?: 1080
            val reqH = surfaceHeight.takeIf { it > 0 } ?: 2400

            currentPhotoJob = engineScope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    decodeSampledBitmap(path, reqW, reqH)
                }
                if (activeItem?.filePath != path || !surfaceReady) {
                    decoded?.recycle()
                    return@launch
                }
                releaseBitmap()
                currentBlurredBitmap?.takeUnless { it.isRecycled }?.recycle()
                currentBlurredBitmap = null
                cachedBlurKey = ""
                currentBitmap = decoded
                drawStaticPhoto()
            }
        }

        private fun drawStaticPhoto() {
            if (!surfaceReady) return
            val rawBitmap = currentBitmap ?: return
            if (rawBitmap.isRecycled) return

            val bitmap = if (currentAdjustments.isBlurEnabled) {
                val bucket = (currentAdjustments.blur * 100f).toInt()
                val key = "${loadedFilePath.orEmpty()}|$bucket"
                if (cachedBlurKey != key || currentBlurredBitmap?.isRecycled != false) {
                    currentBlurredBitmap?.takeUnless { it.isRecycled }?.recycle()
                    currentBlurredBitmap = WallpaperBlurHelper.createBlurredBitmap(rawBitmap, currentAdjustments.blur)
                    cachedBlurKey = key
                }
                currentBlurredBitmap ?: rawBitmap
            } else {
                rawBitmap
            }

            val holder = surfaceHolder
            val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            surfaceUsedByCanvas = true
            formatFlipAttempted = false
            try {
                canvas.drawColor(Color.BLACK)
                val vw = canvas.width.toFloat()
                val vh = canvas.height.toFloat()
                val bw = bitmap.width.toFloat()
                val bh = bitmap.height.toFloat()
                if (vw <= 0f || vh <= 0f || bw <= 0f || bh <= 0f) return

                val scale = when (currentConfig.scaleMode) {
                    ScaleMode.CROP -> max(vw / bw, vh / bh)
                    ScaleMode.FIT -> min(vw / bw, vh / bh)
                }
                val dx = (vw - bw * scale) * 0.5f
                val dy = (vh - bh * scale) * 0.5f

                drawMatrix.reset()
                drawMatrix.postScale(scale, scale)
                drawMatrix.postTranslate(dx, dy)
                bitmapPaint.colorFilter = WallpaperColorMath.toAndroidColorFilter(currentAdjustments)
                canvas.drawBitmap(bitmap, drawMatrix, bitmapPaint)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun drawBlackCanvas() {
            if (!surfaceReady) return
            val holder = surfaceHolder
            val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            surfaceUsedByCanvas = true
            try {
                canvas.drawColor(Color.BLACK)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
            return runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

                var sampleSize = 1
                while (
                    (bounds.outWidth / (sampleSize * 2)) >= reqWidth &&
                    (bounds.outHeight / (sampleSize * 2)) >= reqHeight
                ) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFile(path, decodeOpts)
            }.getOrNull()
        }

        @OptIn(UnstableApi::class)
        private fun toExoScalingMode(mode: ScaleMode): Int = when (mode) {
            ScaleMode.CROP -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            ScaleMode.FIT -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }

        private fun releasePlayerAndGl() {
            // Release ExoPlayer first so MediaCodec stops producing frames before EGL teardown.
            exoPlayer?.let { player ->
                runCatching { player.removeListener(playerListener) }
                runCatching { player.clearVideoSurface() }
                runCatching { player.release() }
            }
            exoPlayer = null
            directFallbackSurface = null
            loadedFilePath = null

            glRenderer?.release()
            glRenderer = null
            glOutputSurface = null
            glInputSurface = null
        }

        private fun releaseBitmap() {
            currentPhotoJob?.cancel()
            currentPhotoJob = null
            currentBlurredBitmap?.takeUnless { it.isRecycled }?.recycle()
            currentBlurredBitmap = null
            cachedBlurKey = ""
            currentBitmap?.takeUnless { it.isRecycled }?.recycle()
            currentBitmap = null
        }
    }

    companion object {
        private const val TAG = "AetherWallpaper"
        private val activeLiveEngineCount = AtomicInteger(0)
        private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile private var cleanupJob: Job? = null

        fun isLiveEngineActive(): Boolean = activeLiveEngineCount.get() > 0
    }
}
