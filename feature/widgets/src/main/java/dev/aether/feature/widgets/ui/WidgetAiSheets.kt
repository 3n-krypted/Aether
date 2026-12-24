package dev.aether.feature.widgets.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aether.core.designsystem.components.AetherBannerTone
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.IosGroupedSection
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.components.IosPillButton
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.core.storage.ai.AiStudioConfigStore
import dev.aether.core.storage.ai.GeminiRestClient
import dev.aether.feature.widgets.ai.WidgetAiAssistant
import dev.aether.feature.widgets.ai.WidgetAiDraft
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetStyleOverride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val EDIT_QUICK_PROMPTS = listOf(
    "Match active wallpaper",
    "Remove progress bar & timestamps",
    "Warm ivory #E1E0DC minimalist",
    "Fix overlapping text spacing",
    "Borderless floating editorial"
)

@Composable
fun AiStudioSettingsSheet(
    visible: Boolean,
    store: AiStudioConfigStore,
    onBanner: (String, AetherBannerTone) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.lastSettings)

    var keyDraft by remember { mutableStateOf("") }
    var revealKey by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    LaunchedEffect(visible, settings.apiKey) {
        if (visible) {
            keyDraft = settings.apiKey
            statusText = null
            statusIsError = false
        }
    }

    IosModalSheet(
        visible = visible,
        title = "Google AI Studio",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            IosGroupedSection(title = "BYOK API Key") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (settings.hasApiKey) AetherColors.Green else AetherColors.Orange)
                            )
                            BasicText(
                                text = if (settings.hasApiKey) {
                                    "Saved (${settings.maskedKey()})"
                                } else {
                                    "No API key saved"
                                },
                                style = AetherTypography.Caption.copy(
                                    color = if (settings.hasApiKey) AetherColors.LabelPrimary else AetherColors.LabelSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AetherColors.SurfaceTertiary)
                                .tactileClick(pressedScale = 0.95f) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }.onFailure {
                                        onBanner("Open aistudio.google.com/apikey in browser", AetherBannerTone.INFO)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BasicText(
                                text = "Get Key",
                                style = AetherTypography.TabLabel.copy(
                                    color = AetherColors.Accent,
                                    fontSize = 11.sp
                                )
                            )
                            AetherIcon(
                                imageVector = Icons.Rounded.OpenInNew,
                                tint = AetherColors.Accent,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AetherColors.SurfaceElevated)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (keyDraft.isEmpty()) {
                                BasicText(
                                    text = "Paste AIza… key from AI Studio",
                                    style = AetherTypography.Mono.copy(color = AetherColors.LabelTertiary)
                                )
                            }
                            BasicTextField(
                                value = keyDraft,
                                onValueChange = { keyDraft = it.trim() },
                                singleLine = true,
                                cursorBrush = SolidColor(AetherColors.Accent),
                                visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                                textStyle = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .tactileClick { revealKey = !revealKey },
                            contentAlignment = Alignment.Center
                        ) {
                            AetherIcon(
                                imageVector = if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                tint = AetherColors.LabelSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiCompactChip(
                            label = "Paste",
                            icon = Icons.Rounded.ContentPaste,
                            selected = false,
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                if (clip.isBlank()) {
                                    statusText = "Clipboard is empty."
                                    statusIsError = true
                                } else {
                                    haptics.tick()
                                    keyDraft = clip
                                    statusText = "Key pasted from clipboard."
                                    statusIsError = false
                                }
                            }
                        )
                        if (keyDraft.isNotBlank() || settings.hasApiKey) {
                            AiCompactChip(
                                label = "Clear Key",
                                icon = Icons.Rounded.Close,
                                selected = false,
                                onClick = {
                                    haptics.tick()
                                    keyDraft = ""
                                    scope.launch {
                                        store.clearApiKey()
                                        statusText = "API key cleared."
                                        statusIsError = false
                                    }
                                }
                            )
                        }
                    }

                    BasicText(
                        text = "Encrypted locally with Android Keystore. Requests go directly from your phone to Google AI Studio.",
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.LabelTertiary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    )
                }
            }

            if (!statusText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (statusIsError) AetherColors.Red.copy(alpha = 0.14f)
                            else AetherColors.Green.copy(alpha = 0.14f)
                        )
                        .border(
                            0.5.dp,
                            if (statusIsError) AetherColors.Red.copy(alpha = 0.4f)
                            else AetherColors.Green.copy(alpha = 0.4f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    BasicText(
                        text = statusText.orEmpty(),
                        style = AetherTypography.Caption.copy(
                            color = if (statusIsError) AetherColors.Red else AetherColors.Green,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IosPillButton(
                    label = if (isTesting) "Testing…" else "Test & Save",
                    icon = Icons.Rounded.Check,
                    containerColor = AetherColors.Accent,
                    contentColor = AetherColors.OnAccent,
                    enabled = !isTesting && keyDraft.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val keyToTest = keyDraft.trim()
                        isTesting = true
                        statusText = null
                        statusIsError = false
                        scope.launch {
                            store.saveApiKey(keyToTest)
                            store.saveModelId(AiStudioConfigStore.DEFAULT_MODEL)
                            val res = GeminiRestClient.verifyModelAccess(
                                apiKey = keyToTest,
                                modelId = AiStudioConfigStore.DEFAULT_MODEL
                            )
                            isTesting = false
                            res.onSuccess {
                                haptics.confirm()
                                val msg = "Google AI Studio connected"
                                statusText = msg
                                statusIsError = false
                                onBanner(msg, AetherBannerTone.SUCCESS)
                            }.onFailure { err ->
                                statusText = err.message ?: "Connection failed"
                                statusIsError = true
                            }
                        }
                    }
                )

                IosPillButton(
                    label = "Save",
                    containerColor = AetherColors.SurfaceTertiary,
                    contentColor = AetherColors.LabelPrimary,
                    enabled = !isTesting,
                    onClick = {
                        val keyToSave = keyDraft.trim()
                        scope.launch {
                            store.saveApiKey(keyToSave)
                            store.saveModelId(AiStudioConfigStore.DEFAULT_MODEL)
                            haptics.confirm()
                            onBanner("AI Studio key saved", AetherBannerTone.SUCCESS)
                            onDismiss()
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun WidgetAiAssistantSheet(
    visible: Boolean,
    repository: WidgetRepository,
    currentBundle: WidgetBundleRecord,
    currentPresetJson: String? = null,
    wallpaperBitmap: Bitmap? = null,
    paletteSummary: String? = null,
    styleOverride: WidgetStyleOverride = WidgetStyleOverride(),
    toggleStates: Map<String, Boolean> = emptyMap(),
    canUndoLastAiEdit: Boolean = false,
    onUndoLastAiEdit: () -> Unit = {},
    onOpenAiSettings: () -> Unit,
    onApplyToCurrent: (String) -> Unit,
    onOpenInJsonEditor: ((String) -> Unit)? = null,
    onSavedNewWidget: (WidgetBundleRecord, Boolean) -> Unit,
    onBanner: (String, AetherBannerTone) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberAetherHaptics()
    val aiSettings by repository.aiStore.settings.collectAsStateWithLifecycle(initialValue = repository.aiStore.lastSettings)

    var includeWallpaper by remember(currentBundle.id) { mutableStateOf(true) }
    var promptText by remember(currentBundle.id) { mutableStateOf("") }

    var isGenerating by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<WidgetAiDraft?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSavingNew by remember { mutableStateOf(false) }
    val sheetScrollState = rememberScrollState()

    val hasWallpaperContext = (wallpaperBitmap != null && !wallpaperBitmap.isRecycled) || !paletteSummary.isNullOrBlank()

    LaunchedEffect(draft, previewBitmap) {
        if (draft != null) {
            delay(80L)
            if (sheetScrollState.maxValue > 0) {
                sheetScrollState.animateScrollTo(sheetScrollState.maxValue)
            }
        }
    }

    LaunchedEffect(visible) {
        if (!visible) {
            activeJob?.cancel()
            activeJob = null
            isGenerating = false
        }
    }

    LaunchedEffect(draft, styleOverride, toggleStates) {
        val currentDraft = draft
        if (currentDraft == null) {
            val old = previewBitmap
            previewBitmap = null
            old?.takeUnless { it.isRecycled }?.recycle()
            return@LaunchedEffect
        }
        val rendered = withContext(Dispatchers.Default) {
            val p = currentDraft.report.preset
            val aspect = (p.canvas.width / p.canvas.height.coerceAtLeast(1f)).coerceIn(0.85f, 3.8f)
            val targetW = 720
            val targetH = (targetW / aspect).roundToInt().coerceIn(170, 720)
            val bundleDir = File(currentBundle.bundleDirPath)
            val safeDir = if (bundleDir.exists()) bundleDir else File(".")
            repository.renderer.render(
                preset = p,
                bundleDir = safeDir,
                targetWidthPx = targetW,
                targetHeightPx = targetH,
                toggleStates = toggleStates,
                styleOverride = styleOverride,
                fillTargetBounds = false,
                useCachedSnapshot = true
            )
        }
        val old = previewBitmap
        previewBitmap = rendered
        old?.takeUnless { it.isRecycled }?.recycle()
    }

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
            previewBitmap?.takeUnless { it.isRecycled }?.recycle()
        }
    }

    val launchGenerate = {
        val prompt = promptText.trim()
        if (!aiSettings.hasApiKey) {
            errorMessage = "Connect your Google AI Studio API key first."
        } else if (prompt.isBlank()) {
            errorMessage = "Describe what you want to change."
        } else {
            activeJob?.cancel()
            errorMessage = null
            isGenerating = true
            val useWall = includeWallpaper && hasWallpaperContext

            activeJob = scope.launch {
                val wallJpeg = if (useWall) {
                    WidgetAiAssistant.encodeWallpaperForVision(wallpaperBitmap)
                } else {
                    null
                }
                val paletteCtx = if (useWall) paletteSummary else null
                val baseJson = currentPresetJson?.takeIf { it.isNotBlank() }
                    ?: repository.readPresetJson(currentBundle).orEmpty()

                val res = WidgetAiAssistant.editWidget(
                    repository = repository,
                    apiKey = aiSettings.apiKey,
                    modelId = aiSettings.modelId,
                    currentJson = baseJson,
                    widgetName = currentBundle.name,
                    userInstruction = prompt,
                    wallpaperPaletteSummary = paletteCtx,
                    wallpaperJpeg = wallJpeg
                )

                isGenerating = false
                res.onSuccess { generated ->
                    haptics.confirm()
                    draft = generated
                    errorMessage = null
                }.onFailure { err ->
                    errorMessage = err.message ?: "AI edit failed."
                }
            }
        }
    }

    IosModalSheet(
        visible = visible,
        title = "AI Widget Studio",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 590.dp)
                .verticalScroll(sheetScrollState)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!aiSettings.hasApiKey) {
                IosGroupedSection {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BasicText(
                            text = "Bring Your Own Google AI Studio Key",
                            style = AetherTypography.BodyMedium
                        )
                        BasicText(
                            text = "Connect your Google AI Studio API key to edit widget layouts, fix overlaps, and style widgets matched to your wallpaper.",
                            style = AetherTypography.Caption
                        )
                        IosPillButton(
                            label = "Configure API Key",
                            icon = Icons.Rounded.Key,
                            containerColor = AetherColors.Accent,
                            contentColor = AetherColors.OnAccent,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.tick()
                                onOpenAiSettings()
                            }
                        )
                    }
                }
            } else {
                // Pinned controls: Match Wallpaper toggle and Undo AI (row is skipped when both are absent)
                if (hasWallpaperContext || canUndoLastAiEdit) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (hasWallpaperContext) {
                            AiCompactChip(
                                label = "Match Wallpaper",
                                icon = Icons.Rounded.Wallpaper,
                                selected = includeWallpaper,
                                onClick = {
                                    haptics.tick()
                                    includeWallpaper = !includeWallpaper
                                }
                            )
                        }
                        if (canUndoLastAiEdit) {
                            AiCompactChip(
                                label = "Undo AI",
                                icon = Icons.Rounded.Undo,
                                selected = false,
                                onClick = {
                                    haptics.tick()
                                    onUndoLastAiEdit()
                                }
                            )
                        }
                    }
                }

                // Scrollable quick-prompt presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EDIT_QUICK_PROMPTS.forEach { suggestion ->
                        AiCompactChip(
                            label = suggestion,
                            selected = false,
                            onClick = {
                                haptics.tick()
                                promptText = suggestion
                                errorMessage = null
                            }
                        )
                    }
                }

                // Prompt Input Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 84.dp, max = 148.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (promptText.isEmpty()) {
                        BasicText(
                            text = "Describe changes… e.g. remove progress bar, tighten date gap, use warm ivory text",
                            style = AetherTypography.Body.copy(
                                color = AetherColors.LabelTertiary,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            )
                        )
                    }
                    BasicTextField(
                        value = promptText,
                        onValueChange = { if (it.length <= 1200) promptText = it },
                        cursorBrush = SolidColor(AetherColors.Accent),
                        textStyle = AetherTypography.Body.copy(
                            color = AetherColors.LabelPrimary,
                            fontSize = 14.sp,
                            lineHeight = 19.sp
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Generate / Cancel Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IosPillButton(
                        label = if (isGenerating) "Generating…" else "Generate Edit",
                        icon = Icons.Rounded.AutoAwesome,
                        containerColor = AetherColors.Accent,
                        contentColor = AetherColors.OnAccent,
                        enabled = !isGenerating && promptText.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = launchGenerate
                    )
                    if (isGenerating) {
                        IosPillButton(
                            label = "Cancel",
                            containerColor = AetherColors.SurfaceTertiary,
                            contentColor = AetherColors.LabelPrimary,
                            onClick = {
                                activeJob?.cancel()
                                activeJob = null
                                isGenerating = false
                            }
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AetherColors.Red.copy(alpha = 0.14f))
                            .border(0.5.dp, AetherColors.Red.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        BasicText(
                            text = errorMessage.orEmpty(),
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.Red,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }

                // Live Preview & Safe Apply Card
                val activeDraft = draft
                if (activeDraft != null) {
                    val preset = activeDraft.report.preset
                    val ratio = (preset.canvas.width / preset.canvas.height.coerceAtLeast(1f)).coerceIn(0.85f, 3.6f)
                    IosGroupedSection(title = "AI Preview") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 188.dp)
                                    .aspectRatio(ratio)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AetherColors.SurfaceLowest)
                                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                val bmp = previewBitmap
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    BasicText(
                                        text = "Rendering preview…",
                                        style = AetherTypography.Caption
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    BasicText(
                                        text = preset.name.ifBlank { "AI Widget" },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = AetherTypography.BodyMedium
                                    )
                                    val infoLine = buildString {
                                        append("${preset.canvas.width.roundToInt()}×${preset.canvas.height.roundToInt()}")
                                        append(" · ${preset.layers.size} layers")
                                        if (activeDraft.report.skippedLayers > 0) {
                                            append(" · ${activeDraft.report.skippedLayers} skipped")
                                        }
                                    }
                                    BasicText(
                                        text = infoLine,
                                        style = AetherTypography.Caption
                                    )
                                }
                                if (onOpenInJsonEditor != null) {
                                    AiCompactChip(
                                        label = "JSON",
                                        icon = Icons.Rounded.Code,
                                        selected = false,
                                        onClick = {
                                            haptics.tick()
                                            onOpenInJsonEditor(activeDraft.prettyJson)
                                        }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IosPillButton(
                                    label = "Apply to Widget",
                                    icon = Icons.Rounded.Check,
                                    containerColor = AetherColors.Accent,
                                    contentColor = AetherColors.OnAccent,
                                    enabled = !isSavingNew,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptics.confirm()
                                        onApplyToCurrent(activeDraft.prettyJson)
                                    }
                                )
                                IosPillButton(
                                    label = if (isSavingNew) "Saving…" else "Save Copy",
                                    containerColor = AetherColors.SurfaceTertiary,
                                    contentColor = AetherColors.LabelPrimary,
                                    enabled = !isSavingNew,
                                    onClick = {
                                        isSavingNew = true
                                        scope.launch {
                                            val res = repository.importJsonStringWithReport(activeDraft.prettyJson)
                                            isSavingNew = false
                                            res.onSuccess { outcome ->
                                                haptics.confirm()
                                                onSavedNewWidget(outcome.record, false)
                                            }.onFailure { err ->
                                                onBanner(err.message ?: "Save failed", AetherBannerTone.ERROR)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiCompactChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) AetherColors.Accent else AetherColors.SurfaceTertiary)
            .border(
                0.5.dp,
                if (selected) AetherColors.Accent else AetherColors.Hairline,
                CircleShape
            )
            .tactileClick(pressedScale = 0.95f, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            AetherIcon(
                imageVector = icon,
                tint = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                modifier = Modifier.size(13.dp)
            )
        }
        BasicText(
            text = label,
            maxLines = 1,
            style = AetherTypography.TabLabel.copy(
                color = if (selected) AetherColors.OnAccent else AetherColors.LabelPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}
