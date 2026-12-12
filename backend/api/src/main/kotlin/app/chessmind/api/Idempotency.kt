package app.chessmind.api

import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.auth.principal
import io.ktor.server.response.respondText
import io.ktor.server.application.hooks.ResponseBodyReadyForSend
import io.ktor.http.content.TextContent
import io.ktor.util.AttributeKey
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

const val IDEMPOTENCY_HEADER = "Idempotency-Key"

/** A stored response, replayed when a client retries the same mutating request (e.g. after a dropped connection). */
data class StoredResponse(val status: Int, val contentType: String, val body: String, val storedAt: Instant)

/**
 * Where idempotent responses live. In-memory for M1 (one Cloud Run instance in dev); Firestore-backed from M3 so retries
 * that land on another instance replay too (docs/MULTIPLAYER_ARCHITECTURE.md §4).
 */
interface IdempotencyStore {
    fun get(key: String): StoredResponse?
    fun put(key: String, response: StoredResponse)
}

class InMemoryIdempotencyStore(private val ttl: Duration = Duration.ofHours(24), private val clock: Clock = Clock.systemUTC()) : IdempotencyStore {
    private val map = ConcurrentHashMap<String, StoredResponse>()
    override fun get(key: String): StoredResponse? = map[key]?.takeIf { it.storedAt.plus(ttl).isAfter(clock.instant()) }
    override fun put(key: String, response: StoredResponse) { map[key] = response }
}

class IdempotencyConfig {
    lateinit var store: IdempotencyStore
}

private val StoreKey = AttributeKey<String>("idempotency-store-key")
private val KEY_PATTERN = Regex("^[A-Za-z0-9_-]{16,64}$")

/**
 * Mutating requests must carry an `Idempotency-Key` (a client-generated UUID). The first 2xx response is stored per
 * user + method + path + key and replayed for retries. Must be installed inside an authenticated route.
 */
val Idempotency = createRouteScopedPlugin("Idempotency", ::IdempotencyConfig) {
    val store = pluginConfig.store

    // After authentication, so the stored response is keyed to the verified user.
    on(AuthenticationChecked) { call ->
        if (call.response.isCommitted) return@on
        if (call.request.local.method !in setOf(HttpMethod.Post, HttpMethod.Put, HttpMethod.Patch, HttpMethod.Delete)) return@on
        val key = call.request.headers[IDEMPOTENCY_HEADER]
        if (key == null || !KEY_PATTERN.matches(key)) {
            throw ApiException(HttpStatusCode.BadRequest, "idempotency_key", "Missing or malformed $IDEMPOTENCY_HEADER")
        }
        val uid = call.principal<FirebaseUser>()?.uid ?: throw ApiException(HttpStatusCode.Unauthorized, "unauthenticated", "Sign in again")
        val storeKey = "$uid|${call.request.local.method.value}|${call.request.local.uri}|$key"
        val previous = store.get(storeKey)
        if (previous != null) {
            call.response.headers.append("Idempotent-Replay", "true")
            call.respondText(previous.body, ContentType.parse(previous.contentType), HttpStatusCode.fromValue(previous.status))
            return@on
        }
        call.attributes.put(StoreKey, storeKey)
    }

    on(ResponseBodyReadyForSend) { call, content ->
        val storeKey = call.attributes.getOrNull(StoreKey) ?: return@on
        val status = content.status ?: call.response.status() ?: HttpStatusCode.OK
        if (status.value in 200..299 && content is TextContent) {
            store.put(storeKey, StoredResponse(status.value, content.contentType.toString(), content.text, Instant.now()))
        }
    }
}
