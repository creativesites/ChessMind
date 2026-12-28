package app.chessmind.api

import app.chessmind.api.ai.CoachGateway
import app.chessmind.api.ai.VertexClient
import app.chessmind.api.ai.coachRoutes
import com.auth0.jwk.JwkProvider
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.callid.CallId
import io.ktor.server.plugins.callid.callIdMdc
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.defaultheaders.DefaultHeaders
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.event.Level
import java.util.UUID

fun main() {
    val config = Config.fromEnv()
    embeddedServer(CIO, port = config.port, host = "0.0.0.0") {
        module(config, firebaseJwks(), appCheckJwks(), InMemoryIdempotencyStore(), config.ai?.let { CoachGateway(VertexClient(it), it) })
    }.start(wait = true)
}

@Serializable
data class Health(val status: String, val version: String)

@Serializable
data class Me(val uid: String, val emailVerified: Boolean, val signInProvider: String?)

/**
 * `chessmind-api` (docs/ARCHITECTURE.md §6). M1 is the skeleton: health, identity and the cross-cutting plugins every
 * later endpoint relies on. Dependencies are parameters so tests can substitute keys and stores.
 */
fun Application.module(
    config: Config,
    firebaseKeys: JwkProvider,
    appCheckKeys: JwkProvider,
    idempotencyStore: IdempotencyStore,
    coach: CoachGateway? = null,
    extraRoutes: Route.() -> Unit = {},
) {
    install(DefaultHeaders) { header("X-Content-Type-Options", "nosniff") }
    install(CallId) {
        // Cloud Run forwards the trace header; otherwise generate one. Echoed back so support can correlate.
        retrieve { it.request.headers["X-Cloud-Trace-Context"]?.substringBefore('/') }
        generate { UUID.randomUUID().toString() }
        verify { it.length in 8..64 && it.all { c -> c.isLetterOrDigit() || c == '-' } }
        replyToHeader(HttpHeaders.XRequestId)
    }
    install(CallLogging) {
        level = Level.INFO
        callIdMdc("requestId")
        // Method, path and status only: no headers (tokens), no bodies, no query strings.
        format { call -> "${call.request.local.method.value} ${call.request.path()} -> ${call.response.status()?.value}" }
    }
    install(ContentNegotiation) { json(Json { explicitNulls = false; ignoreUnknownKeys = true }) }
    installErrorHandling()
    installFirebaseAuth(config.firebaseProjectId, firebaseKeys)

    routing {
        get("/healthz") { call.respond(Health("ok", VERSION)) }

        route("/v1") {
            install(AppCheck) {
                projectNumber = config.firebaseProjectNumber
                jwks = appCheckKeys
                mode = config.appCheck
            }
            authenticate(FIREBASE_AUTH) {
                install(Idempotency) { store = idempotencyStore }
                get("/me") {
                    val user = call.principal<FirebaseUser>()!!
                    call.respond(Me(user.uid, user.emailVerified, user.signInProvider))
                }
                coachRoutes(coach)
                extraRoutes()
            }
        }
    }
}

const val VERSION = "0.1.0"
