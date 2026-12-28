package dev.aether.feature.widgets.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import dev.aether.feature.widgets.media.MediaStateStore

sealed interface UriLaunchResult {
    data class Success(val uri: String) : UriLaunchResult
    data class UsedFallback(val primaryUri: String, val fallbackUri: String) : UriLaunchResult
    data class Blocked(val uri: String, val reason: String) : UriLaunchResult
    data class Failed(val uri: String, val reason: String) : UriLaunchResult
}

/**
 * Shared URI & `aether://` shortcut execution engine used by both
 * `WidgetLaunchActivity` (pinned widget taps) and Studio **Test Open**.
 */
object WidgetUriLauncher {

    fun launch(
        context: Context,
        rawUri: String,
        rawFallbackUri: String? = null,
        showToastOnError: Boolean = true
    ): UriLaunchResult {
        val primary = rawUri.trim()
        val fallback = rawFallbackUri?.trim()?.takeIf { it.isNotEmpty() }

        when (val check = WidgetUriPolicy.validate(primary, allowBlank = false)) {
            is UriValidationResult.Blocked -> {
                if (showToastOnError) showToast(context, check.message)
                return UriLaunchResult.Blocked(primary, check.message)
            }
            is UriValidationResult.Invalid -> {
                if (showToastOnError) showToast(context, check.message)
                return UriLaunchResult.Failed(primary, check.message)
            }
            is UriValidationResult.Valid -> Unit
        }

        if (launchSingle(context, primary)) {
            return UriLaunchResult.Success(primary)
        }

        if (fallback != null) {
            when (val fbCheck = WidgetUriPolicy.validate(fallback, allowBlank = true)) {
                is UriValidationResult.Blocked -> {
                    val msg = "Fallback blocked: ${fbCheck.message}"
                    if (showToastOnError) showToast(context, msg)
                    return UriLaunchResult.Blocked(fallback, msg)
                }
                is UriValidationResult.Invalid -> {
                    val msg = "App unavailable and fallback link is invalid"
                    if (showToastOnError) showToast(context, msg)
                    return UriLaunchResult.Failed(primary, msg)
                }
                is UriValidationResult.Valid -> {
                    if (launchSingle(context, fallback)) {
                        return UriLaunchResult.UsedFallback(primary, fallback)
                    }
                }
            }
        }

        // Preserve legacy fallback for unknown aether:// hosts only when no custom fallback succeeded.
        val parsedUnknown = AetherUriCatalog.parseAetherRoute(primary)
        if (parsedUnknown != null && AetherUriCatalog.findShortcut(primary) == null) {
            val aetherIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            if (aetherIntent != null && launchIntentSafely(context, aetherIntent)) {
                return UriLaunchResult.Success(primary)
            }
        }

        val reason = "App not installed or link unsupported"
        if (showToastOnError) showToast(context, reason)
        return UriLaunchResult.Failed(primary, reason)
    }

    fun launchMode(
        context: Context,
        mode: String,
        rawFallbackUri: String? = null,
        showToastOnError: Boolean = true
    ): UriLaunchResult {
        if (mode == AetherUriCatalog.MODE_MEDIA) {
            val target = MediaStateStore.resolveMediaLaunchIntent(context)
            if (target != null && launchIntentSafely(context, target)) {
                return UriLaunchResult.Success("aether://media")
            }
            val fallback = rawFallbackUri?.trim()?.takeIf { it.isNotEmpty() }
            if (fallback != null) {
                val fbRes = launch(context, fallback, null, showToastOnError = false)
                if (fbRes is UriLaunchResult.Success) {
                    return UriLaunchResult.UsedFallback("aether://media", fallback)
                }
            }
            MediaStateStore.openListenerSettings(context)
            return UriLaunchResult.Success("aether://media")
        }
        val candidates = buildCandidatesForMode(context, mode)
        if (candidates.any { it != null && launchIntentSafely(context, it) }) {
            return UriLaunchResult.Success("aether://$mode")
        }
        val fallback = rawFallbackUri?.trim()?.takeIf { it.isNotEmpty() }
        if (fallback != null) {
            val fbRes = launch(context, fallback, null, showToastOnError = false)
            if (fbRes is UriLaunchResult.Success) {
                return UriLaunchResult.UsedFallback("aether://$mode", fallback)
            }
        }
        val reason = "App not installed or link unsupported"
        if (showToastOnError) showToast(context, reason)
        return UriLaunchResult.Failed("aether://$mode", reason)
    }

