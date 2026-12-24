package dev.aether.feature.widgets.kwgt

import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.GradientSpec
import dev.aether.feature.widgets.schema.ImageLayer
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.MediaNextAction
import dev.aether.feature.widgets.schema.MediaPlayPauseAction
import dev.aether.feature.widgets.schema.MediaPrevAction
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PathLayer
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.ShadowSpec
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.TouchAction
import dev.aether.feature.widgets.schema.TouchZone
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetPreset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import android.graphics.BitmapFactory
import dev.aether.core.storage.SafeZipExtractor
import dev.aether.core.storage.ZipLimits
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

data class KwgtConversionReport(
    val preset: WidgetPreset,
    val convertedLayers: Int,
    val skippedModules: Int,
    val importedFonts: Int,
    val importedImages: Int
)

object KwgtImporter {

    private val parser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val gvRegex = Regex("\\\$gv\\(([^)]+)\\)\\\$", RegexOption.IGNORE_CASE)
    private val ceAlphaRegex = Regex(
        "\\\$ce\\(\\s*([^,]+?)\\s*,\\s*alpha\\s*,\\s*(\\d+(?:\\.\\d+)?)\\s*\\)\\\$",
        RegexOption.IGNORE_CASE
    )
    private val dollarExprRegex = Regex("\\\$([^\$]+)\\\$")

    fun isKwgtPreset(rawJson: String): Boolean {
        val cleaned = rawJson.trimStart('\uFEFF').trim()
        if (!cleaned.startsWith("{")) return false
        val root = runCatching { parser.parseToJsonElement(cleaned) as? JsonObject }.getOrNull()
            ?: return false
        return "preset_root" in root || "preset_info" in root || "viewgroup_items" in root
    }

    fun convert(
        rawJson: String,
        bundleRoot: File,
        fallbackTitle: String
    ): KwgtConversionReport {
        val cleaned = rawJson.trimStart('\uFEFF').trim()
        if (!cleaned.startsWith("{")) {
            throw IllegalArgumentException("This .kwgt preset is locked or encrypted and cannot be imported.")
        }

        val rootObj = (runCatching { parser.parseToJsonElement(cleaned) }.getOrNull() as? JsonObject)
            ?: throw IllegalArgumentException("Invalid .kwgt preset.json format.")

        val presetInfo = rootObj["preset_info"] as? JsonObject
        val presetRoot = (rootObj["preset_root"] as? JsonObject)
            ?: if ("viewgroup_items" in rootObj) rootObj else null
            ?: throw IllegalArgumentException("Missing preset_root in .kwgt archive.")

        if (presetInfo.bool("locked") == true || presetRoot.bool("config_locked") == true) {
            throw IllegalArgumentException("This .kwgt preset is locked by its creator and cannot be converted.")
        }

        val title = presetInfo.str("title")
            ?.takeIf { it.isNotBlank() }
            ?: fallbackTitle.substringBeforeLast('.').ifBlank { "KWGT Widget" }
        val author = presetInfo.str("author")?.takeIf { it.isNotBlank() } ?: "KWGT Import"

        val kwgtW = (presetInfo.num("width") ?: 720f).coerceIn(120f, 2400f)
        val kwgtH = (presetInfo.num("height") ?: 360f).coerceIn(120f, 2400f)

        val scale = 400f / kwgtW
        val canvasW = 400f
        val canvasH = (kwgtH * scale).coerceIn(80f, 640f)

        val rootGlobals = parseGlobals(presetRoot)
        val bgType = resolvePropStr(presetRoot, "background_type", rootGlobals)?.uppercase(Locale.US).orEmpty()
        val rootBgColor = if (bgType == "SOLID") {
            resolveColor(resolvePropStr(presetRoot, "background_color", rootGlobals), rootGlobals, "#00000000")
        } else {
            "#00000000"
        }

        val state = ConversionState(
            bundleRoot = bundleRoot,
            scale = scale,
            canvasW = canvasW,
            canvasH = canvasH
        )

        val rootBox = KwgtRect(0f, 0f, kwgtW, kwgtH)

        // Support root background bitmap if configured
        if (bgType == "IMAGE") {
            val bgImgRaw = resolvePropStr(presetRoot, "background_bitmap", rootGlobals).orEmpty()
            val bgImgPath = resolveBundledAssetPath(bundleRoot, bgImgRaw, "bitmaps")
            if (bgImgPath != null) {
                state.usedImages.add(bgImgPath)
                state.layers.add(
                    ImageLayer(
                        x = 0f,
                        y = 0f,
                        width = canvasW,
                        height = canvasH,
                        src = bgImgPath,
                        scaleType = "crop"
                    )
                )
            }
        }

        val items = extractChildItems(presetRoot)
        if (items != null) {
            for (elem in items) {
                val mod = elem as? JsonObject ?: continue
                processModule(
                    mod = mod,
                    parentBox = rootBox,
                    globals = rootGlobals,
                    parentAlpha = 1f,
                    state = state
                )
            }
        }

        extractTouchZones(presetRoot, rootBox, rootGlobals, state)

        if (state.layers.isEmpty()) {
            val kompFiles = bundleRoot.walkTopDown()
                .maxDepth(3)
                .filter { it.isFile && (it.name.endsWith(".komp", ignoreCase = true) || it.name.contains("komp", ignoreCase = true)) }
                .map { it.name }
                .take(3)
                .toList()
            if (state.lockedKomponents > 0) {
                val lockedName = state.lockedKomponentNames.firstOrNull()
                if (!lockedName.isNullOrBlank()) {
                    throw IllegalArgumentException(
                        "Encrypted/locked Komponent ('$lockedName'). KWGT locks paid Komponents; use an unlocked .kwgt or recreate via AI Prompt Guide."
                    )
                }
                val kKeys = state.komponentKeys.take(6).joinToString(",")
                val fNote = if (kompFiles.isNotEmpty()) "; files:${kompFiles.joinToString(",")}" else ""
                throw IllegalArgumentException(
                    "Locked/unreadable Komponent (keys:$kKeys$fNote)."
                )
            }
            val typeSummary = state.seenTypes.take(5).joinToString(", ").ifBlank { "none" }
            val rootKeys = presetRoot.keys.take(5).joinToString(", ")
            throw IllegalArgumentException(
                "No supported layers found (types: $typeSummary; root: $rootKeys)."
            )
        }

        val slug = title.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "kwgt-widget" }

        val preset = WidgetPreset(
            schemaVersion = 2,
            id = "kwgt-$slug",
            name = title,
            author = author,
            canvas = CanvasSpec(
                width = canvasW,
                height = canvasH,
                cornerRadius = 24f,
                backgroundColor = rootBgColor
            ),
            layers = state.layers,
            touchZones = state.touchZones
        )

