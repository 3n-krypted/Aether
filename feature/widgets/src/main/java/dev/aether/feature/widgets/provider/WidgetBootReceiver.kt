package dev.aether.feature.widgets.provider

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.aether.core.storage.AppDirectories
import dev.aether.core.storage.PreferencesStore
import dev.aether.feature.widgets.data.WidgetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WidgetBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pending = goAsync()
        val appContext = context.applicationContext
        val repo = WidgetRepository(appContext, AppDirectories(appContext), PreferencesStore(appContext))

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetUpdateScheduler.ensurePeriodicWork(appContext)
                val cfg = repo.config.first()
                repo.refreshAllWidgets(cfg)
                WidgetUpdateScheduler.syncUpdateEngine(
                    appContext,
                    cfg,
                    repo.dispatcher.hasAnyActiveWidgets(),
                    fromBoot = action == Intent.ACTION_BOOT_COMPLETED
                )
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED
        )
    }
}