    fun launchIntentSafely(context: Context, target: Intent): Boolean {
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(target)
            true
        }.getOrDefault(false)
    }

    private fun launchSingle(context: Context, trimmedUri: String): Boolean {
        val parsedRoute = AetherUriCatalog.parseAetherRoute(trimmedUri)
        return if (parsedRoute != null) {
            val candidates = buildCandidatesForAetherRoute(context, parsedRoute)
            candidates.any { it != null && launchIntentSafely(context, it) }
        } else {
            val intent = buildBrowsableViewIntent(trimmedUri) ?: return false
            launchIntentSafely(context, intent)
        }
    }

    private fun buildBrowsableViewIntent(uriStr: String, pkg: String? = null): Intent? {
        val parsed = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return null
        return Intent(Intent.ACTION_VIEW, parsed).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (!pkg.isNullOrBlank()) {
                setPackage(pkg)
            }
        }
    }

    private fun buildCandidatesForMode(context: Context, mode: String): List<Intent?> {
        val pm = context.packageManager
        return when (mode) {
            AetherUriCatalog.MODE_MEDIA -> {
                val target = MediaStateStore.resolveMediaLaunchIntent(context)
                if (target != null) {
                    listOf(target)
                } else {
                    MediaStateStore.openListenerSettings(context)
                    return listOf(null)
                }
            }
            AetherUriCatalog.MODE_CLOCK -> listOf(
                Intent(AlarmClock.ACTION_SHOW_ALARMS),
                pm.getLaunchIntentForPackage("com.android.deskclock"),
                pm.getLaunchIntentForPackage("com.google.android.deskclock")
            )
            AetherUriCatalog.MODE_CALENDAR -> listOf(
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALENDAR) },
                pm.getLaunchIntentForPackage("com.xiaomi.calendar"),
                pm.getLaunchIntentForPackage("com.google.android.calendar"),
                pm.getLaunchIntentForPackage("com.android.calendar")
            )
            AetherUriCatalog.MODE_AETHER -> listOf(
                pm.getLaunchIntentForPackage(context.packageName)
            )
            AetherUriCatalog.MODE_WIFI_PANEL -> listOf(
                Intent(Settings.Panel.ACTION_WIFI),
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
                Intent(Settings.ACTION_WIFI_SETTINGS)
            )
            AetherUriCatalog.MODE_BLUETOOTH_SETTINGS -> listOf(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            )
            AetherUriCatalog.MODE_DATA_PANEL -> listOf(
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
                Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
            )
            else -> emptyList()
        }
    }

    private fun buildCandidatesForAetherRoute(
        context: Context,
        route: ParsedAetherRoute
    ): List<Intent?> {
        val pm = context.packageManager
        val shortcut = AetherUriCatalog.findShortcut(route.canonicalUri)
        val key = shortcut?.routeKey ?: route.routeKey
        val mode = shortcut?.legacyLaunchMode
        if (mode != null && route.path.isEmpty()) {
            return buildCandidatesForMode(context, mode)
        }
        return when (key) {
            "timer" -> listOf(
                Intent(AlarmClock.ACTION_SHOW_TIMERS),
                pm.getLaunchIntentForPackage("com.android.deskclock"),
                pm.getLaunchIntentForPackage("com.google.android.deskclock")
            )
            "volume" -> listOf(
                Intent(Settings.Panel.ACTION_VOLUME),
                Intent(Settings.ACTION_SOUND_SETTINGS)
            )
            "alarm/new" -> listOf(
                Intent(AlarmClock.ACTION_SET_ALARM),
                Intent(AlarmClock.ACTION_SHOW_ALARMS),
                pm.getLaunchIntentForPackage("com.android.deskclock"),
                pm.getLaunchIntentForPackage("com.google.android.deskclock")
            )
            "camera/video" -> listOf(
                Intent(MediaStore.ACTION_VIDEO_CAPTURE),
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            )
            "calendar/new" -> listOf(
                Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI),
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALENDAR) }
            )
            "qr" -> listOf(
                Intent().apply {
                    component = ComponentName(
                        "com.google.android.gms",
                        "com.google.android.gms.mlkit.barcode.v2.ScannerActivity"
                    )
                },
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            )
            "weather" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.weather"),
                pm.getLaunchIntentForPackage("com.miui.weather2"),
                pm.getLaunchIntentForPackage("com.sec.android.daemonapp"),
                buildBrowsableViewIntent("https://www.google.com/search?q=weather")
            )
            "calculator" -> listOf(
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CALCULATOR) },
                pm.getLaunchIntentForPackage("com.google.android.calculator"),
                pm.getLaunchIntentForPackage("com.miui.calculator"),
                pm.getLaunchIntentForPackage("com.sec.android.app.popupcalculator")
            )
            "recorder" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.recorder"),
                pm.getLaunchIntentForPackage("com.android.soundrecorder"),
                pm.getLaunchIntentForPackage("com.miui.screenrecorder"),
                Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)
            )
            "notes" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.keep"),
                pm.getLaunchIntentForPackage("com.miui.notes"),
                buildBrowsableViewIntent("https://keep.google.com")
            )
            "tasks" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.tasks"),
                pm.getLaunchIntentForPackage("com.google.android.keep"),
                pm.getLaunchIntentForPackage("com.miui.notes"),
                buildBrowsableViewIntent("https://tasks.google.com")
            )
            "gemini" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.bard"),
                pm.getLaunchIntentForPackage("com.google.android.googlequicksearchbox"),
                buildBrowsableViewIntent("https://gemini.google.com")
            )
            "search" -> listOf(
                Intent(Intent.ACTION_WEB_SEARCH),
                pm.getLaunchIntentForPackage("com.google.android.googlequicksearchbox"),
                buildBrowsableViewIntent("https://www.google.com")
            )
            "gmail" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.gm"),
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_EMAIL) },
                buildBrowsableViewIntent("https://mail.google.com")
            )
            "drive" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.docs"),
                buildBrowsableViewIntent("https://drive.google.com")
            )
            "drive/scan" -> listOf(
                Intent("com.google.android.apps.docs.SCAN_DOCUMENT"),
                pm.getLaunchIntentForPackage("com.google.android.apps.docs"),
                buildBrowsableViewIntent("https://drive.google.com")
            )
            "drive/search" -> listOf(
                Intent("com.google.android.apps.docs.actions.SEARCH_SHORTCUT_ACTION"),
                pm.getLaunchIntentForPackage("com.google.android.apps.docs"),
                buildBrowsableViewIntent("https://drive.google.com")
            )
            "drive/storage" -> listOf(
                Intent("com.google.android.apps.docs.DRIVE_STORAGE"),
                pm.getLaunchIntentForPackage("com.google.android.apps.docs"),
                buildBrowsableViewIntent("https://one.google.com/storage")
            )
            "chatgpt" -> listOf(
                buildBrowsableViewIntent("chatgpt://"),
                pm.getLaunchIntentForPackage("com.openai.chatgpt"),
                buildBrowsableViewIntent("https://chatgpt.com")
            )
            "fb/marketplace" -> listOf(
                buildBrowsableViewIntent("fb://marketplace"),
                buildBrowsableViewIntent("https://www.facebook.com/marketplace")
            )
            "fb/notifications" -> listOf(
                buildBrowsableViewIntent("fb://notifications"),
                buildBrowsableViewIntent("https://www.facebook.com/notifications")
            )
            "fb/watch" -> listOf(
                buildBrowsableViewIntent("fb://watch"),
                buildBrowsableViewIntent("https://www.facebook.com/watch")
            )
            "messenger" -> listOf(
                buildBrowsableViewIntent("fb-messenger://threads"),
                pm.getLaunchIntentForPackage("com.facebook.orca"),
                buildBrowsableViewIntent("https://www.messenger.com")
            )
            "ig/dm" -> listOf(
                buildBrowsableViewIntent("instagram://direct-inbox"),
                pm.getLaunchIntentForPackage("com.instagram.android"),
                buildBrowsableViewIntent("https://www.instagram.com/direct/inbox/")
            )
            "youtube/subs" -> listOf(
                buildBrowsableViewIntent("https://www.youtube.com/feed/subscriptions", "com.google.android.youtube"),
                buildBrowsableViewIntent("https://www.youtube.com/feed/subscriptions"),
                pm.getLaunchIntentForPackage("com.google.android.youtube")
            )
            "youtube/shorts" -> listOf(
                buildBrowsableViewIntent("https://www.youtube.com/shorts", "com.google.android.youtube"),
                buildBrowsableViewIntent("https://www.youtube.com/shorts"),
                pm.getLaunchIntentForPackage("com.google.android.youtube")
            )
            "youtube/watchlater" -> listOf(
                buildBrowsableViewIntent("https://www.youtube.com/playlist?list=WL", "com.google.android.youtube"),
                buildBrowsableViewIntent("https://www.youtube.com/playlist?list=WL"),
                pm.getLaunchIntentForPackage("com.google.android.youtube")
            )
            "youtube/search" -> {
                val encoded = AetherUriCatalog.encodeQueryValue(
                    AetherUriCatalog.extractQueryParam(route.query, "q").orEmpty()
                )
                val url = if (encoded.isEmpty()) {
                    "https://www.youtube.com"
                } else {
                    "https://www.youtube.com/results?search_query=$encoded"
                }
                listOf(
                    buildBrowsableViewIntent(url, "com.google.android.youtube"),
                    buildBrowsableViewIntent(url),
                    pm.getLaunchIntentForPackage("com.google.android.youtube")
                )
            }
            "shopee/receive" -> listOf(
                buildBrowsableViewIntent("https://shopee.ph/user/purchase/?type=8", "com.shopee.ph"),
                buildBrowsableViewIntent("https://shopee.ph/user/purchase/?type=8"),
                pm.getLaunchIntentForPackage("com.shopee.ph"),
                buildBrowsableViewIntent("https://shopee.ph/user/purchase/")
            )
            "shopee/purchases" -> listOf(
                buildBrowsableViewIntent("https://shopee.ph/user/purchase", "com.shopee.ph"),
                buildBrowsableViewIntent("https://shopee.ph/user/purchase"),
                pm.getLaunchIntentForPackage("com.shopee.ph")
            )
            "shopee/search" -> {
                val encoded = AetherUriCatalog.encodeQueryValue(
                    AetherUriCatalog.extractQueryParam(route.query, "q").orEmpty()
                )
                val url = if (encoded.isEmpty()) {
                    "https://shopee.ph"
                } else {
                    "https://shopee.ph/search?keyword=$encoded"
                }
                listOf(
                    buildBrowsableViewIntent(url, "com.shopee.ph"),
                    buildBrowsableViewIntent(url),
                    pm.getLaunchIntentForPackage("com.shopee.ph")
                )
            }
            "lazada/cart" -> listOf(
                buildBrowsableViewIntent("https://www.lazada.com.ph/cart", "com.lazada.android"),
                buildBrowsableViewIntent("https://www.lazada.com.ph/cart"),
                pm.getLaunchIntentForPackage("com.lazada.android")
            )
            "lazada/search" -> {
                val encoded = AetherUriCatalog.encodeQueryValue(
                    AetherUriCatalog.extractQueryParam(route.query, "q").orEmpty()
                )
                val url = if (encoded.isEmpty()) {
                    "https://www.lazada.com.ph"
                } else {
                    "https://www.lazada.com.ph/catalog/?q=$encoded"
                }
                listOf(
                    buildBrowsableViewIntent(url, "com.lazada.android"),
                    buildBrowsableViewIntent(url),
                    pm.getLaunchIntentForPackage("com.lazada.android")
                )
            }
            "translate" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.translate"),
                buildBrowsableViewIntent("https://translate.google.com")
            )
            "photos" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.photos"),
                pm.getLaunchIntentForPackage("com.miui.gallery"),
                Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_GALLERY) }
            )
            "books" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.books"),
                buildBrowsableViewIntent("https://play.google.com/books")
            )
            "wellbeing" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.wellbeing"),
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            "fit" -> listOf(
                pm.getLaunchIntentForPackage("com.fitbit.FitbitMobile"),
                pm.getLaunchIntentForPackage("com.google.android.apps.fitness"),
                pm.getLaunchIntentForPackage("com.mi.health"),
                buildBrowsableViewIntent("https://fit.google.com")
            )
            "maps" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.maps"),
                buildBrowsableViewIntent("geo:0,0?q=")
            )
            "home" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.chromecast.app"),
                pm.getLaunchIntentForPackage("com.xiaomi.smarthome"),
                buildBrowsableViewIntent("https://home.google.com")
            )
            "wallet" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.apps.walletnfcrel"),
                buildBrowsableViewIntent("https://wallet.google.com")
            )
            "contacts" -> listOf(
                pm.getLaunchIntentForPackage("com.google.android.contacts"),
                Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI),
                pm.getLaunchIntentForPackage("com.android.contacts")
            )
            "compass" -> listOf(
                pm.getLaunchIntentForPackage("com.miui.compass"),
                pm.getLaunchIntentForPackage("com.google.android.apps.maps")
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
            else -> emptyList()
        }
    }

    private fun showToast(context: Context, message: String) {
        val appCtx = context.applicationContext
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(appCtx, message, Toast.LENGTH_SHORT).show()
        } else {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(appCtx, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
