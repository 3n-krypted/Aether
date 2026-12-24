package dev.aether.app

import android.app.Application
import dev.aether.feature.themes.guard.ThemeGuardState
import dev.aether.feature.widgets.provider.WidgetUpdateScheduler

class AetherApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.shizuku.initialize()
        ThemeGuardState.refresh(this)
        ThemeGuardState.ensureRunningIfEnabled(this)
        WidgetUpdateScheduler.ensurePeriodicWork(this)
        WidgetUpdateScheduler.registerScreenOnTickReceiver(this, container.widgets)
        dev.aether.feature.widgets.media.MediaStateStore.requestRebindIfEnabled(this)
    }
}
