package dev.aether.feature.widgets.engine

import dev.aether.feature.widgets.schema.WidgetGlobal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin evaluator for Kustom-style `$...$` formulas and `{{...}}` tokens.
 * Avoids Android framework color APIs so JVM unit tests run cleanly without Robolectric.
 */
object FormulaEvaluator {

    data class DailyEvalItem(
        val dayShort: String = "",
        val highC: Float? = null,
        val lowC: Float? = null,
        val condition: String = "",
        val icon: String = ""
    )

    data class CalendarEvalItem(
        val title: String = "",
        val startMs: Long = 0L,
        val location: String = ""
    )

    data class EvalContext(
        val now: Date = Date(),
        val batteryLevel: Int = 100,
        val batteryState: String = "Discharging",
        val batteryTempC: Float? = null,
        val isCharging: Boolean = false,
        val batteryPlugged: String = "Battery",
        val batteryVoltageV: Float? = null,
        val batteryHealth: String = "Good",
        val isPowerSave: Boolean = false,
        val ramUsedPct: Float = 0f,
        val ramUsedGb: Float = 0f,
        val ramFreeGb: Float = 0f,
        val ramTotalGb: Float = 0f,
        val cpuUsedPct: Float = 0f,
        val storageUsedPct: Float = 0f,
        val storageFreeGb: Int = 0,
        val storageTotalGb: Int = 0,
        val nextAlarmEpochMs: Long? = null,
        val isDarkMode: Boolean = true,
        val mediaVolumePct: Float = 0.5f,
        val ringVolumePct: Float = 0.5f,
        val alarmVolumePct: Float = 0.5f,
        val ringerMode: String = "Normal",
        val brightnessPct: Float = 0.5f,
        val refreshRateHz: Int? = null,
        val uptimeMs: Long = 0L,
        val networkType: String = "Offline",
        val wifiConnected: Boolean = false,
        val wifiSsid: String = "",
        val wifiRssiDbm: Int? = null,
        val btDeviceName: String = "",
        val btDeviceBatteryPct: Int? = null,
        val canvasWidth: Float = 400f,
        val canvasHeight: Float = 200f,
        val use12HourClock: Boolean? = null,
        val mediaTitle: String = "",
        val mediaArtist: String = "",
        val mediaAlbum: String = "",
        val mediaState: String = "NONE", // "PLAYING" | "PAUSED" | "STOPPED" | "NONE"
        val mediaProgress: Float = 0f,
        val mediaPositionMs: Long = 0L,
        val mediaDurationMs: Long = 0L,
        val mediaPackage: String = "",
        val wifiEnabled: Boolean = false,
        val bluetoothEnabled: Boolean = false,
        val mobileDataEnabled: Boolean = false,
        val airplaneMode: Boolean = false,
        val flashlightEnabled: Boolean = false,
        val dndEnabled: Boolean = false,
        val autoRotateEnabled: Boolean = false,
        val locationEnabled: Boolean = false,
        val nfcEnabled: Boolean = false,
        val autoBrightnessEnabled: Boolean = false,
        val weatherTempC: Float? = null,
        val weatherFeelsC: Float? = null,
        val weatherHighC: Float? = null,
        val weatherLowC: Float? = null,
        val weatherHumidityPct: Int? = null,
        val weatherWindKmh: Float? = null,
        val weatherCond: String = "",
        val weatherIcon: String = "",
        val weatherCity: String = "",
        val weatherAqi: Int? = null,
        val sunriseEpochMs: Long? = null,
        val sunsetEpochMs: Long? = null,
        val dailyForecasts: List<DailyEvalItem> = emptyList(),
        val calendarEvents: List<CalendarEvalItem> = emptyList(),
        val notifCount: Int = 0,
        val notifTitle: String = "",
        val notifApp: String = "",
        val animT: Float = 1f,
        val globals: Map<String, String> = emptyMap(),
        val toggleStates: Map<String, Boolean> = emptyMap(),
        val cycleStates: Map<String, Int> = emptyMap(),
        val locals: MutableMap<String, String> = mutableMapOf()
    ) {
        companion object {
            fun fromGlobalsList(
                globals: List<WidgetGlobal>,
                toggleStates: Map<String, Boolean> = emptyMap()
            ): Map<String, String> {
                if (globals.isEmpty()) return emptyMap()
                val out = LinkedHashMap<String, String>(globals.size)
                for (g in globals) {
                    val key = g.name.trim().lowercase(Locale.US)
                    if (key.isEmpty()) continue
                    if (g.type.equals("switch", ignoreCase = true) && toggleStates.containsKey(g.name)) {
                        out[key] = if (toggleStates[g.name] == true) "1" else "0"
                    } else if (g.type.equals("switch", ignoreCase = true) && toggleStates.containsKey(key)) {
                        out[key] = if (toggleStates[key] == true) "1" else "0"
                    } else {
                        out[key] = g.value
                    }
                }
                return out
            }
        }
    }

