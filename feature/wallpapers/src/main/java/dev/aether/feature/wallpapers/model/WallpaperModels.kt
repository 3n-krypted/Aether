package dev.aether.feature.wallpapers.model

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class WallpaperType {
    VIDEO,
    PHOTO
}

@Serializable
enum class ScaleMode {
    CROP,
    FIT
}

@Serializable
data class WallpaperAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val hueShift: Float = 0f,
    val blur: Float = 0f
) {
    val isBlurEnabled: Boolean
        get() = blur >= 0.005f

    val isDefault: Boolean
        get() = abs(brightness) < 0.005f &&
            abs(contrast) < 0.005f &&
            abs(saturation) < 0.005f &&
            abs(hueShift) < 0.5f &&
            blur < 0.005f

    fun coerced(): WallpaperAdjustments = WallpaperAdjustments(
        brightness = brightness.finiteOrZero().coerceIn(-1f, 1f),
        contrast = contrast.finiteOrZero().coerceIn(-1f, 1f),
        saturation = saturation.finiteOrZero().coerceIn(-1f, 1f),
        hueShift = hueShift.finiteOrZero().coerceIn(-180f, 180f),
        blur = blur.finiteOrZero().coerceIn(0f, 1f)
    )

    companion object {
        const val DEFAULT_BLUR_AMOUNT = 0.30f
        const val MAX_BLUR_RADIUS_PX = 100f
    }
}

private fun Float.finiteOrZero(): Float = if (isFinite()) this else 0f

@Serializable
data class WallpaperItem(
    val id: String,
    val fileName: String,
    val filePath: String,
    val type: WallpaperType,
    val badge: String,
    val addedAtEpochMs: Long,
    val groupName: String? = null,
    val sourceThemeId: String? = null
)

@Serializable
data class WallpaperConfig(
    val activeWallpaperId: String? = null,
    val pendingWallpaperId: String? = null,
    val scaleMode: ScaleMode = ScaleMode.CROP,
    val muted: Boolean = true,
    val autoPause: Boolean = true,
    val manuallyPaused: Boolean = false,
    val adjustmentsByWallpaperId: Map<String, WallpaperAdjustments> = emptyMap(),
    val expandedGroups: Map<String, Boolean> = emptyMap()
) {
    fun adjustmentsFor(wallpaperId: String?): WallpaperAdjustments {
        if (wallpaperId.isNullOrBlank()) return WallpaperAdjustments()
        return adjustmentsByWallpaperId[wallpaperId] ?: WallpaperAdjustments()
    }
}
