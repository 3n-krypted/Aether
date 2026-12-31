package dev.aether.feature.themes.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.components.AetherActionRow
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.components.AetherButtonStyle
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherSection
import dev.aether.core.designsystem.components.AetherToggleRow
import dev.aether.core.designsystem.components.AetherValueRow
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.themes.engine.StoreThemeEntry
import dev.aether.feature.themes.engine.StoreThemeExtractor
import dev.aether.feature.themes.guard.ThemeGuardSnapshot
import dev.aether.feature.themes.model.ConsoleEntry
import dev.aether.feature.themes.model.ConsoleLevel
import dev.aether.feature.themes.model.ThemeEngineConfig
import dev.aether.feature.themes.model.ThemePackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipFile

internal object ThemePreviewBitmapCache {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val dedupedPathsCache = LruCache<List<String>, List<String>>(64)
    private val mtzExtrasCache = LruCache<String, Pair<Boolean, Boolean>>(64)

    var cacheVersion by mutableIntStateOf(0)
        private set

    fun get(path: String): Bitmap? = cache.get(path)?.takeUnless { it.isRecycled }

    fun invalidateAll() {
        cache.evictAll()
        dedupedPathsCache.evictAll()
        mtzExtrasCache.evictAll()
        cacheVersion++
    }

    fun invalidatePrefix(dirPath: String) {
        val prefix = dirPath.trimEnd('/', '\\') + File.separator
        val keys = cache.snapshot().keys.filter { it.startsWith(prefix) || it.startsWith(dirPath.trimEnd('/', '\\') + "/") }
        keys.forEach { cache.remove(it) }
        val dedupeKeys = dedupedPathsCache.snapshot().keys.filter { list ->
            list.any { it.startsWith(prefix) || it.startsWith(dirPath.trimEnd('/', '\\') + "/") }
        }
        dedupeKeys.forEach { dedupedPathsCache.remove(it) }
        if (keys.isNotEmpty() || dedupeKeys.isNotEmpty()) {
            cacheVersion++
        }
    }

    fun peekDedupedPaths(paths: List<String>): List<String>? = dedupedPathsCache.get(paths)

    suspend fun dedupePaths(paths: List<String>): List<String> {
        dedupedPathsCache.get(paths)?.let { return it }
        return withContext(Dispatchers.IO) {
            val seen = hashSetOf<String>()
            val buf = ByteArray(8 * 1024)
            val result = paths.filter { path ->
                val file = File(path)
                if (!file.isFile) return@filter false
                val fp = runCatching {
                    val crc = CRC32()
                    var total = 0L
                    file.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            crc.update(buf, 0, read)
                            total += read
                        }
                    }
                    "$total:${crc.value}"
                }.getOrDefault(path)
                seen.add(fp)
            }
            dedupedPathsCache.put(paths, result)
            result
        }
    }

    fun getOrInspectMtzExtras(mtzFile: File): Pair<Boolean, Boolean> {
        if (!mtzFile.isFile) return false to false
        val key = "${mtzFile.absolutePath}:${mtzFile.lastModified()}:${mtzFile.length()}"
        mtzExtrasCache.get(key)?.let { return it }
        val found = inspectMtzAetherExtras(mtzFile)
        mtzExtrasCache.put(key, found)
        return found
    }

    suspend fun load(path: String, maxDimPx: Int = 440): Bitmap? {
        get(path)?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext null
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (maxSide / sample > maxDimPx) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFile(file.absolutePath, opts)
            }.getOrNull()?.also { bmp ->
                cache.put(path, bmp)
            }
        }
    }
}

@Composable
internal fun ThemePreviewStrip(
    previewPaths: List<String>,
    itemWidth: Dp,
    itemHeight: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    if (previewPaths.isEmpty()) return

    val cacheVersion = ThemePreviewBitmapCache.cacheVersion
    var uniquePaths by remember(previewPaths) {
        mutableStateOf(ThemePreviewBitmapCache.peekDedupedPaths(previewPaths) ?: previewPaths)
    }
    LaunchedEffect(previewPaths, cacheVersion) {
        if (previewPaths.size > 1 || ThemePreviewBitmapCache.peekDedupedPaths(previewPaths) == null) {
            val deduped = ThemePreviewBitmapCache.dedupePaths(previewPaths)
            if (deduped != uniquePaths) {
                uniquePaths = deduped
            }
        }
    }

    if (uniquePaths.isEmpty()) return

    if (uniquePaths.size <= 3) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uniquePaths.forEach { path ->
                ThemePreviewThumb(
                    path = path,
                    width = null,
                    height = if (uniquePaths.size == 2) 256.dp else itemHeight,
                    cornerRadius = cornerRadius,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uniquePaths.forEach { path ->
                ThemePreviewThumb(
                    path = path,
                    width = itemWidth,
                    height = itemHeight,
                    cornerRadius = cornerRadius
                )
            }
        }
    }
}