    private val dollarRegex = Regex("\\\$([^\\$]+)\\\$")

    fun containsFormula(input: String): Boolean = input.contains('$')

    fun evaluateString(input: String, ctx: EvalContext, depth: Int = 0): String {
        if (input.isEmpty() || !input.contains('$')) return input
        if (depth > 4) return ""
        return dollarRegex.replace(input) { match ->
            val expr = match.groupValues[1].trim()
            if (expr.isEmpty()) "" else evalExpr(expr, ctx, depth + 1)
        }
    }

    fun evaluateFloat(input: String, ctx: EvalContext): Float? {
        val raw = evaluateString(input, ctx).trim()
        raw.toFloatOrNull()?.let { return it }
        // If bare expression without $...$
        if (!input.contains('$') && input.any { it in "+-*/%()" || it == '(' }) {
            return evalExpr(input.trim(), ctx, 1).toFloatOrNull()
        }
        return null
    }

    fun evaluateBool(input: String, ctx: EvalContext): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return true
        val evaluated = if (trimmed.contains('$')) {
            evaluateString(trimmed, ctx)
        } else {
            val lower = trimmed.lowercase(Locale.US)
            if (lower.startsWith("if(") || lower.contains("=") || lower.contains("<") || lower.contains(">")) {
                evalExpr(trimmed, ctx, 1)
            } else {
                trimmed
            }
        }.trim()

