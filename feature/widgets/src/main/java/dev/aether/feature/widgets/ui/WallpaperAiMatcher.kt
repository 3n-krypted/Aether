package dev.aether.feature.widgets.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import dev.aether.core.storage.ai.AiStudioSettings
import dev.aether.core.storage.ai.GeminiRestClient
import dev.aether.feature.widgets.ai.WidgetAiAssistant
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.util.Locale
import kotlin.math.pow

internal data class WallpaperMatch(
    val surfaceTintHex: String?,
    val accentHex: String?,
    val textColorHex: String?,
    val borderColorHex: String?
)

/** Asks Gemini to pick widget colors from the wallpaper, then enforces readability locally. */
internal object WallpaperAiMatcher {

    private const val SYSTEM_PROMPT =
        "You are a color designer for Android homescreen widgets. Look at the wallpaper and pick " +
            "colors that belong to it. surfaceTint: a dark shade taken from the background. " +
            "accent: the most characteristic color of the subject or lighting. text: a soft, very " +
            "light ink. border: a muted light tone. Never invent a hue that is not clearly visible. " +
            "Dark areas often have a faint blue cast from compression; treat those as neutral. " +
            "If the wallpaper is black, white or gray, answer with pure neutrals only. " +
            "Reply with JSON only: " +
            "{\"surfaceTint\":\"#RRGGBB\",\"accent\":\"#RRGGBB\",\"text\":\"#RRGGBB\",\"border\":\"#RRGGBB\"}"

    private val HEX = Regex("^#[0-9A-Fa-f]{6}$")

    suspend fun match(
        settings: AiStudioSettings,
        wallpaper: Bitmap,
        colorMatrixValues: FloatArray?
    ): Result<WallpaperMatch> {
        return try {
            // Send what the user actually sees, including wallpaper adjustments
            val visible = applyAdjustments(wallpaper, colorMatrixValues)
            val jpeg = WidgetAiAssistant.encodeWallpaperForVision(visible)
                ?: return Result.failure(IllegalStateException("Could not read the wallpaper."))
            val grayscale = WallpaperPaletteExtractor.colorfulRatio(wallpaper, colorMatrixValues) < 0.015f

            val response = GeminiRestClient.generateContent(
                apiKey = settings.apiKey,
                modelId = settings.modelId,
                systemInstruction = SYSTEM_PROMPT,
                userPrompt = "Pick the widget colors for this wallpaper.",
                inlineImageJpeg = jpeg,
                expectJson = true,
                temperature = 0.2
            ).getOrElse { return Result.failure(it) }

            Result.success(parse(response.text, grayscale))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException("AI returned unusable colors.", t))
        }
    }

    private fun applyAdjustments(source: Bitmap, colorMatrixValues: FloatArray?): Bitmap {
        if (colorMatrixValues == null || colorMatrixValues.size != 20) return source
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(colorMatrixValues)
        Canvas(out).drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun parse(raw: String, grayscale: Boolean): WallpaperMatch {
        val json = JSONObject(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1))

        fun read(key: String): Int {
            val hex = json.getString(key).trim()
            require(HEX.matches(hex)) { "Bad color for $key" }
            val rgb = AndroidColor.parseColor(hex)
            return if (grayscale) limit(rgb, maxSat = 0f, maxValue = 1f) else rgb
        }

        val surface = limit(read("surfaceTint"), maxSat = 0.40f, maxValue = 0.20f)
        val accent = ensureContrast(read("accent"), surface, 3.0)
        val text = ensureContrast(read("text"), surface, 7.0)
        val border = ensureContrast(read("border"), surface, 3.0)

        return WallpaperMatch(toHex(surface), toHex(accent), toHex(text), toHex(border))
    }

    private fun limit(rgb: Int, maxSat: Float, maxValue: Float): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(rgb, hsv)
        hsv[1] = hsv[1].coerceAtMost(maxSat)
        hsv[2] = hsv[2].coerceAtMost(maxValue)
        return AndroidColor.HSVToColor(hsv)
    }

    /** Lightens the color step by step until it reads well on the dark surface. */
    private fun ensureContrast(color: Int, surface: Int, minRatio: Double): Int {
        var current = color
        repeat(20) {
            if (contrast(current, surface) >= minRatio) return current
            fun lift(channel: Int) = channel + ((255 - channel) * 0.12f).toInt().coerceAtLeast(1)
                .coerceAtMost(255 - channel)
            current = AndroidColor.rgb(
                lift(AndroidColor.red(current)),
                lift(AndroidColor.green(current)),
                lift(AndroidColor.blue(current))
            )
        }
        return current
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun luminance(rgb: Int): Double {
        fun linear(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(AndroidColor.red(rgb)) +
            0.7152 * linear(AndroidColor.green(rgb)) +
            0.0722 * linear(AndroidColor.blue(rgb))
    }

    private fun toHex(rgb: Int): String =
        String.format(Locale.US, "#%06X", rgb and 0x00FFFFFF)
}
