package dev.aether.feature.widgets.ai

import android.graphics.Bitmap
import dev.aether.core.storage.ai.AiStudioConfigStore
import dev.aether.core.storage.ai.GeminiRestClient
import dev.aether.feature.widgets.data.WidgetRepository
import dev.aether.feature.widgets.schema.PresetDecodeReport
import dev.aether.feature.widgets.schema.PresetJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class WidgetAiDraft(
    val prettyJson: String,
    val report: PresetDecodeReport,
    val modelUsed: String
)

object WidgetAiAssistant {

    suspend fun encodeWallpaperForVision(
        bitmap: Bitmap?,
        maxDimensionPx: Int = 512
    ): ByteArray? = withContext(Dispatchers.Default) {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return@withContext null
        }
        runCatching {
            val longest = max(bitmap.width, bitmap.height)
            val scaled = if (longest > maxDimensionPx) {
                val scale = maxDimensionPx.toFloat() / longest.toFloat()
                val dstW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
                val dstH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
            } else {
                null
            }
            try {
                val source = scaled ?: bitmap
                val out = ByteArrayOutputStream()
                source.compress(Bitmap.CompressFormat.JPEG, 76, out)
                out.toByteArray()
            } finally {
                scaled?.takeUnless { it.isRecycled }?.recycle()
            }
        }.getOrNull()
    }

    suspend fun editWidget(
        repository: WidgetRepository,
        apiKey: String,
        modelId: String,
        currentJson: String,
        widgetName: String,
        userInstruction: String,
        wallpaperPaletteSummary: String? = null,
        wallpaperJpeg: ByteArray? = null
    ): Result<WidgetAiDraft> = withContext(Dispatchers.Default) {
        try {
            val systemInstruction = buildSystemInstruction(repository.readAiSkillGuide())
            val prompt = buildString {
                appendLine("TASK: Edit the existing Aether Widget Schema v2 JSON according to the user's request.")
                appendLine("Current widget name: $widgetName")
                if (!wallpaperPaletteSummary.isNullOrBlank()) {
                    appendLine("Active wallpaper palette: $wallpaperPaletteSummary")
                }
                if (wallpaperJpeg != null) {
                    appendLine("An image of the user's active homescreen wallpaper is attached. Match its visual tone, contrast, and calm typography if the user asks to match the wallpaper.")
                }
                appendLine()
                appendLine("USER REQUEST:")
                appendLine(userInstruction.trim())
                appendLine()
                appendLine("RULES FOR EDITING:")
                appendLine("- Preserve all valid existing layers, tokens, touchZones, and asset references that the user did not ask to remove.")
                appendLine("- Keep every layer inside canvas bounds with clean spacing and zero overlapping text.")
                appendLine("- Output ONLY the complete updated Schema v2 JSON object. Do NOT include explanations or markdown fences.")
                appendLine()
                appendLine("CURRENT WIDGET JSON:")
                append(currentJson.trim())
            }

            requestAndValidate(
                repository = repository,
                apiKey = apiKey,
                modelId = modelId,
                systemInstruction = systemInstruction,
                userPrompt = prompt,
                wallpaperJpeg = wallpaperJpeg
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun requestAndValidate(
        repository: WidgetRepository,
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        wallpaperJpeg: ByteArray?
    ): Result<WidgetAiDraft> {
        val lockedModel = modelId.ifBlank { AiStudioConfigStore.DEFAULT_MODEL }
        val apiRes = GeminiRestClient.generateContent(
            apiKey = apiKey,
            modelId = lockedModel,
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            inlineImageJpeg = wallpaperJpeg,
            expectJson = true,
            temperature = 0.4
        )
        val generated = apiRes.getOrElse { return Result.failure(it) }

        val candidateJson = repository.extractWidgetJson(generated.text) ?: generated.text.trim()
        val report = runCatching { PresetJson.decodeWithRepair(candidateJson) }
            .getOrElse { err ->
                val detail = err.message?.substringBefore('\n')?.take(100) ?: "Invalid JSON"
                return Result.failure(
                    IllegalArgumentException("AI returned invalid widget JSON ($detail). Try rephrasing and generating again.")
                )
            }

        val pretty = runCatching { PresetJson.prettyPrint(candidateJson) }
            .getOrElse { PresetJson.sanitizeJsonText(candidateJson) }

        return Result.success(
            WidgetAiDraft(
                prettyJson = pretty,
                report = report,
                modelUsed = generated.modelUsed
            )
        )
    }

    private fun buildSystemInstruction(skillGuide: String): String {
        return buildString {
            appendLine("IN-APP DIRECT EXECUTION MODE (OVERRIDE MODE B PITCHING):")
            appendLine("You are running directly inside Aether's Android Widget Studio.")
            appendLine("Do NOT ask follow-up questions, do NOT pitch concepts, and do NOT output markdown prose.")
            appendLine("Always return ONE complete, valid Aether Widget Schema v2 JSON object strictly following the specification below.")
            appendLine()
            if (skillGuide.isNotBlank()) {
                append(skillGuide)
            }
        }
    }
}
