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
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.util.SizeF
import android.view.View
import java.nio.ByteBuffer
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
     * Plays a smooth 6-frame (~260ms) iOS ease-in-out glide using synchronous Binder Bitmaps
     * (zero async URI decode flicker or wallpaper bleed), then anchors a dual-buffer back-frame
     * while silently upgrading the front layer to full native hi-res FileProvider URI sharpness.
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
        cycleStates: Map<String, Int> = emptyMap()
    ) {
        val bundleDir = File(bundle.bundleDirPath)
        val presetFile = File(bundleDir, "preset.json")
        if (!presetFile.exists()) return
        val preset = loadPresetCached(presetFile) ?: return

        // If layout v2 (with widget_canvas_anim overlay) isn't inflated yet for this widget ID,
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
        val (targetW, targetH) = resolveTargetPixels(appWidgetId, slot, null)
        val (syncW, syncH) = computeSyncDimensions(targetW, targetH, MAX_ANIM_SYNC_BYTES)
        val useVectorAnim = isAnimBundle(bundle)

        val syncFrames = ArrayList<Bitmap>(ANIM_FRAME_PROGRESS.size)
        var finalHiResBmp: Bitmap? = null
        var finalSyncFromHiRes: Bitmap? = null
        var finalHiResUri: Uri? = null
        var finalSignature: String? = null
        val launcherHash = resolveHomeLauncherPackages().hashCode()

        try {
            // 1. Render final full-resolution target state; defer WebP encode to overlap the INVISIBLE pre-warm window.
            val hiRes = renderer.render(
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
            finalHiResBmp = hiRes
            val finalSync = downsampleUnderBinderLimit(hiRes, MAX_ANIM_SYNC_BYTES)
            finalSyncFromHiRes = finalSync

            if (genCounter.get() != myGen) {
                return
            }

            // 2. Render intermediate synchronous frames directly at compact syncW x syncH (4x faster, zero URI gap)
            if (useVectorAnim) {
                for (i in 0 until ANIM_FRAME_PROGRESS.lastIndex) {
                    if (genCounter.get() != myGen) {
                        return
                    }
                    val t = ANIM_FRAME_PROGRESS[i]
                    val rawBmp = renderer.render(
                        preset = preset,
                        bundleDir = bundleDir,
                        targetWidthPx = syncW,
                        targetHeightPx = syncH,
                        toggleStates = toggleStates,
                        styleOverride = styleOverride,
                        fillTargetBounds = true,
                        animT = t,
                        snapshotOverride = toSnapshot.copy(animT = t),
                        cycleStates = cycleStates
                    )
                    val pulse = if (pulseScale) ANIM_PULSE_SCALES[i] else 1f
                    val syncBmp = if (kotlin.math.abs(pulse - 1f) > 0.0005f) {
                        val pulsed = WidgetCanvasRenderer.renderCompositeFrame(rawBmp, rawBmp, 1f, pulse)
                        rawBmp.recycle()
                        downsampleUnderBinderLimit(pulsed, MAX_ANIM_SYNC_BYTES).also {
                            if (it !== pulsed) pulsed.recycle()
                        }
                    } else {
                        downsampleUnderBinderLimit(rawBmp, MAX_ANIM_SYNC_BYTES).also {
                            if (it !== rawBmp) rawBmp.recycle()
                        }
                    }
                    syncFrames.add(syncBmp)
                }
                syncFrames.add(finalSync)
            } else {
                val fromSyncBmp = renderer.render(
                    preset = preset,
                    bundleDir = bundleDir,
                    targetWidthPx = syncW,
                    targetHeightPx = syncH,
                    toggleStates = toggleStates,
                    styleOverride = styleOverride,
                    fillTargetBounds = true,
                    animT = 1f,
                    snapshotOverride = fromSnapshot.copy(animT = 1f),
                    cycleStates = cycleStates
                )
                val toSyncBmp = if (finalSync.width == syncW && finalSync.height == syncH) {
                    finalSync
                } else {
                    Bitmap.createScaledBitmap(finalSync, syncW, syncH, true)
                }
                try {
                    for (i in 0 until ANIM_FRAME_PROGRESS.lastIndex) {
                        if (genCounter.get() != myGen) {
                            return
                        }
                        val t = ANIM_FRAME_PROGRESS[i]
                        val pulse = if (pulseScale) ANIM_PULSE_SCALES[i] else 1f
                        val comp = WidgetCanvasRenderer.renderCompositeFrame(fromSyncBmp, toSyncBmp, t, pulse)
                        val syncBmp = downsampleUnderBinderLimit(comp, MAX_ANIM_SYNC_BYTES).also {
                            if (it !== comp) comp.recycle()
                        }
                        syncFrames.add(syncBmp)
                    }
                } finally {
                    fromSyncBmp.recycle()
                    if (toSyncBmp !== finalSync) toSyncBmp.recycle()
                }
                syncFrames.add(finalSync)
            }

            // 3. Pre-warm widget_canvas_anim while INVISIBLE (never GONE) and overlap WebP encode with the 34ms window,
            // then atomically flip visibility so POCO Launcher never drops to bare wallpaper during frame 0.
            if (shouldPrimeAnimLayer(appWidgetId in animLayerVisibleIds)) {
                val primeViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                    setImageViewBitmap(R.id.widget_canvas_anim, syncFrames[0])
                }
                widgetManager.partiallyUpdateAppWidget(appWidgetId, primeViews)
                val primeSentAt = SystemClock.elapsedRealtime()

                finalSignature = "${pixelHash(hiRes)}|${hiRes.width}x${hiRes.height}|${bundle.id}|$slot|" +
                    "${preset.hashCode()}|${styleOverride.hashCode()}|$launcherHash"
                finalHiResUri = writeRenderAndGrantUri(appWidgetId, hiRes, keepAtLeast = 6)
                hiRes.recycle()
                finalHiResBmp = null

                if (genCounter.get() != myGen) return
                val remainingPrime = computeRemainingPrimeDelayMs(SystemClock.elapsedRealtime() - primeSentAt)
                if (remainingPrime > 0L) {
                    delay(remainingPrime)
                }
                if (genCounter.get() != myGen) return

                val swapViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                    setViewVisibility(R.id.widget_canvas_anim, View.VISIBLE)
                    setViewVisibility(R.id.widget_canvas_image, View.INVISIBLE)
                }
                widgetManager.partiallyUpdateAppWidget(appWidgetId, swapViews)
                animLayerVisibleIds.add(appWidgetId)
                delay(ANIM_FRAME_DELAY_MS)
            } else {
                finalSignature = "${pixelHash(hiRes)}|${hiRes.width}x${hiRes.height}|${bundle.id}|$slot|" +
                    "${preset.hashCode()}|${styleOverride.hashCode()}|$launcherHash"
                finalHiResUri = writeRenderAndGrantUri(appWidgetId, hiRes, keepAtLeast = 6)
                hiRes.recycle()
                finalHiResBmp = null

                if (genCounter.get() != myGen) return
                val frame0Views = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                    setImageViewBitmap(R.id.widget_canvas_anim, syncFrames[0])
                }
                widgetManager.partiallyUpdateAppWidget(appWidgetId, frame0Views)
                delay(ANIM_FRAME_DELAY_MS)
            }

            // Stream remaining synchronous frames strictly onto widget_canvas_anim (NEVER touch widget_canvas_image
            // with setImageViewBitmap so mergeRemoteViews() cannot append a trailing low-res bitmap over the URI).
            for (i in 1..syncFrames.lastIndex) {
                if (genCounter.get() != myGen) return
                val frameViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                    setImageViewBitmap(R.id.widget_canvas_anim, syncFrames[i])
                    if (i == syncFrames.lastIndex && finalHiResUri != null) {
                        // Start silent async WebP decode underneath widget_canvas_anim while image is INVISIBLE
                        setImageViewUri(R.id.widget_canvas_image, finalHiResUri)
                    }
                }
                widgetManager.partiallyUpdateAppWidget(appWidgetId, frameViews)
                if (i < syncFrames.lastIndex) {
                    delay(ANIM_FRAME_DELAY_MS)
                }
            }

            // 4. Atomic swap to hi-res URI once POCO Launcher finishes decoding; keep widget_canvas_anim INVISIBLE (never GONE).
            if (finalHiResUri != null && genCounter.get() == myGen) {
                delay(260L)
                synchronized(widgetLocks.getOrPut(appWidgetId) { Any() }) {
                    if (genCounter.get() == myGen) {
                        val commitViews = RemoteViews(appContext.packageName, R.layout.widget_canvas_host).apply {
                            setViewVisibility(R.id.widget_canvas_image, View.VISIBLE)
                            setViewVisibility(R.id.widget_canvas_anim, View.INVISIBLE)
                            setImageViewBitmap(R.id.widget_canvas_anim, null)
                        }
                        widgetManager.partiallyUpdateAppWidget(appWidgetId, commitViews)
                        animLayerVisibleIds.remove(appWidgetId)
                        lastRenderedBundleIds[appWidgetId] = bundle.id
                        if (finalSignature != null) lastSignatures[appWidgetId] = finalSignature
                    }
                }
            }
        } finally {
            if (genCounter.get() == myGen) {
                activeAnimIds.remove(appWidgetId)
            }
            if (finalHiResBmp != null && !finalHiResBmp.isRecycled) finalHiResBmp.recycle()
            if (finalSyncFromHiRes != null && !finalSyncFromHiRes.isRecycled) finalSyncFromHiRes.recycle()
            syncFrames.forEach { bmp -> if (!bmp.isRecycled) bmp.recycle() }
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

    private fun resolveTargetPixels(
        appWidgetId: Int,
        slot: WidgetSlot,
        overrideOptions: Bundle? = null
    ): Pair<Int, Int> {
        val opts: Bundle = overrideOptions ?: widgetManager.getAppWidgetOptions(appWidgetId)
        val isLandscape = appContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

        // Android reports portrait bounds as (MIN_WIDTH, MAX_HEIGHT) and landscape as (MAX_WIDTH, MIN_HEIGHT)
        var widthDp = if (isLandscape) {
            maxW.takeIf { it > 0 } ?: minW.takeIf { it > 0 } ?: slot.defaultWidthDp
        } else {
            minW.takeIf { it > 0 } ?: maxW.takeIf { it > 0 } ?: slot.defaultWidthDp
        }
        var heightDp = if (isLandscape) {
            minH.takeIf { it > 0 } ?: maxH.takeIf { it > 0 } ?: slot.defaultHeightDp
        } else {
            maxH.takeIf { it > 0 } ?: minH.takeIf { it > 0 } ?: slot.defaultHeightDp
        }

        // Android 12+ launchers may report final resize bounds via OPTION_APPWIDGET_SIZES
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
                val maxSizeW = sizes.maxOfOrNull { it.width }?.roundToInt() ?: 0
                val maxSizeH = sizes.maxOfOrNull { it.height }?.roundToInt() ?: 0
                if (maxSizeW > widthDp) widthDp = maxSizeW
                if (maxSizeH > heightDp) heightDp = maxSizeH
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
        val baseW = (widthDp * crispScale).coerceAtLeast(1f)
        val baseH = (heightDp * crispScale).coerceAtLeast(1f)
        // Adaptive Native Floor: guarantees 1:1 screen-width sharpness even if POCO/HyperOS scales a widget visually without updating bounds
        val screenMinPx = min(dm.widthPixels, dm.heightPixels).coerceIn(720, 1440)
        val longEdge = max(baseW, baseH)
        val boost = if (longEdge < screenMinPx) screenMinPx / longEdge else 1f
        val pxW = (baseW * boost).roundToInt().coerceIn(220, WidgetCanvasRenderer.MAX_RENDER_DIM_PX)
        val pxH = (baseH * boost).roundToInt().coerceIn(220, WidgetCanvasRenderer.MAX_RENDER_DIM_PX)
        Log.d(
            TAG,
            "resolveTargetPixels id=$appWidgetId slot=$slot dp=($minW/$maxW x $minH/$maxH) sizes=[$sizesSummary] chosen=${widthDp}x${heightDp}dp floor=${screenMinPx}px boost=${String.format(Locale.US, "%.2f", boost)} -> ${pxW}x${pxH}px (src=${if (overrideOptions != null) "newOptions" else "manager"})"
        )
        return pxW to pxH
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
    ): Pair<Int, Int> {
        val bytes = targetW.toLong() * targetH.toLong() * 4L
        if (bytes <= maxBytes) return targetW to targetH
        val ratio = sqrt(maxBytes.toDouble() / bytes.toDouble()).toFloat()
        val w = (targetW * ratio).roundToInt().coerceAtLeast(120)
        val h = (targetH * ratio).roundToInt().coerceAtLeast(64)
        return w to h
    }

    private fun downsampleUnderBinderLimit(
        bitmap: Bitmap,
        maxBytes: Int = MAX_IPC_BITMAP_BYTES
    ): Bitmap {
        val bytes = bitmap.allocationByteCount
        if (bytes <= maxBytes) return bitmap
        val ratio = sqrt(maxBytes.toDouble() / bytes.toDouble()).toFloat()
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
                "aether://wifi" -> WidgetLaunchActivity.MODE_WIFI_PANEL
                "aether://bluetooth" -> WidgetLaunchActivity.MODE_BLUETOOTH_SETTINGS
                "aether://data" -> WidgetLaunchActivity.MODE_DATA_PANEL
                else -> null
            }

        private val lastSignatures = ConcurrentHashMap<Int, String>()
        private val touchZonesBoundIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val lastTouchSignatures = ConcurrentHashMap<Int, String>()
        private val lastRenderedBundleIds = ConcurrentHashMap<Int, String>()
        private val inflatedLayoutIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val activeAnimIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val animLayerVisibleIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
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
        private const val CURRENT_LAYOUT_VERSION = 3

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

        private val ANIM_FRAME_PROGRESS = floatArrayOf(0.10f, 0.28f, 0.52f, 0.76f, 0.92f, 1.00f)
        private val ANIM_PULSE_SCALES = floatArrayOf(0.986f, 0.990f, 0.994f, 0.997f, 0.999f, 1.000f)
        internal const val ANIM_PRIME_DELAY_MS = 34L
        private const val ANIM_FRAME_DELAY_MS = 45L
        private const val MAX_ANIM_SYNC_BYTES = 660_000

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
            optimisticHoldUntilMs.remove(id)
            lastVitalFingerprints.remove(id)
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
