package dev.aether.feature.widgets.engine

import android.app.ActivityManager
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import dev.aether.feature.widgets.media.MediaPlaybackSnapshot
import dev.aether.feature.widgets.media.MediaStateStore
import dev.aether.feature.widgets.media.NotificationSnapshot
import dev.aether.feature.widgets.schema.WidgetGlobal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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
    val toggleStates: Map<String, Boolean>,
    val isDarkMode: Boolean = true,
    val mediaVolumePct: Float = 0.5f,
    val cpuUsedPct: Float = 0f,
    val batteryPlugged: String = "Battery",
    val batteryVoltageV: Float? = null,
    val batteryHealth: String = "Good",
    val isPowerSave: Boolean = false,
    val ramUsedGb: Float = 0f,
    val ramFreeGb: Float = 0f,
    val ramTotalGb: Float = 0f,
    val storageTotalGb: Int = 0,
    val ringVolumePct: Float = 0.5f,
    val alarmVolumePct: Float = 0.5f,
    val ringerMode: String = "Normal",
    val brightnessPct: Float = 0.5f,
    val networkType: String = "Offline",
    val wifiConnected: Boolean = false,
    val airplaneMode: Boolean = false,
    val uptimeMs: Long = 0L,
    val weather: WeatherSnapshot = WeatherSnapshot(),
    val calendar: CalendarEventSnapshot = CalendarEventSnapshot(),
    val notifications: NotificationSnapshot = NotificationSnapshot()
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
        val pluggedInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val batteryPlugged = when (pluggedInt) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val batteryVoltageV = if (voltageMv > 0) voltageMv / 1000f else null
        val healthInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
        val batteryHealth = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }

        val isPowerSave = runCatching {
            (appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
        }.getOrDefault(false)

        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        var ramPct = 0f
        var ramUsedGb = 0f
        var ramFreeGb = 0f
        var ramTotalGb = 0f
        if (am != null) {
            runCatching {
                am.getMemoryInfo(memInfo)
                if (memInfo.totalMem > 0L) {
                    val used = (memInfo.totalMem - memInfo.availMem).coerceAtLeast(0L)
                    ramPct = (used.toFloat() / memInfo.totalMem.toFloat()).coerceIn(0f, 1f)
                    val gb = 1024f * 1024f * 1024f
                    ramUsedGb = used / gb
                    ramFreeGb = memInfo.availMem / gb
                    ramTotalGb = memInfo.totalMem / gb
                }
            }
        }

        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val storageUsedPct = if (stat != null && stat.totalBytes > 0L) {
            ((stat.totalBytes - stat.availableBytes).toFloat() / stat.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val storageFreeGb = if (stat != null) (stat.availableBytes / (1024L * 1024L * 1024L)).toInt() else 0
        val storageTotalGb = if (stat != null) (stat.totalBytes / (1024L * 1024L * 1024L)).toInt() else 0

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val rawNextAlarmMs = runCatching { alarmManager?.nextAlarmClock?.triggerTime }
            .getOrNull()
            ?.takeIf { it > 0L }
        @Suppress("DEPRECATION")
        val systemAlarmText = runCatching {
            Settings.System.getString(appContext.contentResolver, Settings.System.NEXT_ALARM_FORMATTED)
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        val nextAlarmEpochMs = resolveAccurateNextAlarmEpochMs(
            rawTriggerMs = rawNextAlarmMs,
            systemAlarmText = systemAlarmText,
            nowMs = System.currentTimeMillis()
        )

        val media = MediaStateStore.readSnapshot(appContext)
        val nightMask = appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isDarkMode = nightMask == Configuration.UI_MODE_NIGHT_YES
        val audio = runCatching {
            appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }.getOrNull()
        val mediaVolumePct = runCatching {
            if (audio != null) {
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                (audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
            } else 0.5f
        }.getOrDefault(0.5f)
        val ringVolumePct = runCatching {
            if (audio != null) {
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
                (audio.getStreamVolume(AudioManager.STREAM_RING).toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
            } else 0.5f
        }.getOrDefault(0.5f)
        val alarmVolumePct = runCatching {
            if (audio != null) {
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
                (audio.getStreamVolume(AudioManager.STREAM_ALARM).toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
            } else 0.5f
        }.getOrDefault(0.5f)
        val ringerMode = runCatching {
            when (audio?.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "Silent"
                AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                else -> "Normal"
            }
        }.getOrDefault("Normal")

        val brightnessPct = runCatching {
            val raw = Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            (raw / 255f).coerceIn(0f, 1f)
        }.getOrDefault(0.5f)

        val airplaneMode = runCatching {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        }.getOrDefault(false)

        var wifiConnected = false
        val networkType = runCatching {
            if (airplaneMode) return@runCatching "Airplane"
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching "Offline"
            val network = cm.activeNetwork ?: return@runCatching "Offline"
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                    wifiConnected = true
                    "Wi-Fi"
                }
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Connected"
            }
        }.getOrDefault("Offline")

        val uptimeMs = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L)
        val weather = runCatching { WeatherStateStore.readCached(appContext) }.getOrDefault(WeatherSnapshot())
        val calendar = runCatching { CalendarStateReader.readNextEvent(appContext) }.getOrDefault(CalendarEventSnapshot())
        val notifications = runCatching { MediaStateStore.readNotificationSnapshot(appContext) }.getOrDefault(NotificationSnapshot())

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
            toggleStates = toggleStates,
            isDarkMode = isDarkMode,
            mediaVolumePct = mediaVolumePct,
            batteryPlugged = batteryPlugged,
            batteryVoltageV = batteryVoltageV,
            batteryHealth = batteryHealth,
            isPowerSave = isPowerSave,
            ramUsedGb = ramUsedGb,
            ramFreeGb = ramFreeGb,
            ramTotalGb = ramTotalGb,
            storageTotalGb = storageTotalGb,
            ringVolumePct = ringVolumePct,
            alarmVolumePct = alarmVolumePct,
            ringerMode = ringerMode,
            brightnessPct = brightnessPct,
            networkType = networkType,
            wifiConnected = wifiConnected,
            airplaneMode = airplaneMode,
            uptimeMs = uptimeMs,
            weather = weather,
            calendar = calendar,
            notifications = notifications
        )
    }

    fun buildEvalContext(
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal> = emptyList(),
        canvasWidth: Float = 400f,
        canvasHeight: Float = 200f,
        use12HourClock: Boolean? = null
    ): FormulaEvaluator.EvalContext {
        val m = snapshot.media
        val mediaState = when {
            m.isPlaying -> "PLAYING"
            m.hasSession -> "PAUSED"
            else -> "NONE"
        }
        return FormulaEvaluator.EvalContext(
            now = snapshot.now,
            batteryLevel = snapshot.batteryLevel,
            batteryState = snapshot.batteryState,
            batteryTempC = snapshot.batteryTempC,
            isCharging = snapshot.isCharging,
            ramUsedPct = snapshot.ramUsedPct,
            cpuUsedPct = snapshot.cpuUsedPct,
            storageUsedPct = snapshot.storageUsedPct,
            storageFreeGb = snapshot.storageFreeGb,
            nextAlarmEpochMs = snapshot.nextAlarmEpochMs,
            isDarkMode = snapshot.isDarkMode,
            mediaVolumePct = snapshot.mediaVolumePct,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            use12HourClock = use12HourClock,
            mediaTitle = m.title,
            mediaArtist = m.artist,
            mediaAlbum = m.album,
            mediaState = mediaState,
            mediaProgress = m.progress,
            mediaPositionMs = m.positionMs,
            mediaDurationMs = m.durationMs,
            mediaPackage = m.packageName,
            globals = FormulaEvaluator.EvalContext.fromGlobalsList(globals, snapshot.toggleStates),
            toggleStates = snapshot.toggleStates
        )
    }

    fun resolveTemplate(
        template: String,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal> = emptyList(),
        canvasWidth: Float = 400f,
        canvasHeight: Float = 200f,
        use12HourClock: Boolean? = null
    ): String {
        val afterFormula = if (template.contains('$')) {
            val ctx = buildEvalContext(snapshot, globals, canvasWidth, canvasHeight, use12HourClock)
            FormulaEvaluator.evaluateString(template, ctx)
        } else {
            template
        }
        return resolveText(afterFormula, snapshot, use12HourClock)
    }

    fun resolveVisibility(
        visibleWhen: String?,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal> = emptyList(),
        canvasWidth: Float = 400f,
        canvasHeight: Float = 200f
    ): Boolean {
        if (visibleWhen.isNullOrBlank()) return true
        val resolvedTokens = resolveText(visibleWhen, snapshot)
        val ctx = buildEvalContext(snapshot, globals, canvasWidth, canvasHeight)
        return FormulaEvaluator.evaluateBool(resolvedTokens, ctx)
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

    fun resolveProgress(
        token: String?,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal> = emptyList(),
        canvasWidth: Float = 400f,
        canvasHeight: Float = 200f
    ): Float {
        if (token.isNullOrBlank()) return 1f
        val resolved = resolveTemplate(token, snapshot, globals, canvasWidth, canvasHeight).trim()
        return resolved.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f
    }

    fun resolveAngle(
        expr: String?,
        snapshot: SystemSnapshot,
        globals: List<WidgetGlobal> = emptyList(),
        canvasWidth: Float = 400f,
        canvasHeight: Float = 200f
    ): Float {
        if (expr.isNullOrBlank()) return 0f
        val resolved = resolveTemplate(expr, snapshot, globals, canvasWidth, canvasHeight).trim()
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
            "month_full" -> formatDate(s.now, "MMMM").uppercase(Locale.getDefault())
            "month_num" -> formatDate(s.now, "MM")
            "year" -> formatDate(s.now, "yyyy")
            "ampm" -> formatDate(s.now, "a").uppercase(Locale.getDefault())
            "greeting" -> when (hour24) {
                in 5..11 -> "Good Morning"
                in 12..17 -> "Good Afternoon"
                in 18..21 -> "Good Evening"
                else -> "Good Night"
            }
            "week_of_year" -> cal.get(Calendar.WEEK_OF_YEAR).toString()
            "days_left_year" -> (daysInYear - dayOfYear).coerceAtLeast(0).toString()
            "timezone" -> runCatching {
                TimeZone.getDefault().getDisplayName(false, TimeZone.SHORT, Locale.getDefault())
            }.getOrDefault("UTC")
            "timezone_id" -> runCatching { TimeZone.getDefault().id }.getOrDefault("UTC")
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
                    val effective12h = use12HourClock
                        ?: !android.text.format.DateFormat.is24HourFormat(appContext)
                    val pat = if (effective12h) "EEE h:mm a" else "EEE HH:mm"
                    formatDate(Date(ts), pat)
                } else {
                    "No alarm"
                }
            }
            "next_alarm_time" -> {
                val ts = s.nextAlarmEpochMs
                if (ts != null) {
                    val effective12h = use12HourClock
                        ?: !android.text.format.DateFormat.is24HourFormat(appContext)
                    val pat = if (effective12h) "h:mm a" else "HH:mm"
                    formatDate(Date(ts), pat)
                } else {
                    "—"
                }
            }
            "battery" -> s.batteryLevel.toString()
            "battery_full" -> "${s.batteryLevel}%"
            "battery_pct" -> String.format(Locale.US, "%.3f", s.batteryLevel / 100f)
            "battery_angle" -> String.format(Locale.US, "%.2f", (s.batteryLevel / 100f) * 360f)
            "battery_state" -> s.batteryState
            "battery_plugged" -> s.batteryPlugged
            "battery_temp" -> s.batteryTempC?.let { "${it.roundToInt()}°C" } ?: "—"
            "battery_temp_f" -> s.batteryTempC?.let { "${((it * 9f / 5f) + 32f).roundToInt()}°F" } ?: "—"
            "battery_voltage" -> s.batteryVoltageV?.let { String.format(Locale.US, "%.2fV", it) } ?: "—"
            "battery_health" -> s.batteryHealth
            "charging_symbol" -> if (s.isCharging) "⚡" else ""
            "power_save" -> if (s.isPowerSave) "On" else "Off"
            "device_model" -> Build.MODEL.orEmpty()
            "device_brand" -> Build.BRAND.orEmpty().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            "device_name" -> {
                val mfr = Build.MANUFACTURER.orEmpty().trim()
                val mdl = Build.MODEL.orEmpty().trim()
                if (mdl.startsWith(mfr, ignoreCase = true)) mdl
                else listOf(mfr.replaceFirstChar { it.titlecase(Locale.getDefault()) }, mdl).filter { it.isNotEmpty() }.joinToString(" ")
            }
            "android_version" -> "Android ${Build.VERSION.RELEASE}"
            "api_level" -> "API ${Build.VERSION.SDK_INT}"
            "uptime" -> formatUptime(s.uptimeMs)
            "ram_pct" -> String.format(Locale.US, "%.3f", s.ramUsedPct)
            "ram_used" -> "${(s.ramUsedPct * 100).toInt()}%"
            "ram_used_gb" -> String.format(Locale.US, "%.1f GB", s.ramUsedGb)
            "ram_free_gb" -> String.format(Locale.US, "%.1f GB", s.ramFreeGb)
            "ram_total_gb" -> String.format(Locale.US, "%.1f GB", s.ramTotalGb)
            "storage_pct" -> String.format(Locale.US, "%.3f", s.storageUsedPct)
            "storage_used" -> "${(s.storageUsedPct * 100).roundToInt()}%"
            "storage_free" -> "${s.storageFreeGb} GB"
            "storage_total" -> "${s.storageTotalGb} GB"
            "theme_mode" -> if (s.isDarkMode) "Dark" else "Light"
            "brightness" -> "${(s.brightnessPct * 100f).roundToInt()}%"
            "brightness_pct" -> String.format(Locale.US, "%.3f", s.brightnessPct)
            "ringer_mode" -> s.ringerMode
            "volume_media" -> "${(s.mediaVolumePct * 100f).roundToInt()}%"
            "volume_media_pct" -> String.format(Locale.US, "%.3f", s.mediaVolumePct)
            "volume_ring" -> "${(s.ringVolumePct * 100f).roundToInt()}%"
            "volume_alarm" -> "${(s.alarmVolumePct * 100f).roundToInt()}%"
            "network_type" -> s.networkType
            "wifi_state" -> if (s.wifiConnected) "Connected" else "Off"
            "airplane_mode" -> if (s.airplaneMode) "On" else "Off"
            "weather_temp" -> WeatherStateStore.formatTempC(s.weather.tempC)
            "weather_temp_f" -> WeatherStateStore.formatTempF(s.weather.tempC)
            "weather_feels" -> WeatherStateStore.formatTempC(s.weather.feelsLikeC)
            "weather_cond" -> s.weather.condition
            "weather_icon" -> s.weather.icon
            "weather_hi" -> WeatherStateStore.formatTempC(s.weather.highC)
            "weather_lo" -> WeatherStateStore.formatTempC(s.weather.lowC)
            "weather_humidity" -> s.weather.humidityPct?.let { "$it%" } ?: "—"
            "weather_wind" -> s.weather.windKmh?.let { "${it.roundToInt()} km/h" } ?: "—"
            "weather_city" -> s.weather.city.ifBlank { "Local" }
            "cal_title" -> when {
                !s.calendar.hasPermission -> "Grant Calendar"
                s.calendar.title.isNotBlank() -> s.calendar.title
                else -> "No events"
            }
            "cal_time" -> if (s.calendar.startMs > 0L) {
                val pat = if (use12HourClock == true) "h:mm a" else "HH:mm"
                formatDate(Date(s.calendar.startMs), pat)
            } else "—"
            "cal_date" -> if (s.calendar.startMs > 0L) {
                formatDate(Date(s.calendar.startMs), "EEE, MMM d")
            } else "—"
            "cal_location" -> s.calendar.location
            "cal_countdown" -> formatEventCountdown(s.calendar.startMs, s.now.time)
            "notif_count" -> s.notifications.count.toString()
            "notif_title" -> s.notifications.latestTitle.ifBlank {
                if (s.notifications.count > 0) "${s.notifications.count} unread" else "No notifications"
            }
            "notif_app" -> s.notifications.latestApp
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

    private fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0:00"
        val totalSec = ms / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    private fun formatUptime(ms: Long): String {
        if (ms <= 0L) return "0m"
        val totalMinutes = ms / 60_000L
        val days = totalMinutes / (60L * 24L)
        val hours = (totalMinutes % (60L * 24L)) / 60L
        val mins = totalMinutes % 60L
        return when {
            days > 0L -> "${days}d ${hours}h"
            hours > 0L -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }

    private fun formatEventCountdown(startMs: Long, nowMs: Long): String {
        if (startMs <= 0L) return "—"
        val diffMin = ((startMs - nowMs) / 60_000L)
        return when {
            diffMin <= 0L -> "Now"
            diffMin < 60L -> "in ${diffMin}m"
            diffMin < 24L * 60L -> "in ${diffMin / 60L}h"
            diffMin < 48L * 60L -> "Tomorrow"
            else -> "in ${diffMin / (24L * 60L)}d"
        }
    }

    private fun formatDate(date: Date, pattern: String): String {
        return runCatching {
            SimpleDateFormat(pattern, Locale.getDefault()).format(date)
        }.getOrElse {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
        }
    }

    companion object {
        internal fun applyClockPreference(pattern: String, use12HourClock: Boolean?): String {
            if (use12HourClock == null) return pattern
            val result = StringBuilder(pattern.length)
            var i = 0
            while (i < pattern.length) {
                val ch = pattern[i]
                if (ch == '\'') {
                    // Preserve quoted literal sections verbatim (handling '' escaped quotes).
                    result.append(ch)
                    i++
                    while (i < pattern.length) {
                        val q = pattern[i]
                        result.append(q)
                        i++
                        if (q == '\'') {
                            if (i < pattern.length && pattern[i] == '\'') {
                                result.append(pattern[i])
                                i++
                            } else {
                                break
                            }
                        }
                    }
                    continue
                }
                if (use12HourClock) {
                    if (ch == 'H' || ch == 'h') {
                        while (i < pattern.length && pattern[i] == ch) i++
                        result.append('h')
                        continue
                    }
                } else {
                    if (ch == 'h') {
                        while (i < pattern.length && pattern[i] == 'h') i++
                        result.append("HH")
                        continue
                    }
                    if (ch == 'a') {
                        var end = i
                        while (end < pattern.length && pattern[end] == 'a') end++
                        val prevChar = if (i > 0) pattern[i - 1] else null
                        val nextChar = if (end < pattern.length) pattern[end] else null
                        val validBefore = prevChar == null || prevChar.isWhitespace() || prevChar == '\u00A0' ||
                            prevChar in ":.-/,msS'"
                        val validAfter = nextChar == null || nextChar.isWhitespace() || nextChar == '\u00A0' ||
                            nextChar in ":.-/,'"
                        if (validBefore && validAfter) {
                            if (result.isNotEmpty() && (result[result.length - 1] == ' ' || result[result.length - 1] == '\u00A0')) {
                                result.deleteCharAt(result.length - 1)
                            }
                            i = end
                            continue
                        }
                        result.append(pattern, i, end)
                        i = end
                        continue
                    }
                }
                result.append(ch)
                i++
            }
            return result.toString().replace(Regex("\\s{2,}"), " ").trim()
        }

        private val SYSTEM_ALARM_TIME_REGEX =
            Regex("""(?:^|\s)(\d{1,2}):(\d{2})(?:\s*([AaPp]\.?[Mm]\.?))?$""")

        internal fun resolveAccurateNextAlarmEpochMs(
            rawTriggerMs: Long?,
            systemAlarmText: String?,
            nowMs: Long,
            timeZone: TimeZone = TimeZone.getDefault(),
            locale: Locale = Locale.getDefault()
        ): Long? {
            val parsedSystemMs = parseSystemNextAlarmEpochMs(systemAlarmText, nowMs, timeZone, locale)
            if (parsedSystemMs != null) {
                if (rawTriggerMs == null) return parsedSystemMs
                val deltaMs = parsedSystemMs - rawTriggerMs
                // HyperOS com.android.deskclock registers ALARM_ARRIVING (-60m) and
                // ALARM_ARRIVING_TRANSPARENT (-15m) ahead of the real ALARM_ALERT.
                if (deltaMs in 60_000L..10_800_000L) {
                    return parsedSystemMs
                }
            }
            return rawTriggerMs
        }

        internal fun parseSystemNextAlarmEpochMs(
            text: String?,
            nowMs: Long,
            timeZone: TimeZone = TimeZone.getDefault(),
            locale: Locale = Locale.getDefault()
        ): Long? {
            val raw = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val match = SYSTEM_ALARM_TIME_REGEX.find(raw) ?: return null
            var hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].toIntOrNull() ?: return null
            if (minute !in 0..59) return null
            val amPmRaw = match.groupValues[3].replace(".", "").lowercase(Locale.US)
            if (amPmRaw.isNotEmpty()) {
                if (hour !in 1..12) return null
                hour = when (amPmRaw) {
                    "am" -> if (hour == 12) 0 else hour
                    "pm" -> if (hour == 12) 12 else hour + 12
                    else -> return null
                }
            } else if (hour !in 0..23) {
                return null
            }

            val prefix = raw.substring(0, match.range.first).trim().trimEnd(',', '.', '·')
            val targetDow = if (prefix.isNotEmpty()) parseDayOfWeekToken(prefix, locale) else null
            if (prefix.isNotEmpty() && targetDow == null) return null

            val cal = Calendar.getInstance(timeZone, locale).apply {
                timeInMillis = nowMs
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
            }
            val threshold = nowMs - 60_000L
            for (dayOffset in 0..7) {
                val candidate = (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                }
                if (targetDow != null && candidate.get(Calendar.DAY_OF_WEEK) != targetDow) continue
                if (candidate.timeInMillis >= threshold) {
                    return candidate.timeInMillis
                }
            }
            return null
        }

        private fun parseDayOfWeekToken(token: String, locale: Locale): Int? {
            val clean = token.trim().trimEnd('.').lowercase(locale)
            val locales = listOf(locale, Locale.US).distinct()
            for (loc in locales) {
                val cal = Calendar.getInstance(loc)
                for (dow in Calendar.SUNDAY..Calendar.SATURDAY) {
                    cal.set(Calendar.DAY_OF_WEEK, dow)
                    val shortName = cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, loc)
                        ?.trim()?.trimEnd('.')?.lowercase(loc)
                    val longName = cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, loc)
                        ?.trim()?.trimEnd('.')?.lowercase(loc)
                    if (clean == shortName || clean == longName) return dow
                }
            }
            return null
        }
    }
}
