package dev.aether.feature.widgets.engine

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.CRC32
import android.widget.RemoteViews
import androidx.core.content.FileProvider
import dev.aether.core.storage.AppDirectories
import dev.aether.feature.widgets.R
import dev.aether.feature.widgets.model.WidgetBundleRecord
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.model.WidgetTapOverride
import dev.aether.feature.widgets.provider.Slot2x1WidgetProvider
import dev.aether.feature.widgets.provider.Slot2x2WidgetProvider
import dev.aether.feature.widgets.provider.Slot4x1WidgetProvider
import dev.aether.feature.widgets.provider.Slot4x2WidgetProvider
import dev.aether.feature.widgets.provider.Slot4x4WidgetProvider
import dev.aether.feature.widgets.provider.WidgetActionReceiver
import dev.aether.feature.widgets.provider.WidgetLaunchActivity
import kotlin.math.max
import kotlin.math.min
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.MediaNextAction
import dev.aether.feature.widgets.schema.MediaPlayPauseAction
import dev.aether.feature.widgets.schema.MediaPrevAction
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.ToggleStateAction
import dev.aether.feature.widgets.schema.TouchAction
import dev.aether.feature.widgets.schema.TouchZone
import dev.aether.feature.widgets.schema.VolumeDownAction
import dev.aether.feature.widgets.schema.VolumeUpAction
import dev.aether.feature.widgets.schema.WidgetPreset
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.sqrt

