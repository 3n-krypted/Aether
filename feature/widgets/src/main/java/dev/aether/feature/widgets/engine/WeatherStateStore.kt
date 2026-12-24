package dev.aether.feature.widgets.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.TimeZone
import kotlin.math.roundToInt

data class WeatherSnapshot(
    val tempC: Float? = null,
    val feelsLikeC: Float? = null,
    val highC: Float? = null,
    val lowC: Float? = null,
    val humidityPct: Int? = null,
    val windKmh: Float? = null,
    val weatherCode: Int = -1,
    val condition: String = "—",
    val icon: String = "☁",
    val city: String = "",
    val updatedAtMs: Long = 0L
)

object WeatherStateStore {

    private const val PREFS_NAME = "aether_weather_cache_v1"
    private const val TTL_MS = 30L * 60L * 1000L

    private const val KEY_TEMP = "temp_c"
    private const val KEY_FEELS = "feels_c"
    private const val KEY_HIGH = "high_c"
    private const val KEY_LOW = "low_c"
    private const val KEY_HUMIDITY = "humidity"
    private const val KEY_WIND = "wind_kmh"
    private const val KEY_CODE = "code"
    private const val KEY_CITY = "city"
    private const val KEY_LAT = "lat"
    private const val KEY_LON = "lon"
    private const val KEY_HAS_COORDS = "has_coords"
    private const val KEY_UPDATED = "updated_ms"

    @Volatile
    private var cached: WeatherSnapshot? = null

    fun readCached(context: Context): WeatherSnapshot {
        cached?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getLong(KEY_UPDATED, 0L)
        val code = prefs.getInt(KEY_CODE, -1)
        val (cond, icon) = decodeWmo(code)
        val snap = WeatherSnapshot(
            tempC = if (prefs.contains(KEY_TEMP)) prefs.getFloat(KEY_TEMP, 0f) else null,
            feelsLikeC = if (prefs.contains(KEY_FEELS)) prefs.getFloat(KEY_FEELS, 0f) else null,
            highC = if (prefs.contains(KEY_HIGH)) prefs.getFloat(KEY_HIGH, 0f) else null,
            lowC = if (prefs.contains(KEY_LOW)) prefs.getFloat(KEY_LOW, 0f) else null,
            humidityPct = if (prefs.contains(KEY_HUMIDITY)) prefs.getInt(KEY_HUMIDITY, 0) else null,
            windKmh = if (prefs.contains(KEY_WIND)) prefs.getFloat(KEY_WIND, 0f) else null,
            weatherCode = code,
            condition = cond,
            icon = icon,
            city = prefs.getString(KEY_CITY, "").orEmpty(),
            updatedAtMs = updated
        )
        cached = snap
        return snap
    }

