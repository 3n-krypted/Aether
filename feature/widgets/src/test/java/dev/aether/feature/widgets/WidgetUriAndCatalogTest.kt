package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.AetherUriCatalog
import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.engine.UriValidationResult
import dev.aether.feature.widgets.engine.WidgetUriPolicy
import dev.aether.feature.widgets.model.WidgetTapOverride
import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.WidgetPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetUriAndCatalogTest {

    @Test
    fun policy_allowsSafeSchemesAndThirdPartyDeepLinks() {
        val allowed = listOf(
            "aether://clock",
            "aether://clock/",
            "aether://calendar?day=1",
            "aether://youtube/search?q=lofi%20beats",
            "https://www.facebook.com/marketplace",
            "http://example.com",
            "fb://marketplace",
            "whatsapp://send?phone=639171234567&text=Hello%20world",
            "tg://resolve?domain=telegram",
            "google.navigation:q=Makati%20CBD&mode=d",
            "mailto:hello@example.com?subject=Hi",
            "tel:+639171234567",
            "sms:+639171234567?body=On%20my%20way",
            "geo:0,0?q=ATM"
        )
        allowed.forEach { uri ->
            val res = WidgetUriPolicy.validate(uri)
            assertTrue("Expected allowed for '$uri' but got $res", res.isAllowed)
        }
    }

    @Test
    fun policy_blocksDangerousSchemesAndRejectsMalformedUris() {
        val blocked = listOf(
            "file:///sdcard/secret.txt",
            "content://media/external/images/media/1",
            "javascript:alert(1)",
            "data:text/html,<h1>hi</h1>",
            "intent://scan/#Intent;scheme=zxing;end",
            "blob:https://example.com/123",
            "about:blank",
            "vbscript:msgbox(1)"
        )
        blocked.forEach { uri ->
            val res = WidgetUriPolicy.validate(uri)
            assertTrue("Expected Blocked for '$uri' but got $res", res is UriValidationResult.Blocked)
            assertFalse(WidgetUriPolicy.isAllowedForLaunch(uri))
        }

        val bareDomain = WidgetUriPolicy.validate("facebook.com/marketplace")
        assertTrue(bareDomain is UriValidationResult.Invalid)
        assertTrue((bareDomain as UriValidationResult.Invalid).message.contains("https://"))

        assertTrue(WidgetUriPolicy.validate("   ", allowBlank = false) is UriValidationResult.Invalid)
        assertTrue(WidgetUriPolicy.validate("   ", allowBlank = true).isAllowed)
        assertTrue(WidgetUriPolicy.validate("https://") is UriValidationResult.Invalid)
        assertTrue(WidgetUriPolicy.validate("aether://") is UriValidationResult.Invalid)
        assertTrue(WidgetUriPolicy.validate("https://example.com\nfoo") is UriValidationResult.Invalid)
    }

    @Test
    fun policy_warnsOnUnknownAetherShortcutButAllowsFallback() {
        val res = WidgetUriPolicy.validate("aether://nonexistent/tab")
        assertTrue(res is UriValidationResult.Valid)
        assertNotNull((res as UriValidationResult.Valid).warning)

        val (primary, fallback) = WidgetUriPolicy.validatePair(
            "fb://marketplace",
            "file:///etc/hosts"
        )
        assertTrue(primary.isAllowed)
        assertTrue(fallback is UriValidationResult.Blocked)
    }

    @Test
    fun catalog_preservesAllLegacyAndAddsVerifiedBasicDeepLinks() {
        val expectedKeys = setOf(
            // 34 legacy hosts
            "aether", "battery", "bluetooth", "books", "calculator", "calendar",
            "camera", "clock", "compass", "contacts", "data", "drive", "files",
            "fit", "gemini", "gmail", "home", "maps", "media", "modes", "music",
            "notes", "photos", "recorder", "search", "sound", "tasks", "timer",
            "translate", "vpn", "wallet", "weather", "wellbeing", "wifi",
            // 13 earlier device-verified routes
            "chatgpt", "drive/scan", "drive/search", "drive/storage",
            "fb/marketplace", "fb/notifications", "fb/watch", "ig/dm",
            "lazada/cart", "messenger", "shopee/receive",
            "youtube/shorts", "youtube/subs",
            // 10 new device-verified basic routes
            "alarm/new", "calendar/new", "camera/video", "lazada/search",
            "qr", "shopee/purchases", "shopee/search", "volume",
            "youtube/search", "youtube/watchlater"
        )
        assertEquals(expectedKeys, AetherUriCatalog.allKnownKeys)
        expectedKeys.forEach { key ->
            assertNotNull("Missing shortcut for $key", AetherUriCatalog.findShortcut("aether://$key"))
        }

        // Hidden legacy routes still resolve cleanly
        assertEquals(
            AetherUriCatalog.MODE_CLOCK,
            AetherUriCatalog.resolveLegacyLaunchMode("aether://clock/")
        )
        assertEquals(
            AetherUriCatalog.MODE_CALENDAR,
            AetherUriCatalog.resolveLegacyLaunchMode("aether://calendar?day=29")
        )
        assertEquals(
            AetherUriCatalog.MODE_MEDIA,
            AetherUriCatalog.resolveLegacyLaunchMode("aether://music/")
        )
        assertNull(
            "Sub-paths must not be hijacked by root legacy mode",
            AetherUriCatalog.resolveLegacyLaunchMode("aether://calendar/new")
        )
        assertEquals("Google Drive", AetherUriCatalog.resolveDisplayLabel("aether://files"))

        // Picker hides bare app opens and Settings clutter
        val pickerIds = AetherUriCatalog.pickerItems.map { it.id }.toSet()
        assertFalse(pickerIds.contains("aether:gmail"))
        assertFalse(pickerIds.contains("aether:drive"))
        assertFalse(pickerIds.contains("aether:bluetooth"))
        assertFalse(pickerIds.contains("aether:vpn"))
        assertFalse(pickerIds.contains("aether:battery"))
        assertTrue(pickerIds.contains("aether:volume"))
        assertTrue(pickerIds.contains("aether:qr"))
        assertTrue(pickerIds.contains("aether:fb/marketplace"))
        assertTrue(pickerIds.contains("tpl:call"))
        assertTrue(pickerIds.contains("tpl:whatsapp"))
    }

    @Test
    fun catalog_templatesBuildValidEncodedUrisAndDisplayLabels() {
        AetherUriCatalog.pickerItems.forEach { item ->
            val uri = if (item.templateSpec != null) {
                val sampleValues = item.templateSpec.fields.associate { field ->
                    field.key to when (field.key) {
                        "phone" -> "0917 123-4567"
                        "email" -> "hello@example.com"
                        "username" -> "@aether_app"
                        "place" -> "Makati CBD & BGC"
                        else -> "wireless mouse"
                    }
                }
                item.templateSpec.buildUri(sampleValues)
            } else {
                item.targetUri
            }
            val check = WidgetUriPolicy.validate(uri, allowBlank = false)
            assertTrue("Expected valid URI for picker item '${item.id}' -> '$uri' ($check)", check.isAllowed)
        }

        // Check PH WhatsApp sanitization (09xx -> 639xx)
        val wa = AetherUriCatalog.pickerItems.first { it.id == "tpl:whatsapp" }
        val waUri = wa.templateSpec!!.buildUri(mapOf("phone" to "0917-123-4567", "text" to "On my way!"))
        assertEquals("whatsapp://send?phone=639171234567&text=On%20my%20way%21", waUri)

        // Check query extraction & friendly labels
        assertEquals("lofi beats", AetherUriCatalog.extractQueryParam("q=lofi+beats&foo=bar", "q"))
        assertEquals("YT Search · lofi beats", AetherUriCatalog.resolveDisplayLabel("aether://youtube/search?q=lofi%20beats"))
        assertEquals("Shopee Search · usb hub", AetherUriCatalog.resolveDisplayLabel("aether://shopee/search?q=usb%20hub"))
        assertEquals("Lazada Search · mouse", AetherUriCatalog.resolveDisplayLabel("aether://lazada/search?q=mouse"))
        assertEquals("Call · 09171234567", AetherUriCatalog.resolveDisplayLabel("tel:09171234567"))
        assertEquals("SMS · 09171234567", AetherUriCatalog.resolveDisplayLabel("sms:09171234567?body=Hi"))
        assertEquals("Mail · hi@a.com", AetherUriCatalog.resolveDisplayLabel("mailto:hi@a.com?subject=Test"))
        assertEquals("Drive · Makati CBD", AetherUriCatalog.resolveDisplayLabel("google.navigation:q=Makati%20CBD&mode=d"))
        assertEquals("WA · +639171234567", AetherUriCatalog.resolveDisplayLabel("whatsapp://send?phone=639171234567"))
        assertEquals("TG · @aether", AetherUriCatalog.resolveDisplayLabel("tg://resolve?domain=aether"))
        assertEquals("Nearby ATM", AetherUriCatalog.resolveDisplayLabel("geo:0,0?q=ATM"))
        assertEquals("Deep Link", WidgetTapOverride.CUSTOM_URI.label)
    }

    @Test
    fun quickStyleBaker_mapsNonCoreAndClearNullDefaultTapAction() {
        assertEquals(
            WidgetTapOverride.CLOCK,
            QuickStyleBaker.touchActionToTapOverride(OpenUriAction("aether://clock"))
        )
        assertEquals(
            WidgetTapOverride.CUSTOM_URI,
            QuickStyleBaker.touchActionToTapOverride(OpenUriAction("aether://fb/marketplace"))
        )
        assertEquals(
            WidgetTapOverride.CUSTOM_URI,
            QuickStyleBaker.touchActionToTapOverride(
                OpenUriAction("aether://clock", fallbackUri = "https://time.is")
            )
        )
        val base = WidgetPreset(
            id = "test",
            name = "Test",
            canvas = CanvasSpec(width = 200f, height = 100f),
            defaultTapAction = OpenUriAction("aether://fb/marketplace")
        )
        val cleared = QuickStyleBaker.applyDefaultTapAction(base, null)
        assertNull(cleared.defaultTapAction)
        assertEquals(WidgetTapOverride.PRESET, QuickStyleBaker.touchActionToTapOverride(cleared.defaultTapAction))
    }

    @Test
    fun presetSchema_normalizesFallbackUriAliasesAndPreservesLegacyJson() {
        val legacyJson = """
            {
              "schemaVersion": 2,
              "id": "uri-legacy",
              "name": "Legacy URI",
              "canvas": { "width": 200, "height": 100 },
              "defaultTapAction": { "type": "open_uri", "url": "aether://weather" },
              "layers": []
            }
        """.trimIndent()
        val legacyPreset = PresetJson.decode(legacyJson)
        val legacyAction = legacyPreset.defaultTapAction as OpenUriAction
        assertEquals("aether://weather", legacyAction.uri)
        assertNull(legacyAction.fallbackUri)

        val aliasJson = """
            {
              "schemaVersion": 2,
              "id": "uri-fallback",
              "name": "Fallback URI",
              "canvas": { "width": 200, "height": 100 },
              "defaultTapAction": {
                "type": "open_link",
                "link": "fb://marketplace",
                "fallback_url": "https://www.facebook.com/marketplace"
              },
              "layers": []
            }
        """.trimIndent()
        val aliasPreset = PresetJson.decode(aliasJson)
        val aliasAction = aliasPreset.defaultTapAction as OpenUriAction
        assertEquals("fb://marketplace", aliasAction.uri)
        assertEquals("https://www.facebook.com/marketplace", aliasAction.fallbackUri)
    }
}
