package app.chessmind.api.ai

import java.io.IOException
import java.net.ConnectException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpConnectTimeoutException
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

data class ModelRequest(val system: String, val user: String, val maxOutputTokens: Int)

sealed interface ModelResult {
    data class Success(val text: String, val tokens: Int?) : ModelResult
    data class Failure(val kind: FailureKind) : ModelResult
}

/** [triesNext]: the provider certainly did no paid work, so asking another model can't bill the same answer twice. */
enum class FailureKind(val triesNext: Boolean) {
    UNAVAILABLE(true),
    RATE_LIMITED(true),
    CONNECTION(true),

    /** Ambiguous: the model may still finish and bill. */
    TIMEOUT(false),
    INVALID_REQUEST(false),
    AUTH(false),
    NO_ANSWER(false),
}

fun interface ModelClient {
    suspend fun generate(model: String, request: ModelRequest, timeout: Duration): ModelResult
}

/** Gemini on Vertex AI, called as the Cloud Run service's own identity. No key exists. */
class VertexClient(
    private val config: AiConfig,
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(),
    private val token: AccessToken = MetadataToken(http),
    private val baseUrl: String = if (config.location == "global") "https://aiplatform.googleapis.com" else "https://${config.location}-aiplatform.googleapis.com",
) : ModelClient {

    override suspend fun generate(model: String, request: ModelRequest, timeout: Duration): ModelResult = withContext(Dispatchers.IO) {
        val bearer = try {
            token.get()
        } catch (_: IOException) {
            return@withContext ModelResult.Failure(FailureKind.AUTH)
        }
        val url = "$baseUrl/v1/projects/${config.project}/locations/${config.location}/publishers/google/models/$model:generateContent"
        val http11 = HttpRequest.newBuilder(URI(url))
            .timeout(timeout)
            .header("Authorization", "Bearer $bearer")
            .header("Content-Type", "application/json; charset=utf-8")
            .POST(HttpRequest.BodyPublishers.ofString(body(request)))
            .build()
        try {
            val response = http.send(http11, HttpResponse.BodyHandlers.ofString())
            when (response.statusCode()) {
                in 200..299 -> parse(response.body())
                429 -> ModelResult.Failure(FailureKind.RATE_LIMITED)
                401, 403 -> ModelResult.Failure(FailureKind.AUTH)
                in 500..599 -> ModelResult.Failure(FailureKind.UNAVAILABLE)
                else -> ModelResult.Failure(FailureKind.INVALID_REQUEST)
            }
        } catch (_: HttpConnectTimeoutException) {
            ModelResult.Failure(FailureKind.CONNECTION)
        } catch (_: HttpTimeoutException) {
            ModelResult.Failure(FailureKind.TIMEOUT)
        } catch (_: ConnectException) {
            ModelResult.Failure(FailureKind.CONNECTION)
        } catch (_: IOException) {
            // Dropped after the request went out: it may have been answered, so treat it like a timeout.
            ModelResult.Failure(FailureKind.TIMEOUT)
        }
    }

    private fun body(r: ModelRequest) = buildJsonObject {
        putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", r.system) }) } }
        putJsonArray("contents") {
            add(
                buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { add(buildJsonObject { put("text", r.user) }) }
                },
            )
        }
        putJsonObject("generationConfig") {
            put("temperature", 0.4)
            put("maxOutputTokens", r.maxOutputTokens)
        }
    }.toString()

    private fun parse(text: String): ModelResult {
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return ModelResult.Failure(FailureKind.NO_ANSWER)
        val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
        val parts = (candidate?.get("content") as? JsonObject)?.get("parts") as? JsonArray
        val answer = parts.orEmpty().mapNotNull { p ->
            val part = p as? JsonObject
            if ((part?.get("thought") as? JsonPrimitive)?.contentOrNull == "true") null else (part?.get("text") as? JsonPrimitive)?.contentOrNull
        }.joinToString("").trim()
        if (answer.isEmpty()) return ModelResult.Failure(FailureKind.NO_ANSWER)
        return ModelResult.Success(answer, ((root["usageMetadata"] as? JsonObject)?.get("totalTokenCount") as? JsonPrimitive)?.intOrNull)
    }
}

fun interface AccessToken {
    /** @throws IOException when no token can be had. */
    fun get(): String
}

/** The service account's token from the Cloud Run metadata server, renewed a minute before it runs out. */
class MetadataToken(
    private val http: HttpClient,
    private val url: String = "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token",
    private val clock: Clock = Clock.systemUTC(),
) : AccessToken {
    private var token: Pair<String, Instant>? = null

    @Synchronized
    override fun get(): String {
        token?.takeIf { it.second.isAfter(clock.instant()) }?.let { return it.first }
        val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(3)).header("Metadata-Flavor", "Google").GET().build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) throw IOException("metadata server HTTP ${response.statusCode()}")
        val json = runCatching { Json.parseToJsonElement(response.body()).jsonObject }.getOrElse { throw IOException("metadata server: unreadable token") }
        val value = json["access_token"]?.jsonPrimitive?.contentOrNull ?: throw IOException("metadata server: no token")
        val seconds = json["expires_in"]?.jsonPrimitive?.intOrNull ?: 0
        token = value to clock.instant().plusSeconds((seconds - 60L).coerceAtLeast(0))
        return value
    }
}
