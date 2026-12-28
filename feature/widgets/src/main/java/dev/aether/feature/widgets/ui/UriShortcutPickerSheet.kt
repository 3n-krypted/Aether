package dev.aether.feature.widgets.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import dev.aether.feature.widgets.engine.AetherUriCatalog
import dev.aether.feature.widgets.engine.DeepLinkPickerItem
import dev.aether.feature.widgets.engine.TemplateInputKind
import dev.aether.feature.widgets.engine.UriLaunchResult
import dev.aether.feature.widgets.engine.UriShortcutCategory
import dev.aether.feature.widgets.engine.UriTemplateField
import dev.aether.feature.widgets.engine.UriValidationResult
import dev.aether.feature.widgets.engine.WidgetUriLauncher
import dev.aether.feature.widgets.engine.WidgetUriPolicy

private enum class UriPickerTab(val label: String) {
    PRESETS("Presets"),
    CUSTOM("Custom Link")
}

@Composable
internal fun UriShortcutPickerSheet(
    visible: Boolean,
    initialUri: String,
    initialFallbackUri: String?,
    onSelectUri: (uri: String, fallbackUri: String?) -> Unit,
    onClearUri: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberAetherHaptics()

    var activeTab by remember { mutableStateOf(UriPickerTab.PRESETS) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<UriShortcutCategory?>(null) }
    var activeTemplate by remember { mutableStateOf<DeepLinkPickerItem?>(null) }
    var templateValues by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var uriDraft by remember { mutableStateOf("") }
    var fallbackDraft by remember { mutableStateOf("") }
    var testStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    LaunchedEffect(visible, initialUri, initialFallbackUri) {
        if (visible) {
            val cleanInitial = initialUri.trim()
            val cleanFallback = initialFallbackUri?.trim().orEmpty()
            searchQuery = ""
            selectedCategory = null
            activeTemplate = null
            templateValues = emptyMap()
            uriDraft = cleanInitial
            fallbackDraft = cleanFallback
            testStatus = null
            val isDirectPreset = cleanInitial.isNotEmpty() &&
                cleanFallback.isEmpty() &&
                AetherUriCatalog.pickerItems.any { !it.isTemplate && it.targetUri.equals(cleanInitial, ignoreCase = true) }
            activeTab = if (cleanInitial.isNotEmpty() && !isDirectPreset) {
                UriPickerTab.CUSTOM
            } else {
                UriPickerTab.PRESETS
            }
        }
    }

    val availableCategories = remember {
        UriShortcutCategory.entries.filter { cat ->
            AetherUriCatalog.pickerItems.any { it.category == cat }
        }
    }

    val filteredItems = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        AetherUriCatalog.pickerItems.filter { item ->
            val catOk = selectedCategory == null || item.category == selectedCategory
            val qOk = q.isEmpty() ||
                item.label.contains(q, ignoreCase = true) ||
                item.subtitle.contains(q, ignoreCase = true) ||
                item.targetUri.contains(q, ignoreCase = true) ||
                item.keywords.any { it.contains(q, ignoreCase = true) }
            catOk && qOk
        }
    }

    val primaryValidation = remember(uriDraft) {
        WidgetUriPolicy.validate(uriDraft, allowBlank = false)
    }
    val fallbackValidation = remember(fallbackDraft) {
        WidgetUriPolicy.validate(fallbackDraft, allowBlank = true)
    }
    val canApply = primaryValidation.isAllowed && fallbackValidation.isAllowed
    val canTest = primaryValidation.isAllowed && fallbackValidation.isAllowed

    val hasExistingUri = initialUri.trim().isNotEmpty()

    AetherModalSheet(
        visible = visible,
        title = activeTemplate?.label ?: "Deep Links",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val tpl = activeTemplate
            if (tpl != null && tpl.templateSpec != null) {
                // Inline parameterized template form
                val spec = tpl.templateSpec
                val missingRequired = spec.fields.any { f ->
                    f.required && templateValues[f.key].orEmpty().trim().isEmpty()
                }
                val builtUri = remember(tpl, templateValues) {
                    if (missingRequired) "" else spec.buildUri(templateValues)
                }
                val builtValidation = remember(builtUri) {
                    WidgetUriPolicy.validate(builtUri, allowBlank = false)
                }
                val tplReady = !missingRequired && builtValidation.isAllowed

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .tactileClick(pressedScale = 0.98f) {
                            haptics.tick()
                            activeTemplate = null
                            testStatus = null
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        tint = AetherColors.Accent,
                        modifier = Modifier.size(18.dp)
                    )
                    BasicText(
                        text = "Back to Deep Links",
                        style = AetherTypography.Caption.copy(
                            color = AetherColors.Accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BasicText(
                        text = tpl.subtitle,
                        style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    spec.fields.forEachIndexed { idx, field ->
                        TemplateInputBlock(
                            field = field,
                            value = templateValues[field.key].orEmpty(),
                            imeAction = if (idx == spec.fields.lastIndex) ImeAction.Done else ImeAction.Next,
                            onValueChange = { next ->
                                templateValues = templateValues + (field.key to next)
                                testStatus = null
                            },
                            onDone = {
                                if (tplReady) {
                                    haptics.confirm()
                                    onSelectUri(builtUri, null)
                                }
                            }
                        )
                    }

                    if (builtUri.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            BasicText(
                                text = "GENERATED LINK",
                                style = AetherTypography.TabLabel.copy(
                                    color = AetherColors.LabelTertiary,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                            )
                            BasicText(
                                text = builtUri,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = AetherTypography.Mono.copy(
                                    color = AetherColors.LabelSecondary,
                                    fontSize = 11.5.sp
                                )
                            )
                        }
                    }

                    testStatus?.let { (ok, msg) ->
                        TestStatusBanner(ok = ok, message = msg)
                    }

                    ActionButtonsRow(
                        testEnabled = tplReady,
                        applyEnabled = tplReady,
                        applyLabel = spec.ctaLabel,
                        onTest = {
                            haptics.tick()
                            val res = WidgetUriLauncher.launch(
                                context = context,
                                rawUri = builtUri,
                                rawFallbackUri = null,
                                showToastOnError = false
                            )
                            testStatus = res.toStatusPair()
                        },
                        onApply = {
                            haptics.confirm()
                            onSelectUri(builtUri, null)
                        }
                    )
                }
            } else {
                // Segmented switcher (Presets | Custom Link)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AetherColors.SurfaceSecondary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    UriPickerTab.entries.forEach { tab ->
                        val isSelected = tab == activeTab
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) AetherColors.Accent else AetherColors.SurfaceSecondary,
                            animationSpec = AetherMotion.expressiveEffectsSpring(),
                            label = "uriTabBg"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isSelected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                            animationSpec = AetherMotion.expressiveEffectsSpring(),
                            label = "uriTabFg"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(bg)
                                .tactileClick(pressedScale = 0.98f) {
                                    haptics.tick()
                                    activeTab = tab
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = tab.label,
                                style = AetherTypography.Caption.copy(
                                    color = fg,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            )
                        }
                    }
                }

                if (activeTab == UriPickerTab.PRESETS) {
                    // Search field (steady 48dp height)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                            .padding(
                                start = 14.dp,
                                end = if (searchQuery.isNotEmpty()) 2.dp else 14.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.Search,
                            tint = AetherColors.LabelSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                BasicText(
                                    text = "Search deep links…",
                                    style = AetherTypography.Body.copy(color = AetherColors.LabelTertiary)
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                cursorBrush = SolidColor(AetherColors.Accent),
                                textStyle = AetherTypography.Body.copy(color = AetherColors.LabelPrimary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Category filter pills with seamless edge fade
                    val categoryScroll = rememberScrollState()
                    val sheetFadeColor = MaterialTheme.colorScheme.surfaceContainerLow
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(categoryScroll),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CategoryFilterPill(
                                label = "All",
                                selected = selectedCategory == null,
                                onClick = {
                                    haptics.tick()
                                    selectedCategory = null
                                }
                            )
                            availableCategories.forEach { cat ->
                                CategoryFilterPill(
                                    label = cat.label,
                                    selected = selectedCategory == cat,
                                    onClick = {
                                        haptics.tick()
                                        selectedCategory = cat
                                    }
                                )
                            }
                        }
                        if (categoryScroll.canScrollBackward) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(24.dp)
                                    .height(44.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(sheetFadeColor, Color.Transparent)
                                        )
                                    )
                            )
                        }
                        if (categoryScroll.canScrollForward) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(24.dp)
                                    .height(44.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.Transparent, sheetFadeColor)
                                        )
                                    )
                            )
                        }
                    }

                    // Curated presets list
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = 120.dp, max = 320.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(22.dp))
                    ) {
                        if (filteredItems.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BasicText(
                                    text = "No matching deep links",
                                    style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                                )
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .clip(RoundedCornerShape(50))
                                        .tactileClick {
                                            haptics.tick()
                                            activeTab = UriPickerTab.CUSTOM
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicText(
                                        text = "Use Custom Link →",
                                        style = AetherTypography.Caption.copy(
                                            color = AetherColors.Accent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                itemsIndexed(
                                    items = filteredItems,
                                    key = { _, item -> item.id }
                                ) { idx, item ->
                                    val isSelected = !item.isTemplate &&
                                        initialUri.trim().equals(item.targetUri, ignoreCase = true)
                                    val interactionSource = remember { MutableInteractionSource() }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .clickable(
                                                interactionSource = interactionSource,
                                                indication = ripple(color = AetherColors.LabelPrimary)
                                            ) {
                                                if (item.isTemplate) {
                                                    haptics.tick()
                                                    templateValues = emptyMap()
                                                    testStatus = null
                                                    activeTemplate = item
                                                } else if (isSelected && onClearUri != null) {
                                                    haptics.tick()
                                                    onClearUri()
                                                } else {
                                                    haptics.confirm()
                                                    onSelectUri(item.targetUri, null)
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (isSelected) AetherColors.SelectionTint
                                                    else AetherColors.SurfaceElevated
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AetherIcon(
                                                imageVector = pickerItemIcon(item),
                                                tint = if (isSelected) AetherColors.Accent else AetherColors.LabelSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            BasicText(
                                                text = item.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = AetherTypography.BodyMedium.copy(
                                                    color = if (isSelected) AetherColors.Accent else AetherColors.LabelPrimary
                                                )
                                            )
                                            BasicText(
                                                text = item.subtitle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = AetherTypography.TabLabel.copy(
                                                    color = AetherColors.LabelTertiary,
                                                    fontWeight = FontWeight.Normal
                                                )
                                            )
                                        }

                                        when {
                                            isSelected -> Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(AetherColors.Accent),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AetherIcon(
                                                    imageVector = Icons.Rounded.Check,
                                                    tint = AetherColors.OnAccent,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            item.isTemplate -> AetherIcon(
                                                imageVector = Icons.Rounded.ChevronRight,
                                                tint = AetherColors.LabelTertiary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    if (idx < filteredItems.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp)
                                                .height(1.dp)
                                                .background(AetherColors.SeamDivider)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Footer: Custom Link shortcut (+ Remove when editing an active link)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AetherColors.SurfaceSecondary)
                                .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                                .tactileClick(pressedScale = 0.98f) {
                                    haptics.tick()
                                    activeTab = UriPickerTab.CUSTOM
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            AetherIcon(
                                imageVector = Icons.Rounded.Link,
                                tint = AetherColors.Accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            BasicText(
                                text = "Paste custom link…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = AetherTypography.Caption.copy(
                                    color = AetherColors.Accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        if (hasExistingUri && onClearUri != null) {
                            RemoveLinkPill(onClick = {
                                haptics.tick()
                                onClearUri()
                            })
                        }
                    }
                } else {
                    // Custom Link tab
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UriFieldBlock(
                            label = "Deep Link Address",
                            value = uriDraft,
                            placeholder = "e.g. fb://marketplace or https://…",
                            validation = primaryValidation,
                            onValueChange = {
                                uriDraft = it
                                testStatus = null
                            },
                            onDone = {
                                if (canApply) {
                                    haptics.confirm()
                                    onSelectUri(
                                        uriDraft.trim(),
                                        fallbackDraft.trim().takeIf { it.isNotEmpty() }
                                    )
                                }
                            }
                        )

                        UriFieldBlock(
                            label = "Fallback Link (Optional)",
                            value = fallbackDraft,
                            placeholder = "e.g. https://example.com",
                            validation = fallbackValidation,
                            helperText = "Used if the primary app isn't installed or rejects the link.",
                            onValueChange = {
                                fallbackDraft = it
                                testStatus = null
                            },
                            onDone = {
                                if (canApply) {
                                    haptics.confirm()
                                    onSelectUri(
                                        uriDraft.trim(),
                                        fallbackDraft.trim().takeIf { it.isNotEmpty() }
                                    )
                                }
                            }
                        )

                        testStatus?.let { (ok, msg) ->
                            TestStatusBanner(ok = ok, message = msg)
                        }

                        ActionButtonsRow(
                            testEnabled = canTest,
                            applyEnabled = canApply,
                            applyLabel = "Apply Deep Link",
                            onTest = {
                                haptics.tick()
                                val cleanPrimary = uriDraft.trim()
                                val cleanFallback = fallbackDraft.trim().takeIf { it.isNotEmpty() }
                                val res = WidgetUriLauncher.launch(
                                    context = context,
                                    rawUri = cleanPrimary,
                                    rawFallbackUri = cleanFallback,
                                    showToastOnError = false
                                )
                                testStatus = res.toStatusPair()
                            },
                            onApply = {
                                haptics.confirm()
                                onSelectUri(
                                    uriDraft.trim(),
                                    fallbackDraft.trim().takeIf { it.isNotEmpty() }
                                )
                            }
                        )

                        if (hasExistingUri && onClearUri != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(50))
                                    .tactileClick(pressedScale = 0.98f) {
                                        haptics.tick()
                                        onClearUri()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AetherIcon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        tint = AetherColors.Red,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    BasicText(
                                        text = "Remove Deep Link",
                                        style = AetherTypography.Caption.copy(
                                            color = AetherColors.Red,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }

                        BasicText(
                            text = "Allowed: aether://, https://, tel:, sms:, mailto:, geo:, and app schemes (fb://, whatsapp://, tg://, etc.). file://, content://, javascript:, data:, and intent:// are blocked.",
                            style = AetherTypography.TabLabel.copy(
                                color = AetherColors.LabelTertiary,
                                fontWeight = FontWeight.Normal,
                                lineHeight = 15.sp
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

private fun UriLaunchResult.toStatusPair(): Pair<Boolean, String> = when (this) {
    is UriLaunchResult.Success -> true to "Opened link successfully"
    is UriLaunchResult.UsedFallback -> true to "Primary unavailable — opened fallback"
    is UriLaunchResult.Blocked -> false to reason
    is UriLaunchResult.Failed -> false to reason
}

@Composable
private fun TestStatusBanner(ok: Boolean, message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (ok) AetherColors.Green.copy(alpha = 0.12f)
                else AetherColors.Red.copy(alpha = 0.12f)
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AetherIcon(
            imageVector = if (ok) Icons.Rounded.Check else Icons.Rounded.ErrorOutline,
            tint = if (ok) AetherColors.Green else AetherColors.Red,
            modifier = Modifier.size(16.dp)
        )
        BasicText(
            text = message,
            style = AetherTypography.Caption.copy(
                color = if (ok) AetherColors.Green else AetherColors.Red,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun ActionButtonsRow(
    testEnabled: Boolean,
    applyEnabled: Boolean,
    applyLabel: String,
    onTest: () -> Unit,
    onApply: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(50))
                .background(if (testEnabled) AetherColors.SurfaceSecondary else Color.Transparent)
                .border(
                    0.5.dp,
                    if (testEnabled) AetherColors.Hairline else AetherColors.Hairline.copy(alpha = 0.55f),
                    RoundedCornerShape(50)
                )
                .tactileClick(enabled = testEnabled, pressedScale = 0.97f, onClick = onTest)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            AetherIcon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                tint = if (testEnabled) AetherColors.LabelPrimary else AetherColors.LabelPrimary.copy(alpha = 0.36f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.size(6.dp))
            BasicText(
                text = "Test Open",
                maxLines = 1,
                style = AetherTypography.Caption.copy(
                    color = if (testEnabled) AetherColors.LabelPrimary else AetherColors.LabelPrimary.copy(alpha = 0.36f),
                    fontWeight = FontWeight.SemiBold
                )
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (applyEnabled) AetherColors.Accent
                    else AetherColors.LabelPrimary.copy(alpha = 0.08f)
                )
                .tactileClick(enabled = applyEnabled, pressedScale = 0.97f, onClick = onApply)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = applyLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AetherTypography.Caption.copy(
                    color = if (applyEnabled) AetherColors.OnAccent else AetherColors.LabelPrimary.copy(alpha = 0.36f),
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

@Composable
private fun RemoveLinkPill(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(AetherColors.Red.copy(alpha = 0.10f))
            .border(0.5.dp, AetherColors.Red.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .tactileClick(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AetherIcon(
            imageVector = Icons.Rounded.DeleteOutline,
            tint = AetherColors.Red,
            modifier = Modifier.size(16.dp)
        )
        BasicText(
            text = "Remove",
            maxLines = 1,
            style = AetherTypography.Caption.copy(
                color = AetherColors.Red,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun TemplateInputBlock(
    field: UriTemplateField,
    value: String,
    imeAction: ImeAction,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit
) {
    val keyboardType = when (field.inputKind) {
        TemplateInputKind.PHONE -> KeyboardType.Phone
        TemplateInputKind.EMAIL -> KeyboardType.Email
        TemplateInputKind.QUERY, TemplateInputKind.TEXT -> KeyboardType.Text
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(
            text = field.label.uppercase(),
            style = AetherTypography.TabLabel.copy(
                color = AetherColors.LabelTertiary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            ),
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AetherColors.SurfaceSecondary)
                .border(0.75.dp, AetherColors.Hairline, RoundedCornerShape(14.dp))
                .padding(
                    start = 14.dp,
                    end = if (value.isNotEmpty()) 2.dp else 14.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    BasicText(
                        text = field.placeholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Body.copy(color = AetherColors.LabelTertiary)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    cursorBrush = SolidColor(AetherColors.Accent),
                    textStyle = AetherTypography.Body.copy(color = AetherColors.LabelPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        imeAction = imeAction
                    ),
                    keyboardActions = KeyboardActions(onDone = { onDone() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear field",
                        tint = AetherColors.LabelSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 54.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) AetherColors.Accent else AetherColors.SurfaceSecondary)
            .border(
                0.5.dp,
                if (selected) AetherColors.Accent else AetherColors.Hairline,
                RoundedCornerShape(50)
            )
            .tactileClick(pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            style = AetherTypography.TabLabel.copy(
                color = if (selected) AetherColors.OnAccent else AetherColors.LabelSecondary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}

@Composable
private fun UriFieldBlock(
    label: String,
    value: String,
    placeholder: String,
    validation: UriValidationResult,
    helperText: String? = null,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit
) {
    val showError = value.isNotBlank() && !validation.isAllowed
    val showWarning = value.isNotBlank() && validation is UriValidationResult.Valid && validation.warning != null
    val borderColor = when {
        showError -> AetherColors.Red
        showWarning -> AetherColors.Orange
        else -> AetherColors.Hairline
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(
            text = label.uppercase(),
            style = AetherTypography.TabLabel.copy(
                color = AetherColors.LabelTertiary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            ),
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AetherColors.SurfaceSecondary)
                .border(0.75.dp, borderColor, RoundedCornerShape(14.dp))
                .padding(
                    start = 14.dp,
                    end = if (value.isNotEmpty()) 2.dp else 14.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    BasicText(
                        text = placeholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AetherTypography.Mono.copy(color = AetherColors.LabelTertiary)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    cursorBrush = SolidColor(AetherColors.Accent),
                    textStyle = AetherTypography.Mono.copy(color = AetherColors.LabelPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onDone() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear link",
                        tint = AetherColors.LabelSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        when {
            showError -> {
                val msg = when (validation) {
                    is UriValidationResult.Blocked -> validation.message
                    is UriValidationResult.Invalid -> validation.message
                    is UriValidationResult.Valid -> ""
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        tint = AetherColors.Red,
                        modifier = Modifier.size(14.dp)
                    )
                    BasicText(
                        text = msg,
                        style = AetherTypography.TabLabel.copy(
                            color = AetherColors.Red,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
            showWarning -> {
                val warning = (validation as UriValidationResult.Valid).warning.orEmpty()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    AetherIcon(
                        imageVector = Icons.Rounded.WarningAmber,
                        tint = AetherColors.Orange,
                        modifier = Modifier.size(14.dp)
                    )
                    BasicText(
                        text = warning,
                        style = AetherTypography.TabLabel.copy(
                            color = AetherColors.Orange,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
            helperText != null -> {
                BasicText(
                    text = helperText,
                    style = AetherTypography.TabLabel.copy(
                        color = AetherColors.LabelTertiary,
                        fontWeight = FontWeight.Normal
                    ),
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}

private fun pickerItemIcon(item: DeepLinkPickerItem): ImageVector = when (item.id) {
    "aether:wifi" -> Icons.Rounded.Wifi
    "aether:data" -> Icons.Rounded.CellTower
    "aether:volume" -> Icons.AutoMirrored.Rounded.VolumeUp
    "aether:alarm/new" -> Icons.Rounded.AlarmAdd
    "aether:timer" -> Icons.Rounded.Timer
    "aether:camera" -> Icons.Rounded.CameraAlt
    "aether:camera/video" -> Icons.Rounded.Videocam
    "aether:calendar/new" -> Icons.Rounded.EventAvailable
    "aether:qr" -> Icons.Rounded.QrCodeScanner
    "aether:drive/scan" -> Icons.Rounded.DocumentScanner
    "aether:messenger", "aether:ig/dm", "tpl:whatsapp", "tpl:telegram" -> Icons.Rounded.Forum
    "tpl:call" -> Icons.Rounded.Call
    "tpl:sms" -> Icons.Rounded.Sms
    "tpl:email" -> Icons.Rounded.Mail
    "tpl:maps_nav" -> Icons.Rounded.DirectionsCar
    "geo:gas" -> Icons.Rounded.LocalGasStation
    "geo:atm" -> Icons.Rounded.LocalAtm
    "geo:pharmacy" -> Icons.Rounded.LocalPharmacy
    "geo:coffee" -> Icons.Rounded.LocalCafe
    "aether:fb/marketplace" -> Icons.Rounded.Storefront
    "aether:fb/notifications" -> Icons.Rounded.Notifications
    "aether:fb/watch", "aether:youtube/shorts" -> Icons.Rounded.PlayCircle
    "aether:youtube/subs" -> Icons.Rounded.Subscriptions
    "aether:youtube/watchlater" -> Icons.Rounded.WatchLater
    "aether:youtube/search", "aether:shopee/search", "aether:lazada/search" -> Icons.Rounded.Search
    "aether:shopee/receive" -> Icons.Rounded.LocalShipping
    "aether:shopee/purchases" -> Icons.Rounded.ShoppingBag
    "aether:lazada/cart" -> Icons.Rounded.ShoppingCart
    else -> when (item.category) {
        UriShortcutCategory.SHOPPING -> Icons.Rounded.ShoppingBag
        UriShortcutCategory.SOCIAL_MEDIA -> Icons.Rounded.Public
        UriShortcutCategory.MAPS -> Icons.Rounded.DirectionsCar
        UriShortcutCategory.CONNECT -> Icons.Rounded.Forum
        UriShortcutCategory.QUICK -> Icons.Rounded.Link
    }
}
