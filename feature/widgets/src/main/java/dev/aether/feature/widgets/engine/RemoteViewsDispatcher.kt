package dev.aether.feature.widgets.engine

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.CRC32
import android.widget.RemoteViews
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import dev.aether.feature.widgets.schema.CycleStateAction
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.MediaNextAction
import dev.aether.feature.widgets.schema.MediaPlayPauseAction
import dev.aether.feature.widgets.schema.MediaPrevAction
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.RefreshWeatherAction
import dev.aether.feature.widgets.schema.ToggleAirplaneAction
import dev.aether.feature.widgets.schema.ToggleAutoBrightnessAction
import dev.aether.feature.widgets.schema.ToggleAutoRotateAction
import dev.aether.feature.widgets.schema.ToggleBluetoothAction
import dev.aether.feature.widgets.schema.ToggleDarkModeAction
import dev.aether.feature.widgets.schema.ToggleDataAction
import dev.aether.feature.widgets.schema.ToggleDndAction
import dev.aether.feature.widgets.schema.ToggleFlashlightAction
import dev.aether.feature.widgets.schema.ToggleLocationAction
import dev.aether.feature.widgets.schema.ToggleNfcAction
import dev.aether.feature.widgets.schema.TogglePowerSaveAction
import dev.aether.feature.widgets.schema.ToggleRingerAction
import dev.aether.feature.widgets.schema.ToggleStateAction
import dev.aether.feature.widgets.schema.ToggleWifiAction
import dev.aether.feature.widgets.schema.TouchAction
import dev.aether.feature.widgets.schema.TouchZone
import dev.aether.feature.widgets.schema.VolumeDownAction
import dev.aether.feature.widgets.schema.VolumeUpAction
import dev.aether.feature.widgets.schema.WidgetPreset
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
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
                updateSingleWidget(
                    widgetId, slot, bundle, config.toggleStates, styleOverride,
                    showRemovedPlaceholder = isRemoved, cycleStates = config.cycleStates
                )
            }
        }
    }

    enum class WidgetEventCategory {
        BATTERY,
        CONNECTIVITY,
        MEDIA,
        CALENDAR,
        NOTIFICATIONS
    }

    data class ActiveLiveNeeds(
        val hasSecondWidgets: Boolean = false,
        val hasMediaPosWidgets: Boolean = false,
        val hasMinuteWidgets: Boolean = false,
        val hasWeatherWidgets: Boolean = false,
        val hasVitalWidgets: Boolean = false,
        val hasPrivilegedVitalWidgets: Boolean = false,
        val secondCount: Int = 0,
        val vitalCount: Int = 0
    )

    fun updateMediaInstances(
        allBundles: List<WidgetBundleRecord>,
        config: WidgetEngineConfig,
        bypassOptimisticHold: Boolean = false
    ) {
        updateCategoryInstances(allBundles, config, WidgetEventCategory.MEDIA, bypassOptimisticHold)
    }

    fun updateConnectivityInstances(
        allBundles: List<WidgetBundleRecord>,
        config: WidgetEngineConfig,
        bypassOptimisticHold: Boolean = false
    ) {
        updateCategoryInstances(allBundles, config, WidgetEventCategory.CONNECTIVITY, bypassOptimisticHold)
    }

    fun updateMinuteTickInstances(
        allBundles: List<WidgetBundleRecord>,
        config: WidgetEngineConfig
    ) {
        val byId = allBundles.associateBy { it.id }
        val now = SystemClock.elapsedRealtime()
        for (slot in WidgetSlot.entries) {
            val widgetIds = getActiveWidgetIds(slot)
            if (widgetIds.isEmpty()) continue
            val fallbackId = config.slotBindings[slot]
            for (widgetId in widgetIds) {
                if (widgetId in activeAnimIds) continue
                if ((optimisticHoldUntilMs[widgetId] ?: 0L) > now) continue
                val targetId = config.instanceBindings[widgetId] ?: fallbackId
                val bundle = targetId?.let { byId[it] } ?: continue
                val profile = getLiveProfile(bundle)
                if (!profile.needsMinuteTick) continue
                val styleOverride = config.styleOverrides[bundle.id] ?: WidgetStyleOverride()
                updateSingleWidget(
                    widgetId,
                    slot,
                    bundle,
                    config.toggleStates,
                    styleOverride,
                    cycleStates = config.cycleStates
                )
            }
        }
    }

    fun updateCategoryInstances(
        allBundles: List<WidgetBundleRecord>,
        config: WidgetEngineConfig,
        category: WidgetEventCategory,
        bypassOptimisticHold: Boolean = false,
        snapshotOverride: SystemSnapshot? = null
    ) {
        val byId = allBundles.associateBy { it.id }
        val now = SystemClock.elapsedRealtime()
        for (slot in WidgetSlot.entries) {
            val widgetIds = getActiveWidgetIds(slot)
            if (widgetIds.isEmpty()) continue
            val fallbackId = config.slotBindings[slot]
            for (widgetId in widgetIds) {
                if (!bypassOptimisticHold && (optimisticHoldUntilMs[widgetId] ?: 0L) > now) continue
                val targetId = config.instanceBindings[widgetId] ?: fallbackId
                val bundle = targetId?.let { byId[it] } ?: continue
                val profile = getLiveProfile(bundle)
                val matches = when (category) {
                    WidgetEventCategory.BATTERY -> profile.needsBatteryEvents
                    WidgetEventCategory.CONNECTIVITY -> profile.needsConnectivityEvents
                    WidgetEventCategory.MEDIA -> profile.needsMediaEvents
                    WidgetEventCategory.CALENDAR -> profile.needsCalendarOrAlarmEvents
                    WidgetEventCategory.NOTIFICATIONS -> profile.needsNotificationEvents
                }
                if (!matches) continue
                val styleOverride = config.styleOverrides[bundle.id] ?: WidgetStyleOverride()
                updateSingleWidget(
                    widgetId,
                    slot,
                    bundle,
                    config.toggleStates,
                    styleOverride,
                    snapshotOverride = snapshotOverride,
                    cycleStates = config.cycleStates
                )
            }
        }
    }

    fun inspectActiveLiveNeeds(
        allBundles: List<WidgetBundleRecord>,
        config: WidgetEngineConfig
    ): ActiveLiveNeeds {
        val byId = allBundles.associateBy { it.id }
        var hasSecond = false
        var hasMediaPos = false
        var hasMinute = false
        var hasWeather = false
        var hasVital = false
        var hasPrivilegedVital = false
        var secondCount = 0
        var vitalCount = 0
        for (slot in WidgetSlot.entries) {
            val widgetIds = getActiveWidgetIds(slot)
            if (widgetIds.isEmpty()) continue
            val fallbackId = config.slotBindings[slot]
            for (widgetId in widgetIds) {
                val targetId = config.instanceBindings[widgetId] ?: fallbackId
                val bundle = targetId?.let { byId[it] } ?: continue
                val profile = getLiveProfile(bundle)
                if (profile.needsSecondTick) {
                    hasSecond = true
                    secondCount++
                }
                if (profile.needsMediaPositionTick) {
                    hasMediaPos = true
                }
                if (profile.needsMinuteTick) {
                    hasMinute = true
                }
                if (profile.needsWeather) {
                    hasWeather = true
                }
                if (profile.needsVitalsPoll) {
                    hasVital = true
                    vitalCount++
                }
                if (profile.needsPrivilegedVitals) {
                    hasPrivilegedVital = true
                }
            }
        }
        return ActiveLiveNeeds(
            hasSecondWidgets = hasSecond,
            hasMediaPosWidgets = hasMediaPos,
            hasMinuteWidgets = hasMinute,
            hasWeatherWidgets = hasWeather,
            hasVitalWidgets = hasVital,
            hasPrivilegedVitalWidgets = hasPrivilegedVital,
            secondCount = secondCount,
            vitalCount = vitalCount
        )
    }

    fun updateLiveTickInstances(
        allBundles: List<WidgetBundleRecord>,
        config: WidgetEngineConfig,
        snapshot: SystemSnapshot,
        tickSeconds: Boolean,
        tickVitals: Boolean
    ) {
        val byId = allBundles.associateBy { it.id }
        val now = SystemClock.elapsedRealtime()
        for (slot in WidgetSlot.entries) {
            val widgetIds = getActiveWidgetIds(slot)
            if (widgetIds.isEmpty()) continue
            val fallbackId = config.slotBindings[slot]
            for (widgetId in widgetIds) {
                if (widgetId in activeAnimIds) continue
                if ((optimisticHoldUntilMs[widgetId] ?: 0L) > now) continue
                val targetId = config.instanceBindings[widgetId] ?: fallbackId
                val bundle = targetId?.let { byId[it] } ?: continue
                val profile = getLiveProfile(bundle)
                val shouldRenderSecond = tickSeconds && (
                    profile.needsSecondTick ||
                        (profile.needsMediaPositionTick && snapshot.media.isPlaying)
                    )
                var shouldRenderVital = false
                if (tickVitals && profile.needsVitalsPoll) {
                    val fp = LiveTickPolicy.computeVitalsFingerprint(profile, snapshot)
                    if (lastVitalFingerprints[widgetId] != fp) {
                        lastVitalFingerprints[widgetId] = fp
                        shouldRenderVital = true
                    }
                }
                if (!shouldRenderSecond && !shouldRenderVital) continue
                val styleOverride = config.styleOverrides[bundle.id] ?: WidgetStyleOverride()
                updateSingleWidget(
                    appWidgetId = widgetId,
                    slot = slot,
                    bundle = bundle,
                    toggleStates = config.toggleStates,
                    styleOverride = styleOverride,
                    snapshotOverride = snapshot,
                    cycleStates = config.cycleStates,
                    fastEncode = shouldRenderSecond
                )
            }
        }
    }

    private fun getLiveProfile(bundle: WidgetBundleRecord): WidgetLiveProfile {
        val presetFile = File(bundle.bundleDirPath, "preset.json")
        if (!presetFile.exists()) return WidgetLiveProfile()
        val stamp = "${presetFile.lastModified()}:${presetFile.length()}"
        liveProfileCache[presetFile.path]?.let { if (it.first == stamp) return it.second }
        return runCatching {
            WidgetLiveProfileAnalyzer.analyze(presetFile.readText(Charsets.UTF_8))
        }.getOrDefault(WidgetLiveProfile()).also {
            liveProfileCache[presetFile.path] = stamp to it
        }
    }

    private fun isAnimBundle(bundle: WidgetBundleRecord): Boolean {
        val presetFile = File(bundle.bundleDirPath, "preset.json")
        if (!presetFile.exists()) return false
        val stamp = "${presetFile.lastModified()}:${presetFile.length()}"
        animFlagCache[presetFile.path]?.let { if (it.first == stamp) return it.second }
        return runCatching {
            val raw = presetFile.readText(Charsets.UTF_8)
            requiresVectorAnim(raw)
        }.getOrDefault(false).also { animFlagCache[presetFile.path] = stamp to it }
    }

    private val sessionEpoch: String by lazy {
        val pkgUpdate = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        val bootCount = runCatching {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, 0)
        }.getOrDefault(0)
        "$pkgUpdate:$bootCount"
    }

    private fun hasCurrentLayout(appWidgetId: Int): Boolean {
        if (appWidgetId in inflatedLayoutIds) return true
        val version = appContext.getSharedPreferences(LAYOUT_PREFS_NAME, Context.MODE_PRIVATE)
            .getInt("v_$appWidgetId", 0)
        return if (version >= CURRENT_LAYOUT_VERSION) {
            inflatedLayoutIds.add(appWidgetId)
            true
        } else {
            false
        }
    }

    private fun hasMatchingTouchSignature(appWidgetId: Int, touchSig: String): Boolean {
        if (appWidgetId in touchZonesBoundIds && lastTouchSignatures[appWidgetId] == touchSig) {
            return true
        }
        val saved = appContext.getSharedPreferences(LAYOUT_PREFS_NAME, Context.MODE_PRIVATE)
            .getString("t_$appWidgetId", null)
        return if (saved == touchSig) {
            touchZonesBoundIds.add(appWidgetId)
            lastTouchSignatures[appWidgetId] = touchSig
            true
        } else {
            false
        }
    }

    private fun markCurrentLayoutAndTouch(appWidgetId: Int, touchSig: String?) {
        inflatedLayoutIds.add(appWidgetId)
        appContext.getSharedPreferences(LAYOUT_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("v_$appWidgetId", CURRENT_LAYOUT_VERSION)
            .apply {
                if (touchSig != null) {
                    putString("t_$appWidgetId", touchSig)
                } else {
                    remove("t_$appWidgetId")
                }
            }
            .apply()
    }

    private fun loadPresetCached(file: File): WidgetPreset? {
        val stamp = "${file.lastModified()}:${file.length()}"
        presetCache[file.path]?.let { if (it.first == stamp) return it.second }
        return runCatching { PresetJson.decode(file.readText(Charsets.UTF_8)) }.getOrNull()
            ?.also { presetCache[file.path] = stamp to it }
    }

    private fun pixelHash(bitmap: Bitmap): Long {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0 || bitmap.isRecycled) return 0L
        val stripRows = minOf(h, 16)
        val rowPixels = IntArray(w * stripRows)
        val rowBytes = ByteArray(w * stripRows * 4)
        val crc = CRC32()
        var y = 0
        while (y < h) {
            val rows = minOf(stripRows, h - y)
            bitmap.getPixels(rowPixels, 0, w, 0, y, w, rows)
            val count = w * rows
            var bi = 0
            for (i in 0 until count) {
                val p = rowPixels[i]
                rowBytes[bi++] = (p ushr 24).toByte()
                rowBytes[bi++] = (p ushr 16).toByte()
                rowBytes[bi++] = (p ushr 8).toByte()
                rowBytes[bi++] = p.toByte()
            }
            crc.update(rowBytes, 0, bi)
            y += rows
        }
        return crc.value
    }

    fun updateSingleWidget(
        appWidgetId: Int,
        slot: WidgetSlot,
        bundle: WidgetBundleRecord?,
        toggleStates: Map<String, Boolean>,
        styleOverride: WidgetStyleOverride = WidgetStyleOverride(),
        showRemovedPlaceholder: Boolean = false,
        overrideOptions: Bundle? = null,
        snapshotOverride: SystemSnapshot? = null,
        cycleStates: Map<String, Int> = emptyMap(),
        fastEncode: Boolean = false
    ) {
        // One render at a time per widget (minute alarm and TIME_TICK can fire together)
        synchronized(widgetLocks.getOrPut(appWidgetId) { Any() }) {
            renderWidget(appWidgetId, slot, bundle, toggleStates, styleOverride, showRemovedPlaceholder, overrideOptions, snapshotOverride, cycleStates, fastEncode)
        }
    }

    /**
     * Plays a crisp ~33 fps (8 frames x 30ms, ~210ms glide) Option B transition using up to 2
     * disjoint full-resolution dirty-region ROI overlays layered over the untouched full-res
     * `widget_canvas_image` WebP. Falls back cleanly to a crisp full-res WebP URI swap when
     * API < 31, > 2 disjoint regions change, or combined ROI bytes exceed [MAX_ANIM_SYNC_BYTES].
     */
    suspend fun animateWidgetTransition(
        appWidgetId: Int,
        slot: WidgetSlot,
        bundle: WidgetBundleRecord,
        toggleStates: Map<String, Boolean>,
        styleOverride: WidgetStyleOverride = WidgetStyleOverride(),
        fromSnapshot: SystemSnapshot,
        toSnapshot: SystemSnapshot,
        pulseScale: Boolean = true,
        cycleStates: Map<String, Int> = emptyMap(),
        tappedZoneVirtual: RectF? = null
    ) {
        val bundleDir = File(bundle.bundleDirPath)
        val presetFile = File(bundleDir, "preset.json")
        if (!presetFile.exists()) return
        val preset = loadPresetCached(presetFile) ?: return

        // If layout v4 (with widget_canvas_roi_0/1 overlays) isn't inflated yet for this widget ID,
        // perform one full updateAppWidget() render to inflate it cleanly before future animated taps.
        if (!hasCurrentLayout(appWidgetId)) {
            updateSingleWidget(
                appWidgetId = appWidgetId,
                slot = slot,
                bundle = bundle,
                toggleStates = toggleStates,
                styleOverride = styleOverride,
                snapshotOverride = toSnapshot.copy(animT = 1f),
                cycleStates = cycleStates
            )
            return
        }

        val genCounter = animGenerations.getOrPut(appWidgetId) { AtomicLong(0L) }
        val myGen = genCounter.incrementAndGet()
        activeAnimIds.add(appWidgetId)
        val geom = resolveTargetGeometry(appWidgetId, slot, null)
        val targetW = geom.targetW
        val targetH = geom.targetH
        val useVectorAnim = isAnimBundle(bundle)
        val launcherHash = resolveHomeLauncherPackages().hashCode()
        val sameSnapshot = fromSnapshot == toSnapshot

        var fromHiResBmp: Bitmap? = null
        var toHiResBmp: Bitmap? = null
        val roiFromCrops = ArrayList<Bitmap>(WidgetRoiPlanner.MAX_ROI_REGIONS)
        val roiToCrops = ArrayList<Bitmap>(WidgetRoiPlanner.MAX_ROI_REGIONS)
        val roiBackdrops = ArrayList<Bitmap?>(WidgetRoiPlanner.MAX_ROI_REGIONS)
        val roiFrames = ArrayList<ArrayList<Bitmap>>(WidgetRoiPlanner.MAX_ROI_REGIONS)
        var finalHiResUri: Uri? = null
        var finalSignature: String? = null

        try {
            // 1. Render matched full-resolution start and end frames (never mix low-res sync and hi-res sources).
            val toHiRes = renderer.render(
                preset = preset,
                bundleDir = bundleDir,
                targetWidthPx = targetW,
                targetHeightPx = targetH,
                toggleStates = toggleStates,
                styleOverride = styleOverride,
                fillTargetBounds = true,
                animT = 1f,
                snapshotOverride = toSnapshot.copy(animT = 1f),
                cycleStates = cycleStates
            )
            toHiResBmp = toHiRes
            if (genCounter.get() != myGen) return

            val fromHiRes = if (sameSnapshot && !useVectorAnim) {
                toHiRes
            } else {
                val fromSnapEff = if (sameSnapshot && useVectorAnim) {
                    toSnapshot.copy(animT = 0f)
                } else {
                    fromSnapshot.copy(animT = 1f)
                }
                val fromAnimT = if (sameSnapshot && useVectorAnim) 0f else 1f
                renderer.render(
                    preset = preset,
                    bundleDir = bundleDir,
                    targetWidthPx = targetW,
                    targetHeightPx = targetH,
                    toggleStates = toggleStates,
                    styleOverride = styleOverride,
                    fillTargetBounds = true,
                    animT = fromAnimT,
                    snapshotOverride = fromSnapEff,
                    cycleStates = cycleStates
                ).also { fromHiResBmp = it }
            }
            if (genCounter.get() != myGen) return

            val outW = toHiRes.width
            val outH = toHiRes.height
            val pixelCount = outW * outH
            val fromPixels = IntArray(pixelCount)
            val toPixels = IntArray(pixelCount)
            fromHiRes.getPixels(fromPixels, 0, outW, 0, 0, outW, outH)
            if (fromHiRes !== toHiRes) {
                toHiRes.getPixels(toPixels, 0, outW, 0, 0, outW, outH)
            } else {
                System.arraycopy(fromPixels, 0, toPixels, 0, pixelCount)
            }

            // 2. Plan up to 2 disjoint full-res dirty ROIs and isolate button-only pulse target.
            val transform = WidgetRenderTransform.compute(
                preset = preset,
                targetWidthPx = targetW,
                targetHeightPx = targetH,
                styleOverride = styleOverride,
                fillTargetBounds = true
            )
            val buttonCandidatesPx = if (pulseScale) {
                WidgetRoiPlanner.collectButtonCandidateRects(preset)
                    .map { WidgetRoiPlanner.virtualRectToPixelRect(it, transform, outW, outH) }
                    .filter { !it.isEmpty() }
            } else {
                emptyList()
            }
            val tappedZonePx = if (pulseScale && tappedZoneVirtual != null) {
                WidgetRoiPlanner.virtualRectToPixelRect(tappedZoneVirtual, transform, outW, outH)
                    .takeIf { !it.isEmpty() }
            } else {
                null
            }
            val initialDirty = if (fromHiRes === toHiRes) {
                emptyList<RoiRect>() to RoiFallbackReason.NO_CHANGE
            } else {
                WidgetRoiPlanner.findDirtyRegions(fromPixels, toPixels, outW, outH)
            }
            val buttonRectPx = if (pulseScale) {
                WidgetRoiPlanner.resolveButtonRectPx(buttonCandidatesPx, tappedZonePx, initialDirty.first)
            } else {
                null
            }
            val avoidRects = if (buttonRectPx != null) {
                buttonCandidatesPx.filter { !it.intersects(buttonRectPx) }
            } else {
                emptyList()
            }

            // Stream up to 2 disjoint full-res Bitmap ROI overlays (API 31+, combined <= 660KB):
            // HyperOS 4.0 hyos_spawner rejects setImageIcon (BAD_VALUE), ignores setImageAlpha/setAlpha,
            // skips INVISIBLE URIs, and flashes 8ms on every mid-animation setImageViewUri push,
            // whereas setImageViewBitmap delivers 8/8 zero-blink frames at ~33 fps with 0ms encode.
            val plan = WidgetRoiPlanner.planRoiTransition(
                fromPixels = fromPixels,
                toPixels = toPixels,
                width = outW,
                height = outH,
                sdkInt = Build.VERSION.SDK_INT,
                maxBytes = MAX_ANIM_SYNC_BYTES,
                pulseScale = pulseScale,
                buttonRectPx = buttonRectPx,
                avoidRectsForPulse = avoidRects,
                precomputedDirty = initialDirty
            )

            if (!plan.canUseRoi) {
                if (plan.fallbackReason == RoiFallbackReason.NO_CHANGE) {
                    if (appWidgetId in roiOverlayVisibleIds || appWidgetId in animLayerVisibleIds) {
                        synchronized(widgetLocks.getOrPut(appWidgetId) { Any() }) {
                            if (genCounter.get() == myGen) {
                                val clearViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                                    setViewVisibility(R.id.widget_canvas_image, View.VISIBLE)
                                    setViewVisibility(R.id.widget_canvas_anim, View.INVISIBLE)
                                    setImageViewBitmap(R.id.widget_canvas_anim, null)
                                    resetRoiViews(this)
                                }
                                widgetManager.partiallyUpdateAppWidget(appWidgetId, clearViews)
                                animLayerVisibleIds.remove(appWidgetId)
                                roiOverlayVisibleIds.remove(appWidgetId)
                                lastRoiLayoutKeys.remove(appWidgetId)
                            }
                        }
                    }
                    return
                }
                Log.d(TAG, "ROI fallback id=$appWidgetId reason=${plan.fallbackReason} -> full-res WebP URI swap")
                        val sig = "${pixelHash(toHiRes)}|${outW}x$outH|${bundle.id}|$slot|" +
                            "${preset.hashCode()}|${styleOverride.hashCode()}|$launcherHash"
                        finalSignature = sig
                        finalHiResUri = writeRenderAndGrantUri(appWidgetId, toHiRes, keepAtLeast = 6)
                        synchronized(widgetLocks.getOrPut(appWidgetId) { Any() }) {
                            if (genCounter.get() == myGen) {
                                val fallbackViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                                    if (finalHiResUri != null) {
                                        setImageViewUri(R.id.widget_canvas_image, finalHiResUri)
                                    } else {
                                        val safe = downsampleUnderBinderLimit(toHiRes)
                                        setImageViewBitmap(R.id.widget_canvas_image, safe)
                                        if (safe !== toHiRes) safe.recycle()
                                    }
                                    setViewVisibility(R.id.widget_canvas_image, View.VISIBLE)
                                    setViewVisibility(R.id.widget_canvas_anim, View.INVISIBLE)
                                    setImageViewBitmap(R.id.widget_canvas_anim, null)
                                    resetRoiViews(this)
                                }
                                widgetManager.partiallyUpdateAppWidget(appWidgetId, fallbackViews)
                                animLayerVisibleIds.remove(appWidgetId)
                                roiOverlayVisibleIds.remove(appWidgetId)
                                lastRoiLayoutKeys.remove(appWidgetId)
                                lastRenderedBundleIds[appWidgetId] = bundle.id
                                lastSignatures[appWidgetId] = sig
                            }
                        }
                return
            }

            val rois = plan.regions
            val roiCount = rois.size
            val hasPixelChange = initialDirty.second != RoiFallbackReason.NO_CHANGE || useVectorAnim
            val hostScale = resolveOverlayHostScale()
            val overlayHostW = geom.hostWidthDp * hostScale
            val overlayHostH = geom.hostHeightDp * hostScale
            val roiRectsDp = rois.map {
                WidgetRoiPlanner.computeHostOverlayRectDp(it.rect, outW, outH, overlayHostW, overlayHostH)
            }
            val layoutKey = roiRectsDp.joinToString(";") {
                "${it.leftDp},${it.topDp},${it.widthDp},${it.heightDp}"
            }

            // 3. Extract matched full-res ROI crops and build opaque local backdrops strictly for pulsed buttons.
            for (planned in rois) {
                val r = planned.rect
                val fromCrop = Bitmap.createBitmap(fromHiRes, r.left, r.top, r.width, r.height)
                roiFromCrops.add(fromCrop)
                val toCrop = if (fromHiRes === toHiRes) {
                    fromCrop
                } else {
                    Bitmap.createBitmap(toHiRes, r.left, r.top, r.width, r.height)
                }
                roiToCrops.add(toCrop)

                val backdropBmp = if (planned.isPulseTarget) {
                    val cropPixels = IntArray(r.width * r.height)
                    fromCrop.getPixels(cropPixels, 0, r.width, 0, 0, r.width, r.height)
                    WidgetRoiPlanner.buildCoonsBackdropPixels(cropPixels, r.width, r.height)?.let { bg ->
                        Bitmap.createBitmap(bg, r.width, r.height, Bitmap.Config.ARGB_8888)
                    }
                } else {
                    null
                }
                roiBackdrops.add(backdropBmp)
                roiFrames.add(ArrayList(ANIM_FRAME_PROGRESS.size))
            }

            // Done reading full-res `fromHiRes`; free it only when no ROI crop aliases the full Bitmap.
            if (fromHiRes !== toHiRes &&
                roiFromCrops.none { it === fromHiRes } &&
                roiToCrops.none { it === fromHiRes } &&
                !fromHiRes.isRecycled
            ) {
                fromHiRes.recycle()
                fromHiResBmp = null
            }

            // 4. Generate 8 full-res ROI frames at ~33 fps (30ms cadence, ~210ms glide).
            val lastIdx = ANIM_FRAME_PROGRESS.lastIndex
            if (useVectorAnim) {
                for (i in 0 until lastIdx) {
                    if (genCounter.get() != myGen) return
                    val t = ANIM_FRAME_PROGRESS[i]
                    val fullFrame = renderer.render(
                        preset = preset,
                        bundleDir = bundleDir,
                        targetWidthPx = targetW,
                        targetHeightPx = targetH,
                        toggleStates = toggleStates,
                        styleOverride = styleOverride,
                        fillTargetBounds = true,
                        animT = t,
                        snapshotOverride = toSnapshot.copy(animT = t),
                        cycleStates = cycleStates
                    )
                    try {
                        for (ri in 0 until roiCount) {
                            val planned = rois[ri]
                            val r = planned.rect
                            val rawCrop = Bitmap.createBitmap(fullFrame, r.left, r.top, r.width, r.height)
                            val cropped = if (rawCrop === fullFrame) {
                                fullFrame.copy(Bitmap.Config.ARGB_8888, false) ?: rawCrop
                            } else {
                                rawCrop
                            }
                            val pulse = if (planned.isPulseTarget && roiBackdrops[ri] != null) ANIM_PULSE_SCALES[i] else 1f
                            val frameBmp = if (abs(pulse - 1f) > 0.0005f) {
                                WidgetCanvasRenderer.renderRoiCompositeFrame(
                                    fromCrop = cropped,
                                    toCrop = cropped,
                                    progress = 1f,
                                    pulseScale = pulse,
                                    backdropBitmap = roiBackdrops[ri]
                                ).also { if (it !== cropped && it !== fullFrame) cropped.recycle() }
                            } else {
                                cropped
                            }
                            roiFrames[ri].add(frameBmp)
                        }
                    } finally {
                        if (!fullFrame.isRecycled && roiFrames.none { list -> list.any { it === fullFrame } }) {
                            fullFrame.recycle()
                        }
                    }
                }
                for (ri in 0 until roiCount) {
                    roiFrames[ri].add(roiToCrops[ri])
                }
            } else {
                for (ri in 0 until roiCount) {
                    val planned = rois[ri]
                    val fromCrop = roiFromCrops[ri]
                    val toCrop = roiToCrops[ri]
                    val backdrop = roiBackdrops[ri]
                    val canPulse = planned.isPulseTarget && backdrop != null
                    for (i in 0 until lastIdx) {
                        if (genCounter.get() != myGen) return
                        val t = ANIM_FRAME_PROGRESS[i]
                        val pulse = if (canPulse) ANIM_PULSE_SCALES[i] else 1f
                        roiFrames[ri].add(
                            WidgetCanvasRenderer.renderRoiCompositeFrame(
                                fromCrop = fromCrop,
                                toCrop = toCrop,
                                progress = t,
                                pulseScale = pulse,
                                backdropBitmap = backdrop
                            )
                        )
                    }
                    roiFrames[ri].add(toCrop)
                }
            }

            // 5. Pre-warm ROI overlay(s) while INVISIBLE (never GONE) and overlap lossless WebP encode
            // with the 34ms layout/upload window; widget_canvas_image stays VISIBLE underneath throughout.
            val boundsChanged = lastRoiLayoutKeys[appWidgetId] != layoutKey
            val needsPrime = shouldPrimeAnimLayer(appWidgetId in roiOverlayVisibleIds) || boundsChanged
            if (needsPrime) {
                val primeViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                    setViewVisibility(R.id.widget_canvas_anim, View.INVISIBLE)
                    setImageViewBitmap(R.id.widget_canvas_anim, null)
                    for (ri in ROI_VIEW_IDS.indices) {
                        val viewId = ROI_VIEW_IDS[ri]
                        setViewVisibility(viewId, View.INVISIBLE)
                        if (ri < roiCount) {
                            applyRoiOverlayGeometry(this, viewId, roiRectsDp[ri])
                            setImageViewBitmap(viewId, roiFrames[ri][0])
                        } else {
                            setImageViewBitmap(viewId, null)
                        }
                    }
                }
                widgetManager.partiallyUpdateAppWidget(appWidgetId, primeViews)
                val primeSentAt = SystemClock.elapsedRealtime()

                if (hasPixelChange) {
                    finalSignature = "${pixelHash(toHiRes)}|${outW}x$outH|${bundle.id}|$slot|" +
                        "${preset.hashCode()}|${styleOverride.hashCode()}|$launcherHash"
                    finalHiResUri = writeRenderAndGrantUri(appWidgetId, toHiRes, keepAtLeast = 6)
                }
                if ((!hasPixelChange || finalHiResUri != null) &&
                    roiFromCrops.none { it === toHiRes } &&
                    roiToCrops.none { it === toHiRes } &&
                    !toHiRes.isRecycled
                ) {
                    toHiRes.recycle()
                    toHiResBmp = null
                }
                if (fromHiRes !== toHiRes) {
                    fromHiResBmp = null
                }

                if (genCounter.get() != myGen) return
                val remainingPrime = computeRemainingPrimeDelayMs(SystemClock.elapsedRealtime() - primeSentAt)
                if (remainingPrime > 0L) {
                    delay(remainingPrime)
                }
                if (genCounter.get() != myGen) return

                val showViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                    for (ri in 0 until roiCount) {
                        setViewVisibility(ROI_VIEW_IDS[ri], View.VISIBLE)
                    }
                }
                widgetManager.partiallyUpdateAppWidget(appWidgetId, showViews)
                roiOverlayVisibleIds.add(appWidgetId)
                animLayerVisibleIds.remove(appWidgetId)
                lastRoiLayoutKeys[appWidgetId] = layoutKey
                delay(ANIM_FRAME_DELAY_MS)
            } else {
                if (hasPixelChange) {
                    finalSignature = "${pixelHash(toHiRes)}|${outW}x$outH|${bundle.id}|$slot|" +
                        "${preset.hashCode()}|${styleOverride.hashCode()}|$launcherHash"
                    finalHiResUri = writeRenderAndGrantUri(appWidgetId, toHiRes, keepAtLeast = 6)
                }
                if ((!hasPixelChange || finalHiResUri != null) &&
                    roiFromCrops.none { it === toHiRes } &&
                    roiToCrops.none { it === toHiRes } &&
                    !toHiRes.isRecycled
                ) {
                    toHiRes.recycle()
                    toHiResBmp = null
                }
                if (fromHiRes !== toHiRes) {
                    fromHiResBmp = null
                }

                if (genCounter.get() != myGen) return
                val frame0Views = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                    for (ri in 0 until roiCount) {
                        setImageViewBitmap(ROI_VIEW_IDS[ri], roiFrames[ri][0])
                    }
                }
                widgetManager.partiallyUpdateAppWidget(appWidgetId, frame0Views)
                delay(ANIM_FRAME_DELAY_MS)
            }

            Log.d(
                TAG,
                "ROI bitmap id=$appWidgetId ${outW}x$outH regions=$roiCount scale=$hostScale bytes=${rois.sumOf { it.rect.byteCount }} pulse=${rois.any { it.isPulseTarget }}"
            )

            // Stream remaining frames strictly onto the active ROI overlay(s).
            for (i in 1..lastIdx) {
                if (genCounter.get() != myGen) return
                val frameViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                    for (ri in 0 until roiCount) {
                        setImageViewBitmap(ROI_VIEW_IDS[ri], roiFrames[ri][i])
                    }
                    if (i == lastIdx && finalHiResUri != null) {
                        // Start silent async full-res WebP decode underneath the settled ROI overlay(s)
                        setImageViewUri(R.id.widget_canvas_image, finalHiResUri)
                    }
                }
                widgetManager.partiallyUpdateAppWidget(appWidgetId, frameViews)
                if (i < lastIdx) {
                    delay(ANIM_FRAME_DELAY_MS)
                }
            }

            // 6. Hold settled ROI pixels during async WebP decode (260ms), then clear overlays cleanly.
            if (genCounter.get() == myGen) {
                delay(if (finalHiResUri != null) 260L else ANIM_FRAME_DELAY_MS)
                synchronized(widgetLocks.getOrPut(appWidgetId) { Any() }) {
                    if (genCounter.get() == myGen) {
                        val fallbackBitmap = if (hasPixelChange && finalHiResUri == null && !toHiRes.isRecycled) {
                            downsampleUnderBinderLimit(toHiRes)
                        } else {
                            null
                        }
                        try {
                            val commitViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                                if (fallbackBitmap != null) {
                                    setImageViewBitmap(R.id.widget_canvas_image, fallbackBitmap)
                                }
                                setViewVisibility(R.id.widget_canvas_image, View.VISIBLE)
                                setViewVisibility(R.id.widget_canvas_anim, View.INVISIBLE)
                                setImageViewBitmap(R.id.widget_canvas_anim, null)
                                resetRoiViews(this)
                            }
                            widgetManager.partiallyUpdateAppWidget(appWidgetId, commitViews)
                        } finally {
                            if (fallbackBitmap != null && fallbackBitmap !== toHiRes && !fallbackBitmap.isRecycled) {
                                fallbackBitmap.recycle()
                            }
                        }
                        animLayerVisibleIds.remove(appWidgetId)
                        roiOverlayVisibleIds.remove(appWidgetId)
                        lastRoiLayoutKeys.remove(appWidgetId)
                        if (finalHiResUri != null || fallbackBitmap != null) {
                            lastRenderedBundleIds[appWidgetId] = bundle.id
                            if (finalSignature != null) lastSignatures[appWidgetId] = finalSignature
                        }
                    }
                }
            }
        } finally {
            if (genCounter.get() == myGen) {
                activeAnimIds.remove(appWidgetId)
            }
            val recycled = HashSet<Bitmap>()
            fun safeRecycle(bmp: Bitmap?) {
                if (bmp != null && recycled.add(bmp) && !bmp.isRecycled) bmp.recycle()
            }
            roiFrames.forEach { frames -> frames.forEach(::safeRecycle) }
            roiBackdrops.forEach(::safeRecycle)
            roiToCrops.forEach(::safeRecycle)
            roiFromCrops.forEach(::safeRecycle)
            safeRecycle(fromHiResBmp)
            safeRecycle(toHiResBmp)
        }
    }

    private fun applyRoiOverlayGeometry(
        views: RemoteViews,
        viewId: Int,
        rectDp: HostOverlayRectDp
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setViewLayoutWidth(viewId, rectDp.widthDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(viewId, rectDp.heightDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutMargin(viewId, RemoteViews.MARGIN_LEFT, rectDp.leftDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutMargin(viewId, RemoteViews.MARGIN_TOP, rectDp.topDp, TypedValue.COMPLEX_UNIT_DIP)
        }
    }

    private fun resetRoiViews(views: RemoteViews) {
        for (viewId in ROI_VIEW_IDS) {
            views.setViewVisibility(viewId, View.INVISIBLE)
            views.setImageViewBitmap(viewId, null)
        }
    }

    /**
     * HyperOS 4.0 / POCO Launcher (`com.mi.android.globallauncher`) insets `widget_container`
     * uniformly to ~0.9555x of the cell dimensions reported in `OPTION_APPWIDGET_SIZES`
     * (measured on 4x2: 324.9x162.8dp actual vs 340.1x170.3dp reported -> 0.9554w / 0.9558h).
     */
    private fun resolveOverlayHostScale(): Float {
        val defaultPkg = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            appContext.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
        }.getOrNull()
        return if (defaultPkg == "com.mi.android.globallauncher") {
            HYPEROS_POCO_HOST_INSET_SCALE
        } else {
            1.0f
        }
    }

    private fun renderWidget(
        appWidgetId: Int,
        slot: WidgetSlot,
        bundle: WidgetBundleRecord?,
        toggleStates: Map<String, Boolean>,
        styleOverride: WidgetStyleOverride,
        showRemovedPlaceholder: Boolean = false,
        overrideOptions: Bundle? = null,
        snapshotOverride: SystemSnapshot? = null,
        cycleStates: Map<String, Int> = emptyMap(),
        fastEncode: Boolean = false
    ) {
        if (snapshotOverride == null && overrideOptions == null && appWidgetId in activeAnimIds) {
            return
        }
        val views = RemoteViews(appContext.packageName, R.layout.widget_canvas_host)

        if (bundle == null) {
            val (targetW, targetH) = resolveTargetPixels(appWidgetId, slot, overrideOptions)
            val isRemoved = showRemovedPlaceholder
            val title = if (isRemoved) "Widget Removed" else "Aether ${slot.label}"
            val subtitle = if (isRemoved) "Tap to pick a widget" else "Tap to choose widget"
            val sig = if (isRemoved) "removed|$targetW|$targetH|$slot" else "empty|$targetW|$targetH|$slot"
            if (lastSignatures[appWidgetId] != sig) {
                val bmp = renderPlaceholderCard(
                    targetW = targetW,
                    targetH = targetH,
                    title = title,
                    subtitle = subtitle,
                    slotLabel = slot.label
                )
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
                views.setViewVisibility(R.id.widget_canvas_image, View.VISIBLE)
                views.setViewVisibility(R.id.widget_canvas_anim, View.INVISIBLE)
                views.setImageViewBitmap(R.id.widget_canvas_anim, null)
                resetRoiViews(views)
                views.setViewVisibility(R.id.widget_canvas_back, View.GONE)
                views.setImageViewBitmap(R.id.widget_canvas_back, null)
                views.setContentDescription(R.id.widget_root, "$title. $subtitle")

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
                    for (row in 0 until GRID_ROWS) {
                        for (col in 0 until GRID_COLS) {
                            views.setOnClickPendingIntent(TOUCH_GRID_IDS[row][col], pi)
                        }
                    }
                }
                touchZonesBoundIds.remove(appWidgetId)
                lastTouchSignatures.remove(appWidgetId)
                lastRenderedBundleIds.remove(appWidgetId)
                widgetManager.updateAppWidget(appWidgetId, views)
                markCurrentLayoutAndTouch(appWidgetId, null)
                animLayerVisibleIds.remove(appWidgetId)
                roiOverlayVisibleIds.remove(appWidgetId)
                lastRoiLayoutKeys.remove(appWidgetId)
                lastSignatures[appWidgetId] = sig
            }
            return
        }

        val bundleDir = File(bundle.bundleDirPath)
        val presetFile = File(bundleDir, "preset.json")
        if (!presetFile.exists()) return

        val preset = loadPresetCached(presetFile) ?: return
        val (targetW, targetH) = resolveTargetPixels(appWidgetId, slot, overrideOptions)

        val bitmap = renderer.render(
            preset = preset,
            bundleDir = bundleDir,
            targetWidthPx = targetW,
            targetHeightPx = targetH,
            toggleStates = toggleStates,
            styleOverride = styleOverride,
            fillTargetBounds = true,
            snapshotOverride = snapshotOverride,
            cycleStates = cycleStates
        )

        // Nothing visible changed: skip WebP encoding, disk write and launcher IPC
        val signature = "${pixelHash(bitmap)}|${bitmap.width}x${bitmap.height}|${bundle.id}|$slot|" +
            "${preset.hashCode()}|${styleOverride.hashCode()}|${resolveHomeLauncherPackages().hashCode()}"
        if (lastSignatures[appWidgetId] == signature) {
            bitmap.recycle()
            return
        }

        var usedUri = false
        try {
            val uri = writeRenderAndGrantUri(appWidgetId, bitmap, fastEncode = fastEncode)
            if (uri != null) {
                views.setImageViewUri(R.id.widget_canvas_image, uri)
                usedUri = true
            } else {
                Log.e(
                    TAG,
                    "FileProvider URI unavailable for widget $appWidgetId (${bitmap.width}x${bitmap.height}); falling back to <=750KB IPC bitmap"
                )
                val safeBitmap = downsampleUnderBinderLimit(bitmap)
                views.setImageViewBitmap(R.id.widget_canvas_image, safeBitmap)
                if (safeBitmap !== bitmap) safeBitmap.recycle()
            }
        } finally {
            bitmap.recycle()
        }

        views.setViewVisibility(R.id.widget_canvas_image, View.VISIBLE)
        views.setViewVisibility(R.id.widget_canvas_anim, View.INVISIBLE)
        views.setImageViewBitmap(R.id.widget_canvas_anim, null)
        resetRoiViews(views)
        views.setViewVisibility(R.id.widget_canvas_back, View.GONE)
        views.setImageViewBitmap(R.id.widget_canvas_back, null)
        views.setContentDescription(R.id.widget_root, bundle.name)

        val effectiveZones = preset.effectiveTouchZones()
        val touchSig = "${bundle.id}|$slot|${effectiveZones.hashCode()}|${preset.defaultTapAction.hashCode()}|" +
            "${styleOverride.tapOverride}|${styleOverride.customTapPackage}|${targetW}x$targetH|${styleOverride.contentScale}|${styleOverride.anchor}|${styleOverride.offsetX}|${styleOverride.offsetY}|$sessionEpoch"
        if (usedUri && hasCurrentLayout(appWidgetId) && hasMatchingTouchSignature(appWidgetId, touchSig)) {
            widgetManager.partiallyUpdateAppWidget(appWidgetId, views)
        } else {
            bindTouchZones(views, appWidgetId, slot, preset, styleOverride, targetW, targetH)
            widgetManager.updateAppWidget(appWidgetId, views)
            touchZonesBoundIds.add(appWidgetId)
            lastTouchSignatures[appWidgetId] = touchSig
            markCurrentLayoutAndTouch(appWidgetId, touchSig)
        }
        animLayerVisibleIds.remove(appWidgetId)
        roiOverlayVisibleIds.remove(appWidgetId)
        lastRoiLayoutKeys.remove(appWidgetId)
        lastRenderedBundleIds[appWidgetId] = bundle.id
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

        val previewW = (slot.defaultWidthDp * 3).coerceIn(320, 960)
        val previewH = (slot.defaultHeightDp * 3).coerceIn(180, 960)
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

    /**
     * Publishes a bounded, slot-matched generated widget preview on Android 15+ (API 35+)
     * via [AppWidgetManager.setWidgetPreview], gated by a >=35-minute per-slot cooldown and
     * deterministic content hash deduplication. Never mutates live widget state.
     */
    fun publishGeneratedPreviewIfEligible(
        slot: WidgetSlot,
        bundle: WidgetBundleRecord?,
        toggleStates: Map<String, Boolean>,
        styleOverride: WidgetStyleOverride = WidgetStyleOverride(),
        cycleStates: Map<String, Int> = emptyMap(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        if (bundle == null) return false

        return synchronized(previewLocks.getOrPut(slot) { Any() }) {
            runCatching {
                val bundleDir = File(bundle.bundleDirPath)
                val presetFile = File(bundleDir, "preset.json")
                if (!presetFile.exists()) return@runCatching false

                val rawPreset = presetFile.readText(Charsets.UTF_8)
                val nightMode = appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                val (previewW, previewH) = computePreviewDimensions(slot)
                val candidateHash = computePreviewHash(
                    slot = slot,
                    bundleId = bundle.id,
                    presetJson = rawPreset,
                    styleOverride = styleOverride,
                    nightModeMask = nightMode,
                    widthPx = previewW,
                    heightPx = previewH
                )

                val prefs = appContext.getSharedPreferences(PREVIEW_PREFS_NAME, Context.MODE_PRIVATE)
                val hashKey = "h_${slot.name}"
                val timeKey = "ts_${slot.name}"
                val lastHash = prefs.getString(hashKey, null)
                val lastPublishedMs = prefs.getLong(timeKey, 0L)

                val decision = evaluatePreviewPublishEligibility(
                    nowEpochMs = nowEpochMs,
                    lastPublishedEpochMs = lastPublishedMs,
                    lastPublishedHash = lastHash,
                    candidateHash = candidateHash
                )
                if (!decision.shouldPublish) {
                    Log.d(TAG, "Skip generated preview slot=$slot reason=${decision.reason}")
                    return@runCatching false
                }

                val preset = loadPresetCached(presetFile) ?: return@runCatching false
                val rawBitmap = renderer.render(
                    preset = preset,
                    bundleDir = bundleDir,
                    targetWidthPx = previewW,
                    targetHeightPx = previewH,
                    toggleStates = toggleStates,
                    styleOverride = styleOverride,
                    fillTargetBounds = true,
                    cycleStates = cycleStates
                )
                val safeBitmap = try {
                    downsampleUnderBinderLimit(rawBitmap, MAX_PREVIEW_BITMAP_BYTES)
                } catch (t: Throwable) {
                    if (!rawBitmap.isRecycled) rawBitmap.recycle()
                    throw t
                }
                val sentW = safeBitmap.width
                val sentH = safeBitmap.height

                val accepted = try {
                    val previewViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                        setImageViewBitmap(R.id.widget_canvas_image, safeBitmap)
                        setViewVisibility(R.id.widget_canvas_image, View.VISIBLE)
                        setViewVisibility(R.id.widget_canvas_anim, View.INVISIBLE)
                        resetRoiViews(this)
                        setViewVisibility(R.id.widget_canvas_back, View.GONE)
                        setContentDescription(R.id.widget_root, bundle.name)
                    }
                    widgetManager.setWidgetPreview(
                        providerComponent(slot),
                        AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                        previewViews
                    )
                } finally {
                    if (safeBitmap !== rawBitmap && !safeBitmap.isRecycled) safeBitmap.recycle()
                    if (!rawBitmap.isRecycled) rawBitmap.recycle()
                }

                // Back off >=35 min even when OS rate-limits, but only store hash when accepted
                // so a throttled update retries cleanly once cooldown expires.
                prefs.edit()
                    .putLong(timeKey, nowEpochMs)
                    .apply {
                        if (accepted) {
                            putString(hashKey, candidateHash)
                        }
                    }
                    .apply()

                Log.d(TAG, "Generated preview slot=$slot accepted=$accepted size=${sentW}x${sentH}")
                accepted
            }.onFailure { err ->
                Log.w(TAG, "publishGeneratedPreviewIfEligible failed for slot=$slot: ${err.message}")
            }.getOrDefault(false)
        }
    }

    private data class TargetGeometry(
        val targetW: Int,
        val targetH: Int,
        val hostWidthDp: Float,
        val hostHeightDp: Float
    )

    private fun resolveTargetPixels(
        appWidgetId: Int,
        slot: WidgetSlot,
        overrideOptions: Bundle? = null
    ): Pair<Int, Int> = resolveTargetGeometry(appWidgetId, slot, overrideOptions).let { it.targetW to it.targetH }

    private fun resolveTargetGeometry(
        appWidgetId: Int,
        slot: WidgetSlot,
        overrideOptions: Bundle? = null
    ): TargetGeometry {
        val opts: Bundle = overrideOptions ?: widgetManager.getAppWidgetOptions(appWidgetId)
        val isLandscape = appContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

        // Android reports portrait bounds as (MIN_WIDTH, MAX_HEIGHT) and landscape as (MAX_WIDTH, MIN_HEIGHT)
        val baseWidthDp = if (isLandscape) {
            maxW.takeIf { it > 0 } ?: minW.takeIf { it > 0 } ?: slot.defaultWidthDp
        } else {
            minW.takeIf { it > 0 } ?: maxW.takeIf { it > 0 } ?: slot.defaultWidthDp
        }
        val baseHeightDp = if (isLandscape) {
            minH.takeIf { it > 0 } ?: maxH.takeIf { it > 0 } ?: slot.defaultHeightDp
        } else {
            maxH.takeIf { it > 0 } ?: minH.takeIf { it > 0 } ?: slot.defaultHeightDp
        }
        var hostWidthDp = baseWidthDp.toFloat()
        var hostHeightDp = baseHeightDp.toFloat()

        // Android 12+ launchers may report exact container sizes via OPTION_APPWIDGET_SIZES; pick orientation-matched entry.
        val sizesSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            val sizes: ArrayList<SizeF>? = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    opts.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
                } else {
                    opts.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                }
            }.getOrNull()
            if (!sizes.isNullOrEmpty()) {
                val chosen = if (sizes.size == 1) {
                    sizes[0]
                } else {
                    sizes.minByOrNull { abs(it.width - baseWidthDp) + abs(it.height - baseHeightDp) }
                }
                if (chosen != null && chosen.width > 0f && chosen.height > 0f) {
                    hostWidthDp = chosen.width
                    hostHeightDp = chosen.height
                }
                sizes.joinToString(",") { "${it.width.roundToInt()}x${it.height.roundToInt()}" }
            } else {
                "none"
            }
        } else {
            "n/a"
        }

        val dm = appContext.resources.displayMetrics
        val scale = dm.density.coerceAtLeast(1f).coerceAtMost(4.0f)
        // Slight oversampling keeps thin vector strokes & text razor-sharp on high-DPI HyperOS launchers
        val crispScale = (scale * 1.25f).coerceIn(2.0f, 4.5f)
        val baseW = (hostWidthDp * crispScale).coerceAtLeast(1f)
        val baseH = (hostHeightDp * crispScale).coerceAtLeast(1f)
        // Adaptive Native Floor: guarantees 1:1 screen-width sharpness even if POCO/HyperOS scales a widget visually without updating bounds
        val screenMinPx = min(dm.widthPixels, dm.heightPixels).coerceIn(720, 1440)
        val longEdge = max(baseW, baseH)
        val boost = if (longEdge < screenMinPx) screenMinPx / longEdge else 1f
        val pxW = (baseW * boost).roundToInt().coerceIn(220, WidgetCanvasRenderer.MAX_RENDER_DIM_PX)
        val pxH = (baseH * boost).roundToInt().coerceIn(220, WidgetCanvasRenderer.MAX_RENDER_DIM_PX)
        Log.d(
            TAG,
            "resolveTargetPixels id=$appWidgetId slot=$slot dp=($minW/$maxW x $minH/$maxH) sizes=[$sizesSummary] chosen=${String.format(Locale.US, "%.1f", hostWidthDp)}x${String.format(Locale.US, "%.1f", hostHeightDp)}dp floor=${screenMinPx}px boost=${String.format(Locale.US, "%.2f", boost)} -> ${pxW}x${pxH}px (src=${if (overrideOptions != null) "newOptions" else "manager"})"
        )
        return TargetGeometry(pxW, pxH, hostWidthDp, hostHeightDp)
    }

    private fun writeRenderAndGrantUri(
        appWidgetId: Int,
        bitmap: Bitmap,
        keepAtLeast: Int = 6,
        fastEncode: Boolean = false
    ): Uri? {
        return runCatching {
            val dir = directories.widgetRenders
            val prefix = "slot_${appWidgetId}_"
            val oldFiles = dir.listFiles { f -> f.name.startsWith(prefix) }
                .orEmpty()
                .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })

            val supportsWebp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            val ext = if (supportsWebp) "webp" else "png"
            val outFile = File(dir, "${prefix}${System.currentTimeMillis()}_${fileSeq.incrementAndGet()}.$ext")
            FileOutputStream(outFile).use { fos ->
                if (supportsWebp) {
                    if (fastEncode) {
                        bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 92, fos)
                    } else {
                        bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, fos)
                    }
                } else {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
            }

            val authority = "${appContext.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(appContext, authority, outFile)

            val homePackages = resolveHomeLauncherPackages()
            var grantedCount = 0
            for (pkg in homePackages) {
                val ok = runCatching {
                    appContext.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    true
                }.getOrDefault(false)
                if (ok) grantedCount++
            }

            // Keep recent renders so HyperOS never hits a deleted URI mid-decode during rapid resizes or 4-frame bursts
            for (stale in oldFiles.drop(keepAtLeast)) {
                runCatching {
                    val staleUri = FileProvider.getUriForFile(appContext, authority, stale)
                    appContext.revokeUriPermission(staleUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                stale.delete()
            }
            if (grantedCount == 0) null else uri
        }.onFailure { err ->
            Log.w(TAG, "writeRenderAndGrantUri failed for widget $appWidgetId: ${err.message}")
        }.getOrNull()
    }

    private fun resolveHomeLauncherPackages(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        launcherCache?.let { if (now - it.first < 60_000L && it.second.isNotEmpty()) return it.second }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val pm = appContext.packageManager
        val found = linkedSetOf<String>()

        runCatching {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNullTo(found) { it.activityInfo?.packageName }
        }
        if (found.isEmpty()) {
            runCatching {
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                    .mapNotNullTo(found) { it.activityInfo?.packageName }
            }
        }
        for (knownPkg in KNOWN_LAUNCHER_PACKAGES) {
            val installed = runCatching {
                pm.getPackageInfo(knownPkg, 0)
                true
            }.getOrDefault(false)
            if (installed) found.add(knownPkg)
        }
        return found.toSet().also { launcherCache = now to it }
    }

    private fun computeSyncDimensions(
        targetW: Int,
        targetH: Int,
        maxBytes: Int = MAX_ANIM_SYNC_BYTES
    ): Pair<Int, Int> = WidgetRoiPlanner.computeBoundedDimensions(targetW, targetH, maxBytes, minEdgePx = 64)

    private fun downsampleUnderBinderLimit(
        bitmap: Bitmap,
        maxBytes: Int = MAX_IPC_BITMAP_BYTES
    ): Bitmap {
        val bytes = bitmap.allocationByteCount
        if (bytes <= maxBytes) return bitmap
        val (w, h) = WidgetRoiPlanner.computeBoundedDimensions(bitmap.width, bitmap.height, maxBytes, minEdgePx = 64)
        return if (w == bitmap.width && h == bitmap.height) bitmap else Bitmap.createScaledBitmap(bitmap, w, h, true)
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
                    zones = preset.effectiveTouchZones(),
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
                is ToggleWifiAction,
                is ToggleBluetoothAction,
                is ToggleDataAction,
                is ToggleFlashlightAction,
                is ToggleAirplaneAction,
                is ToggleDndAction,
                is ToggleDarkModeAction,
                is TogglePowerSaveAction,
                is ToggleAutoRotateAction,
                is ToggleLocationAction,
                is ToggleNfcAction,
                is ToggleAutoBrightnessAction,
                is ToggleRingerAction,
                is CycleStateAction,
                is RefreshWeatherAction,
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
            WidgetTapOverride.CUSTOM_URI -> null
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
        requestCode = (appWidgetId * 37) + cellIndex,
        zoneRectVirtual = if (zone.width > 0f && zone.height > 0f) {
            RectF(zone.x, zone.y, zone.x + zone.width, zone.y + zone.height)
        } else {
            null
        }
    )

    private fun buildPendingIntentForAction(
        action: TouchAction,
        appWidgetId: Int,
        slot: WidgetSlot,
        requestCode: Int,
        zoneRectVirtual: RectF? = null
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
                if (specialMode != null && action.fallbackUri.isNullOrBlank()) {
                    launchActivityIntent(specialMode, null, requestCode, flags)
                } else if (specialMode != null) {
                    launchActivityIntent(specialMode, null, requestCode, flags, action.fallbackUri)
                } else {
                    launchActivityIntent(
                        WidgetLaunchActivity.MODE_URI,
                        action.uri,
                        requestCode,
                        flags,
                        action.fallbackUri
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
                flags,
                zoneRectVirtual
            )

            is MediaNextAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_MEDIA_NEXT,
                appWidgetId,
                slot,
                requestCode,
                flags,
                zoneRectVirtual
            )

            is MediaPrevAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_MEDIA_PREV,
                appWidgetId,
                slot,
                requestCode,
                flags,
                zoneRectVirtual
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
                flags,
                zoneRectVirtual
            )

            is VolumeDownAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_VOLUME_DOWN,
                appWidgetId,
                slot,
                requestCode,
                flags,
                zoneRectVirtual
            )

            is ToggleWifiAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_WIFI,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleBluetoothAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_BLUETOOTH,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleDataAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_DATA,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleFlashlightAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_FLASHLIGHT,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleAirplaneAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_AIRPLANE,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleDndAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_DND,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleDarkModeAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_DARK_MODE,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is TogglePowerSaveAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_POWER_SAVE,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleAutoRotateAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_AUTO_ROTATE,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleLocationAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_LOCATION,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleNfcAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_NFC,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleAutoBrightnessAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_AUTO_BRIGHTNESS,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is ToggleRingerAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_TOGGLE_RINGER,
                appWidgetId,
                slot,
                requestCode,
                flags
            )

            is CycleStateAction -> {
                val intent = Intent(appContext, WidgetActionReceiver::class.java).apply {
                    this.action = WidgetActionReceiver.ACTION_CYCLE_STATE
                    putExtra(WidgetActionReceiver.EXTRA_WIDGET_ID, appWidgetId)
                    putExtra(WidgetActionReceiver.EXTRA_SLOT_NAME, slot.name)
                    putExtra(WidgetActionReceiver.EXTRA_STATE_KEY, action.key)
                    putExtra(WidgetActionReceiver.EXTRA_CYCLE_COUNT, action.count.coerceAtLeast(2))
                }
                PendingIntent.getBroadcast(appContext, requestCode, intent, flags)
            }

            is RefreshWeatherAction -> broadcastActionIntent(
                WidgetActionReceiver.ACTION_REFRESH_WEATHER,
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
        flags: Int,
        fallbackUri: String? = null
    ): PendingIntent {
        val intent = Intent(appContext, WidgetLaunchActivity::class.java).apply {
            putExtra(WidgetLaunchActivity.EXTRA_MODE, mode)
            if (!value.isNullOrBlank()) {
                putExtra(WidgetLaunchActivity.EXTRA_VALUE, value)
            }
            if (!fallbackUri.isNullOrBlank()) {
                putExtra(WidgetLaunchActivity.EXTRA_FALLBACK_URI, fallbackUri)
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
        flags: Int,
        zoneRectVirtual: RectF? = null
    ): PendingIntent {
        val intent = Intent(appContext, WidgetActionReceiver::class.java).apply {
            action = actionName
            putExtra(WidgetActionReceiver.EXTRA_WIDGET_ID, appWidgetId)
            putExtra(WidgetActionReceiver.EXTRA_SLOT_NAME, slot.name)
            if (zoneRectVirtual != null) {
                putExtra(WidgetActionReceiver.EXTRA_ZONE_LEFT, zoneRectVirtual.left)
                putExtra(WidgetActionReceiver.EXTRA_ZONE_TOP, zoneRectVirtual.top)
                putExtra(WidgetActionReceiver.EXTRA_ZONE_RIGHT, zoneRectVirtual.right)
                putExtra(WidgetActionReceiver.EXTRA_ZONE_BOTTOM, zoneRectVirtual.bottom)
            }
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
            AetherUriCatalog.resolveLegacyLaunchMode(uri)

        private val lastSignatures = ConcurrentHashMap<Int, String>()
        private val touchZonesBoundIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val lastTouchSignatures = ConcurrentHashMap<Int, String>()
        private val lastRenderedBundleIds = ConcurrentHashMap<Int, String>()
        private val inflatedLayoutIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val activeAnimIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val animLayerVisibleIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val roiOverlayVisibleIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val lastRoiLayoutKeys = ConcurrentHashMap<Int, String>()
        private val widgetLocks = ConcurrentHashMap<Int, Any>()
        private val previewLocks = ConcurrentHashMap<WidgetSlot, Any>()
        private val animGenerations = ConcurrentHashMap<Int, AtomicLong>()
        private val optimisticHoldUntilMs = ConcurrentHashMap<Int, Long>()
        private val presetCache = ConcurrentHashMap<String, Pair<String, WidgetPreset>>()
        private val liveProfileCache = ConcurrentHashMap<String, Pair<String, WidgetLiveProfile>>()
        private val lastVitalFingerprints = ConcurrentHashMap<Int, String>()
        private val animFlagCache = ConcurrentHashMap<String, Pair<String, Boolean>>()
        private val fileSeq = AtomicLong(1L)
        @Volatile private var launcherCache: Pair<Long, Set<String>>? = null

        private const val LAYOUT_PREFS_NAME = "aether_widget_layout_v2"
        internal const val CURRENT_LAYOUT_VERSION = 7

        internal const val PREVIEW_PREFS_NAME = "aether_widget_previews_v1"
        internal const val PREVIEW_COOLDOWN_MS = 35L * 60L * 1000L
        internal const val MAX_PREVIEW_BITMAP_BYTES = 660_000
        private const val PREVIEW_SCHEMA_VERSION = 1

        internal data class PreviewPublishDecision(
            val shouldPublish: Boolean,
            val reason: String
        )

        internal fun evaluatePreviewPublishEligibility(
            nowEpochMs: Long,
            lastPublishedEpochMs: Long,
            lastPublishedHash: String?,
            candidateHash: String,
            cooldownMs: Long = PREVIEW_COOLDOWN_MS
        ): PreviewPublishDecision {
            if (candidateHash.isBlank()) {
                return PreviewPublishDecision(false, "empty_hash")
            }
            if (lastPublishedHash == candidateHash) {
                return PreviewPublishDecision(false, "hash_unchanged")
            }
            if (lastPublishedEpochMs > 0L) {
                val elapsedMs = nowEpochMs - lastPublishedEpochMs
                if (elapsedMs in 0L until cooldownMs) {
                    return PreviewPublishDecision(false, "cooldown_active")
                }
            }
            return PreviewPublishDecision(true, "eligible")
        }

        internal fun computePreviewDimensions(
            slot: WidgetSlot,
            scale: Float = 3f,
            maxEdgePx: Int = 960,
            maxBytes: Int = MAX_PREVIEW_BITMAP_BYTES
        ): Pair<Int, Int> {
            val rawW = (slot.defaultWidthDp * scale).coerceAtLeast(1f)
            val rawH = (slot.defaultHeightDp * scale).coerceAtLeast(1f)
            val edgeFactor = min(1f, maxEdgePx.toFloat() / max(rawW, rawH))
            val edgeW = rawW * edgeFactor
            val edgeH = rawH * edgeFactor
            val rawBytes = edgeW * edgeH * 4f
            val byteFactor = if (rawBytes > maxBytes) {
                sqrt(maxBytes.toDouble() / rawBytes.toDouble()).toFloat() * 0.98f
            } else {
                1f
            }
            val w = (edgeW * byteFactor).roundToInt().coerceAtLeast(64)
            val h = (edgeH * byteFactor).roundToInt().coerceAtLeast(64)
            return w to h
        }

        internal fun computePreviewHash(
            slot: WidgetSlot,
            bundleId: String,
            presetJson: String,
            styleOverride: WidgetStyleOverride,
            nightModeMask: Int,
            widthPx: Int,
            heightPx: Int
        ): String {
            val payload = buildString {
                append(PREVIEW_SCHEMA_VERSION).append('|')
                append(slot.name).append('|')
                append(bundleId).append('|')
                append(widthPx).append('x').append(heightPx).append('|')
                append(nightModeMask).append('|')
                append(styleOverride.toString()).append('|')
                append(presetJson.replace("\r\n", "\n").replace("\r", "\n").trim())
            }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(payload.toByteArray(Charsets.UTF_8))
            return buildString(digest.size * 2) {
                for (b in digest) {
                    append(String.format(Locale.US, "%02x", b))
                }
            }
        }

        /**
         * Returns true ONLY when a preset uses spatial/dynamic motion tokens (`animX`, `animY`,
         * `lerp(`, `{{anim_t}}`). Color-only toggles (including `lerpColor(...)`) return false so
         * they route through per-pixel `renderCompositeFrame` crossfade with zero sibling flash.
         */
        internal fun requiresVectorAnim(rawJson: String): Boolean =
            rawJson.contains("\"animX\"", ignoreCase = false) ||
                rawJson.contains("\"animY\"", ignoreCase = false) ||
                rawJson.contains("lerp(", ignoreCase = true) ||
                rawJson.contains("{{anim_t}}", ignoreCase = true)

        internal fun shouldPrimeAnimLayer(animAlreadyVisible: Boolean): Boolean = !animAlreadyVisible

        internal fun computeRemainingPrimeDelayMs(
            elapsedMs: Long,
            targetMs: Long = ANIM_PRIME_DELAY_MS
        ): Long = (targetMs - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)

        internal val ANIM_FRAME_PROGRESS = floatArrayOf(0.06f, 0.24f, 0.46f, 0.66f, 0.82f, 0.92f, 0.98f, 1.00f)
        internal val ANIM_PULSE_SCALES = floatArrayOf(0.970f, 0.934f, 0.920f, 0.938f, 0.968f, 0.989f, 0.998f, 1.000f)
        internal const val ANIM_PRIME_DELAY_MS = 34L
        internal const val ANIM_FRAME_DELAY_MS = 30L
        internal const val MAX_ANIM_SYNC_BYTES = 660_000
        internal const val HYPEROS_POCO_HOST_INSET_SCALE = 0.9555f
        private val ROI_VIEW_IDS = intArrayOf(R.id.widget_canvas_roi_0, R.id.widget_canvas_roi_1)

        /** True if [appWidgetId] already received a render for [bundleId] with a valid signature. */
        fun hasRenderedBundle(appWidgetId: Int, bundleId: String): Boolean =
            lastRenderedBundleIds[appWidgetId] == bundleId && lastSignatures.containsKey(appWidgetId)

        /** Clears all per-widget cached state when instances are removed from the home screen. */
        fun clearWidgetState(appWidgetIds: IntArray) = appWidgetIds.forEach { id ->
            lastSignatures.remove(id)
            touchZonesBoundIds.remove(id)
            lastTouchSignatures.remove(id)
            lastRenderedBundleIds.remove(id)
            inflatedLayoutIds.remove(id)
            activeAnimIds.remove(id)
            animLayerVisibleIds.remove(id)
            roiOverlayVisibleIds.remove(id)
            lastRoiLayoutKeys.remove(id)
            optimisticHoldUntilMs.remove(id)
            lastVitalFingerprints.remove(id)
            widgetLocks.remove(id)
            animGenerations.remove(id)
        }

        /** Clears both in-memory and persisted layout/touch signatures for deleted widget instances. */
        fun clearWidgetState(context: Context, appWidgetIds: IntArray) {
            clearWidgetState(appWidgetIds)
            context.applicationContext.getSharedPreferences(LAYOUT_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .apply {
                    appWidgetIds.forEach { id ->
                        remove("v_$id")
                        remove("t_$id")
                    }
                }
                .apply()
        }

        /** Suppresses incoming connectivity broadcasts for [durationMs] while an optimistic toggle animation settles. */
        fun setOptimisticHold(appWidgetId: Int, durationMs: Long = 1800L) {
            optimisticHoldUntilMs[appWidgetId] = SystemClock.elapsedRealtime() + durationMs
        }

        fun clearOptimisticHold(appWidgetId: Int) {
            optimisticHoldUntilMs.remove(appWidgetId)
        }

        /** Forces the next update of these widgets to be sent to the launcher. */
        fun invalidate(appWidgetIds: IntArray) = appWidgetIds.forEach {
            lastSignatures.remove(it)
            lastVitalFingerprints.remove(it)
        }

        /** Forces the next update of all active widgets to be sent to the launcher. */
        fun invalidateAllSignatures() {
            lastSignatures.clear()
            lastVitalFingerprints.clear()
        }

        private fun renderPlaceholderCard(
            targetW: Int,
            targetH: Int,
            title: String,
            subtitle: String,
            slotLabel: String
        ): Bitmap {
            val w = targetW.coerceAtLeast(160)
            val h = targetH.coerceAtLeast(100)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val minDim = minOf(w, h).toFloat()
            val radius = (minDim * 0.16f).coerceIn(20f, 64f)
            val pad = (minDim * 0.012f).coerceAtLeast(1.5f)
            val rect = android.graphics.RectF(pad, pad, w - pad, h - pad)

            // Match AetherColors.SurfaceElevated (#FF131316) + Hairline rim (#1FF4F3EF)
            val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#FF131316")
                style = android.graphics.Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, radius, radius, bgPaint)

            val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#1FF4F3EF")
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = (minDim * 0.012f).coerceIn(1.5f, 3f)
            }
            canvas.drawRoundRect(rect, radius, radius, strokePaint)

            val aspect = w.toFloat() / h.toFloat()
            val isWideCompact = aspect >= 2.2f

            val titlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#FFF4F3EF")
                textSize = (minDim * if (isWideCompact) 0.17f else 0.115f).coerceIn(20f, 46f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            }
            val subPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#FF989792")
                textSize = (minDim * if (isWideCompact) 0.115f else 0.08f).coerceIn(15f, 32f)
            }
            val badgeTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#FF0B0B0D")
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = (minDim * if (isWideCompact) 0.11f else 0.075f).coerceIn(14f, 28f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            }
            val badgeBgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#FFE1E0DC")
                style = android.graphics.Paint.Style.FILL
            }

            val badgePadX = badgeTextPaint.textSize * 0.9f
            val badgeW = badgeTextPaint.measureText(slotLabel) + badgePadX * 2f
            val badgeH = badgeTextPaint.textSize * 1.85f
            val badgeBaselineShift = -(badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f

            if (isWideCompact) {
                titlePaint.textAlign = android.graphics.Paint.Align.LEFT
                subPaint.textAlign = android.graphics.Paint.Align.LEFT
                val marginX = (w * 0.055f).coerceIn(20f, 56f)
                val badgeRight = w - marginX
                val badgeTop = (h - badgeH) * 0.5f
                val badgeRect = android.graphics.RectF(badgeRight - badgeW, badgeTop, badgeRight, badgeTop + badgeH)
                canvas.drawRoundRect(badgeRect, badgeH * 0.5f, badgeH * 0.5f, badgeBgPaint)
                canvas.drawText(slotLabel, badgeRect.centerX(), badgeRect.centerY() + badgeBaselineShift, badgeTextPaint)

                val cy = h * 0.5f
                val gap = titlePaint.textSize * 0.24f
                canvas.drawText(title, marginX, cy - gap * 0.5f, titlePaint)
                canvas.drawText(subtitle, marginX, cy + subPaint.textSize + gap * 0.25f, subPaint)
            } else {
                titlePaint.textAlign = android.graphics.Paint.Align.CENTER
                subPaint.textAlign = android.graphics.Paint.Align.CENTER
                val cx = w * 0.5f
                val cy = h * 0.5f
                val badgeTop = cy - badgeH - titlePaint.textSize * 0.55f
                val badgeRect = android.graphics.RectF(cx - badgeW * 0.5f, badgeTop, cx + badgeW * 0.5f, badgeTop + badgeH)
                canvas.drawRoundRect(badgeRect, badgeH * 0.5f, badgeH * 0.5f, badgeBgPaint)
                canvas.drawText(slotLabel, badgeRect.centerX(), badgeRect.centerY() + badgeBaselineShift, badgeTextPaint)

                val titleBaseline = cy + titlePaint.textSize * 0.45f
                val subBaseline = titleBaseline + subPaint.textSize * 1.35f
                canvas.drawText(title, cx, titleBaseline, titlePaint)
                canvas.drawText(subtitle, cx, subBaseline, subPaint)
            }
            return bmp
        }

    /** Clears decoded preset, live-profile, and render signatures after preset.json writes/renames. */
        fun invalidatePresetCache(presetFilePath: String) {
            presetCache.remove(presetFilePath)
            liveProfileCache.remove(presetFilePath)
            animFlagCache.remove(presetFilePath)
            lastSignatures.clear()
            lastVitalFingerprints.clear()
        }

        private const val TAG = "AetherRemoteViews"
        private const val MAX_IPC_BITMAP_BYTES = 750_000
        private const val GRID_ROWS = 4
        private const val GRID_COLS = 6
        private val KNOWN_LAUNCHER_PACKAGES = listOf(
            "com.miui.home",
            "com.mi.android.globallauncher",
            "com.teslacoilsw.launcher",
            "com.google.android.apps.nexuslauncher"
        )

        private val TOUCH_GRID_IDS = arrayOf(
            intArrayOf(R.id.tz_0_0, R.id.tz_1_0, R.id.tz_2_0, R.id.tz_3_0, R.id.tz_4_0, R.id.tz_5_0),
            intArrayOf(R.id.tz_0_1, R.id.tz_1_1, R.id.tz_2_1, R.id.tz_3_1, R.id.tz_4_1, R.id.tz_5_1),
            intArrayOf(R.id.tz_0_2, R.id.tz_1_2, R.id.tz_2_2, R.id.tz_3_2, R.id.tz_4_2, R.id.tz_5_2),
            intArrayOf(R.id.tz_0_3, R.id.tz_1_3, R.id.tz_2_3, R.id.tz_3_3, R.id.tz_4_3, R.id.tz_5_3)
        )
    }
}
