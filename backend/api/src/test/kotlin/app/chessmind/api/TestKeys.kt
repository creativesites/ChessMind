package app.chessmind.api

import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwk.SigningKeyNotFoundException
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import java.util.Date

/** A throwaway RSA key standing in for Google's signing keys. */
class TestSigner(private val kid: String = "test-key") : JwkProvider {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val public = pair.public as RSAPublicKey
    private val private = pair.private as RSAPrivateKey

    override fun get(keyId: String?): Jwk {
        if (keyId != kid) throw SigningKeyNotFoundException("unknown kid $keyId", null)
        val b64 = Base64.getUrlEncoder().withoutPadding()
        return Jwk.fromValues(
            mapOf(
                "kid" to kid, "kty" to "RSA", "alg" to "RS256", "use" to "sig",
                "n" to b64.encodeToString(public.modulus.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()),
                "e" to b64.encodeToString(public.publicExponent.toByteArray()),
            ),
        )
    }

    fun idToken(
        uid: String = "user-123",
        projectId: String = PROJECT_ID,
        issuer: String = "https://securetoken.google.com/$projectId",
        expiresInSeconds: Long = 3600,
        emailVerified: Boolean = true,
    ): String = JWT.create()
        .withKeyId(kid)
        .withIssuer(issuer)
        .withAudience(projectId)
        .withSubject(uid)
        .withIssuedAt(Date())
        .withExpiresAt(Date(System.currentTimeMillis() + expiresInSeconds * 1000))
        .withClaim("email_verified", emailVerified)
        .withClaim("firebase", mapOf("sign_in_provider" to "password"))
        .sign(Algorithm.RSA256(public, private))

    fun appCheckToken(projectNumber: String = PROJECT_NUMBER): String = JWT.create()
        .withKeyId(kid)
        .withIssuer("https://firebaseappcheck.googleapis.com/$projectNumber")
        .withAudience("projects/$projectNumber")
        .withSubject("1:$projectNumber:android:abc")
        .withExpiresAt(Date(System.currentTimeMillis() + 3_600_000))
        .sign(Algorithm.RSA256(public, private))

    companion object {
        const val PROJECT_ID = "chessmind-test"
        const val PROJECT_NUMBER = "123456789"
    }
}