@Composable
private fun ThemePreviewThumb(
    path: String,
    width: Dp?,
    height: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    val cacheVersion = ThemePreviewBitmapCache.cacheVersion
    val cached = remember(path) { ThemePreviewBitmapCache.get(path) }
    var bitmap by remember(path) { mutableStateOf(cached) }
    val alpha by animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (cached != null) 0 else 160),
        label = "themeThumbAlpha"
    )

    LaunchedEffect(path, cacheVersion) {
        val hit = ThemePreviewBitmapCache.get(path)
        if (hit != null) {
            bitmap = hit
        } else {
            // Keep any currently displayed frame visible while reloading after cache invalidation.
            ThemePreviewBitmapCache.load(path)?.let { loaded ->
                bitmap = loaded
            }
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val sizedModifier = if (width != null) {
        modifier.width(width).height(height)
    } else {
        modifier.height(height)
    }
    Box(
        modifier = sizedModifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), shape)
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { this.alpha = alpha }
            )
        }
    }
}

@Composable
fun ThemeDetailSheet(
    theme: ThemePackage?,
    isBusy: Boolean,
    onStage: () -> Unit,
    onEditInStudio: () -> Unit,
    onRestoreWidgets: (() -> Unit)? = null,
    onRestoreLiveWallpapers: (() -> Unit)? = null,
    onDownloadMtz: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var cachedTheme by remember { mutableStateOf(theme) }
    if (theme != null) {
        cachedTheme = theme
    }
    val displayTheme = theme ?: cachedTheme

    var hasBundledWidgets by remember(displayTheme?.id, displayTheme?.filePath) {
        mutableStateOf(
            displayTheme?.modules?.any { it.equals("Widgets", ignoreCase = true) } == true
        )
    }
    var hasBundledLiveWallpapers by remember(displayTheme?.id, displayTheme?.filePath) {
        mutableStateOf(
            displayTheme?.modules?.any {
                it.equals("Live", ignoreCase = true) || it.equals("Wallpapers", ignoreCase = true)
            } == true
        )
    }
    LaunchedEffect(displayTheme?.filePath, theme != null) {
        val path = displayTheme?.filePath ?: return@LaunchedEffect
        if (theme == null) return@LaunchedEffect
        val (widgetsFound, liveFound) = withContext(Dispatchers.IO) {
            ThemePreviewBitmapCache.getOrInspectMtzExtras(File(path))
        }
        hasBundledWidgets = widgetsFound
        hasBundledLiveWallpapers = liveFound
    }

    AetherModalSheet(
        visible = theme != null,
        title = displayTheme?.title.orEmpty(),
        onDismiss = onDismiss
    ) {
        if (displayTheme != null) {
            val metaSummary = buildList {
                if (displayTheme.author.isNotBlank()) add(displayTheme.author)
                if (displayTheme.version.isNotBlank()) add("v${displayTheme.version.removePrefix("v")}")
                if (displayTheme.uiVersion.isNotBlank()) add("UI ${displayTheme.uiVersion}")
                val count = displayTheme.modules.size
                if (count > 0) add(if (count == 1) "1 module" else "$count modules")
            }.joinToString(" · ")

            if (metaSummary.isNotBlank()) {
                Text(
                    text = metaSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            AetherButton(
                label = if (isBusy) "Applying theme…" else "Apply theme",
                style = AetherButtonStyle.FILLED,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
                onClick = onStage
            )

            Spacer(modifier = Modifier.height(14.dp))

            AetherSection {
                AetherActionRow(
                    label = "Edit in MTZ Studio",
                    showChevron = true,
                    enabled = !isBusy,
                    onClick = onEditInStudio
                )
                if (hasBundledWidgets && onRestoreWidgets != null) {
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Restore bundled widgets",
                        labelColor = AetherColors.Accent,
                        trailingText = "Missing only",
                        enabled = !isBusy,
                        onClick = onRestoreWidgets
                    )
                }
                if (hasBundledLiveWallpapers && onRestoreLiveWallpapers != null) {
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Restore bundled wallpapers",
                        labelColor = AetherColors.Accent,
                        trailingText = "Missing only",
                        enabled = !isBusy,
                        onClick = onRestoreLiveWallpapers
                    )
                }
                AetherDivider(startIndent = true)
                AetherActionRow(
                    label = "Download .mtz",
                    trailingText = "Downloads",
                    enabled = !isBusy,
                    onClick = onDownloadMtz
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            AetherSection {
                AetherActionRow(
                    label = "Delete",
                    labelColor = AetherColors.Red,
                    enabled = !isBusy,
                    onClick = onDelete
                )
            }
        }
    }
}

private fun inspectMtzAetherExtras(mtzFile: File): Pair<Boolean, Boolean> {
    if (!mtzFile.isFile) return false to false
    var hasWidgets = false
    var hasWallpapers = false
    return runCatching {
        ZipFile(mtzFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements() && !(hasWidgets && hasWallpapers)) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val norm = entry.name.replace('\\', '/').trimStart('/').lowercase(Locale.US)
                when {
                    !hasWidgets && norm.startsWith("aether_widgets/") -> {
                        val rel = norm.substring("aether_widgets/".length).trimStart('/')
                        if (rel.isNotEmpty() && !rel.startsWith("._") && rel != ".ds_store") {
                            hasWidgets = true
                        }
                    }
                    !hasWallpapers && norm.startsWith("aether_wallpapers/") -> {
                        val rel = norm.substring("aether_wallpapers/".length).trimStart('/')
                        if (rel.isNotEmpty() && !rel.startsWith("._") && rel != ".ds_store") {
                            hasWallpapers = true
                        }
                    }
                }
            }
        }
        hasWidgets to hasWallpapers
    }.getOrDefault(false to false)
}

