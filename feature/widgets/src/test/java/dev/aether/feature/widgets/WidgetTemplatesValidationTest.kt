package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.FormulaEvaluator
import dev.aether.feature.widgets.engine.WidgetLiveProfileAnalyzer
import dev.aether.feature.widgets.schema.OpenMediaAppAction
import dev.aether.feature.widgets.schema.OpenUriAction
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.TextLayer
import dev.aether.feature.widgets.schema.WidgetCanvasPreset
import dev.aether.feature.widgets.schema.WidgetLayer
import dev.aether.feature.widgets.schema.WidgetStarterTemplate
import dev.aether.feature.widgets.schema.WidgetTemplates
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTemplatesValidationTest {

    private fun collectTextLayers(layers: List<WidgetLayer>): List<TextLayer> =
        layers.filterIsInstance<TextLayer>()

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

                    else -> Unit
                }
                count++
            }
        }
        assertEquals(25, count)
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
}
