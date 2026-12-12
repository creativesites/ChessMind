package app.chessmind.api

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.callid.callId
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

/** The one error shape every endpoint returns (docs/ARCHITECTURE.md §6.2). */
@Serializable
data class ErrorBody(val error: ErrorDetail)

@Serializable
data class ErrorDetail(val code: String, val message: String, val requestId: String? = null)

class ApiException(val status: HttpStatusCode, val code: String, override val message: String) : RuntimeException(message)

private val log = LoggerFactory.getLogger("app.chessmind.api.errors")

fun Application.installErrorHandling() {
    install(StatusPages) {
        exception<ApiException> { call, e ->
            call.respond(e.status, ErrorBody(ErrorDetail(e.code, e.message, call.callId)))
        }
        exception<Throwable> { call, e ->
            // Log the type and stack, never request bodies or headers.
            log.error("Unhandled {}", e::class.simpleName, e)
            call.respond(HttpStatusCode.InternalServerError, ErrorBody(ErrorDetail("internal", "Something went wrong", call.callId)))
        }
        status(HttpStatusCode.Unauthorized) { call, status ->
            call.respond(status, ErrorBody(ErrorDetail("unauthenticated", "Sign in again", call.callId)))
        }
        status(HttpStatusCode.NotFound) { call, status ->
            call.respond(status, ErrorBody(ErrorDetail("not_found", "No such endpoint", call.callId)))
        }
    }
}
