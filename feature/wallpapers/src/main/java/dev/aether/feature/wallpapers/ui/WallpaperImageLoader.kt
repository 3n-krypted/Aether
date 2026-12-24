package dev.aether.feature.wallpapers.ui

import android.content.Context
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder

internal object WallpaperImageLoader {

    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            val appCtx = context.applicationContext
            instance ?: ImageLoader.Builder(appCtx)
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizePercent(appCtx, 0.25)
                        .build()
                }
                .crossfade(180)
                .components {
                    add(VideoFrameDecoder.Factory())
                }
                .build()
                .also { instance = it }
        }
    }
}
