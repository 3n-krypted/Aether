package dev.aether.feature.widgets.provider

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.aether.feature.widgets.engine.AetherUriCatalog
import dev.aether.feature.widgets.engine.WidgetUriLauncher

class WidgetLaunchActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent?.getStringExtra(EXTRA_MODE).orEmpty()
        val fallbackUri = intent?.getStringExtra(EXTRA_FALLBACK_URI)
        when (mode) {
            MODE_MEDIA,
            MODE_CLOCK,
            MODE_CALENDAR,
            MODE_AETHER,
            MODE_WIFI_PANEL,
            MODE_BLUETOOTH_SETTINGS,
            MODE_DATA_PANEL -> {
                WidgetUriLauncher.launchMode(this, mode, fallbackUri)
            }

            MODE_PACKAGE -> {
                val pkg = intent?.getStringExtra(EXTRA_VALUE).orEmpty()
                if (pkg.isNotBlank()) {
                    val launch = packageManager.getLaunchIntentForPackage(pkg)
                        ?: Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_LAUNCHER)
                            setPackage(pkg)
                        }
                    WidgetUriLauncher.launchIntentSafely(this, launch)
                }
            }

            MODE_URI -> {
                val uriStr = intent?.getStringExtra(EXTRA_VALUE).orEmpty()
                WidgetUriLauncher.launch(this, uriStr, fallbackUri)
            }
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_MODE = "extra_launch_mode"
        const val EXTRA_VALUE = "extra_launch_value"
        const val EXTRA_FALLBACK_URI = "extra_launch_fallback_uri"

        const val MODE_MEDIA = AetherUriCatalog.MODE_MEDIA
        const val MODE_CLOCK = AetherUriCatalog.MODE_CLOCK
        const val MODE_CALENDAR = AetherUriCatalog.MODE_CALENDAR
        const val MODE_AETHER = AetherUriCatalog.MODE_AETHER
        const val MODE_PACKAGE = "package"
        const val MODE_URI = "uri"
        const val MODE_WIFI_PANEL = AetherUriCatalog.MODE_WIFI_PANEL
        const val MODE_BLUETOOTH_SETTINGS = AetherUriCatalog.MODE_BLUETOOTH_SETTINGS
        const val MODE_DATA_PANEL = AetherUriCatalog.MODE_DATA_PANEL
    }
}
