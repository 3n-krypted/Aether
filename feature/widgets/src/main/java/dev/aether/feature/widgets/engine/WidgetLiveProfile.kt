package dev.aether.feature.widgets.engine

import dev.aether.feature.widgets.model.WidgetUpdateMode
import kotlin.math.roundToInt

/**
 * Per-widget capability profile extracted from `preset.json`.
 * Used to route instant system broadcasts and opt-in real-time ticks
 * strictly to widgets that actually display the corresponding data.
 */
data class WidgetLiveProfile(
    val needsSecondTick: Boolean = false,
    val needsMediaPositionTick: Boolean = false,
    val needsMinuteTick: Boolean = false,
    val needsWeather: Boolean = false,
    val needsVitalsPoll: Boolean = false,
    val needsPrivilegedVitals: Boolean = false,
    val needsBatteryEvents: Boolean = false,
    val needsConnectivityEvents: Boolean = false,
    val needsMediaEvents: Boolean = false,
    val needsCalendarOrAlarmEvents: Boolean = false,
    val needsNotificationEvents: Boolean = false
)

object WidgetLiveProfileAnalyzer {

    private val timeTokenRegex = Regex("""\{\{\s*time\s*:([^}]+)\}\}""", RegexOption.IGNORE_CASE)
    private val dfFormulaRegex = Regex("""\bdf\s*\(\s*([^,)]+)""", RegexOption.IGNORE_CASE)
    private val quotedLiteralRegex = Regex("""'[^']*'""")

    fun analyze(rawPresetJson: String): WidgetLiveProfile {
        if (rawPresetJson.isBlank()) return WidgetLiveProfile()
        val lower = rawPresetJson.lowercase()

        val needsSecondTick =
            lower.contains("{{second_angle}}") ||
                lower.contains("{{sec_d1}}") ||
                lower.contains("{{sec_d2}}") ||
                lower.contains("{{second}}") ||
                hasUnquotedSecondSpecifier(timeTokenRegex, rawPresetJson) ||
                hasUnquotedSecondSpecifier(dfFormulaRegex, rawPresetJson)

        val needsMediaPositionTick =
            lower.contains("{{media_pos}}") ||
                lower.contains("{{media_pct}}") ||
                lower.contains("mi(pos)") ||
                lower.contains("mi(percent)")

        val needsWeather =
            lower.contains("{{weather_") ||
                lower.contains("wi(")

        val needsVitalsPoll =
            lower.contains("{{ram_") ||
                lower.contains("{{storage_") ||
                lower.contains("{{cpu_") ||
                lower.contains("{{battery_temp") ||
                lower.contains("{{battery_voltage}}") ||
                lower.contains("{{wifi_rssi}}") ||
                lower.contains("{{bt_device_battery}}") ||
                lower.contains("{{refresh_rate}}") ||
                lower.contains("{{uptime}}") ||
                lower.contains("rm(") ||
                lower.contains("bi(temp") ||
                lower.contains("bi(volt") ||
                lower.contains("si(cpu") ||
                lower.contains("si(uptime") ||
                lower.contains("si(refreshrate") ||
                lower.contains("nc(rssi") ||
                lower.contains("nc(btbat")

        val needsMinuteTick =
            needsSecondTick ||
                needsMediaPositionTick ||
                needsVitalsPoll ||
                needsWeather ||
                lower.contains("{{time}}") ||
                lower.contains("{{time:") ||
                lower.contains("{{date") ||
                lower.contains("{{day_") ||
                lower.contains("{{month_") ||
                lower.contains("{{year") ||
                lower.contains("{{ampm}}") ||
                lower.contains("{{greeting}}") ||
                lower.contains("{{week_of_year}}") ||
                lower.contains("{{days_left_year}}") ||
                lower.contains("{{hour") ||
                lower.contains("{{min_d") ||
                lower.contains("{{minute_angle}}") ||
                lower.contains("df(")

        val needsPrivilegedVitals =
            lower.contains("{{cpu_") ||
                lower.contains("{{wifi_rssi}}") ||
                lower.contains("{{wifi_ssid}}") ||
                lower.contains("{{bt_device_") ||
                lower.contains("{{refresh_rate}}") ||
                lower.contains("{{nfc_") ||
                lower.contains("si(cpu") ||
                lower.contains("si(refreshrate") ||
                lower.contains("nc(rssi") ||
                lower.contains("nc(ssid") ||
                lower.contains("nc(bt") ||
                lower.contains("nc(nfc")

        val needsBatteryEvents =
            lower.contains("{{battery") ||
                lower.contains("{{charging_symbol}}") ||
                lower.contains("{{power_save") ||
                lower.contains("bi(") ||
                lower.contains("si(powersave")

        val needsConnectivityEvents =
            lower.contains("toggle_wifi") ||
                lower.contains("toggle_bluetooth") ||
                lower.contains("toggle_data") ||
                lower.contains("toggle_flashlight") ||
                lower.contains("toggle_airplane") ||
                lower.contains("toggle_dnd") ||
                lower.contains("toggle_dark_mode") ||
                lower.contains("toggle_power_save") ||
                lower.contains("toggle_auto_rotate") ||
                lower.contains("toggle_location") ||
                lower.contains("toggle_nfc") ||
                lower.contains("toggle_auto_brightness") ||
                lower.contains("toggle_ringer") ||
                lower.contains("wifi_") ||
                lower.contains("bluetooth_") ||
                lower.contains("bt_device_") ||
                lower.contains("data_state") ||
                lower.contains("data_enabled") ||
                lower.contains("network_type") ||
                lower.contains("airplane_") ||
                lower.contains("flashlight_") ||
                lower.contains("dnd_") ||
                lower.contains("nfc_") ||
                lower.contains("location_") ||
                lower.contains("autorotate_") ||
                lower.contains("auto_brightness_") ||
                lower.contains("ringer_mode") ||
                lower.contains("brightness") ||
                lower.contains("theme_mode") ||
                lower.contains("dark_mode_enabled") ||
                lower.contains("power_save") ||
                lower.contains("refresh_rate") ||
                lower.contains("nc(") ||
                lower.contains("si(darkmode") ||
                lower.contains("si(bright") ||
                lower.contains("si(autorotate") ||
                lower.contains("si(ringer") ||
                lower.contains("si(powersave") ||
                lower.contains("si(refreshrate")

        val needsMediaEvents =
            lower.contains("{{media_") ||
                lower.contains("media_play_pause") ||
                lower.contains("media_next") ||
                lower.contains("media_prev") ||
                lower.contains("volume_") ||
                lower.contains("volume_up") ||
                lower.contains("volume_down") ||
                lower.contains("mi(") ||
                lower.contains("si(vol")

        val needsCalendarOrAlarmEvents =
            lower.contains("{{cal_") ||
                lower.contains("{{cal2_") ||
                lower.contains("{{cal3_") ||
                lower.contains("{{next_alarm") ||
                lower.contains("si(alarm") ||
                lower.contains("ci(") ||
                lower.contains("ai(")

        val needsNotificationEvents =
            lower.contains("{{notif_") ||
                lower.contains("ni(")

        return WidgetLiveProfile(
            needsSecondTick = needsSecondTick,
            needsMediaPositionTick = needsMediaPositionTick,
            needsMinuteTick = needsMinuteTick,
            needsWeather = needsWeather,
            needsVitalsPoll = needsVitalsPoll,
            needsPrivilegedVitals = needsPrivilegedVitals,
            needsBatteryEvents = needsBatteryEvents,
            needsConnectivityEvents = needsConnectivityEvents,
            needsMediaEvents = needsMediaEvents,
            needsCalendarOrAlarmEvents = needsCalendarOrAlarmEvents,
            needsNotificationEvents = needsNotificationEvents
        )
    }

