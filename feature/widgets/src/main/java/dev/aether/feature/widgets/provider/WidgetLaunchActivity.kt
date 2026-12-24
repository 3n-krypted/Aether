package dev.aether.feature.widgets.provider

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import dev.aether.feature.widgets.media.MediaStateStore

class WidgetLaunchActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent?.getStringExtra(EXTRA_MODE).orEmpty()
        when (mode) {
            MODE_MEDIA -> {
                val target = MediaStateStore.resolveMediaLaunchIntent(this)
                if (target != null) {
                    launchSafely(target)
                } else {
                    MediaStateStore.openListenerSettings(this)
                }
            }

            MODE_CLOCK -> {
                val candidates = listOf(
                    Intent(AlarmClock.ACTION_SHOW_ALARMS),
                    packageManager.getLaunchIntentForPackage("com.android.deskclock"),
                    packageManager.getLaunchIntentForPackage("com.google.android.deskclock")
                )
                candidates.firstNotNullOfOrNull { it?.takeIf { intent -> launchSafely(intent) } }
            }

            MODE_CALENDAR -> {
                val candidates = listOf(
                    Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALENDAR) },
                    packageManager.getLaunchIntentForPackage("com.xiaomi.calendar"),
                    packageManager.getLaunchIntentForPackage("com.google.android.calendar"),
                    packageManager.getLaunchIntentForPackage("com.android.calendar")
                )
                candidates.firstNotNullOfOrNull { it?.takeIf { intent -> launchSafely(intent) } }
            }

            MODE_AETHER -> {
                packageManager.getLaunchIntentForPackage(packageName)?.let { launchSafely(it) }
            }

            MODE_PACKAGE -> {
                val pkg = intent?.getStringExtra(EXTRA_VALUE).orEmpty()
                if (pkg.isNotBlank()) {
                    val launch = packageManager.getLaunchIntentForPackage(pkg)
                        ?: Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_LAUNCHER)
                            setPackage(pkg)
                        }
                    launchSafely(launch)
                }
            }

            MODE_URI -> {
                val uriStr = intent?.getStringExtra(EXTRA_VALUE).orEmpty()
                if (uriStr.isNotBlank()) {
                    launchSafely(Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)))
                }
            }
        }
        finish()
        overridePendingTransition(0, 0)
    }

    private fun launchSafely(target: Intent): Boolean {
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            startActivity(target)
            true
        }.getOrDefault(false)
    }

    companion object {
        const val EXTRA_MODE = "extra_launch_mode"
        const val EXTRA_VALUE = "extra_launch_value"

        const val MODE_MEDIA = "media"
        const val MODE_CLOCK = "clock"
        const val MODE_CALENDAR = "calendar"
        const val MODE_AETHER = "aether"
        const val MODE_PACKAGE = "package"
        const val MODE_URI = "uri"
    }
}
