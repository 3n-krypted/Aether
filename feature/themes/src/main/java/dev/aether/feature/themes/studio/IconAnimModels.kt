package dev.aether.feature.themes.studio

import kotlinx.serialization.Serializable
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Motion archetypes synced 1:1 with Aether-Engine `scripts/generate_icon_animations.py`.
 */
@Serializable
enum class IconAnimMotion(val wireKey: String, val label: String) {
    POP_BOUNCE("pop_bounce", "Pop Bounce"),
    ZOOM_SETTLE("zoom_settle", "Zoom Settle"),
    SPIN_SETTLE("spin_settle", "Spin Settle"),
    SLIDE_IN("slide_in", "Slide In"),
    TILT_DROP("tilt_drop", "Tilt Drop"),
    FLIP_3D("flip_3d", "Flip 3D"),
    GENTLE_PULSE("gentle_pulse", "Gentle Pulse"),
    FADE_RISE("fade_rise", "Fade Rise");

    companion object {
        fun fromWireKey(raw: String): IconAnimMotion =
            entries.firstOrNull { it.wireKey.equals(raw.trim(), ignoreCase = true) } ?: FADE_RISE
    }
}

@Serializable
enum class IconAnimEasing(val xmlValue: String, val label: String) {
    BACK_EASE_OUT("BackEaseOut", "Back"),
    QUART_EASE_OUT("QuartEaseOut", "Quart"),
    QUINT_EASE_OUT("QuintEaseOut", "Quint"),
    CUBIC_EASE_OUT("CubicEaseOut", "Cubic"),
    CUBIC_EASE_IN_OUT("CubicEaseInOut", "InOut"),
    LINEAR("Linear", "Linear");

    companion object {
        private val BACK_PARAM_RE = Regex("^BackEaseOut\\((\\d+(?:\\.\\d+)?)\\)$")

        fun fromXmlValue(raw: String): IconAnimEasing {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) return LINEAR
            if (BACK_PARAM_RE.matches(cleaned)) return BACK_EASE_OUT
            return entries.firstOrNull { it.xmlValue.equals(cleaned, ignoreCase = true) } ?: BACK_EASE_OUT
        }

        fun normalizeXmlValue(raw: String): String {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) return ""
            // Normalize legacy parameterized BackEaseOut(p) to official Xiaomi MAML BackEaseOut.
            if (BACK_PARAM_RE.matches(cleaned)) return BACK_EASE_OUT.xmlValue
            return fromXmlValue(cleaned).xmlValue
        }

        fun extractBackOvershoot(raw: String): Float = 1.70158f
    }
}

@Serializable
enum class IconAnimDirection(val wireKey: String, val label: String) {
    UP("up", "Up"),
    DOWN("down", "Down"),
    LEFT("left", "Left"),
    RIGHT("right", "Right"),
    BOTTOM_RIGHT("bottom-right", "B-Right"),
    BOTTOM_LEFT("bottom-left", "B-Left");

    companion object {
        fun fromWireKey(raw: String): IconAnimDirection =
            entries.firstOrNull { it.wireKey.equals(raw.trim(), ignoreCase = true) } ?: UP
    }
}

@Serializable
data class IconAnimKeyframe(
    val timeMs: Int,
    val value: Float,
    val easing: String = IconAnimEasing.LINEAR.xmlValue
) {
    fun sanitized(): IconAnimKeyframe = copy(
        timeMs = timeMs.coerceIn(0, 3000),
        easing = if (easing.isBlank()) "" else IconAnimEasing.normalizeXmlValue(easing)
    )
}

@Serializable
data class IconAnimTrack(
    val prop: String,
    val from: Float = 0f,
    val to: Float = 0f,
    val delayMs: Int = 0,
    val durationMs: Int = 700,
    val easing: String = IconAnimEasing.QUINT_EASE_OUT.xmlValue,
    val frames: List<IconAnimKeyframe> = emptyList()
) {
    fun effectiveFrames(): List<IconAnimKeyframe> {
        if (frames.isNotEmpty()) return frames
        return if (delayMs > 0) {
            listOf(
                IconAnimKeyframe(0, from, easing),
                IconAnimKeyframe(delayMs, from, easing),
                IconAnimKeyframe(delayMs + durationMs, to, "")
            )
        } else {
            listOf(
                IconAnimKeyframe(0, from, easing),
                IconAnimKeyframe(durationMs, to, "")
            )
        }
    }

    fun endMs(): Int =
        if (frames.isNotEmpty()) frames.maxOf { it.timeMs } else delayMs + durationMs

    fun sanitized(): IconAnimTrack = copy(
        prop = prop.trim(),
        delayMs = delayMs.coerceIn(0, 1500),
        durationMs = durationMs.coerceIn(50, 2500),
        easing = IconAnimEasing.normalizeXmlValue(easing),
        frames = frames.map { it.sanitized() }
    )
}