    suspend fun refreshIfStale(
        context: Context,
        force: Boolean = false
    ): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val current = readCached(appContext)
        val now = System.currentTimeMillis()
        if (!force && current.updatedAtMs > 0L && (now - current.updatedAtMs) < TTL_MS) {
            return@withContext Result.success(current)
        }
        runCatching {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val (lat, lon, cityLabel) = resolveCoordinates(appContext, prefs)
            val snap = fetchOpenMeteo(lat, lon, cityLabel)
            saveSnapshot(appContext, snap, lat, lon)
            snap
        }
    }

    suspend fun setCityAndRefresh(
        context: Context,
        cityQuery: String
    ): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = cityQuery.trim()
            if (trimmed.isEmpty()) error("Enter a city name")
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
            val geoRaw = httpGet(geoUrl)
            val geoJson = JSONObject(geoRaw)
            val results = geoJson.optJSONArray("results")
                ?: error("City not found")
            if (results.length() == 0) error("City not found")
            val first = results.getJSONObject(0)
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val name = first.optString("name", trimmed).ifBlank { trimmed }
            val snap = fetchOpenMeteo(lat, lon, name)
            saveSnapshot(context.applicationContext, snap, lat, lon)
            snap
        }
    }

    private fun resolveCoordinates(
        context: Context,
        prefs: android.content.SharedPreferences
    ): Triple<Double, Double, String> {
        if (prefs.getBoolean(KEY_HAS_COORDS, false)) {
            val lat = prefs.getFloat(KEY_LAT, 14.5995f).toDouble()
            val lon = prefs.getFloat(KEY_LON, 120.9842f).toDouble()
            val city = prefs.getString(KEY_CITY, "").orEmpty()
            return Triple(lat, lon, city)
        }
        val loc = readLastKnownLocation(context)
        if (loc != null) {
            return Triple(loc.first, loc.second, "Local")
        }
        return defaultCoordsForTimezone()
    }

    @SuppressLint("MissingPermission")
    private fun readLastKnownLocation(context: Context): Pair<Double, Double>? {
        val granted = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
                LocationManager.GPS_PROVIDER
            )
            providers.firstNotNullOfOrNull { p ->
                runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            }?.let { it.latitude to it.longitude }
        }.getOrNull()
    }

    private fun defaultCoordsForTimezone(): Triple<Double, Double, String> {
        return when (TimeZone.getDefault().id) {
            "Asia/Manila" -> Triple(14.5995, 120.9842, "Manila")
            "Asia/Tokyo" -> Triple(35.6762, 139.6503, "Tokyo")
            "Asia/Singapore" -> Triple(1.3521, 103.8198, "Singapore")
            "Asia/Seoul" -> Triple(37.5665, 126.9780, "Seoul")
            "Asia/Hong_Kong" -> Triple(22.3193, 114.1694, "Hong Kong")
            "Asia/Bangkok" -> Triple(13.7563, 100.5018, "Bangkok")
            "Asia/Jakarta" -> Triple(-6.2088, 106.8456, "Jakarta")
            "Europe/London" -> Triple(51.5072, -0.1276, "London")
            "Europe/Paris" -> Triple(48.8566, 2.3522, "Paris")
            "Europe/Berlin" -> Triple(52.5200, 13.4050, "Berlin")
            "America/New_York" -> Triple(40.7128, -74.0060, "New York")
            "America/Los_Angeles" -> Triple(34.0522, -118.2437, "Los Angeles")
            "America/Chicago" -> Triple(41.8781, -87.6298, "Chicago")
            "Australia/Sydney" -> Triple(-33.8688, 151.2093, "Sydney")
            else -> Triple(14.5995, 120.9842, "Manila")
        }
    }

    private fun fetchOpenMeteo(lat: Double, lon: Double, cityLabel: String): WeatherSnapshot {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
            "&daily=temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=1"
        val raw = httpGet(url)
        val root = JSONObject(raw)
        val current = root.optJSONObject("current") ?: error("Missing weather data")
        val daily = root.optJSONObject("daily")
        val highArr = daily?.optJSONArray("temperature_2m_max")
        val lowArr = daily?.optJSONArray("temperature_2m_min")
        val code = current.optInt("weather_code", -1)
        val (cond, icon) = decodeWmo(code)

        return WeatherSnapshot(
            tempC = current.optDouble("temperature_2m", Double.NaN).takeUnless { it.isNaN() }?.toFloat(),
            feelsLikeC = current.optDouble("apparent_temperature", Double.NaN).takeUnless { it.isNaN() }?.toFloat(),
            highC = highArr?.optDouble(0, Double.NaN)?.takeUnless { it.isNaN() }?.toFloat(),
            lowC = lowArr?.optDouble(0, Double.NaN)?.takeUnless { it.isNaN() }?.toFloat(),
            humidityPct = current.optInt("relative_humidity_2m", -1).takeIf { it >= 0 },
            windKmh = current.optDouble("wind_speed_10m", Double.NaN).takeUnless { it.isNaN() }?.toFloat(),
            weatherCode = code,
            condition = cond,
            icon = icon,
            city = cityLabel,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "AetherWidgets/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Weather request failed (HTTP $code)")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun saveSnapshot(context: Context, snap: WeatherSnapshot, lat: Double, lon: Double) {
        cached = snap
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            snap.tempC?.let { putFloat(KEY_TEMP, it) }
            snap.feelsLikeC?.let { putFloat(KEY_FEELS, it) }
            snap.highC?.let { putFloat(KEY_HIGH, it) }
            snap.lowC?.let { putFloat(KEY_LOW, it) }
            snap.humidityPct?.let { putInt(KEY_HUMIDITY, it) }
            snap.windKmh?.let { putFloat(KEY_WIND, it) }
            putInt(KEY_CODE, snap.weatherCode)
            putString(KEY_CITY, snap.city)
            putFloat(KEY_LAT, lat.toFloat())
            putFloat(KEY_LON, lon.toFloat())
            putBoolean(KEY_HAS_COORDS, true)
            putLong(KEY_UPDATED, snap.updatedAtMs)
        }.apply()
    }

    private fun decodeWmo(code: Int): Pair<String, String> = when (code) {
        0 -> "Clear" to "☀"
        1 -> "Mostly Clear" to "🌤"
        2 -> "Partly Cloudy" to "⛅"
        3 -> "Overcast" to "☁"
        45, 48 -> "Foggy" to "🌫"
        51, 53, 55, 56, 57 -> "Drizzle" to "🌦"
        61, 63, 65, 66, 67 -> "Rain" to "🌧"
        71, 73, 75, 77 -> "Snow" to "❄"
        80, 81, 82 -> "Showers" to "🌦"
        85, 86 -> "Snow Showers" to "🌨"
        95, 96, 99 -> "Thunderstorm" to "⛈"
        else -> "—" to "☁"
    }

    fun formatTempC(temp: Float?): String = temp?.let { "${it.roundToInt()}°" } ?: "—"
    fun formatTempF(temp: Float?): String = temp?.let { "${((it * 9f / 5f) + 32f).roundToInt()}°" } ?: "—"
}
