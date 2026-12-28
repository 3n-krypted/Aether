package dev.aether.feature.widgets.engine

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

enum class UriShortcutCategory(val label: String) {
    QUICK("Quick"),
    CONNECT("Connect"),
    MAPS("Maps"),
    SOCIAL_MEDIA("Social & Media"),
    SHOPPING("Shopping")
}

enum class TemplateInputKind {
    TEXT,
    PHONE,
    EMAIL,
    QUERY
}

data class UriTemplateField(
    val key: String,
    val label: String,
    val placeholder: String,
    val required: Boolean = true,
    val inputKind: TemplateInputKind = TemplateInputKind.TEXT
)

data class UriTemplateSpec(
    val fields: List<UriTemplateField>,
    val ctaLabel: String = "Apply Deep Link",
    val buildUri: (Map<String, String>) -> String
)

data class DeepLinkPickerItem(
    val id: String,
    val label: String,
    val subtitle: String,
    val category: UriShortcutCategory,
    val targetUri: String,
    val keywords: List<String> = emptyList(),
    val templateSpec: UriTemplateSpec? = null
) {
    val isTemplate: Boolean get() = templateSpec != null
}

data class ParsedAetherRoute(
    val host: String,
    val path: String,
    val query: String?
) {
    val routeKey: String = if (path.isEmpty()) host else "$host/$path"
    val canonicalUri: String = "aether://$routeKey"
}

data class AetherUriShortcut(
    val routeKey: String,
    val label: String,
    val subtitle: String,
    val category: UriShortcutCategory,
    val aliases: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val legacyLaunchMode: String? = null,
    val showInPicker: Boolean = true,
    val templateSpec: UriTemplateSpec? = null
) {
    val uri: String = "aether://$routeKey"
    val allKeys: List<String> = listOf(routeKey) + aliases
}

/**
 * Single source of truth for all `aether://` routes and the heavily curated
 * everyday basics shown in the **Deep Links** picker.
 *
 * Pure Kotlin (no Android framework dependency) so route parsing, query
 * encoding/decoding, template building, and lookup stay fast and JVM-testable.
 * Android Intent resolution lives in [WidgetUriLauncher].
 *
 * Legacy bare app-open and rare Settings routes stay resolvable silently for
 * backward compatibility with existing presets and `pack_widgets.py` parity,
 * with `showInPicker = false`.
 */
object AetherUriCatalog {

    const val MODE_MEDIA = "media"
    const val MODE_CLOCK = "clock"
    const val MODE_CALENDAR = "calendar"
    const val MODE_AETHER = "aether"
    const val MODE_WIFI_PANEL = "wifi_panel"
    const val MODE_BLUETOOTH_SETTINGS = "bluetooth_settings"
    const val MODE_DATA_PANEL = "data_panel"

