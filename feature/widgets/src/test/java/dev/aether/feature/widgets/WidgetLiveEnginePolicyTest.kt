package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.LiveTickPolicy
import dev.aether.feature.widgets.engine.SystemSnapshot
import dev.aether.feature.widgets.engine.WidgetLiveProfile
import dev.aether.feature.widgets.engine.WidgetLiveProfileAnalyzer
import dev.aether.feature.widgets.media.MediaPlaybackSnapshot
import dev.aether.feature.widgets.model.WidgetEngineConfig
import dev.aether.feature.widgets.model.WidgetUpdateMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class WidgetLiveEnginePolicyTest {

    @Test
    fun analyze_detectsSecondTokensWithoutQuotedFalsePositives() {
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"rotation":"{{second_angle}}"}""").needsSecondTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{sec_d1}}{{sec_d2}}"}""").needsSecondTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{second}}"}""").needsSecondTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{time:HH:mm:ss}}"}""").needsSecondTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"${'$'}df(HH:mm:ss)${'$'}"}""").needsSecondTick)

        assertFalse(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{time:HH:mm}}"}""").needsSecondTick)
        assertFalse(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{time:HH:mm 'sec'}}"}""").needsSecondTick)
        assertFalse(WidgetLiveProfileAnalyzer.analyze("""{"text":"${'$'}df('sec' HH:mm)${'$'}"}""").needsSecondTick)
        assertFalse(WidgetLiveProfileAnalyzer.analyze("""{"text":"seconds hand label"}""").needsSecondTick)
    }

    @Test
    fun analyze_detectsMediaPositionVitalsAndEventCategories() {
        val mediaProfile = WidgetLiveProfileAnalyzer.analyze(
            """{"progressToken":"{{media_pct}}","text":"{{media_pos}} / {{media_dur}} {{media_title}}"}"""
        )
        assertTrue(mediaProfile.needsMediaPositionTick)
        assertTrue(mediaProfile.needsMediaEvents)
        assertFalse(mediaProfile.needsSecondTick)

        val vitalsProfile = WidgetLiveProfileAnalyzer.analyze(
            """{"text":"{{ram_used}} {{storage_free}} {{battery_temp}} {{cpu_used}} {{wifi_rssi}} {{bt_device_battery}}"}"""
        )
        assertTrue(vitalsProfile.needsVitalsPoll)
        assertTrue(vitalsProfile.needsPrivilegedVitals)
        assertTrue(vitalsProfile.needsBatteryEvents)
        assertTrue(vitalsProfile.needsConnectivityEvents)

        val alarmProfile = WidgetLiveProfileAnalyzer.analyze("""{"text":"${'$'}si(alarmt)${'$'}"}""")
        assertTrue(alarmProfile.needsCalendarOrAlarmEvents)

        val staticProfile = WidgetLiveProfileAnalyzer.analyze("""{"type":"text","text":"Hello Aether"}""")
        assertFalse(staticProfile.needsSecondTick)
        assertFalse(staticProfile.needsMediaPositionTick)
        assertFalse(staticProfile.needsVitalsPoll)
        assertFalse(staticProfile.needsPrivilegedVitals)
        assertFalse(staticProfile.needsBatteryEvents)
        assertFalse(staticProfile.needsConnectivityEvents)
        assertFalse(staticProfile.needsMediaEvents)
        assertFalse(staticProfile.needsCalendarOrAlarmEvents)
        assertFalse(staticProfile.needsNotificationEvents)
    }

    @Test
    fun liveTickPolicy_respectsModeScreenOffAndBatterySaver() {
        assertFalse(LiveTickPolicy.shouldRunLiveService(WidgetUpdateMode.OFF, hasActiveWidgets = true))
        assertFalse(LiveTickPolicy.shouldRunLiveService(WidgetUpdateMode.STANDARD, hasActiveWidgets = true))
        assertFalse(LiveTickPolicy.shouldRunLiveService(WidgetUpdateMode.REAL_TIME, hasActiveWidgets = false))
        assertTrue(LiveTickPolicy.shouldRunLiveService(WidgetUpdateMode.REAL_TIME, hasActiveWidgets = true))

        assertTrue(
            LiveTickPolicy.shouldTickNow(
                mode = WidgetUpdateMode.REAL_TIME,
                isScreenInteractive = true,
                isPowerSave = false,
                pauseOnBatterySaver = true,
                hasActiveWidgets = true
            )
        )
        assertFalse(
            LiveTickPolicy.shouldTickNow(
                mode = WidgetUpdateMode.REAL_TIME,
                isScreenInteractive = false,
                isPowerSave = false,
                pauseOnBatterySaver = true,
                hasActiveWidgets = true
            )
        )
        assertFalse(
            LiveTickPolicy.shouldTickNow(
                mode = WidgetUpdateMode.REAL_TIME,
                isScreenInteractive = true,
                isPowerSave = true,
                pauseOnBatterySaver = true,
                hasActiveWidgets = true
            )
        )
        assertTrue(
            LiveTickPolicy.shouldTickNow(
                mode = WidgetUpdateMode.REAL_TIME,
                isScreenInteractive = true,
                isPowerSave = true,
                pauseOnBatterySaver = false,
                hasActiveWidgets = true
            )
        )
        assertFalse(
            LiveTickPolicy.shouldTickNow(
                mode = WidgetUpdateMode.STANDARD,
                isScreenInteractive = true,
                isPowerSave = false,
                pauseOnBatterySaver = false,
                hasActiveWidgets = true
            )
        )
    }

    @Test
    fun alignedSecondDelay_staysInSafeBounds() {
        assertEquals(1000L, LiveTickPolicy.computeAlignedSecondDelayMs(10_000L))
        assertEquals(750L, LiveTickPolicy.computeAlignedSecondDelayMs(10_250L))
        assertEquals(50L, LiveTickPolicy.computeAlignedSecondDelayMs(10_990L))
        assertEquals(50L, LiveTickPolicy.computeAlignedSecondDelayMs(10_950L))
    }

    @Test
    fun vitalsFingerprint_skipsUnchangedAndDetectsChanges() {
        val profile = WidgetLiveProfile(needsVitalsPoll = true)
        val base = SystemSnapshot(
            now = Date(1_700_000_000_000L),
            batteryLevel = 80,
            batteryState = "Discharging",
            batteryTempC = 32.1f,
            isCharging = false,
            ramUsedPct = 0.541f,
            ramUsedGb = 4.31f,
            ramFreeGb = 3.69f,
            storageUsedPct = 0.621f,
            storageFreeGb = 80,
            cpuUsedPct = 0.181f,
            nextAlarmEpochMs = null,
            media = MediaPlaybackSnapshot(),
            toggleStates = emptyMap()
        )
        val unchangedNoise = base.copy(
            now = Date(1_700_000_002_000L),
            ramUsedPct = 0.549f,
            ramUsedGb = 4.34f,
            batteryTempC = 32.3f,
            cpuUsedPct = 0.184f
        )
        val changedRam = base.copy(ramUsedPct = 0.55f)
        val changedStorage = base.copy(storageFreeGb = 79)
        val changedCpu = base.copy(cpuUsedPct = 0.25f)
        val changedTemp = base.copy(batteryTempC = 34.0f)

        val baseFp = LiveTickPolicy.computeVitalsFingerprint(profile, base)
        assertEquals(baseFp, LiveTickPolicy.computeVitalsFingerprint(profile, unchangedNoise))
        assertNotEquals(baseFp, LiveTickPolicy.computeVitalsFingerprint(profile, changedRam))
        assertNotEquals(baseFp, LiveTickPolicy.computeVitalsFingerprint(profile, changedStorage))
        assertNotEquals(baseFp, LiveTickPolicy.computeVitalsFingerprint(profile, changedCpu))
        assertNotEquals(baseFp, LiveTickPolicy.computeVitalsFingerprint(profile, changedTemp))
        assertEquals("", LiveTickPolicy.computeVitalsFingerprint(WidgetLiveProfile(needsVitalsPoll = false), base))
    }

    @Test
    fun configEffectiveUpdateMode_migratesLegacyLiveTickSafely() {
        assertEquals(
            WidgetUpdateMode.STANDARD,
            WidgetEngineConfig(liveTickEnabled = true, updateMode = null).effectiveUpdateMode
        )
        assertEquals(
            WidgetUpdateMode.OFF,
            WidgetEngineConfig(liveTickEnabled = false, updateMode = null).effectiveUpdateMode
        )
        assertEquals(
            WidgetUpdateMode.REAL_TIME,
            WidgetEngineConfig(liveTickEnabled = false, updateMode = WidgetUpdateMode.REAL_TIME).effectiveUpdateMode
        )
        assertTrue(WidgetEngineConfig().pauseInApps)
    }

    @Test
    fun analyze_detectsMinuteTickAndWeatherAndSkipsStaticOrToggleOnly() {
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{time:HH:mm}}"}""").needsMinuteTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{date:EEE, MMM d}}"}""").needsMinuteTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{greeting}}"}""").needsMinuteTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"rotation":"{{minute_angle}}"}""").needsMinuteTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"{{uptime}}"}""").needsMinuteTick)
        assertTrue(WidgetLiveProfileAnalyzer.analyze("""{"text":"${'$'}df(HH:mm)${'$'}"}""").needsMinuteTick)

        val weather = WidgetLiveProfileAnalyzer.analyze("""{"text":"{{weather_temp}}"}""")
        assertTrue(weather.needsWeather)
        assertTrue(weather.needsMinuteTick)

        val toggleOnly = WidgetLiveProfileAnalyzer.analyze("""{"action":"toggle_wifi","text":"{{wifi_state}}"}""")
        assertFalse(toggleOnly.needsMinuteTick)
        assertFalse(toggleOnly.needsWeather)
        assertTrue(toggleOnly.needsConnectivityEvents)

        val mediaNoPos = WidgetLiveProfileAnalyzer.analyze("""{"text":"{{media_title}}"}""")
        assertFalse(mediaNoPos.needsMinuteTick)
        assertFalse(mediaNoPos.needsMediaPositionTick)
        assertTrue(mediaNoPos.needsMediaEvents)

        val staticWidget = WidgetLiveProfileAnalyzer.analyze("""{"type":"text","text":"Hello Aether"}""")
        assertFalse(staticWidget.needsMinuteTick)
        assertFalse(staticWidget.needsWeather)
    }

    @Test
    fun liveTickPolicy_gatesOnHomeVisibilityKeyguardAndMinuteBucket() {
        assertFalse(
            LiveTickPolicy.shouldTickNow(
                mode = WidgetUpdateMode.REAL_TIME,
                isScreenInteractive = true,
                isPowerSave = false,
                pauseOnBatterySaver = true,
                hasActiveWidgets = true,
                isHomeVisible = false,
                pauseInApps = true,
                isKeyguardLocked = false
            )
        )
        assertTrue(
            LiveTickPolicy.shouldTickNow(
                mode = WidgetUpdateMode.REAL_TIME,
                isScreenInteractive = true,
                isPowerSave = false,
                pauseOnBatterySaver = true,
                hasActiveWidgets = true,
                isHomeVisible = false,
                pauseInApps = false,
                isKeyguardLocked = true
            )
        )
        assertFalse(
            LiveTickPolicy.shouldTickNow(
                mode = WidgetUpdateMode.REAL_TIME,
                isScreenInteractive = true,
                isPowerSave = false,
                pauseOnBatterySaver = true,
                hasActiveWidgets = true,
                isHomeVisible = true,
                pauseInApps = true,
                isKeyguardLocked = true
            )
        )

        assertTrue(LiveTickPolicy.shouldDeliverEventNow(true, false, true, true))
        assertFalse(LiveTickPolicy.shouldDeliverEventNow(false, false, true, true))
        assertFalse(LiveTickPolicy.shouldDeliverEventNow(true, true, true, true))
        assertFalse(LiveTickPolicy.shouldDeliverEventNow(true, false, false, true))
        assertTrue(LiveTickPolicy.shouldDeliverEventNow(true, true, false, false))

        assertTrue(LiveTickPolicy.shouldRunMinuteTick(120_000L, -1L))
        assertFalse(LiveTickPolicy.shouldRunMinuteTick(120_500L, 2L))
        assertFalse(LiveTickPolicy.shouldRunMinuteTick(179_999L, 2L))
        assertTrue(LiveTickPolicy.shouldRunMinuteTick(180_000L, 2L))
    }
}
