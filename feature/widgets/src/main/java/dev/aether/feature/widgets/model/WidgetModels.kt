package dev.aether.feature.widgets.model

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class WidgetSlot(val label: String, val defaultWidthDp: Int, val defaultHeightDp: Int) {
    SLOT_2X1("2×1", 160, 84),
    SLOT_4X1("4×1", 340, 84),
    SLOT_2X2("2×2", 160, 160),
    SLOT_4X2("4×2", 340, 160),
    SLOT_4X4("4×4", 340, 340);

    companion object {
        fun recommendForCanvas(width: Float, height: Float): WidgetSlot {
            val w = width.coerceAtLeast(1f)
            val h = height.coerceAtLeast(1f)
            val ratio = w / h
            return when {
                ratio >= 2.8f -> SLOT_4X1
                ratio >= 1.55f && w <= 260f -> SLOT_2X1
                ratio >= 1.45f -> SLOT_4X2
                (w >= 280f && h >= 240f) || h >= 280f -> SLOT_4X4
                else -> SLOT_2X2
            }
        }
    }
}

@Serializable
enum class WidgetSurfacePreset(val label: String) {
    DEFAULT("Default"),
    AMOLED("AMOLED"),
    FROSTED("Frosted"),
    GLASS("Glass")
}

@Serializable
enum class WidgetFontPreset(val label: String) {
    DEFAULT("Default"),
    SANS("Sans"),
    LIGHT("Light"),
    MONO("Mono"),
    CUSTOM("Custom")
}

@Serializable
enum class WidgetTextShadowPreset(val label: String) {
    DEFAULT("Preset"),
    OFF("Off"),
    SOFT("Soft"),
    CRISP("Crisp")
}

@Serializable
enum class WidgetTextCasePreset(val label: String) {
    DEFAULT("Preset"),
    UPPER("UPPER"),
    NORMAL("Normal")
}

@Serializable
enum class WidgetAnchor(val shortLabel: String, val xFactor: Float, val yFactor: Float) {
    TOP_LEFT("↖", 0f, 0f),
    TOP_CENTER("↑", 0.5f, 0f),
    TOP_RIGHT("↗", 1f, 0f),
    CENTER_LEFT("←", 0f, 0.5f),
    CENTER("•", 0.5f, 0.5f),
    CENTER_RIGHT("→", 1f, 0.5f),
    BOTTOM_LEFT("↙", 0f, 1f),
    BOTTOM_CENTER("↓", 0.5f, 1f),
    BOTTOM_RIGHT("↘", 1f, 1f)
}

@Serializable
enum class WidgetTapOverride(val label: String) {
    PRESET("Preset"),
    CLOCK("Clock"),
    CALENDAR("Calendar"),
    MUSIC("Music"),
    REFRESH("Refresh"),
    OPEN_AETHER("Aether"),
    CUSTOM_APP("Choose App…"),
    CUSTOM_URI("Deep Link")
}

