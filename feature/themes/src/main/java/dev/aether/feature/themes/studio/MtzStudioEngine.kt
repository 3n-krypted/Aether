package dev.aether.feature.themes.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import dev.aether.feature.themes.model.ThemePackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.StringReader
import java.util.Locale
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

data class MtzMetadata(
    val title: String = "Untitled Pack",
    val author: String = "Aether Studio",
    val designer: String = "Aether Studio",
    val version: String = "1.0",
    val uiVersion: String = "17",
    val miuiAdapterVersion: String = "3.3",
    val rawOriginalXml: String? = null
)

data class MtzTransformConfig(
    val enabled: Boolean = true,
    val scalePercent: Int = 60,
    val monochromeGlyph: Boolean = true,
    val glyphColorHex: String = "#FFF2F4F4",
    val rawOriginalXml: String? = null,
    val isModified: Boolean = false
)

data class MtzModuleItem(
    val key: String,
    val displayName: String,
    val isNestedZip: Boolean,
    val isFolderPrefix: Boolean,
    val sizeBytes: Long,
    val included: Boolean = true,
    val externalSourceMtzPath: String? = null,
    val externalSourceTitle: String? = null,
    val badgeLabel: String? = null,
    val subtitleOverride: String? = null
)

data class MtzIconEntry(
    val entryPath: String,
    val packageKey: String,
    val sizeBytes: Long = 0L,
    val overrideFilePath: String? = null,
    val deleted: Boolean = false,
    val isNew: Boolean = false,
    val relatedActivityPaths: List<String> = emptyList(),
    val updateRelatedActivities: Boolean = true,
    val hasAnimatedConflict: Boolean = false,
    val removeAnimatedConflict: Boolean = false,
    val animation: IconAnimEdit? = null
)

data class MtzBundledWallpaperEntry(
    val id: String = UUID.randomUUID().toString(),
    val archiveEntryPath: String? = null,
    val fileName: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val overrideFilePath: String? = null,
    val deleted: Boolean = false,
    val isNew: Boolean = false,
    val sourceMtzPath: String? = null
)

data class AttachableWidgetOption(
    val id: String,
    val name: String,
    val subtitle: String
)

enum class FolderBgMode(val label: String) {
    ORIGINAL("Original"),
    TRANSPARENT("Transparent"),
    NATIVE("System")
}

data class MtzStudioWorkspace(
    val sourceTheme: ThemePackage?,
    val workDir: File,
    val sourceIconsZipFile: File?,
    val drawableDir: String,
    val metadata: MtzMetadata,
    val transformConfig: MtzTransformConfig,
    val modules: List<MtzModuleItem>,
    val icons: List<MtzIconEntry>,
    val iconPatternFilePath: String?,
    val iconPatternModified: Boolean,
    val folderBgFilePath: String?,
    val folderBgModified: Boolean,
    val folderBgMode: FolderBgMode = FolderBgMode.ORIGINAL,
    val folderBgOriginalFilePath: String? = null,
    val initialFolderBgMode: FolderBgMode = FolderBgMode.ORIGINAL,
    val initialFolderBgFilePath: String? = null,
    val previewFilePath: String?,
    val previewModified: Boolean,
    val previewCleared: Boolean,
    val homeWallpaperFilePath: String?,
    val homeWallpaperModified: Boolean,
    val homeWallpaperCleared: Boolean,
    val lockWallpaperFilePath: String?,
    val lockWallpaperModified: Boolean,
    val lockWallpaperCleared: Boolean,
    val animatedPackages: Set<String>,
    val attachedWidgetArchives: List<Pair<String, String>> = emptyList(),
    val existingAnimFolders: Map<String, String> = emptyMap(),
    val animModified: Boolean = false,
    val bundledWallpapers: List<MtzBundledWallpaperEntry> = emptyList(),
    val bundledWallpapersModified: Boolean = false
)

object MtzIconThumbCache {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)?.takeUnless { it.isRecycled }

    fun put(key: String, bmp: Bitmap) {
        cache.put(key, bmp)
    }

    fun clear() {
        cache.evictAll()
    }
}

object MtzStudioEngine {

    private const val MAX_ENTRIES = 12_000
    private const val MAX_XML_BYTES = 256 * 1024
    private const val MAX_ICON_ENTRY_BYTES = 16L * 1024L * 1024L
    private const val DEFAULT_DRAWABLE_DIR = "res/drawable-xxhdpi"
    const val MAX_WALLPAPER_VIDEO_BYTES = 50L * 1024L * 1024L
    const val MAX_WALLPAPER_IMAGE_BYTES = 20L * 1024L * 1024L
    const val MAX_WALLPAPER_TOTAL_BYTES = 150L * 1024L * 1024L
    val WALLPAPER_VIDEO_EXTS = setOf("mp4", "webm", "mov", "mkv")
    val WALLPAPER_IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp")
    val WALLPAPER_ALLOWED_EXTS = WALLPAPER_VIDEO_EXTS + WALLPAPER_IMAGE_EXTS
    private val WALLPAPER_JUNK_NAMES = setOf(".ds_store", "__macosx", "thumbs.db", "desktop.ini")

    private val iconsZipLock = Any()
    private var cachedIconsZipPath: String? = null
    private var cachedIconsZipStamp: Long = -1L
    private var cachedIconsZip: ZipFile? = null

    fun releaseZip(file: File? = null) {
        synchronized(iconsZipLock) {
            if (file == null || cachedIconsZipPath == file.absolutePath) {
                runCatching { cachedIconsZip?.close() }
                cachedIconsZip = null
                cachedIconsZipPath = null
                cachedIconsZipStamp = -1L
            }
        }
    }

    private fun <T> withCachedIconsZip(file: File, block: (ZipFile) -> T): T {
        synchronized(iconsZipLock) {
            val path = file.absolutePath
            val stamp = file.lastModified()
            val existing = cachedIconsZip
            val zip = if (existing != null && cachedIconsZipPath == path && cachedIconsZipStamp == stamp) {
                existing
            } else {
                runCatching { existing?.close() }
                ZipFile(file).also {
                    cachedIconsZip = it
                    cachedIconsZipPath = path
                    cachedIconsZipStamp = stamp
                }
            }
            return block(zip)
        }
    }

