package app.chessmind.api

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ApiTest {
    private val firebase = TestSigner("fb-key")
    private val appCheck = TestSigner("ac-key")
    private val counter = AtomicInteger()

    private fun api(mode: AppCheckMode = AppCheckMode.ENFORCE, block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application {
            module(
                Config(8080, TestSigner.PROJECT_ID, TestSigner.PROJECT_NUMBER, mode),
                firebase, appCheck, InMemoryIdempotencyStore(),
            ) {
                // Test-only mutating route to exercise the idempotency plugin.
                post("/counter") { call.respond(mapOf("value" to counter.incrementAndGet())) }
            }
        }
        block()
    }

    private suspend fun ApplicationTestBuilder.me(idToken: String?, appCheckToken: String? = appCheck.appCheckToken()): HttpResponse =
        client.get("/v1/me") {
            idToken?.let { header(HttpHeaders.Authorization, "Bearer $it") }
            appCheckToken?.let { header(APP_CHECK_HEADER, it) }
        }

    @Test
    fun healthNeedsNoCredentials() = api {
        val r = client.get("/healthz")
        assertEquals(HttpStatusCode.OK, r.status)
        assertTrue(r.bodyAsText().contains("\"status\":\"ok\""))
        assertNotNull(r.headers[HttpHeaders.XRequestId])
    }

    @Test
    fun meReturnsTheVerifiedUid() = api {
        val r = me(firebase.idToken(uid = "dana-uid"))
        assertEquals(HttpStatusCode.OK, r.status)
        assertEquals("""{"uid":"dana-uid","emailVerified":true,"signInProvider":"password"}""", r.bodyAsText())
    }

    @Test
    fun missingTokenIsUnauthenticated() = api {
        val r = me(null)
        assertEquals(HttpStatusCode.Unauthorized, r.status)
        assertTrue(r.bodyAsText().contains("\"code\":\"unauthenticated\""))
    }

    @Test
    fun tokenForAnotherProjectIsRejected() = api {
        assertEquals(HttpStatusCode.Unauthorized, me(firebase.idToken(projectId = "someone-else")).status)
    }

    @Test
    fun expiredTokenIsRejected() = api {
        assertEquals(HttpStatusCode.Unauthorized, me(firebase.idToken(expiresInSeconds = -120)).status)
    }

    @Test
    fun tokenSignedByAnotherKeyIsRejected() = api {
        assertEquals(HttpStatusCode.Unauthorized, me(TestSigner("fb-key").idToken()).status)
    }

    @Test
    fun appCheckIsEnforced() = api {
        val r = me(firebase.idToken(), appCheckToken = null)
        assertEquals(HttpStatusCode.Unauthorized, r.status)
        assertTrue(r.bodyAsText().contains("\"code\":\"app_check\""))
        assertEquals(HttpStatusCode.Unauthorized, me(firebase.idToken(), appCheck.appCheckToken(projectNumber = "999")).status)
    }

    @Test
    fun appCheckMonitorModeLetsRequestsThrough() = api(AppCheckMode.MONITOR) {
        assertEquals(HttpStatusCode.OK, me(firebase.idToken(), appCheckToken = null).status)
    }

    @Test
    fun mutatingRequestsNeedAnIdempotencyKey() = api {
        val r = client.post("/v1/counter") {
            header(HttpHeaders.Authorization, "Bearer ${firebase.idToken()}")
            header(APP_CHECK_HEADER, appCheck.appCheckToken())
        }
        assertEquals(HttpStatusCode.BadRequest, r.status)
        assertEquals(0, counter.get())
    }

    @Test
    fun retriesWithTheSameKeyReplayTheFirstResponse() = api {
        suspend fun call(uid: String, key: String) = client.post("/v1/counter") {
            header(HttpHeaders.Authorization, "Bearer ${firebase.idToken(uid = uid)}")
            header(APP_CHECK_HEADER, appCheck.appCheckToken())
            header(IDEMPOTENCY_HEADER, key)
        }
        val key = "3f6c1a2e-7b9d-4c1e-9a55-0d2b8e4f6a10"
        val first = call("a", key)
        val retry = call("a", key)
        assertEquals("""{"value":1}""", first.bodyAsText())
        assertEquals("""{"value":1}""", retry.bodyAsText())
        assertEquals("true", retry.headers["Idempotent-Replay"])
        assertEquals(1, counter.get())

        // Same key from another user is a different request.
        assertEquals("""{"value":2}""", call("b", key).bodyAsText())
        assertFalse(call("a", "another-key-0000000001").bodyAsText().contains("\"value\":1"))
    }

    @Test
    fun unknownPathsUseTheErrorShape() = api {
        val r = client.get("/nope")
        assertEquals(HttpStatusCode.NotFound, r.status)
        assertTrue(r.bodyAsText().startsWith("""{"error":{"code":"not_found""""))
    }

    @Test
    fun configRequiresProjectIdentifiers() {
        val e = runCatching { Config.fromEnv(mapOf("FIREBASE_PROJECT_ID" to "p")) }.exceptionOrNull()
        assertTrue(e?.message?.contains("FIREBASE_PROJECT_NUMBER") == true)
        val c = Config.fromEnv(mapOf("FIREBASE_PROJECT_ID" to "p", "FIREBASE_PROJECT_NUMBER" to "1", "APP_CHECK_MODE" to "monitor"))
        assertEquals(AppCheckMode.MONITOR, c.appCheck)
        assertEquals(8080, c.port)
    }
}