        val upper = evaluated.uppercase(Locale.US)
        return when (upper) {
            "", "0", "0.0", "FALSE", "NEVER", "REMOVE", "OFF", "NO" -> false
            "1", "TRUE", "ALWAYS", "VISIBLE", "ON", "YES" -> true
            else -> evaluated.toFloatOrNull()?.let { it != 0f } ?: true
        }
    }

    fun isStaticOnly(input: String): Boolean {
        val lower = input.lowercase(Locale.US)
        val dynamicFuncs = listOf("df(", "mi(", "bi(", "rm(", "si(", "ni(", "wi(", "wf(", "nc(", "st(", "cy(", "ci(", "ai(", "aq(", "tf(", "anim(", "lerpcolor(")
        return dynamicFuncs.none { lower.contains(it) } && !input.contains("{{")
    }

    internal fun evalExpr(expr: String, ctx: EvalContext, depth: Int): String {
        if (depth > 6) return ""
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            val parser = ExprParser(trimmed, ctx, depth)
            parser.parseOr()
        }.getOrElse { trimmed }
    }

    private class ExprParser(
        private val src: String,
        private val ctx: EvalContext,
        private val depth: Int
    ) {
        private var pos = 0

        fun parseOr(): String {
            var left = parseAnd()
            while (true) {
                skipWs()
                if (peek() == '|') {
                    pos++
                    if (peek() == '|') pos++
                    val right = parseAnd()
                    left = if (isTruthy(left) || isTruthy(right)) "1" else "0"
                } else break
            }
            return left
        }

        private fun parseAnd(): String {
            var left = parseCompare()
            while (true) {
                skipWs()
                if (peek() == '&') {
                    pos++
                    if (peek() == '&') pos++
                    val right = parseCompare()
                    left = if (isTruthy(left) && isTruthy(right)) "1" else "0"
                } else break
            }
            return left
        }

        private fun parseCompare(): String {
            var left = parseAddSub()
            while (true) {
                skipWs()
                val op = when {
                    startsWith("!=") -> "!=".also { pos += 2 }
                    startsWith("<>") -> "!=".also { pos += 2 }
                    startsWith("==") -> "=".also { pos += 2 }
                    startsWith("<=") -> "<=".also { pos += 2 }
                    startsWith(">=") -> ">=".also { pos += 2 }
                    startsWith("=") -> "=".also { pos += 1 }
                    startsWith("<") -> "<".also { pos += 1 }
                    startsWith(">") -> ">".also { pos += 1 }
                    else -> break
                }
                val right = parseAddSub()
                left = if (compareValues(left, right, op)) "1" else "0"
            }
            return left
        }

        private fun parseAddSub(): String {
            var left = parseMulDiv()
            while (true) {
                skipWs()
                val ch = peek()
                if (ch == '+' || ch == '-') {
                    pos++
                    val right = parseMulDiv()
                    val ln = left.toDoubleOrNull()
                    val rn = right.toDoubleOrNull()
                    left = if (ch == '+') {
                        if (ln != null && rn != null && !left.startsWith("#") && !right.startsWith("#")) {
                            formatNumber(ln + rn)
                        } else {
                            left + right
                        }
                    } else {
                        if (ln != null && rn != null) formatNumber(ln - rn) else left
                    }
                } else break
            }
            return left
        }

        private fun parseMulDiv(): String {
            var left = parseUnary()
            while (true) {
                skipWs()
                val ch = peek()
                if (ch == '*' || ch == '/' || ch == '%') {
                    pos++
                    val right = parseUnary()
                    val ln = left.toDoubleOrNull() ?: return left
                    val rn = right.toDoubleOrNull() ?: return left
                    left = when (ch) {
                        '*' -> formatNumber(ln * rn)
                        '/' -> if (rn == 0.0) "0" else formatNumber(ln / rn)
                        '%' -> if (rn == 0.0) "0" else formatNumber(ln % rn)
                        else -> left
                    }
                } else break
            }
            return left
        }

        private fun parseUnary(): String {
            skipWs()
            if (peek() == '-') {
                pos++
                val v = parseUnary()
                val n = v.toDoubleOrNull()
                return if (n != null) formatNumber(-n) else "-$v"
            }
            if (peek() == '+') {
                pos++
                return parseUnary()
            }
            if (peek() == '!') {
                pos++
                val v = parseUnary()
                return if (isTruthy(v)) "0" else "1"
            }
            return parsePrimary()
        }

        private fun parsePrimary(): String {
            skipWs()
            val ch = peek() ?: return ""
            if (ch == '(') {
                pos++
                val v = parseOr()
                skipWs()
                if (peek() == ')') pos++
                return v
            }
            if (ch == '"' || ch == '\'') {
                return readQuoted(ch)
            }
            // Hex color literal #RGB / #RRGGBB / #AARRGGBB
            if (ch == '#') {
                val start = pos
                pos++
                while (pos < src.length && isHexChar(src[pos])) pos++
                return src.substring(start, pos)
            }
            // Number literal
            if (ch.isDigit() || (ch == '.' && pos + 1 < src.length && src[pos + 1].isDigit())) {
                val start = pos
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                return src.substring(start, pos)
            }
            // Identifier or function call
            if (ch.isLetter() || ch == '_') {
                val start = pos
                while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_' || src[pos] == '-' || src[pos] == ':')) pos++
                val ident = src.substring(start, pos)
                skipWs()
                if (peek() == '(') {
                    val rawArgs = readBalancedArgs()
                    return callFunction(ident.lowercase(Locale.US), rawArgs, ctx, depth)
                }
                return ident
            }
            pos++
            return ch.toString()
        }

        private fun readQuoted(quote: Char): String {
            pos++ // skip opening quote
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '\\' && pos < src.length) {
                    sb.append(src[pos++])
                } else if (c == quote) {
                    break
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readBalancedArgs(): List<String> {
            pos++ // skip '('
            val args = mutableListOf<String>()
            val sb = StringBuilder()
            var depthParen = 0
            var inQuote = false
            var quoteChar = '"'
            while (pos < src.length) {
                val c = src[pos++]
                if (inQuote) {
                    sb.append(c)
                    if (c == quoteChar) inQuote = false
                } else {
                    when (c) {
                        '"', '\'' -> {
                            inQuote = true
                            quoteChar = c
                            sb.append(c)
                        }
                        '(' -> {
                            depthParen++
                            sb.append(c)
                        }
                        ')' -> {
                            if (depthParen == 0) {
                                val last = sb.toString().trim()
                                if (last.isNotEmpty() || args.isNotEmpty()) args.add(last)
                                return args
                            } else {
                                depthParen--
                                sb.append(c)
                            }
                        }
                        ',' -> {
                            if (depthParen == 0) {
                                args.add(sb.toString().trim())
                                sb.setLength(0)
                            } else {
                                sb.append(c)
                            }
                        }
                        else -> sb.append(c)
                    }
                }
            }
            val tail = sb.toString().trim()
            if (tail.isNotEmpty()) args.add(tail)
            return args
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = if (pos < src.length) src[pos] else null

        private fun startsWith(token: String): Boolean =
            src.startsWith(token, pos)
    }

    private fun callFunction(name: String, rawArgs: List<String>, ctx: EvalContext, depth: Int): String {
        fun ev(idx: Int): String = rawArgs.getOrNull(idx)?.let { evalExpr(it, ctx, depth + 1) }.orEmpty()
        fun evNum(idx: Int, fallback: Double = 0.0): Double = ev(idx).toDoubleOrNull() ?: fallback

        return when (name) {
            "if" -> {
                var i = 0
                while (i + 1 < rawArgs.size) {
                    val cond = ev(i)
                    if (isTruthy(cond)) return ev(i + 1)
                    i += 2
                }
                if (i < rawArgs.size) ev(i) else ""
            }

            "gv" -> {
                val key = ev(0).trim().lowercase(Locale.US)
                val raw = ctx.globals[key] ?: return ""
                if (raw.contains('$')) evaluateString(raw, ctx, depth + 1) else raw
            }

            "lv" -> {
                val key = ev(0).trim().lowercase(Locale.US)
                if (rawArgs.size >= 2) {
                    val value = ev(1)
                    ctx.locals[key] = value
                    value
                } else {
                    ctx.locals[key].orEmpty()
                }
            }

            "mu" -> {
                val op = ev(0).lowercase(Locale.US)
                val a = evNum(1)
                when (op) {
                    "sin" -> formatNumber(sin(Math.toRadians(a)))
                    "cos" -> formatNumber(cos(Math.toRadians(a)))
                    "floor" -> formatNumber(floor(a))
                    "ceil" -> formatNumber(ceil(a))
                    "round" -> formatNumber(a.roundToInt().toDouble())
                    "abs" -> formatNumber(abs(a))
                    "sqrt" -> if (a < 0.0) "0" else formatNumber(sqrt(a))
                    "pow" -> formatNumber(a.pow(evNum(2, 1.0)))
                    "min" -> formatNumber(min(a, evNum(2, a)))
                    "max" -> formatNumber(max(a, evNum(2, a)))
                    "rnd" -> {
                        val lo = a.roundToInt()
                        val hi = evNum(2, 100.0).roundToInt()
                        if (hi <= lo) lo.toString() else ((lo + hi) / 2).toString()
                    }
                    else -> formatNumber(a)
                }
            }

            "tc" -> {
                val mode = ev(0).lowercase(Locale.US)
                val text = ev(1)
                when (mode) {
                    "up" -> text.uppercase(Locale.getDefault())
                    "low" -> text.lowercase(Locale.getDefault())
                    "cap" -> text.split(' ').joinToString(" ") { w ->
                        w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
                    }
                    "len" -> text.length.toString()
                    "ell" -> {
                        val maxLen = evNum(2, 20.0).roundToInt().coerceAtLeast(1)
                        if (text.length <= maxLen) text else text.take((maxLen - 1).coerceAtLeast(1)) + "…"
                    }
                    "cut" -> {
                        val start = evNum(2, 0.0).roundToInt().coerceAtLeast(0)
                        if (start >= text.length) ""
                        else {
                            val len = rawArgs.getOrNull(3)?.let { evalExpr(it, ctx, depth + 1).toIntOrNull() }
                            if (len == null) text.substring(start)
                            else text.substring(start, (start + len.coerceAtLeast(0)).coerceAtMost(text.length))
                        }
                    }
                    "split" -> {
                        val sep = ev(2)
                        val idx = evNum(3, 0.0).roundToInt()
                        if (sep.isEmpty()) text else text.split(sep).getOrNull(idx).orEmpty()
                    }
                    else -> text
                }
            }

            "ce" -> {
                val baseColor = parseArgb(ev(0)) ?: return ev(0)
                val mode = ev(1).lowercase(Locale.US)
                when (mode) {
                    "alpha" -> {
                        val pct = evNum(2, 100.0).coerceIn(0.0, 100.0)
                        val a = ((pct / 100.0) * 255.0).roundToInt().coerceIn(0, 255)
                        formatArgb(a, (baseColor ushr 16) and 0xFF, (baseColor ushr 8) and 0xFF, baseColor and 0xFF)
                    }
                    "sat" -> {
                        val pct = evNum(2, 50.0).coerceIn(0.0, 100.0)
                        val hsv = argbToHsv(baseColor)
                        hsv[1] = (pct / 100.0).toFloat()
                        hsvToArgbHex((baseColor ushr 24) and 0xFF, hsv)
                    }
                    "lum" -> {
                        val pct = evNum(2, 50.0).coerceIn(0.0, 100.0)
                        val hsv = argbToHsv(baseColor)
                        hsv[2] = (pct / 100.0).toFloat()
                        hsvToArgbHex((baseColor ushr 24) and 0xFF, hsv)
                    }
                    "invert" -> {
                        val a = (baseColor ushr 24) and 0xFF
                        val r = 255 - ((baseColor ushr 16) and 0xFF)
                        val g = 255 - ((baseColor ushr 8) and 0xFF)
                        val b = 255 - (baseColor and 0xFF)
                        formatArgb(a, r, g, b)
                    }
                    else -> formatArgb(
                        (baseColor ushr 24) and 0xFF,
                        (baseColor ushr 16) and 0xFF,
                        (baseColor ushr 8) and 0xFF,
                        baseColor and 0xFF
                    )
                }
            }

            "cm" -> {
                val a = evNum(0, 255.0).roundToInt().coerceIn(0, 255)
                val r = evNum(1, 0.0).roundToInt().coerceIn(0, 255)
                val g = evNum(2, 0.0).roundToInt().coerceIn(0, 255)
                val b = evNum(3, 0.0).roundToInt().coerceIn(0, 255)
                formatArgb(a, r, g, b)
            }

            "df" -> {
                val pattern = ev(0).ifBlank { "HH:mm" }
                val clean = pattern.replace("'", "")
                runCatching {
                    SimpleDateFormat(clean, Locale.getDefault()).format(ctx.now)
                }.getOrElse {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(ctx.now)
                }
            }

            "tf" -> {
                val rawVal = evNum(0, 0.0)
                val pattern = ev(1).lowercase(Locale.US)
                // Kustom passes seconds for mi(pos)/mi(len) or minutes/seconds depending on source
                val totalSeconds = if (rawVal > 86_400.0) (rawVal / 1000.0).roundToInt() else rawVal.roundToInt().coerceAtLeast(0)
                val hrs = totalSeconds / 3600
                val mins = (totalSeconds % 3600) / 60
                val secs = totalSeconds % 60
                when {
                    pattern == "h" -> hrs.toString()
                    pattern == "m" -> (totalSeconds / 60).toString()
                    pattern == "s" -> totalSeconds.toString()
                    pattern.contains("hh") -> String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
                    else -> String.format(Locale.US, "%02d:%02d", mins, secs)
                }
            }

            "bi" -> {
                when (ev(0).lowercase(Locale.US)) {
                    "level" -> ctx.batteryLevel.toString()
                    "status" -> ctx.batteryState
                    "temp" -> ctx.batteryTempC?.roundToInt()?.toString() ?: "0"
                    "charging" -> if (ctx.isCharging) "1" else "0"
                    "plugged" -> ctx.batteryPlugged
                    "voltage" -> ctx.batteryVoltageV?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()
                    "health" -> ctx.batteryHealth
                    "fullempty" -> if (ctx.isCharging) "3600" else "28800"
                    else -> ctx.batteryLevel.toString()
                }
            }

            "mi" -> {
                when (ev(0).lowercase(Locale.US)) {
                    "title" -> ctx.mediaTitle
                    "artist" -> ctx.mediaArtist
                    "album" -> ctx.mediaAlbum
                    "state" -> ctx.mediaState.uppercase(Locale.US)
                    "percent" -> (ctx.mediaProgress * 100f).roundToInt().toString()
                    "pos" -> (ctx.mediaPositionMs / 1000L).toString()
                    "len" -> (ctx.mediaDurationMs / 1000L).toString()
                    "cover" -> "{{media_art}}"
                    "package" -> ctx.mediaPackage
                    "vol" -> (ctx.mediaVolumePct * 100f).roundToInt().toString()
                    else -> ""
                }
            }

            "si" -> {
                when (ev(0).lowercase(Locale.US)) {
                    "darkmode" -> if (ctx.isDarkMode) "1" else "0"
                    "brightness" -> (ctx.brightnessPct * 100f).roundToInt().toString()
                    "ringer" -> ctx.ringerMode
                    "vol_ring" -> (ctx.ringVolumePct * 100f).roundToInt().toString()
                    "vol_alarm" -> (ctx.alarmVolumePct * 100f).roundToInt().toString()
                    "refresh_rate" -> ctx.refreshRateHz?.toString().orEmpty()
                    "powersave" -> if (ctx.isPowerSave) "1" else "0"
                    "uptime" -> (ctx.uptimeMs / 60_000L).toString()
                    "rwidth" -> ctx.canvasWidth.roundToInt().toString()
                    "rheight" -> ctx.canvasHeight.roundToInt().toString()
                    "alarm" -> ctx.nextAlarmEpochMs?.let {
                        SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(Date(it))
                    }.orEmpty()
                    "alarmt" -> ctx.nextAlarmEpochMs?.let {
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it))
                    }.orEmpty()
                    "pkgname" -> {
                        val pkg = ev(1)
                        pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                    }
                    "sysca1" -> if (ctx.isDarkMode) "#FF5AC8FA" else "#FF007AFF"
                    "syscn1" -> if (ctx.isDarkMode) "#FF1C1C1E" else "#FFF2F2F7"
                    "wpcolor1" -> if (ctx.isDarkMode) "#FF2C2C2E" else "#FFD1D1D6"
                    else -> ""
                }
            }

            "rm" -> {
                val arg = ev(0).lowercase(Locale.US)
                when {
                    arg.contains("mtot") -> formatNumber(ctx.ramTotalGb.toDouble())
                    arg.contains("mfree") -> formatNumber(ctx.ramFreeGb.toDouble())
                    arg.contains("mused") || arg.contains("mem") -> (ctx.ramUsedPct * 100f).roundToInt().toString()
                    arg.contains("fstot") -> ctx.storageTotalGb.toString()
                    arg.contains("fsused") -> (ctx.storageUsedPct * 100f).roundToInt().toString()
                    arg.contains("fsfree") || arg.contains("free") -> ctx.storageFreeGb.toString()
                    arg.contains("cused") -> (ctx.cpuUsedPct * 100f).roundToInt().toString()
                    arg.contains("csys") -> ((ctx.cpuUsedPct * 0.4f) * 100f).roundToInt().toString()
                    else -> (ctx.ramUsedPct * 100f).roundToInt().toString()
                }
            }

            "anim" -> formatNumber(ctx.animT.toDouble())

            "lerp" -> {
                val from = evNum(0, 0.0)
                val to = evNum(1, 0.0)
                val t = evNum(2, ctx.animT.toDouble()).coerceIn(0.0, 1.0)
                formatNumber(from + (to - from) * t)
            }

            "lerpcolor" -> {
                val c1 = parseArgb(ev(0)) ?: 0xFF000000.toInt()
                val c2 = parseArgb(ev(1)) ?: 0xFFFFFFFF.toInt()
                val t = evNum(2, ctx.animT.toDouble()).coerceIn(0.0, 1.0)
                val a1 = (c1 ushr 24) and 0xFF
                val r1 = (c1 ushr 16) and 0xFF
                val g1 = (c1 ushr 8) and 0xFF
                val b1 = c1 and 0xFF
                val a2 = (c2 ushr 24) and 0xFF
                val r2 = (c2 ushr 16) and 0xFF
                val g2 = (c2 ushr 8) and 0xFF
                val b2 = c2 and 0xFF
                formatArgb(
                    (a1 + (a2 - a1) * t).roundToInt(),
                    (r1 + (r2 - r1) * t).roundToInt(),
                    (g1 + (g2 - g1) * t).roundToInt(),
                    (b1 + (b2 - b1) * t).roundToInt()
                )
            }

            "nc" -> {
                when (ev(0).lowercase(Locale.US)) {
                    "wifi" -> if (ctx.wifiEnabled) "1" else "0"
                    "wifi_connected" -> if (ctx.wifiConnected) "1" else "0"
                    "network_type" -> ctx.networkType
                    "ssid" -> ctx.wifiSsid
                    "rssi" -> ctx.wifiRssiDbm?.toString().orEmpty()
                    "bt", "bluetooth" -> if (ctx.bluetoothEnabled) "1" else "0"
                    "bt_name" -> ctx.btDeviceName
                    "bt_battery" -> ctx.btDeviceBatteryPct?.toString().orEmpty()
                    "data", "mobile_data" -> if (ctx.mobileDataEnabled) "1" else "0"
                    "airplane" -> if (ctx.airplaneMode) "1" else "0"
                    "flashlight", "torch" -> if (ctx.flashlightEnabled) "1" else "0"
                    "dnd", "zen" -> if (ctx.dndEnabled) "1" else "0"
                    "dark", "dark_mode" -> if (ctx.isDarkMode) "1" else "0"
                    "powersave", "power_save" -> if (ctx.isPowerSave) "1" else "0"
                    "autorotate", "auto_rotate" -> if (ctx.autoRotateEnabled) "1" else "0"
                    "location", "gps" -> if (ctx.locationEnabled) "1" else "0"
                    "nfc" -> if (ctx.nfcEnabled) "1" else "0"
                    "autobrightness", "auto_brightness" -> if (ctx.autoBrightnessEnabled) "1" else "0"
                    "aname" -> "This Phone"
                    else -> ""
                }
            }

            "st" -> {
                val key = ev(0).trim()
                val active = ctx.toggleStates[key]
                    ?: ctx.toggleStates.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                    ?: false
                if (active) "1" else "0"
            }

            "cy" -> {
                val key = ev(0).trim()
                val v = ctx.cycleStates[key]
                    ?: ctx.cycleStates.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                    ?: 0
                v.toString()
            }

            "ci" -> {
                val field = ev(0).lowercase(Locale.US)
                val idx = evNum(1, 0.0).roundToInt().coerceAtLeast(0)
                val item = ctx.calendarEvents.getOrNull(idx) ?: return ""
                when (field) {
                    "title" -> item.title
                    "loc", "location" -> item.location
                    "time" -> if (item.startMs > 0L) {
                        val pat = if (ctx.use12HourClock == true) "h:mm a" else "HH:mm"
                        SimpleDateFormat(pat, Locale.getDefault()).format(Date(item.startMs))
                    } else ""
                    "date" -> if (item.startMs > 0L) {
                        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(item.startMs))
                    } else ""
                    "countdown" -> {
                        if (item.startMs <= 0L) "" else {
                            val diffMin = (item.startMs - ctx.now.time) / 60_000L
                            when {
                                diffMin <= 0L -> "Now"
                                diffMin < 60L -> "in ${diffMin}m"
                                diffMin < 24L * 60L -> "in ${diffMin / 60L}h"
                                diffMin < 48L * 60L -> "Tomorrow"
                                else -> "in ${diffMin / (24L * 60L)}d"
                            }
                        }
                    }
                    else -> item.title
                }
            }

            "wi" -> {
                when (ev(0).lowercase(Locale.US)) {
                    "temp" -> ctx.weatherTempC?.roundToInt()?.toString().orEmpty()
                    "flike" -> ctx.weatherFeelsC?.roundToInt()?.toString().orEmpty()
                    "tempu" -> "°C"
                    "cond" -> ctx.weatherCond
                    "icon" -> ctx.weatherIcon
                    "city" -> ctx.weatherCity
                    "hum" -> ctx.weatherHumidityPct?.toString().orEmpty()
                    "wind" -> ctx.weatherWindKmh?.roundToInt()?.toString().orEmpty()
                    "hi", "max" -> ctx.weatherHighC?.roundToInt()?.toString().orEmpty()
                    "lo", "min" -> ctx.weatherLowC?.roundToInt()?.toString().orEmpty()
                    else -> ""
                }
            }

            "wf" -> {
                val field = ev(0).lowercase(Locale.US)
                val idx = evNum(1, 0.0).roundToInt().coerceAtLeast(0)
                val day = ctx.dailyForecasts.getOrNull(idx)
                when (field) {
                    "max", "hi" -> (day?.highC ?: ctx.weatherHighC)?.roundToInt()?.toString().orEmpty()
                    "min", "lo" -> (day?.lowC ?: ctx.weatherLowC)?.roundToInt()?.toString().orEmpty()
                    "cond" -> day?.condition ?: ctx.weatherCond
                    "icon" -> day?.icon ?: ctx.weatherIcon
                    "day" -> day?.dayShort.orEmpty()
                    else -> ""
                }
            }

            "ni" -> {
                when (ev(0).lowercase(Locale.US)) {
                    "count" -> ctx.notifCount.toString()
                    "title" -> ctx.notifTitle
                    "app" -> ctx.notifApp
                    else -> ctx.notifCount.toString()
                }
            }

            "aq" -> {
                when (ev(0).lowercase(Locale.US)) {
                    "index", "aqi", "val", "" -> ctx.weatherAqi?.toString().orEmpty()
                    else -> ctx.weatherAqi?.toString().orEmpty()
                }
            }

            "ai" -> {
                when (ev(0).lowercase(Locale.US)) {
                    "sunrise" -> ctx.sunriseEpochMs?.toString().orEmpty()
                    "sunset" -> ctx.sunsetEpochMs?.toString().orEmpty()
                    else -> ""
                }
            }

            else -> ""
        }
    }

    private fun isTruthy(v: String): Boolean {
        val clean = v.trim().uppercase(Locale.US)
        if (clean.isEmpty() || clean == "0" || clean == "0.0" || clean == "FALSE" || clean == "NEVER" || clean == "REMOVE" || clean == "OFF") {
            return false
        }
        clean.toDoubleOrNull()?.let { return it != 0.0 }
        return true
    }

    private fun compareValues(left: String, right: String, op: String): Boolean {
        val ln = left.trim().toDoubleOrNull()
        val rn = right.trim().toDoubleOrNull()
        return if (ln != null && rn != null) {
            when (op) {
                "=" -> abs(ln - rn) < 1e-6
                "!=" -> abs(ln - rn) >= 1e-6
                "<" -> ln < rn
                "<=" -> ln <= rn
                ">" -> ln > rn
                ">=" -> ln >= rn
                else -> false
            }
        } else {
            val l = left.trim()
            val r = right.trim()
            when (op) {
                "=" -> l.equals(r, ignoreCase = true)
                "!=" -> !l.equals(r, ignoreCase = true)
                "<" -> l.compareTo(r, ignoreCase = true) < 0
                "<=" -> l.compareTo(r, ignoreCase = true) <= 0
                ">" -> l.compareTo(r, ignoreCase = true) > 0
                ">=" -> l.compareTo(r, ignoreCase = true) >= 0
                else -> false
            }
        }
    }

    private fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "0"
        val rounded = value.roundToInt()
        return if (abs(value - rounded) < 1e-4) {
            rounded.toString()
        } else {
            String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
        }
    }

    private fun parseArgb(raw: String): Int? {
        val clean = raw.trim().trim('"', '\'').removePrefix("#")
        return when (clean.length) {
            8 -> clean.toLongOrNull(16)?.toInt()
            6 -> clean.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
            3 -> if (clean.all { isHexChar(it) }) {
                val r = clean[0]
                val g = clean[1]
                val b = clean[2]
                "FF$r$r$g$g$b$b".toLongOrNull(16)?.toInt()
            } else null
            else -> null
        }
    }

    private fun formatArgb(a: Int, r: Int, g: Int, b: Int): String =
        String.format(Locale.US, "#%02X%02X%02X%02X", a.coerceIn(0, 255), r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

    private fun argbToHsv(argb: Int): FloatArray {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val h = when {
            delta < 1e-5f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val s = if (maxC < 1e-5f) 0f else delta / maxC
        return floatArrayOf(h, s, maxC)
    }

    private fun hsvToArgbHex(alpha: Int, hsv: FloatArray): String {
        val h = ((hsv[0] % 360f) + 360f) % 360f
        val s = hsv[1].coerceIn(0f, 1f)
        val v = hsv[2].coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = v - c
        val (rf, gf, bf) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return formatArgb(
            alpha,
            ((rf + m) * 255f).roundToInt(),
            ((gf + m) * 255f).roundToInt(),
            ((bf + m) * 255f).roundToInt()
        )
    }

    private fun isHexChar(ch: Char): Boolean =
        ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'
}
