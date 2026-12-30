package dev.aether.feature.wallpapers.ui

import android.content.Context
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import dev.aether.feature.wallpapers.model.WallpaperType

internal object WallpaperImageLoader {

    const val THUMB_WIDTH_PX = 480
    const val THUMB_HEIGHT_PX = 820
    const val VIDEO_THUMB_FRAME_MS = 500L

    @Volatile
    private var instance: ImageLoader? = null

    fun thumbCacheKey(filePath: String, type: WallpaperType): String =
        "wp_thumb::${type.name}::$filePath"

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            val appCtx = context.applicationContext
            instance ?: ImageLoader.Builder(appCtx)
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizePercent(appCtx, 0.25)
                        .build()
                }
                .crossfade(120)
                .components {
                    add(VideoFrameDecoder.Factory())
                }
                .build()
                .also { instance = it }
        }
    }
}
