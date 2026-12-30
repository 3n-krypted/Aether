package dev.aether.feature.widgets.ui

import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherFilePickerBackend
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.AetherPickerFileItem
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.components.AetherButton
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.data.GoogleFontCategory
import dev.aether.feature.widgets.data.GoogleFontEntry
import dev.aether.feature.widgets.data.GoogleFontFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FontLibraryTab(val label: String) {
    GOOGLE("Google Fonts"),
    LOCAL("Local Files")
}

private enum class LocalFontSortMode(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size")
}

@Composable
internal fun WidgetFontLibrarySheet(
    visible: Boolean,
    backend: AetherFilePickerBackend?,
    onFileSelected: (Uri) -> Unit,
    onOpenSystemPicker: () -> Unit,
    onError: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()

    var activeTab by remember { mutableStateOf(FontLibraryTab.GOOGLE) }

    // Google Fonts state
    var googleQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<GoogleFontCategory?>(null) }
    var selectedWeight by remember { mutableIntStateOf(400) }
    var downloadingFamily by remember { mutableStateOf<String?>(null) }
    var cacheRefreshNonce by remember { mutableIntStateOf(0) }

    // Local Files state
    var localQuery by remember { mutableStateOf("") }
    var localSortMode by remember { mutableStateOf(LocalFontSortMode.NEWEST) }
    var localRefreshNonce by remember { mutableIntStateOf(0) }
    var isScanningLocal by remember { mutableStateOf(false) }
    var stagingLocalPath by remember { mutableStateOf<String?>(null) }
    var localItems by remember { mutableStateOf<List<AetherPickerFileItem>>(emptyList()) }
    var cachedGoogleFontKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isCustomQueryCached by remember { mutableStateOf(false) }

    val isBusy = downloadingFamily != null || stagingLocalPath != null
    val fontExts = remember { setOf("ttf", "otf") }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        googleQuery = ""
        localQuery = ""
        downloadingFamily = null
        stagingLocalPath = null
        cacheRefreshNonce++
    }

    LaunchedEffect(visible, activeTab, backend, localRefreshNonce) {
        if (!visible || activeTab != FontLibraryTab.LOCAL) return@LaunchedEffect
        if (backend == null) {
            localItems = emptyList()
            isScanningLocal = false
            return@LaunchedEffect
        }
        isScanningLocal = true
        localItems = runCatching { backend.scanFiles(fontExts) }.getOrDefault(emptyList())
        isScanningLocal = false
    }

    val filteredGoogleFonts = remember(googleQuery, selectedCategory) {
        val q = GoogleFontFetcher.normalizeFamily(googleQuery).lowercase(Locale.US)
        GoogleFontFetcher.CURATED_FONTS.filter { entry ->
            val catOk = selectedCategory == null || entry.category == selectedCategory
            val qOk = q.isEmpty() ||
                entry.family.lowercase(Locale.US).contains(q) ||
                entry.category.label.lowercase(Locale.US).contains(q)
            catOk && qOk
        }
    }

    val normalizedCustomQuery = remember(googleQuery) { GoogleFontFetcher.normalizeFamily(googleQuery) }
    val exactCuratedMatch = remember(normalizedCustomQuery) {
        if (normalizedCustomQuery.isEmpty()) null
        else GoogleFontFetcher.CURATED_FONTS.firstOrNull {
            it.family.equals(normalizedCustomQuery, ignoreCase = true)
        }
    }
    val showCustomFetchCard = normalizedCustomQuery.isNotEmpty() && exactCuratedMatch == null

    LaunchedEffect(visible, selectedWeight, cacheRefreshNonce, filteredGoogleFonts, normalizedCustomQuery, showCustomFetchCard) {
        if (!visible) return@LaunchedEffect
        val (cachedKeys, customCached) = withContext(Dispatchers.IO) {
            val keys = HashSet<String>(filteredGoogleFonts.size)
            for (entry in filteredGoogleFonts) {
                val eff = when {
                    selectedWeight in entry.weights -> selectedWeight
                    400 in entry.weights -> 400
                    else -> entry.weights.first()
                }
                if (GoogleFontFetcher.isCached(context, entry.family, eff)) {
                    keys.add("${entry.family}|$eff")
                }
            }
            val customHit = showCustomFetchCard &&
                GoogleFontFetcher.isCached(context, normalizedCustomQuery, selectedWeight)
            keys to customHit
        }
        cachedGoogleFontKeys = cachedKeys
        isCustomQueryCached = customCached
    }

    // When a single curated font is highlighted/matched, restrict weight chips to its supported weights.
    val availableWeights = remember(exactCuratedMatch, filteredGoogleFonts, showCustomFetchCard) {
        when {
            showCustomFetchCard -> GoogleFontFetcher.STANDARD_WEIGHTS
            exactCuratedMatch != null -> exactCuratedMatch.weights
            filteredGoogleFonts.size == 1 -> filteredGoogleFonts.first().weights
            else -> GoogleFontFetcher.STANDARD_WEIGHTS
        }
    }

    LaunchedEffect(availableWeights) {
        if (selectedWeight !in availableWeights) {
            selectedWeight = when {
                400 in availableWeights -> 400
                else -> availableWeights.firstOrNull() ?: 400
            }
        }
    }

    val filteredLocalItems = remember(localItems, localQuery, localSortMode) {
        val q = localQuery.trim().lowercase(Locale.US)
        val filtered = if (q.isEmpty()) {
            localItems
        } else {
            localItems.filter {
                it.name.lowercase(Locale.US).contains(q) ||
                    it.parentLabel.lowercase(Locale.US).contains(q)
            }
        }
        when (localSortMode) {
            LocalFontSortMode.NEWEST -> filtered.sortedWith(
                compareByDescending<AetherPickerFileItem> { it.lastModifiedMs }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
            LocalFontSortMode.NAME -> filtered.sortedBy { it.name.lowercase(Locale.US) }
            LocalFontSortMode.SIZE -> filtered.sortedWith(
                compareByDescending<AetherPickerFileItem> { it.sizeBytes }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
        }
    }

    val triggerGoogleFetch: (String, List<Int>?) -> Unit = { family, supportedWeights ->
        if (!isBusy) {
            val effectiveWeight = when {
                supportedWeights.isNullOrEmpty() -> selectedWeight
                selectedWeight in supportedWeights -> selectedWeight
                400 in supportedWeights -> 400
                else -> supportedWeights.first()
            }
            haptics.tick()
            downloadingFamily = family
            scope.launch {
                val res = GoogleFontFetcher.fetchFontFile(context, family, effectiveWeight)
                downloadingFamily = null
                cacheRefreshNonce++
                res.onSuccess { file ->
                    haptics.confirm()
                    onFileSelected(Uri.fromFile(file))
                    onDismiss()
                }.onFailure { err ->
                    onError(err.message ?: "Failed to fetch font '$family'")
                }
            }
        }
    }

    AetherModalSheet(
        visible = visible,
        title = "Import Font",
        onDismiss = { if (!isBusy) onDismiss() }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top 2-tab pill switch: Google Fonts | Local Files
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FontLibraryTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) AetherColors.Accent else Color.Transparent)
                            .tactileClick(enabled = !isBusy, pressedScale = 0.96f) {
                                if (!selected) {
                                    haptics.tick()
                                    activeTab = tab
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = tab.label,
                            maxLines = 1,
                            style = AetherTypography.Caption.copy(
                                color = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            if (activeTab == FontLibraryTab.GOOGLE) {
                // Search / custom family input
                FontSearchBar(
                    query = googleQuery,
                    placeholder = "Search or type any Google Font…",
                    onQueryChange = { googleQuery = it.take(64) },
                    onClear = {
                        haptics.tick()
                        googleQuery = ""
                    }
                )

                // Category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChipPill(
                        label = "All",
                        active = selectedCategory == null,
                        onClick = {
                            if (selectedCategory != null) {
                                haptics.tick()
                                selectedCategory = null
                            }
                        }
                    )
                    GoogleFontCategory.entries.forEach { cat ->
                        FilterChipPill(
                            label = cat.label,
                            active = selectedCategory == cat,
                            onClick = {
                                if (selectedCategory != cat) {
                                    haptics.tick()
                                    selectedCategory = cat
                                }
                            }
                        )
                    }
                }

                // Weight selector chips (restricted to supported weights when a single curated font matches)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    availableWeights.forEach { w ->
                        val active = w == selectedWeight
                        FilterChipPill(
                            label = "${GoogleFontFetcher.weightLabel(w)} $w",
                            active = active,
                            compact = true,
                            onClick = {
                                if (!active) {
                                    haptics.tick()
                                    selectedWeight = w
                                }
                            }
                        )
                    }
                }

                // Custom font fetch card (any font from fonts.google.com)
                if (showCustomFetchCard) {
                    val isFetchingCustom = downloadingFamily.equals(normalizedCustomQuery, ignoreCase = true)
                    val isCustomCached = isCustomQueryCached
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(AetherColors.SelectionTint)
                            .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .tactileClick(enabled = !isBusy, pressedScale = 0.98f) {
                                triggerGoogleFetch(normalizedCustomQuery, null)
                            }
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AetherColors.Accent),
                            contentAlignment = Alignment.Center
                        ) {
                            AetherIcon(
                                imageVector = Icons.Rounded.Download,
                                tint = AetherColors.OnAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            BasicText(
                                text = if (isFetchingCustom) {
                                    "Downloading \"$normalizedCustomQuery\"…"
                                } else {
                                    "Fetch \"$normalizedCustomQuery\" from Google Fonts"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = AetherTypography.BodyCompact.copy(
                                    color = AetherColors.LabelPrimary
                                )
                            )
                            BasicText(
                                text = if (isCustomCached) {
                                    "${GoogleFontFetcher.weightLabel(selectedWeight)} $selectedWeight · Saved offline"
                                } else {
                                    "Weight ${GoogleFontFetcher.weightLabel(selectedWeight)} $selectedWeight · TTF/OTF"
                                },
                                style = AetherTypography.LabelEmphasis.copy(
                                    color = AetherColors.LabelSecondary
                                )
                            )
                        }
                    }
                }

                // Curated font list
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 120.dp, max = 320.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(AetherColors.SurfaceLowest)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(20.dp)),
                    contentAlignment = if (filteredGoogleFonts.isEmpty()) Alignment.Center else Alignment.TopStart
                ) {
                    if (filteredGoogleFonts.isEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
                        ) {
                            AetherIcon(
                                imageVector = Icons.Rounded.TextFields,
                                tint = AetherColors.LabelTertiary,
                                modifier = Modifier.size(22.dp)
                            )
                            BasicText(
                                text = if (showCustomFetchCard) {
                                    "Not in curated list — tap Fetch above to download directly from Google Fonts"
                                } else {
                                    "No fonts match your filter"
                                },
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.LabelSecondary,
                                    textAlign = TextAlign.Center
                                )
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(
                                items = filteredGoogleFonts,
                                key = { it.family },
                                contentType = { "google_font_row" }
                            ) { entry ->
                                val effectiveWeight = when {
                                    selectedWeight in entry.weights -> selectedWeight
                                    400 in entry.weights -> 400
                                    else -> entry.weights.first()
                                }
                                val isCached = "${entry.family}|$effectiveWeight" in cachedGoogleFontKeys
                                val isRowDownloading = downloadingFamily == entry.family
                                GoogleFontRow(
                                    entry = entry,
                                    effectiveWeight = effectiveWeight,
                                    isCached = isCached,
                                    isDownloading = isRowDownloading,
                                    enabled = !isBusy,
                                    onClick = { triggerGoogleFetch(entry.family, entry.weights) }
                                )
                            }
                        }
                    }
                }
            } else {
                // Local Files tab (inline .ttf / .otf browser reusing AetherFilePickerBackend)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                text = ".otf · .ttf",
                                style = AetherTypography.TabLabel.copy(
                                    color = AetherColors.Accent,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        BasicText(
                            text = when {
                                isScanningLocal -> "Scanning…"
                                filteredLocalItems.size == 1 -> "1 file"
                                else -> "${filteredLocalItems.size} files"
                            },
                            style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, CircleShape)
                            .tactileClick(enabled = !isScanningLocal && !isBusy) {
                                haptics.tick()
                                localRefreshNonce++
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.Refresh,
                            tint = AetherColors.LabelSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                FontSearchBar(
                    query = localQuery,
                    placeholder = "Search files or folders…",
                    onQueryChange = { localQuery = it.take(64) },
                    onClear = {
                        haptics.tick()
                        localQuery = ""
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LocalFontSortMode.entries.forEach { mode ->
                        val active = mode == localSortMode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) AetherColors.Accent else AetherColors.SurfaceSecondary)
                                .border(
                                    width = 0.5.dp,
                                    color = if (active) AetherColors.Accent else AetherColors.Hairline,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .tactileClick(pressedScale = 0.96f) {
                                    if (!active) {
                                        haptics.tick()
                                        localSortMode = mode
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = mode.label,
                                style = AetherTypography.LabelEmphasis.copy(
                                    color = if (active) AetherColors.OnAccent else AetherColors.LabelSecondary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 120.dp, max = 300.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(AetherColors.SurfaceLowest)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(20.dp)),
                    contentAlignment = if (isScanningLocal || backend == null || filteredLocalItems.isEmpty()) Alignment.Center else Alignment.TopStart
                ) {
                    when {
                        isScanningLocal -> {
                            BasicText(
                                text = "Scanning device for fonts…",
                                style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                            )
                        }
                        backend == null -> {
                            BasicText(
                                text = "Use the button below to browse your device fonts",
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.LabelSecondary,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                        filteredLocalItems.isEmpty() -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            ) {
                                AetherIcon(
                                    imageVector = Icons.Rounded.Folder,
                                    tint = AetherColors.LabelTertiary,
                                    modifier = Modifier.size(22.dp)
                                )
                                BasicText(
                                    text = if (localQuery.isNotBlank()) "No matching font files" else "No .ttf or .otf files found",
                                    style = AetherTypography.Caption.copy(
                                        color = AetherColors.LabelSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                )
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(
                                    items = filteredLocalItems,
                                    key = { it.absolutePath },
                                    contentType = { "local_font_row" }
                                ) { item ->
                                    val isStaging = stagingLocalPath == item.absolutePath
                                    LocalFontFileRow(
                                        item = item,
                                        isStaging = isStaging,
                                        enabled = !isBusy,
                                        onClick = {
                                            haptics.tick()
                                            stagingLocalPath = item.absolutePath
                                            scope.launch {
                                                val res = backend.stageToUri(item)
                                                stagingLocalPath = null
                                                res.onSuccess { uri ->
                                                    haptics.confirm()
                                                    onFileSelected(uri)
                                                    onDismiss()
                                                }.onFailure { err ->
                                                    onError(err.message ?: "Failed to read selected font")
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                AetherButton(
                    label = "Browse System Picker",
                    enabled = !isBusy,
                    containerColor = AetherColors.SurfaceSecondary,
                    contentColor = AetherColors.LabelPrimary,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptics.tick()
                        onOpenSystemPicker()
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun FontSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(15.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AetherIcon(
            imageVector = Icons.Rounded.Search,
            tint = AetherColors.LabelTertiary,
            modifier = Modifier.size(18.dp)
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                BasicText(
                    text = placeholder,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AetherTypography.TitleCompact.copy(
                        color = AetherColors.LabelTertiary
                    )
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = AetherTypography.TitleCompact.copy(
                    color = AetherColors.LabelPrimary
                ),
                cursorBrush = SolidColor(AetherColors.Accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(AetherColors.SurfaceTertiary)
                    .tactileClick(onClick = onClear),
                contentAlignment = Alignment.Center
            ) {
                AetherIcon(
                    imageVector = Icons.Rounded.Close,
                    tint = AetherColors.LabelSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    active: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(if (compact) 30.dp else 33.dp)
            .clip(CircleShape)
            .background(if (active) AetherColors.Accent else AetherColors.SurfaceSecondary)
            .border(
                width = 0.5.dp,
                color = if (active) AetherColors.Accent else AetherColors.Hairline,
                shape = CircleShape
            )
            .tactileClick(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = if (compact) 11.dp else 13.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            softWrap = false,
            style = AetherTypography.Caption.copy(
                color = if (active) AetherColors.OnAccent else AetherColors.LabelSecondary,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = if (compact) AetherTypography.TabLabel.fontSize else AetherTypography.LabelEmphasis.fontSize
            )
        )
    }
}

@Composable
private fun GoogleFontRow(
    entry: GoogleFontEntry,
    effectiveWeight: Int,
    isCached: Boolean,
    isDownloading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var previewFamily by remember(entry.family, effectiveWeight) { mutableStateOf<FontFamily?>(null) }

    LaunchedEffect(entry.family, effectiveWeight) {
        val loaded = GoogleFontFetcher.fetchPreviewTypeface(context, entry.family, effectiveWeight)
        previewFamily = loaded?.let(::FontFamily)
    }

    val weightSummary = if (entry.weights.size == 1) {
        "${GoogleFontFetcher.weightLabel(entry.weights.first())} only"
    } else {
        "${entry.weights.first()}–${entry.weights.last()}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isDownloading) AetherColors.SelectionTint else AetherColors.SurfaceSecondary)
            .border(
                width = 0.5.dp,
                color = if (isDownloading) AetherColors.Accent.copy(alpha = 0.6f) else AetherColors.Hairline,
                shape = RoundedCornerShape(14.dp)
            )
            .tactileClick(enabled = enabled, pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AetherColors.SurfaceTertiary),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = "Aa",
                style = AetherTypography.BodyMedium.copy(
                    color = AetherColors.LabelPrimary,
                    fontFamily = previewFamily ?: AetherTypography.BodyMedium.fontFamily,
                    fontWeight = if (previewFamily != null) FontWeight.Normal else FontWeight.SemiBold
                )
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BasicText(
                text = entry.family,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.BodyMedium.copy(
                    color = AetherColors.LabelPrimary,
                    fontFamily = previewFamily ?: AetherTypography.BodyMedium.fontFamily,
                    fontWeight = if (previewFamily != null) FontWeight.Normal else FontWeight.Medium
                )
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BasicText(
                    text = if (isDownloading) {
                        "Downloading ${GoogleFontFetcher.weightLabel(effectiveWeight)}…"
                    } else {
                        "${entry.category.label} · $weightSummary"
                    },
                    maxLines = 1,
                    style = AetherTypography.LabelEmphasis.copy(
                        color = if (isDownloading) AetherColors.Accent else AetherColors.LabelSecondary
                    )
                )
                if (previewFamily != null && !isDownloading) {
                    BasicText(
                        text = "· 12:47",
                        maxLines = 1,
                        style = AetherTypography.LabelEmphasis.copy(
                            color = AetherColors.LabelPrimary.copy(alpha = 0.72f),
                            fontFamily = previewFamily
                        )
                    )
                }
            }
        }

        if (isCached && !isDownloading) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AetherColors.Accent.copy(alpha = 0.14f))
                    .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.4f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                BasicText(
                    text = "Saved",
                    style = AetherTypography.TabLabel.copy(
                        color = AetherColors.Accent,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

private object LocalFontTypefaceCache {
    private val cache = LruCache<String, Typeface>(24)
    fun get(path: String): Typeface? = cache.get(path)
    fun put(path: String, typeface: Typeface) {
        cache.put(path, typeface)
    }
}

@Composable
private fun LocalFontFileRow(
    item: AetherPickerFileItem,
    isStaging: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    var previewFamily by remember(item.absolutePath) {
        mutableStateOf(LocalFontTypefaceCache.get(item.absolutePath)?.let(::FontFamily))
    }

    LaunchedEffect(item.absolutePath) {
        if (previewFamily != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            LocalFontTypefaceCache.get(item.absolutePath)?.let { return@withContext it }
            val file = File(item.absolutePath)
            if (file.isFile && file.canRead() && file.length() in 1L..(12L * 1024 * 1024)) {
                runCatching { Typeface.createFromFile(file) }.getOrNull()?.also {
                    LocalFontTypefaceCache.put(item.absolutePath, it)
                }
            } else {
                null
            }
        }
        previewFamily = loaded?.let(::FontFamily)
    }

    val subtitle = remember(item.parentLabel, item.sizeBytes, item.lastModifiedMs, isStaging) {
        if (isStaging) {
            "Importing…"
        } else {
            val sizeLabel = formatFontSize(item.sizeBytes)
            val dateLabel = if (item.lastModifiedMs > 0L) {
                SimpleDateFormat("MMM d", Locale.US).format(Date(item.lastModifiedMs))
            } else {
                ""
            }
            listOf(item.parentLabel, sizeLabel, dateLabel).filter { it.isNotBlank() }.joinToString(" · ")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isStaging) AetherColors.SelectionTint else AetherColors.SurfaceSecondary)
            .border(
                width = 0.5.dp,
                color = if (isStaging) AetherColors.Accent.copy(alpha = 0.6f) else AetherColors.Hairline,
                shape = RoundedCornerShape(14.dp)
            )
            .tactileClick(enabled = enabled, pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AetherColors.SurfaceTertiary),
            contentAlignment = Alignment.Center
        ) {
            if (previewFamily != null) {
                BasicText(
                    text = "Aa",
                    style = AetherTypography.BodyMedium.copy(
                        color = AetherColors.LabelPrimary,
                        fontFamily = previewFamily,
                        fontWeight = FontWeight.Normal
                    )
                )
            } else {
                BasicText(
                    text = item.extension.uppercase(Locale.US).take(3),
                    style = AetherTypography.TabLabel.copy(
                        color = AetherColors.Accent,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BasicText(
                text = item.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.BodyMedium.copy(
                    color = AetherColors.LabelPrimary,
                    fontSize = if (previewFamily != null) AetherTypography.BodyMedium.fontSize else AetherTypography.BodyCompact.fontSize,
                    fontFamily = previewFamily ?: AetherTypography.BodyMedium.fontFamily,
                    fontWeight = if (previewFamily != null) FontWeight.Normal else FontWeight.Medium
                )
            )
            BasicText(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.LabelEmphasis.copy(
                    color = if (isStaging) AetherColors.Accent else AetherColors.LabelSecondary
                )
            )
        }
    }
}

private fun formatFontSize(bytes: Long): String = when {
    bytes <= 0L -> ""
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
}
