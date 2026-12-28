package dev.aether.feature.wallpapers.service

object WallpaperVisibilityBridge {
    @Volatile
    var onVisibilityChanged: ((visible: Boolean?) -> Unit)? = null
}
