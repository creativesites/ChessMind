package app.chessmind.api

import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.jwt.jwt
import java.net.URI
import java.util.concurrent.TimeUnit

/** Who is calling, from a verified Firebase ID token. The uid is the only identifier the API keys data by. */
data class FirebaseUser(val uid: String, val emailVerified: Boolean, val signInProvider: String?)

const val FIREBASE_AUTH = "firebase"

/** Google's public keys for Firebase ID tokens. Cached; rotated by Google. */
fun firebaseJwks(): JwkProvider =
    JwkProviderBuilder(URI("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com").toURL())
        .cached(10, 6, TimeUnit.HOURS)
        .rateLimited(10, 1, TimeUnit.MINUTES)
        .build()

/**
 * Verifies `Authorization: Bearer <Firebase ID token>` per Firebase's rules: RS256 signed by Google, `aud` = project
 * ID, `iss` = securetoken.google.com/<project>, not expired, non-empty `sub`. No service account is needed.
 */
fun Application.installFirebaseAuth(projectId: String, jwks: JwkProvider) {
    install(Authentication) {
        jwt(FIREBASE_AUTH) {
            verifier(jwks, "https://securetoken.google.com/$projectId") {
                withAudience(projectId)
                acceptLeeway(30)
            }
            validate { credential ->
                val sub = credential.payload.subject
                if (sub.isNullOrBlank() || sub.length > 128) return@validate null
                val firebaseClaim = credential.payload.getClaim("firebase").asMap()
                FirebaseUser(
                    uid = sub,
                    emailVerified = credential.payload.getClaim("email_verified").asBoolean() ?: false,
                    signInProvider = firebaseClaim?.get("sign_in_provider") as? String,
                )
            }
        }
    }
}
