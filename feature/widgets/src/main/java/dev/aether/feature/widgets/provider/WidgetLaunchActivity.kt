package dev.aether.feature.widgets.provider

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import dev.aether.feature.widgets.media.MediaStateStore
import java.util.Locale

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
                    if (uriStr.trim().lowercase(Locale.US).startsWith("aether://")) {
                        launchAetherShortcut(uriStr)
                    } else {
                        launchSafely(Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)))
                    }
                }
            }

            MODE_WIFI_PANEL -> {
                listOf(
                    Intent(Settings.Panel.ACTION_WIFI),
                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                ).firstOrNull { launchSafely(it) }
            }

            MODE_BLUETOOTH_SETTINGS -> {
                launchSafely(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }

            MODE_DATA_PANEL -> {
                listOf(
                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
                    Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
                ).firstOrNull { launchSafely(it) }
            }
        }
        finish()
        overridePendingTransition(0, 0)
    }

    private fun launchAetherShortcut(rawUri: String) {
        val host = Uri.parse(rawUri.trim()).host.orEmpty().lowercase(Locale.US)
        val candidates: List<Intent?> = when (host) {
            "timer" -> listOf(
                Intent(AlarmClock.ACTION_SHOW_TIMERS),
                packageManager.getLaunchIntentForPackage("com.android.deskclock"),
                packageManager.getLaunchIntentForPackage("com.google.android.deskclock")
            )
            "weather" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.weather"),
                packageManager.getLaunchIntentForPackage("com.miui.weather2"),
                packageManager.getLaunchIntentForPackage("com.sec.android.daemonapp"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=weather"))
            )
            "calculator" -> listOf(
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALCULATOR) },
                packageManager.getLaunchIntentForPackage("com.google.android.calculator"),
                packageManager.getLaunchIntentForPackage("com.miui.calculator"),
                packageManager.getLaunchIntentForPackage("com.sec.android.app.popupcalculator")
            )
            "recorder" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.recorder"),
                packageManager.getLaunchIntentForPackage("com.android.soundrecorder"),
                packageManager.getLaunchIntentForPackage("com.miui.screenrecorder"),
                Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)
            )
            "notes" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.keep"),
                packageManager.getLaunchIntentForPackage("com.miui.notes"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://keep.google.com"))
            )
            "tasks" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.tasks"),
                packageManager.getLaunchIntentForPackage("com.google.android.keep"),
                packageManager.getLaunchIntentForPackage("com.miui.notes"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://tasks.google.com"))
            )
            "gemini" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.bard"),
                packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com"))
            )
            "search" -> listOf(
                Intent(Intent.ACTION_WEB_SEARCH),
                packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            )
            "gmail" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.gm"),
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_EMAIL) },
                Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com"))
            )
            "drive", "files" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.docs"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://drive.google.com"))
            )
            "translate" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.translate"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://translate.google.com"))
            )
            "photos" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.photos"),
                packageManager.getLaunchIntentForPackage("com.miui.gallery"),
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_GALLERY) }
            )
            "books" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.books"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/books"))
            )
            "wellbeing" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.wellbeing"),
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            "fit" -> listOf(
                packageManager.getLaunchIntentForPackage("com.fitbit.FitbitMobile"),
                packageManager.getLaunchIntentForPackage("com.google.android.apps.fitness"),
                packageManager.getLaunchIntentForPackage("com.mi.health"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://fit.google.com"))
            )
            "maps" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.maps"),
                Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
            )
            "home" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.chromecast.app"),
                packageManager.getLaunchIntentForPackage("com.xiaomi.smarthome"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://home.google.com"))
            )
            "wallet" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.apps.walletnfcrel"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://wallet.google.com"))
            )
            "contacts" -> listOf(
                packageManager.getLaunchIntentForPackage("com.google.android.contacts"),
                Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI),
                packageManager.getLaunchIntentForPackage("com.android.contacts")
            )
            "compass" -> listOf(
                packageManager.getLaunchIntentForPackage("com.miui.compass"),
                packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")
            )
            "battery" -> listOf(
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            "sound" -> listOf(
                Intent(Settings.ACTION_SOUND_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            "modes" -> listOf(
                Intent("android.settings.ZEN_MODE_SETTINGS"),
                Intent(Settings.ACTION_SOUND_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            "vpn" -> listOf(
                Intent(Settings.ACTION_VPN_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            "camera" -> listOf(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            )
            else -> listOf(packageManager.getLaunchIntentForPackage(packageName))
        }
        candidates.firstNotNullOfOrNull { it?.takeIf { intent -> launchSafely(intent) } }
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
        const val MODE_WIFI_PANEL = "wifi_panel"
        const val MODE_BLUETOOTH_SETTINGS = "bluetooth_settings"
        const val MODE_DATA_PANEL = "data_panel"
    }
}
