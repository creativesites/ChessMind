package app.chessmind.api

import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.JWTVerificationException
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.createRouteScopedPlugin
import org.slf4j.LoggerFactory
import java.net.URI
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.TimeUnit

const val APP_CHECK_HEADER = "X-Firebase-AppCheck"

fun appCheckJwks(): JwkProvider =
    JwkProviderBuilder(URI("https://firebaseappcheck.googleapis.com/v1/jwks").toURL())
        .cached(10, 6, TimeUnit.HOURS)
        .rateLimited(10, 1, TimeUnit.MINUTES)
        .build()

class AppCheckConfig {
    lateinit var projectNumber: String
    lateinit var jwks: JwkProvider
    var mode: AppCheckMode = AppCheckMode.ENFORCE
}

private val log = LoggerFactory.getLogger("app.chessmind.api.appcheck")

/**
 * Verifies the App Check token (Play Integrity on Android) so only the genuine app calls the API
 * (docs/SECURITY_AND_PRIVACY.md §3). It proves the *app*, not the person; Firebase auth is still required.
 */
val AppCheck = createRouteScopedPlugin("AppCheck", ::AppCheckConfig) {
    val cfg = pluginConfig
    val issuer = "https://firebaseappcheck.googleapis.com/${cfg.projectNumber}"
    val audience = "projects/${cfg.projectNumber}"

    fun verify(token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        return try {
            val decoded = JWT.decode(token)
            if (decoded.algorithm != "RS256") return false
            val key = cfg.jwks.get(decoded.keyId).publicKey as RSAPublicKey
            JWT.require(Algorithm.RSA256(key, null)).withIssuer(issuer).withAudience(audience).build().verify(token)
            true
        } catch (_: JWTVerificationException) {
            false
        } catch (_: com.auth0.jwk.JwkException) {
            false
        }
    }

    onCall { call ->
        if (verify(call.request.headers[APP_CHECK_HEADER])) return@onCall
        when (cfg.mode) {
            AppCheckMode.MONITOR -> log.warn("App Check token missing or invalid (monitor mode)")
            AppCheckMode.ENFORCE -> throw ApiException(HttpStatusCode.Unauthorized, "app_check", "This app couldn’t be verified")
        }
    }
}