    val shortcuts: List<AetherUriShortcut> = listOf(
        // ------------------------------------------------------------------
        // Visible Basics — Quick (1-tap panels & actions)
        // ------------------------------------------------------------------
        AetherUriShortcut(
            routeKey = "wifi",
            label = "Wi-Fi Panel",
            subtitle = "Floating Wi-Fi quick panel",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("internet", "network", "wlan"),
            legacyLaunchMode = MODE_WIFI_PANEL
        ),
        AetherUriShortcut(
            routeKey = "data",
            label = "Internet Panel",
            subtitle = "Wi-Fi & mobile data floating panel",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("cellular", "sim", "network", "5g", "mobile data"),
            legacyLaunchMode = MODE_DATA_PANEL
        ),
        AetherUriShortcut(
            routeKey = "volume",
            label = "Volume Panel",
            subtitle = "All volume sliders floating panel",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("sound", "audio", "ringer", "media volume", "sliders")
        ),
        AetherUriShortcut(
            routeKey = "alarm/new",
            label = "New Alarm",
            subtitle = "Set a new clock alarm",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("clock", "wake", "alarm", "time")
        ),
        AetherUriShortcut(
            routeKey = "timer",
            label = "Timers",
            subtitle = "View countdown timers",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("countdown", "stopwatch", "clock")
        ),
        AetherUriShortcut(
            routeKey = "camera",
            label = "Photo Camera",
            subtitle = "Open instant still camera",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("photo", "shutter", "snap", "picture")
        ),
        AetherUriShortcut(
            routeKey = "camera/video",
            label = "Video Camera",
            subtitle = "Open instant video recording",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("record", "video", "clip", "film")
        ),
        AetherUriShortcut(
            routeKey = "calendar/new",
            label = "New Event",
            subtitle = "Add a calendar event",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("schedule", "meeting", "event", "calendar", "add")
        ),
        AetherUriShortcut(
            routeKey = "qr",
            label = "QR Scanner",
            subtitle = "Built-in barcode & QR scanner",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("scan", "barcode", "qr", "code")
        ),
        AetherUriShortcut(
            routeKey = "drive/scan",
            label = "Drive Scan",
            subtitle = "Scan a document into Google Drive",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("google drive", "scan", "pdf", "document", "upload")
        ),

        // ------------------------------------------------------------------
        // Visible Basics — Connect (in-app messaging inboxes)
        // ------------------------------------------------------------------
        AetherUriShortcut(
            routeKey = "messenger",
            label = "Messenger Inbox",
            subtitle = "Jump straight to Messenger chats",
            category = UriShortcutCategory.CONNECT,
            keywords = listOf("facebook", "chat", "dm", "messages")
        ),
        AetherUriShortcut(
            routeKey = "ig/dm",
            label = "Instagram DMs",
            subtitle = "Jump straight to IG direct inbox",
            category = UriShortcutCategory.CONNECT,
            keywords = listOf("ig", "instagram", "messages", "chat", "dm")
        ),

        // ------------------------------------------------------------------
        // Visible Basics — Social & Media
        // ------------------------------------------------------------------
        AetherUriShortcut(
            routeKey = "fb/marketplace",
            label = "FB Marketplace",
            subtitle = "Facebook Marketplace tab",
            category = UriShortcutCategory.SOCIAL_MEDIA,
            keywords = listOf("facebook", "buy", "sell", "marketplace", "fb")
        ),
        AetherUriShortcut(
            routeKey = "fb/notifications",
            label = "FB Notifications",
            subtitle = "Facebook notifications tab",
            category = UriShortcutCategory.SOCIAL_MEDIA,
            keywords = listOf("facebook", "alerts", "notif", "fb")
        ),
        AetherUriShortcut(
            routeKey = "fb/watch",
            label = "FB Reels / Watch",
            subtitle = "Facebook video & Reels tab",
            category = UriShortcutCategory.SOCIAL_MEDIA,
            keywords = listOf("facebook", "video", "reels", "watch", "fb")
        ),
        AetherUriShortcut(
            routeKey = "youtube/subs",
            label = "YouTube Subs",
            subtitle = "YouTube Subscriptions feed",
            category = UriShortcutCategory.SOCIAL_MEDIA,
            keywords = listOf("yt", "youtube", "subs", "channels", "video")
        ),
        AetherUriShortcut(
            routeKey = "youtube/shorts",
            label = "YouTube Shorts",
            subtitle = "Open YouTube Shorts",
            category = UriShortcutCategory.SOCIAL_MEDIA,
            keywords = listOf("yt", "youtube", "shorts", "reels", "video")
        ),
        AetherUriShortcut(
            routeKey = "youtube/watchlater",
            label = "YT Watch Later",
            subtitle = "YouTube Watch Later playlist",
            category = UriShortcutCategory.SOCIAL_MEDIA,
            keywords = listOf("yt", "youtube", "playlist", "saved", "later")
        ),
        AetherUriShortcut(
            routeKey = "youtube/search",
            label = "YouTube Search",
            subtitle = "Search videos straight in YouTube",
            category = UriShortcutCategory.SOCIAL_MEDIA,
            keywords = listOf("yt", "youtube", "search", "find", "video"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "q",
                        label = "Search Query",
                        placeholder = "e.g. lofi beats",
                        required = true,
                        inputKind = TemplateInputKind.QUERY
                    )
                ),
                buildUri = { values ->
                    "aether://youtube/search?q=${encodeQueryValue(values["q"].orEmpty().trim())}"
                }
            )
        ),

        // ------------------------------------------------------------------
        // Visible Basics — Shopping (PH everyday)
        // ------------------------------------------------------------------
        AetherUriShortcut(
            routeKey = "shopee/receive",
            label = "Shopee To Receive",
            subtitle = "Shopee orders · To Receive",
            category = UriShortcutCategory.SHOPPING,
            keywords = listOf("shopee", "orders", "delivery", "parcel", "track", "receive")
        ),
        AetherUriShortcut(
            routeKey = "shopee/purchases",
            label = "Shopee Purchases",
            subtitle = "Shopee My Purchases list",
            category = UriShortcutCategory.SHOPPING,
            keywords = listOf("shopee", "orders", "purchases", "my orders")
        ),
        AetherUriShortcut(
            routeKey = "shopee/search",
            label = "Shopee Search",
            subtitle = "Search items directly in Shopee",
            category = UriShortcutCategory.SHOPPING,
            keywords = listOf("shopee", "search", "find", "buy", "item"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "q",
                        label = "Item Keyword",
                        placeholder = "e.g. wireless mouse",
                        required = true,
                        inputKind = TemplateInputKind.QUERY
                    )
                ),
                buildUri = { values ->
                    "aether://shopee/search?q=${encodeQueryValue(values["q"].orEmpty().trim())}"
                }
            )
        ),
        AetherUriShortcut(
            routeKey = "lazada/cart",
            label = "Lazada Cart",
            subtitle = "Lazada shopping cart",
            category = UriShortcutCategory.SHOPPING,
            keywords = listOf("lazada", "cart", "checkout", "bag")
        ),
        AetherUriShortcut(
            routeKey = "lazada/search",
            label = "Lazada Search",
            subtitle = "Search items directly in Lazada",
            category = UriShortcutCategory.SHOPPING,
            keywords = listOf("lazada", "search", "find", "buy", "item"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "q",
                        label = "Item Keyword",
                        placeholder = "e.g. usb-c hub",
                        required = true,
                        inputKind = TemplateInputKind.QUERY
                    )
                ),
                buildUri = { values ->
                    "aether://lazada/search?q=${encodeQueryValue(values["q"].orEmpty().trim())}"
                }
            )
        ),

        // ------------------------------------------------------------------
        // Hidden Legacy Routes (backward compatibility + pack_widgets.py parity)
        // ------------------------------------------------------------------
        AetherUriShortcut(
            routeKey = "clock",
            label = "Clock",
            subtitle = "Alarms & clock app",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("alarm", "time", "deskclock"),
            legacyLaunchMode = MODE_CLOCK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "calendar",
            label = "Calendar",
            subtitle = "Default calendar app",
            category = UriShortcutCategory.QUICK,
            keywords = listOf("schedule", "events", "agenda"),
            legacyLaunchMode = MODE_CALENDAR,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "bluetooth",
            label = "Bluetooth",
            subtitle = "Bluetooth settings",
            category = UriShortcutCategory.QUICK,
            legacyLaunchMode = MODE_BLUETOOTH_SETTINGS,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "battery",
            label = "Battery",
            subtitle = "Battery usage & saver",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "sound",
            label = "Sound",
            subtitle = "Volume & sound settings",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "modes",
            label = "Modes / DND",
            subtitle = "Do Not Disturb & focus modes",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "vpn",
            label = "VPN",
            subtitle = "VPN settings",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "wellbeing",
            label = "Digital Wellbeing",
            subtitle = "Screen time & usage access",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "aether",
            label = "Aether",
            subtitle = "Open Aether app",
            category = UriShortcutCategory.QUICK,
            legacyLaunchMode = MODE_AETHER,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "search",
            label = "Search",
            subtitle = "Web search / Google",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "gemini",
            label = "Gemini",
            subtitle = "Gemini AI assistant",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "gmail",
            label = "Gmail / Email",
            subtitle = "Gmail or default email app",
            category = UriShortcutCategory.CONNECT,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "drive",
            label = "Google Drive",
            subtitle = "Drive / files app or web",
            category = UriShortcutCategory.QUICK,
            aliases = listOf("files"),
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "drive/search",
            label = "Drive Search",
            subtitle = "Search files inside Google Drive",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "drive/storage",
            label = "Drive Storage",
            subtitle = "Google One / Drive storage usage",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "chatgpt",
            label = "ChatGPT",
            subtitle = "Open ChatGPT app or web",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "notes",
            label = "Notes",
            subtitle = "Keep / Notes app",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "tasks",
            label = "Tasks",
            subtitle = "Tasks / reminders app",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "photos",
            label = "Photos",
            subtitle = "Photos or gallery app",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "maps",
            label = "Maps",
            subtitle = "Google Maps or geo handler",
            category = UriShortcutCategory.MAPS,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "translate",
            label = "Translate",
            subtitle = "Google Translate app or web",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "books",
            label = "Play Books",
            subtitle = "Books app or web",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "home",
            label = "Smart Home",
            subtitle = "Google Home / Xiaomi Home",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "fit",
            label = "Fitness",
            subtitle = "Fitbit / Google Fit / Mi Fitness",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "media",
            label = "Media Player",
            subtitle = "Active music or media app",
            category = UriShortcutCategory.SOCIAL_MEDIA,
            aliases = listOf("music"),
            legacyLaunchMode = MODE_MEDIA,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "recorder",
            label = "Recorder",
            subtitle = "Voice / sound recorder",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "wallet",
            label = "Wallet",
            subtitle = "Google Wallet app or web",
            category = UriShortcutCategory.SHOPPING,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "weather",
            label = "Weather",
            subtitle = "Weather app or Google forecast",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "calculator",
            label = "Calculator",
            subtitle = "Default calculator app",
            category = UriShortcutCategory.QUICK,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "contacts",
            label = "Contacts",
            subtitle = "Contacts app",
            category = UriShortcutCategory.CONNECT,
            showInPicker = false
        ),
        AetherUriShortcut(
            routeKey = "compass",
            label = "Compass",
            subtitle = "Compass or Maps",
            category = UriShortcutCategory.MAPS,
            showInPicker = false
        )
    )

    private val directPickerItems: List<DeepLinkPickerItem> = listOf(
        // Connect — Smart Templates
        DeepLinkPickerItem(
            id = "tpl:call",
            label = "Call Number",
            subtitle = "Open dialer with a preset number",
            category = UriShortcutCategory.CONNECT,
            targetUri = "tel:",
            keywords = listOf("phone", "dial", "call", "contact", "tel"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "phone",
                        label = "Phone Number",
                        placeholder = "e.g. 09171234567",
                        required = true,
                        inputKind = TemplateInputKind.PHONE
                    )
                ),
                buildUri = { values ->
                    val cleaned = sanitizeDialNumber(values["phone"].orEmpty())
                    "tel:$cleaned"
                }
            )
        ),
        DeepLinkPickerItem(
            id = "tpl:sms",
            label = "Text Message",
            subtitle = "SMS to a number with optional text",
            category = UriShortcutCategory.CONNECT,
            targetUri = "sms:",
            keywords = listOf("sms", "text", "message", "number"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "phone",
                        label = "Phone Number",
                        placeholder = "e.g. 09171234567",
                        required = true,
                        inputKind = TemplateInputKind.PHONE
                    ),
                    UriTemplateField(
                        key = "body",
                        label = "Message (Optional)",
                        placeholder = "e.g. On my way!",
                        required = false,
                        inputKind = TemplateInputKind.TEXT
                    )
                ),
                buildUri = { values ->
                    val cleaned = sanitizeDialNumber(values["phone"].orEmpty())
                    val body = values["body"].orEmpty().trim()
                    if (body.isEmpty()) "sms:$cleaned" else "sms:$cleaned?body=${encodeQueryValue(body)}"
                }
            )
        ),
        DeepLinkPickerItem(
            id = "tpl:email",
            label = "Send Email",
            subtitle = "Pre-fill recipient & optional subject",
            category = UriShortcutCategory.CONNECT,
            targetUri = "mailto:",
            keywords = listOf("mail", "email", "compose", "gmail", "mailto"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "email",
                        label = "Email Address",
                        placeholder = "e.g. hello@example.com",
                        required = true,
                        inputKind = TemplateInputKind.EMAIL
                    ),
                    UriTemplateField(
                        key = "subject",
                        label = "Subject (Optional)",
                        placeholder = "e.g. Quick update",
                        required = false,
                        inputKind = TemplateInputKind.TEXT
                    )
                ),
                buildUri = { values ->
                    val addr = values["email"].orEmpty().trim()
                    val subject = values["subject"].orEmpty().trim()
                    if (subject.isEmpty()) "mailto:$addr" else "mailto:$addr?subject=${encodeQueryValue(subject)}"
                }
            )
        ),
        DeepLinkPickerItem(
            id = "tpl:whatsapp",
            label = "WhatsApp Chat",
            subtitle = "Direct chat with optional message",
            category = UriShortcutCategory.CONNECT,
            targetUri = "whatsapp://send",
            keywords = listOf("wa", "whatsapp", "chat", "message", "ph"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "phone",
                        label = "Number (Country Code)",
                        placeholder = "e.g. 639171234567",
                        required = true,
                        inputKind = TemplateInputKind.PHONE
                    ),
                    UriTemplateField(
                        key = "text",
                        label = "Message (Optional)",
                        placeholder = "e.g. Hello!",
                        required = false,
                        inputKind = TemplateInputKind.TEXT
                    )
                ),
                buildUri = { values ->
                    val phone = sanitizeWhatsappNumber(values["phone"].orEmpty())
                    val text = values["text"].orEmpty().trim()
                    if (text.isEmpty()) {
                        "whatsapp://send?phone=$phone"
                    } else {
                        "whatsapp://send?phone=$phone&text=${encodeQueryValue(text)}"
                    }
                }
            )
        ),
        DeepLinkPickerItem(
            id = "tpl:telegram",
            label = "Telegram Chat",
            subtitle = "Open chat by @username",
            category = UriShortcutCategory.CONNECT,
            targetUri = "tg://resolve",
            keywords = listOf("tg", "telegram", "dm", "chat", "username"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "username",
                        label = "Telegram Username",
                        placeholder = "e.g. @username",
                        required = true,
                        inputKind = TemplateInputKind.TEXT
                    )
                ),
                buildUri = { values ->
                    val user = values["username"].orEmpty().trim().removePrefix("@")
                    "tg://resolve?domain=${encodeQueryValue(user)}"
                }
            )
        ),

        // Maps — Navigation & Nearby Basics
        DeepLinkPickerItem(
            id = "tpl:maps_nav",
            label = "Navigate (Drive)",
            subtitle = "Start Google Maps driving route",
            category = UriShortcutCategory.MAPS,
            targetUri = "google.navigation:",
            keywords = listOf("maps", "drive", "home", "work", "directions", "navigation", "gps"),
            templateSpec = UriTemplateSpec(
                fields = listOf(
                    UriTemplateField(
                        key = "place",
                        label = "Address or Lat,Lng",
                        placeholder = "e.g. Makati CBD or 14.55,121.02",
                        required = true,
                        inputKind = TemplateInputKind.TEXT
                    )
                ),
                buildUri = { values ->
                    "google.navigation:q=${encodeQueryValue(values["place"].orEmpty().trim())}&mode=d"
                }
            )
        ),
        DeepLinkPickerItem(
            id = "geo:gas",
            label = "Nearby Gas",
            subtitle = "Find gas stations nearby",
            category = UriShortcutCategory.MAPS,
            targetUri = "geo:0,0?q=gas+station",
            keywords = listOf("fuel", "gas", "maps", "station", "nearby")
        ),
        DeepLinkPickerItem(
            id = "geo:atm",
            label = "Nearby ATM",
            subtitle = "Find ATMs near you",
            category = UriShortcutCategory.MAPS,
            targetUri = "geo:0,0?q=ATM",
            keywords = listOf("bank", "cash", "atm", "maps", "nearby")
        ),
        DeepLinkPickerItem(
            id = "geo:pharmacy",
            label = "Nearby Pharmacy",
            subtitle = "Find pharmacies near you",
            category = UriShortcutCategory.MAPS,
            targetUri = "geo:0,0?q=pharmacy",
            keywords = listOf("drugstore", "medicine", "mercury", "watsons", "maps", "nearby")
        ),
        DeepLinkPickerItem(
            id = "geo:coffee",
            label = "Nearby Coffee",
            subtitle = "Find coffee shops near you",
            category = UriShortcutCategory.MAPS,
            targetUri = "geo:0,0?q=coffee",
            keywords = listOf("cafe", "food", "drinks", "maps", "nearby")
        )
    )

    private val byRouteKey: Map<String, AetherUriShortcut> = buildMap {
        shortcuts.forEach { shortcut ->
            shortcut.allKeys.forEach { key ->
                put(key.lowercase(Locale.US), shortcut)
            }
        }
    }

    val allKnownKeys: Set<String> = byRouteKey.keys

    val pickerItems: List<DeepLinkPickerItem> = buildList {
        shortcuts
            .filter { it.showInPicker }
            .forEach { shortcut ->
                add(
                    DeepLinkPickerItem(
                        id = "aether:${shortcut.routeKey}",
                        label = shortcut.label,
                        subtitle = shortcut.subtitle,
                        category = shortcut.category,
                        targetUri = shortcut.uri,
                        keywords = shortcut.keywords,
                        templateSpec = shortcut.templateSpec
                    )
                )
            }
        addAll(directPickerItems)
    }

    fun encodeQueryValue(raw: String): String =
        runCatching { URLEncoder.encode(raw, "UTF-8").replace("+", "%20") }
            .getOrDefault(raw.replace(" ", "%20"))

    fun decodeQueryValue(encoded: String): String =
        runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)

    fun extractQueryParam(query: String?, key: String): String? {
        if (query.isNullOrBlank()) return null
        val target = key.lowercase(Locale.US)
        return query.split('&')
            .firstNotNullOfOrNull { pair ->
                val eq = pair.indexOf('=')
                if (eq <= 0) return@firstNotNullOfOrNull null
                val k = pair.substring(0, eq).trim().lowercase(Locale.US)
                if (k == target) {
                    decodeQueryValue(pair.substring(eq + 1)).trim().takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            }
    }

    private fun sanitizeDialNumber(raw: String): String =
        raw.trim().filter { it.isDigit() || it == '+' || it == '*' || it == '#' }

    private fun sanitizeWhatsappNumber(raw: String): String {
        val digits = raw.trim().filter { it.isDigit() }
        return if (digits.startsWith("0") && digits.length == 11) {
            "63${digits.substring(1)}"
        } else {
            digits
        }
    }

    fun parseAetherRoute(rawUri: String): ParsedAetherRoute? {
        val trimmed = rawUri.trim()
        if (!trimmed.lowercase(Locale.US).startsWith("aether://")) return null
        val afterScheme = trimmed.substring("aether://".length)
        val withoutFragment = afterScheme.substringBefore('#')
        val queryIdx = withoutFragment.indexOf('?')
        val query = if (queryIdx >= 0) {
            withoutFragment.substring(queryIdx + 1).takeIf { it.isNotBlank() }
        } else {
            null
        }
        val authorityAndPath = if (queryIdx >= 0) {
            withoutFragment.substring(0, queryIdx)
        } else {
            withoutFragment
        }
        val slashIdx = authorityAndPath.indexOf('/')
        val host = (if (slashIdx >= 0) authorityAndPath.substring(0, slashIdx) else authorityAndPath)
            .trim()
            .lowercase(Locale.US)
        if (host.isEmpty() || host.any { it.isWhitespace() }) return null
        val path = if (slashIdx >= 0) {
            authorityAndPath
                .substring(slashIdx + 1)
                .split('/')
                .filter { it.isNotBlank() }
                .joinToString("/")
                .lowercase(Locale.US)
        } else {
            ""
        }
        return ParsedAetherRoute(host = host, path = path, query = query)
    }

    fun findShortcut(rawUri: String): AetherUriShortcut? {
        val parsed = parseAetherRoute(rawUri) ?: return null
        return byRouteKey[parsed.routeKey] ?: byRouteKey[parsed.host]
    }

    fun resolveLegacyLaunchMode(rawUri: String): String? {
        val parsed = parseAetherRoute(rawUri) ?: return null
        // Exact routeKey lookup only so sub-paths (e.g. aether://calendar/new) don't get hijacked
        return byRouteKey[parsed.routeKey]?.takeIf { parsed.path.isEmpty() }?.legacyLaunchMode
    }

    fun resolveDisplayLabel(rawUri: String): String {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) return "Deep Link"
        val parsedAether = parseAetherRoute(trimmed)
        if (parsedAether != null) {
            val shortcut = findShortcut(trimmed)
            val query = extractQueryParam(parsedAether.query, "q")
            if (shortcut != null) {
                return if (!query.isNullOrBlank() && shortcut.routeKey.endsWith("/search")) {
                    val prefix = when (shortcut.routeKey) {
                        "youtube/search" -> "YT Search"
                        "shopee/search" -> "Shopee Search"
                        "lazada/search" -> "Lazada Search"
                        else -> shortcut.label
                    }
                    "$prefix · $query"
                } else {
                    shortcut.label
                }
            }
            return parsedAether.routeKey
        }

        val colonIdx = trimmed.indexOf(':')
        if (colonIdx <= 0) return trimmed
        val scheme = trimmed.substring(0, colonIdx).lowercase(Locale.US)
        val afterColon = trimmed.substring(colonIdx + 1)
        val queryPart = afterColon.substringAfter('?', "").takeIf { it.isNotBlank() }

        return when (scheme) {
            "tel" -> {
                val num = afterColon.substringBefore('?').trim()
                if (num.isEmpty()) "Dialer" else "Call · $num"
            }
            "sms", "smsto" -> {
                val num = afterColon.substringBefore('?').trim()
                if (num.isEmpty()) "Messages" else "SMS · $num"
            }
            "mailto" -> {
                val addr = afterColon.substringBefore('?').trim()
                if (addr.isEmpty()) "Email" else "Mail · $addr"
            }
            "google.navigation" -> {
                val dest = extractQueryParam(afterColon, "q")
                if (dest.isNullOrBlank()) "Navigate" else "Drive · $dest"
            }
            "geo" -> {
                when (val q = extractQueryParam(queryPart, "q")?.lowercase(Locale.US)) {
                    "gas station" -> "Nearby Gas"
                    "atm" -> "Nearby ATM"
                    "pharmacy" -> "Nearby Pharmacy"
                    "coffee" -> "Nearby Coffee"
                    null -> "Map Pin"
                    else -> "Map · ${extractQueryParam(queryPart, "q")}"
                }
            }
            "whatsapp" -> {
                val phone = extractQueryParam(queryPart, "phone")
                if (phone.isNullOrBlank()) "WhatsApp" else "WA · +$phone"
            }
            "tg" -> {
                val user = extractQueryParam(queryPart, "domain")
                if (user.isNullOrBlank()) "Telegram" else "TG · @$user"
            }
            "http", "https" -> {
                val cleanHost = afterColon
                    .removePrefix("//")
                    .substringBefore('/')
                    .substringBefore('?')
                    .removePrefix("www.")
                    .trim()
                val pathHint = afterColon
                    .removePrefix("//")
                    .substringAfter('/', "")
                    .substringBefore('?')
                    .substringBefore('#')
                    .trim('/')
                when {
                    cleanHost.isEmpty() -> trimmed
                    pathHint.isEmpty() -> cleanHost
                    pathHint.length <= 18 -> "$cleanHost/$pathHint"
                    else -> "$cleanHost/…"
                }
            }
            else -> {
                val target = afterColon.removePrefix("//").substringBefore('?').trim('/')
                if (target.isEmpty()) scheme else "$scheme://$target"
            }
        }
    }
}