class RemoteViewsDispatcher(
    context: Context,
    private val directories: AppDirectories,
    private val renderer: WidgetCanvasRenderer
) {
    private val appContext = context.applicationContext
    private val widgetManager = AppWidgetManager.getInstance(appContext)

    fun providerComponent(slot: WidgetSlot): ComponentName {
        val providerClass = when (slot) {
            WidgetSlot.SLOT_2X1 -> Slot2x1WidgetProvider::class.java
            WidgetSlot.SLOT_4X1 -> Slot4x1WidgetProvider::class.java
            WidgetSlot.SLOT_2X2 -> Slot2x2WidgetProvider::class.java
            WidgetSlot.SLOT_4X2 -> Slot4x2WidgetProvider::class.java
            WidgetSlot.SLOT_4X4 -> Slot4x4WidgetProvider::class.java
        }
        return ComponentName(appContext, providerClass)
    }

    fun getActiveWidgetIds(slot: WidgetSlot): IntArray =
        widgetManager.getAppWidgetIds(providerComponent(slot))

    fun hasAnyActiveWidgets(): Boolean =
        WidgetSlot.entries.any { getActiveWidgetIds(it).isNotEmpty() }

    fun updateAllInstances(
        allBundles: List<WidgetBundleRecord>,
        config: WidgetEngineConfig
    ) {
        val byId = allBundles.associateBy { it.id }
        for (slot in WidgetSlot.entries) {
            val widgetIds = getActiveWidgetIds(slot)
            if (widgetIds.isEmpty()) continue
            val fallbackId = config.slotBindings[slot]
            for (widgetId in widgetIds) {
                val targetId = config.instanceBindings[widgetId] ?: fallbackId
                val isRemoved = targetId == dev.aether.feature.widgets.model.REMOVED_BUNDLE_ID
                val bundle = if (isRemoved) null else targetId?.let { byId[it] }
                val styleOverride = bundle?.let { config.styleOverrides[it.id] } ?: WidgetStyleOverride()
                updateSingleWidget(widgetId, slot, bundle, config.toggleStates, styleOverride, showRemovedPlaceholder = isRemoved)
            }
        }
    }

    fun updateMediaInstances(
        allBundles: List<WidgetBundleRecord>,
        config: WidgetEngineConfig
    ) {
        val byId = allBundles.associateBy { it.id }
        for (slot in WidgetSlot.entries) {
            val widgetIds = getActiveWidgetIds(slot)
            if (widgetIds.isEmpty()) continue
            val fallbackId = config.slotBindings[slot]
            for (widgetId in widgetIds) {
                val targetId = config.instanceBindings[widgetId] ?: fallbackId
                val bundle = targetId?.let { byId[it] } ?: continue
                if (!isMediaBundle(bundle)) continue
                val styleOverride = config.styleOverrides[bundle.id] ?: WidgetStyleOverride()
                updateSingleWidget(widgetId, slot, bundle, config.toggleStates, styleOverride)
            }
        }
    }

    private fun isMediaBundle(bundle: WidgetBundleRecord): Boolean {
        val presetFile = File(bundle.bundleDirPath, "preset.json")
        if (!presetFile.exists()) return false
        val stamp = "${presetFile.lastModified()}:${presetFile.length()}"
        mediaFlagCache[presetFile.path]?.let { if (it.first == stamp) return it.second }
        return runCatching {
            val raw = presetFile.readText(Charsets.UTF_8)
            raw.contains("{{media_", ignoreCase = true) ||
                raw.contains("media_play_pause", ignoreCase = true)
        }.getOrDefault(false).also { mediaFlagCache[presetFile.path] = stamp to it }
    }

    private fun loadPresetCached(file: File): WidgetPreset? {
        val stamp = "${file.lastModified()}:${file.length()}"
        presetCache[file.path]?.let { if (it.first == stamp) return it.second }
        return runCatching { PresetJson.decode(file.readText(Charsets.UTF_8)) }.getOrNull()
            ?.also { presetCache[file.path] = stamp to it }
    }

    private fun pixelHash(bitmap: Bitmap): Long {
        val buffer = ByteBuffer.allocate(bitmap.byteCount)
        bitmap.copyPixelsToBuffer(buffer)
        return CRC32().apply { update(buffer.array()) }.value
    }

    fun updateSingleWidget(
        appWidgetId: Int,
        slot: WidgetSlot,
        bundle: WidgetBundleRecord?,
        toggleStates: Map<String, Boolean>,
        styleOverride: WidgetStyleOverride = WidgetStyleOverride(),
        showRemovedPlaceholder: Boolean = false
    ) {
        // One render at a time per widget (minute alarm and TIME_TICK can fire together)
        synchronized(widgetLocks.getOrPut(appWidgetId) { Any() }) {
            renderWidget(appWidgetId, slot, bundle, toggleStates, styleOverride, showRemovedPlaceholder)
        }
    }

    private fun renderWidget(
        appWidgetId: Int,
        slot: WidgetSlot,
        bundle: WidgetBundleRecord?,
        toggleStates: Map<String, Boolean>,
        styleOverride: WidgetStyleOverride,
        showRemovedPlaceholder: Boolean = false
    ) {
        val views = RemoteViews(appContext.packageName, R.layout.widget_canvas_host)

        if (bundle == null) {
            if (showRemovedPlaceholder) {
                val (targetW, targetH) = resolveTargetPixels(appWidgetId, slot)
                val sig = "removed|$targetW|$targetH|$slot"
                if (lastSignatures[appWidgetId] != sig) {
                    val bmp = renderRemovedPlaceholder(targetW, targetH)
                    try {
                        val uri = writeRenderAndGrantUri(appWidgetId, bmp)
                        if (uri != null) {
                            views.setImageViewUri(R.id.widget_canvas_image, uri)
                        } else {
                            val safeBitmap = downsampleUnderBinderLimit(bmp)
                            views.setImageViewBitmap(R.id.widget_canvas_image, safeBitmap)
                            if (safeBitmap !== bmp) safeBitmap.recycle()
                        }
                    } finally {
                        bmp.recycle()
                    }
                    val launchIntent = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        ?.putExtra(EXTRA_REPLACE_APPWIDGET_ID, appWidgetId)
                        ?.putExtra(EXTRA_REPLACE_SLOT_NAME, slot.name)
                    if (launchIntent != null) {
                        val pi = PendingIntent.getActivity(
                            appContext,
                            appWidgetId,
                            launchIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(R.id.widget_canvas_image, pi)
                    }
                    widgetManager.updateAppWidget(appWidgetId, views)
                    lastSignatures[appWidgetId] = sig
                }
                return
            }
            lastSignatures.remove(appWidgetId)
            views.setImageViewBitmap(R.id.widget_canvas_image, null)
            widgetManager.updateAppWidget(appWidgetId, views)
            return
        }

        val bundleDir = File(bundle.bundleDirPath)
        val presetFile = File(bundleDir, "preset.json")
        if (!presetFile.exists()) return

        val preset = loadPresetCached(presetFile) ?: return
        val (targetW, targetH) = resolveTargetPixels(appWidgetId, slot)

        val bitmap = renderer.render(
            preset = preset,
            bundleDir = bundleDir,
            targetWidthPx = targetW,
            targetHeightPx = targetH,
            toggleStates = toggleStates,
            styleOverride = styleOverride,
            fillTargetBounds = true
        )

        // Nothing visible changed: skip WebP encoding, disk write and launcher IPC
        val signature = "${pixelHash(bitmap)}|${bitmap.width}x${bitmap.height}|${bundle.id}|$slot|" +
            "${preset.hashCode()}|${styleOverride.hashCode()}|${resolveHomeLauncherPackages().hashCode()}"
        if (lastSignatures[appWidgetId] == signature) {
            bitmap.recycle()
            return
        }

        try {
            val uri = writeRenderAndGrantUri(appWidgetId, bitmap)
            if (uri != null) {
                views.setImageViewUri(R.id.widget_canvas_image, uri)
            } else {
                val safeBitmap = downsampleUnderBinderLimit(bitmap)
                views.setImageViewBitmap(R.id.widget_canvas_image, safeBitmap)
                if (safeBitmap !== bitmap) safeBitmap.recycle()
            }
        } finally {
            bitmap.recycle()
        }

        bindTouchZones(views, appWidgetId, slot, preset, styleOverride, targetW, targetH)
        widgetManager.updateAppWidget(appWidgetId, views)
        lastSignatures[appWidgetId] = signature
    }

    fun buildPinPreviewRemoteViews(
        bundle: WidgetBundleRecord,
        slot: WidgetSlot,
        toggleStates: Map<String, Boolean>,
        styleOverride: WidgetStyleOverride = WidgetStyleOverride()
    ): RemoteViews? {
        val bundleDir = File(bundle.bundleDirPath)
        val presetFile = File(bundleDir, "preset.json")
        if (!presetFile.exists()) return null
        val preset = runCatching { PresetJson.decode(presetFile.readText(Charsets.UTF_8)) }.getOrNull()
            ?: return null

        val previewW = (slot.defaultWidthDp * 2).coerceIn(220, 640)
        val previewH = (slot.defaultHeightDp * 2).coerceIn(140, 640)
        val bitmap = renderer.render(
            preset = preset,
            bundleDir = bundleDir,
            targetWidthPx = previewW,
            targetHeightPx = previewH,
            toggleStates = toggleStates,
            styleOverride = styleOverride,
            fillTargetBounds = true
        )
        return try {
            val safe = downsampleUnderBinderLimit(bitmap)
            RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                setImageViewBitmap(R.id.widget_canvas_image, safe)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun resolveTargetPixels(appWidgetId: Int, slot: WidgetSlot): Pair<Int, Int> {
        val opts: Bundle = widgetManager.getAppWidgetOptions(appWidgetId)
        val density = appContext.resources.displayMetrics.density
        val isLandscape = appContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

        // Android reports portrait bounds as (MIN_WIDTH, MAX_HEIGHT) and landscape as (MAX_WIDTH, MIN_HEIGHT)
        val widthDp = if (isLandscape) {
            maxW.takeIf { it > 0 } ?: minW.takeIf { it > 0 } ?: slot.defaultWidthDp
        } else {
            minW.takeIf { it > 0 } ?: maxW.takeIf { it > 0 } ?: slot.defaultWidthDp
        }
        val heightDp = if (isLandscape) {
            minH.takeIf { it > 0 } ?: maxH.takeIf { it > 0 } ?: slot.defaultHeightDp
        } else {
            maxH.takeIf { it > 0 } ?: minH.takeIf { it > 0 } ?: slot.defaultHeightDp
        }

        val scale = density.coerceAtMost(3.5f)
        val pxW = (widthDp * scale).toInt().coerceIn(160, WidgetCanvasRenderer.MAX_RENDER_DIM_PX)
        val pxH = (heightDp * scale).toInt().coerceIn(160, WidgetCanvasRenderer.MAX_RENDER_DIM_PX)
        return pxW to pxH
    }

    private fun writeRenderAndGrantUri(appWidgetId: Int, bitmap: Bitmap): Uri? {
        return runCatching {
            val dir = directories.widgetRenders
            val prefix = "slot_${appWidgetId}_"
            val oldFiles = dir.listFiles { f -> f.name.startsWith(prefix) }
                .orEmpty()
                .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })

            val outFile = File(dir, "${prefix}${System.currentTimeMillis()}_${fileSeq.incrementAndGet()}.webp")
            FileOutputStream(outFile).use { fos ->
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                bitmap.compress(format, 90, fos)
            }

            val authority = "${appContext.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(appContext, authority, outFile)

            val homePackages = resolveHomeLauncherPackages()
            for (pkg in homePackages) {
                appContext.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            for (stale in oldFiles.drop(1)) {
                runCatching {
                    val staleUri = FileProvider.getUriForFile(appContext, authority, stale)
                    appContext.revokeUriPermission(staleUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                stale.delete()
            }
            if (homePackages.isEmpty()) null else uri
        }.getOrNull()
    }

    private fun resolveHomeLauncherPackages(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        launcherCache?.let { if (now - it.first < 60_000L) return it.second }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val matches = appContext.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return matches.mapNotNull { it.activityInfo?.packageName }.toSet()
            .also { launcherCache = now to it }
    }

    private fun downsampleUnderBinderLimit(bitmap: Bitmap): Bitmap {
        val bytes = bitmap.allocationByteCount
        if (bytes <= MAX_IPC_BITMAP_BYTES) return bitmap
        val ratio = sqrt(MAX_IPC_BITMAP_BYTES.toDouble() / bytes.toDouble()).toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(64)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(64)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun bindTouchZones(
        views: RemoteViews,
        appWidgetId: Int,
        slot: WidgetSlot,
        preset: WidgetPreset,
        styleOverride: WidgetStyleOverride,
        targetW: Int,
        targetH: Int
    ) {
        val overridePi = when (resolveTapSource(styleOverride, preset)) {
            EffectiveTapSource.LEGACY_OVERRIDE -> buildTapOverridePendingIntent(styleOverride, appWidgetId, slot)
            EffectiveTapSource.PRESET_DEFAULT -> preset.defaultTapAction?.let { action ->
                buildPendingIntentForAction(action, appWidgetId, slot, (appWidgetId * 41) + 1200)
            }
            EffectiveTapSource.TOUCH_ZONES -> null
        }
        if (overridePi != null) {
            for (row in 0 until GRID_ROWS) {
                for (col in 0 until GRID_COLS) {
                    views.setOnClickPendingIntent(TOUCH_GRID_IDS[row][col], overridePi)
                }
            }
            return
        }

        val transform = WidgetRenderTransform.compute(
            preset = preset,
            targetWidthPx = targetW,
            targetHeightPx = targetH,
            styleOverride = styleOverride,
            fillTargetBounds = true
        )
        val outW = transform.outWidth.toFloat()
        val outH = transform.outHeight.toFloat()

        for (row in 0 until GRID_ROWS) {
            for (col in 0 until GRID_COLS) {
                val cellId = TOUCH_GRID_IDS[row][col]
                val cellPxL = (col / GRID_COLS.toFloat()) * outW
                val cellPxR = ((col + 1) / GRID_COLS.toFloat()) * outW
                val cellPxT = (row / GRID_ROWS.toFloat()) * outH
                val cellPxB = ((row + 1) / GRID_ROWS.toFloat()) * outH

                val vRect = transform.outputRectToVirtual(cellPxL, cellPxT, cellPxR, cellPxB)
                val vLeft = vRect.left
                val vRight = vRect.right
                val vTop = vRect.top
                val vBottom = vRect.bottom
                val cellArea = ((vRight - vLeft) * (vBottom - vTop)).coerceAtLeast(1f)

                val zone = pickBestTouchZoneForCell(
                    zones = preset.touchZones,
                    vLeft = vLeft,
                    vTop = vTop,
                    vRight = vRight,
                    vBottom = vBottom,
                    cellArea = cellArea
                )

                if (zone != null) {
                    val pi = buildPendingIntent(zone, appWidgetId, slot, row * GRID_COLS + col)
                    if (pi != null) {
                        views.setOnClickPendingIntent(cellId, pi)
                    }
                }
            }
        }
    }

    private fun pickBestTouchZoneForCell(
        zones: List<TouchZone>,
        vLeft: Float,
        vTop: Float,
        vRight: Float,
        vBottom: Float,
        cellArea: Float
    ): TouchZone? {
        if (zones.isEmpty()) return null
        var bestZone: TouchZone? = null
        var bestScore = 0f

        for (z in zones) {
            val zRight = z.x + z.width
            val zBottom = z.y + z.height
            val interW = (min(vRight, zRight) - max(vLeft, z.x)).coerceAtLeast(0f)
            val interH = (min(vBottom, zBottom) - max(vTop, z.y)).coerceAtLeast(0f)
            val interArea = interW * interH
            if (interArea <= 0f) continue

            val cellCoverage = interArea / cellArea
            val isControlButton = when (z.action) {
                is MediaPlayPauseAction,
                is MediaNextAction,
                is MediaPrevAction,
                is VolumeUpAction,
                is VolumeDownAction,
                is ToggleStateAction,
                is RefreshAction -> true
                else -> false
            }
            // Prioritize interactive control buttons over large background open-app regions
            val score = if (isControlButton && cellCoverage >= 0.14f) {
                cellCoverage + 1.5f
            } else {
                cellCoverage
            }
            if (score >= bestScore) {
                bestScore = score
                bestZone = z
            }
        }
        return bestZone
    }

    private fun buildTapOverridePendingIntent(
        styleOverride: WidgetStyleOverride,
        appWidgetId: Int,
        slot: WidgetSlot
    ): PendingIntent? {
        val override = styleOverride.tapOverride
        val requestCode = (appWidgetId * 41) + override.ordinal + 700
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return when (override) {
            WidgetTapOverride.PRESET -> null
            WidgetTapOverride.CLOCK -> launchActivityIntent(WidgetLaunchActivity.MODE_CLOCK, null, requestCode, flags)
            WidgetTapOverride.CALENDAR -> launchActivityIntent(WidgetLaunchActivity.MODE_CALENDAR, null, requestCode, flags)
            WidgetTapOverride.MUSIC -> launchActivityIntent(WidgetLaunchActivity.MODE_MEDIA, null, requestCode, flags)
            WidgetTapOverride.OPEN_AETHER -> launchActivityIntent(WidgetLaunchActivity.MODE_AETHER, null, requestCode, flags)
            WidgetTapOverride.CUSTOM_APP -> {
                val pkg = styleOverride.customTapPackage?.takeIf { it.isNotBlank() } ?: return null
                launchActivityIntent(
                    WidgetLaunchActivity.MODE_PACKAGE,
                    pkg,
                    (appWidgetId * 41) + (pkg.hashCode() and 0x0FFF) + 900,
                    flags
                )
            }
            WidgetTapOverride.REFRESH -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_REFRESH,
                appWidgetId,
                slot,
                requestCode,
                flags
            )
        }
    }

    private fun buildPendingIntent(
        zone: TouchZone,
        appWidgetId: Int,
        slot: WidgetSlot,
        cellIndex: Int
    ): PendingIntent? = buildPendingIntentForAction(
        action = zone.action,
        appWidgetId = appWidgetId,
        slot = slot,
        requestCode = (appWidgetId * 37) + cellIndex
    )

    private fun buildPendingIntentForAction(
        action: TouchAction,
        appWidgetId: Int,
        slot: WidgetSlot,
        requestCode: Int
    ): PendingIntent? {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        return when (action) {
            is LaunchAppAction -> launchActivityIntent(
                WidgetLaunchActivity.MODE_PACKAGE,
                action.packageName,
                requestCode,
                flags
            )

            is OpenUriAction -> {
                val specialMode = resolveLaunchModeForUri(action.uri)
                if (specialMode != null) {
                    launchActivityIntent(specialMode, null, requestCode, flags)
                } else {
                    launchActivityIntent(
                        WidgetLaunchActivity.MODE_URI,
                        action.uri,
                        requestCode,
                        flags
                    )
                }
            }

            is RefreshAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_REFRESH,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleStateAction -> {
                val intent = Intent(appContext, WidgetActionReceiver::class.java).apply {
                    this.action = WidgetActionReceiver.ACTION_TOGGLE_STATE
                    putExtra(WidgetActionReceiver.EXTRA_WIDGET_ID, appWidgetId)
                    putExtra(WidgetActionReceiver.EXTRA_SLOT_NAME, slot.name)
                    putExtra(WidgetActionReceiver.EXTRA_STATE_KEY, action.key)
                }
                PendingIntent.getBroadcast(appContext, requestCode, intent, flags)
            }

            is MediaPlayPauseAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_MEDIA_PLAY_PAUSE,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is MediaNextAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_MEDIA_NEXT,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is MediaPrevAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_MEDIA_PREV,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is OpenMediaAppAction -> launchActivityIntent(
                WidgetLaunchActivity.MODE_MEDIA,
                null,
                requestCode,
                flags
            )

            is VolumeUpAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_VOLUME_UP,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is VolumeDownAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_VOLUME_DOWN,
                appWidgetId,
                slot,
                requestCode,
                flags
            )
        }
    }

    private fun launchActivityIntent(
        mode: String,
        value: String?,
        requestCode: Int,
        flags: Int
    ): PendingIntent {
        val intent = Intent(appContext, WidgetLaunchActivity::class.java).apply {
            putExtra(WidgetLaunchActivity.EXTRA_MODE, mode)
            if (!value.isNullOrBlank()) {
                putExtra(WidgetLaunchActivity.EXTRA_VALUE, value)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        return PendingIntent.getActivity(appContext, requestCode, intent, flags)
    }

    private fun broadcastActionIntent(
        actionName: String,
        appWidgetId: Int,
        slot: WidgetSlot,
        requestCode: Int,
        flags: Int
    ): PendingIntent {
        val intent = Intent(appContext, WidgetActionReceiver::class.java).apply {
            action = actionName
            putExtra(WidgetActionReceiver.EXTRA_WIDGET_ID, appWidgetId)
            putExtra(WidgetActionReceiver.EXTRA_SLOT_NAME, slot.name)
        }
        return PendingIntent.getBroadcast(appContext, requestCode, intent, flags)
    }

    internal enum class EffectiveTapSource {
        LEGACY_OVERRIDE,
        PRESET_DEFAULT,
        TOUCH_ZONES
    }

    companion object {
        const val EXTRA_REPLACE_APPWIDGET_ID = "dev.aether.extra.REPLACE_APPWIDGET_ID"
        const val EXTRA_REPLACE_SLOT_NAME = "dev.aether.extra.REPLACE_SLOT_NAME"

        internal fun resolveTapSource(
            styleOverride: WidgetStyleOverride,
            preset: WidgetPreset
        ): EffectiveTapSource {
            val hasActiveLegacy = styleOverride.tapOverride != WidgetTapOverride.PRESET && (
                styleOverride.tapOverride != WidgetTapOverride.CUSTOM_APP ||
                    !styleOverride.customTapPackage.isNullOrBlank()
                )
            val hasActiveDefaultTap = when (val act = preset.defaultTapAction) {
                null -> false
                is LaunchAppAction -> act.packageName.isNotBlank()
                is OpenUriAction -> act.uri.isNotBlank()
                is ToggleStateAction -> act.key.isNotBlank()
                else -> true
            }
            return when {
                hasActiveLegacy -> EffectiveTapSource.LEGACY_OVERRIDE
                hasActiveDefaultTap -> EffectiveTapSource.PRESET_DEFAULT
                else -> EffectiveTapSource.TOUCH_ZONES
            }
        }

        internal fun resolveLaunchModeForUri(uri: String): String? =
            when (uri.trim().lowercase(Locale.US)) {
                "aether://clock" -> WidgetLaunchActivity.MODE_CLOCK
                "aether://calendar" -> WidgetLaunchActivity.MODE_CALENDAR
                "aether://aether" -> WidgetLaunchActivity.MODE_AETHER
                "aether://media", "aether://music" -> WidgetLaunchActivity.MODE_MEDIA
                else -> null
            }

        private val lastSignatures = ConcurrentHashMap<Int, String>()
        private val widgetLocks = ConcurrentHashMap<Int, Any>()
        private val presetCache = ConcurrentHashMap<String, Pair<String, WidgetPreset>>()
        private val mediaFlagCache = ConcurrentHashMap<String, Pair<String, Boolean>>()
        private val fileSeq = AtomicLong(1L)
        @Volatile private var launcherCache: Pair<Long, Set<String>>? = null

        /** Forces the next update of these widgets to be sent to the launcher. */
        fun invalidate(appWidgetIds: IntArray) = appWidgetIds.forEach { lastSignatures.remove(it) }

        /** Forces the next update of all active widgets to be sent to the launcher. */
        fun invalidateAllSignatures() = lastSignatures.clear()

        private fun renderRemovedPlaceholder(targetW: Int, targetH: Int): Bitmap {
        val w = targetW.coerceAtLeast(160)
        val h = targetH.coerceAtLeast(100)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val minDim = minOf(w, h).toFloat()
        val radius = (minDim * 0.14f).coerceIn(16f, 48f)
        val pad = (minDim * 0.01f).coerceAtLeast(1f)
        val rect = android.graphics.RectF(pad, pad, w - pad, h - pad)

        val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#E6141416")
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#24E1E0DC")
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = (minDim * 0.012f).coerceIn(1.5f, 3f)
        }
        canvas.drawRoundRect(rect, radius, radius, strokePaint)

        val titlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#E1E0DC")
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = (minDim * 0.12f).coerceIn(18f, 40f)
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
        val subPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#989792")
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = (minDim * 0.085f).coerceIn(14f, 28f)
        }
        val cx = w * 0.5f
        val cy = h * 0.5f
        val gap = titlePaint.textSize * 0.35f
        canvas.drawText("Widget Removed", cx, cy - gap * 0.3f, titlePaint)
        canvas.drawText("Tap to pick a widget", cx, cy + subPaint.textSize + gap * 0.3f, subPaint)
        return bmp
    }

    /** Clears decoded preset, media-flag, and render signatures after preset.json writes/renames. */
        fun invalidatePresetCache(presetFilePath: String) {
            presetCache.remove(presetFilePath)
            mediaFlagCache.remove(presetFilePath)
            lastSignatures.clear()
        }

        private const val MAX_IPC_BITMAP_BYTES = 750_000
        private const val GRID_ROWS = 4
        private const val GRID_COLS = 6

        private val TOUCH_GRID_IDS = arrayOf(
            intArrayOf(R.id.tz_0_0, R.id.tz_1_0, R.id.tz_2_0, R.id.tz_3_0, R.id.tz_4_0, R.id.tz_5_0),
            intArrayOf(R.id.tz_0_1, R.id.tz_1_1, R.id.tz_2_1, R.id.tz_3_1, R.id.tz_4_1, R.id.tz_5_1),
            intArrayOf(R.id.tz_0_2, R.id.tz_1_2, R.id.tz_2_2, R.id.tz_3_2, R.id.tz_4_2, R.id.tz_5_2),
            intArrayOf(R.id.tz_0_3, R.id.tz_1_3, R.id.tz_2_3, R.id.tz_3_3, R.id.tz_4_3, R.id.tz_5_3)
        )
    }
}