    private fun readEntryBytesLimited(zip: ZipFile, entry: ZipEntry, maxBytes: Long = MAX_ICON_ENTRY_BYTES): ByteArray? {
        if (entry.size > maxBytes) return null
        return zip.getInputStream(entry).use { input ->
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) return null
                baos.write(buf, 0, n)
            }
            baos.toByteArray()
        }
    }

    // Matched to Material Mono icon_pattern.png (avg err 0.68 px @ 512px) and
    // icon_folder.png (avg err 0.95 px @ 900px) using Apple G2 continuous-curvature corners.
    const val ICON_SQUIRCLE_RADIUS_RATIO = 0.265f
    const val ICON_SQUIRCLE_SMOOTHING = 0.75f
    const val FOLDER_SQUIRCLE_RADIUS_RATIO = 0.145f
    const val FOLDER_SQUIRCLE_SMOOTHING = 0.75f

    private val FOLDER_ASSET_NAMES = listOf(
        "icon_folder.png",
        "icon_folder_light.png",
        "folder_bg_grid_four_reserved.png",
        "folder_bg_grid_four_light_reserved.png"
    )

    private val SPECIAL_ICON_PREFIXES = listOf("icon_", "folder_bg_")

    private val MODULE_DISPLAY_NAMES = mapOf(
        "icons" to "Icons",
        "lockscreen" to "Lockscreen",
        "com.android.systemui" to "SystemUI (Status Bar)",
        "miui.systemui.plugin" to "Control Center (HyperOS)",
        "com.miui.home" to "Home Launcher",
        "framework-res" to "Android Framework",
        "framework-miui-res" to "MIUI / HyperOS Framework",
        "com.android.settings" to "Settings",
        "com.android.contacts" to "Contacts & Dialer",
        "com.android.mms" to "Messages",
        "com.miui.notification" to "Notifications",
        "com.miui.securitycenter" to "Security",
        "com.miui.gallery" to "Gallery",
        "com.miui.aod" to "Always-On Display",
        "com.miui.personalassistant" to "App Vault",
        "wallpaper" to "Wallpapers",
        "fonts" to "Fonts",
        "boots" to "Boot Animation",
        "aether_widgets" to "Aether Widgets",
        "aether_wallpapers" to "Aether Wallpapers",
        "clock_2x4" to "Clock Widget 2×4",
        "clock_1x2" to "Clock Widget 1×2",
        "clock_2x2" to "Clock Widget 2×2"
    )

    suspend fun createBlankWorkspace(workDir: File): MtzStudioWorkspace = withContext(Dispatchers.IO) {
        workDir.mkdirs()
        MtzStudioWorkspace(
            sourceTheme = null,
            workDir = workDir,
            sourceIconsZipFile = null,
            drawableDir = DEFAULT_DRAWABLE_DIR,
            metadata = MtzMetadata(
                title = "My Icon Pack",
                author = "Aether Studio",
                designer = "Aether Studio",
                version = "1.0",
                uiVersion = "17",
                miuiAdapterVersion = "3.3",
                rawOriginalXml = null
            ),
            transformConfig = MtzTransformConfig(
                enabled = true,
                scalePercent = 60,
                monochromeGlyph = true,
                glyphColorHex = "#FFF2F4F4",
                rawOriginalXml = null,
                isModified = true
            ),
            modules = listOf(
                MtzModuleItem(
                    key = "icons",
                    displayName = "Icons",
                    isNestedZip = true,
                    isFolderPrefix = false,
                    sizeBytes = 0L,
                    included = true
                )
            ),
            icons = emptyList(),
            iconPatternFilePath = null,
            iconPatternModified = false,
            folderBgFilePath = null,
            folderBgModified = false,
            folderBgMode = FolderBgMode.NATIVE,
            folderBgOriginalFilePath = null,
            initialFolderBgMode = FolderBgMode.NATIVE,
            initialFolderBgFilePath = null,
            previewFilePath = null,
            previewModified = false,
            previewCleared = false,
            homeWallpaperFilePath = null,
            homeWallpaperModified = false,
            homeWallpaperCleared = false,
            lockWallpaperFilePath = null,
            lockWallpaperModified = false,
            lockWallpaperCleared = false,
            animatedPackages = emptySet()
        )
    }

    suspend fun loadWorkspace(theme: ThemePackage, workDir: File): Result<MtzStudioWorkspace> = withContext(Dispatchers.IO) {
        runCatching {
            val mtzFile = File(theme.filePath)
            require(mtzFile.isFile) { "Theme .mtz file not found on disk" }
            workDir.mkdirs()

            var rawDescXml: String? = null
            var previewFilePath: String? = null
            var homeWpFilePath: String? = null
            var lockWpFilePath: String? = null
            var sourceIconsZipFile: File? = null

            val moduleBuckets = linkedMapOf<String, MutableList<ZipEntry>>()
            val nestedZipKeys = hashSetOf<String>()

            ZipFile(mtzFile).use { zip ->
                val entries = zip.entries().asSequence().take(MAX_ENTRIES + 1).toList()
                require(entries.size <= MAX_ENTRIES) { "Archive exceeds safe entry limit" }

                var bestPreviewEntry: ZipEntry? = null
                var homeWpEntry: ZipEntry? = null
                var lockWpEntry: ZipEntry? = null

                for (entry in entries) {
                    if (entry.isDirectory) continue
                    val norm = normalizeSafePath(entry.name) ?: continue
                    val lower = norm.lowercase(Locale.US)

                    when {
                        lower == "description.xml" -> {
                            rawDescXml = readEntryLimitedUtf8(zip, entry, MAX_XML_BYTES)
                        }
                        lower.startsWith("preview/") -> {
                            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) {
                                if (bestPreviewEntry == null || lower.contains("launcher")) {
                                    bestPreviewEntry = entry
                                }
                            }
                        }
                        lower.startsWith("wallpaper/") -> {
                            moduleBuckets.getOrPut("wallpaper") { mutableListOf() }.add(entry)
                            if (lower.contains("lock")) {
                                lockWpEntry = entry
                            } else if (homeWpEntry == null || lower.contains("default_wallpaper")) {
                                homeWpEntry = entry
                            }
                        }
                        lower.startsWith("aether_widgets/") -> {
                            moduleBuckets.getOrPut("aether_widgets") { mutableListOf() }.add(entry)
                        }
                        lower.startsWith("aether_wallpapers/") -> {
                            moduleBuckets.getOrPut("aether_wallpapers") { mutableListOf() }.add(entry)
                        }
                        else -> {
                            val top = norm.substringBefore('/')
                            if (top.isNotBlank()) {
                                moduleBuckets.getOrPut(top) { mutableListOf() }.add(entry)
                                if (!norm.contains('/')) {
                                    if (hasZipMagic(zip, entry)) {
                                        nestedZipKeys.add(top)
                                    }
                                }
                            }
                        }
                    }
                }

                if (bestPreviewEntry != null) {
                    val out = File(workDir, "orig_preview.jpg")
                    copyEntryToFile(zip, bestPreviewEntry, out)
                    previewFilePath = out.absolutePath
                }
                if (homeWpEntry != null) {
                    val out = File(workDir, "orig_home_wp.jpg")
                    copyEntryToFile(zip, homeWpEntry, out)
                    homeWpFilePath = out.absolutePath
                }
                if (lockWpEntry != null) {
                    val out = File(workDir, "orig_lock_wp.jpg")
                    copyEntryToFile(zip, lockWpEntry, out)
                    lockWpFilePath = out.absolutePath
                }

                val iconsEntry = zip.getEntry("icons")
                if (iconsEntry != null && !iconsEntry.isDirectory && hasZipMagic(zip, iconsEntry)) {
                    val extractedIconsZip = File(workDir, "source_icons.zip")
                    copyEntryToFile(zip, iconsEntry, extractedIconsZip)
                    sourceIconsZipFile = extractedIconsZip
                }
            }

            val metadata = parseMetadata(rawDescXml, theme)

            val modules = moduleBuckets.map { (key, list) ->
                val isSingleFile = list.size == 1 && !normalizeSafePath(list[0].name).orEmpty().contains('/')
                val isZip = key in nestedZipKeys
                val totalBytes = list.sumOf { it.size.coerceAtLeast(0L) }
                val isAetherWidgets = key.equals("aether_widgets", ignoreCase = true)
                val isAetherWallpapers = key.equals("aether_wallpapers", ignoreCase = true)
                val widgetCount = if (isAetherWidgets) countBundledTopLevelItems(list, "aether_widgets/") else 0
                val wallpaperCount = if (isAetherWallpapers) countBundledWallpapers(list) else 0
                val widgetLabel = if (widgetCount == 1) "1 widget" else "$widgetCount widgets"
                val wallpaperLabel = if (wallpaperCount == 1) "1 wallpaper" else "$wallpaperCount wallpapers"
                MtzModuleItem(
                    key = key,
                    displayName = displayNameForModule(key),
                    isNestedZip = isZip,
                    isFolderPrefix = !isSingleFile,
                    sizeBytes = totalBytes,
                    included = true,
                    badgeLabel = if (isAetherWidgets || isAetherWallpapers) "AETHER" else null,
                    subtitleOverride = when {
                        isAetherWidgets -> {
                            val sizePart = formatBytes(totalBytes)
                            if (widgetCount > 0) "$widgetLabel · $sizePart · Aether only" else "$sizePart · Aether only"
                        }
                        isAetherWallpapers -> {
                            val sizePart = formatBytes(totalBytes)
                            if (wallpaperCount > 0) "$wallpaperLabel · $sizePart · Aether only" else "$sizePart · Aether only"
                        }
                        else -> null
                    }
                )
            }

            var drawableDir = DEFAULT_DRAWABLE_DIR
            var transformConfig = MtzTransformConfig(enabled = false)
            var iconPatternPath: String? = null
            var folderBgPath: String? = null
            val animatedPackages = hashSetOf<String>()
            val existingAnimFolders = linkedMapOf<String, String>()
            val existingAnimLayers = hashSetOf<String>()
            val appIconEntries = mutableListOf<Pair<String, Long>>()

            if (sourceIconsZipFile != null && sourceIconsZipFile.isFile) {
                ZipFile(sourceIconsZipFile).use { izip ->
                    val iEntries = izip.entries().asSequence().take(MAX_ENTRIES + 1).toList()
                    require(iEntries.size <= MAX_ENTRIES) { "Icons module exceeds safe entry limit" }

                    val dirCounts = mutableMapOf<String, Int>()
                    var iconPatternEntry: ZipEntry? = null
                    var folderEntry: ZipEntry? = null

                    for (entry in iEntries) {
                        if (entry.isDirectory) continue
                        val norm = normalizeSafePath(entry.name) ?: continue
                        val lower = norm.lowercase(Locale.US)

                        when {
                            lower == "transform_config.xml" -> {
                                val xml = readEntryLimitedUtf8(izip, entry, MAX_XML_BYTES)
                                transformConfig = parseTransformConfig(xml)
                            }
                            lower.startsWith("layer_animating_icons/") || lower.startsWith("fancy_icons/") -> {
                                val parts = norm.split('/')
                                if (parts.size >= 2 && parts[1].isNotBlank()) {
                                    val folder = parts[0]
                                    val pkg = parts[1]
                                    animatedPackages.add(pkg)
                                    if (pkg !in existingAnimFolders || folder.equals("fancy_icons", ignoreCase = true)) {
                                        existingAnimFolders[pkg] = folder
                                    }
                                    if (parts.size >= 3 && parts[2].equals("2.png", ignoreCase = true)) {
                                        existingAnimLayers.add(pkg)
                                    }
                                }
                            }
                            lower.startsWith("res/drawable") && lower.endsWith(".png") -> {
                                val dir = norm.substringBeforeLast('/')
                                val fileName = norm.substringAfterLast('/')
                                val fileLower = fileName.lowercase(Locale.US)
                                dirCounts[dir] = (dirCounts[dir] ?: 0) + 1

                                when {
                                    fileLower == "icon_pattern.png" -> iconPatternEntry = entry
                                    fileLower in FOLDER_ASSET_NAMES -> {
                                        if (folderEntry == null || fileLower == "icon_folder.png") {
                                            folderEntry = entry
                                        }
                                    }
                                    isSpecialIconAsset(fileLower) -> Unit
                                    else -> {
                                        appIconEntries.add(norm to entry.size.coerceAtLeast(0L))
                                    }
                                }
                            }
                        }
                    }

                    drawableDir = dirCounts.maxByOrNull { it.value }?.key ?: DEFAULT_DRAWABLE_DIR

                    if (iconPatternEntry != null) {
                        val out = File(workDir, "orig_icon_pattern.png")
                        copyEntryToFile(izip, iconPatternEntry, out)
                        iconPatternPath = out.absolutePath
                    }
                    if (folderEntry != null) {
                        val out = File(workDir, "orig_folder_bg.png")
                        copyEntryToFile(izip, folderEntry, out)
                        folderBgPath = out.absolutePath
                    }
                }
            }

            val allPathsByPkg = appIconEntries.map { it.first }
            val icons = appIconEntries
                .map { (path, size) ->
                    val fileName = path.substringAfterLast('/')
                    val pkgKey = if (fileName.endsWith(".png", ignoreCase = true)) {
                        fileName.dropLast(4)
                    } else {
                        fileName
                    }
                    val related = allPathsByPkg.filter { other ->
                        other != path && other.substringAfterLast('/').startsWith("$pkgKey.")
                    }
                    val srcAnimDir = existingAnimFolders[pkgKey]
                    MtzIconEntry(
                        entryPath = path,
                        packageKey = pkgKey,
                        sizeBytes = size,
                        relatedActivityPaths = related,
                        hasAnimatedConflict = pkgKey in animatedPackages,
                        removeAnimatedConflict = pkgKey in animatedPackages,
                        animation = if (srcAnimDir != null) {
                            IconAnimEdit(
                                state = IconAnimState.EXISTING,
                                preset = BuiltInIconAnimPresets.DEFAULT,
                                layered = pkgKey in existingAnimLayers,
                                sourcePackageDir = srcAnimDir
                            )
                        } else null
                    )
                }
                .sortedBy { it.packageKey.lowercase(Locale.US) }

            val initialFolderBgMode = when {
                folderBgPath == null -> FolderBgMode.NATIVE
                isTransparentPng(folderBgPath) -> FolderBgMode.TRANSPARENT
                else -> FolderBgMode.ORIGINAL
            }
            val initialFolderBgOriginal = if (initialFolderBgMode == FolderBgMode.ORIGINAL) folderBgPath else null

            val bundledWallpapers = loadBundledWallpapersFromMtz(mtzFile)

            MtzStudioWorkspace(
                sourceTheme = theme,
                workDir = workDir,
                sourceIconsZipFile = sourceIconsZipFile,
                drawableDir = drawableDir,
                metadata = metadata,
                transformConfig = transformConfig,
                modules = modules,
                icons = icons,
                iconPatternFilePath = iconPatternPath,
                iconPatternModified = false,
                folderBgFilePath = folderBgPath,
                folderBgModified = false,
                folderBgMode = initialFolderBgMode,
                folderBgOriginalFilePath = initialFolderBgOriginal,
                initialFolderBgMode = initialFolderBgMode,
                initialFolderBgFilePath = folderBgPath,
                previewFilePath = previewFilePath,
                previewModified = false,
                previewCleared = false,
                homeWallpaperFilePath = homeWpFilePath,
                homeWallpaperModified = false,
                homeWallpaperCleared = false,
                lockWallpaperFilePath = lockWpFilePath,
                lockWallpaperModified = false,
                lockWallpaperCleared = false,
                animatedPackages = animatedPackages,
                existingAnimFolders = existingAnimFolders,
                animModified = false,
                bundledWallpapers = bundledWallpapers,
                bundledWallpapersModified = false
            )
        }
    }

    suspend fun inspectExternalModules(theme: ThemePackage): List<MtzModuleItem> = withContext(Dispatchers.IO) {
        val file = File(theme.filePath)
        if (!file.isFile) return@withContext emptyList()
        runCatching {
            val buckets = linkedMapOf<String, MutableList<ZipEntry>>()
            val nestedZipKeys = hashSetOf<String>()
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().take(MAX_ENTRIES).toList()
                for (entry in entries) {
                    if (entry.isDirectory) continue
                    val norm = normalizeSafePath(entry.name) ?: continue
                    val lower = norm.lowercase(Locale.US)
                    if (lower == "description.xml" || lower.startsWith("preview/")) continue
                    val top = norm.substringBefore('/')
                    if (top.isNotBlank()) {
                        buckets.getOrPut(top) { mutableListOf() }.add(entry)
                        if (!norm.contains('/') && hasZipMagic(zip, entry)) {
                            nestedZipKeys.add(top)
                        }
                    }
                }
            }
            buckets.map { (key, list) ->
                val isSingleFile = list.size == 1 && !normalizeSafePath(list[0].name).orEmpty().contains('/')
                val isAetherWidgets = key.equals("aether_widgets", ignoreCase = true)
                val isAetherWallpapers = key.equals("aether_wallpapers", ignoreCase = true)
                val totalBytes = list.sumOf { it.size.coerceAtLeast(0L) }
                val widgetCount = if (isAetherWidgets) countBundledTopLevelItems(list, "aether_widgets/") else 0
                val wallpaperCount = if (isAetherWallpapers) countBundledWallpapers(list) else 0
                val widgetLabel = if (widgetCount == 1) "1 widget" else "$widgetCount widgets"
                val wallpaperLabel = if (wallpaperCount == 1) "1 wallpaper" else "$wallpaperCount wallpapers"
                MtzModuleItem(
                    key = key,
                    displayName = displayNameForModule(key),
                    isNestedZip = key in nestedZipKeys,
                    isFolderPrefix = !isSingleFile,
                    sizeBytes = totalBytes,
                    included = true,
                    externalSourceMtzPath = file.absolutePath,
                    externalSourceTitle = theme.title,
                    badgeLabel = if (isAetherWidgets || isAetherWallpapers) "AETHER" else null,
                    subtitleOverride = when {
                        isAetherWidgets -> {
                            val sizePart = formatBytes(totalBytes)
                            val countPart = if (widgetCount > 0) "$widgetLabel · " else ""
                            "${countPart}${sizePart} · from ${theme.title} · Aether only"
                        }
                        isAetherWallpapers -> {
                            val sizePart = formatBytes(totalBytes)
                            val countPart = if (wallpaperCount > 0) "$wallpaperLabel · " else ""
                            "${countPart}${sizePart} · from ${theme.title} · Aether only"
                        }
                        else -> null
                    }
                )
            }
        }.getOrDefault(emptyList())
    }

    fun peekIconThumb(sourceIconsZipFile: File?, icon: MtzIconEntry): Bitmap? =
        MtzIconThumbCache.get(
            icon.overrideFilePath?.let { "ovr:$it" }
                ?: "${sourceIconsZipFile?.absolutePath}:${icon.entryPath}"
        )

    fun peekDiskThumb(filePath: String?, maxDimPx: Int): Bitmap? {
        if (filePath.isNullOrBlank()) return null
        val file = File(filePath)
        return MtzIconThumbCache.get("disk:${file.absolutePath}:${file.lastModified()}:$maxDimPx")
    }

    suspend fun loadIconThumb(
        sourceIconsZipFile: File?,
        icon: MtzIconEntry,
        maxDimPx: Int = 144
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = icon.overrideFilePath?.let { "ovr:$it" }
            ?: "${sourceIconsZipFile?.absolutePath}:${icon.entryPath}"
        MtzIconThumbCache.get(cacheKey)?.let { return@withContext it }

        val bmp = if (!icon.overrideFilePath.isNullOrBlank()) {
            decodeFileDownsampled(File(icon.overrideFilePath), maxDimPx)
        } else if (sourceIconsZipFile != null && sourceIconsZipFile.isFile) {
            runCatching {
                withCachedIconsZip(sourceIconsZipFile) { zip ->
                    val entry = zip.getEntry(icon.entryPath) ?: return@withCachedIconsZip null
                    val bytes = readEntryBytesLimited(zip, entry) ?: return@withCachedIconsZip null
                    decodeBytesDownsampled(bytes, maxDimPx)
                }
            }.getOrNull()
        } else {
            null
        }

        if (bmp != null) {
            MtzIconThumbCache.put(cacheKey, bmp)
        }
        bmp
    }

    suspend fun loadDiskThumb(filePath: String?, maxDimPx: Int = 256): Bitmap? = withContext(Dispatchers.IO) {
        if (filePath.isNullOrBlank()) return@withContext null
        val file = File(filePath)
        if (!file.isFile) return@withContext null
        val cacheKey = "disk:${file.absolutePath}:${file.lastModified()}:$maxDimPx"
        MtzIconThumbCache.get(cacheKey)?.let { return@withContext it }
        decodeFileDownsampled(file, maxDimPx)?.also { MtzIconThumbCache.put(cacheKey, it) }
    }

    suspend fun loadExistingAnimManifest(
        sourceIconsZipFile: File?,
        packageKey: String,
        sourceDir: String? = null
    ): String? = withContext(Dispatchers.IO) {
        if (!isSafePathSegment(packageKey)) return@withContext null
        if (sourceIconsZipFile == null || !sourceIconsZipFile.isFile) return@withContext null
        val dirs = listOfNotNull(sourceDir?.takeIf { isSafePathSegment(it) }, "fancy_icons", "layer_animating_icons").distinct()
        runCatching {
            withCachedIconsZip(sourceIconsZipFile) { zip ->
                for (dir in dirs) {
                    val entry = zip.getEntry("$dir/$packageKey/manifest.xml") ?: continue
                    return@withCachedIconsZip readEntryLimitedUtf8(zip, entry, MAX_XML_BYTES)
                }
                null
            }
        }.getOrNull()
    }

    private fun animLayerCacheKey(
        sourceIconsZipFile: File?,
        packageKey: String,
        layerFileName: String,
        overridePath: String?,
        sourceDir: String?,
        maxDimPx: Int
    ): String {
        if (!overridePath.isNullOrBlank()) {
            val file = File(overridePath)
            return "layer_ovr:${file.absolutePath}:${file.lastModified()}:$maxDimPx"
        }
        return "layer:${sourceIconsZipFile?.absolutePath}:$packageKey:$layerFileName:${sourceDir.orEmpty()}:$maxDimPx"
    }

    fun peekAnimLayerThumb(
        sourceIconsZipFile: File?,
        packageKey: String,
        layerFileName: String,
        overridePath: String? = null,
        sourceDir: String? = null,
        maxDimPx: Int = 256
    ): Bitmap? = MtzIconThumbCache.get(
        animLayerCacheKey(sourceIconsZipFile, packageKey, layerFileName, overridePath, sourceDir, maxDimPx)
    )

    suspend fun loadAnimLayerThumb(
        sourceIconsZipFile: File?,
        packageKey: String,
        layerFileName: String,
        overridePath: String? = null,
        sourceDir: String? = null,
        maxDimPx: Int = 256
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = animLayerCacheKey(sourceIconsZipFile, packageKey, layerFileName, overridePath, sourceDir, maxDimPx)
        MtzIconThumbCache.get(cacheKey)?.let { return@withContext it }
        if (!overridePath.isNullOrBlank()) {
            return@withContext decodeFileDownsampled(File(overridePath), maxDimPx)?.also {
                MtzIconThumbCache.put(cacheKey, it)
            }
        }
        if (!isSafePathSegment(packageKey) || !isSafePathSegment(layerFileName)) return@withContext null
        if (sourceIconsZipFile == null || !sourceIconsZipFile.isFile) return@withContext null
        val dirs = listOfNotNull(sourceDir?.takeIf { isSafePathSegment(it) }, "fancy_icons", "layer_animating_icons").distinct()
        runCatching {
            withCachedIconsZip(sourceIconsZipFile) { zip ->
                for (dir in dirs) {
                    val entry = zip.getEntry("$dir/$packageKey/$layerFileName") ?: continue
                    val bytes = readEntryBytesLimited(zip, entry) ?: return@withCachedIconsZip null
                    return@withCachedIconsZip decodeBytesDownsampled(bytes, maxDimPx)?.also {
                        MtzIconThumbCache.put(cacheKey, it)
                    }
                }
                null
            }
        }.getOrNull()
    }

    fun copyIconEntryToStream(
        sourceIconsZipFile: File?,
        icon: MtzIconEntry,
        output: OutputStream
    ) {
        if (!icon.overrideFilePath.isNullOrBlank()) {
            val file = File(icon.overrideFilePath)
            require(file.isFile && file.length() > 0L) { "Override PNG not found" }
            FileInputStream(file).use { input ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
            return
        }
        if (sourceIconsZipFile != null && sourceIconsZipFile.isFile && icon.entryPath.isNotBlank()) {
            ZipFile(sourceIconsZipFile).use { zip ->
                val entry = zip.getEntry(icon.entryPath)
                    ?: error("Entry not found: ${icon.entryPath}")
                zip.getInputStream(entry).use { input ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            return
        }
        error("Icon PNG not found in workspace")
    }

    suspend fun prepareIconPng(
        context: Context,
        sourceUri: Uri,
        destFile: File,
        targetSizePx: Int = 512,
        applySquircleMask: Boolean = true,
        squircleRadiusRatio: Float = ICON_SQUIRCLE_RADIUS_RATIO,
        squircleSmoothing: Float = ICON_SQUIRCLE_SMOOTHING
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = decodeUriBitmap(context, sourceUri, targetSizePx * 2)
                ?: error("Could not decode selected image")
            try {
                val square = centerCropSquare(raw, targetSizePx)
                val outBmp = if (applySquircleMask) {
                    applyContinuousSquircleMask(
                        src = square,
                        radiusRatio = squircleRadiusRatio,
                        smoothing = squircleSmoothing
                    )
                } else {
                    square
                }
                try {
                    destFile.parentFile?.mkdirs()
                    FileOutputStream(destFile).use { fos ->
                        check(outBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                            "Failed to encode PNG"
                        }
                    }
                    destFile
                } finally {
                    if (outBmp !== square) outBmp.recycle()
                    square.recycle()
                }
            } finally {
                raw.recycle()
            }
        }
    }

    suspend fun prepareJpegAsset(
        context: Context,
        sourceUri: Uri,
        destFile: File,
        maxWidth: Int = 1220,
        maxHeight: Int = 2712
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = decodeUriBitmap(context, sourceUri, max(maxWidth, maxHeight))
                ?: error("Could not decode selected image")
            try {
                val scale = min(
                    1f,
                    min(maxWidth.toFloat() / raw.width.coerceAtLeast(1), maxHeight.toFloat() / raw.height.coerceAtLeast(1))
                )
                val finalBmp = if (scale < 0.995f) {
                    Bitmap.createScaledBitmap(
                        raw,
                        (raw.width * scale).roundToInt().coerceAtLeast(1),
                        (raw.height * scale).roundToInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    raw
                }
                try {
                    destFile.parentFile?.mkdirs()
                    FileOutputStream(destFile).use { fos ->
                        check(finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)) {
                            "Failed to encode JPEG"
                        }
                    }
                    destFile
                } finally {
                    if (finalBmp !== raw) finalBmp.recycle()
                }
            } finally {
                raw.recycle()
            }
        }
    }

    suspend fun buildMtzArchive(
        workspace: MtzStudioWorkspace,
        outputFile: File,
        onProgress: (String) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val tempOut = File(workspace.workDir, "build_${System.currentTimeMillis()}.mtz.tmp")
        val tempIconsZip = File(workspace.workDir, "rebuilt_icons_${System.currentTimeMillis()}.zip")
        val tempStreamFile = File(workspace.workDir, "entry_copy_${System.currentTimeMillis()}.bin")

        try {
            onProgress("Preparing description.xml…")
            val descXmlBytes = buildDescriptionXml(workspace.metadata).toByteArray(Charsets.UTF_8)
            val descFile = File(workspace.workDir, "description_out.xml").apply {
                writeBytes(descXmlBytes)
            }

            val iconsModule = workspace.modules.firstOrNull { it.key == "icons" }
            val includeIcons = iconsModule?.included == true
            val iconsImportedExternally = includeIcons && !iconsModule?.externalSourceMtzPath.isNullOrBlank()

            val iconsChanged = workspace.sourceTheme == null ||
                workspace.icons.any {
                    it.overrideFilePath != null ||
                        it.deleted ||
                        it.isNew ||
                        it.animation?.isModified == true
                } ||
                workspace.animModified ||
                workspace.iconPatternModified ||
                workspace.folderBgModified ||
                workspace.transformConfig.isModified

            val rebuiltIconsReady: File? = if (includeIcons && !iconsImportedExternally && iconsChanged) {
                onProgress("Packing icons module (STORED)…")
                buildIconsSubZip(workspace, tempIconsZip, tempStreamFile)
                tempIconsZip
            } else {
                null
            }

            onProgress("Building .mtz archive…")
            outputFile.parentFile?.mkdirs()
            val writtenNames = hashSetOf<String>()
            val sourceZipCache = mutableMapOf<String, ZipFile>()

            fun cachedZip(file: File): ZipFile {
                val key = file.canonicalPath
                return sourceZipCache.getOrPut(key) { ZipFile(file) }
            }

            try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempOut), 64 * 1024)).use { zos ->
                zos.putStoredFile("description.xml", descFile)
                writtenNames.add("description.xml")

                if (!workspace.previewCleared && !workspace.previewFilePath.isNullOrBlank()) {
                    val pFile = File(workspace.previewFilePath)
                    if (pFile.isFile) {
                        zos.putStoredFile("preview/preview_launcher_0.jpg", pFile)
                        writtenNames.add("preview/preview_launcher_0.jpg")
                    }
                } else if (!workspace.previewCleared && !workspace.previewModified && workspace.sourceTheme != null) {
                    val srcFile = File(workspace.sourceTheme.filePath)
                    if (srcFile.isFile) {
                        copyEntriesMatchingPrefix(cachedZip(srcFile), "preview/", zos, tempStreamFile, writtenNames)
                    }
                }

                val wallpaperMod = workspace.modules.firstOrNull { it.key == "wallpaper" }
                val includeWallpapers = (wallpaperMod == null || wallpaperMod.included)
                if (includeWallpapers) {
                    val wpExternal = wallpaperMod?.externalSourceMtzPath
                    if (!wpExternal.isNullOrBlank() && !workspace.homeWallpaperModified && !workspace.lockWallpaperModified) {
                        val extFile = File(wpExternal)
                        if (extFile.isFile) {
                            copyEntriesMatchingPrefix(cachedZip(extFile), "wallpaper/", zos, tempStreamFile, writtenNames)
                        }
                    } else {
                        if (!workspace.homeWallpaperCleared && !workspace.homeWallpaperFilePath.isNullOrBlank()) {
                            val hw = File(workspace.homeWallpaperFilePath)
                            if (hw.isFile) {
                                zos.putStoredFile("wallpaper/default_wallpaper.jpg", hw)
                                writtenNames.add("wallpaper/default_wallpaper.jpg")
                            }
                        }
                        if (!workspace.lockWallpaperCleared && !workspace.lockWallpaperFilePath.isNullOrBlank()) {
                            val lw = File(workspace.lockWallpaperFilePath)
                            if (lw.isFile) {
                                zos.putStoredFile("wallpaper/default_lock_wallpaper.jpg", lw)
                                writtenNames.add("wallpaper/default_lock_wallpaper.jpg")
                            }
                        }
                    }
                }

                if (includeIcons) {
                    when {
                        rebuiltIconsReady != null -> {
                            zos.putStoredFile("icons", rebuiltIconsReady)
                            writtenNames.add("icons")
                        }
                        iconsImportedExternally -> {
                            val extFile = File(iconsModule!!.externalSourceMtzPath!!)
                            if (extFile.isFile) {
                                copyModuleFromMtz(cachedZip(extFile), "icons", zos, tempStreamFile, writtenNames)
                            }
                        }
                        workspace.sourceTheme != null -> {
                            val srcFile = File(workspace.sourceTheme.filePath)
                            if (srcFile.isFile) {
                                copyModuleFromMtz(cachedZip(srcFile), "icons", zos, tempStreamFile, writtenNames)
                            }
                        }
                    }
                }

                val otherModules = workspace.modules.filter {
                    it.included &&
                        it.key != "icons" &&
                        it.key != "wallpaper" &&
                        !it.key.equals("aether_widgets", ignoreCase = true) &&
                        !it.key.equals("aether_wallpapers", ignoreCase = true)
                }
                for (mod in otherModules) {
                    onProgress("Copying ${mod.displayName}…")
                    val srcMtz = mod.externalSourceMtzPath?.let { File(it) }
                        ?: workspace.sourceTheme?.let { File(it.filePath) }
                        ?: continue
                    if (srcMtz.isFile) {
                        copyModuleFromMtz(cachedZip(srcMtz), mod.key, zos, tempStreamFile, writtenNames)
                    }
                }

                val widgetsMod = workspace.modules.firstOrNull { it.key.equals("aether_widgets", ignoreCase = true) }
                val shouldWriteWidgets = (widgetsMod?.included ?: true)
                if (shouldWriteWidgets) {
                    val srcMtz = widgetsMod?.externalSourceMtzPath?.let { File(it) }
                        ?: workspace.sourceTheme?.let { File(it.filePath) }
                    if (widgetsMod != null && srcMtz != null && srcMtz.isFile) {
                        onProgress("Copying Aether Widgets…")
                        copyBundledPrefixFromMtz(cachedZip(srcMtz), "aether_widgets/", zos, tempStreamFile, writtenNames)
                    }
                    if (workspace.attachedWidgetArchives.isNotEmpty()) {
                        onProgress("Bundling attached widgets…")
                        val writtenLower = writtenNames.mapTo(mutableSetOf()) { it.lowercase(Locale.US) }
                        for ((rawName, path) in workspace.attachedWidgetArchives) {
                            val file = File(path)
                            if (!file.isFile) continue
                            val safeName = rawName
                                .substringAfterLast('/')
                                .substringAfterLast('\\')
                                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                                .ifBlank { "widget.aether" }
                            val base = safeName.substringBeforeLast('.')
                            val ext = safeName.substringAfterLast('.', "aether")
                            var entryName = "aether_widgets/$safeName"
                            var suffix = 2
                            while (entryName.lowercase(Locale.US) in writtenLower) {
                                entryName = "aether_widgets/${base}_$suffix.$ext"
                                suffix++
                            }
                            zos.putStoredFile(entryName, file)
                            writtenNames.add(entryName)
                            writtenLower.add(entryName.lowercase(Locale.US))
                        }
                    }
                }

                val liveWallpapersMod = workspace.modules.firstOrNull { it.key.equals("aether_wallpapers", ignoreCase = true) }
                if (liveWallpapersMod?.included == true) {
                    if (workspace.bundledWallpapersModified) {
                        val activeWallpapers = workspace.bundledWallpapers.filterNot { it.deleted }
                        if (activeWallpapers.isNotEmpty()) {
                            onProgress("Bundling Aether Wallpapers…")
                            val writtenLower = writtenNames.mapTo(mutableSetOf()) { it.lowercase(Locale.US) }
                            for (wp in activeWallpapers) {
                                val safeName = sanitizeBundledWallpaperFileName(wp.fileName)
                                val entryName = deduplicateBundledWallpaperEntryName(safeName, writtenLower)
                                val ovrFile = wp.overrideFilePath?.let { File(it) }
                                if (ovrFile != null && ovrFile.isFile) {
                                    zos.putStoredFile(entryName, ovrFile)
                                    writtenNames.add(entryName)
                                    writtenLower.add(entryName.lowercase(Locale.US))
                                } else {
                                    val srcPath = wp.sourceMtzPath
                                        ?: liveWallpapersMod.externalSourceMtzPath
                                        ?: workspace.sourceTheme?.filePath
                                    val srcFile = srcPath?.let { File(it) }
                                    val arcPath = wp.archiveEntryPath
                                    if (srcFile != null && srcFile.isFile && !arcPath.isNullOrBlank()) {
                                        val entry = cachedZip(srcFile).getEntry(arcPath) ?: continue
                                        copyEntryToFile(cachedZip(srcFile), entry, tempStreamFile)
                                        zos.putStoredFile(entryName, tempStreamFile)
                                        writtenNames.add(entryName)
                                        writtenLower.add(entryName.lowercase(Locale.US))
                                    }
                                }
                            }
                        }
                    } else {
                        val srcMtz = liveWallpapersMod.externalSourceMtzPath?.let { File(it) }
                            ?: workspace.sourceTheme?.let { File(it.filePath) }
                        if (srcMtz != null && srcMtz.isFile) {
                            onProgress("Copying Aether Wallpapers…")
                            copyBundledPrefixFromMtz(cachedZip(srcMtz), "aether_wallpapers/", zos, tempStreamFile, writtenNames)
                        }
                    }
                }
            }
            } finally {
                sourceZipCache.values.forEach { runCatching { it.close() } }
            }

            onProgress("Verifying archive integrity…")
            ZipFile(tempOut).use { verifyZip ->
                val count = verifyZip.size()
                check(count > 0) { "Generated .mtz archive is empty" }
                check(verifyZip.getEntry("description.xml") != null) { "Missing description.xml in built .mtz" }
            }

            if (!tempOut.renameTo(outputFile)) {
                val backup = if (outputFile.exists()) File(outputFile.parentFile, "${outputFile.name}.bak") else null
                if (backup != null) {
                    if (backup.exists()) backup.delete()
                    outputFile.renameTo(backup)
                }
                try {
                    tempOut.copyTo(outputFile, overwrite = true)
                    tempOut.delete()
                    backup?.delete()
                } catch (t: Throwable) {
                    if (backup != null && !outputFile.exists() && backup.exists()) {
                        backup.renameTo(outputFile)
                    }
                    throw t
                }
            }

            Result.success(outputFile)
        } catch (t: Throwable) {
            runCatching { tempOut.delete() }
            Result.failure(t)
        } finally {
            runCatching { tempIconsZip.delete() }
            runCatching { tempStreamFile.delete() }
        }
    }

    private fun buildIconsSubZip(
        workspace: MtzStudioWorkspace,
        destZip: File,
        tempCopyFile: File
    ) {
        val drawableDir = workspace.drawableDir.trim('/')
        val deletedPaths = hashSetOf<String>()
        val replacedFiles = linkedMapOf<String, File>()
        val removedAnimatedPkgs = hashSetOf<String>()
        val editedAnimIcons = linkedMapOf<String, Pair<MtzIconEntry, IconAnimEdit>>()
        val rawXmlOnlyPkgs = linkedMapOf<String, Pair<MtzIconEntry, IconAnimEdit>>()

        for (icon in workspace.icons) {
            if (icon.deleted) {
                deletedPaths.add(icon.entryPath)
                if (icon.updateRelatedActivities) {
                    deletedPaths.addAll(icon.relatedActivityPaths)
                }
                if (icon.animation != null && icon.animation.state != IconAnimState.NONE) {
                    removedAnimatedPkgs.add(icon.packageKey)
                }
                continue
            }
            if (!icon.overrideFilePath.isNullOrBlank()) {
                val f = File(icon.overrideFilePath)
                if (f.isFile) {
                    replacedFiles[icon.entryPath] = f
                    if (icon.updateRelatedActivities) {
                        for (relPath in icon.relatedActivityPaths) {
                            replacedFiles[relPath] = f
                        }
                    }
                }
                if (icon.hasAnimatedConflict && icon.removeAnimatedConflict && icon.animation?.isModified != true) {
                    removedAnimatedPkgs.add(icon.packageKey)
                }
            }
            val anim = icon.animation
            if (anim != null) {
                when (anim.state) {
                    IconAnimState.REMOVED -> removedAnimatedPkgs.add(icon.packageKey)
                    IconAnimState.GENERATED -> {
                        removedAnimatedPkgs.add(icon.packageKey)
                        editedAnimIcons[icon.packageKey] = icon to anim
                    }
                    IconAnimState.RAW_XML -> {
                        if (anim.sourcePackageDir != null && anim.baseFilePath == null && anim.glyphFilePath == null) {
                            rawXmlOnlyPkgs[icon.packageKey] = icon to anim
                        } else {
                            removedAnimatedPkgs.add(icon.packageKey)
                            editedAnimIcons[icon.packageKey] = icon to anim
                        }
                    }
                    IconAnimState.EXISTING, IconAnimState.NONE -> Unit
                }
            }
        }

        if (workspace.iconPatternModified && !workspace.iconPatternFilePath.isNullOrBlank()) {
            val pf = File(workspace.iconPatternFilePath)
            if (pf.isFile) {
                replacedFiles["$drawableDir/icon_pattern.png"] = pf
            }
        }

        if (workspace.folderBgModified && workspace.folderBgMode != FolderBgMode.NATIVE && !workspace.folderBgFilePath.isNullOrBlank()) {
            val ff = File(workspace.folderBgFilePath)
            if (ff.isFile) {
                for (name in FOLDER_ASSET_NAMES) {
                    replacedFiles["$drawableDir/$name"] = ff
                }
            }
        }

        val written = hashSetOf<String>()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(destZip), 64 * 1024)).use { zos ->
            if (workspace.transformConfig.enabled) {
                val xmlStr = if (!workspace.transformConfig.isModified && !workspace.transformConfig.rawOriginalXml.isNullOrBlank()) {
                    workspace.transformConfig.rawOriginalXml
                } else {
                    buildTransformConfigXml(workspace.transformConfig)
                }
                val tf = File(workspace.workDir, "transform_out.xml").apply {
                    writeBytes(xmlStr.toByteArray(Charsets.UTF_8))
                }
                zos.putStoredFile("transform_config.xml", tf)
                written.add("transform_config.xml")
            }

            val srcIcons = workspace.sourceIconsZipFile
            if (srcIcons != null && srcIcons.isFile) {
                ZipFile(srcIcons).use { srcZip ->
                    val entries = srcZip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val norm = normalizeSafePath(entry.name) ?: continue
                        val lower = norm.lowercase(Locale.US)

                        if (lower == "transform_config.xml") continue
                        if (norm in deletedPaths) continue
                        if (norm in replacedFiles) continue
                        if (norm in written) continue

                        if (lower.startsWith("layer_animating_icons/") || lower.startsWith("fancy_icons/")) {
                            val parts = norm.split('/')
                            val pkgDir = parts.getOrNull(1)
                            val fileName = parts.getOrNull(2)
                            if (pkgDir != null && pkgDir in removedAnimatedPkgs) {
                                continue
                            }
                            if (pkgDir != null && pkgDir in rawXmlOnlyPkgs && fileName.equals("manifest.xml", ignoreCase = true)) {
                                continue
                            }
                        }

                        val replacingOrStrippingFolder = workspace.folderBgModified && (
                            workspace.folderBgMode == FolderBgMode.NATIVE ||
                                !workspace.folderBgFilePath.isNullOrBlank()
                            )
                        if (replacingOrStrippingFolder && lower.substringAfterLast('/') in FOLDER_ASSET_NAMES) {
                            continue
                        }

                        if (lower.startsWith("fancy_icons/") || lower.startsWith("layer_animating_icons/")) {
                            val outEntry = ZipEntry(norm).apply { method = ZipEntry.DEFLATED }
                            zos.putNextEntry(outEntry)
                            srcZip.getInputStream(entry).use { it.copyTo(zos, 64 * 1024) }
                            zos.closeEntry()
                        } else {
                            copyEntryToFile(srcZip, entry, tempCopyFile)
                            zos.putStoredFile(norm, tempCopyFile)
                        }
                        written.add(norm)
                    }
                }
            }

            for ((entryPath, file) in replacedFiles) {
                if (entryPath in written) continue
                zos.putStoredFile(entryPath, file)
                written.add(entryPath)
            }

            // RAW XML edits on existing multi-layer packages: keep all original PNG layers, swap manifest.xml only.
            for ((pkg, pair) in rawXmlOnlyPkgs) {
                val anim = pair.second
                val targetDir = anim.sourcePackageDir ?: "fancy_icons"
                val xml = anim.customManifestXml?.takeIf { it.isNotBlank() }
                    ?: MamlIconGenerator.generateManifest(anim.preset, anim.layered, anim.canvasSize)
                val arcname = "$targetDir/$pkg/manifest.xml"
                if (arcname !in written) {
                    zos.putDeflatedBytes(arcname, xml.toByteArray(Charsets.UTF_8))
                    written.add(arcname)
                }
            }

            // Generated or replaced animated icon bundles under fancy_icons/<pkg>/.
            if (editedAnimIcons.isNotEmpty()) {
                val srcZip = srcIcons?.takeIf { it.isFile }?.let { ZipFile(it) }
                try {
                    for ((pkg, pair) in editedAnimIcons) {
                        writeFancyIconBundle(
                            pkg = pkg,
                            icon = pair.first,
                            anim = pair.second,
                            srcZip = srcZip,
                            zos = zos,
                            written = written
                        )
                    }
                } finally {
                    srcZip?.close()
                }
            }
        }
    }

    private fun writeFancyIconBundle(
        pkg: String,
        icon: MtzIconEntry,
        anim: IconAnimEdit,
        srcZip: ZipFile?,
        zos: ZipOutputStream,
        written: MutableSet<String>
    ) {
        if (!isSafePathSegment(pkg)) return
        val size = anim.canvasSize.coerceIn(128, 1024)
        val prefix = "fancy_icons/$pkg"

        val baseOverrideBytes = anim.baseFilePath?.let { File(it).takeIf(File::isFile)?.readBytes() }
        val glyphOverrideBytes = anim.glyphFilePath?.let { File(it).takeIf(File::isFile)?.readBytes() }

        val srcDir = anim.sourcePackageDir?.takeIf { isSafePathSegment(it) }
        val existingBaseBytes = if (baseOverrideBytes == null && anim.layered && srcZip != null && srcDir != null) {
            srcZip.getEntry("$srcDir/$pkg/1.png")?.let { e -> readEntryBytesLimited(srcZip, e) }
        } else null
        val existingGlyphBytes = if (glyphOverrideBytes == null && anim.layered && srcZip != null && srcDir != null) {
            srcZip.getEntry("$srcDir/$pkg/2.png")?.let { e -> readEntryBytesLimited(srcZip, e) }
        } else null

        val finalBaseBytes = baseOverrideBytes ?: existingBaseBytes
        val finalGlyphBytes = glyphOverrideBytes ?: existingGlyphBytes
        val useLayered = anim.layered && finalBaseBytes != null && finalGlyphBytes != null

        val manifestXml = if (anim.state == IconAnimState.RAW_XML && !anim.customManifestXml.isNullOrBlank()) {
            anim.customManifestXml
        } else {
            MamlIconGenerator.generateManifest(anim.preset, layered = useLayered, canvasSize = size)
        }

        val manifestArc = "$prefix/manifest.xml"
        if (manifestArc !in written) {
            zos.putDeflatedBytes(manifestArc, manifestXml.toByteArray(Charsets.UTF_8))
            written.add(manifestArc)
        }

        if (useLayered && finalBaseBytes != null && finalGlyphBytes != null) {
            val baseDecoded = decodeSquareLayer(finalBaseBytes, size)
            val glyphDecoded = decodeSquareLayer(finalGlyphBytes, size)
            if (baseDecoded != null && glyphDecoded != null) {
                try {
                    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                    val quiet512 = try {
                        val canvas = Canvas(out)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                        canvas.drawBitmap(baseDecoded.bitmap, null, Rect(0, 0, size, size), paint)
                        canvas.drawBitmap(glyphDecoded.bitmap, null, Rect(0, 0, size, size), paint)
                        ByteArrayOutputStream().use { baos ->
                            out.compress(Bitmap.CompressFormat.PNG, 100, baos)
                            baos.toByteArray()
                        }
                    } finally {
                        out.recycle()
                    }
                    zos.putDeflatedBytes("$prefix/1.png", baseDecoded.pngBytes)
                    zos.putDeflatedBytes("$prefix/2.png", glyphDecoded.pngBytes)
                    zos.putDeflatedBytes("$prefix/quietImage.png", quiet512)
                    written.add("$prefix/1.png")
                    written.add("$prefix/2.png")
                    written.add("$prefix/quietImage.png")
                } finally {
                    baseDecoded.bitmap.recycle()
                    glyphDecoded.bitmap.recycle()
                }
            } else {
                baseDecoded?.bitmap?.recycle()
                glyphDecoded?.bitmap?.recycle()
                val base512 = ensureSquarePngBytes(finalBaseBytes, size)
                val glyph512 = ensureSquarePngBytes(finalGlyphBytes, size)
                val quiet512 = compositeLayeredPngBytes(base512, glyph512, size)
                zos.putDeflatedBytes("$prefix/1.png", base512)
                zos.putDeflatedBytes("$prefix/2.png", glyph512)
                zos.putDeflatedBytes("$prefix/quietImage.png", quiet512)
                written.add("$prefix/1.png")
                written.add("$prefix/2.png")
                written.add("$prefix/quietImage.png")
            }
        } else {
            val staticBytes = when {
                !icon.overrideFilePath.isNullOrBlank() -> File(icon.overrideFilePath).takeIf(File::isFile)?.readBytes()
                srcZip != null -> srcZip.getEntry(icon.entryPath)?.let { e ->
                    readEntryBytesLimited(srcZip, e)
                }
                else -> null
            } ?: return
            val scaled512 = ensureSquarePngBytes(staticBytes, size)
            zos.putDeflatedBytes("$prefix/1.png", scaled512)
            zos.putDeflatedBytes("$prefix/quietImage.png", scaled512)
            written.add("$prefix/1.png")
            written.add("$prefix/quietImage.png")
        }
    }

    private class DecodedLayer(val bitmap: Bitmap, val pngBytes: ByteArray)

    private fun decodeSquareLayer(rawBytes: ByteArray, size: Int): DecodedLayer? {
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes, 0, rawBytes.size,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        ) ?: return null
        if (decoded.width == size && decoded.height == size) {
            return DecodedLayer(decoded, rawBytes)
        }
        val square = centerCropSquare(decoded, size)
        if (square !== decoded) decoded.recycle()
        val pngBytes = ByteArrayOutputStream().use { out ->
            square.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        return DecodedLayer(square, pngBytes)
    }

    private fun ensureSquarePngBytes(rawBytes: ByteArray, size: Int): ByteArray {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
        if (opts.outWidth == size && opts.outHeight == size) return rawBytes
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes, 0, rawBytes.size,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        ) ?: return rawBytes
        val square = centerCropSquare(decoded, size)
        return try {
            ByteArrayOutputStream().use { out ->
                square.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
        } finally {
            if (square !== decoded) square.recycle()
            decoded.recycle()
        }
    }

    private fun compositeLayeredPngBytes(baseBytes: ByteArray, glyphBytes: ByteArray, size: Int): ByteArray {
        val base = BitmapFactory.decodeByteArray(baseBytes, 0, baseBytes.size) ?: return baseBytes
        val glyph = BitmapFactory.decodeByteArray(glyphBytes, 0, glyphBytes.size) ?: run {
            base.recycle()
            return baseBytes
        }
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(base, null, Rect(0, 0, size, size), paint)
            canvas.drawBitmap(glyph, null, Rect(0, 0, size, size), paint)
            ByteArrayOutputStream().use { baos ->
                out.compress(Bitmap.CompressFormat.PNG, 100, baos)
                baos.toByteArray()
            }
        } finally {
            out.recycle()
            glyph.recycle()
            base.recycle()
        }
    }

    private fun ZipOutputStream.putDeflatedBytes(entryName: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(entryName).apply { method = ZipEntry.DEFLATED })
        write(bytes)
        closeEntry()
    }

    private fun copyModuleFromMtz(
        zip: ZipFile,
        moduleKey: String,
        zos: ZipOutputStream,
        tempCopyFile: File,
        writtenNames: MutableSet<String>
    ) {
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory) continue
            val norm = normalizeSafePath(entry.name) ?: continue
            val top = norm.substringBefore('/')
            if (top != moduleKey) continue
            if (norm in writtenNames) continue

            val forceStored = entry.method == ZipEntry.STORED ||
                norm.lowercase(Locale.US).endsWith("bootanimation.zip") ||
                norm == "icons"

            if (forceStored) {
                copyEntryToFile(zip, entry, tempCopyFile)
                zos.putStoredFile(norm, tempCopyFile)
            } else {
                zos.putNextEntry(ZipEntry(norm).apply { method = ZipEntry.DEFLATED })
                zip.getInputStream(entry).use { input ->
                    input.copyTo(zos, 64 * 1024)
                }
                zos.closeEntry()
            }
            writtenNames.add(norm)
        }
    }

    private fun copyEntriesMatchingPrefix(
        zip: ZipFile,
        prefix: String,
        zos: ZipOutputStream,
        tempCopyFile: File,
        writtenNames: MutableSet<String>
    ) {
        val lowerPrefix = prefix.lowercase(Locale.US)
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory) continue
            val norm = normalizeSafePath(entry.name) ?: continue
            if (!norm.lowercase(Locale.US).startsWith(lowerPrefix)) continue
            if (norm in writtenNames) continue
            copyEntryToFile(zip, entry, tempCopyFile)
            zos.putStoredFile(norm, tempCopyFile)
            writtenNames.add(norm)
        }
    }

    private fun countBundledWallpapers(entries: List<ZipEntry>): Int {
        val allowed = setOf("mp4", "webm", "mov", "mkv", "png", "jpg", "jpeg", "webp")
        val junk = setOf(".ds_store", "__macosx", "thumbs.db", "desktop.ini")
        var count = 0
        for (entry in entries) {
            if (entry.isDirectory) continue
            val norm = normalizeSafePath(entry.name) ?: continue
            val lower = norm.lowercase(Locale.US)
            if (!lower.startsWith("aether_wallpapers/")) continue
            val rel = lower.substring("aether_wallpapers/".length).trimStart('/')
            if (rel.isEmpty()) continue
            val parts = rel.split('/').filter { it.isNotEmpty() }
            if (parts.any { it.startsWith("._") || it in junk }) continue
            val ext = rel.substringAfterLast('.', "")
            if (ext in allowed) count++
        }
        return count
    }

    private fun countBundledTopLevelItems(entries: List<ZipEntry>, prefix: String): Int {
        val lowerPrefix = prefix.lowercase(Locale.US)
        val topChildren = linkedSetOf<String>()
        for (entry in entries) {
            val norm = normalizeSafePath(entry.name) ?: continue
            val lower = norm.lowercase(Locale.US)
            if (!lower.startsWith(lowerPrefix)) continue
            val rel = norm.substring(lowerPrefix.length).trimStart('/')
            if (rel.isEmpty()) continue
            val child = rel.substringBefore('/')
            val childLower = child.lowercase(Locale.US)
            if (childLower.startsWith("._") || childLower == ".ds_store" || childLower == "__macosx") continue
            topChildren.add(child)
        }
        return topChildren.size
    }

    private fun copyBundledPrefixFromMtz(
        zip: ZipFile,
        prefix: String,
        zos: ZipOutputStream,
        tempCopyFile: File,
        writtenNames: MutableSet<String>
    ) {
        val lowerPrefix = prefix.lowercase(Locale.US)
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory) continue
            val norm = normalizeSafePath(entry.name) ?: continue
            if (!norm.lowercase(Locale.US).startsWith(lowerPrefix)) continue
            if (norm in writtenNames) continue
            if (entry.method == ZipEntry.STORED) {
                copyEntryToFile(zip, entry, tempCopyFile)
                zos.putStoredFile(norm, tempCopyFile)
            } else {
                zos.putNextEntry(ZipEntry(norm).apply { method = ZipEntry.DEFLATED })
                zip.getInputStream(entry).use { input ->
                    input.copyTo(zos, 64 * 1024)
                }
                zos.closeEntry()
            }
            writtenNames.add(norm)
        }
    }

    private fun ZipOutputStream.putStoredFile(entryName: String, file: File) {
        val crc = CRC32()
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                crc.update(buf, 0, n)
            }
        }
        val length = file.length()
        putNextEntry(ZipEntry(entryName).apply {
            method = ZipEntry.STORED
            size = length
            compressedSize = length
            this.crc = crc.value
        })
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                write(buf, 0, n)
            }
        }
        closeEntry()
    }

    private fun buildDescriptionXml(meta: MtzMetadata): String {
        val cleanTitle = escapeXml(meta.title.trim().ifBlank { "Untitled Pack" })
        val cleanAuthor = escapeXml(meta.author.trim().ifBlank { "Aether Studio" })
        val cleanDesigner = escapeXml(meta.designer.trim().ifBlank { meta.author.trim().ifBlank { "Aether Studio" } })
        val cleanVersion = escapeXml(meta.version.trim().ifBlank { "1.0" })
        val cleanUi = escapeXml(meta.uiVersion.trim().ifBlank { "17" })
        val cleanAdapter = escapeXml(meta.miuiAdapterVersion.trim().ifBlank { "3.3" })

        val original = meta.rawOriginalXml
        if (!original.isNullOrBlank() && original.contains("<MIUI-Theme", ignoreCase = true)) {
            var updated = original
            updated = upsertXmlTag(updated, "title", cleanTitle)
            updated = upsertXmlTag(updated, "designer", cleanDesigner)
            updated = upsertXmlTag(updated, "author", cleanAuthor)
            updated = upsertXmlTag(updated, "version", cleanVersion)
            updated = upsertXmlTag(updated, "uiVersion", cleanUi)
            updated = upsertXmlTag(updated, "miuiAdapterVersion", cleanAdapter)
            return updated.replace("\r\n", "\n")
        }

        return buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
            append("<MIUI-Theme>\n")
            append("\t<title>").append(cleanTitle).append("</title>\n")
            append("\t<designer>").append(cleanDesigner).append("</designer>\n")
            append("\t<author>").append(cleanAuthor).append("</author>\n")
            append("\t<version>").append(cleanVersion).append("</version>\n")
            append("\t<uiVersion>").append(cleanUi).append("</uiVersion>\n")
            append("\t<resourceType>theme</resourceType>\n")
            append("\t<miuiAdapterVersion>").append(cleanAdapter).append("</miuiAdapterVersion>\n")
            append("</MIUI-Theme>\n")
        }
    }

    private fun upsertXmlTag(xml: String, tagName: String, escapedValue: String): String {
        val regex = Regex("<$tagName>([\\s\\S]*?)</$tagName>", RegexOption.IGNORE_CASE)
        val match = regex.find(xml)
        if (match != null) {
            return xml.substring(0, match.range.first) +
                "<$tagName>$escapedValue</$tagName>" +
                xml.substring(match.range.last + 1)
        }
        val closeIdx = xml.lastIndexOf("</MIUI-Theme>", ignoreCase = true)
        if (closeIdx > 0) {
            return xml.substring(0, closeIdx) + "\t<$tagName>$escapedValue</$tagName>\n" + xml.substring(closeIdx)
        }
        return xml
    }

    private fun buildTransformConfigXml(cfg: MtzTransformConfig): String {
        val pct = cfg.scalePercent.coerceIn(40, 95)
        val span = (90f * pct / 100f).roundToInt().coerceIn(36, 86)
        val inset = ((90 - span) / 2f).roundToInt().coerceIn(2, 27)
        val far = 90 - inset
        val normalizedHex = normalizeArgbHex(cfg.glyphColorHex)

        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<IconTransform>\n")
            append("    <PointsMapping>\n")
            append("        <Point fromX=\"0\" fromY=\"0\" toX=\"").append(inset).append("\" toY=\"").append(inset).append("\"/>\n")
            append("        <Point fromX=\"0\" fromY=\"90\" toX=\"").append(inset).append("\" toY=\"").append(far).append("\"/>\n")
            append("        <Point fromX=\"90\" fromY=\"90\" toX=\"").append(far).append("\" toY=\"").append(far).append("\"/>\n")
            append("        <Point fromX=\"90\" fromY=\"0\" toX=\"").append(far).append("\" toY=\"").append(inset).append("\"/>\n")
            append("    </PointsMapping>\n")
            if (cfg.monochromeGlyph) {
                append("    <IconFilters>\n")
                append("        <Filter name=\"Hsl\">\n")
                append("            <Param name=\"SaturationModify\" value=\"0\"/>\n")
                append("            <Param name=\"SaturationAdjust\" value=\"0\"/>\n")
                append("        </Filter>\n")
                append("        <Filter name=\"Levels\">\n")
                append("            <Param name=\"InputMin\" value=\"200\"/>\n")
                append("            <Param name=\"InputMiddle\" value=\"0.5\"/>\n")
                append("            <Param name=\"InputMax\" value=\"223\"/>\n")
                append("            <Param name=\"OutputMin\" value=\"0\"/>\n")
                append("            <Param name=\"OutputMax\" value=\"255\"/>\n")
                append("        </Filter>\n")
                append("        <Filter name=\"GrayScale\">\n")
                append("            <Param name=\"BlackColor\" value=\"#00ffffff\"/>\n")
                append("            <Param name=\"WhiteColor\" value=\"").append(normalizedHex.lowercase(Locale.US)).append("\"/>\n")
                append("        </Filter>\n")
                append("    </IconFilters>\n")
            }
            append("</IconTransform>\n")
        }
    }

    private fun parseMetadata(rawXml: String?, theme: ThemePackage): MtzMetadata {
        if (rawXml.isNullOrBlank()) {
            return MtzMetadata(
                title = theme.title,
                author = theme.author.ifBlank { "Aether Studio" },
                designer = theme.author.ifBlank { "Aether Studio" },
                version = theme.version.ifBlank { "1.0" },
                uiVersion = theme.uiVersion.ifBlank { "17" },
                miuiAdapterVersion = "3.3",
                rawOriginalXml = null
            )
        }
        var title = ""
        var author = ""
        var designer = ""
        var version = ""
        var uiVersion = ""
        var adapter = ""
        runCatching {
            val parser = safeXmlPullParser(rawXml)
            var currentTag = ""
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> currentTag = parser.name.orEmpty().lowercase(Locale.US)
                    XmlPullParser.TEXT -> {
                        val t = parser.text?.trim().orEmpty()
                        if (t.isNotEmpty()) {
                            when (currentTag) {
                                "title" -> if (title.isEmpty()) title = t
                                "author" -> author = t
                                "designer" -> designer = t
                                "version" -> version = t
                                "uiversion" -> uiVersion = t
                                "miuiadapterversion" -> adapter = t
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> currentTag = ""
                }
                event = parser.next()
            }
        }
        return MtzMetadata(
            title = title.ifBlank { theme.title },
            author = author.ifBlank { designer.ifBlank { theme.author.ifBlank { "Aether Studio" } } },
            designer = designer.ifBlank { author.ifBlank { theme.author.ifBlank { "Aether Studio" } } },
            version = version.ifBlank { theme.version.ifBlank { "1.0" } },
            uiVersion = uiVersion.ifBlank { theme.uiVersion.ifBlank { "17" } },
            miuiAdapterVersion = adapter.ifBlank { "3.3" },
            rawOriginalXml = rawXml
        )
    }

    private fun parseTransformConfig(rawXml: String): MtzTransformConfig {
        var scalePct = 60
        var hasGray = false
        var whiteHex = "#FFF2F4F4"

        runCatching {
            val parser = safeXmlPullParser(rawXml)
            var minToX = Int.MAX_VALUE
            var maxToX = Int.MIN_VALUE
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = parser.name.orEmpty()
                    if (tag.equals("Point", ignoreCase = true)) {
                        val toX = parser.getAttributeValue(null, "toX")?.toIntOrNull()
                        if (toX != null) {
                            minToX = min(minToX, toX)
                            maxToX = max(maxToX, toX)
                        }
                    } else if (tag.equals("Filter", ignoreCase = true)) {
                        val name = parser.getAttributeValue(null, "name").orEmpty()
                        if (name.equals("GrayScale", ignoreCase = true)) {
                            hasGray = true
                        }
                    } else if (tag.equals("Param", ignoreCase = true)) {
                        val name = parser.getAttributeValue(null, "name").orEmpty()
                        val value = parser.getAttributeValue(null, "value").orEmpty()
                        if (name.equals("WhiteColor", ignoreCase = true) && value.isNotBlank()) {
                            whiteHex = normalizeArgbHex(value)
                            hasGray = true
                        }
                    }
                }
                event = parser.next()
            }
            if (minToX < maxToX && maxToX <= 90) {
                scalePct = (((maxToX - minToX) / 90f) * 100f).roundToInt().coerceIn(40, 95)
            }
        }

        return MtzTransformConfig(
            enabled = true,
            scalePercent = scalePct,
            monochromeGlyph = hasGray,
            glyphColorHex = whiteHex,
            rawOriginalXml = rawXml,
            isModified = false
        )
    }

    private fun safeXmlPullParser(xml: String): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false) }
        }
        return factory.newPullParser().apply {
            setInput(StringReader(xml))
        }
    }

    private fun applyContinuousSquircleMask(
        src: Bitmap,
        radiusRatio: Float = ICON_SQUIRCLE_RADIUS_RATIO,
        smoothing: Float = ICON_SQUIRCLE_SMOOTHING
    ): Bitmap {
        val size = src.width.toFloat()
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = buildAppleG2SquirclePath(size, radiusRatio, smoothing)

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, maskPaint)

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(src, 0f, 0f, imgPaint)
        return out
    }

    /**
     * Exact Apple G2 continuous-curvature squircle path (clothoid-like cubic Bezier bridges
     * + circular corner arcs), ported 1:1 from Aether — Veil · Apple Squircle.
     */
    internal fun buildAppleG2SquirclePath(
        size: Float,
        radiusRatio: Float,
        smoothing: Float
    ): Path {
        val path = Path()
        val r = (size * radiusRatio).coerceAtMost(size * 0.5f)
        if (smoothing <= 0.001f) {
            path.addRoundRect(0f, 0f, size, size, r, r, Path.Direction.CW)
            return path
        }

        val phi = ((Math.PI / 4.0) * smoothing).toFloat()
        val phiDeg = Math.toDegrees(phi.toDouble()).toFloat()
        val sweepDeg = 90f - 2f * phiDeg
        val sinPhi = sin(phi.toDouble()).toFloat()
        val cosPhi = cos(phi.toDouble()).toFloat()
        val tanHalf = kotlin.math.tan((phi * 0.5f).toDouble()).toFloat()

        val dxArc = r * (1f - sinPhi)
        val dyArc = r * (1f - cosPhi)
        val tDist = r * (1f - tanHalf)
        val l2 = r * tanHalf
        val l1 = (1.5f * l2 * l2) / (r * sinPhi)

        var p = (r * (1f + smoothing * 0.8811083f)).coerceAtMost(size * 0.5f)
        val minP = tDist + l1 + 0.01f * r
        if (p < minP) p = minP.coerceAtMost(size * 0.5f)

        val c1 = (tDist + l1).coerceAtMost(p)
        val c2 = tDist

        path.moveTo(p, 0f)
        path.lineTo(size - p, 0f)
        // Top-Right corner
        path.cubicTo(size - c1, 0f, size - c2, 0f, size - dxArc, dyArc)
        path.arcTo(size - 2f * r, 0f, size, 2f * r, -90f + phiDeg, sweepDeg, false)
        path.cubicTo(size, c2, size, c1, size, p)
        path.lineTo(size, size - p)
        // Bottom-Right corner
        path.cubicTo(size, size - c1, size, size - c2, size - dyArc, size - dxArc)
        path.arcTo(size - 2f * r, size - 2f * r, size, size, phiDeg, sweepDeg, false)
        path.cubicTo(size - c2, size, size - c1, size, size - p, size)
        path.lineTo(p, size)
        // Bottom-Left corner
        path.cubicTo(c1, size, c2, size, dxArc, size - dyArc)
        path.arcTo(0f, size - 2f * r, 2f * r, size, 90f + phiDeg, sweepDeg, false)
        path.cubicTo(0f, size - c2, 0f, size - c1, 0f, size - p)
        path.lineTo(0f, p)
        // Top-Left corner
        path.cubicTo(0f, c1, 0f, c2, dyArc, dxArc)
        path.arcTo(0f, 0f, 2f * r, 2f * r, 180f + phiDeg, sweepDeg, false)
        path.cubicTo(c2, 0f, c1, 0f, p, 0f)
        path.close()
        return path
    }

    private fun centerCropSquare(src: Bitmap, targetSize: Int): Bitmap {
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        val side = min(w, h)
        val left = (w - side) / 2
        val top = (h - side) / 2
        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            src,
            Rect(left, top, left + side, top + side),
            Rect(0, 0, targetSize, targetSize),
            paint
        )
        return out
    }

    private fun decodeUriBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openUriStream(context, uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val longest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (longest / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = openUriStream(context, uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val orientation = runCatching {
            openUriStream(context, uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        return applyExifOrientation(decoded, orientation)
    }

    private fun openUriStream(context: Context, uri: Uri): java.io.InputStream? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: return null
            val file = File(path)
            return if (file.isFile) FileInputStream(file) else null
        }
        return context.contentResolver.openInputStream(uri)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    private fun decodeFileDownsampled(file: File, maxDim: Int): Bitmap? {
        if (!file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val longest = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (longest / sample > maxDim * 2) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
            scaleDownIfNeeded(raw, maxDim)
        }.getOrNull()
    }

    private fun decodeBytesDownsampled(bytes: ByteArray, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val longest = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (longest / sample > maxDim * 2) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
            scaleDownIfNeeded(raw, maxDim)
        }.getOrNull()
    }

    private fun scaleDownIfNeeded(raw: Bitmap, maxDim: Int): Bitmap {
        val longest = max(raw.width, raw.height)
        if (longest <= maxDim) return raw
        val scale = maxDim.toFloat() / longest.toFloat()
        val w = (raw.width * scale).roundToInt().coerceAtLeast(1)
        val h = (raw.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    private fun hasZipMagic(zip: ZipFile, entry: ZipEntry): Boolean {
        return runCatching {
            zip.getInputStream(entry).use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    private fun copyEntryToFile(zip: ZipFile, entry: ZipEntry, dest: File) {
        dest.parentFile?.mkdirs()
        zip.getInputStream(entry).use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output, 64 * 1024)
            }
        }
    }

    private fun readEntryLimitedUtf8(zip: ZipFile, entry: ZipEntry, maxBytes: Int): String {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        zip.getInputStream(entry).use { input ->
            while (total < maxBytes) {
                val n = input.read(buf, 0, min(buf.size, maxBytes - total))
                if (n < 0) break
                baos.write(buf, 0, n)
                total += n
            }
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    internal fun isSafePathSegment(value: String): Boolean =
        value.isNotBlank() &&
            !value.contains('/') &&
            !value.contains('\\') &&
            !value.contains("..") &&
            !value.contains('\u0000') &&
            value != "."

    private fun normalizeSafePath(raw: String): String? {
        val cleaned = raw.replace('\\', '/').trimStart('/')
        if (cleaned.isEmpty() || cleaned.contains("..") || cleaned.contains('\u0000') || cleaned.startsWith("/")) return null
        val lower = cleaned.lowercase(Locale.US)
        if (lower.startsWith("__macosx/") || lower.contains("/__macosx/")) return null
        return cleaned
    }

    private fun isSpecialIconAsset(fileLower: String): Boolean {
        return SPECIAL_ICON_PREFIXES.any { fileLower.startsWith(it) }
    }

    fun displayNameForModule(key: String): String {
        return MODULE_DISPLAY_NAMES[key] ?: key
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "New"
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
            bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024f)
            else -> "$bytes B"
        }
    }

    suspend fun createTransparentFolderPng(destFile: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            destFile.parentFile?.mkdirs()
            val bmp = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888)
            try {
                FileOutputStream(destFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
            } finally {
                bmp.recycle()
            }
            destFile
        }
    }

    fun isTransparentPng(filePath: String?): Boolean {
        if (filePath.isNullOrBlank()) return false
        val f = File(filePath)
        if (!f.isFile || f.length() == 0L) return false
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching false
            var sample = 1
            while (opts.outWidth / sample > 64 || opts.outHeight / sample > 64) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = BitmapFactory.decodeFile(f.absolutePath, decodeOpts) ?: return@runCatching false
            try {
                val cols = min(16, bmp.width)
                val rows = min(16, bmp.height)
                for (ry in 0 until rows) {
                    val y = ((ry + 0.5f) * bmp.height / rows).toInt().coerceIn(0, bmp.height - 1)
                    for (cx in 0 until cols) {
                        val x = ((cx + 0.5f) * bmp.width / cols).toInt().coerceIn(0, bmp.width - 1)
                        if (AndroidColor.alpha(bmp.getPixel(x, y)) > 8) {
                            return@runCatching false
                        }
                    }
                }
                true
            } finally {
                bmp.recycle()
            }
        }.getOrDefault(false)
    }

    private val darkGlyphCache = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Bitmap, Boolean>())

    fun isDarkTransparentGlyph(bitmap: Bitmap?): Boolean {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return false
        darkGlyphCache[bitmap]?.let { return it }
        val cols = min(16, bitmap.width)
        val rows = min(16, bitmap.height)
        val totalSamples = cols * rows
        var transparentSamples = 0
        var visibleCount = 0
        var lumSum = 0f
        for (ry in 0 until rows) {
            val y = ((ry + 0.5f) * bitmap.height / rows).toInt().coerceIn(0, bitmap.height - 1)
            for (cx in 0 until cols) {
                val x = ((cx + 0.5f) * bitmap.width / cols).toInt().coerceIn(0, bitmap.width - 1)
                val px = bitmap.getPixel(x, y)
                val a = AndroidColor.alpha(px)
                if (a < 180) {
                    transparentSamples++
                }
                if (a >= 60) {
                    val r = AndroidColor.red(px)
                    val g = AndroidColor.green(px)
                    val b = AndroidColor.blue(px)
                    lumSum += (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                    visibleCount++
                }
            }
        }
        val hasTransparency = transparentSamples >= totalSamples * 0.08f
        val result = visibleCount > 0 && hasTransparency && (lumSum / visibleCount) < 0.42f
        darkGlyphCache[bitmap] = result
        return result
    }

    fun normalizeArgbHex(input: String): String {
        val clean = input.trim().removePrefix("#").uppercase(Locale.US)
        val valid = clean.all { it in '0'..'9' || it in 'A'..'F' }
        return when {
            valid && clean.length == 6 -> "#FF$clean"
            valid && clean.length == 8 -> "#$clean"
            else -> "#FFF2F4F4"
        }
    }

    internal fun sanitizeBundledWallpaperFileName(raw: String): String {
        val leaf = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        val extRaw = leaf.substringAfterLast('.', "").lowercase(Locale.US)
        val ext = if (extRaw == "jpeg") "jpg" else extRaw
        val stemRaw = if (extRaw.isNotEmpty() && leaf.contains('.')) leaf.substringBeforeLast('.') else leaf
        val stem = stemRaw
            .replace("..", "_")
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_', '.')
            .ifBlank { "wallpaper" }
        val finalExt = if (ext in WALLPAPER_ALLOWED_EXTS) ext else "png"
        return "$stem.$finalExt"
    }

    internal fun deduplicateBundledWallpaperEntryName(
        safeFileName: String,
        takenLower: Set<String>
    ): String {
        val base = safeFileName.substringBeforeLast('.')
        val ext = safeFileName.substringAfterLast('.', "png")
        var entryName = "aether_wallpapers/$safeFileName"
        var suffix = 2
        while (entryName.lowercase(Locale.US) in takenLower) {
            entryName = "aether_wallpapers/${base}_$suffix.$ext"
            suffix++
        }
        return entryName
    }

    internal fun resolveReplacedWallpaperFileName(
        originalFileName: String,
        newExt: String,
        existingFileNames: Set<String>
    ): String {
        val origClean = sanitizeBundledWallpaperFileName(originalFileName)
        val origStem = origClean.substringBeforeLast('.')
        val normExt = newExt.lowercase(Locale.US).let { if (it == "jpeg") "jpg" else it }
        require(normExt in WALLPAPER_ALLOWED_EXTS) { "Unsupported wallpaper format: .$normExt" }
        val candidate = "$origStem.$normExt"
        val existingLower = existingFileNames
            .filterNot { it.equals(originalFileName, ignoreCase = true) }
            .mapTo(mutableSetOf()) { it.lowercase(Locale.US) }
        if (candidate.lowercase(Locale.US) !in existingLower) return candidate
        var suffix = 2
        var next = "${origStem}_$suffix.$normExt"
        while (next.lowercase(Locale.US) in existingLower) {
            suffix++
            next = "${origStem}_$suffix.$normExt"
        }
        return next
    }

    internal fun resolveNewWallpaperFileName(
        rawDisplayName: String,
        ext: String,
        existingFileNames: Set<String>
    ): String {
        val normExt = ext.lowercase(Locale.US).let { if (it == "jpeg") "jpg" else it }
        require(normExt in WALLPAPER_ALLOWED_EXTS) { "Unsupported wallpaper format: .$normExt" }
        val stemRaw = rawDisplayName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .trim()
        val stem = stemRaw
            .replace("..", "_")
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_', '.')
            .ifBlank { if (normExt in WALLPAPER_VIDEO_EXTS) "live_wallpaper" else "wallpaper" }
        val existingLower = existingFileNames.mapTo(mutableSetOf()) { it.lowercase(Locale.US) }
        var candidate = "$stem.$normExt"
        var suffix = 2
        while (candidate.lowercase(Locale.US) in existingLower) {
            candidate = "${stem}_$suffix.$normExt"
            suffix++
        }
        return candidate
    }

    internal fun isValidBundledWallpaperMagic(header: ByteArray, ext: String): Boolean {
        return when (ext.lowercase(Locale.US)) {
            "mp4", "mov" -> header.size >= 8 &&
                header[4] == 'f'.code.toByte() &&
                header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() &&
                header[7] == 'p'.code.toByte()
            "webm", "mkv" -> header.size >= 4 &&
                header[0] == 0x1A.toByte() &&
                header[1] == 0x45.toByte() &&
                header[2] == 0xDF.toByte() &&
                header[3] == 0xA3.toByte()
            "png" -> header.size >= 8 &&
                header[0] == 0x89.toByte() &&
                header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() &&
                header[3] == 0x47.toByte() &&
                header[4] == 0x0D.toByte() &&
                header[5] == 0x0A.toByte() &&
                header[6] == 0x1A.toByte() &&
                header[7] == 0x0A.toByte()
            "jpg", "jpeg" -> header.size >= 3 &&
                header[0] == 0xFF.toByte() &&
                header[1] == 0xD8.toByte() &&
                header[2] == 0xFF.toByte()
            "webp" -> header.size >= 12 &&
                header[0] == 'R'.code.toByte() &&
                header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() &&
                header[3] == 'F'.code.toByte() &&
                header[8] == 'W'.code.toByte() &&
                header[9] == 'E'.code.toByte() &&
                header[10] == 'B'.code.toByte() &&
                header[11] == 'P'.code.toByte()
            else -> false
        }
    }

    fun mimeTypeForWallpaperFileName(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> "application/octet-stream"
        }
    }

    internal fun resolveWallpaperExt(displayName: String?, mimeType: String?): String? {
        val fromName = displayName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
        if (fromName in WALLPAPER_ALLOWED_EXTS) {
            return if (fromName == "jpeg") "jpg" else fromName
        }
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        return when {
            mime.contains("mp4") -> "mp4"
            mime.contains("webm") -> "webm"
            mime.contains("quicktime") || mime.contains("mov") -> "mov"
            mime.contains("matroska") || mime.contains("mkv") -> "mkv"
            mime.contains("png") -> "png"
            mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
            mime.contains("webp") -> "webp"
            mime.startsWith("video/") -> "mp4"
            mime.startsWith("image/") -> "jpg"
            else -> null
        }
    }

    internal fun loadBundledWallpapersFromMtz(mtzFile: File): List<MtzBundledWallpaperEntry> {
        if (!mtzFile.isFile) return emptyList()
        return runCatching {
            val out = mutableListOf<MtzBundledWallpaperEntry>()
            val takenLower = mutableSetOf<String>()
            ZipFile(mtzFile).use { zip ->
                val entries = zip.entries().asSequence()
                    .filter { !it.isDirectory }
                    .sortedBy { it.name.lowercase(Locale.US) }
                    .toList()
                for (entry in entries) {
                    val norm = normalizeSafePath(entry.name) ?: continue
                    val lower = norm.lowercase(Locale.US)
                    if (!lower.startsWith("aether_wallpapers/")) continue
                    val rel = norm.substring("aether_wallpapers/".length).trimStart('/')
                    if (rel.isEmpty()) continue
                    val parts = rel.split('/').filter { it.isNotEmpty() }
                    if (parts.any { p -> p.lowercase(Locale.US).let { it.startsWith("._") || it in WALLPAPER_JUNK_NAMES } }) {
                        continue
                    }
                    val rawExt = rel.substringAfterLast('.', "").lowercase(Locale.US)
                    if (rawExt !in WALLPAPER_ALLOWED_EXTS) continue
                    val flatName = sanitizeBundledWallpaperFileName(parts.last())
                    val dedupedArc = deduplicateBundledWallpaperEntryName(flatName, takenLower)
                    takenLower.add(dedupedArc.lowercase(Locale.US))
                    val finalName = dedupedArc.removePrefix("aether_wallpapers/")
                    out += MtzBundledWallpaperEntry(
                        archiveEntryPath = entry.name,
                        fileName = finalName,
                        isVideo = rawExt in WALLPAPER_VIDEO_EXTS,
                        sizeBytes = entry.size.coerceAtLeast(0L),
                        sourceMtzPath = mtzFile.absolutePath
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    internal fun syncBundledWallpapersModule(
        modules: List<MtzModuleItem>,
        entries: List<MtzBundledWallpaperEntry>,
        externalSourceTitle: String? = null
    ): List<MtzModuleItem> {
        val active = entries.filterNot { it.deleted }
        val withoutMod = modules.filterNot { it.key.equals("aether_wallpapers", ignoreCase = true) }
        if (active.isEmpty()) return withoutMod
        val existing = modules.firstOrNull { it.key.equals("aether_wallpapers", ignoreCase = true) }
        val totalBytes = active.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val label = if (active.size == 1) "1 wallpaper" else "${active.size} wallpapers"
        val srcTitle = externalSourceTitle ?: existing?.externalSourceTitle
        val subtitle = buildString {
            append(label)
            append(" · ")
            append(formatBytes(totalBytes))
            if (!srcTitle.isNullOrBlank()) append(" · from $srcTitle")
            append(" · Aether only")
        }
        val updatedMod = MtzModuleItem(
            key = "aether_wallpapers",
            displayName = "Aether Wallpapers",
            isNestedZip = false,
            isFolderPrefix = true,
            sizeBytes = totalBytes,
            included = existing?.included ?: true,
            externalSourceMtzPath = existing?.externalSourceMtzPath,
            externalSourceTitle = srcTitle,
            badgeLabel = "AETHER",
            subtitleOverride = subtitle
        )
        return withoutMod + updatedMod
    }

    suspend fun importBundledWallpaperFromUri(
        context: Context,
        uri: Uri,
        workDir: File,
        existingEntries: List<MtzBundledWallpaperEntry>,
        replacingEntry: MtzBundledWallpaperEntry? = null
    ): Result<MtzBundledWallpaperEntry> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val resolver = context.contentResolver
            val displayName = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
            val ext = resolveWallpaperExt(displayName, mimeType)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Unsupported format. Use mp4/webm/mov/mkv or png/jpg/webp.")
                )
            val isVideo = ext in WALLPAPER_VIDEO_EXTS
            val maxSingle = if (isVideo) MAX_WALLPAPER_VIDEO_BYTES else MAX_WALLPAPER_IMAGE_BYTES
            val activeExisting = existingEntries.filterNot { it.deleted }
            val currentTotal = activeExisting
                .filterNot { replacingEntry != null && it.id == replacingEntry.id }
                .sumOf { it.sizeBytes.coerceAtLeast(0L) }
            val remainingBudget = (MAX_WALLPAPER_TOTAL_BYTES - currentTotal).coerceAtLeast(0L)
            val effectiveCap = min(maxSingle, remainingBudget)
            if (effectiveCap <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Total Aether Wallpapers limit (150 MB) reached."))
            }

            val wpDir = File(workDir, "aether_wallpapers").apply { mkdirs() }
            tempFile = File(wpDir, ".tmp_${UUID.randomUUID()}.$ext")
            var totalBytes = 0L
            val header = ByteArrayOutputStream(16)
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        if (header.size() < 12) {
                            header.write(buf, 0, min(read, 12 - header.size()))
                        }
                        totalBytes += read
                        if (totalBytes > maxSingle) {
                            val limMb = if (isVideo) 50 else 20
                            val kind = if (isVideo) "Video" else "Image"
                            throw IllegalArgumentException("$kind exceeds $limMb MB limit.")
                        }
                        if (currentTotal + totalBytes > MAX_WALLPAPER_TOTAL_BYTES) {
                            throw IllegalArgumentException("Adding this file exceeds the 150 MB Aether Wallpapers budget.")
                        }
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            } ?: return@withContext Result.failure(IllegalArgumentException("Cannot open selected wallpaper file."))

            if (totalBytes == 0L || !isValidBundledWallpaperMagic(header.toByteArray(), ext)) {
                tempFile.delete()
                return@withContext Result.failure(IllegalArgumentException("Invalid or corrupted $ext media file."))
            }

            val existingNames = activeExisting.mapTo(mutableSetOf()) { it.fileName }
            val targetName = if (replacingEntry != null) {
                resolveReplacedWallpaperFileName(replacingEntry.fileName, ext, existingNames)
            } else {
                resolveNewWallpaperFileName(displayName ?: "wallpaper.$ext", ext, existingNames)
            }

            val destFile = File(wpDir, "${UUID.randomUUID()}_$targetName")
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            tempFile = null

            val entry = if (replacingEntry != null) {
                replacingEntry.copy(
                    fileName = targetName,
                    isVideo = isVideo,
                    sizeBytes = destFile.length(),
                    overrideFilePath = destFile.absolutePath,
                    deleted = false
                )
            } else {
                MtzBundledWallpaperEntry(
                    archiveEntryPath = null,
                    fileName = targetName,
                    isVideo = isVideo,
                    sizeBytes = destFile.length(),
                    overrideFilePath = destFile.absolutePath,
                    deleted = false,
                    isNew = true
                )
            }
            Result.success(entry)
        } catch (t: Throwable) {
            tempFile?.let { runCatching { it.delete() } }
            Result.failure(t)
        }
    }

    fun streamBundledWallpaperTo(
        workspace: MtzStudioWorkspace,
        entry: MtzBundledWallpaperEntry,
        output: OutputStream
    ) {
        val ovrPath = entry.overrideFilePath
        if (!ovrPath.isNullOrBlank()) {
            val file = File(ovrPath)
            require(file.isFile && file.length() > 0L) { "Wallpaper file missing" }
            FileInputStream(file).use { input -> input.copyTo(output, bufferSize = 64 * 1024) }
            return
        }
        val mtzPath = entry.sourceMtzPath
            ?: workspace.modules.firstOrNull { it.key.equals("aether_wallpapers", ignoreCase = true) }?.externalSourceMtzPath
            ?: workspace.sourceTheme?.filePath
            ?: error("Source .mtz missing")
        val arcPath = entry.archiveEntryPath ?: error("Wallpaper archive entry missing")
        ZipFile(File(mtzPath)).use { zip ->
            val ze = zip.getEntry(arcPath) ?: error("Entry '$arcPath' not found in .mtz")
            zip.getInputStream(ze).use { input -> input.copyTo(output, bufferSize = 64 * 1024) }
        }
    }

    fun writeBundledWallpapersZip(
        workspace: MtzStudioWorkspace,
        output: OutputStream
    ): Int {
        val active = workspace.bundledWallpapers.filterNot { it.deleted }
        require(active.isNotEmpty()) { "No bundled wallpapers to download" }
        val takenLower = mutableSetOf<String>()
        val tempDir = File(workspace.workDir, ".wp_zip_stage").apply { mkdirs() }
        val tempItem = File(tempDir, "item.tmp")
        try {
            ZipOutputStream(BufferedOutputStream(output, 64 * 1024)).use { zos ->
                for (wp in active) {
                    val safeName = sanitizeBundledWallpaperFileName(wp.fileName)
                    val base = safeName.substringBeforeLast('.')
                    val ext = safeName.substringAfterLast('.', "bin")
                    var finalName = safeName
                    var suffix = 2
                    while (finalName.lowercase(Locale.US) in takenLower) {
                        finalName = "${base}_$suffix.$ext"
                        suffix++
                    }
                    takenLower.add(finalName.lowercase(Locale.US))
                    FileOutputStream(tempItem).use { fos ->
                        streamBundledWallpaperTo(workspace, wp, fos)
                        fos.flush()
                    }
                    zos.putStoredFile(finalName, tempItem)
                }
            }
            return active.size
        } finally {
            runCatching { tempItem.delete() }
            runCatching { tempDir.deleteRecursively() }
        }
    }

    suspend fun loadBundledWallpaperThumb(
        workspace: MtzStudioWorkspace,
        entry: MtzBundledWallpaperEntry,
        maxDimPx: Int = 192
    ): Bitmap? = withContext(Dispatchers.IO) {
        val ovrFile = entry.overrideFilePath?.let { File(it) }?.takeIf { it.isFile && it.length() > 0L }
        val cacheKey = if (ovrFile != null) {
            "wp_ovr:${ovrFile.absolutePath}:${ovrFile.lastModified()}:$maxDimPx"
        } else {
            "wp:${entry.sourceMtzPath ?: workspace.sourceTheme?.filePath}:${entry.archiveEntryPath}:${entry.sizeBytes}:$maxDimPx"
        }
        MtzIconThumbCache.get(cacheKey)?.let { return@withContext it }

        var tempFile: File? = null
        try {
            val targetFile = if (ovrFile != null) {
                ovrFile
            } else {
                val ext = entry.fileName.substringAfterLast('.', if (entry.isVideo) "mp4" else "jpg")
                val cacheDir = File(workspace.workDir, ".wp_thumbs").apply { mkdirs() }
                File(cacheDir, "${entry.id}.$ext").also { tmp ->
                    tempFile = tmp
                    FileOutputStream(tmp).use { fos ->
                        streamBundledWallpaperTo(workspace, entry, fos)
                        fos.flush()
                    }
                }
            }
            val bmp = if (entry.isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(targetFile.absolutePath)
                    val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                    if (frame != null) {
                        val maxSide = max(frame.width, frame.height).coerceAtLeast(1)
                        if (maxSide > maxDimPx) {
                            val scale = maxDimPx.toFloat() / maxSide.toFloat()
                            val sw = (frame.width * scale).roundToInt().coerceAtLeast(1)
                            val sh = (frame.height * scale).roundToInt().coerceAtLeast(1)
                            Bitmap.createScaledBitmap(frame, sw, sh, true).also {
                                if (it !== frame) frame.recycle()
                            }
                        } else {
                            frame
                        }
                    } else null
                } finally {
                    runCatching { retriever.release() }
                }
            } else {
                decodeFileDownsampled(targetFile, maxDimPx)
            }
            if (bmp != null) {
                MtzIconThumbCache.put(cacheKey, bmp)
            }
            bmp
        } catch (_: Throwable) {
            null
        } finally {
            tempFile?.let { runCatching { it.delete() } }
        }
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
