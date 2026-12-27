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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import dev.aether.core.designsystem.components.HairlineDivider
import dev.aether.core.designsystem.components.IosActionRow
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosPillButton
import dev.aether.core.designsystem.components.IosToggleRow
import dev.aether.core.designsystem.components.IosValueRow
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
    private val cache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(path: String): Bitmap? = cache.get(path)?.takeUnless { it.isRecycled }

    fun invalidateAll() {
        cache.evictAll()
    }

    suspend fun load(path: String, maxDimPx: Int = 440): Bitmap? {
        get(path)?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext null
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sample = 1
                while (maxSide / sample > maxDimPx) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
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

    var uniquePaths by remember(previewPaths) { mutableStateOf(previewPaths) }
    LaunchedEffect(previewPaths) {
        if (previewPaths.size > 1) {
            uniquePaths = withContext(Dispatchers.IO) {
                val seen = hashSetOf<String>()
                previewPaths.filter { path ->
                    val file = File(path)
                    if (!file.isFile) return@filter false
                    val fp = runCatching {
                        val bytes = file.readBytes()
                        val crc = CRC32().apply { update(bytes) }.value
                        "${bytes.size}:$crc"
                    }.getOrDefault(path)
                    seen.add(fp)
                }
            }
        }
    }

    if (uniquePaths.isEmpty()) return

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

@Composable
private fun ThemePreviewThumb(
    path: String,
    width: Dp,
    height: Dp,
    cornerRadius: Dp
) {
    val cached = remember(path) { ThemePreviewBitmapCache.get(path) }
    var bitmap by remember(path) { mutableStateOf(cached) }
    val alpha by animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (cached != null) 0 else 160),
        label = "themeThumbAlpha"
    )

    LaunchedEffect(path) {
        if (bitmap == null) {
            bitmap = ThemePreviewBitmapCache.load(path)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(shape)
            .background(AetherColors.SurfaceLowest)
            .border(0.5.dp, AetherColors.Hairline, shape)
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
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
    LaunchedEffect(displayTheme?.filePath, theme != null) {
        val path = displayTheme?.filePath ?: return@LaunchedEffect
        if (theme == null) return@LaunchedEffect
        val detected = withContext(Dispatchers.IO) {
            mtzContainsAetherWidgets(File(path))
        }
        hasBundledWidgets = detected
    }

    IosModalSheet(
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
                BasicText(
                    text = metaSummary,
                    style = AetherTypography.Caption,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            IosPillButton(
                label = if (isBusy) "Applying Theme…" else "Apply Theme",
                containerColor = AetherColors.Accent,
                contentColor = AetherColors.OnAccent,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                onClick = onStage
            )

            Spacer(modifier = Modifier.height(14.dp))

            IosGroupedSection {
                IosActionRow(
                    label = "Edit in MTZ Studio",
                    labelColor = AetherColors.LabelPrimary,
                    showChevron = true,
                    enabled = !isBusy,
                    onClick = onEditInStudio
                )
                if (hasBundledWidgets && onRestoreWidgets != null) {
                    HairlineDivider(startIndent = true)
                    IosActionRow(
                        label = "Restore Bundled Widgets",
                        labelColor = AetherColors.Accent,
                        trailingText = "Missing only",
                        enabled = !isBusy,
                        onClick = onRestoreWidgets
                    )
                }
                HairlineDivider(startIndent = true)
                IosActionRow(
                    label = "Download .mtz",
                    labelColor = AetherColors.LabelPrimary,
                    trailingText = "Downloads",
                    enabled = !isBusy,
                    onClick = onDownloadMtz
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            IosGroupedSection {
                IosActionRow(
                    label = "Delete",
                    labelColor = AetherColors.Red,
                    enabled = !isBusy,
                    onClick = onDelete
                )
            }
        }
    }
}

private fun mtzContainsAetherWidgets(mtzFile: File): Boolean {
    if (!mtzFile.isFile) return false
    return runCatching {
        ZipFile(mtzFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val norm = entry.name.replace('\\', '/').trimStart('/').lowercase(Locale.US)
                if (norm.startsWith("aether_widgets/")) {
                    val rel = norm.substring("aether_widgets/".length).trimStart('/')
                    if (rel.isNotEmpty() && !rel.startsWith("._") && rel != ".ds_store") {
                        return@use true
                    }
                }
            }
            false
        }
    }.getOrDefault(false)
}

@Composable
fun ThemeConsoleSheet(
    visible: Boolean,
    config: ThemeEngineConfig,
    guardState: ThemeGuardSnapshot,
    isGuardToggling: Boolean,
    consoleEntries: List<ConsoleEntry>,
    isBusy: Boolean,
    shizukuStatusLabel: String = "Inactive",
    onOpenShizuku: () -> Unit = {},
    updateStatusLabel: String = "",
    hasAvailableUpdate: Boolean = false,
    isCheckingUpdates: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onToggleGuard: (Boolean) -> Unit,
    onOpenGuardSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onCreateNewIconPack: () -> Unit,
    onOpenThemeManager: () -> Unit,
    onCreateApplyMeCloneChange: (Boolean) -> Unit,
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

    IosModalSheet(
        visible = visible,
        title = "Themes & Guard",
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
                IosGroupedSection {
                    IosActionRow(
                        label = "Shizuku",
                        labelColor = AetherColors.LabelPrimary,
                        trailingText = shizukuStatusLabel,
                        trailingDotColor = if (shizukuStatusLabel.equals("Connected", ignoreCase = true)) {
                            AetherColors.Green
                        } else {
                            null
                        },
                        showChevron = true,
                        onClick = onOpenShizuku
                    )
                    HairlineDivider(startIndent = true)
                    IosActionRow(
                        label = when {
                            isCheckingUpdates -> "Checking for Updates…"
                            hasAvailableUpdate -> "Update Available"
                            else -> "Check for Updates"
                        },
                        labelColor = if (hasAvailableUpdate) AetherColors.Accent else AetherColors.LabelPrimary,
                        trailingText = updateStatusLabel.ifBlank { null },
                        showChevron = !isCheckingUpdates,
                        enabled = !isCheckingUpdates,
                        onClick = onCheckForUpdates
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                IosGroupedSection(title = "Theme Guard") {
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
                    IosToggleRow(
                        label = if (isGuardToggling) "Theme Guard…" else "Theme Guard",
                        subtitle = guardStatusText,
                        subtitleColor = if (guardState.isActive) AetherColors.Green else AetherColors.LabelSecondary,
                        statusDotColor = guardDotColor,
                        checked = guardState.isActive,
                        enabled = !isGuardToggling,
                        onCheckedChange = onToggleGuard
                    )
                    HairlineDivider(startIndent = true)
                    IosActionRow(
                        label = "Notification Settings",
                        labelColor = AetherColors.LabelPrimary,
                        showChevron = true,
                        onClick = onOpenGuardSettings
                    )
                    HairlineDivider(startIndent = true)
                    IosActionRow(
                        label = "Background Autostart",
                        labelColor = AetherColors.LabelPrimary,
                        showChevron = true,
                        onClick = onOpenBatterySettings
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                IosGroupedSection(title = "MTZ Studio") {
                    IosActionRow(
                        label = "Create New Icon Pack (.mtz)",
                        labelColor = AetherColors.Accent,
                        showChevron = true,
                        onClick = onCreateNewIconPack
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                IosGroupedSection(title = "Staging") {
                    IosToggleRow(
                        label = "(Apply me) Clone",
                        checked = config.createApplyMeClone,
                        onCheckedChange = onCreateApplyMeCloneChange
                    )
                    HairlineDivider(startIndent = true)
                    IosActionRow(
                        label = "Open Xiaomi Themes App",
                        labelColor = AetherColors.LabelPrimary,
                        showChevron = true,
                        onClick = onOpenThemeManager
                    )
                    HairlineDivider(startIndent = true)
                    IosActionRow(
                        label = if (isBusy) "Cleaning…" else "Clean Aether Themes",
                        labelColor = AetherColors.Red,
                        enabled = !isBusy,
                        onClick = onCleanAetherThemes
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                IosGroupedSection {
                    val logSummary = when {
                        showConsoleLog -> "Hide"
                        consoleEntries.isEmpty() -> "Empty"
                        consoleEntries.size == 1 -> "1 entry"
                        else -> "${consoleEntries.size} entries"
                    }
                    IosActionRow(
                        label = "Console Log",
                        labelColor = AetherColors.LabelPrimary,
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
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(AetherColors.SurfaceLowest)
                                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                if (consoleEntries.isEmpty()) {
                                    BasicText(
                                        text = "No log entries yet.",
                                        style = AetherTypography.Mono.copy(color = AetherColors.LabelTertiary),
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                } else {
                                    LazyColumn(
                                        state = consoleState,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        items(items = consoleEntries, key = { it.id }) { entry ->
                                            val color = when (entry.level) {
                                                ConsoleLevel.SUCCESS -> AetherColors.Green
                                                ConsoleLevel.ERROR -> AetherColors.Red
                                                ConsoleLevel.COMMAND -> AetherColors.LabelPrimary
                                                ConsoleLevel.INFO -> AetherColors.LabelPrimary.copy(alpha = 0.78f)
                                            }
                                            BasicText(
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
                                IosPillButton(
                                    label = "Copy Log",
                                    containerColor = AetherColors.SurfaceTertiary,
                                    contentColor = AetherColors.LabelPrimary,
                                    enabled = consoleEntries.isNotEmpty(),
                                    onClick = onCopyConsole,
                                    modifier = Modifier.weight(1f)
                                )
                                IosPillButton(
                                    label = "Clear",
                                    containerColor = AetherColors.SurfaceTertiary,
                                    contentColor = AetherColors.LabelSecondary,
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
                                listOf(Color.Transparent, AetherColors.SurfaceElevated)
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
    IosModalSheet(
        visible = visible,
        title = "Store Themes",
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
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BasicText(
                                text = "Extracting Theme…",
                                style = AetherTypography.BodyMedium.copy(
                                    color = AetherColors.LabelPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            BasicText(
                                text = extractProgress.ifBlank { "Repacking unencrypted modules to .mtz…" },
                                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                            )
                        }
                    }
                }

                isScanning -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = "Scanning Xiaomi Theme Store downloads…",
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.LabelSecondary,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }

                !errorMessage.isNullOrBlank() -> {
                    BasicText(
                        text = errorMessage,
                        style = AetherTypography.Caption.copy(color = AetherColors.Red),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    IosPillButton(
                        label = "Retry Scan",
                        containerColor = AetherColors.SurfaceTertiary,
                        contentColor = AetherColors.LabelPrimary,
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                entries.isEmpty() -> {
                    BasicText(
                        text = "No downloaded Xiaomi Theme Store themes found. Download one from the Themes app first, then refresh.",
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    IosPillButton(
                        label = "Refresh",
                        containerColor = AetherColors.SurfaceTertiary,
                        contentColor = AetherColors.LabelPrimary,
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                else -> {
                    BasicText(
                        text = "Tap a theme to extract unencrypted modules into your Aether Library.",
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                    )
                    IosGroupedSection {
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            itemsIndexed(items = entries, key = { _, entry -> entry.localId }) { idx, entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 54.dp)
                                        .semantics(mergeDescendants = true) { role = Role.Button }
                                        .tactileClick(pressedScale = 0.98f) { onImportTheme(entry) }
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        BasicText(
                                            text = entry.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = AetherTypography.BodyMedium.copy(
                                                color = AetherColors.LabelPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                        val sizeText = StoreThemeExtractor.formatSize(entry.totalSizeBytes)
                                        BasicText(
                                            text = "${entry.author} · ${entry.modules.size} modules · $sizeText",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = AetherTypography.TabLabel.copy(color = AetherColors.LabelSecondary)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(AetherColors.Accent)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        BasicText(
                                            text = "Import",
                                            style = AetherTypography.Caption.copy(
                                                color = AetherColors.OnAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                                if (idx < entries.lastIndex) {
                                    HairlineDivider(startIndent = true)
                                }
                            }
                        }
                    }
                    IosPillButton(
                        label = "Refresh List",
                        containerColor = AetherColors.SurfaceTertiary,
                        contentColor = AetherColors.LabelPrimary,
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
