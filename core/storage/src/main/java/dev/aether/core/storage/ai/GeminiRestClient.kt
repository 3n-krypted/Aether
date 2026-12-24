package dev.aether.core.storage.ai

import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

data class GeminiGenerateResult(
    val text: String,
    val modelUsed: String
)

object GeminiRestClient {

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 65_000

    suspend fun verifyModelAccess(
        apiKey: String,
        modelId: String = AiStudioConfigStore.DEFAULT_MODEL
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a Google AI Studio API key first."))
        }
        val cleanModel = modelId.trim().removePrefix("models/").ifBlank { AiStudioConfigStore.DEFAULT_MODEL }

        var conn: HttpURLConnection? = null
        try {
            val encodedModel = URLEncoder.encode(cleanModel, "UTF-8").replace("+", "%20")
            val url = URL("$BASE_URL/models/$encodedModel")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 20_000
                setRequestProperty("x-goog-api-key", cleanKey)
                setRequestProperty("Accept", "application/json")
            }

            val code = conn.responseCode
            val body = readResponseBody(conn, code in 200..299)
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException(formatHttpError(code, body)))
            }
            Result.success(cleanModel)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(formatNetworkError(t), t))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun listModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a Google AI Studio API key first."))
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL("$BASE_URL/models?pageSize=100")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 20_000
                setRequestProperty("x-goog-api-key", cleanKey)
                setRequestProperty("Accept", "application/json")
            }

            val code = conn.responseCode
            val body = readResponseBody(conn, code in 200..299)
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException(formatHttpError(code, body)))
            }

            val root = JSONObject(body)
            val arr = root.optJSONArray("models") ?: JSONArray()
            val usable = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rawName = obj.optString("name", "").removePrefix("models/").trim()
                if (!rawName.startsWith("gemini-")) continue
                val lower = rawName.lowercase()
                if (
                    lower.contains("embedding") ||
                    lower.contains("imagen") ||
                    lower.contains("veo") ||
                    lower.contains("aqa") ||
                    lower.contains("tts") ||
                    lower.contains("audio") ||
                    lower.contains("robotics") ||
                    lower.contains("computer-use") ||
                    lower.contains("image")
                ) {
                    continue
                }
                val methods = obj.optJSONArray("supportedGenerationMethods")
                var supportsGenerate = false
                if (methods != null) {
                    for (m in 0 until methods.length()) {
                        if (methods.optString(m) == "generateContent") {
                            supportsGenerate = true
                            break
                        }
                    }
                }
                if (supportsGenerate) {
                    usable.add(rawName)
                }
            }

            val sorted = usable.distinct().sortedWith(
                compareBy<String>(
                    { modelPriorityRank(it) },
                    { it }
                )
            )
            Result.success(sorted)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(formatNetworkError(t), t))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun generateContent(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        inlineImageJpeg: ByteArray? = null,
        expectJson: Boolean = true,
        temperature: Double = 0.45
    ): Result<GeminiGenerateResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Google AI Studio API key is not set."))
        }
        val cleanModel = modelId.trim().removePrefix("models/").ifBlank { AiStudioConfigStore.DEFAULT_MODEL }

        val firstAttempt = executeGenerate(
            apiKey = cleanKey,
            modelId = cleanModel,
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            inlineImageJpeg = inlineImageJpeg,
            expectJson = expectJson,
            temperature = temperature
        )

        // Fallback cleanly if a specific preview model rejects responseMimeType JSON mode
        if (firstAttempt.isFailure && expectJson) {
            val msg = firstAttempt.exceptionOrNull()?.message.orEmpty()
            if (msg.contains("responseMimeType", ignoreCase = true) || msg.contains("JSON mode", ignoreCase = true)) {
                return@withContext executeGenerate(
                    apiKey = cleanKey,
                    modelId = cleanModel,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    inlineImageJpeg = inlineImageJpeg,
                    expectJson = false,
                    temperature = temperature
                )
            }
        }
        firstAttempt
    }

    private fun executeGenerate(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        inlineImageJpeg: ByteArray?,
        expectJson: Boolean,
        temperature: Double
    ): Result<GeminiGenerateResult> {
        var conn: HttpURLConnection? = null
        return try {
            val encodedModel = URLEncoder.encode(modelId, "UTF-8").replace("+", "%20")
            val url = URL("$BASE_URL/models/$encodedModel:generateContent")

            val payload = JSONObject().apply {
                if (systemInstruction.isNotBlank()) {
                    put(
                        "systemInstruction",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", systemInstruction))
                        )
                    )
                }

                val userParts = JSONArray()
                if (inlineImageJpeg != null && inlineImageJpeg.isNotEmpty()) {
                    val imgB64 = Base64.encodeToString(inlineImageJpeg, Base64.NO_WRAP)
                    userParts.put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", imgB64)
                        )
                    )
                }
                userParts.put(JSONObject().put("text", userPrompt))

                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", userParts)
                    )
                )

                val genCfg = JSONObject().put("temperature", temperature)
                if (expectJson) {
                    genCfg.put("responseMimeType", "application/json")
                }
                put("generationConfig", genCfg)
            }

            val bodyBytes = payload.toString().toByteArray(Charsets.UTF_8)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("x-goog-api-key", apiKey)
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setFixedLengthStreamingMode(bodyBytes.size)
            }

            conn.outputStream.use { os ->
                os.write(bodyBytes)
                os.flush()
            }

            val code = conn.responseCode
            val responseText = readResponseBody(conn, code in 200..299)
            if (code !in 200..299) {
                return Result.failure(IllegalStateException(formatHttpError(code, responseText)))
            }

            val root = JSONObject(responseText)
            val candidates = root.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                val blockReason = root.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
                val msg = if (blockReason.isNotBlank()) {
                    "Request blocked by AI Studio ($blockReason)."
                } else {
                    "AI Studio returned an empty response."
                }
                return Result.failure(IllegalStateException(msg))
            }

            val firstCandidate = candidates.optJSONObject(0)
            val parts = firstCandidate?.optJSONObject("content")?.optJSONArray("parts")
            val collected = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (part.optBoolean("thought", false)) continue
                    val txt = part.optString("text", "")
                    if (txt.isNotEmpty()) {
                        if (collected.isNotEmpty()) collected.append('\n')
                        collected.append(txt)
                    }
                }
            }

            val outText = collected.toString().trim()
            if (outText.isBlank()) {
                val finishReason = firstCandidate?.optString("finishReason").orEmpty()
                return Result.failure(
                    IllegalStateException(
                        if (finishReason.isNotBlank()) {
                            "No output generated (finishReason: $finishReason)."
                        } else {
                            "AI Studio returned no text output."
                        }
                    )
                )
            }

            Result.success(GeminiGenerateResult(text = outText, modelUsed = modelId))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(formatNetworkError(t), t))
        } finally {
            conn?.disconnect()
        }
    }

    private fun readResponseBody(conn: HttpURLConnection, isSuccess: Boolean): String {
        val stream = if (isSuccess) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun formatHttpError(code: Int, rawBody: String): String {
        val apiMessage = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("").trim()

        return when (code) {
            400 -> if (apiMessage.contains("API key", ignoreCase = true)) {
                "Invalid Google AI Studio API key (400)."
            } else {
                apiMessage.ifBlank { "Bad request (400)." }.take(160)
            }
            401, 403 -> "API key rejected or lacks permission ($code). Check your key in AI Settings."
            404 -> "Model gemini-flash-lite-latest unavailable ($code). Check your AI Studio key."
            429 -> "Rate limit or free quota reached (429). Wait a moment and try again."
            in 500..599 -> "Google AI Studio server is temporarily busy ($code). Try again."
            else -> apiMessage.ifBlank { "HTTP error $code." }.take(160)
        }
    }

    private fun formatNetworkError(t: Throwable): String {
        return when (t) {
            is UnknownHostException -> "No internet connection. Check Wi-Fi or mobile data."
            is SocketTimeoutException -> "AI Studio timed out. Try a shorter prompt and try again."
            else -> t.message?.take(150) ?: "Network error contacting Google AI Studio."
        }
    }

    private fun modelPriorityRank(id: String): Int {
        return when {
            id == "gemini-flash-latest" -> 0
            id == "gemini-pro-latest" -> 1
            id == "gemini-flash-lite-latest" -> 2
            id == "gemini-2.5-flash" -> 3
            id == "gemini-2.5-pro" -> 4
            id.contains("flash-latest") -> 5
            id.contains("pro-latest") -> 6
            id.contains("3.") && id.contains("flash") -> 7
            id.contains("3.") && id.contains("pro") -> 8
            id.contains("2.5") && id.contains("flash") -> 9
            id.contains("2.5") && id.contains("pro") -> 10
            id.contains("flash") -> 11
            else -> 12
        }
    }
}