        return KwgtConversionReport(
            preset = preset,
            convertedLayers = state.layers.size,
            skippedModules = state.skippedModules,
            importedFonts = state.usedFonts.size,
            importedImages = state.usedImages.size
        )
    }

    private data class KwgtRect(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float
    )

    private class ConversionState(
        val bundleRoot: File,
        val scale: Float,
        val canvasW: Float,
        val canvasH: Float
    ) {
        val layers = mutableListOf<WidgetLayer>()
        val touchZones = mutableListOf<TouchZone>()
        val usedFonts = mutableSetOf<String>()
        val usedImages = mutableSetOf<String>()
        val seenTypes = linkedSetOf<String>()
        val komponentKeys = linkedSetOf<String>()
        val lockedKomponentNames = linkedSetOf<String>()
        val consumedKompFiles = mutableSetOf<String>()
        var lockedKomponents = 0
        var skippedModules = 0
        var touchSeq = 1
    }

    private fun extractChildItems(container: JsonObject): JsonArray? {
        (container["viewgroup_items"] as? JsonArray)?.let { return it }
        (container["items"] as? JsonArray)?.let { return it }
        for (nestedKey in listOf("preset_root", "komponent_root", "root", "data")) {
            val nested = container[nestedKey] as? JsonObject ?: continue
            (nested["viewgroup_items"] as? JsonArray)?.let { return it }
            (nested["items"] as? JsonArray)?.let { return it }
        }
        for ((_, v) in container) {
            val sub = v as? JsonObject ?: continue
            (sub["viewgroup_items"] as? JsonArray)?.let { return it }
        }
        return null
    }

    private fun tryLoadNestedKomponent(
        mod: JsonObject,
        state: ConversionState
    ): Pair<JsonObject, File>? {
        for ((key, elem) in mod) {
            val raw = (elem as? JsonPrimitive)?.contentOrNull?.trim() ?: continue
            if (raw.startsWith("{") && (raw.contains("viewgroup_items") || raw.contains("preset_root"))) {
                val parsed = runCatching { parser.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                if (parsed != null) {
                    val root = (parsed["preset_root"] as? JsonObject) ?: parsed
                    return root to state.bundleRoot
                }
            }
            if (key.contains("archive", ignoreCase = true) ||
                key.contains("komp", ignoreCase = true) ||
                raw.endsWith(".komp", ignoreCase = true) ||
                raw.contains("komponents/", ignoreCase = true)
            ) {
                val rel = resolveBundledAssetPath(state.bundleRoot, raw, "komponents")
                if (rel != null) {
                    val kompFile = File(state.bundleRoot, rel)
                    loadKompArchive(kompFile, state)?.let { return it }
                }
            }
        }

        val candidates = state.bundleRoot.walkTopDown()
            .maxDepth(3)
            .filter {
                it.isFile &&
                    it.name.endsWith(".komp", ignoreCase = true) &&
                    it.absolutePath !in state.consumedKompFiles
            }
            .toList()
        for (candidate in candidates) {
            loadKompArchive(candidate, state)?.let { return it }
        }
        return null
    }

    private fun loadKompArchive(
        kompFile: File,
        state: ConversionState
    ): Pair<JsonObject, File>? {
        if (!kompFile.exists() || !kompFile.isFile) return null
        if (kompFile.absolutePath in state.consumedKompFiles) return null
        state.consumedKompFiles.add(kompFile.absolutePath)

        val head = runCatching {
            FileInputStream(kompFile).use { fis ->
                val buf = ByteArray(4)
                val n = fis.read(buf)
                if (n >= 2) buf.copyOf(n) else ByteArray(0)
            }
        }.getOrDefault(ByteArray(0))

        val isZip = head.size >= 2 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()
        if (!isZip) {
            val txt = runCatching { kompFile.readText(Charsets.UTF_8).trimStart('\uFEFF').trim() }.getOrNull()
            if (txt != null && txt.startsWith("{")) {
                val parsed = runCatching { parser.parseToJsonElement(txt) as? JsonObject }.getOrNull()
                if (parsed != null) {
                    return ((parsed["preset_root"] as? JsonObject) ?: parsed) to (kompFile.parentFile ?: state.bundleRoot)
                }
            }
            return null
        }

        val outDir = File(state.bundleRoot, "_komp_${state.consumedKompFiles.size}")
        return runCatching {
            FileInputStream(kompFile).use { fis ->
                SafeZipExtractor.extract(
                    inputStream = fis,
                    destinationDir = outDir,
                    limits = ZipLimits(
                        maxEntries = 150,
                        maxTotalBytes = 15L * 1024L * 1024L,
                        maxSingleEntryBytes = 8L * 1024L * 1024L
                    )
                )
            }
            val innerPreset = outDir.walkTopDown()
                .maxDepth(2)
                .firstOrNull { it.isFile && it.name.equals("preset.json", ignoreCase = true) }
                ?: return@runCatching null
            val rawInner = innerPreset.readText(Charsets.UTF_8).trimStart('\uFEFF').trim()
            if (!rawInner.startsWith("{")) return@runCatching null
            val parsed = parser.parseToJsonElement(rawInner) as? JsonObject ?: return@runCatching null
            val root = (parsed["preset_root"] as? JsonObject) ?: parsed
            root to (innerPreset.parentFile ?: outDir)
        }.getOrNull()
    }

    private fun processModule(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        parentAlpha: Float,
        state: ConversionState
    ) {
        val type = mod.str("internal_type").orEmpty()
        if (type.isNotBlank()) state.seenTypes.add(type)

        val formulas = mod["internal_formulas"] as? JsonObject
        val hasVisibilityFormula = formulas?.containsKey("config_visible") == true
        val visible = mod.str("config_visible")?.uppercase(Locale.US)
        if (!hasVisibilityFormula && (visible == "NEVER" || visible == "REMOVE")) return

        val modAlpha = resolveModuleAlpha(mod, globals) * parentAlpha
        if (modAlpha <= 0.01f) return

        when (type) {
            "OverlapLayerModule", "KomponentModule" -> {
                if (type == "KomponentModule") {
                    mod.keys.forEach { state.komponentKeys.add(it) }
                    if (!mod.str("internal_readonly").isNullOrBlank() && extractChildItems(mod).isNullOrEmpty()) {
                        val kTitle = mod.str("internal_title")?.takeIf { it.isNotBlank() } ?: "Komponent"
                        state.lockedKomponentNames.add(kTitle)
                        state.lockedKomponents++
                        return
                    }
                }
                val mergedGlobals = globals + parseGlobals(mod) +
                    ((mod["preset_root"] as? JsonObject)?.let { parseGlobals(it) } ?: emptyMap())
                val (ox, oy) = resolveAnchorOffset(mod, parentBox, parentBox.w, parentBox.h, mergedGlobals)
                val groupBox = KwgtRect(ox, oy, parentBox.w, parentBox.h)

                val inlineChildren = extractChildItems(mod)
                if (inlineChildren != null && inlineChildren.isNotEmpty()) {
                    for (child in inlineChildren) {
                        val childObj = child as? JsonObject ?: continue
                        processModule(childObj, groupBox, mergedGlobals, modAlpha, state)
                    }
                } else if (type == "KomponentModule") {
                    val loaded = tryLoadNestedKomponent(mod, state)
                    if (loaded != null) {
                        val (kompRoot, kompDir) = loaded
                        val kompGlobals = mergedGlobals + parseGlobals(kompRoot)
                        val kompChildren = extractChildItems(kompRoot)
                        if (kompChildren != null && kompChildren.isNotEmpty()) {
                            copyNestedAssetsToRoot(kompDir, state.bundleRoot)
                            for (child in kompChildren) {
                                val childObj = child as? JsonObject ?: continue
                                processModule(childObj, groupBox, kompGlobals, modAlpha, state)
                            }
                        } else {
                            state.lockedKomponents++
                        }
                    } else {
                        state.lockedKomponents++
                    }
                }
                extractTouchZones(mod, groupBox, mergedGlobals, state)
            }

            "StackLayerModule" -> {
                processStackModule(mod, parentBox, globals, modAlpha, state)
            }

            "ShapeModule" -> {
                val rect = convertShape(mod, parentBox, globals, modAlpha, state)
                if (rect != null) extractTouchZones(mod, rect, globals, state)
            }

            "TextModule", "MorphingTextModule", "CurvedTextModule" -> {
                val rect = convertText(mod, parentBox, globals, modAlpha, state)
                if (rect != null) extractTouchZones(mod, rect, globals, state)
            }

            "FontIconModule" -> {
                val rect = convertFontIcon(mod, parentBox, globals, modAlpha, state)
                if (rect != null) extractTouchZones(mod, rect, globals, state)
            }

            "BitmapModule" -> {
                val rect = convertBitmap(mod, parentBox, globals, modAlpha, state)
                if (rect != null) extractTouchZones(mod, rect, globals, state)
            }

            "ProgressModule" -> {
                val rect = convertProgress(mod, parentBox, globals, modAlpha, state)
                if (rect != null) extractTouchZones(mod, rect, globals, state)
            }

            "SeriesModule" -> {
                val rect = convertSeries(mod, parentBox, globals, modAlpha, state)
                if (rect != null) extractTouchZones(mod, rect, globals, state)
            }

            else -> {
                val children = extractChildItems(mod)
                if (children != null && children.isNotEmpty()) {
                    val mergedGlobals = globals + parseGlobals(mod)
                    for (child in children) {
                        val childObj = child as? JsonObject ?: continue
                        processModule(childObj, parentBox, mergedGlobals, modAlpha, state)
                    }
                } else {
                    state.skippedModules++
                }
            }
        }
    }

    private fun processStackModule(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        modAlpha: Float,
        state: ConversionState
    ) {
        val children = extractChildItems(mod)
            ?.mapNotNull { it as? JsonObject }
            ?.filter {
                val f = it["internal_formulas"] as? JsonObject
                val v = it.str("config_visible")?.uppercase(Locale.US)
                (f?.containsKey("config_visible") == true) || (v != "NEVER" && v != "REMOVE")
            }
            .orEmpty()
        if (children.isEmpty()) return

        val stacking = resolvePropStr(mod, "config_stacking", globals)?.uppercase(Locale.US) ?: "VERTICAL_CENTER"
        val margin = resolvePropNum(mod, "config_margin", globals) ?: 0f
        val isHorizontal = stacking.startsWith("HORIZONTAL")

        val childSizes = children.map { estimateModuleSize(it, parentBox, globals, state.bundleRoot) }
        val totalW = if (isHorizontal) {
            childSizes.sumOf { it.first.toDouble() }.toFloat() + margin * max(0, children.size - 1)
        } else {
            childSizes.maxOfOrNull { it.first } ?: parentBox.w
        }.coerceAtLeast(10f)

        val totalH = if (isHorizontal) {
            childSizes.maxOfOrNull { it.second } ?: parentBox.h
        } else {
            childSizes.sumOf { it.second.toDouble() }.toFloat() + margin * max(0, children.size - 1)
        }.coerceAtLeast(10f)

        val (startX, startY) = resolveAnchorOffset(mod, parentBox, totalW, totalH, globals)
        val stackBox = KwgtRect(startX, startY, totalW, totalH)

        var cursorX = startX
        var cursorY = startY
        children.forEachIndexed { idx, child ->
            val (cw, ch) = childSizes[idx]
            val slotBox = if (isHorizontal) {
                val cy = when {
                    stacking.endsWith("TOP") -> startY
                    stacking.endsWith("BOTTOM") -> startY + (totalH - ch)
                    else -> startY + (totalH - ch) * 0.5f
                }
                KwgtRect(cursorX, cy, cw, ch).also { cursorX += cw + margin }
            } else {
                val cx = when {
                    stacking.endsWith("LEFT") -> startX
                    stacking.endsWith("RIGHT") -> startX + (totalW - cw)
                    else -> startX + (totalW - cw) * 0.5f
                }
                KwgtRect(cx, cursorY, cw, ch).also { cursorY += ch + margin }
            }
            processModule(child, slotBox, globals, modAlpha, state)
        }

        extractTouchZones(mod, stackBox, globals, state)
    }

    private fun estimateModuleSize(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        bundleRoot: File
    ): Pair<Float, Float> {
        return when (mod.str("internal_type").orEmpty()) {
            "StackLayerModule" -> {
                val kids = extractChildItems(mod)
                    ?.mapNotNull { it as? JsonObject }
                    ?.filter {
                        val f = it["internal_formulas"] as? JsonObject
                        val v = it.str("config_visible")?.uppercase(Locale.US)
                        (f?.containsKey("config_visible") == true) || (v != "NEVER" && v != "REMOVE")
                    }
                    .orEmpty()
                if (kids.isEmpty()) return 40f to 40f
                val stacking = resolvePropStr(mod, "config_stacking", globals)?.uppercase(Locale.US) ?: "VERTICAL_CENTER"
                val margin = resolvePropNum(mod, "config_margin", globals) ?: 0f
                val isHoriz = stacking.startsWith("HORIZONTAL")
                val sizes = kids.map { estimateModuleSize(it, parentBox, globals, bundleRoot) }
                val tw = if (isHoriz) {
                    sizes.sumOf { it.first.toDouble() }.toFloat() + margin * max(0, kids.size - 1)
                } else {
                    sizes.maxOfOrNull { it.first } ?: 40f
                }.coerceAtLeast(8f)
                val th = if (isHoriz) {
                    sizes.maxOfOrNull { it.second } ?: 40f
                } else {
                    sizes.sumOf { it.second.toDouble() }.toFloat() + margin * max(0, kids.size - 1)
                }.coerceAtLeast(8f)
                tw to th
            }

            "OverlapLayerModule" -> {
                val kids = extractChildItems(mod)?.mapNotNull { it as? JsonObject }.orEmpty()
                if (kids.isEmpty()) return 60f to 60f
                val sizes = kids.map { estimateModuleSize(it, parentBox, globals, bundleRoot) }
                val tw = (sizes.maxOfOrNull { it.first } ?: 60f).coerceAtLeast(8f)
                val th = (sizes.maxOfOrNull { it.second } ?: 60f).coerceAtLeast(8f)
                tw to th
            }

            "ShapeModule" -> {
                val st = resolvePropStr(mod, "shape_type", globals)?.uppercase(Locale.US) ?: "RECT"
                val w = resolvePropNum(mod, "shape_width", globals) ?: 60f
                val h = if (st in setOf("CIRCLE", "SQUARE", "EXAGON", "HEXAGON", "TRIANGLE")) {
                    w
                } else {
                    resolvePropNum(mod, "shape_height", globals) ?: w
                }
                w.coerceAtLeast(4f) to h.coerceAtLeast(4f)
            }

            "TextModule", "MorphingTextModule", "CurvedTextModule" -> {
                val fontSize = (resolvePropNum(mod, "text_size", globals) ?: 24f).coerceAtLeast(8f)
                val rawExpr = resolvePropStr(mod, "text_expression", globals) ?: "\$df(hh:mm)\$"
                val fixedW = resolvePropNum(mod, "text_width", globals)
                val estChars = rawExpr.length.coerceIn(4, 26)
                val w = (fixedW ?: (estChars * fontSize * 0.62f)).coerceIn(fontSize * 1.6f, parentBox.w)
                val maxLines = (mod.int("text_max_lines") ?: 1).coerceIn(1, 4)
                val h = (fontSize * 1.38f * maxLines).coerceAtLeast(fontSize * 1.35f)
                w to h
            }

            "FontIconModule" -> {
                val sz = (resolvePropNum(mod, "icon_size", globals) ?: 36f).coerceIn(12f, 200f)
                sz to sz
            }

            "BitmapModule" -> {
                val w = (resolvePropNum(mod, "bitmap_width", globals) ?: 80f).coerceAtLeast(8f)
                val explicitH = resolvePropNum(mod, "bitmap_height", globals)
                val h = explicitH ?: resolveNaturalBitmapHeight(mod, w, globals, bundleRoot) ?: w
                w to h.coerceAtLeast(8f)
            }

            "ProgressModule" -> {
                val style = resolvePropStr(mod, "progress_style", globals)?.uppercase(Locale.US) ?: "LINEAR"
                val size = resolvePropNum(mod, "progress_size", globals) ?: 140f
                val h = if (style == "CIRCULAR") size else (resolvePropNum(mod, "progress_height", globals) ?: 10f)
                size.coerceAtLeast(16f) to h.coerceAtLeast(4f)
            }

            "SeriesModule" -> {
                val fontSize = (resolvePropNum(mod, "text_size", globals) ?: 22f).coerceAtLeast(10f)
                (parentBox.w * 0.7f).coerceAtLeast(60f) to (fontSize * 1.4f)
            }

            else -> (parentBox.w * 0.5f).coerceAtLeast(40f) to (parentBox.h * 0.3f).coerceAtLeast(30f)
        }
    }

    private fun convertShape(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        alpha: Float,
        state: ConversionState
    ): KwgtRect? {
        val shapeType = resolvePropStr(mod, "shape_type", globals)?.uppercase(Locale.US) ?: "SQUARE"
        val kw = (resolvePropNum(mod, "shape_width", globals) ?: 60f).coerceAtLeast(1f)
        val kh = when (shapeType) {
            "CIRCLE", "SQUARE", "EXAGON", "HEXAGON", "TRIANGLE" -> kw
            else -> (resolvePropNum(mod, "shape_height", globals) ?: kw).coerceAtLeast(1f)
        }

        val (kx, ky) = resolveAnchorOffset(mod, parentBox, kw, kh, globals)
        val rect = KwgtRect(kx, ky, kw, kh)

        val s = state.scale
        val x = kx * s
        val y = ky * s
        val w = kw * s
        val h = kh * s

        val paintStyle = resolvePropStr(mod, "paint_style", globals)?.uppercase(Locale.US) ?: "FILL"
        val mainColor = resolveColor(resolvePropStr(mod, "paint_color", globals), globals, "#FFFFFFFF")
        val strokeW = ((resolvePropNum(mod, "paint_stroke", globals) ?: 2f) * s).coerceAtLeast(0.8f)
        val cornerR = ((resolvePropNum(mod, "shape_corners", globals) ?: 0f) * s).coerceAtLeast(0f)

        val gradient = parseFxGradient(mod, mainColor, globals)
        val shadow = parseFxShadow(mod, s, globals)
        val rotation = resolveRotation(mod, globals)

        val isStroke = paintStyle == "STROKE"
        val fillColor = if (isStroke || gradient != null) null else mainColor
        val fillGradient = if (isStroke) null else gradient
        val strokeColor = if (isStroke) mainColor else null

        if (shapeType == "TRIANGLE" || shapeType == "RTRIANGLE" || shapeType == "EXAGON" || shapeType == "HEXAGON") {
            val pathData = when (shapeType) {
                "TRIANGLE" -> "M 50 4 L 96 96 L 4 96 Z"
                "RTRIANGLE" -> "M 4 4 L 96 96 L 4 96 Z"
                else -> "M 50 3 L 92 26.5 L 92 73.5 L 50 97 L 8 73.5 L 8 26.5 Z"
            }
            state.layers.add(
                PathLayer(
                    x = x,
                    y = y,
                    width = w,
                    height = h,
                    viewportWidth = 100f,
                    viewportHeight = 100f,
                    pathData = pathData,
                    fillColor = fillColor,
                    fillGradient = fillGradient,
                    strokeColor = strokeColor,
                    strokeWidth = if (isStroke) strokeW else 0f,
                    alpha = alpha,
                    rotation = rotation,
                    shadow = shadow
                )
            )
            return rect
        }

        val aetherShape = when (shapeType) {
            "CIRCLE", "OVAL" -> "circle"
            "ARC", "SLICE" -> "arc"
            else -> "rect"
        }

        val sweepAngle = if (aetherShape == "arc") {
            (resolvePropNum(mod, "shape_angle", globals) ?: 270f).coerceIn(1f, 360f)
        } else {
            360f
        }

        state.layers.add(
            ShapeLayer(
                shape = aetherShape,
                x = x,
                y = y,
                width = w,
                height = h,
                cornerRadius = cornerR,
                fillColor = if (aetherShape == "arc") null else fillColor,
                fillGradient = if (aetherShape == "arc") null else fillGradient,
                strokeColor = if (aetherShape == "arc") mainColor else strokeColor,
                strokeWidth = if (aetherShape == "arc" || isStroke) strokeW else 0f,
                sweepAngle = sweepAngle,
                alpha = alpha,
                rotation = rotation,
                shadow = shadow
            )
        )
        return rect
    }

    private fun convertText(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        alpha: Float,
        state: ConversionState
    ): KwgtRect? {
        // Kustom omits text_expression when left at its default "$df(hh:mm)$"
        val rawExpr = resolvePropStr(mod, "text_expression", globals) ?: "\$df(hh:mm)\$"
        val mapped = convertFormulaExpression(rawExpr, globals)
        if (mapped.text.isBlank()) return null

        val kFontSize = (resolvePropNum(mod, "text_size", globals) ?: 24f).coerceIn(8f, 260f)
        val fixedWidth = resolvePropNum(mod, "text_width", globals)
        val maxLines = (mod.int("text_max_lines") ?: 1).coerceIn(1, 6)

        val kw = (fixedWidth ?: (parentBox.w * 0.92f)).coerceIn(kFontSize * 2f, parentBox.w.coerceAtLeast(kFontSize * 2f))
        val kh = (kFontSize * 1.42f * maxLines).coerceAtLeast(kFontSize * 1.4f)

        val (kx, ky) = resolveAnchorOffset(mod, parentBox, kw, kh, globals)
        val rect = KwgtRect(kx, ky, kw, kh)

        val s = state.scale
        val color = resolveColor(resolvePropStr(mod, "paint_color", globals), globals, "#FFFFFFFF")
        val alignRaw = resolvePropStr(mod, "text_align", globals)?.uppercase(Locale.US)
        val anchorRaw = resolvePropStr(mod, "position_anchor", globals)?.uppercase(Locale.US) ?: "CENTER"
        val align = when (alignRaw) {
            "LEFT" -> "left"
            "RIGHT" -> "right"
            "CENTER" -> "center"
            else -> when {
                anchorRaw.endsWith("LEFT") -> "left"
                anchorRaw.endsWith("RIGHT") -> "right"
                else -> "center"
            }
        }

        val filter = resolvePropStr(mod, "text_filter", globals)?.uppercase(Locale.US).orEmpty()
        val uppercase = mapped.forceUppercase || filter.contains("UP")

        val rawFontRef = resolvePropStr(mod, "text_font", globals).orEmpty()
        val resolvedFontRel = resolveBundledAssetPath(state.bundleRoot, rawFontRef, "fonts")
        if (resolvedFontRel != null) {
            state.usedFonts.add(resolvedFontRel)
        }
        val inferredWeight = inferFontWeight(rawFontRef)
        val spacingRaw = resolvePropNum(mod, "text_spacing", globals) ?: 0f
        val letterSpacing = (spacingRaw / 100f).coerceIn(-0.12f, 0.5f)
        val shadow = parseFxShadow(mod, s, globals)
        val rotation = resolveRotation(mod, globals)

        state.layers.add(
            TextLayer(
                x = kx * s,
                y = ky * s,
                width = kw * s,
                height = kh * s,
                text = mapped.text,
                font = resolvedFontRel,
                fontSize = (kFontSize * s).coerceIn(6f, 160f),
                fontWeight = inferredWeight,
                color = color,
                align = align,
                verticalAlign = "center",
                maxLines = maxLines,
                letterSpacing = letterSpacing,
                uppercase = uppercase,
                alpha = alpha,
                rotation = rotation,
                shadow = shadow
            )
        )
        return rect
    }

    private fun convertFontIcon(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        alpha: Float,
        state: ConversionState
    ): KwgtRect? {
        val rawIcon = resolvePropStr(mod, "icon_icon", globals).orEmpty().lowercase(Locale.US)
        val glyph = when {
            rawIcon.contains("mi(state)") -> "{{media_play_icon}}"
            rawIcon.contains("play") && rawIcon.contains("pause") -> "{{media_play_icon}}"
            rawIcon.contains("pause") -> "❚❚"
            rawIcon.contains("play") -> "▶"
            rawIcon.contains("next") || rawIcon.contains("forward") -> "⏭"
            rawIcon.contains("prev") || rawIcon.contains("back") || rawIcon.contains("rewind") -> "⏮"
            rawIcon.contains("battery") || rawIcon.contains("bolt") || rawIcon.contains("flash") -> "⚡"
            rawIcon.contains("alarm") || rawIcon.contains("clock") || rawIcon.contains("time") -> "◷"
            rawIcon.contains("music") || rawIcon.contains("note") || rawIcon.contains("head") -> "♪"
            rawIcon.contains("sun") || rawIcon.contains("day") || rawIcon.contains("clear") -> "☀"
            rawIcon.contains("cloud") || rawIcon.contains("rain") || rawIcon.contains("weather") -> "☁"
            rawIcon.contains("moon") || rawIcon.contains("night") -> "☾"
            rawIcon.contains("calendar") || rawIcon.contains("date") || rawIcon.contains("event") -> "▦"
            rawIcon.contains("search") -> "⌕"
            rawIcon.contains("heart") || rawIcon.contains("fav") -> "♥"
            rawIcon.contains("star") -> "★"
            else -> "●"
        }

        val sz = (resolvePropNum(mod, "icon_size", globals) ?: 36f).coerceIn(12f, 200f)
        val (kx, ky) = resolveAnchorOffset(mod, parentBox, sz, sz, globals)
        val rect = KwgtRect(kx, ky, sz, sz)

        val s = state.scale
        val color = resolveColor(resolvePropStr(mod, "paint_color", globals), globals, "#FFFFFFFF")
        val shadow = parseFxShadow(mod, s, globals)
        val rotation = resolveRotation(mod, globals)

        state.layers.add(
            TextLayer(
                x = kx * s,
                y = ky * s,
                width = sz * s,
                height = sz * s,
                text = glyph,
                fontSize = (sz * s * 0.78f).coerceIn(8f, 120f),
                fontWeight = "medium",
                color = color,
                align = "center",
                verticalAlign = "center",
                maxLines = 1,
                alpha = alpha,
                rotation = rotation,
                shadow = shadow
            )
        )
        return rect
    }

    private fun convertSeries(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        alpha: Float,
        state: ConversionState
    ): KwgtRect? {
        val seriesType = resolvePropStr(mod, "series_type", globals)?.uppercase(Locale.US).orEmpty()
        val textToken = when {
            seriesType.contains("DAY") || seriesType.contains("WEEK") -> "{{day_short}}  {{day_num}}  {{month_short}}"
            seriesType.contains("BAT") -> "{{battery}}%"
            seriesType.contains("HOUR") || seriesType.contains("MIN") -> "{{time:HH:mm}}"
            else -> "{{date:EEE, MMM d}}"
        }
        val kFontSize = (resolvePropNum(mod, "text_size", globals) ?: 20f).coerceIn(10f, 120f)
        val kw = (parentBox.w * 0.85f).coerceAtLeast(80f)
        val kh = kFontSize * 1.45f
        val (kx, ky) = resolveAnchorOffset(mod, parentBox, kw, kh, globals)
        val rect = KwgtRect(kx, ky, kw, kh)

        val s = state.scale
        val color = resolveColor(resolvePropStr(mod, "paint_color", globals), globals, "#FFFFFFFF")

        state.layers.add(
            TextLayer(
                x = kx * s,
                y = ky * s,
                width = kw * s,
                height = kh * s,
                text = textToken,
                fontSize = (kFontSize * s).coerceIn(8f, 96f),
                fontWeight = "medium",
                color = color,
                align = "center",
                verticalAlign = "center",
                maxLines = 1,
                alpha = alpha
            )
        )
        return rect
    }

    private fun resolveDynamicDigitBitmapTemplate(
        rawFormula: String,
        globals: Map<String, String>,
        bundleRoot: File
    ): Pair<String, String?>? {
        if (!rawFormula.contains("df(", ignoreCase = true)) return null
        val lower = rawFormula.lowercase(Locale.US)
        val isMin = lower.contains("df(mm") || lower.contains("df(m")
        val isSec = lower.contains("df(ss") || lower.contains("df(s")
        val isHour = lower.contains("df(hh") || lower.contains("df(h")
        if (!isHour && !isMin && !isSec) return null

        val isSecondDigit = Regex(",\\s*1\\s*,\\s*1").containsMatchIn(lower)
        val digitToken = when {
            isMin -> if (isSecondDigit) "{{min_d2}}" else "{{min_d1}}"
            isSec -> if (isSecondDigit) "{{sec_d2}}" else "{{sec_d1}}"
            else -> if (isSecondDigit) "{{hour_d2}}" else "{{hour_d1}}"
        }

        // Probe digit "0" global or filename to discover the exact bitmap path pattern (e.g. bitmaps/d0.png -> bitmaps/d{{hour_d1}}.png)
        val gvZero = Regex("gv\\(\\s*([a-zA-Z0-9_]*0)\\s*\\)", RegexOption.IGNORE_CASE).find(rawFormula)?.groupValues?.getOrNull(1)
        val zeroRawRef = gvZero?.let { globals[it.lowercase(Locale.US)] }
            ?: Regex("([a-zA-Z0-9_./:-]*0\\.(?:png|webp|jpg|jpeg))", RegexOption.IGNORE_CASE)
                .find(rawFormula)?.groupValues?.getOrNull(1)
            ?: return null

        val resolvedZero = resolveBundledAssetPath(bundleRoot, zeroRawRef, "bitmaps") ?: return null
        val lastZeroIdx = resolvedZero.lastIndexOf('0')
        if (lastZeroIdx < 0) return null
        val template = resolvedZero.substring(0, lastZeroIdx) + digitToken + resolvedZero.substring(lastZeroIdx + 1)
        return template to resolvedZero
    }

    private fun resolveNaturalBitmapHeight(
        mod: JsonObject,
        width: Float,
        globals: Map<String, String>,
        bundleRoot: File
    ): Float? {
        val rawSrc = (resolvePropStr(mod, "bitmap_bitmap", globals)
            ?: resolvePropStr(mod, "bitmap_uri", globals)).orEmpty().trim()
        val refPath = resolveDynamicDigitBitmapTemplate(rawSrc, globals, bundleRoot)?.second
            ?: resolveBundledAssetPath(bundleRoot, rawSrc, "bitmaps")
            ?: resolveBundledAssetPath(bundleRoot, mod.str("bitmap_bitmap").orEmpty(), "bitmaps")
            ?: return null
        val file = File(bundleRoot, refPath)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        return width * (opts.outHeight.toFloat() / opts.outWidth.toFloat())
    }

    private fun convertBitmap(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        alpha: Float,
        state: ConversionState
    ): KwgtRect? {
        val rawSrc = (resolvePropStr(mod, "bitmap_bitmap", globals)
            ?: resolvePropStr(mod, "bitmap_uri", globals)).orEmpty().trim()
        val isMediaArt = rawSrc.contains("mi(cover)", ignoreCase = true)
        val dynamicDigit = if (!isMediaArt) {
            resolveDynamicDigitBitmapTemplate(rawSrc, globals, state.bundleRoot)
        } else {
            null
        }

        val resolvedSrc = when {
            isMediaArt -> "{{media_art}}"
            dynamicDigit != null -> dynamicDigit.first
            else -> resolveBundledAssetPath(state.bundleRoot, rawSrc, "bitmaps")
                ?: resolveBundledAssetPath(state.bundleRoot, mod.str("bitmap_bitmap").orEmpty(), "bitmaps")
        }

        if (resolvedSrc == null) {
            state.skippedModules++
            return null
        }
        if (!isMediaArt) {
            state.usedImages.add(dynamicDigit?.second ?: resolvedSrc)
        }

        val kw = (resolvePropNum(mod, "bitmap_width", globals) ?: 100f).coerceAtLeast(8f)
        val explicitH = resolvePropNum(mod, "bitmap_height", globals)
        val kh = (explicitH ?: resolveNaturalBitmapHeight(mod, kw, globals, state.bundleRoot) ?: kw).coerceAtLeast(8f)
        val (kx, ky) = resolveAnchorOffset(mod, parentBox, kw, kh, globals)
        val rect = KwgtRect(kx, ky, kw, kh)

        val s = state.scale
        val bmpAlpha = ((resolvePropNum(mod, "bitmap_alpha", globals) ?: 100f) / 100f).coerceIn(0f, 1f)
        val cornerR = ((resolvePropNum(mod, "bitmap_corners", globals) ?: 0f) * s).coerceAtLeast(0f)
        val tintRaw = resolvePropStr(mod, "bitmap_color", globals)
        val filterRaw = resolvePropStr(mod, "bitmap_filter", globals)?.uppercase(Locale.US).orEmpty()
        val tint = if (filterRaw == "COLORIZE" && !tintRaw.isNullOrBlank()) {
            resolveColor(tintRaw, globals, "#FFFFFFFF")
        } else {
            null
        }
        val rotation = resolveRotation(mod, globals)

        state.layers.add(
            ImageLayer(
                x = kx * s,
                y = ky * s,
                width = kw * s,
                height = kh * s,
                src = resolvedSrc,
                fallbackSrc = dynamicDigit?.second,
                scaleType = if (dynamicDigit != null || explicitH == null) "fit" else "crop",
                cornerRadius = cornerR,
                alpha = (alpha * bmpAlpha).coerceIn(0f, 1f),
                tint = tint,
                rotation = rotation
            )
        )
        return rect
    }

    private fun convertProgress(
        mod: JsonObject,
        parentBox: KwgtRect,
        globals: Map<String, String>,
        alpha: Float,
        state: ConversionState
    ): KwgtRect? {
        val style = resolvePropStr(mod, "progress_style", globals)?.uppercase(Locale.US) ?: "LINEAR"
        val mode = resolvePropStr(mod, "progress_progress", globals)?.uppercase(Locale.US) ?: "BATTERY"
        val progressToken = when {
            mode.contains("BAT") -> "{{battery_pct}}"
            mode.contains("MUS") || mode.contains("MEDIA") -> "{{media_pct}}"
            mode.contains("MONTH") -> "{{month_pct}}"
            mode.contains("YEAR") -> "{{year_pct}}"
            mode.contains("RAM") || mode.contains("MEM") -> "{{ram_pct}}"
            else -> "{{day_pct}}"
        }

        val kw = (resolvePropNum(mod, "progress_size", globals) ?: 160f).coerceAtLeast(16f)
        val isCircular = style == "CIRCULAR"
        val kh = if (isCircular) kw else (resolvePropNum(mod, "progress_height", globals) ?: 10f).coerceAtLeast(4f)
        val (kx, ky) = resolveAnchorOffset(mod, parentBox, kw, kh, globals)
        val rect = KwgtRect(kx, ky, kw, kh)

        val s = state.scale
        val fgColor = resolveColor(resolvePropStr(mod, "color_fgcolor", globals), globals, "#FF30D158")
        val bgColor = resolveColor(resolvePropStr(mod, "color_bgcolor", globals), globals, "#30FFFFFF")
        val strokeW = ((resolvePropNum(mod, "progress_stroke", globals) ?: 10f) * s).coerceAtLeast(2f)

        state.layers.add(
            ShapeLayer(
                shape = if (isCircular) "arc" else "bar",
                x = kx * s,
                y = ky * s,
                width = kw * s,
                height = kh * s,
                fillColor = if (isCircular) null else fgColor,
                strokeColor = if (isCircular) fgColor else null,
                trackColor = bgColor,
                strokeWidth = if (isCircular) strokeW else 0f,
                progressToken = progressToken,
                alpha = alpha
            )
        )
        return rect
    }

    private fun extractTouchZones(
        mod: JsonObject,
        rect: KwgtRect,
        globals: Map<String, String>,
        state: ConversionState
    ) {
        val events = mod["internal_events"] as? JsonArray ?: return
        for (ev in events) {
            val evObj = ev as? JsonObject ?: continue
            val actionName = evObj.str("action")?.uppercase(Locale.US).orEmpty()
            val mappedAction: TouchAction? = when (actionName) {
                "MUSIC_CONTROLS" -> {
                    when (evObj.str("music_action")?.uppercase(Locale.US).orEmpty()) {
                        "NEXT" -> MediaNextAction
                        "PREVIOUS", "PREV" -> MediaPrevAction
                        "OPEN_PLAYER" -> OpenMediaAppAction
                        else -> MediaPlayPauseAction
                    }
                }

                "LAUNCH_APP" -> {
                    val pkg = extractPackageFromKustomIntent(
                        resolveGlobals(evObj.str("intent") ?: evObj.str("app").orEmpty(), globals)
                    )
                    if (!pkg.isNullOrBlank()) LaunchAppAction(pkg) else null
                }

                "OPEN_LINK" -> {
                    val url = resolveGlobals(evObj.str("url").orEmpty(), globals).trim()
                    if (url.startsWith("http://") || url.startsWith("https://")) OpenUriAction(url) else null
                }

                "KUSTOM_ACTION" -> RefreshAction
                else -> null
            }

            if (mappedAction != null) {
                val s = state.scale
                state.touchZones.add(
                    TouchZone(
                        id = "kwgt_tz_${state.touchSeq++}",
                        x = (rect.x * s).coerceIn(0f, state.canvasW),
                        y = (rect.y * s).coerceIn(0f, state.canvasH),
                        width = (rect.w * s).coerceAtLeast(24f),
                        height = (rect.h * s).coerceAtLeast(24f),
                        action = mappedAction
                    )
                )
            }
        }
    }

    private fun extractPackageFromKustomIntent(raw: String): String? {
        if (raw.isBlank()) return null
        val trimmed = raw.trim()
        val pkgRegex = Regex("package=([a-zA-Z0-9_.]+)")
        pkgRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        val compRegex = Regex("component=([a-zA-Z0-9_.]+)/")
        compRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        if (trimmed.matches(Regex("[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+"))) return trimmed
        return null
    }

    private fun resolveAnchorOffset(
        mod: JsonObject,
        parentBox: KwgtRect,
        childW: Float,
        childH: Float,
        globals: Map<String, String>
    ): Pair<Float, Float> {
        val anchor = resolvePropStr(mod, "position_anchor", globals)?.uppercase(Locale.US) ?: "CENTER"
        val offX = resolvePropNum(mod, "position_offset_x", globals) ?: 0f
        val offY = resolvePropNum(mod, "position_offset_y", globals) ?: 0f

        val x = when {
            anchor.endsWith("LEFT") -> parentBox.x + offX
            anchor.endsWith("RIGHT") -> parentBox.x + parentBox.w - childW - offX
            else -> parentBox.x + (parentBox.w - childW) * 0.5f + offX
        }
        val y = when {
            anchor.startsWith("TOP") -> parentBox.y + offY
            anchor.startsWith("BOTTOM") -> parentBox.y + parentBox.h - childH - offY
            else -> parentBox.y + (parentBox.h - childH) * 0.5f + offY
        }
        return x to y
    }

    private fun resolveRotation(mod: JsonObject, globals: Map<String, String>): String? {
        val mode = resolvePropStr(mod, "position_rotate_mode", globals)?.uppercase(Locale.US).orEmpty()
        return when {
            mode.contains("HOUR") -> "{{hour_angle}}"
            mode.contains("MIN") -> "{{minute_angle}}"
            mode.contains("SEC") -> "{{second_angle}}"
            mode == "MANUAL" -> {
                val deg = resolvePropNum(mod, "position_rotate_offset", globals) ?: 0f
                if (deg != 0f) deg.toString() else null
            }
            else -> null
        }
    }

    private fun parseFxGradient(
        mod: JsonObject,
        primaryColor: String,
        globals: Map<String, String>
    ): GradientSpec? {
        val fx = resolvePropStr(mod, "fx_gradient", globals)?.uppercase(Locale.US) ?: return null
        if (fx == "NONE" || fx.isBlank()) return null
        val secondColor = resolveColor(resolvePropStr(mod, "fx_gradient_color", globals), globals, primaryColor)
        return when (fx) {
            "RADIAL" -> GradientSpec(type = "radial", angle = 0f, colors = listOf(primaryColor, secondColor))
            "HORIZONTAL" -> GradientSpec(type = "linear", angle = 0f, colors = listOf(primaryColor, secondColor))
            else -> GradientSpec(type = "linear", angle = 90f, colors = listOf(primaryColor, secondColor))
        }
    }

    private fun parseFxShadow(
        mod: JsonObject,
        scale: Float,
        globals: Map<String, String>
    ): ShadowSpec? {
        val fx = resolvePropStr(mod, "fx_shadow", globals)?.uppercase(Locale.US) ?: return null
        if (fx == "NONE" || fx.isBlank()) return null
        val radius = ((resolvePropNum(mod, "fx_shadow_blur", globals) ?: 8f) * scale).coerceIn(1f, 24f)
        val dist = ((resolvePropNum(mod, "fx_shadow_distance", globals) ?: 4f) * scale).coerceIn(0f, 24f)
        val dirDeg = resolvePropNum(mod, "fx_shadow_direction", globals) ?: 90f
        val rad = Math.toRadians(dirDeg.toDouble())
        val dx = (cos(rad) * dist).toFloat()
        val dy = (sin(rad) * dist).toFloat()
        val color = resolveColor(resolvePropStr(mod, "fx_shadow_color", globals), globals, "#66000000")
        return ShadowSpec(radius = radius, dx = dx, dy = dy, color = color)
    }

    private data class FormulaResult(
        val text: String,
        val forceUppercase: Boolean = false
    )

    private fun convertFormulaExpression(raw: String, globals: Map<String, String>): FormulaResult {
        val working = resolveGlobals(raw, globals)
        var forceUpper = false

        val replaced = dollarExprRegex.replace(working) { match ->
            val inner = match.groupValues[1].trim()
            val mapped = translateCompoundFormula(inner)
            if (mapped.forceUppercase) forceUpper = true
            mapped.text
        }

        val cleaned = replaced.replace("  ", " ").trim()
        return FormulaResult(cleaned, forceUpper)
    }

    private fun translateCompoundFormula(expr: String): FormulaResult {
        val parts = splitTopLevelPlus(expr)
        if (parts.size <= 1) return translateSingleFormula(expr)
        var upper = false
        val sb = StringBuilder()
        for (part in parts) {
            val trimmed = part.trim()
            if ((trimmed.startsWith("\"") && trimmed.endsWith("\"")) ||
                (trimmed.startsWith("'") && trimmed.endsWith("'"))
            ) {
                if (trimmed.length >= 2) sb.append(trimmed.substring(1, trimmed.length - 1))
            } else {
                val res = translateSingleFormula(trimmed)
                if (res.forceUppercase) upper = true
                sb.append(res.text)
            }
        }
        return FormulaResult(sb.toString(), upper)
    }

    private fun translateSingleFormula(expr: String): FormulaResult {
        val trimmed = expr.trim()
        val lower = trimmed.lowercase(Locale.US)

        if (lower.startsWith("tc(") && trimmed.endsWith(")")) {
            val args = splitTopLevelArgs(trimmed.substring(3, trimmed.length - 1))
            val mode = args.getOrNull(0)?.trim()?.lowercase(Locale.US).orEmpty()
            val body = args.getOrNull(1)?.trim()?.trim('"', '\'').orEmpty()
            val innerRes = translateCompoundFormula(body)
            return FormulaResult(
                text = innerRes.text,
                forceUppercase = innerRes.forceUppercase || mode == "up"
            )
        }

        if (lower.startsWith("if(") && trimmed.endsWith(")")) {
            val args = splitTopLevelArgs(trimmed.substring(3, trimmed.length - 1))
            val cond = args.getOrNull(0)?.lowercase(Locale.US).orEmpty()
            if (cond.contains("mi(state)") && cond.contains("playing")) {
                return FormulaResult("{{media_play_icon}}")
            }
            val trueBranch = args.getOrNull(1)?.trim()?.trim('"', '\'').orEmpty()
            val falseBranch = args.getOrNull(2)?.trim()?.trim('"', '\'').orEmpty()
            val chosen = trueBranch.ifBlank { falseBranch }
            return translateCompoundFormula(chosen)
        }

        if (lower.startsWith("df(") && trimmed.endsWith(")")) {
            val args = splitTopLevelArgs(trimmed.substring(3, trimmed.length - 1))
            val rawPattern = args.getOrNull(0)?.trim()?.trim('"', '\'').orEmpty()
            if (rawPattern.isBlank()) return FormulaResult("{{time:HH:mm}}")
            val sanitized = rawPattern.replace("'", "")
            val isTimePattern = sanitized.any { it in charArrayOf('H', 'h', 'm', 's', 'a') }
            val tokenKey = if (isTimePattern) "time" else "date"
            return FormulaResult("{{$tokenKey:$sanitized}}")
        }

        if (lower.startsWith("bi(") && trimmed.endsWith(")")) {
            val arg = trimmed.substring(3, trimmed.length - 1).trim().lowercase(Locale.US)
            val mapped = when {
                arg.startsWith("level") -> "{{battery}}"
                arg.startsWith("status") -> "{{battery_state}}"
                arg.startsWith("temp") -> "{{battery_temp}}"
                arg.startsWith("charging") -> "{{charging_symbol}}"
                else -> "{{battery}}"
            }
            return FormulaResult(mapped)
        }

        if (lower.startsWith("mi(") && trimmed.endsWith(")")) {
            val arg = trimmed.substring(3, trimmed.length - 1).trim().lowercase(Locale.US)
            val mapped = when {
                arg.startsWith("title") -> "{{media_title}}"
                arg.startsWith("artist") -> "{{media_artist}}"
                arg.startsWith("album") -> "{{media_album}}"
                arg.startsWith("state") -> "{{media_state}}"
                arg.startsWith("percent") -> "{{media_pct}}"
                arg.startsWith("pos") -> "{{media_pos}}"
                arg.startsWith("len") -> "{{media_dur}}"
                arg.startsWith("cover") -> "{{media_art}}"
                else -> ""
            }
            return FormulaResult(mapped)
        }

        if (lower.startsWith("rm(") && trimmed.endsWith(")")) {
            val arg = trimmed.substring(3, trimmed.length - 1).trim().lowercase(Locale.US)
            val mapped = when {
                arg.contains("mused") || arg.contains("mem") -> "{{ram_used}}"
                arg.contains("fsfree") || arg.contains("free") -> "{{storage_free}}"
                else -> "{{ram_used}}"
            }
            return FormulaResult(mapped)
        }

        if (lower.startsWith("si(") && trimmed.endsWith(")")) {
            val arg = trimmed.substring(3, trimmed.length - 1).trim().lowercase(Locale.US)
            val mapped = when {
                arg.startsWith("alarmt") -> "{{next_alarm_time}}"
                arg.startsWith("alarm") -> "{{next_alarm}}"
                else -> ""
            }
            return FormulaResult(mapped)
        }

        // Graceful placeholders for weather/location/calendar/notifications so layers stay editable
        if (lower.startsWith("wi(") && trimmed.endsWith(")")) {
            val arg = trimmed.substring(3, trimmed.length - 1).trim().lowercase(Locale.US)
            val mapped = when {
                arg.startsWith("temp") || arg.startsWith("flike") -> "24°"
                arg.startsWith("cond") -> "Clear"
                arg.startsWith("hum") -> "60%"
                else -> "—"
            }
            return FormulaResult(mapped)
        }

        if (lower.startsWith("li(") && trimmed.endsWith(")")) {
            return FormulaResult("Local")
        }

        if (lower.startsWith("ci(") && trimmed.endsWith(")")) {
            return FormulaResult("{{date:EEE, MMM d}}")
        }

        val looksLikeFunc = Regex("^[a-z]{2,4}\\(.*\\)$", RegexOption.IGNORE_CASE).matches(trimmed)
        return FormulaResult(if (looksLikeFunc) "" else trimmed.trim('"', '\''))
    }

    private fun splitTopLevelPlus(input: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var depth = 0
        var inQuotes = false
        var quoteChar = '"'
        for (ch in input) {
            if (inQuotes) {
                sb.append(ch)
                if (ch == quoteChar) inQuotes = false
            } else {
                when (ch) {
                    '"', '\'' -> {
                        inQuotes = true
                        quoteChar = ch
                        sb.append(ch)
                    }
                    '(' -> {
                        depth++
                        sb.append(ch)
                    }
                    ')' -> {
                        depth = max(0, depth - 1)
                        sb.append(ch)
                    }
                    '+' -> {
                        if (depth == 0) {
                            result.add(sb.toString())
                            sb.setLength(0)
                        } else {
                            sb.append(ch)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
        }
        if (sb.isNotEmpty()) result.add(sb.toString())
        return result
    }

    private fun splitTopLevelArgs(input: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var depth = 0
        var inQuotes = false
        var quoteChar = '"'
        for (ch in input) {
            if (inQuotes) {
                sb.append(ch)
                if (ch == quoteChar) inQuotes = false
            } else {
                when (ch) {
                    '"', '\'' -> {
                        inQuotes = true
                        quoteChar = ch
                        sb.append(ch)
                    }
                    '(' -> {
                        depth++
                        sb.append(ch)
                    }
                    ')' -> {
                        depth = max(0, depth - 1)
                        sb.append(ch)
                    }
                    ',' -> {
                        if (depth == 0) {
                            result.add(sb.toString())
                            sb.setLength(0)
                        } else {
                            sb.append(ch)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
        }
        if (sb.isNotEmpty()) result.add(sb.toString())
        return result
    }

    private fun parseGlobals(container: JsonObject?): Map<String, String> {
        if (container == null) return emptyMap()
        val out = mutableMapOf<String, String>()
        for (keyName in listOf("globals_list", "globals")) {
            val globalsObj = container[keyName] as? JsonObject ?: continue
            for ((key, value) in globalsObj) {
                when (value) {
                    is JsonObject -> {
                        val rawVal = (value["value"] as? JsonPrimitive)?.contentOrNull ?: continue
                        out[key.lowercase(Locale.US)] = rawVal
                    }
                    is JsonPrimitive -> {
                        val rawVal = value.contentOrNull ?: continue
                        out[key.lowercase(Locale.US)] = rawVal
                    }
                    else -> Unit
                }
            }
        }
        return out
    }

    private fun resolveGlobals(input: String, globals: Map<String, String>): String {
        if (globals.isEmpty() || !input.contains("gv(", ignoreCase = true)) return input
        var current = input
        repeat(3) {
            val next = gvRegex.replace(current) { match ->
                val key = match.groupValues[1].trim().lowercase(Locale.US)
                globals[key] ?: match.value
            }
            if (next == current) return current
            current = next
        }
        return current
    }

    private fun resolvePropStr(
        mod: JsonObject,
        key: String,
        globals: Map<String, String>
    ): String? {
        val formulas = mod["internal_formulas"] as? JsonObject
        val formulaVal = formulas.str(key)
        if (!formulaVal.isNullOrBlank()) {
            return resolveGlobals(formulaVal, globals)
        }

        val linkedGlobals = mod["internal_globals"] as? JsonObject
        val linkedName = linkedGlobals.str(key)
        if (!linkedName.isNullOrBlank()) {
            val mapped = globals[linkedName.trim().lowercase(Locale.US)]
            if (!mapped.isNullOrBlank()) return resolveGlobals(mapped, globals)
        }

        val direct = mod.str(key) ?: return null
        return resolveGlobals(direct, globals)
    }

    private fun resolvePropNum(
        mod: JsonObject,
        key: String,
        globals: Map<String, String>
    ): Float? {
        val linkedGlobals = mod["internal_globals"] as? JsonObject
        val linkedName = linkedGlobals.str(key)
        if (!linkedName.isNullOrBlank()) {
            val mapped = globals[linkedName.trim().lowercase(Locale.US)]
            mapped?.trim()?.toFloatOrNull()?.let { return it }
        }
        val direct = mod[key]
        resolveNum(direct, globals)?.let { return it }
        val formulaVal = (mod["internal_formulas"] as? JsonObject).str(key)
        if (!formulaVal.isNullOrBlank()) {
            resolveGlobals(formulaVal, globals).trim().toFloatOrNull()?.let { return it }
        }
        return null
    }

    private fun resolveModuleAlpha(mod: JsonObject, globals: Map<String, String>): Float {
        val formulas = mod["internal_formulas"] as? JsonObject
        if (formulas?.containsKey("config_alpha") == true || formulas?.containsKey("paint_alpha") == true) {
            return 1f
        }
        val raw = resolvePropNum(mod, "config_alpha", globals)
            ?: resolvePropNum(mod, "paint_alpha", globals)
            ?: 100f
        return (raw / 100f).coerceIn(0f, 1f)
    }

    private fun resolveColor(raw: String?, globals: Map<String, String>, fallback: String): String {
        if (raw.isNullOrBlank()) return fallback
        val resolved = resolveGlobals(raw.trim(), globals).trim()

        val ceMatch = ceAlphaRegex.find(resolved)
        if (ceMatch != null) {
            val baseHex = normalizeColorHex(ceMatch.groupValues[1].trim())
            val alphaPct = ceMatch.groupValues[2].toFloatOrNull()?.coerceIn(0f, 100f) ?: 100f
            if (baseHex != null) {
                val rgb = baseHex.removePrefix("#").takeLast(6)
                val alphaByte = ((alphaPct / 100f) * 255f).roundToInt().coerceIn(0, 255)
                return String.format(Locale.US, "#%02X%s", alphaByte, rgb)
            }
        }

        return normalizeColorHex(resolved) ?: fallback
    }

    private fun normalizeColorHex(raw: String): String? {
        val clean = raw.trim().trim('"', '\'').removePrefix("#")
        return when (clean.length) {
            8 -> if (clean.all { isHexChar(it) }) "#${clean.uppercase(Locale.US)}" else null
            6 -> if (clean.all { isHexChar(it) }) "#FF${clean.uppercase(Locale.US)}" else null
            3 -> if (clean.all { isHexChar(it) }) {
                val r = clean[0]
                val g = clean[1]
                val b = clean[2]
                "#FF$r$r$g$g$b$b".uppercase(Locale.US)
            } else null
            else -> null
        }
    }

    private fun isHexChar(ch: Char): Boolean =
        ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'

    private fun copyNestedAssetsToRoot(sourceDir: File, bundleRoot: File) {
        if (sourceDir.canonicalFile == bundleRoot.canonicalFile) return
        for (subName in listOf("fonts", "bitmaps")) {
            val srcSub = File(sourceDir, subName)
            if (!srcSub.exists() || !srcSub.isDirectory) continue
            val dstSub = File(bundleRoot, subName)
            if (!dstSub.exists()) dstSub.mkdirs()
            srcSub.listFiles()?.forEach { file ->
                if (file.isFile) {
                    val target = File(dstSub, file.name)
                    if (!target.exists()) {
                        runCatching { file.copyTo(target, overwrite = false) }
                    }
                }
            }
        }
    }

    private fun resolveBundledAssetPath(
        bundleRoot: File,
        rawRef: String,
        preferredSubdir: String
    ): String? {
        if (rawRef.isBlank()) return null
        val cleaned = rawRef
            .replace("kfile://org.kustom.provider/", "", ignoreCase = true)
            .replace("kfile://", "", ignoreCase = true)
            .trimStart('/')

        val direct = File(bundleRoot, cleaned)
        if (direct.exists() && direct.isFile) {
            return direct.relativeTo(bundleRoot).path.replace('\\', '/')
        }

        val fileName = cleaned.substringAfterLast('/')
        if (fileName.isBlank()) return null

        val subdirCandidate = File(File(bundleRoot, preferredSubdir), fileName)
        if (subdirCandidate.exists() && subdirCandidate.isFile) {
            return subdirCandidate.relativeTo(bundleRoot).path.replace('\\', '/')
        }

        val found = bundleRoot.walkTopDown()
            .maxDepth(3)
            .firstOrNull { it.isFile && it.name.equals(fileName, ignoreCase = true) }
        return found?.relativeTo(bundleRoot)?.path?.replace('\\', '/')
    }

    private fun inferFontWeight(fontRef: String): String {
        val lower = fontRef.lowercase(Locale.US)
        return when {
            lower.contains("bold") || lower.contains("black") || lower.contains("heavy") -> "bold"
            lower.contains("medium") || lower.contains("semibold") -> "medium"
            lower.contains("thin") || lower.contains("light") -> "light"
            lower.contains("mono") || lower.contains("code") -> "mono"
            else -> "normal"
        }
    }

    private fun resolveNum(elem: JsonElement?, globals: Map<String, String>): Float? {
        val prim = elem as? JsonPrimitive ?: return null
        prim.floatOrNull?.let { return it }
        val text = prim.contentOrNull ?: return null
        val resolved = resolveGlobals(text, globals).trim()
        return resolved.toFloatOrNull()
    }

    private fun JsonObject?.str(key: String): String? =
        (this?.get(key) as? JsonPrimitive)?.contentOrNull

    private fun JsonObject?.num(key: String): Float? =
        (this?.get(key) as? JsonPrimitive)?.floatOrNull

    private fun JsonObject?.int(key: String): Int? =
        (this?.get(key) as? JsonPrimitive)?.intOrNull

    private fun JsonObject?.bool(key: String): Boolean? =
        (this?.get(key) as? JsonPrimitive)?.booleanOrNull
}
