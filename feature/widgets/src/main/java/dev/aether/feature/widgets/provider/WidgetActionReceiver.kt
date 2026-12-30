package dev.aether.feature.widgets.provider

import dev.aether.feature.widgets.engine.PrivilegedStateStore
import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import dev.aether.feature.widgets.engine.SystemSnapshot
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.RectF
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.engine.SystemToggleBridge
import dev.aether.feature.widgets.engine.SystemToggleResult
import dev.aether.feature.widgets.engine.SystemToggleTarget
import dev.aether.feature.widgets.engine.TorchStateStore
import dev.aether.feature.widgets.media.AetherMediaListenerService
import dev.aether.feature.widgets.media.MediaStateStore
import dev.aether.feature.widgets.model.WidgetSlot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val appContext = context.applicationContext
        val repo = WidgetRepository(appContext, AppDirectories(appContext), PreferencesStore(appContext))

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_REFRESH -> {
                        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                        if (slot != null && widgetId > 0) {
                            RemoteViewsDispatcher.invalidate(intArrayOf(widgetId))
                            repo.refreshSlotWidget(slot, widgetId)
                        } else {
                            RemoteViewsDispatcher.invalidateAllSignatures()
                            repo.refreshAllWidgets()
                        }
                        showToast(appContext, "Refreshed")
                    }

                    ACTION_TOGGLE_STATE -> {
                        val key = intent.getStringExtra(EXTRA_STATE_KEY).orEmpty()
                        if (key.isNotBlank()) {
                            val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                                ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                            val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                            val beforeCfg = repo.config.first()
                            val beforeSnap = repo.tokenResolver.captureSnapshot(
                                beforeCfg.toggleStates,
                                cycleStates = beforeCfg.cycleStates
                            )
                            val updatedCfg = repo.toggleStateKey(key, refreshWidgets = false)
                            if (slot != null && widgetId > 0 && updatedCfg.tapAnimationsEnabled) {
                                val afterSnap = beforeSnap.copy(
                                    toggleStates = updatedCfg.toggleStates,
                                    cycleStates = updatedCfg.cycleStates
                                )
                                repo.animateSlotWidgetTransition(
                                    slot = slot,
                                    appWidgetId = widgetId,
                                    fromSnapshot = beforeSnap,
                                    toSnapshot = afterSnap,
                                    pulseScale = false,
                                    overrideConfig = updatedCfg
                                )
                            }
                            repo.refreshAllWidgets(updatedCfg)
                        }
                    }

                    ACTION_CYCLE_STATE -> {
                        val key = intent.getStringExtra(EXTRA_STATE_KEY).orEmpty()
                        val count = intent.getIntExtra(EXTRA_CYCLE_COUNT, 2).coerceAtLeast(2)
                        if (key.isNotBlank()) {
                            val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                                ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                            val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                            val beforeCfg = repo.config.first()
                            val beforeSnap = repo.tokenResolver.captureSnapshot(
                                beforeCfg.toggleStates,
                                cycleStates = beforeCfg.cycleStates
                            )
                            val updatedCfg = repo.cycleStateKey(key, count, refreshWidgets = false)
                            if (slot != null && widgetId > 0 && updatedCfg.tapAnimationsEnabled) {
                                val afterSnap = beforeSnap.copy(
                                    toggleStates = updatedCfg.toggleStates,
                                    cycleStates = updatedCfg.cycleStates
                                )
                                repo.animateSlotWidgetTransition(
                                    slot = slot,
                                    appWidgetId = widgetId,
                                    fromSnapshot = beforeSnap,
                                    toSnapshot = afterSnap,
                                    pulseScale = false,
                                    overrideConfig = updatedCfg
                                )
                            }
                            repo.refreshAllWidgets(updatedCfg)
                        }
                    }

                    ACTION_REFRESH_WEATHER -> {
                        repo.refreshWeatherAndWidgets()
                        showToast(appContext, "Weather updated")
                    }

                    ACTION_TOGGLE_RINGER -> handleRingerToggle(appContext, repo, intent)

                    ACTION_PIN_SUCCESS -> {
                        val appWidgetId = intent.getIntExtra(
                            AppWidgetManager.EXTRA_APPWIDGET_ID,
                            AppWidgetManager.INVALID_APPWIDGET_ID
                        )
                        val bundleId = intent.getStringExtra(EXTRA_BUNDLE_ID).orEmpty()
                        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && bundleId.isNotBlank() && slot != null) {
                            repo.bindInstance(appWidgetId, bundleId, slot)
                        } else {
                            repo.refreshAllWidgets()
                        }
                    }

                    ACTION_CLOCK_TICK -> {
                        val cfg = repo.config.first()
                        val hasWidgets = repo.dispatcher.hasAnyActiveWidgets()
                        if (cfg.effectiveUpdateMode == dev.aether.feature.widgets.model.WidgetUpdateMode.OFF || !hasWidgets) {
                            WidgetUpdateScheduler.syncUpdateEngine(appContext, cfg, false)
                        } else {
                            WidgetUpdateScheduler.handleMinuteTick(appContext, repo, cfg)
                            WidgetUpdateScheduler.syncMinuteAlarm(appContext, true)
                        }
                    }

                    ACTION_MEDIA_PLAY_PAUSE -> {
                        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                        val cfg = repo.config.first()
                        val beforeSnap = repo.tokenResolver.captureSnapshot(cfg.toggleStates, cycleStates = cfg.cycleStates)
                        val optimisticMedia = beforeSnap.media.copy(
                            isPlaying = !beforeSnap.media.isPlaying,
                            hasSession = true
                        )
                        val optimisticSnap = beforeSnap.copy(media = optimisticMedia)
                        MediaStateStore.dispatchPlayPause(appContext)
                        // Instant optimistic animated press pulse + play/pause crossfade (0ms wait)
                        if (slot != null && widgetId > 0) {
                            repo.animateSlotWidgetTransition(
                                slot = slot,
                                appWidgetId = widgetId,
                                fromSnapshot = beforeSnap,
                                toSnapshot = optimisticSnap,
                                pulseScale = true,
                                overrideConfig = cfg,
                                tappedZoneVirtual = extractZoneRect(intent)
                            )
                        } else {
                            repo.refreshMediaWidgets(cfg)
                        }
                        // Background reconciliation once the player confirms the new state
                        delay(520L)
                        repo.refreshMediaWidgets()
                        AetherMediaListenerService.triggerSync(appContext)
                    }

                    ACTION_MEDIA_NEXT -> {
                        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                        val cfg = repo.config.first()
                        val beforeSnap = repo.tokenResolver.captureSnapshot(cfg.toggleStates, cycleStates = cfg.cycleStates)
                        MediaStateStore.dispatchNext(appContext)
                        if (slot != null && widgetId > 0 && cfg.tapAnimationsEnabled) {
                            repo.animateSlotWidgetTransition(
                                slot = slot,
                                appWidgetId = widgetId,
                                fromSnapshot = beforeSnap,
                                toSnapshot = beforeSnap,
                                pulseScale = true,
                                overrideConfig = cfg,
                                tappedZoneVirtual = extractZoneRect(intent)
                            )
                        } else {
                            delay(120L)
                            if (slot != null && widgetId > 0) {
                                repo.refreshSlotWidget(slot, widgetId)
                            } else {
                                repo.refreshMediaWidgets()
                            }
                        }
                        delay(420L)
                        repo.refreshMediaWidgets()
                        AetherMediaListenerService.triggerSync(appContext)
                    }

                    ACTION_MEDIA_PREV -> {
                        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                        val cfg = repo.config.first()
                        val beforeSnap = repo.tokenResolver.captureSnapshot(cfg.toggleStates, cycleStates = cfg.cycleStates)
                        MediaStateStore.dispatchPrevious(appContext)
                        if (slot != null && widgetId > 0 && cfg.tapAnimationsEnabled) {
                            repo.animateSlotWidgetTransition(
                                slot = slot,
                                appWidgetId = widgetId,
                                fromSnapshot = beforeSnap,
                                toSnapshot = beforeSnap,
                                pulseScale = true,
                                overrideConfig = cfg,
                                tappedZoneVirtual = extractZoneRect(intent)
                            )
                        } else {
                            delay(120L)
                            if (slot != null && widgetId > 0) {
                                repo.refreshSlotWidget(slot, widgetId)
                            } else {
                                repo.refreshMediaWidgets()
                            }
                        }
                        delay(420L)
                        repo.refreshMediaWidgets()
                        AetherMediaListenerService.triggerSync(appContext)
                    }

                    ACTION_OPEN_MEDIA_APP -> {
                        MediaStateStore.openActiveMediaApp(appContext)
                    }

                    ACTION_VOLUME_UP -> handleVolumeAdjust(appContext, repo, intent, AudioManager.ADJUST_RAISE)

                    ACTION_VOLUME_DOWN -> handleVolumeAdjust(appContext, repo, intent, AudioManager.ADJUST_LOWER)

                    ACTION_TOGGLE_WIFI -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.WIFI)

                    ACTION_TOGGLE_BLUETOOTH -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.BLUETOOTH)

                    ACTION_TOGGLE_DATA -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.MOBILE_DATA)

                    ACTION_TOGGLE_FLASHLIGHT -> handleFlashlightToggle(appContext, repo, intent)

                    ACTION_TOGGLE_AIRPLANE -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.AIRPLANE)

                    ACTION_TOGGLE_DND -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.DND)

                    ACTION_TOGGLE_DARK_MODE -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.DARK_MODE)

                    ACTION_TOGGLE_POWER_SAVE -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.POWER_SAVE)

                    ACTION_TOGGLE_AUTO_ROTATE -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.AUTO_ROTATE)

                    ACTION_TOGGLE_LOCATION -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.LOCATION)

                    ACTION_TOGGLE_NFC -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.NFC)

                    ACTION_TOGGLE_AUTO_BRIGHTNESS -> handleSystemToggle(appContext, repo, intent, SystemToggleTarget.AUTO_BRIGHTNESS)

                    ACTION_OPEN_CLOCK -> {
                        openClockApp(appContext)
                    }

                    ACTION_OPEN_CALENDAR -> {
                        openCalendarApp(appContext)
                    }

                    ACTION_OPEN_AETHER -> {
                        val launch = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { appContext.startActivity(launch) }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e("AetherWidgetAction", "Action ${intent.action} failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handleSystemToggle(
        context: Context,
        repo: WidgetRepository,
        intent: Intent,
        target: SystemToggleTarget
    ) {
        val cfg = repo.config.first()
        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)

        val beforeSnap = repo.tokenResolver.captureSnapshot(cfg.toggleStates, cycleStates = cfg.cycleStates)
        val currentEnabled = when (target) {
            SystemToggleTarget.WIFI -> beforeSnap.wifiEnabled
            SystemToggleTarget.BLUETOOTH -> beforeSnap.bluetoothEnabled
            SystemToggleTarget.MOBILE_DATA -> beforeSnap.mobileDataEnabled
            SystemToggleTarget.AIRPLANE -> beforeSnap.airplaneMode
            SystemToggleTarget.DND -> beforeSnap.dndEnabled
            SystemToggleTarget.DARK_MODE -> beforeSnap.isDarkMode
            SystemToggleTarget.POWER_SAVE -> beforeSnap.isPowerSave
            SystemToggleTarget.AUTO_ROTATE -> beforeSnap.autoRotateEnabled
            SystemToggleTarget.LOCATION -> beforeSnap.locationEnabled
            SystemToggleTarget.NFC -> beforeSnap.nfcEnabled
            SystemToggleTarget.AUTO_BRIGHTNESS -> beforeSnap.autoBrightnessEnabled
        }
        val optimisticEnabled = !currentEnabled
        val optimisticSnap = withTargetState(beforeSnap, target, optimisticEnabled)

        if (widgetId > 0) {
            RemoteViewsDispatcher.setOptimisticHold(widgetId, durationMs = 2400L)
        }

        val result = coroutineScope {
            val animJob = if (slot != null && widgetId > 0 && cfg.tapAnimationsEnabled) {
                async {
                    repo.animateSlotWidgetTransition(
                        slot = slot,
                        appWidgetId = widgetId,
                        fromSnapshot = beforeSnap,
                        toSnapshot = optimisticSnap,
                        pulseScale = false,
                        overrideConfig = cfg
                    )
                }
            } else null

            val toggleResult = SystemToggleBridge.toggle(context, target)
            animJob?.await()
            toggleResult
        }

        when (result) {
            is SystemToggleResult.Toggled -> {
                PrivilegedStateStore.invalidate()
                if (slot != null && widgetId > 0 && result.enabled != optimisticEnabled) {
                    val actualSnap = withTargetState(beforeSnap, target, result.enabled)
                    repo.animateSlotWidgetTransition(
                        slot = slot,
                        appWidgetId = widgetId,
                        fromSnapshot = optimisticSnap,
                        toSnapshot = actualSnap,
                        pulseScale = false,
                        overrideConfig = cfg
                    )
                }
                delay(350L)
                repo.refreshConnectivityWidgets(bypassOptimisticHold = false)
                // Reconciliation pass: HyperOS Bluetooth / Mobile Data often commits after ~1s
                delay(1000L)
                if (widgetId > 0) RemoteViewsDispatcher.clearOptimisticHold(widgetId)
                runCatching { PrivilegedStateStore.refreshIfStale(context, force = true) }
                repo.refreshConnectivityWidgets(bypassOptimisticHold = true)
            }

            is SystemToggleResult.Unavailable,
            is SystemToggleResult.Failed -> {
                if (widgetId > 0) RemoteViewsDispatcher.clearOptimisticHold(widgetId)
                if (slot != null && widgetId > 0 && cfg.tapAnimationsEnabled) {
                    // Smoothly revert the optimistic visual flip back to the real current state
                    repo.animateSlotWidgetTransition(
                        slot = slot,
                        appWidgetId = widgetId,
                        fromSnapshot = optimisticSnap,
                        toSnapshot = beforeSnap,
                        pulseScale = false,
                        overrideConfig = cfg
                    )
                }
                val opened = openFallbackPanel(context, target)
                if (!opened) {
                    showToast(context, "Start Shizuku for 1-tap ${target.displayName} toggle")
                } else if (result is SystemToggleResult.Unavailable) {
                    showToast(context, "Start Shizuku for 1-tap toggle")
                }
            }
        }
    }

    private suspend fun handleFlashlightToggle(
        context: Context,
        repo: WidgetRepository,
        intent: Intent
    ) {
        val cfg = repo.config.first()
        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)

        val beforeSnap = repo.tokenResolver.captureSnapshot(cfg.toggleStates, cycleStates = cfg.cycleStates)
        val optimisticEnabled = !beforeSnap.flashlightEnabled
        val optimisticSnap = beforeSnap.copy(flashlightEnabled = optimisticEnabled)

        if (widgetId > 0) {
            RemoteViewsDispatcher.setOptimisticHold(widgetId, durationMs = 1500L)
        }

        val toggleResult = TorchStateStore.toggle(context)
        if (toggleResult is SystemToggleResult.Toggled) {
            val settledSnap = beforeSnap.copy(flashlightEnabled = toggleResult.enabled)
            if (slot != null && widgetId > 0 && cfg.tapAnimationsEnabled) {
                repo.animateSlotWidgetTransition(
                    slot = slot,
                    appWidgetId = widgetId,
                    fromSnapshot = beforeSnap,
                    toSnapshot = settledSnap,
                    pulseScale = false,
                    overrideConfig = cfg
                )
            }
            if (widgetId > 0) RemoteViewsDispatcher.clearOptimisticHold(widgetId)
            repo.refreshConnectivityWidgets(bypassOptimisticHold = true)
        } else {
            if (widgetId > 0) RemoteViewsDispatcher.clearOptimisticHold(widgetId)
            val errMsg = (toggleResult as? SystemToggleResult.Failed)?.reason
            showToast(context, errMsg?.takeIf { it.isNotBlank() } ?: "Flashlight unavailable")
        }
    }

    private suspend fun handleVolumeAdjust(
        context: Context,
        repo: WidgetRepository,
        intent: Intent,
        direction: Int
    ) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cfg = repo.config.first()
        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)

        val beforeSnap = repo.tokenResolver.captureSnapshot(cfg.toggleStates, cycleStates = cfg.cycleStates)
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI
        )
        val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
        val afterSnap = beforeSnap.copy(mediaVolumePct = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f))

        if (widgetId > 0) {
            RemoteViewsDispatcher.setOptimisticHold(widgetId, durationMs = 700L)
        }
        if (slot != null && widgetId > 0) {
            repo.animateSlotWidgetTransition(
                slot = slot,
                appWidgetId = widgetId,
                fromSnapshot = beforeSnap,
                toSnapshot = afterSnap,
                pulseScale = true,
                overrideConfig = cfg,
                tappedZoneVirtual = extractZoneRect(intent)
            )
        }
        repo.refreshMediaWidgets(overrideConfig = cfg, bypassOptimisticHold = false)
    }

    private suspend fun handleRingerToggle(
        context: Context,
        repo: WidgetRepository,
        intent: Intent
    ) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val current = audio.ringerMode
        val prevLabel = when (current) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Normal"
        }
        val next = when (current) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        val nextLabel = when (next) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Normal"
        }
        val cfg = repo.config.first()
        val beforeSnap = repo.tokenResolver.captureSnapshot(cfg.toggleStates, cycleStates = cfg.cycleStates)
            .copy(ringerMode = prevLabel)
        val ok = runCatching {
            audio.ringerMode = next
            true
        }.getOrDefault(false)
        if (!ok) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            showToast(context, "Grant Do Not Disturb access to switch to $nextLabel")
            return
        }
        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
        val settledSnap = beforeSnap.copy(ringerMode = nextLabel)
        if (widgetId > 0) {
            RemoteViewsDispatcher.setOptimisticHold(widgetId, durationMs = 700L)
        }
        if (slot != null && widgetId > 0) {
            repo.animateSlotWidgetTransition(
                slot = slot,
                appWidgetId = widgetId,
                fromSnapshot = beforeSnap,
                toSnapshot = settledSnap,
                pulseScale = false,
                overrideConfig = cfg
            )
        }
        repo.refreshConnectivityWidgets(bypassOptimisticHold = false)
    }

    private fun withTargetState(
        snap: SystemSnapshot,
        target: SystemToggleTarget,
        enabled: Boolean
    ): SystemSnapshot = when (target) {
        SystemToggleTarget.WIFI -> snap.copy(wifiEnabled = enabled)
        SystemToggleTarget.BLUETOOTH -> snap.copy(bluetoothEnabled = enabled)
        SystemToggleTarget.MOBILE_DATA -> snap.copy(mobileDataEnabled = enabled)
        SystemToggleTarget.AIRPLANE -> snap.copy(airplaneMode = enabled)
        SystemToggleTarget.DND -> snap.copy(dndEnabled = enabled)
        SystemToggleTarget.DARK_MODE -> snap.copy(isDarkMode = enabled)
        SystemToggleTarget.POWER_SAVE -> snap.copy(isPowerSave = enabled)
        SystemToggleTarget.AUTO_ROTATE -> snap.copy(autoRotateEnabled = enabled)
        SystemToggleTarget.LOCATION -> snap.copy(locationEnabled = enabled)
        SystemToggleTarget.NFC -> snap.copy(nfcEnabled = enabled)
        SystemToggleTarget.AUTO_BRIGHTNESS -> snap.copy(autoBrightnessEnabled = enabled)
    }

    private fun openFallbackPanel(context: Context, target: SystemToggleTarget): Boolean {
        val candidates = when (target) {
            SystemToggleTarget.WIFI -> listOf(
                Intent(Settings.Panel.ACTION_WIFI),
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
                Intent(Settings.ACTION_WIFI_SETTINGS)
            )

            SystemToggleTarget.BLUETOOTH -> listOf(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            )

            SystemToggleTarget.MOBILE_DATA -> listOf(
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
                Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
            )

            SystemToggleTarget.AIRPLANE -> listOf(
                Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            )

            SystemToggleTarget.DND -> listOf(
                Intent("android.settings.ZEN_MODE_SETTINGS"),
                Intent(Settings.ACTION_SOUND_SETTINGS)
            )

            SystemToggleTarget.DARK_MODE -> listOf(
                Intent(Settings.ACTION_DISPLAY_SETTINGS)
            )

            SystemToggleTarget.POWER_SAVE -> listOf(
                Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            )

            SystemToggleTarget.AUTO_ROTATE -> listOf(
                Intent(Settings.ACTION_DISPLAY_SETTINGS)
            )

            SystemToggleTarget.LOCATION -> listOf(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            )

            SystemToggleTarget.NFC -> listOf(
                Intent(Settings.ACTION_NFC_SETTINGS),
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            )

            SystemToggleTarget.AUTO_BRIGHTNESS -> listOf(
                Intent(Settings.ACTION_DISPLAY_SETTINGS)
            )
        }
        for (candidate in candidates) {
            candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(candidate); true }.getOrDefault(false)) {
                return true
            }
        }
        return false
    }

    private fun showToast(context: Context, message: String) {
        mainHandler.post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun extractZoneRect(intent: Intent): RectF? {
        if (!intent.hasExtra(EXTRA_ZONE_LEFT) ||
            !intent.hasExtra(EXTRA_ZONE_TOP) ||
            !intent.hasExtra(EXTRA_ZONE_RIGHT) ||
            !intent.hasExtra(EXTRA_ZONE_BOTTOM)
        ) {
            return null
        }
        val l = intent.getFloatExtra(EXTRA_ZONE_LEFT, 0f)
        val t = intent.getFloatExtra(EXTRA_ZONE_TOP, 0f)
        val r = intent.getFloatExtra(EXTRA_ZONE_RIGHT, 0f)
        val b = intent.getFloatExtra(EXTRA_ZONE_BOTTOM, 0f)
        return if (r > l && b > t) RectF(l, t, r, b) else null
    }

    private fun openClockApp(context: Context) {
        val candidates = listOf(
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            context.packageManager.getLaunchIntentForPackage("com.android.deskclock"),
            context.packageManager.getLaunchIntentForPackage("com.google.android.deskclock")
        )
        for (intent in candidates) {
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                    return
                }
            }
        }
    }

    private fun openCalendarApp(context: Context) {
        val candidates = listOf(
            Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALENDAR) },
            context.packageManager.getLaunchIntentForPackage("com.xiaomi.calendar"),
            context.packageManager.getLaunchIntentForPackage("com.google.android.calendar"),
            context.packageManager.getLaunchIntentForPackage("com.android.calendar")
        )
        for (intent in candidates) {
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                    return
                }
            }
        }
    }

    companion object {
        private val mainHandler = Handler(Looper.getMainLooper())
        const val ACTION_REFRESH = "dev.aether.widget.ACTION_REFRESH"
        const val ACTION_TOGGLE_STATE = "dev.aether.widget.ACTION_TOGGLE_STATE"
        const val ACTION_PIN_SUCCESS = "dev.aether.widget.ACTION_PIN_SUCCESS"
        const val ACTION_CLOCK_TICK = "dev.aether.widget.ACTION_CLOCK_TICK"
        const val ACTION_MEDIA_PLAY_PAUSE = "dev.aether.widget.ACTION_MEDIA_PLAY_PAUSE"
        const val ACTION_MEDIA_NEXT = "dev.aether.widget.ACTION_MEDIA_NEXT"
        const val ACTION_MEDIA_PREV = "dev.aether.widget.ACTION_MEDIA_PREV"
        const val ACTION_OPEN_MEDIA_APP = "dev.aether.widget.ACTION_OPEN_MEDIA_APP"
        const val ACTION_VOLUME_UP = "dev.aether.widget.ACTION_VOLUME_UP"
        const val ACTION_VOLUME_DOWN = "dev.aether.widget.ACTION_VOLUME_DOWN"
        const val ACTION_TOGGLE_WIFI = "dev.aether.widget.ACTION_TOGGLE_WIFI"
        const val ACTION_TOGGLE_BLUETOOTH = "dev.aether.widget.ACTION_TOGGLE_BLUETOOTH"
        const val ACTION_TOGGLE_DATA = "dev.aether.widget.ACTION_TOGGLE_DATA"
        const val ACTION_TOGGLE_FLASHLIGHT = "dev.aether.widget.ACTION_TOGGLE_FLASHLIGHT"
        const val ACTION_TOGGLE_AIRPLANE = "dev.aether.widget.ACTION_TOGGLE_AIRPLANE"
        const val ACTION_TOGGLE_DND = "dev.aether.widget.ACTION_TOGGLE_DND"
        const val ACTION_TOGGLE_DARK_MODE = "dev.aether.widget.ACTION_TOGGLE_DARK_MODE"
        const val ACTION_TOGGLE_POWER_SAVE = "dev.aether.widget.ACTION_TOGGLE_POWER_SAVE"
        const val ACTION_TOGGLE_AUTO_ROTATE = "dev.aether.widget.ACTION_TOGGLE_AUTO_ROTATE"
        const val ACTION_TOGGLE_LOCATION = "dev.aether.widget.ACTION_TOGGLE_LOCATION"
        const val ACTION_TOGGLE_NFC = "dev.aether.widget.ACTION_TOGGLE_NFC"
        const val ACTION_TOGGLE_AUTO_BRIGHTNESS = "dev.aether.widget.ACTION_TOGGLE_AUTO_BRIGHTNESS"
        const val ACTION_TOGGLE_RINGER = "dev.aether.widget.ACTION_TOGGLE_RINGER"
        const val ACTION_CYCLE_STATE = "dev.aether.widget.ACTION_CYCLE_STATE"
        const val ACTION_REFRESH_WEATHER = "dev.aether.widget.ACTION_REFRESH_WEATHER"
        const val ACTION_OPEN_CLOCK = "dev.aether.widget.ACTION_OPEN_CLOCK"
        const val ACTION_OPEN_CALENDAR = "dev.aether.widget.ACTION_OPEN_CALENDAR"
        const val ACTION_OPEN_AETHER = "dev.aether.widget.ACTION_OPEN_AETHER"

        const val EXTRA_WIDGET_ID = "extra_widget_id"
        const val EXTRA_SLOT_NAME = "extra_slot_name"
        const val EXTRA_STATE_KEY = "extra_state_key"
        const val EXTRA_CYCLE_COUNT = "extra_cycle_count"
        const val EXTRA_BUNDLE_ID = "extra_bundle_id"
        const val EXTRA_ZONE_LEFT = "extra_zone_left"
        const val EXTRA_ZONE_TOP = "extra_zone_top"
        const val EXTRA_ZONE_RIGHT = "extra_zone_right"
        const val EXTRA_ZONE_BOTTOM = "extra_zone_bottom"
    }
}
