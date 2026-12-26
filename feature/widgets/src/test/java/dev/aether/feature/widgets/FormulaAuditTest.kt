package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.FormulaEvaluator
import dev.aether.feature.widgets.schema.CycleStateAction
import dev.aether.feature.widgets.schema.GroupLayer
import dev.aether.feature.widgets.schema.PresetJson
import dev.aether.feature.widgets.schema.RefreshWeatherAction
import dev.aether.feature.widgets.schema.ShapeLayer
import dev.aether.feature.widgets.schema.ToggleAirplaneAction
import dev.aether.feature.widgets.schema.ToggleAutoBrightnessAction
import dev.aether.feature.widgets.schema.ToggleAutoRotateAction
import dev.aether.feature.widgets.schema.ToggleDarkModeAction
import dev.aether.feature.widgets.schema.ToggleDndAction
import dev.aether.feature.widgets.schema.ToggleLocationAction
import dev.aether.feature.widgets.schema.ToggleNfcAction
import dev.aether.feature.widgets.schema.TogglePowerSaveAction
import dev.aether.feature.widgets.schema.ToggleRingerAction
import dev.aether.feature.widgets.schema.TouchZone
import dev.aether.feature.widgets.schema.WidgetPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaAuditTest {

    @Test
    fun realWeatherAqiSunNotifCalendarFormulasNoDummyFallbacks() {
        val emptyCtx = FormulaEvaluator.EvalContext()
        assertEquals("", FormulaEvaluator.evaluateString("\$wi(temp)\$", emptyCtx))
        assertEquals("", FormulaEvaluator.evaluateString("\$aq()\$", emptyCtx))
        assertEquals("", FormulaEvaluator.evaluateString("\$ai(sunrise)\$", emptyCtx))
        assertEquals("", FormulaEvaluator.evaluateString("\$ai(sunset)\$", emptyCtx))
        assertEquals("0", FormulaEvaluator.evaluateString("\$ni(count)\$", emptyCtx))
        assertEquals("", FormulaEvaluator.evaluateString("\$ci(title, 0)\$", emptyCtx))

        val richCtx = FormulaEvaluator.EvalContext(
            weatherTempC = 31.4f,
            weatherFeelsC = 34.2f,
            weatherCond = "Partly Cloudy",
            weatherCity = "Manila",
            weatherAqi = 68,
            sunriseEpochMs = 1700000000000L,
            sunsetEpochMs = 1700040000000L,
            dailyForecasts = listOf(
                FormulaEvaluator.DailyEvalItem("SUN", 33f, 25f, "Clear", "☀"),
                FormulaEvaluator.DailyEvalItem("MON", 30f, 24f, "Rain", "🌧")
            ),
            notifCount = 5,
            notifTitle = "Standup",
            notifApp = "Slack",
            calendarEvents = listOf(
                FormulaEvaluator.CalendarEvalItem("Design Sync", 1700010000000L, "Room A"),
                FormulaEvaluator.CalendarEvalItem("Ship Review", 1700020000000L, "Meet")
            )
        )
        assertEquals("31", FormulaEvaluator.evaluateString("\$wi(temp)\$", richCtx))
        assertEquals("34", FormulaEvaluator.evaluateString("\$wi(flike)\$", richCtx))
        assertEquals("Manila", FormulaEvaluator.evaluateString("\$wi(city)\$", richCtx))
        assertEquals("68", FormulaEvaluator.evaluateString("\$aq()\$", richCtx))
        assertEquals("1700000000000", FormulaEvaluator.evaluateString("\$ai(sunrise)\$", richCtx))
        assertEquals("30", FormulaEvaluator.evaluateString("\$wf(hi, 1)\$", richCtx))
        assertEquals("MON", FormulaEvaluator.evaluateString("\$wf(day, 1)\$", richCtx))
        assertEquals("5", FormulaEvaluator.evaluateString("\$ni(count)\$", richCtx))
        assertEquals("Standup", FormulaEvaluator.evaluateString("\$ni(title)\$", richCtx))
        assertEquals("Slack", FormulaEvaluator.evaluateString("\$ni(app)\$", richCtx))
        assertEquals("Design Sync", FormulaEvaluator.evaluateString("\$ci(title, 0)\$", richCtx))
        assertEquals("Ship Review", FormulaEvaluator.evaluateString("\$ci(title, 1)\$", richCtx))
        assertFalse(FormulaEvaluator.isStaticOnly("\$ci(title, 0)\$"))
        assertFalse(FormulaEvaluator.isStaticOnly("\$cy(tab)\$"))
    }

    @Test
    fun cycleAndNewNcFlagsResolveAccurately() {
        val ctx = FormulaEvaluator.EvalContext(
            cycleStates = mapOf("tab" to 2),
            airplaneMode = true,
            dndEnabled = true,
            isDarkMode = true,
            isPowerSave = false,
            autoRotateEnabled = true,
            locationEnabled = false,
            nfcEnabled = true,
            autoBrightnessEnabled = true,
            wifiSsid = "HomeFiber",
            btDeviceName = "Buds Pro",
            btDeviceBatteryPct = 87,
            cpuUsedPct = 0.42f,
            refreshRateHz = 120
        )
        assertEquals("2", FormulaEvaluator.evaluateString("\$cy(tab)\$", ctx))
        assertEquals("0", FormulaEvaluator.evaluateString("\$cy(missing)\$", ctx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$nc(airplane)\$", ctx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$nc(dnd)\$", ctx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$nc(dark)\$", ctx))
        assertEquals("0", FormulaEvaluator.evaluateString("\$nc(powersave)\$", ctx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$nc(autorotate)\$", ctx))
        assertEquals("0", FormulaEvaluator.evaluateString("\$nc(location)\$", ctx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$nc(nfc)\$", ctx))
        assertEquals("1", FormulaEvaluator.evaluateString("\$nc(autobrightness)\$", ctx))
        assertEquals("HomeFiber", FormulaEvaluator.evaluateString("\$nc(ssid)\$", ctx))
        assertEquals("Buds Pro", FormulaEvaluator.evaluateString("\$nc(bt_name)\$", ctx))
        assertEquals("87", FormulaEvaluator.evaluateString("\$nc(bt_battery)\$", ctx))
        assertEquals("42", FormulaEvaluator.evaluateString("\$rm(cused)\$", ctx))
        assertEquals("120", FormulaEvaluator.evaluateString("\$si(refresh_rate)\$", ctx))
    }

    @Test
    fun effectiveTouchZonesCompilesLayerOnTapRecursively() {
        val preset = WidgetPreset(
            id = "ontap-test",
            layers = listOf(
                ShapeLayer(x = 10f, y = 20f, width = 80f, height = 60f, onTap = ToggleDndAction),
                GroupLayer(
                    x = 100f,
                    y = 10f,
                    width = 100f,
                    height = 80f,
                    children = listOf(
                        ShapeLayer(x = 12f, y = 8f, width = 64f, height = 64f, onTap = CycleStateAction("tab", 3))
                    )
                )
            ),
            touchZones = listOf(
                TouchZone(id = "explicit", x = 0f, y = 0f, width = 200f, height = 100f, action = RefreshWeatherAction)
            )
        )
        val zones = preset.effectiveTouchZones()
        assertEquals(3, zones.size)
        assertEquals(ToggleDndAction, zones[0].action)
        assertEquals(112f, zones[1].x, 0.001f)
        assertEquals(18f, zones[1].y, 0.001f)
        assertEquals(CycleStateAction("tab", 3), zones[1].action)
        // Explicit touchZones appended last so they win tie-breakers
        assertEquals("explicit", zones[2].id)
    }

    @Test
    fun presetJsonDecodesNewActionsAndLayerOnTapAliases() {
        val json = """
            {
              "schemaVersion": 2,
              "id": "audit-actions",
              "name": "Audit Actions",
              "author": "Test",
              "canvas": { "width": 400, "height": 200, "cornerRadius": 24, "backgroundColor": "#FF000000" },
              "layers": [
                { "type": "shape", "shape": "rect", "x": 0, "y": 0, "width": 80, "height": 80, "onTap": "dnd" },
                { "type": "shape", "shape": "rect", "x": 80, "y": 0, "width": 80, "height": 80, "onTap": { "type": "cycle", "state": "page", "count": 4 } }
              ],
              "touchZones": [
                { "id": "z1", "x": 0, "y": 80, "width": 60, "height": 60, "action": "airplane" },
                { "id": "z2", "x": 60, "y": 80, "width": 60, "height": 60, "action": "dark_mode" },
                { "id": "z3", "x": 120, "y": 80, "width": 60, "height": 60, "action": "battery_saver" },
                { "id": "z4", "x": 180, "y": 80, "width": 60, "height": 60, "action": "auto_rotate" },
                { "id": "z5", "x": 240, "y": 80, "width": 60, "height": 60, "action": "gps" },
                { "id": "z6", "x": 300, "y": 80, "width": 60, "height": 60, "action": "nfc" },
                { "id": "z7", "x": 0, "y": 140, "width": 60, "height": 60, "action": "adaptive_brightness" },
                { "id": "z8", "x": 60, "y": 140, "width": 60, "height": 60, "action": "ringer" },
                { "id": "z9", "x": 120, "y": 140, "width": 60, "height": 60, "action": "weather_refresh" }
              ]
            }
        """.trimIndent()

        val decoded = PresetJson.decode(json)
        assertEquals(ToggleDndAction, decoded.layers[0].onTap)
        assertEquals(CycleStateAction("page", 4), decoded.layers[1].onTap)
        assertTrue(decoded.touchZones[0].action is ToggleAirplaneAction)
        assertTrue(decoded.touchZones[1].action is ToggleDarkModeAction)
        assertTrue(decoded.touchZones[2].action is TogglePowerSaveAction)
        assertTrue(decoded.touchZones[3].action is ToggleAutoRotateAction)
        assertTrue(decoded.touchZones[4].action is ToggleLocationAction)
        assertTrue(decoded.touchZones[5].action is ToggleNfcAction)
        assertTrue(decoded.touchZones[6].action is ToggleAutoBrightnessAction)
        assertTrue(decoded.touchZones[7].action is ToggleRingerAction)
        assertTrue(decoded.touchZones[8].action is RefreshWeatherAction)
    }
}