@Serializable
data class WidgetStyleOverride(
    val surfacePreset: WidgetSurfacePreset = WidgetSurfacePreset.DEFAULT,
    val surfaceTintHex: String? = null,
    val backgroundOpacity: Float = 1f,
    val accentHex: String? = null,
    val cornerRadius: Float? = null,
    val borderWidthDp: Float? = null,
    val borderColorHex: String? = null,
    val borderOpacity: Float = 1f,
    val fontPreset: WidgetFontPreset = WidgetFontPreset.DEFAULT,
    val customFontPath: String? = null,
    val customFontName: String? = null,
    val textColorHex: String? = null,
    val textOpacity: Float = 1f,
    val secondaryTextDim: Float = 1f,
    val textShadowPreset: WidgetTextShadowPreset = WidgetTextShadowPreset.DEFAULT,
    /** Deprecated / unused in Quick Style UI; kept only for legacy JSON compatibility. */
    val textContrast: Float = 1f,
    val letterSpacingDelta: Float = 0f,
    val textCasePreset: WidgetTextCasePreset = WidgetTextCasePreset.DEFAULT,
    val use12HourClock: Boolean? = null,
    val contentScale: Float = 1f,
    val anchor: WidgetAnchor = WidgetAnchor.CENTER,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val tapOverride: WidgetTapOverride = WidgetTapOverride.PRESET,
    val customTapPackage: String? = null,
    val customTapLabel: String? = null
) {
    fun hasCustomPosition(): Boolean =
        anchor != WidgetAnchor.CENTER || abs(offsetX) > 0.002f || abs(offsetY) > 0.002f

    fun hasCustomBorder(): Boolean =
        borderWidthDp != null || !borderColorHex.isNullOrBlank() || borderOpacity < 0.995f

    /** True when at least one visual override can be flattened directly into preset.json layers/canvas. */
    fun hasBakeableVisualOverride(): Boolean =
        surfacePreset != WidgetSurfacePreset.DEFAULT ||
            !surfaceTintHex.isNullOrBlank() ||
            backgroundOpacity < 0.995f ||
            !accentHex.isNullOrBlank() ||
            cornerRadius != null ||
            hasCustomBorder() ||
            (fontPreset != WidgetFontPreset.DEFAULT &&
                (fontPreset != WidgetFontPreset.CUSTOM || !customFontPath.isNullOrBlank())) ||
            !textColorHex.isNullOrBlank() ||
            textOpacity < 0.995f ||
            textShadowPreset != WidgetTextShadowPreset.DEFAULT ||
            abs(letterSpacingDelta) >= 0.002f ||
            textCasePreset != WidgetTextCasePreset.DEFAULT

    /** True when any visual style override differs from preset defaults (bakeable or Quick-Style-only). */
    fun hasAnyVisualOverride(): Boolean =
        hasBakeableVisualOverride() ||
            secondaryTextDim < 0.995f ||
            use12HourClock != null

    /** Clears visual fields that QuickStyleBaker writes into preset.json, preserving layout/tap/procedural effects. */
    fun clearBakedVisuals(): WidgetStyleOverride = copy(
        surfacePreset = WidgetSurfacePreset.DEFAULT,
        surfaceTintHex = null,
        backgroundOpacity = 1f,
        accentHex = null,
        cornerRadius = null,
        borderWidthDp = null,
        borderColorHex = null,
        borderOpacity = 1f,
        fontPreset = if (fontPreset != WidgetFontPreset.CUSTOM || !customFontPath.isNullOrBlank()) {
            WidgetFontPreset.DEFAULT
        } else {
            fontPreset
        },
        customFontPath = if (fontPreset == WidgetFontPreset.CUSTOM && !customFontPath.isNullOrBlank()) null else customFontPath,
        customFontName = if (fontPreset == WidgetFontPreset.CUSTOM && !customFontPath.isNullOrBlank()) null else customFontName,
        textColorHex = null,
        textOpacity = 1f,
        textShadowPreset = WidgetTextShadowPreset.DEFAULT,
        letterSpacingDelta = 0f,
        textCasePreset = WidgetTextCasePreset.DEFAULT
    )

    /**
     * Copies visual styling (surface, border, colors, typography, clock format) while preserving
     * this widget's own layout placement, scale, and tap actions.
     */
    fun applyVisualStyleFrom(source: WidgetStyleOverride): WidgetStyleOverride = copy(
        surfacePreset = source.surfacePreset,
        surfaceTintHex = source.surfaceTintHex,
        backgroundOpacity = source.backgroundOpacity,
        accentHex = source.accentHex,
        cornerRadius = source.cornerRadius,
        borderWidthDp = source.borderWidthDp,
        borderColorHex = source.borderColorHex,
        borderOpacity = source.borderOpacity,
        fontPreset = source.fontPreset,
        customFontPath = source.customFontPath,
        customFontName = source.customFontName,
        textColorHex = source.textColorHex,
        textOpacity = source.textOpacity,
        secondaryTextDim = source.secondaryTextDim,
        textShadowPreset = source.textShadowPreset,
        textContrast = source.textContrast,
        letterSpacingDelta = source.letterSpacingDelta,
        textCasePreset = source.textCasePreset,
        use12HourClock = source.use12HourClock
    )

    fun isDefault(): Boolean =
        surfacePreset == WidgetSurfacePreset.DEFAULT &&
            surfaceTintHex.isNullOrBlank() &&
            backgroundOpacity >= 0.995f &&
            accentHex.isNullOrBlank() &&
            cornerRadius == null &&
            !hasCustomBorder() &&
            fontPreset == WidgetFontPreset.DEFAULT &&
            customFontPath.isNullOrBlank() &&
            textColorHex.isNullOrBlank() &&
            textOpacity >= 0.995f &&
            secondaryTextDim >= 0.995f &&
            textShadowPreset == WidgetTextShadowPreset.DEFAULT &&
            abs(letterSpacingDelta) < 0.002f &&
            textCasePreset == WidgetTextCasePreset.DEFAULT &&
            use12HourClock == null &&
            contentScale in 0.995f..1.005f &&
            !hasCustomPosition() &&
            tapOverride == WidgetTapOverride.PRESET &&
            customTapPackage.isNullOrBlank()
}

object WidgetStyleClipboard {
    @Volatile
    var copiedStyle: WidgetStyleOverride? = null

    @Volatile
    var sourceName: String? = null

    fun copyFrom(style: WidgetStyleOverride, name: String) {
        copiedStyle = style
        sourceName = name
    }
}

@Serializable
data class WidgetBundleRecord(
    val id: String,
    val name: String,
    val author: String,
    val bundleDirPath: String,
    val canvasWidth: Float,
    val canvasHeight: Float,
    val addedAtEpochMs: Long,
    val groupName: String? = null,
    val sourceThemeId: String? = null
)

const val REMOVED_BUNDLE_ID = "__aether_removed__"

@Serializable
enum class WidgetUpdateMode(val label: String) {
    OFF("Off"),
    STANDARD("Standard"),
    REAL_TIME("Real-time")
}

@Serializable
data class WidgetEngineConfig(
    val slotBindings: Map<WidgetSlot, String> = emptyMap(),
    val instanceBindings: Map<Int, String> = emptyMap(),
    val styleOverrides: Map<String, WidgetStyleOverride> = emptyMap(),
    val pendingPinBundleId: String? = null,
    val pendingPinSlot: WidgetSlot? = null,
    val pendingPinEpochMs: Long = 0L,
    val toggleStates: Map<String, Boolean> = emptyMap(),
    val cycleStates: Map<String, Int> = emptyMap(),
    val liveTickEnabled: Boolean = true,
    val updateMode: WidgetUpdateMode? = null,
    val pauseLiveOnBatterySaver: Boolean = true,
    val pauseInApps: Boolean = true,
    val tapAnimationsEnabled: Boolean = true,
    val expandedGroups: Map<String, Boolean> = emptyMap()
) {
    val effectiveUpdateMode: WidgetUpdateMode
        get() = updateMode ?: if (liveTickEnabled) WidgetUpdateMode.STANDARD else WidgetUpdateMode.OFF
}
