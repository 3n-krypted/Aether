package dev.aether.feature.widgets.provider

import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.PowerManager
import android.provider.AlarmClock
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.media.AetherMediaListenerService
import dev.aether.feature.widgets.media.MediaStateStore
import dev.aether.feature.widgets.model.WidgetSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
                    }

                    ACTION_TOGGLE_STATE -> {
                        val key = intent.getStringExtra(EXTRA_STATE_KEY).orEmpty()
                        if (key.isNotBlank()) {
                            repo.toggleStateKey(key)
                        }
                    }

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
                        if (!cfg.liveTickEnabled || !hasWidgets) {
                            WidgetUpdateScheduler.syncMinuteAlarm(appContext, false)
                        } else {
                            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                            if (pm?.isInteractive != false) {
                                repo.refreshAllWidgets(cfg)
                            }
                            WidgetUpdateScheduler.syncMinuteAlarm(appContext, true)
                        }
                    }

                    ACTION_MEDIA_PLAY_PAUSE -> {
                        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                        MediaStateStore.dispatchPlayPause(appContext)
                        // Instant optimistic render on the tapped music widget (0ms wait)
                        if (slot != null && widgetId > 0) {
                            repo.refreshSlotWidget(slot, widgetId)
                        } else {
                            repo.refreshMediaWidgets()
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
                        MediaStateStore.dispatchNext(appContext)
                        delay(120L)
                        if (slot != null && widgetId > 0) {
                            repo.refreshSlotWidget(slot, widgetId)
                        } else {
                            repo.refreshMediaWidgets()
                        }
                        delay(520L)
                        repo.refreshMediaWidgets()
                        AetherMediaListenerService.triggerSync(appContext)
                    }

                    ACTION_MEDIA_PREV -> {
                        val slot = intent.getStringExtra(EXTRA_SLOT_NAME)
                            ?.let { runCatching { WidgetSlot.valueOf(it) }.getOrNull() }
                        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
                        MediaStateStore.dispatchPrevious(appContext)
                        delay(120L)
                        if (slot != null && widgetId > 0) {
                            repo.refreshSlotWidget(slot, widgetId)
                        } else {
                            repo.refreshMediaWidgets()
                        }
                        delay(520L)
                        repo.refreshMediaWidgets()
                        AetherMediaListenerService.triggerSync(appContext)
                    }

                    ACTION_OPEN_MEDIA_APP -> {
                        MediaStateStore.openActiveMediaApp(appContext)
                    }

                    ACTION_VOLUME_UP -> {
                        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        audio?.adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            AudioManager.ADJUST_RAISE,
                            AudioManager.FLAG_SHOW_UI
                        )
                    }

                    ACTION_VOLUME_DOWN -> {
                        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        audio?.adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            AudioManager.ADJUST_LOWER,
                            AudioManager.FLAG_SHOW_UI
                        )
                    }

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
            } finally {
                pending.finish()
            }
        }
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
        const val ACTION_OPEN_CLOCK = "dev.aether.widget.ACTION_OPEN_CLOCK"
        const val ACTION_OPEN_CALENDAR = "dev.aether.widget.ACTION_OPEN_CALENDAR"
        const val ACTION_OPEN_AETHER = "dev.aether.widget.ACTION_OPEN_AETHER"

        const val EXTRA_WIDGET_ID = "extra_widget_id"
        const val EXTRA_SLOT_NAME = "extra_slot_name"
        const val EXTRA_STATE_KEY = "extra_state_key"
        const val EXTRA_BUNDLE_ID = "extra_bundle_id"
    }
}