@Serializable
data class IconAnimPreset(
    val id: String,
    val name: String,
    val motion: String = IconAnimMotion.FADE_RISE.wireKey,
    val durationMs: Int = 700,
    val delayMs: Int = 20,
    val easing: String = IconAnimEasing.QUART_EASE_OUT.xmlValue,
    val intensity: Float = 1.0f,
    val direction: String = IconAnimDirection.UP.wireKey,
    val baseRecoil: Boolean = false,
    val scaleFactor: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val offsetPx: Float = 380f,
    val tracks: List<IconAnimTrack> = emptyList(),
    val isBuiltIn: Boolean = false
) {
    val motionEnum: IconAnimMotion
        get() = IconAnimMotion.fromWireKey(motion)

    val easingEnum: IconAnimEasing
        get() = IconAnimEasing.fromXmlValue(easing)

    val directionEnum: IconAnimDirection
        get() = IconAnimDirection.fromWireKey(direction)

    val hasTranslation: Boolean
        get() = tracks.any { it.prop == "x" || it.prop == "y" } || motionEnum in setOf(
            IconAnimMotion.POP_BOUNCE,
            IconAnimMotion.SLIDE_IN,
            IconAnimMotion.TILT_DROP,
            IconAnimMotion.FADE_RISE
        )

    fun withPrimaryEasing(newEasingXml: String): IconAnimPreset {
        val clean = IconAnimEasing.normalizeXmlValue(newEasingXml)
            .ifBlank { IconAnimEasing.QUART_EASE_OUT.xmlValue }
        if (tracks.isEmpty()) return copy(easing = clean)
        val updatedTracks = tracks.map { t ->
            if (t.prop == "alpha" || t.prop.startsWith("base")) {
                t
            } else if (t.frames.isNotEmpty()) {
                val lastIdx = t.frames.lastIndex
                val newFrames = t.frames.mapIndexed { idx, kf ->
                    val isFlatHold = idx < lastIdx && abs(kf.value - t.frames[idx + 1].value) <= 1e-4f
                    if (idx == lastIdx || isFlatHold) kf else kf.copy(easing = clean)
                }
                t.copy(easing = clean, frames = newFrames)
            } else {
                t.copy(easing = clean)
            }
        }
        return copy(easing = clean, tracks = updatedTracks)
    }

    fun withDirection(newDirection: IconAnimDirection): IconAnimPreset {
        if (tracks.isEmpty()) return copy(direction = newDirection.wireKey)
        val (rawSx, rawSy) = MamlIconGenerator.directionVector(newDirection)
        val len = hypot(rawSx, rawSy).coerceAtLeast(1e-4f)
        val ux = rawSx / len
        val uy = rawSy / len

        val xTrack = tracks.firstOrNull { it.prop == "x" }
        val yTrack = tracks.firstOrNull { it.prop == "y" }
        val template = yTrack ?: xTrack
        val mag = when {
            xTrack != null && yTrack != null -> hypot(xTrack.from, yTrack.from)
            yTrack != null -> abs(yTrack.from)
            xTrack != null -> abs(xTrack.from)
            else -> offsetPx
        }.takeIf { it > 1e-4f } ?: 340f

        val kept = tracks.filterNot { it.prop == "x" || it.prop == "y" }
        val newTrans = mutableListOf<IconAnimTrack>()

        fun buildAxisTrack(prop: String, axisUnit: Float): IconAnimTrack {
            val axisAmp = mag * axisUnit
            if (template == null) {
                return IconAnimTrack(
                    prop = prop,
                    from = axisAmp,
                    to = 0f,
                    delayMs = delayMs,
                    durationMs = durationMs,
                    easing = easing
                )
            }
            if (template.frames.isNotEmpty()) {
                val baseRef = template.frames.firstOrNull { abs(it.value) > 1e-4f }?.value ?: 1f
                val newFrames = template.frames.map { kf ->
                    kf.copy(value = axisAmp * (kf.value / baseRef))
                }
                return template.copy(
                    prop = prop,
                    from = newFrames.first().value,
                    to = newFrames.last().value,
                    frames = newFrames
                )
            }
            return template.copy(prop = prop, from = axisAmp, to = 0f)
        }

        if (abs(ux) > 1e-4f) newTrans.add(buildAxisTrack("x", ux))
        if (abs(uy) > 1e-4f) newTrans.add(buildAxisTrack("y", uy))
        return copy(direction = newDirection.wireKey, offsetPx = mag, tracks = newTrans + kept)
    }

    fun sanitized(): IconAnimPreset = copy(
        id = id.trim().ifBlank { "custom" },
        name = name.trim().ifBlank { id.replace('-', ' ') },
        motion = motionEnum.wireKey,
        durationMs = durationMs.coerceIn(150, 2500),
        delayMs = delayMs.coerceIn(0, 500),
        easing = IconAnimEasing.normalizeXmlValue(easing).ifBlank { IconAnimEasing.QUART_EASE_OUT.xmlValue },
        intensity = intensity.coerceIn(0.1f, 2.5f),
        direction = directionEnum.wireKey,
        scaleFactor = scaleFactor.coerceIn(0.2f, 4.0f),
        rotationDeg = rotationDeg.coerceIn(-720f, 720f),
        offsetPx = offsetPx.coerceIn(0f, 512f),
        tracks = tracks.map { it.sanitized() }
    )
}

/**
 * 12 presets (all 650ms default to fit HyperOS 4.0's ~722–750ms hero_flight close window),
 * synced 1:1 with Aether-Engine `generate_icon_animations.py`.
 */
object BuiltInIconAnimPresets {
    const val DEFAULT_PRESET_ID = "horizon-rise"
    const val DEFAULT_CANVAS_SIZE = 512
    const val HYPEROS_CLOSE_WINDOW_MS = 720
    const val SETTLE_BUFFER_MS = 40
    const val FC_TAIL_MS = 80
    const val SAFE_FIT_END_MS = HYPEROS_CLOSE_WINDOW_MS - SETTLE_BUFFER_MS

