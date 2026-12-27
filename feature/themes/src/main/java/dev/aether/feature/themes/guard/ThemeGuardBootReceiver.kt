package dev.aether.feature.themes.guard

import android.app.ForegroundServiceStartNotAllowedException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

class ThemeGuardBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appContext = context.applicationContext
        val desiredEnabled = runCatching { ThemeGuardState.isDesiredEnabled(appContext) }
            .getOrDefault(false)
        if (!desiredEnabled) return

        try {
            ThemeGuardService.start(appContext, fromBoot = true)
        } catch (err: SecurityException) {
            recordBootFailure(appContext, action, "SecurityException", err)
        } catch (err: IllegalStateException) {
            val kind = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                err is ForegroundServiceStartNotAllowedException
            ) {
                "ForegroundServiceStartNotAllowedException"
            } else {
                "IllegalStateException"
            }
            recordBootFailure(appContext, action, kind, err)
        }
    }

    private fun recordBootFailure(
        context: Context,
        action: String,
        kind: String,
        err: Throwable
    ) {
        val detail = err.message?.trim()?.takeIf { it.isNotEmpty() }
        val reason = if (detail != null) "$action ($kind): $detail" else "$action ($kind)"
        Log.w(TAG, "Boot FGS launch blocked: $reason", err)
        ThemeGuardState.recordStartRestricted(context, reason, fromBoot = true)
    }

    private companion object {
        const val TAG = "AetherThemeGuardBoot"
    }
}
