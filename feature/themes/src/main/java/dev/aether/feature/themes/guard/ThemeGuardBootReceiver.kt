package dev.aether.feature.themes.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ThemeGuardBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appContext = context.applicationContext
        if (ThemeGuardState.isDesiredEnabled(appContext)) {
            ThemeGuardService.start(appContext)
        }
    }
}