@Composable
fun ThemeConsoleSheet(
    visible: Boolean,
    config: ThemeEngineConfig,
    guardState: ThemeGuardSnapshot,
    isGuardToggling: Boolean,
    consoleEntries: List<ConsoleEntry>,
    isBusy: Boolean,
    onToggleGuard: (Boolean) -> Unit,
    onOpenGuardSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenThemeManager: () -> Unit,
    onCreateApplyMeCloneChange: (Boolean) -> Unit,
    onAutoSwitchWidgetsChange: (Boolean) -> Unit = {},
    onCleanAetherThemes: () -> Unit,
    onCopyConsole: () -> Unit,
    onClearConsole: () -> Unit,
    onDismiss: () -> Unit
) {
    var showConsoleLog by remember { mutableStateOf(false) }
    val consoleState = rememberLazyListState()

    LaunchedEffect(visible) {
        if (!visible) {
            showConsoleLog = false
        }
    }

    LaunchedEffect(showConsoleLog, consoleEntries.size) {
        if (showConsoleLog && consoleEntries.isNotEmpty()) {
            consoleState.animateScrollToItem(consoleEntries.lastIndex)
        }
    }

    AetherModalSheet(
        visible = visible,
        title = "Guard & staging",
        onDismiss = onDismiss
    ) {
        val scrollState = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(bottom = 6.dp)
            ) {
                AetherSection(title = "Theme Guard") {
                    val guardStatusText = when {
                        guardState.isActive -> "Active"
                        guardState.isPausedBySystem -> "Paused by OS"
                        else -> "Off"
                    }
                    val guardDotColor = when {
                        guardState.isActive -> AetherColors.Green
                        guardState.isPausedBySystem -> AetherColors.Orange
                        else -> AetherColors.Red
                    }
                    AetherToggleRow(
                        label = if (isGuardToggling) "Theme Guard…" else "Theme Guard",
                        subtitle = guardStatusText,
                        subtitleColor = if (guardState.isActive) AetherColors.Green else MaterialTheme.colorScheme.onSurfaceVariant,
                        statusDotColor = guardDotColor,
                        checked = guardState.isActive,
                        enabled = !isGuardToggling,
                        onCheckedChange = onToggleGuard
                    )
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Notification settings",
                        showChevron = true,
                        onClick = onOpenGuardSettings
                    )
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Background autostart",
                        showChevron = true,
                        onClick = onOpenBatterySettings
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                AetherSection(title = "Staging") {
                    AetherToggleRow(
                        label = "(Apply me) clone",
                        checked = config.createApplyMeClone,
                        onCheckedChange = onCreateApplyMeCloneChange
                    )
                    AetherDivider(startIndent = true)
                    AetherToggleRow(
                        label = "Auto-switch widgets with theme",
                        subtitle = "Swap matching homescreen widgets on Apply",
                        checked = config.autoSwitchWidgetsWithTheme,
                        onCheckedChange = onAutoSwitchWidgetsChange
                    )
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = "Open Xiaomi Themes app",
                        showChevron = true,
                        onClick = onOpenThemeManager
                    )
                    AetherDivider(startIndent = true)
                    AetherActionRow(
                        label = if (isBusy) "Cleaning…" else "Clean Aether themes",
                        labelColor = AetherColors.Red,
                        enabled = !isBusy,
                        onClick = onCleanAetherThemes
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                AetherSection {
                    val logSummary = when {
                        showConsoleLog -> "Hide"
                        consoleEntries.isEmpty() -> "Empty"
                        consoleEntries.size == 1 -> "1 entry"
                        else -> "${consoleEntries.size} entries"
                    }
                    AetherActionRow(
                        label = "Console log",
                        trailingText = logSummary,
                        showChevron = !showConsoleLog,
                        onClick = { showConsoleLog = !showConsoleLog }
                    )

                    AnimatedVisibility(
                        visible = showConsoleLog,
                        enter = fadeIn(AetherMotion.expressiveEffectsSpring()) +
                            expandVertically(AetherMotion.expressiveSpatialSpring()),
                        exit = fadeOut(AetherMotion.expressiveEffectsSpring()) +
                            shrinkVertically(AetherMotion.expressiveSpatialSpring())
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(148.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                if (consoleEntries.isEmpty()) {
                                    Text(
                                        text = "No log entries yet.",
                                        style = AetherTypography.Mono.copy(color = AetherColors.LabelTertiary),
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                } else {
                                    LazyColumn(
                                        state = consoleState,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        items(
                                            items = consoleEntries,
                                            key = { it.id },
                                            contentType = { "console_line" }
                                        ) { entry ->
                                            val color = when (entry.level) {
                                                ConsoleLevel.SUCCESS -> AetherColors.Green
                                                ConsoleLevel.ERROR -> AetherColors.Red
                                                ConsoleLevel.COMMAND -> MaterialTheme.colorScheme.onSurface
                                                ConsoleLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Text(
                                                text = entry.text,
                                                style = AetherTypography.Mono.copy(color = color)
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AetherButton(
                                    label = "Copy log",
                                    style = AetherButtonStyle.TONAL,
                                    enabled = consoleEntries.isNotEmpty(),
                                    onClick = onCopyConsole,
                                    modifier = Modifier.weight(1f)
                                )
                                AetherButton(
                                    label = "Clear",
                                    style = AetherButtonStyle.OUTLINED,
                                    enabled = consoleEntries.isNotEmpty(),
                                    onClick = onClearConsole,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
            if (scrollState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(22.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainerLow)
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun StoreThemesSheet(
    visible: Boolean,
    isScanning: Boolean,
    entries: List<StoreThemeEntry>,
    errorMessage: String?,
    extractingLocalId: String?,
    extractProgress: String,
    onRefresh: () -> Unit,
    onImportTheme: (StoreThemeEntry) -> Unit,
    onDismiss: () -> Unit
) {
    AetherModalSheet(
        visible = visible,
        title = "Store themes",
        onDismiss = {
            if (extractingLocalId == null) onDismiss()
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                extractingLocalId != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                            Text(
                                text = "Extracting theme…",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = extractProgress.ifBlank { "Repacking unencrypted modules to .mtz…" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                isScanning -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        Text(
                            text = "Scanning Xiaomi Theme Store downloads…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                !errorMessage.isNullOrBlank() -> {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    AetherButton(
                        label = "Retry scan",
                        style = AetherButtonStyle.TONAL,
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                entries.isEmpty() -> {
                    Text(
                        text = "No downloaded Xiaomi Theme Store themes found. Download one from the Themes app first, then refresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    AetherButton(
                        label = "Refresh",
                        style = AetherButtonStyle.TONAL,
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                else -> {
                    Text(
                        text = "Tap a theme to extract unencrypted modules into your Aether library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AetherSection {
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            itemsIndexed(
                                items = entries,
                                key = { _, entry -> entry.localId },
                                contentType = { _, _ -> "store_theme_row" }
                            ) { idx, entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .semantics(mergeDescendants = true) { role = Role.Button }
                                        .tactileClick(pressedScale = 0.98f) { onImportTheme(entry) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = entry.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val sizeText = StoreThemeExtractor.formatSize(entry.totalSizeBytes)
                                        Text(
                                            text = "${entry.author} · ${entry.modules.size} modules · $sizeText",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Import",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                if (idx < entries.lastIndex) {
                                    AetherDivider(startIndent = true)
                                }
                            }
                        }
                    }
                    AetherButton(
                        label = "Refresh list",
                        style = AetherButtonStyle.TONAL,
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun AddThemeActionSheet(
    visible: Boolean,
    shizukuConnected: Boolean,
    onCreateNew: () -> Unit,
    onImportFile: () -> Unit,
    onExtractStore: () -> Unit,
    onDismiss: () -> Unit
) {
    AetherModalSheet(
        visible = visible,
        title = "Add theme",
        onDismiss = onDismiss
    ) {
        AetherSection {
            AetherActionRow(
                label = "Create icon pack",
                labelColor = AetherColors.Accent,
                trailingText = "MTZ Studio",
                showChevron = true,
                onClick = onCreateNew
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Import .mtz file",
                showChevron = true,
                onClick = onImportFile
            )
            AetherDivider(startIndent = true)
            AetherActionRow(
                label = "Extract from Theme Store",
                trailingText = if (shizukuConnected) null else "Shizuku",
                showChevron = true,
                onClick = onExtractStore
            )
        }
    }
}
