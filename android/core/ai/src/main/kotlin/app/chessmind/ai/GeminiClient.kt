package app.chessmind.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** One Gemini model and how to call it. */
data class GeminiModel(val id: String, val thinkingLevel: String?, val maxOutputTokens: Int, val timeoutMs: Int)

/** Failures, split by whether another model (or a retry) might succeed. */
class GeminiException(message: String, val retryable: Boolean) : IOException(message)

/**
 * Minimal Gemini `generateContent` client over HttpURLConnection. The key is sent in the `x-goog-api-key` header,
 * never in the URL, and is never logged or included in exception messages.
 */
class GeminiClient(
    private val apiKey: String,
    private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun generate(model: GeminiModel, system: String, prompt: String): String {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", system) }) } }
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") { add(buildJsonObject { put("text", prompt) }) }
                    },
                )
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.4)
                put("maxOutputTokens", model.maxOutputTokens)
                model.thinkingLevel?.let { level -> putJsonObject("thinkingConfig") { put("thinkingLevel", level) } }
            }
        }.toString()

        val connection = (URL("$baseUrl/models/${model.id}:generateContent").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = minOf(model.timeoutMs, 10_000)
            readTimeout = model.timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                // 429 and 5xx: try again or move to the next model. Other 4xx: our request or key is wrong.
                throw GeminiException("${model.id} HTTP $code", retryable = code == 429 || code >= 500)
            }
            return parse(model.id, text)
        } catch (e: SocketTimeoutException) {
            throw GeminiException("${model.id} timed out", retryable = true)
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(modelId: String, text: String): String {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: throw GeminiException("$modelId: unreadable response", retryable = true)
        val candidate = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw GeminiException("$modelId: no answer", retryable = true)
        val parts = (candidate["content"] as? JsonObject)?.get("parts")?.jsonArray.orEmpty()
        val answer = parts.mapNotNull { p ->
            val part = p.jsonObject
            if (part["thought"]?.jsonPrimitive?.boolean == true) null else part["text"]?.jsonPrimitive?.contentOrNull
        }.joinToString("").trim()
        if (answer.isEmpty()) throw GeminiException("$modelId: empty answer", retryable = true)
        return answer
    }
}
