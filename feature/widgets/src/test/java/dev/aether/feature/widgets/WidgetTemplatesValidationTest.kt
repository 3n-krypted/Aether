package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.FormulaEvaluator
import dev.aether.feature.widgets.engine.WidgetLiveProfileAnalyzer
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.RefreshWeatherAction
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.ToggleBluetoothAction
import dev.aether.feature.widgets.schema.ToggleDarkModeAction
import dev.aether.feature.widgets.schema.ToggleDataAction
import dev.aether.feature.widgets.schema.ToggleDndAction
import dev.aether.feature.widgets.schema.ToggleFlashlightAction
import dev.aether.feature.widgets.schema.ToggleWifiAction
import dev.aether.feature.widgets.schema.WidgetCanvasPreset
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetStarterTemplate
import dev.aether.feature.widgets.schema.WidgetTemplates
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTemplatesValidationTest {

    private fun collectTextLayers(layers: List<WidgetLayer>): List<TextLayer> =
        layers.flatMap { layer ->
            when (layer) {
                is TextLayer -> listOf(layer)
                is GroupLayer -> collectTextLayers(layer.children)
                else -> emptyList()
            }
        }

    @Test
    fun allStarterTemplates_roundTripCleanlyThroughPresetJsonAcrossAllSlots() {
        var count = 0
        for (template in WidgetStarterTemplate.entries) {
            for (slot in WidgetCanvasPreset.entries) {
                val preset = WidgetTemplates.buildPreset(template, slot, "")
                val encoded = PresetJson.prettySerializer.encodeToString(preset)
                val decoded = PresetJson.decode(encoded)
                assertEquals(2, decoded.schemaVersion)
                assertEquals(slot.width, decoded.canvas.width, 0.01f)
                assertEquals(slot.height, decoded.canvas.height, 0.01f)
                assertNotNull("$slot $template must include palette metadata", decoded.palette)
                assertEquals(10, decoded.palette!!.active.size)
                assertEquals(10, decoded.palette!!.contrast.size)
                if (template != WidgetStarterTemplate.BLANK) {
                    val root0 = decoded.layers.firstOrNull()
                    assertTrue("$slot $template must keep full-bleed rect backdrop at root[0]", root0 is ShapeLayer && root0.shape == "rect")
                    assertTrue("$slot $template must organize body into a GroupLayer", decoded.layers.drop(1).any { it is GroupLayer })
                }

                when (template) {
                    WidgetStarterTemplate.LIVE_ANALOG_CLOCK -> {
                        assertTrue("$slot analog clock must contain {{second_angle}}", encoded.contains("{{second_angle}}"))
                        assertTrue("$slot analog clock must trigger second tick", WidgetLiveProfileAnalyzer.analyze(encoded).needsSecondTick)
                        assertTrue(
                            "$slot analog clock must open aether://clock",
                            decoded.touchZones.any { (it.action as? OpenUriAction)?.uri == "aether://clock" }
                        )
                    }

                    WidgetStarterTemplate.MEDIA_DECK -> {
                        assertTrue("$slot media deck must contain {{media_art}}", encoded.contains("{{media_art}}"))
                        assertTrue("$slot media deck must contain {{media_title}}", encoded.contains("{{media_title}}"))
                        assertTrue("$slot media deck must contain {{media_artist}}", encoded.contains("{{media_artist}}"))
                        assertTrue("$slot media deck must contain {{media_pct}}", encoded.contains("{{media_pct}}"))
                        assertTrue("$slot media deck must toggle vector play/pause on mi(state)=PLAYING", encoded.contains("mi(state)=PLAYING"))
                        assertFalse(
                            "$slot media deck must not use text {{media_play_icon}}",
                            collectTextLayers(decoded.layers).any { it.text.contains("{{media_play_icon}}") }
                        )
                        assertTrue(
                            "$slot media deck must open active media app",
                            decoded.touchZones.any { it.action is OpenMediaAppAction }
                        )
                    }

                    WidgetStarterTemplate.MINIMAL_CLOCK -> {
                        assertTrue(
                            "$slot minimal clock must open aether://clock",
                            decoded.touchZones.any { (it.action as? OpenUriAction)?.uri == "aether://clock" }
                        )
                    }

                    WidgetStarterTemplate.WEATHER -> {
                        assertTrue("$slot weather must contain {{weather_temp}}", encoded.contains("{{weather_temp}}"))
                        assertTrue("$slot weather must contain {{weather_cond}}", encoded.contains("{{weather_cond}}"))
                        assertFalse("$slot weather must not trigger second tick", WidgetLiveProfileAnalyzer.analyze(encoded).needsSecondTick)
                        assertTrue(
                            "$slot weather must open aether://weather",
                            decoded.touchZones.any { (it.action as? OpenUriAction)?.uri == "aether://weather" }
                        )
                        assertTrue(
                            "$slot weather must include refresh_weather action",
                            decoded.touchZones.any { it.action is RefreshWeatherAction }
                        )
                    }

                    WidgetStarterTemplate.CALENDAR_AGENDA -> {
                        assertTrue("$slot calendar must contain {{cal_title}}", encoded.contains("{{cal_title}}"))
                        assertTrue("$slot calendar must contain {{cal_time}}", encoded.contains("{{cal_time}}"))
                        assertFalse("$slot calendar must not trigger second tick", WidgetLiveProfileAnalyzer.analyze(encoded).needsSecondTick)
                        assertTrue(
                            "$slot calendar must open aether://calendar",
                            decoded.touchZones.any { (it.action as? OpenUriAction)?.uri == "aether://calendar" }
                        )
                    }

                    WidgetStarterTemplate.QUICK_CONTROLS -> {
                        assertTrue("$slot quick controls must reference nc(wifi)", encoded.contains("nc(wifi)"))
                        assertFalse("$slot quick controls must not trigger second tick", WidgetLiveProfileAnalyzer.analyze(encoded).needsSecondTick)
                        assertTrue("$slot quick controls must include Wi-Fi toggle", decoded.touchZones.any { it.action is ToggleWifiAction })
                        assertTrue("$slot quick controls must include Bluetooth toggle", decoded.touchZones.any { it.action is ToggleBluetoothAction })
                        assertTrue("$slot quick controls must include Data toggle", decoded.touchZones.any { it.action is ToggleDataAction })
                        assertTrue("$slot quick controls must include Flashlight toggle", decoded.touchZones.any { it.action is ToggleFlashlightAction })
                        if (slot == WidgetCanvasPreset.SLOT_4X4) {
                            assertTrue("4x4 quick controls must include DND toggle", decoded.touchZones.any { it.action is ToggleDndAction })
                            assertTrue("4x4 quick controls must include Dark Mode toggle", decoded.touchZones.any { it.action is ToggleDarkModeAction })
                        }
                    }

                    else -> Unit
                }
                assertFalse("$slot $template must not contain si(darkmode)", encoded.contains("si(darkmode)"))
                count++
            }
        }
        assertEquals(40, count)
    }

    @Test
    fun minimalClock_alarmOrStatusFormulaResolvesCleanly() {
        val noAlarm = FormulaEvaluator.EvalContext(
            batteryLevel = 88,
            batteryState = "Discharging",
            nextAlarmEpochMs = null
        )
        val withAlarm = FormulaEvaluator.EvalContext(
            batteryLevel = 88,
            batteryState = "Charging",
            nextAlarmEpochMs = 1_798_232_400_000L
        )
        val formula = "\$if(si(alarmt)!=\"\", si(alarmt), bi(status))\$"
        assertEquals("Discharging", FormulaEvaluator.evaluateString(formula, noAlarm))
        assertTrue(FormulaEvaluator.evaluateString(formula, withAlarm).contains(":"))
    }

    @Test
    fun quickControls_staticDarkToggleFormulaIgnoresOsDarkMode() {
        val formula = "\$if(nc(wifi)=1, #FFF2F2F4, #FF26262A)\$"
        assertEquals("#FFF2F2F4", FormulaEvaluator.evaluateString(formula, FormulaEvaluator.EvalContext(isDarkMode = true, wifiEnabled = true)))
        assertEquals("#FF26262A", FormulaEvaluator.evaluateString(formula, FormulaEvaluator.EvalContext(isDarkMode = true, wifiEnabled = false)))
        assertEquals("#FFF2F2F4", FormulaEvaluator.evaluateString(formula, FormulaEvaluator.EvalContext(isDarkMode = false, wifiEnabled = true)))
        assertEquals("#FF26262A", FormulaEvaluator.evaluateString(formula, FormulaEvaluator.EvalContext(isDarkMode = false, wifiEnabled = false)))
    }

    @Test
    fun calendarAgenda_visibilityFormulaGatesExtraEvents() {
        val vis2 = "\$if(ci(title, 1)!=\"\", 1, 0)\$"
        val oneEvent = FormulaEvaluator.EvalContext(
            calendarEvents = listOf(FormulaEvaluator.CalendarEvalItem(title = "Standup", startMs = 1_000L))
        )
        val twoEvents = FormulaEvaluator.EvalContext(
            calendarEvents = listOf(
                FormulaEvaluator.CalendarEvalItem(title = "Standup", startMs = 1_000L),
                FormulaEvaluator.CalendarEvalItem(title = "Design Review", startMs = 2_000L)
            )
        )
        assertEquals("0", FormulaEvaluator.evaluateString(vis2, oneEvent))
        assertEquals("1", FormulaEvaluator.evaluateString(vis2, twoEvents))
    }

    @Test
    fun quickControls_allTouchZonesFitInsideCanvasBounds() {
        for (slot in WidgetCanvasPreset.entries) {
            val preset = WidgetTemplates.buildPreset(WidgetStarterTemplate.QUICK_CONTROLS, slot)
            for (zone in preset.touchZones) {
                assertTrue("$slot ${zone.id} x>=0", zone.x >= 0f)
                assertTrue("$slot ${zone.id} y>=0", zone.y >= 0f)
                assertTrue("$slot ${zone.id} right<=w", zone.x + zone.width <= slot.width + 0.01f)
                assertTrue("$slot ${zone.id} bottom<=h", zone.y + zone.height <= slot.height + 0.01f)
            }
        }
    }
}