    private fun hasUnquotedSecondSpecifier(regex: Regex, input: String): Boolean {
        for (match in regex.findAll(input)) {
            val rawPattern = match.groupValues[1].trim().trim('"', ' ')
            // Strip escaped single-quote pairs ('') and single-quoted literal segments ('sec')
            val withoutLiterals = quotedLiteralRegex.replace(rawPattern.replace("''", ""), "")
            if (withoutLiterals.contains('s')) return true
        }
        return false
    }
}

object LiveTickPolicy {

    fun shouldRunLiveService(
        mode: WidgetUpdateMode,
        hasActiveWidgets: Boolean
    ): Boolean = mode == WidgetUpdateMode.REAL_TIME && hasActiveWidgets

    fun shouldTickNow(
        mode: WidgetUpdateMode,
        isScreenInteractive: Boolean,
        isPowerSave: Boolean,
        pauseOnBatterySaver: Boolean,
        hasActiveWidgets: Boolean,
        isHomeVisible: Boolean = true,
        pauseInApps: Boolean = true,
        isKeyguardLocked: Boolean = false
    ): Boolean =
        mode == WidgetUpdateMode.REAL_TIME &&
            isScreenInteractive &&
            hasActiveWidgets &&
            !(isPowerSave && pauseOnBatterySaver) &&
            (!pauseInApps || (!isKeyguardLocked && isHomeVisible))

    fun shouldDeliverEventNow(
        isScreenInteractive: Boolean,
        isKeyguardLocked: Boolean,
        isHomeVisible: Boolean,
        pauseInApps: Boolean
    ): Boolean =
        isScreenInteractive && (!pauseInApps || (!isKeyguardLocked && isHomeVisible))

    fun shouldRunMinuteTick(nowEpochMs: Long, lastMinuteBucket: Long): Boolean =
        (nowEpochMs / 60_000L) != lastMinuteBucket

    fun computeAlignedSecondDelayMs(nowEpochMs: Long): Long =
        (1000L - ((nowEpochMs % 1000L) + 1000L) % 1000L).coerceIn(50L, 1000L)

    /**
     * Produces a rounded fingerprint of visible vital stats so widgets whose
     * displayed numbers did not change skip bitmap rendering and launcher IPC.
     */
    fun computeVitalsFingerprint(
        profile: WidgetLiveProfile,
        snap: SystemSnapshot
    ): String {
        if (!profile.needsVitalsPoll) return ""
        return buildString {
            append((snap.ramUsedPct * 100f).toInt()).append('|')
            append((snap.ramUsedGb * 10f).roundToInt()).append('|')
            append((snap.ramFreeGb * 10f).roundToInt()).append('|')
            append((snap.storageUsedPct * 100f).toInt()).append('|')
            append(snap.storageFreeGb).append('|')
            append((snap.cpuUsedPct * 100f).roundToInt()).append('|')
            append(snap.batteryLevel).append('|')
            append(snap.batteryState).append('|')
            append(snap.batteryTempC?.roundToInt() ?: -999).append('|')
            append(snap.batteryVoltageV?.let { (it * 100f).roundToInt() } ?: -1).append('|')
            append(snap.wifiRssiDbm ?: -999).append('|')
            append(snap.btDeviceBatteryPct ?: -1).append('|')
            append(snap.refreshRateHz ?: -1).append('|')
            append(snap.uptimeMs / 60_000L)
        }
    }
}
