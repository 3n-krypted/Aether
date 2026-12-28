package dev.aether.feature.widgets.provider

import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.Log
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.model.WidgetSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

abstract class BaseSlotWidgetProvider(private val slot: WidgetSlot) : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateScheduler.ensurePeriodicWork(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repo = WidgetRepository(appContext, AppDirectories(appContext), PreferencesStore(appContext))
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                repo.onWidgetsUpdated(slot, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repo = WidgetRepository(appContext, AppDirectories(appContext), PreferencesStore(appContext))
        val optionsCopy = Bundle(newOptions)
        Log.d("AetherRemoteViews", "onAppWidgetOptionsChanged id=$appWidgetId slot=$slot")
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                RemoteViewsDispatcher.invalidate(intArrayOf(appWidgetId))
                repo.refreshSlotWidget(slot, appWidgetId, overrideOptions = optionsCopy)
                // Settled follow-up: launchers often commit final resize bounds shortly after drag end
                delay(350L)
                repo.refreshSlotWidget(slot, appWidgetId, overrideOptions = null)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repo = WidgetRepository(appContext, AppDirectories(appContext), PreferencesStore(appContext))
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                RemoteViewsDispatcher.clearWidgetState(appContext, appWidgetIds)
                repo.removeInstances(appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repo = WidgetRepository(appContext, AppDirectories(appContext), PreferencesStore(appContext))
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val cfg = repo.config.first()
                WidgetUpdateScheduler.syncUpdateEngine(
                    appContext,
                    cfg,
                    repo.dispatcher.hasAnyActiveWidgets()
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class Slot2x1WidgetProvider : BaseSlotWidgetProvider(WidgetSlot.SLOT_2X1)
class Slot4x1WidgetProvider : BaseSlotWidgetProvider(WidgetSlot.SLOT_4X1)
class Slot2x2WidgetProvider : BaseSlotWidgetProvider(WidgetSlot.SLOT_2X2)
class Slot4x2WidgetProvider : BaseSlotWidgetProvider(WidgetSlot.SLOT_4X2)
class Slot4x4WidgetProvider : BaseSlotWidgetProvider(WidgetSlot.SLOT_4X4)
