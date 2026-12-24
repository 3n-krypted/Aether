package dev.aether.feature.widgets.engine

import android.app.ActivityManager
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import dev.aether.feature.widgets.media.MediaPlaybackSnapshot
import dev.aether.feature.widgets.media.MediaStateStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class SystemSnapshot(
    val now: Date,
    val batteryLevel: Int,
    val batteryState: String,
    val batteryTempC: Float?,
    val isCharging: Boolean,
    val ramUsedPct: Float,
    val storageUsedPct: Float,
    val storageFreeGb: Int,
    val nextAlarmEpochMs: Long?,
    val media: MediaPlaybackSnapshot,
    val toggleStates: Map<String, Boolean>
)

class TokenResolver(context: Context) {

    private val appContext = context.applicationContext
    private val tokenRegex = Regex("\\{\\{([^}]+)\\}\\}")

    fun captureSnapshot(toggleStates: Map<String, Boolean>): SystemSnapshot {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?: Int.MIN_VALUE
        val batteryTempC = if (tempTenths > -500 && tempTenths < 1500) tempTenths / 10f else null
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val batteryState = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            else -> "Discharging"
        }

        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val ramPct = if (am != null) {
            am.getMemoryInfo(memInfo)
            if (memInfo.totalMem > 0L) {
                ((memInfo.totalMem - memInfo.availMem).toFloat() / memInfo.totalMem.toFloat()).coerceIn(0f, 1f)
            } else 0f
        } else 0f

        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val storageUsedPct = if (stat != null && stat.totalBytes > 0L) {
            ((stat.totalBytes - stat.availableBytes).toFloat() / stat.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val storageFreeGb = if (stat != null) (stat.availableBytes / (1024L * 1024L * 1024L)).toInt() else 0

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nextAlarmEpochMs = runCatching { alarmManager?.nextAlarmClock?.triggerTime }
            .getOrNull()
            ?.takeIf { it > 0L }

        val media = MediaStateStore.readSnapshot(appContext)

        return SystemSnapshot(
            now = Date(),
            batteryLevel = pct,
            batteryState = batteryState,
            batteryTempC = batteryTempC,
            isCharging = isCharging,
            ramUsedPct = ramPct,
            storageUsedPct = storageUsedPct,
            storageFreeGb = storageFreeGb,
            nextAlarmEpochMs = nextAlarmEpochMs,
            media = media,
            toggleStates = toggleStates
        )
    }

    fun resolveText(
        template: String,
        snapshot: SystemSnapshot,
        use12HourClock: Boolean? = null
    ): String {
        if (!template.contains("{{")) return template
        return tokenRegex.replace(template) { match ->
            val expr = match.groupValues[1].trim()
            evaluate(expr, snapshot, use12HourClock)
        }
    }

    fun resolveProgress(token: String?, snapshot: SystemSnapshot): Float {
        if (token.isNullOrBlank()) return 1f
        val resolved = resolveText(token, snapshot).trim()
        return resolved.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f
    }

    fun resolveAngle(expr: String?, snapshot: SystemSnapshot): Float {
        if (expr.isNullOrBlank()) return 0f
        val resolved = resolveText(expr, snapshot).trim()
        return resolved.toFloatOrNull() ?: 0f
    }

    private fun evaluate(
        expr: String,
        s: SystemSnapshot,
        use12HourClock: Boolean?
    ): String {
        val parts = expr.split(":", limit = 2)
        val key = parts[0].trim().lowercase(Locale.US)
        val arg = parts.getOrNull(1)?.trim()

        val cal = Calendar.getInstance().apply { time = s.now }
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val hour12 = hour24 % 12
        val displayHour12 = if (hour12 == 0) 12 else hour12
        val effectiveHour = if (use12HourClock == true) displayHour12 else hour24
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(28)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val daysInYear = cal.getActualMaximum(Calendar.DAY_OF_YEAR).coerceAtLeast(365)
        val m = s.media

        return when (key) {
            "time" -> formatDate(s.now, applyClockPreference(arg ?: "HH:mm", use12HourClock))
            "date" -> formatDate(s.now, arg ?: "EEE, MMM d")
            "day_of_week" -> formatDate(s.now, "EEEE").uppercase(Locale.getDefault())
            "day_short" -> formatDate(s.now, "EEE").uppercase(Locale.getDefault())
            "day_num" -> formatDate(s.now, "dd")
            "month_short" -> formatDate(s.now, "MMM").uppercase(Locale.getDefault())
            "year" -> formatDate(s.now, "yyyy")
            "ampm" -> formatDate(s.now, "a").uppercase(Locale.getDefault())
            "hour_d1" -> (effectiveHour / 10).toString()
            "hour_d2" -> (effectiveHour % 10).toString()
            "hour12_d1" -> (displayHour12 / 10).toString()
            "hour12_d2" -> (displayHour12 % 10).toString()
            "hour24_d1" -> (hour24 / 10).toString()
            "hour24_d2" -> (hour24 % 10).toString()
            "min_d1" -> (minute / 10).toString()
            "min_d2" -> (minute % 10).toString()
            "sec_d1" -> (second / 10).toString()
            "sec_d2" -> (second % 10).toString()
            "day_of_year" -> dayOfYear.toString()
            "hour_angle" -> String.format(Locale.US, "%.2f", (hour12 + minute / 60f) * 30f)
            "minute_angle" -> String.format(Locale.US, "%.2f", (minute + second / 60f) * 6f)
            "second_angle" -> String.format(Locale.US, "%.2f", second * 6f)
            "day_pct" -> String.format(Locale.US, "%.3f", ((hour24 * 60f) + minute) / 1440f)
            "month_pct" -> String.format(
                Locale.US,
                "%.3f",
                (((dayOfMonth - 1) + (hour24 / 24f)) / daysInMonth.toFloat()).coerceIn(0f, 1f)
            )
            "year_pct" -> String.format(
                Locale.US,
                "%.3f",
                (((dayOfYear - 1) + (hour24 / 24f)) / daysInYear.toFloat()).coerceIn(0f, 1f)
            )
            "next_alarm" -> {
                val ts = s.nextAlarmEpochMs
                if (ts != null) {
                    val pat = if (use12HourClock == true) "EEE h:mm a" else "EEE HH:mm"
                    formatDate(Date(ts), pat)
                } else {
                    "No alarm"
                }
            }
            "next_alarm_time" -> {
                val ts = s.nextAlarmEpochMs
                if (ts != null) {
                    val pat = if (use12HourClock == true) "h:mm a" else "HH:mm"
                    formatDate(Date(ts), pat)
                } else {
                    "—"
                }
            }
            "battery" -> s.batteryLevel.toString()
            "battery_pct" -> String.format(Locale.US, "%.3f", s.batteryLevel / 100f)
            "battery_angle" -> String.format(Locale.US, "%.2f", (s.batteryLevel / 100f) * 360f)
            "battery_state" -> s.batteryState
            "battery_temp" -> s.batteryTempC?.let { "${it.roundToInt()}°C" } ?: "—"
            "charging_symbol" -> if (s.isCharging) "⚡" else ""
            "ram_pct" -> String.format(Locale.US, "%.3f", s.ramUsedPct)
            "ram_used" -> "${(s.ramUsedPct * 100).toInt()}%"
            "storage_pct" -> String.format(Locale.US, "%.3f", s.storageUsedPct)
            "storage_free" -> "${s.storageFreeGb} GB"
            "media_title" -> m.title.ifBlank { "Not Playing" }
            "media_artist" -> m.artist.ifBlank { if (m.hasSession) "Unknown Artist" else "Tap play to resume" }
            "media_album" -> m.album.ifBlank { "—" }
            "media_state" -> when {
                m.isPlaying -> "NOW PLAYING"
                m.hasSession -> "PAUSED"
                else -> "STANDBY"
            }
            "media_play_icon" -> if (m.isPlaying) "❚❚" else "▶"
            "media_pct" -> String.format(Locale.US, "%.3f", m.progress)
            "media_pos" -> formatDuration(m.positionMs)
            "media_dur" -> formatDuration(m.durationMs)
            "media_app" -> m.packageName
            "state" -> {
                val stateKey = arg.orEmpty()
                if (s.toggleStates[stateKey] == true) "ON" else "OFF"
            }
            else -> ""
        }
    }

    private fun applyClockPreference(pattern: String, use12HourClock: Boolean?): String {
        return when (use12HourClock) {
            true -> pattern
                .replace("HH", "h")
                .replace("H", "h")
                .replace("hh", "h")
            false -> pattern
                .replace("hh", "HH")
                .replace("h", "HH")
                .replace(" a", "")
                .replace("a", "")
                .trim()
            null -> pattern
        }
    }

    private fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0:00"
        val totalSec = ms / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    private fun formatDate(date: Date, pattern: String): String {
        return runCatching {
            SimpleDateFormat(pattern, Locale.getDefault()).format(date)
        }.getOrElse {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
        }
    }
}