    val ALL: List<IconAnimPreset> = listOf(
        // --- 3 Upward Variations ---
        IconAnimPreset(
            id = "horizon-rise",
            name = "Horizon Rise",
            motion = IconAnimMotion.FADE_RISE.wireKey,
            durationMs = 650,
            delayMs = 15,
            easing = "QuartEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.UP.wireKey,
            baseRecoil = false,
            scaleFactor = 1.0f,
            rotationDeg = 0f,
            offsetPx = 380f,
            tracks = listOf(
                IconAnimTrack("y", 380f, 0f, 15, 685, "QuartEaseOut"),
                IconAnimTrack("alpha", 60f, 255f, 15, 233, "CubicEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "buoyant-float",
            name = "Buoyant Float",
            motion = IconAnimMotion.FADE_RISE.wireKey,
            durationMs = 650,
            delayMs = 0,
            easing = "QuartEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.UP.wireKey,
            baseRecoil = false,
            scaleFactor = 0.82f,
            rotationDeg = 0f,
            offsetPx = 320f,
            tracks = listOf(
                IconAnimTrack(
                    prop = "y",
                    from = 320f,
                    to = 0f,
                    delayMs = 0,
                    durationMs = 700,
                    easing = "QuartEaseOut",
                    frames = listOf(
                        IconAnimKeyframe(0, 320f, "QuartEaseOut"),
                        IconAnimKeyframe(370, -36f, "CubicEaseInOut"),
                        IconAnimKeyframe(700, 0f, "")
                    )
                ),
                IconAnimTrack(
                    prop = "scale",
                    from = 0.82f,
                    to = 1.0f,
                    delayMs = 0,
                    durationMs = 700,
                    easing = "QuartEaseOut",
                    frames = listOf(
                        IconAnimKeyframe(0, 0.82f, "QuartEaseOut"),
                        IconAnimKeyframe(370, 1.07f, "CubicEaseInOut"),
                        IconAnimKeyframe(700, 1.0f, "")
                    )
                ),
                IconAnimTrack("alpha", 40f, 255f, 0, 238, "CubicEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "flip-up",
            name = "Flip Up",
            motion = IconAnimMotion.FLIP_3D.wireKey,
            durationMs = 650,
            delayMs = 14,
            easing = "QuintEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.UP.wireKey,
            baseRecoil = false,
            scaleFactor = 1.28f,
            rotationDeg = 85f,
            offsetPx = 340f,
            tracks = listOf(
                IconAnimTrack("y", 340f, 0f, 14, 629, "QuartEaseOut"),
                IconAnimTrack("rotationX", 85f, 0f, 14, 686, "QuintEaseOut"),
                IconAnimTrack("scale", 1.28f, 1.0f, 14, 657, "BackEaseOut"),
                IconAnimTrack("alpha", 50f, 255f, 14, 200, "CubicEaseOut")
            ),
            isBuiltIn = true
        ),
        // --- 3 New Distinct Motions ---
        IconAnimPreset(
            id = "deep-bloom",
            name = "Deep Bloom",
            motion = IconAnimMotion.GENTLE_PULSE.wireKey,
            durationMs = 650,
            delayMs = 15,
            easing = "BackEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.UP.wireKey,
            baseRecoil = false,
            scaleFactor = 0.35f,
            rotationDeg = 0f,
            offsetPx = 0f,
            tracks = listOf(
                IconAnimTrack("scale", 0.35f, 1.0f, 15, 685, "BackEaseOut"),
                IconAnimTrack("alpha", 40f, 255f, 15, 219, "CubicEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "slide-swipe",
            name = "Slide Swipe",
            motion = IconAnimMotion.SLIDE_IN.wireKey,
            durationMs = 650,
            delayMs = 15,
            easing = "QuintEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.LEFT.wireKey,
            baseRecoil = false,
            scaleFactor = 1.0f,
            rotationDeg = 0f,
            offsetPx = 380f,
            tracks = listOf(
                IconAnimTrack("x", 380f, 0f, 15, 685, "QuintEaseOut"),
                IconAnimTrack("alpha", 90f, 255f, 15, 209, "CubicEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "clockwork-step",
            name = "Clockwork Step",
            motion = IconAnimMotion.SPIN_SETTLE.wireKey,
            durationMs = 650,
            delayMs = 13,
            easing = "QuartEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.UP.wireKey,
            baseRecoil = false,
            scaleFactor = 1.32f,
            rotationDeg = -180f,
            offsetPx = 0f,
            tracks = listOf(
                IconAnimTrack(
                    prop = "rotationZ",
                    from = -180f,
                    to = 0f,
                    delayMs = 13,
                    durationMs = 700,
                    easing = "QuartEaseOut",
                    frames = listOf(
                        IconAnimKeyframe(0, -180f, "Linear"),
                        IconAnimKeyframe(13, -180f, "QuartEaseOut"),
                        IconAnimKeyframe(296, -45f, "Linear"),
                        IconAnimKeyframe(363, -45f, "BackEaseOut"),
                        IconAnimKeyframe(700, 0f, "")
                    )
                ),
                IconAnimTrack("scale", 1.32f, 1.0f, 13, 579, "QuintEaseOut")
            ),
            isBuiltIn = true
        ),
        // --- 6 Classics (renamed cleanly, all 650ms default pacing) ---
        IconAnimPreset(
            id = "camera-zoom",
            name = "Camera Zoom",
            motion = IconAnimMotion.ZOOM_SETTLE.wireKey,
            durationMs = 650,
            delayMs = 51,
            easing = "QuintEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.UP.wireKey,
            baseRecoil = false,
            scaleFactor = 3.0f,
            rotationDeg = 0f,
            offsetPx = 0f,
            tracks = listOf(
                IconAnimTrack("scale", 3.0f, 1.0f, 51, 649, "QuintEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "spin-360",
            name = "Spin 360",
            motion = IconAnimMotion.SPIN_SETTLE.wireKey,
            durationMs = 650,
            delayMs = 19,
            easing = "QuintEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.UP.wireKey,
            baseRecoil = false,
            scaleFactor = 1.4f,
            rotationDeg = 360f,
            offsetPx = 110f,
            tracks = listOf(
                IconAnimTrack("rotationZ", 360f, 0f, 19, 681, "QuintEaseOut"),
                IconAnimTrack("scale", 1.4f, 1.0f, 19, 542, "BackEaseOut"),
                IconAnimTrack("y", -110f, 0f, 19, 492, "BackEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "swing-drop",
            name = "Swing Drop",
            motion = IconAnimMotion.TILT_DROP.wireKey,
            durationMs = 650,
            delayMs = 15,
            easing = "BackEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.DOWN.wireKey,
            baseRecoil = false,
            scaleFactor = 1.0f,
            rotationDeg = 90f,
            offsetPx = 380f,
            tracks = listOf(
                IconAnimTrack("y", -380f, 0f, 15, 656, "BackEaseOut"),
                IconAnimTrack("rotationZ", 90f, 0f, 15, 685, "BackEaseOut"),
                IconAnimTrack("alpha", 0f, 255f, 15, 306, "QuartEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "corner-sweep",
            name = "Corner Sweep",
            motion = IconAnimMotion.SLIDE_IN.wireKey,
            durationMs = 650,
            delayMs = 14,
            easing = "QuartEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.BOTTOM_RIGHT.wireKey,
            baseRecoil = false,
            scaleFactor = 1.0f,
            rotationDeg = 0f,
            offsetPx = 256f,
            tracks = listOf(
                IconAnimTrack("x", -256f, 0f, 14, 686, "QuartEaseOut"),
                IconAnimTrack("y", 256f, 0f, 14, 686, "QuartEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "toss-spin",
            name = "Toss Spin",
            motion = IconAnimMotion.TILT_DROP.wireKey,
            durationMs = 650,
            delayMs = 19,
            easing = "QuintEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.DOWN.wireKey,
            baseRecoil = false,
            scaleFactor = 1.95f,
            rotationDeg = 45f,
            offsetPx = 420f,
            tracks = listOf(
                IconAnimTrack("y", -420f, 0f, 19, 458, "QuintEaseOut"),
                IconAnimTrack("scale", 1.95f, 1.0f, 19, 458, "QuintEaseOut"),
                IconAnimTrack("x", 210f, 0f, 229, 433, "BackEaseOut"),
                IconAnimTrack("rotationZ", 45f, 0f, 280, 420, "QuintEaseOut")
            ),
            isBuiltIn = true
        ),
        IconAnimPreset(
            id = "unfold-3d",
            name = "3D Unfold",
            motion = IconAnimMotion.FLIP_3D.wireKey,
            durationMs = 650,
            delayMs = 22,
            easing = "QuintEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.DOWN.wireKey,
            baseRecoil = false,
            scaleFactor = 1.6f,
            rotationDeg = -90f,
            offsetPx = 256f,
            tracks = listOf(
                IconAnimTrack("scale", 1.6f, 1.0f, 22, 664, "BackEaseOut"),
                IconAnimTrack("rotationX", -90f, 0f, 22, 678, "QuintEaseOut"),
                IconAnimTrack("y", -256f, 0f, 22, 635, "QuintEaseOut")
            ),
            isBuiltIn = true
        )
    )

    val DEFAULT: IconAnimPreset = ALL.first()

    fun byId(id: String?): IconAnimPreset? =
        if (id.isNullOrBlank()) null else ALL.firstOrNull { it.id == id }
}

enum class IconAnimState {
    NONE,
    EXISTING,
    GENERATED,
    RAW_XML,
    REMOVED
}

data class IconAnimEdit(
    val state: IconAnimState = IconAnimState.NONE,
    val preset: IconAnimPreset = BuiltInIconAnimPresets.DEFAULT,
    val layered: Boolean = false,
    val baseFilePath: String? = null,
    val glyphFilePath: String? = null,
    val customManifestXml: String? = null,
    val sourcePackageDir: String? = null,
    val canvasSize: Int = BuiltInIconAnimPresets.DEFAULT_CANVAS_SIZE
) {
    val isActive: Boolean
        get() = state == IconAnimState.EXISTING ||
            state == IconAnimState.GENERATED ||
            state == IconAnimState.RAW_XML

    val isModified: Boolean
        get() = state == IconAnimState.GENERATED ||
            state == IconAnimState.RAW_XML ||
            state == IconAnimState.REMOVED

    fun statusLabel(): String = when (state) {
        IconAnimState.NONE, IconAnimState.REMOVED -> "Off"
        IconAnimState.EXISTING -> "Existing MAML"
        IconAnimState.GENERATED -> preset.name
        IconAnimState.RAW_XML -> "Custom XML"
    }
}

/**
 * Deterministic Kotlin port of Aether-Engine `render_maml_manifest()`.
 * Supports multi-channel decoupled tracks, multi-keyframe stops, and BackEaseOut(p).
 */
object MamlIconGenerator {

    private val VAR_NAME_BY_PROP = mapOf(
        "x" to "amX",
        "y" to "amY",
        "scale" to "amScale",
        "rotationZ" to "amRotZ",
        "rotationX" to "amRotX",
        "alpha" to "amAlpha",
        "baseX" to "amBaseX",
        "baseY" to "amBaseY",
        "baseScale" to "amBaseScale"
    )

    fun propIdentity(prop: String): Float = when (prop) {
        "scale", "baseScale" -> 1f
        "alpha" -> 255f
        else -> 0f
    }

    private fun scaleKeyframeVal(prop: String, valRaw: Float, inten: Float, coordScale: Float): Float {
        val ident = propIdentity(prop)
        var out = if (prop == "alpha") valRaw else ident + (valRaw - ident) * inten
        if (prop == "x" || prop == "y" || prop == "baseX" || prop == "baseY") {
            out = ident + (out - ident) * coordScale
        }
        return out
    }

    private fun appendOptionalBaseRecoil(
        tracks: List<IconAnimTrack>,
        preset: IconAnimPreset,
        coordScale: Float
    ): List<IconAnimTrack> {
        if (!preset.baseRecoil || tracks.any { it.prop.startsWith("base") }) return tracks
        val inten = preset.intensity
        val delay = tracks.filterNot { it.prop.startsWith("alpha") }.minOfOrNull { it.delayMs } ?: preset.delayMs
        val maxEnd = tracks.maxOfOrNull { it.endMs() } ?: preset.durationMs
        val dur = max(200, maxEnd - delay)

        val yTrack = tracks.firstOrNull { it.prop == "y" }
        val xTrack = tracks.firstOrNull { it.prop == "x" }
        val scaleTrack = tracks.firstOrNull { it.prop == "scale" }

        val out = tracks.toMutableList()
        when {
            yTrack != null -> {
                val mag = min(18f * coordScale, max(6f * coordScale, abs(yTrack.from) * 0.05f))
                val sign = if (yTrack.from >= 0f) -1f else 1f
                out.add(IconAnimTrack("baseY", sign * mag, 0f, delay, dur, IconAnimEasing.BACK_EASE_OUT.xmlValue))
            }
            xTrack != null -> {
                val mag = min(18f * coordScale, max(6f * coordScale, abs(xTrack.from) * 0.05f))
                val sign = if (xTrack.from < 0f) -1f else 1f
                out.add(IconAnimTrack("baseX", sign * mag, 0f, delay, dur, IconAnimEasing.BACK_EASE_OUT.xmlValue))
            }
            scaleTrack != null -> {
                val baseScale = max(0.85f, 1f - 0.05f * inten)
                out.add(IconAnimTrack("baseScale", baseScale, 1f, delay, dur, IconAnimEasing.BACK_EASE_OUT.xmlValue))
            }
        }
        return out
    }

    private fun trackMotionStartMs(frames: List<IconAnimKeyframe>): Int {
        if (frames.isEmpty()) return 0
        for (i in 0 until frames.lastIndex) {
            if (abs(frames[i].value - frames[i + 1].value) > 1e-4f) {
                return frames[i].timeMs
            }
        }
        return frames.first().timeMs
    }

    private fun trackMotionStartMs(track: IconAnimTrack): Int =
        if (track.frames.isNotEmpty()) trackMotionStartMs(track.frames) else track.delayMs

    fun resolveTracks(rawPreset: IconAnimPreset, coordScale: Float = 1f): List<IconAnimTrack> {
        val preset = rawPreset.sanitized()
        val inten = preset.intensity
        val targetDelay = preset.delayMs
        if (preset.tracks.isNotEmpty()) {
            val nominalStart = preset.tracks.minOf { trackMotionStartMs(it) }
            val nominalEnd = preset.tracks.maxOfOrNull { it.endMs() } ?: 0
            val durRatio = if (nominalEnd > 0) preset.durationMs.toFloat() / nominalEnd else 1f
            val scaled = preset.tracks.map { t ->
                if (t.frames.isNotEmpty()) {
                    var skip = 0
                    val lastIdx = t.frames.lastIndex
                    while (
                        skip < lastIdx &&
                        t.frames[skip].timeMs < nominalStart &&
                        abs(t.frames[skip].value - t.frames[skip + 1].value) <= 1e-4f
                    ) {
                        skip++
                    }
                    val sourceFrames = t.frames.drop(skip).ifEmpty { t.frames }
                    var prevT = -1
                    val shifted = sourceFrames.map { kf ->
                        val minT = if (prevT >= 0) prevT + 1 else 0
                        val rawT = targetDelay + ((kf.timeMs - nominalStart) * durRatio).roundToInt()
                        val st = max(minT, rawT)
                        prevT = st
                        IconAnimKeyframe(
                            timeMs = st,
                            value = scaleKeyframeVal(t.prop, kf.value, inten, coordScale),
                            easing = IconAnimEasing.normalizeXmlValue(kf.easing)
                        )
                    }
                    val newFrames = if (shifted.first().timeMs > 0) {
                        listOf(IconAnimKeyframe(0, shifted.first().value, "")) + shifted
                    } else {
                        shifted
                    }
                    val firstMotionT = trackMotionStartMs(newFrames)
                    t.copy(
                        from = newFrames.first().value,
                        to = newFrames.last().value,
                        delayMs = firstMotionT.coerceAtLeast(0),
                        durationMs = max(50, newFrames.last().timeMs - firstMotionT),
                        easing = IconAnimEasing.normalizeXmlValue(t.easing),
                        frames = newFrames
                    )
                } else {
                    val newDelay = max(0, targetDelay + ((t.delayMs - nominalStart) * durRatio).roundToInt())
                    t.copy(
                        from = scaleKeyframeVal(t.prop, t.from, inten, coordScale),
                        delayMs = newDelay,
                        durationMs = (t.durationMs * durRatio).roundToInt().coerceAtLeast(50),
                        easing = IconAnimEasing.normalizeXmlValue(t.easing)
                    )
                }
            }
            return appendOptionalBaseRecoil(scaled, preset, coordScale)
        }

        val (sxDir, syDir) = directionVector(preset.directionEnum)
        val effScale = 1f + (preset.scaleFactor - 1f) * inten
        val effRot = preset.rotationDeg * inten
        val effOff = preset.offsetPx * inten * coordScale
        val d = preset.delayMs
        val dur = preset.durationMs
        val ease = IconAnimEasing.normalizeXmlValue(preset.easing)

        val out = mutableListOf<IconAnimTrack>()
        when (preset.motionEnum) {
            IconAnimMotion.POP_BOUNCE -> {
                out.add(IconAnimTrack("scale", effScale, 1f, d, dur, ease))
                if (abs(effOff) > 1e-4f) out.add(IconAnimTrack("y", syDir * effOff, 0f, d, dur, ease))
            }
            IconAnimMotion.ZOOM_SETTLE -> out.add(IconAnimTrack("scale", effScale, 1f, d, dur, ease))
            IconAnimMotion.SPIN_SETTLE -> out.add(IconAnimTrack("rotationZ", effRot, 0f, d, dur, ease))
            IconAnimMotion.SLIDE_IN -> {
                if (abs(sxDir * effOff) > 1e-4f) out.add(IconAnimTrack("x", sxDir * effOff, 0f, d, dur, ease))
                if (abs(syDir * effOff) > 1e-4f) out.add(IconAnimTrack("y", syDir * effOff, 0f, d, dur, ease))
            }
            IconAnimMotion.TILT_DROP -> {
                out.add(IconAnimTrack("scale", effScale, 1f, d, dur, ease))
                out.add(IconAnimTrack("rotationZ", effRot, 0f, d, dur, ease))
                out.add(IconAnimTrack("y", syDir * effOff, 0f, d, dur, ease))
            }
            IconAnimMotion.FLIP_3D -> {
                out.add(IconAnimTrack("scale", effScale, 1f, d, dur, ease))
                out.add(IconAnimTrack("rotationX", effRot, 0f, d, dur, ease))
            }
            IconAnimMotion.GENTLE_PULSE -> out.add(IconAnimTrack("scale", effScale, 1f, d, dur, ease))
            IconAnimMotion.FADE_RISE -> {
                out.add(IconAnimTrack("y", syDir * effOff, 0f, d, dur, ease))
                out.add(IconAnimTrack("alpha", 40f, 255f, d, max(160, dur / 3), "CubicEaseOut"))
            }
        }
        return appendOptionalBaseRecoil(out, preset, coordScale)
    }

    fun estimatedEndMs(rawPreset: IconAnimPreset): Int {
        val preset = rawPreset.sanitized()
        val tracks = resolveTracks(preset, coordScale = 1f)
        return tracks.maxOfOrNull { it.effectiveFrames().last().timeMs }
            ?: (preset.delayMs + preset.durationMs)
    }

    fun fitToHyperOsWindow(
        rawPreset: IconAnimPreset,
        maxEndMs: Int = BuiltInIconAnimPresets.SAFE_FIT_END_MS
    ): IconAnimPreset {
        val preset = rawPreset.sanitized()
        if (estimatedEndMs(preset) <= maxEndMs) return preset
        val availSpan = (maxEndMs - preset.delayMs).coerceAtLeast(50)
        val rawMaxDur = if (preset.tracks.isNotEmpty()) {
            val nominalStart = preset.tracks.minOf { trackMotionStartMs(it) }
            val nominalEnd = preset.tracks.maxOfOrNull { it.endMs() } ?: 700
            val activeSpan = (nominalEnd - nominalStart).coerceAtLeast(1)
            (availSpan.toFloat() * nominalEnd / activeSpan).toInt()
        } else {
            availSpan
        }
        var fittedDur = ((rawMaxDur / 10) * 10).coerceIn(150, 2500)
        var candidate = preset.copy(durationMs = fittedDur)
        while (fittedDur > 150 && estimatedEndMs(candidate) > maxEndMs) {
            fittedDur = (fittedDur - 10).coerceAtLeast(150)
            candidate = preset.copy(durationMs = fittedDur)
        }
        return candidate
    }

    /**
     * Symmetric companion to [fitToHyperOsWindow]: when increasing duration would exceed
     * [maxEndMs], push [IconAnimPreset.delayMs] down toward 0 ms first, then cap duration.
     */
    fun fitDelayToHyperOsWindow(
        rawPreset: IconAnimPreset,
        maxEndMs: Int = BuiltInIconAnimPresets.SAFE_FIT_END_MS
    ): IconAnimPreset {
        val preset = rawPreset.sanitized()
        if (estimatedEndMs(preset) <= maxEndMs) return preset
        val overflow = estimatedEndMs(preset) - maxEndMs
        var newDelay = (((preset.delayMs - overflow).coerceIn(0, 500)) / 5) * 5
        var candidate = preset.copy(delayMs = newDelay)
        while (newDelay > 0 && estimatedEndMs(candidate) > maxEndMs) {
            newDelay = (newDelay - 5).coerceAtLeast(0)
            candidate = preset.copy(delayMs = newDelay)
        }
        return fitToHyperOsWindow(candidate, maxEndMs)
    }

    fun generateManifest(
        rawPreset: IconAnimPreset,
        layered: Boolean = false,
        canvasSize: Int = BuiltInIconAnimPresets.DEFAULT_CANVAS_SIZE
    ): String {
        val preset = rawPreset.sanitized()
        require(canvasSize > 0) { "canvasSize must be positive" }

        val half = canvasSize * 0.5f
        val halfS = fmt(half)
        val sizeS = canvasSize.toString()
        val coordScale = canvasSize / 512f

        var tracks = resolveTracks(preset, coordScale)
        if (!layered || !preset.baseRecoil) {
            tracks = tracks.filterNot { it.prop.startsWith("base") }
        }

        val activeProps = hashSetOf<String>()
        val varsToPlay = mutableListOf<String>()
        val varBlocks = mutableListOf<String>()
        var maxEnd = 200
        var minDelay = 9999

        for (t in tracks) {
            val ident = propIdentity(t.prop)
            val effFrames = t.effectiveFrames()
            if (effFrames.all { abs(it.value - ident) <= 1e-4f }) continue
            val vn = VAR_NAME_BY_PROP[t.prop] ?: continue
            val endMs = effFrames.last().timeMs
            maxEnd = max(maxEnd, endMs)
            minDelay = min(minDelay, trackMotionStartMs(effFrames))
            varBlocks.add(varAnimFramesXml(vn, effFrames))
            varsToPlay.add(vn)
            activeProps.add(t.prop)
        }

        if (minDelay == 9999) minDelay = preset.delayMs
        // +40ms settle buffer (~5 frames @ 120Hz) fits inside HyperOS 4.0's ~722–750ms close overlay.
        val iconAniEnd = maxEnd + BuiltInIconAnimPresets.SETTLE_BUFFER_MS
        val fcEnd = maxEnd + BuiltInIconAnimPresets.FC_TAIL_MS

        val imgAttrs = mutableListOf<String>()
        if ("scale" in activeProps) imgAttrs.add("scale=\"#amScale\"")
        if ("rotationZ" in activeProps) imgAttrs.add("rotationZ=\"#amRotZ\"")
        if ("rotationX" in activeProps) imgAttrs.add("rotationX=\"#amRotX\"")
        if ("alpha" in activeProps) imgAttrs.add("alpha=\"#amAlpha\"")

        val baseAttrs = mutableListOf<String>()
        if ("baseScale" in activeProps) {
            baseAttrs.add("scale=\"#amBaseScale\" centerX=\"$halfS\" centerY=\"$halfS\"")
        }

        val xExpr = if ("x" in activeProps) "$halfS+#amX" else halfS
        val yExpr = if ("y" in activeProps) "$halfS+#amY" else halfS
        val bxExpr = if ("baseX" in activeProps) "$halfS+#amBaseX" else halfS
        val byExpr = if ("baseY" in activeProps) "$halfS+#amBaseY" else halfS
        val extraAttrs = if (imgAttrs.isNotEmpty()) " " + imgAttrs.joinToString(" ") else ""
        val baseAttrStr = if (baseAttrs.isNotEmpty()) " " + baseAttrs.joinToString(" ") else ""

        val resetCmds = (listOf("iconAni") + varsToPlay).joinToString("\n") { vn ->
            """      <AnimationCommand target="$vn" command="play(0,0)" />"""
        }
        val playCmds = varsToPlay.joinToString("\n") { vn ->
            """      <Command value="play" target="$vn.animation" />"""
        }
        val varsXml = varBlocks.joinToString("\n")

        val iconAniFrames = if (minDelay > 0) {
            """      <AniFrame value="0" time="0" />
      <AniFrame value="0" time="$minDelay" easeType="QuartEaseOut" />
      <AniFrame value="1" time="$iconAniEnd" />"""
        } else {
            """      <AniFrame value="0" time="0" easeType="QuartEaseOut" />
      <AniFrame value="1" time="$iconAniEnd" />"""
        }

        val groupBody = if (layered) {
            """    <Image x="$bxExpr" y="$byExpr" w="$sizeS" h="$sizeS" align="center" alignV="center"$baseAttrStr src="1.png" />
    <Group name="icon" clip="true" w="$sizeS" h="$sizeS" layered="true">
      <Image x="$xExpr" y="$yExpr" w="$sizeS" h="$sizeS" centerX="$halfS" centerY="$halfS" align="center" alignV="center"$extraAttrs src="2.png" />
      <Image x="$halfS" y="$halfS" w="$sizeS" h="$sizeS" align="center" alignV="center" src="1.png" xfermode="dst_in" />
    </Group>"""
        } else {
            """    <Image x="$xExpr" y="$yExpr" w="$sizeS" h="$sizeS" centerX="$halfS" centerY="$halfS" align="center" alignV="center"$extraAttrs src="1.png" />"""
        }

        return buildString {
            appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
            appendLine("""<Icon version="1" frameRate="120" width="$sizeS" height="$sizeS" resDensity="480" scaleByDensity="false">""")
            appendLine("""  <VariableBinders>""")
            appendLine("""    <BroadcastBinder action="initialization">""")
            appendLine("""      <Variable name="icon_am_style" type="number" extra="icon_am_style2" />""")
            appendLine("""    </BroadcastBinder>""")
            appendLine("""  </VariableBinders>""")
            appendLine("""  <ExternalCommands>""")
            appendLine("""    <Trigger action="init,present,back_home_cancel">""")
            appendLine("""      <VariableCommand name="useQuietImage" expression="1" />""")
            appendLine(resetCmds)
            appendLine("""    </Trigger>""")
            appendLine("""    <Trigger action="back_home_start">""")
            appendLine("""      <VariableCommand name="useQuietImage" expression="0" />""")
            appendLine("""    </Trigger>""")
            appendLine("""    <Trigger action="back_home_finish">""")
            appendLine("""      <VariableCommand name="useQuietImage" expression="0" />""")
            if (playCmds.isNotEmpty()) appendLine(playCmds)
            appendLine("""      <AnimationCommand target="iconAni" command="play" />""")
            appendLine("""      <Command target="fc.animation" value="play" />""")
            appendLine("""    </Trigger>""")
            appendLine("""    <Trigger action="pause">""")
            appendLine("""      <AnimationCommand target="iconAni" command="play(0,0)" />""")
            appendLine("""      <VariableCommand name="useQuietImage" expression="1" />""")
            appendLine("""    </Trigger>""")
            appendLine("""  </ExternalCommands>""")
            appendLine("""  <FramerateController name="fc" loop="false" initPause="true">""")
            appendLine("""    <ControlPoint time="0" frameRate="0" />""")
            appendLine("""    <ControlPoint time="1" frameRate="120" />""")
            appendLine("""    <ControlPoint time="$fcEnd" frameRate="120" />""")
            appendLine("""    <ControlPoint time="${fcEnd + 1}" frameRate="0" />""")
            appendLine("""  </FramerateController>""")
            if (varsXml.isNotEmpty()) appendLine(varsXml)
            appendLine("""  <Var name="iconAni">""")
            appendLine("""    <VariableAnimation name="iconAnimation" initPause="true" loop="false">""")
            appendLine(iconAniFrames)
            appendLine("""      <Triggers>""")
            appendLine("""        <Trigger action="end" condition="#iconAnimation.current_frame==-1">""")
            appendLine("""          <VariableCommand name="useQuietImage" expression="1" />""")
            appendLine("""        </Trigger>""")
            appendLine("""      </Triggers>""")
            appendLine("""    </VariableAnimation>""")
            appendLine("""  </Var>""")
            appendLine("""  <Group visibility="#icon_am_style{2">""")
            appendLine(groupBody)
            appendLine("""  </Group>""")
            appendLine("""  <Group visibility="#icon_am_style==2">""")
            appendLine("""    <Image x="$halfS" y="$halfS" w="$sizeS" h="$sizeS" align="center" alignV="center" src="quietImage.png" />""")
            appendLine("""  </Group>""")
            appendLine("""</Icon>""")
        }
    }

    private val xmlFactory: DocumentBuilderFactory by lazy {
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
    }

    fun validateManifestXml(rawXml: String): Result<Int> = runCatching {
        val cleaned = rawXml.removePrefix("\uFEFF").trim()
        require(cleaned.isNotEmpty()) { "Manifest XML is empty" }

        val doc = synchronized(xmlFactory) {
            xmlFactory.newDocumentBuilder().parse(InputSource(StringReader(cleaned)))
        }
        val root = doc.documentElement ?: error("Missing root XML element")
        require(root.tagName == "Icon") { "Root tag must be <Icon>, got <${root.tagName}>" }
        val width = root.getAttribute("width").toIntOrNull()
        val height = root.getAttribute("height").toIntOrNull()
        require(width != null && width > 0 && height != null && height > 0) {
            "<Icon> must define positive integer width and height"
        }
        width
    }

    private fun varAnimFramesXml(
        name: String,
        frames: List<IconAnimKeyframe>
    ): String {
        val lastIdx = frames.lastIndex
        val lines = frames.mapIndexed { idx, kf ->
            val norm = IconAnimEasing.normalizeXmlValue(kf.easing)
            val isFlatHold = idx < lastIdx && abs(kf.value - frames[idx + 1].value) <= 1e-4f
            val ea = if (idx == lastIdx || isFlatHold || norm.isBlank() || norm == "Linear") {
                ""
            } else {
                " easeType=\"$norm\""
            }
            """      <AniFrame value="${fmt(kf.value)}" time="${kf.timeMs}"$ea />"""
        }.joinToString("\n")
        return """  <Var name="$name">
    <VariableAnimation loop="false">
$lines
    </VariableAnimation>
  </Var>"""
    }

    internal fun directionVector(direction: IconAnimDirection): Pair<Float, Float> = when (direction) {
        IconAnimDirection.UP -> 0f to 1f
        IconAnimDirection.DOWN -> 0f to -1f
        IconAnimDirection.LEFT -> 1f to 0f
        IconAnimDirection.RIGHT -> -1f to 0f
        IconAnimDirection.BOTTOM_RIGHT -> -1f to 1f
        IconAnimDirection.BOTTOM_LEFT -> 1f to 1f
    }

    private fun fmt(value: Float): String {
        val rounded = value.roundToInt()
        if (abs(value - rounded) < 1e-4f) return rounded.toString()
        return String.format(java.util.Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
    }
}
