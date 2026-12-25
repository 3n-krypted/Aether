package dev.aether.feature.widgets

import android.graphics.Color
import dev.aether.feature.widgets.engine.QuickStyleBaker
import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import dev.aether.feature.widgets.engine.WidgetStyleApplier
import dev.aether.feature.widgets.model.WidgetAnchor
import dev.aether.feature.widgets.model.WidgetFontPreset
import dev.aether.feature.widgets.model.WidgetStyleOverride
import dev.aether.feature.widgets.model.WidgetSurfacePreset
import dev.aether.feature.widgets.model.WidgetTapOverride
import dev.aether.feature.widgets.model.WidgetTextCasePreset
import dev.aether.feature.widgets.provider.WidgetLaunchActivity
import dev.aether.feature.widgets.schema.CanvasSpec
import dev.aether.feature.widgets.schema.LaunchAppAction
import dev.aether.feature.widgets.schema.MediaPlayPauseAction
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.RefreshAction
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.TouchZone
import dev.aether.feature.widgets.schema.WidgetPreset
import dev.aether.feature.widgets.ui.WidgetBuilderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WidgetStudioMigrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun migrateLegacyOverride_transfersVisualsLayoutClockTapSecondaryDimAndZones() {
        val bundleDir = tempFolder.newFolder("migrate_bundle")
        val preset = WidgetPreset(
            id = "p_legacy",
            name = "Legacy Clock",
            canvas = CanvasSpec(width = 200f, height = 100f, cornerRadius = 24f, backgroundColor = "#00000000"),
            layers = listOf(
                TextLayer(x = 20f, y = 20f, width = 80f, height = 30f, text = "{{time:HH:mm}}", color = "#FFFFFFFF", alpha = 1f),
                TextLayer(x = 20f, y = 55f, width = 80f, height = 20f, text = "{{date}}", color = "#FFA0A0A0", alpha = 1f),
                ShapeLayer(shape = "circle", x = 130f, y = 25f, width = 40f, height = 40f, fillColor = "#FF6A2B")
            ),
            touchZones = listOf(
                TouchZone(id = "tz_play", x = 130f, y = 25f, width = 40f, height = 40f, action = MediaPlayPauseAction)
            )
        )
        val override = WidgetStyleOverride(
            surfacePreset = WidgetSurfacePreset.AMOLED,
            accentHex = "#30D158",
            secondaryTextDim = 0.5f,
            use12HourClock = true,
            contentScale = 1.25f,
            anchor = WidgetAnchor.CENTER,
            offsetX = 0.1f,
            offsetY = -0.1f,
            tapOverride = WidgetTapOverride.CUSTOM_APP,
            customTapPackage = "com.spotify.music",
            customTapLabel = "Spotify"
        )

        val res = QuickStyleBaker.migrateLegacyOverrideToPreset(
            preset = preset,
            override = override,
            bundleDir = bundleDir,
            targetAspect = 2f,
            stageCustomFont = false
        )
        val migrated = res.preset
        assertTrue(res.remainingOverride.isDefault())
        assertEquals("12h", migrated.clockFormat)
        assertEquals(LaunchAppAction("com.spotify.music"), migrated.defaultTapAction)

        val title = migrated.layers[0] as TextLayer
        val sub = migrated.layers[1] as TextLayer
        val dot = migrated.layers[2] as ShapeLayer

        // Secondary text alpha dimmed by 0.5x; primary untouched
        assertEquals(1f, title.alpha, 0.001f)
        assertEquals(0.5f, sub.alpha, 0.001f)

        // Accent color baked into saturated shape
        assertEquals("#30D158", dot.fillColor)

        // Content scaled by 1.25 around canvas center (100, 50) + shifted (+20, -10)
        // Dot base x=130,y=25,w=40,h=40 -> scaled x=100+30*1.25=137.5, y=50-25*1.25=18.75, w=50, h=50 -> shifted x=157.5, y=8.75
        assertEquals(157.5f, dot.x, 0.5f)
        assertEquals(8.75f, dot.y, 0.5f)
        assertEquals(50f, dot.width, 0.5f)
        assertEquals(50f, dot.height, 0.5f)

        // Linked touch zone moved identically to the shape
        val tz = migrated.touchZones.single()
        assertEquals(dot.x, tz.x, 0.5f)
        assertEquals(dot.y, tz.y, 0.5f)
        assertEquals(dot.width, tz.width, 0.5f)
        assertEquals(dot.height, tz.height, 0.5f)
    }

    @Test
    fun migrateLegacyOverride_keepsOuterBackdropAndBorderPinnedOnFramedCard() {
        val bundleDir = tempFolder.newFolder("framed_migrate")
        val preset = WidgetPreset(
            id = "p_framed",
            name = "Framed",
            canvas = CanvasSpec(width = 200f, height = 100f, cornerRadius = 24f, backgroundColor = "#FF141416"),
            layers = listOf(
                ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f, fillColor = "#FF141416"),
                TextLayer(x = 50f, y = 30f, width = 100f, height = 40f, text = "Deck", color = "#FFFFFFFF"),
                ShapeLayer(shape = "rect", x = 1f, y = 1f, width = 198f, height = 98f, strokeColor = "#55FFFFFF", strokeWidth = 2f)
            )
        )
        val override = WidgetStyleOverride(
            contentScale = 0.8f,
            offsetX = 0.05f,
            offsetY = 0f,
            use12HourClock = false,
            tapOverride = WidgetTapOverride.CLOCK
        )

        val migrated = QuickStyleBaker.migrateLegacyOverrideToPreset(
            preset = preset,
            override = override,
            bundleDir = bundleDir,
            targetAspect = 2f,
            stageCustomFont = false
        ).preset

        assertEquals("24h", migrated.clockFormat)
        assertEquals(OpenUriAction(QuickStyleBaker.URI_LAUNCH_CLOCK), migrated.defaultTapAction)

        // Outer backdrop & outer border remain pinned to the canvas
        val backdrop = migrated.layers[0] as ShapeLayer
        assertEquals(0f, backdrop.x, 0.001f)
        assertEquals(0f, backdrop.y, 0.001f)
        assertEquals(200f, backdrop.width, 0.001f)
        assertEquals(100f, backdrop.height, 0.001f)

        val border = migrated.layers[2] as ShapeLayer
        assertEquals(1f, border.x, 0.001f)
        assertEquals(1f, border.y, 0.001f)
        assertEquals(198f, border.width, 0.001f)
        assertEquals(98f, border.height, 0.001f)

        // Inner text layer scaled to 0.8x (width 80, height 32) and shifted +10 on x
        val text = migrated.layers[1] as TextLayer
        assertEquals(70f, text.x, 0.5f)
        assertEquals(34f, text.y, 0.5f)
        assertEquals(80f, text.width, 0.5f)
        assertEquals(32f, text.height, 0.5f)
    }

    @Test
    fun migrateLegacyOverride_stagesCustomFontAndTracksPaths() {
        val bundleDir = tempFolder.newFolder("font_migrate_bundle")
        val fontSrc = File(tempFolder.newFolder("src_font"), "Serif.ttf").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        }
        val preset = WidgetPreset(
            id = "p_f",
            name = "Serif Clock",
            layers = listOf(TextLayer(text = "12:00"))
        )
        val override = WidgetStyleOverride(
            fontPreset = WidgetFontPreset.CUSTOM,
            customFontPath = fontSrc.absolutePath,
            customFontName = "Serif",
            tapOverride = WidgetTapOverride.MUSIC
        )

        val res = QuickStyleBaker.migrateLegacyOverrideToPreset(
            preset = preset,
            override = override,
            bundleDir = bundleDir,
            stageCustomFont = true
        )
        assertTrue(res.bakedCustomFont)
        assertNotNull(res.stagedFontRelPath)
        assertNotNull(res.stagedFontFinalRelPath)
        assertEquals(res.stagedFontRelPath, (res.preset.layers[0] as TextLayer).font)
        assertEquals(OpenMediaAppAction, res.preset.defaultTapAction)
        assertTrue(File(bundleDir, res.stagedFontRelPath!!).exists())

        QuickStyleBaker.deleteStagedFont(bundleDir, res.stagedFontRelPath!!)
        assertFalse(File(bundleDir, res.stagedFontRelPath!!).exists())
    }

    @Test
    fun directWidgetStyleHelpers_areSingleStepUndoable_andNonCompounding() {
        val initial = WidgetPreset(
            id = "p_direct",
            name = "Direct",
            canvas = CanvasSpec(width = 200f, height = 100f, cornerRadius = 24f, backgroundColor = "#FF141416"),
            layers = listOf(
                ShapeLayer(shape = "bar", x = 10f, y = 70f, width = 180f, height = 8f, fillColor = "#FF6A2B", progressToken = "{{battery_pct}}"),
                TextLayer(x = 10f, y = 10f, width = 120f, height = 30f, text = "Hello", color = "#FFFFFFFF", fontWeight = "bold")
            )
        )
        val state = WidgetBuilderState(initial)

        // 1) Surface preset matches WidgetStyleApplier and reverts in 1 undo step
        val amoled = QuickStyleBaker.applySurfacePreset(state.preset, WidgetSurfacePreset.AMOLED)
        state.replacePresetUndoable(amoled)
        assertEquals(WidgetSurfacePreset.AMOLED, QuickStyleBaker.detectSurfacePreset(state.preset))
        assertEquals("#000000", state.preset.canvas.backgroundColor)
        state.undo()
        assertEquals("#FF141416", state.preset.canvas.backgroundColor)

        // 2) Background opacity slider applied against drag baseline never compounds
        val dragBase = state.preset
        val at50 = QuickStyleBaker.applyBackgroundOpacity(dragBase, 0.5f)
        val backTo100 = QuickStyleBaker.applyBackgroundOpacity(dragBase, 1.0f)
        assertEquals(0.5f, QuickStyleBaker.detectBackgroundOpacity(at50), 0.01f)
        assertEquals(1.0f, QuickStyleBaker.detectBackgroundOpacity(backTo100), 0.01f)
        assertEquals("#141416", backTo100.canvas.backgroundColor)

        // 3) Corner radius + card border inset + delete
        val rounded = QuickStyleBaker.applyCornerRadius(state.preset, 32f)
        val bordered = QuickStyleBaker.applyCardBorder(rounded, 2f, "#E5B567", 0.5f)
        val borderInfo = QuickStyleBaker.detectOuterBorder(bordered)
        assertNotNull(borderInfo)
        assertEquals(2f, borderInfo!!.strokeWidth, 0.01f)
        assertEquals("#E5B567", borderInfo.colorHex)
        val borderLayer = bordered.layers.last() as ShapeLayer
        assertEquals(1f, borderLayer.x, 0.01f)
        assertEquals(31f, borderLayer.cornerRadius, 0.01f)
        val clearedBorder = QuickStyleBaker.applyCardBorder(bordered, 0f, null, 0f)
        assertNull(QuickStyleBaker.detectOuterBorder(clearedBorder))

        // 4) Global font, text case, accent, text color, and wallpaper palette (1 undo step)
        val matched = QuickStyleBaker.applyWallpaperPalette(
            preset = bordered,
            surfaceTintHex = "#161B22",
            accentHex = "#30D158",
            textColorHex = "#E1E0DC",
            borderColorHex = "#5AC8FA"
        )
        state.replacePresetUndoable(matched)
        assertEquals("#30D158", (state.preset.layers[0] as ShapeLayer).fillColor)
        assertEquals("#E1E0DC", (state.preset.layers[1] as TextLayer).color)
        assertEquals("#5AC8FA", QuickStyleBaker.detectOuterBorder(state.preset)?.colorHex)
        val expectedTint = WidgetStyleApplier.resolveEffectiveCanvasSurface(
            presetBgColor = Color.parseColor("#FF141416"),
            presetBgGradient = null,
            surfacePreset = WidgetSurfacePreset.DEFAULT,
            surfaceTint = Color.parseColor("#161B22"),
            bgOpacity = 1f
        )!!
        assertEquals(expectedTint.backgroundGradient, state.preset.canvas.backgroundGradient)

        state.undo()
        assertEquals("#FF141416", state.preset.canvas.backgroundColor)
        assertEquals("#FF6A2B", (state.preset.layers[0] as ShapeLayer).fillColor)

        val mono = QuickStyleBaker.applyGlobalFont(state.preset, WidgetFontPreset.MONO)
        assertEquals("mono-bold", (mono.layers[1] as TextLayer).fontWeight)
        val upper = QuickStyleBaker.applyGlobalTextCase(mono, WidgetTextCasePreset.UPPER)
        assertTrue((upper.layers[1] as TextLayer).uppercase)
    }

    @Test
    fun replaceFontPathInHistory_rewritesUndoRedoAndBaseline() {
        val stagedRel = "fonts/.staged_custom.ttf"
        val finalRel = "fonts/baked_custom.ttf"
        val p0 = WidgetPreset(id = "p_h", name = "H", layers = listOf(TextLayer(text = "A", font = stagedRel)))
        val p1 = p0.copy(layers = listOf(TextLayer(text = "B", font = stagedRel)))
        val state = WidgetBuilderState(p0)
        state.replacePresetUndoable(p1)
        assertEquals(setOf(stagedRel), state.collectReferencedFontsInHistory())
        state.replaceFontPathInHistory(stagedRel, finalRel)
        assertEquals(finalRel, (state.preset.layers[0] as TextLayer).font)
        assertEquals(setOf(finalRel), state.collectReferencedFontsInHistory())
        state.undo()
        assertEquals(finalRel, (state.preset.layers[0] as TextLayer).font)
    }

    @Test
    fun presetJson_roundTripsClockFormatAndDefaultTapAction_withBackwardCompatibility() {
        // Legacy JSON without new fields decodes identically with null defaults
        val legacyJson = """{"schemaVersion":2,"id":"old","name":"Old","canvas":{"width":200,"height":100},"layers":[{"type":"text","text":"Hi"}]}"""
        val legacy = PresetJson.decode(legacyJson)
        assertNull(legacy.clockFormat)
        assertNull(legacy.defaultTapAction)

        // New fields round-trip cleanly via prettySerializer
        val modern = legacy.copy(
            clockFormat = "12h",
            defaultTapAction = OpenUriAction(QuickStyleBaker.URI_LAUNCH_CALENDAR)
        )
        val encoded = PresetJson.prettySerializer.encodeToString(WidgetPreset.serializer(), modern)
        val decoded = PresetJson.decode(encoded)
        assertEquals("12h", decoded.clockFormat)
        assertEquals(OpenUriAction(QuickStyleBaker.URI_LAUNCH_CALENDAR), decoded.defaultTapAction)

        // Lenient repair handles clockFormat aliases and string shorthand defaultTapAction
        val lenientJson = """
            {
              "schemaVersion": 2,
              "id": "lenient",
              "name": "Lenient",
              "clockFormat": "24HR",
              "defaultTapAction": "refresh",
              "layers": [{"type": "text", "text": "Now"}]
            }
        """.trimIndent()
        val repaired = PresetJson.decodeWithRepair(lenientJson)
        assertEquals("24h", repaired.preset.clockFormat)
        assertEquals(RefreshAction, repaired.preset.defaultTapAction)

        // Invalid clockFormat/defaultTapAction gracefully drop to null without crashing
        val badFieldsJson = """
            {
              "schemaVersion": 2,
              "id": "bad",
              "name": "Bad",
              "clockFormat": "99h",
              "defaultTapAction": {"type": "unknown_action"},
              "layers": [{"type": "text", "text": "Safe"}]
            }
        """.trimIndent()
        val safe = PresetJson.decodeWithRepair(badFieldsJson)
        assertNull(safe.preset.clockFormat)
        assertNull(safe.preset.defaultTapAction)
        assertTrue(safe.repairedCount >= 2)
    }

    @Test
    fun remoteViewsDispatcher_tapPrecedenceAndAetherUriRouting() {
        val zoneOnlyPreset = WidgetPreset(
            id = "p_tz",
            name = "Zones",
            touchZones = listOf(TouchZone(id = "z1", width = 100f, height = 100f, action = RefreshAction))
        )
        val defaultTapPreset = zoneOnlyPreset.copy(
            defaultTapAction = OpenUriAction(QuickStyleBaker.URI_LAUNCH_CLOCK)
        )

        // 1) Legacy override wins over preset.defaultTapAction and touchZones
        assertEquals(
            RemoteViewsDispatcher.EffectiveTapSource.LEGACY_OVERRIDE,
            RemoteViewsDispatcher.resolveTapSource(
                WidgetStyleOverride(tapOverride = WidgetTapOverride.CALENDAR),
                defaultTapPreset
            )
        )

        // 2) Incomplete legacy CUSTOM_APP falls through to preset.defaultTapAction
        assertEquals(
            RemoteViewsDispatcher.EffectiveTapSource.PRESET_DEFAULT,
            RemoteViewsDispatcher.resolveTapSource(
                WidgetStyleOverride(tapOverride = WidgetTapOverride.CUSTOM_APP, customTapPackage = ""),
                defaultTapPreset
            )
        )

        // 3) Default override + preset.defaultTapAction -> PRESET_DEFAULT
        assertEquals(
            RemoteViewsDispatcher.EffectiveTapSource.PRESET_DEFAULT,
            RemoteViewsDispatcher.resolveTapSource(WidgetStyleOverride(), defaultTapPreset)
        )

        // 4) Default override + null defaultTapAction -> TOUCH_ZONES
        assertEquals(
            RemoteViewsDispatcher.EffectiveTapSource.TOUCH_ZONES,
            RemoteViewsDispatcher.resolveTapSource(WidgetStyleOverride(), zoneOnlyPreset)
        )

        // URI routing matches WidgetLaunchActivity modes
        assertEquals(WidgetLaunchActivity.MODE_CLOCK, RemoteViewsDispatcher.resolveLaunchModeForUri("aether://clock"))
        assertEquals(WidgetLaunchActivity.MODE_CALENDAR, RemoteViewsDispatcher.resolveLaunchModeForUri("AETHER://CALENDAR"))
        assertEquals(WidgetLaunchActivity.MODE_AETHER, RemoteViewsDispatcher.resolveLaunchModeForUri("aether://aether"))
        assertEquals(WidgetLaunchActivity.MODE_MEDIA, RemoteViewsDispatcher.resolveLaunchModeForUri("aether://music"))
        assertNull(RemoteViewsDispatcher.resolveLaunchModeForUri("https://example.com"))

        // 5) Blank LaunchAppAction / OpenUriAction / ToggleStateAction fall through to TOUCH_ZONES
        assertEquals(
            RemoteViewsDispatcher.EffectiveTapSource.TOUCH_ZONES,
            RemoteViewsDispatcher.resolveTapSource(
                WidgetStyleOverride(),
                zoneOnlyPreset.copy(defaultTapAction = LaunchAppAction(""))
            )
        )
        assertEquals(
            RemoteViewsDispatcher.EffectiveTapSource.TOUCH_ZONES,
            RemoteViewsDispatcher.resolveTapSource(
                WidgetStyleOverride(),
                zoneOnlyPreset.copy(defaultTapAction = OpenUriAction("   "))
            )
        )
        assertEquals(
            RemoteViewsDispatcher.EffectiveTapSource.TOUCH_ZONES,
            RemoteViewsDispatcher.resolveTapSource(
                WidgetStyleOverride(),
                zoneOnlyPreset.copy(defaultTapAction = dev.aether.feature.widgets.schema.ToggleStateAction(""))
            )
        )
    }

    @Test
    fun surfacePresets_glassAndFrosted_keepFullOpacityAndNeverStackOrStickRims() {
        val base = WidgetPreset(
            id = "p_surf",
            name = "Surface",
            canvas = CanvasSpec(width = 200f, height = 100f, cornerRadius = 24f, backgroundColor = "#FF141416"),
            layers = listOf(TextLayer(x = 10f, y = 10f, width = 80f, height = 24f, text = "Time", color = "#FFFFFFFF"))
        )

        val glass1 = QuickStyleBaker.applySurfacePreset(base, WidgetSurfacePreset.GLASS)
        assertEquals(WidgetSurfacePreset.GLASS, QuickStyleBaker.detectSurfacePreset(glass1))
        assertEquals(1.0f, QuickStyleBaker.detectBackgroundOpacity(glass1), 0.02f)
        assertNull("Auto-rim must not report as custom border", QuickStyleBaker.detectOuterBorder(glass1))
        assertEquals(2, glass1.layers.size)

        // Tapping Glass again must NOT collapse alpha
        val glass2 = QuickStyleBaker.applySurfacePreset(glass1, WidgetSurfacePreset.GLASS)
        assertEquals(glass1.canvas.backgroundGradient, glass2.canvas.backgroundGradient)
        assertEquals(1.0f, QuickStyleBaker.detectBackgroundOpacity(glass2), 0.02f)
        assertEquals(2, glass2.layers.size)

        // Glass -> AMOLED must be opaque #000000 (not 40% #66000000!)
        val amoled = QuickStyleBaker.applySurfacePreset(glass1, WidgetSurfacePreset.AMOLED)
        assertEquals(WidgetSurfacePreset.AMOLED, QuickStyleBaker.detectSurfacePreset(amoled))
        assertEquals("#000000", amoled.canvas.backgroundColor)
        assertEquals(1.0f, QuickStyleBaker.detectBackgroundOpacity(amoled), 0.02f)
        assertEquals(2, amoled.layers.size)

        // Frosted -> Glass -> Default removes auto-rim completely
        val frosted = QuickStyleBaker.applySurfacePreset(base, WidgetSurfacePreset.FROSTED)
        val glassAfterFrosted = QuickStyleBaker.applySurfacePreset(frosted, WidgetSurfacePreset.GLASS)
        assertEquals(2, glassAfterFrosted.layers.size)
        assertEquals("#42FFFFFF", (glassAfterFrosted.layers.last() as ShapeLayer).strokeColor)
        val backDefault = QuickStyleBaker.applySurfacePreset(glassAfterFrosted, WidgetSurfacePreset.DEFAULT)
        assertEquals(WidgetSurfacePreset.DEFAULT, QuickStyleBaker.detectSurfacePreset(backDefault))
        assertEquals("#141416", backDefault.canvas.backgroundColor)
        assertNull(backDefault.canvas.backgroundGradient)
        assertEquals("Auto-rim should be stripped on return to Default", 1, backDefault.layers.size)

        // Glass at 50% opacity is still recognized as Glass
        val glass50 = QuickStyleBaker.applyBackgroundOpacity(glass1, 0.5f)
        assertEquals(WidgetSurfacePreset.GLASS, QuickStyleBaker.detectSurfacePreset(glass50))
        assertEquals(0.5f, QuickStyleBaker.detectBackgroundOpacity(glass50), 0.03f)
        // Restoring Glass from 50% back to 100% restores exact original Glass gradient
        val glassRestored = QuickStyleBaker.applyBackgroundOpacity(glass50, 1.0f)
        assertEquals(glass1.canvas.backgroundGradient, glassRestored.canvas.backgroundGradient)

        // Explicit custom border survives surface switching
        val customBordered = QuickStyleBaker.applyCardBorder(base, 2f, "#E5B567", 0.8f)
        val borderedGlass = QuickStyleBaker.applySurfacePreset(customBordered, WidgetSurfacePreset.GLASS)
        val borderedDefault = QuickStyleBaker.applySurfacePreset(borderedGlass, WidgetSurfacePreset.DEFAULT)
        val kept = QuickStyleBaker.detectOuterBorder(borderedDefault)
        assertNotNull(kept)
        assertEquals(2f, kept!!.strokeWidth, 0.01f)
        assertEquals("#E5B567", kept.colorHex)

        // Tinted AMOLED / FROSTED / GLASS round-trip detection
        val tintedAmoled = QuickStyleBaker.applySurfaceTint(amoled, "#161B22")
        assertEquals(WidgetSurfacePreset.AMOLED, QuickStyleBaker.detectSurfacePreset(tintedAmoled))
        // Without candidate hexes, 8-bit 0.72x/0.35x AMOLED quantization is within +-1 channel;
        // with candidate swatches (as UnifiedWidgetStyleTab provides), it snaps back to exact #161B22.
        assertEquals("#161B22", QuickStyleBaker.detectSurfaceTint(tintedAmoled, listOf("#141416", "#161B22")))
        val estAmoledTint = Color.parseColor(QuickStyleBaker.detectSurfaceTint(tintedAmoled)!!)
        assertTrue(kotlin.math.abs(Color.red(estAmoledTint) - 0x16) <= 1)
        assertTrue(kotlin.math.abs(Color.green(estAmoledTint) - 0x1B) <= 1)
        assertTrue(kotlin.math.abs(Color.blue(estAmoledTint) - 0x22) <= 1)

        val tintedGlass = QuickStyleBaker.applySurfaceTint(glass1, "#161B22")
        assertEquals(WidgetSurfacePreset.GLASS, QuickStyleBaker.detectSurfacePreset(tintedGlass))
        assertEquals("#161B22", QuickStyleBaker.detectSurfaceTint(tintedGlass))

        val tintedFrosted = QuickStyleBaker.applySurfaceTint(frosted, "#161B22")
        assertEquals(WidgetSurfacePreset.FROSTED, QuickStyleBaker.detectSurfacePreset(tintedFrosted))
        assertEquals("#161B22", QuickStyleBaker.detectSurfaceTint(tintedFrosted))
    }

    @Test
    fun opacityHelpers_restoreFromZeroAndFifty_withoutCompounding() {
        // 1) Custom gradient saved at 50% restores to 100%
        val gradPreset = WidgetPreset(
            id = "p_g", name = "Grad",
            canvas = CanvasSpec(
                width = 200f, height = 100f, backgroundColor = "#00000000",
                backgroundGradient = dev.aether.feature.widgets.schema.GradientSpec(colors = listOf("#80141416", "#802A2A32"))
            )
        )
        val gradFull = QuickStyleBaker.applyBackgroundOpacity(gradPreset, 1.0f)
        assertEquals(1.0f, QuickStyleBaker.detectBackgroundOpacity(gradFull), 0.01f)
        assertEquals("#141416", gradFull.canvas.backgroundGradient!!.colors[0])
        assertEquals("#2A2A32", gradFull.canvas.backgroundGradient!!.colors[1])

        // 2) Solid non-black canvas dragged to 0% and released still restores to 100%
        val solidPreset = WidgetPreset(
            id = "p_s", name = "Solid",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#FF141416")
        )
        val solidZero = QuickStyleBaker.applyBackgroundOpacity(solidPreset, 0f)
        assertEquals("#00141416", solidZero.canvas.backgroundColor)
        val solidRestored = QuickStyleBaker.applyBackgroundOpacity(solidZero, 1.0f)
        assertEquals("#141416", solidRestored.canvas.backgroundColor)

        // 3) Pure floating transparent canvas stays transparent
        val floating = WidgetPreset(
            id = "p_fl", name = "Float",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#00000000")
        )
        assertEquals("#00000000", QuickStyleBaker.applyBackgroundOpacity(floating, 1.0f).canvas.backgroundColor)

        // 4) Transparent-canvas backdrop layer with translucent fillColor restores cleanly from 0% to 100%
        val backdropPreset = WidgetPreset(
            id = "p_bd", name = "Backdrop",
            canvas = CanvasSpec(width = 200f, height = 100f, backgroundColor = "#00000000"),
            layers = listOf(ShapeLayer(shape = "rect", x = 0f, y = 0f, width = 200f, height = 100f, fillColor = "#80141416", alpha = 1f))
        )
        val bdZero = QuickStyleBaker.applyBackgroundOpacity(backdropPreset, 0f)
        val bdFull = QuickStyleBaker.applyBackgroundOpacity(bdZero, 1.0f)
        assertEquals(1.0f, QuickStyleBaker.detectBackgroundOpacity(bdFull), 0.01f)
        assertEquals("#141416", (bdFull.layers[0] as ShapeLayer).fillColor)
        assertEquals(1.0f, (bdFull.layers[0] as ShapeLayer).alpha, 0.01f)

        // 5) Global text opacity scales reversibly from 50% back to 100%
        val textPreset = WidgetPreset(
            id = "p_tx", name = "Text",
            layers = listOf(
                TextLayer(text = "Main", color = "#FFFFFFFF", alpha = 1.0f),
                TextLayer(text = "Sub", color = "#FFFFFFFF", alpha = 0.5f),
                TextLayer(text = "Btn", color = "#FF111111", alpha = 1.0f)
            )
        )
        val text50 = QuickStyleBaker.applyGlobalTextOpacity(textPreset, 0.5f)
        assertEquals(0.5f, QuickStyleBaker.detectGlobalTextOpacity(text50), 0.01f)
        assertEquals(0.5f, (text50.layers[0] as TextLayer).alpha, 0.01f)
        assertEquals(0.25f, (text50.layers[1] as TextLayer).alpha, 0.01f)
        assertEquals(1.0f, (text50.layers[2] as TextLayer).alpha, 0.01f) // dark glyph protected

        val textRestored = QuickStyleBaker.applyGlobalTextOpacity(text50, 1.0f)
        assertEquals(1.0f, QuickStyleBaker.detectGlobalTextOpacity(textRestored), 0.01f)
        assertEquals(1.0f, (textRestored.layers[0] as TextLayer).alpha, 0.01f)
        assertEquals(0.5f, (textRestored.layers[1] as TextLayer).alpha, 0.01f)
    }

    @Test
    fun migrateLegacyOverride_appliesSecondaryTextDim_evenWithTextColorOverride_andDetectorsMatch() {
        val bundleDir = tempFolder.newFolder("dim_text_col")
        val preset = WidgetPreset(
            id = "p_dim", name = "Dim",
            layers = listOf(
                TextLayer(text = "Title", color = "#FFFFFFFF", alpha = 1f),
                TextLayer(text = "Sub", color = "#FFA0A0A0", alpha = 1f),
                ShapeLayer(shape = "bar", x = 0f, y = 40f, width = 100f, height = 8f, fillColor = "#30D158", progressToken = "{{battery_pct}}")
            )
        )
        val ov = WidgetStyleOverride(textColorHex = "#E1E0DC", secondaryTextDim = 0.5f, fontPreset = WidgetFontPreset.MONO)
        val migrated = QuickStyleBaker.migrateLegacyOverrideToPreset(preset, ov, bundleDir, stageCustomFont = false).preset
        val sub = migrated.layers[1] as TextLayer
        val expectedBaseFactor = WidgetStyleApplier.resolveTextStyle(
            baseFillColor = Color.parseColor("#FFA0A0A0"),
            hasFill = true,
            baseStrokeColor = null,
            hasStroke = false,
            layerAlpha = 1f,
            styleOverride = ov,
            accentOverride = null,
            textColorOverride = Color.parseColor("#E1E0DC")
        ).secondaryBaseAlphaFactor
        assertEquals(expectedBaseFactor * 0.5f, sub.alpha, 0.01f)

        // Detection helpers report true state on reopen
        assertEquals(WidgetFontPreset.MONO, QuickStyleBaker.detectGlobalFont(migrated))
        assertEquals("#30D158", QuickStyleBaker.detectDominantAccent(migrated))
        assertEquals("#E1E0DC", QuickStyleBaker.detectDominantTextColor(migrated))
    }
}
