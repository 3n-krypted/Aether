package dev.aether.feature.themes.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Search
import dev.aether.core.designsystem.components.AetherDivider
import dev.aether.core.designsystem.components.AetherModalSheet
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class MtzAppItem(
    val packageName: String,
    val label: String,
    val iconBitmap: ImageBitmap?
)

@Composable
internal fun MtzAppPickerSheet(
    visible: Boolean,
    themedPackages: Set<String>,
    onSelectPackage: (packageName: String, label: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberAetherHaptics()
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<MtzAppItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            query = ""
            if (apps.isEmpty()) {
                isLoading = true
                apps = withContext(Dispatchers.IO) { queryInstalledApps(context) }
                isLoading = false
            }
        }
    }

    val trimmedQuery = query.trim()
    val filtered = remember(apps, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            apps
        } else {
            apps.filter {
                it.label.contains(trimmedQuery, ignoreCase = true) ||
                    it.packageName.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }

    val canUseCustomPkg = trimmedQuery.isNotBlank() &&
        !trimmedQuery.contains('/') &&
        !trimmedQuery.contains('\\') &&
        !trimmedQuery.contains(' ') &&
        !trimmedQuery.contains("..") &&
        !trimmedQuery.contains('\u0000') &&
        !trimmedQuery.startsWith('.') &&
        apps.none { it.packageName == trimmedQuery }

    AetherModalSheet(
        visible = visible,
        title = "Select app to theme",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(18.dp))
                    .padding(start = 14.dp, end = if (query.isNotEmpty()) 2.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        BasicText(
                            text = "Search app or type package name…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AetherTypography.Body.copy(color = AetherColors.LabelTertiary)
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        cursorBrush = SolidColor(AetherColors.Accent),
                        textStyle = AetherTypography.Body.copy(color = AetherColors.LabelPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { query = "" },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (canUseCustomPkg) {
                val cleanKey = trimmedQuery.removeSuffix(".png")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(AetherColors.SurfaceTertiary)
                        .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(16.dp))
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .tactileClick {
                            haptics.tick()
                            onSelectPackage(cleanKey, cleanKey)
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = AetherColors.Accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        BasicText(
                            text = "Use custom package key",
                            style = AetherTypography.Caption.copy(color = AetherColors.LabelSecondary)
                        )
                        BasicText(
                            text = "$cleanKey.png",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AetherTypography.Mono.copy(color = AetherColors.Accent)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 120.dp, max = 380.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(22.dp))
            ) {
                when {
                    isLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                            Text(
                                text = "Loading installed apps…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    filtered.isEmpty() -> {
                        BasicText(
                            text = "No matching apps found",
                            style = AetherTypography.Caption,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    else -> {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            itemsIndexed(
                                items = filtered,
                                key = { _, app -> app.packageName },
                                contentType = { _, _ -> "app_row" }
                            ) { index, app ->
                                val alreadyThemed = app.packageName in themedPackages
                                val interactionSource = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 54.dp)
                                        .semantics(mergeDescendants = true) { role = Role.Button }
                                        .clickable(
                                            interactionSource = interactionSource,
                                            indication = ripple(color = AetherColors.LabelPrimary),
                                            role = Role.Button
                                        ) {
                                            haptics.tick()
                                            onSelectPackage(app.packageName, app.label)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(AetherColors.SurfaceElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (app.iconBitmap != null) {
                                            Image(
                                                bitmap = app.iconBitmap,
                                                contentDescription = null,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        BasicText(
                                            text = app.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = AetherTypography.BodyMedium
                                        )
                                        BasicText(
                                            text = app.packageName,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = AetherTypography.TabLabel.copy(
                                                color = AetherColors.LabelTertiary,
                                                fontWeight = FontWeight.Normal
                                            )
                                        )
                                    }

                                    if (alreadyThemed) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(AetherColors.SurfaceTertiary)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = AetherColors.Accent,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                BasicText(
                                                    text = "Themed",
                                                    style = AetherTypography.TabLabel.copy(color = AetherColors.Accent)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (index < filtered.lastIndex) {
                                    AetherDivider(startIndent = true)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

private fun queryInstalledApps(context: Context): List<MtzAppItem> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
    val seen = HashSet<String>()
    val out = ArrayList<MtzAppItem>(resolved.size)

    for (info in resolved) {
        val pkg = info.activityInfo?.packageName ?: continue
        if (!seen.add(pkg)) continue
        val label = runCatching { info.loadLabel(pm).toString().trim() }
            .getOrDefault(pkg)
            .ifBlank { pkg }
        val iconBmp = runCatching {
            val d = info.loadIcon(pm)
            drawableToSmallImageBitmap(d, 72)
        }.getOrNull()
        out.add(MtzAppItem(packageName = pkg, label = label, iconBitmap = iconBmp))
    }

    return out.sortedBy { it.label.lowercase() }
}

private fun drawableToSmallImageBitmap(drawable: android.graphics.drawable.Drawable, sizePx: Int): ImageBitmap? {
    if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
        val src = drawable.bitmap
        val scaled = if (src.width > sizePx || src.height > sizePx) {
            Bitmap.createScaledBitmap(src, sizePx, sizePx, true)
        } else {
            src
        }
        return scaled.asImageBitmap()
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(canvas)
    return bmp.asImageBitmap()
}
