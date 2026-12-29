package app.chessmind.auth

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** What a request to our own API carries: who is signed in, and proof that this is the genuine app. */
interface ApiCredentials {
    /** Null when nobody is signed in, or there is no Firebase in this build. */
    suspend fun idToken(): String?
    suspend fun appCheckToken(): String?
}

object NoApiCredentials : ApiCredentials {
    override suspend fun idToken(): String? = null
    override suspend fun appCheckToken(): String? = null
}

/** App Check (Play Integrity) is set up on first use, so builds that never call the API don't touch it. */
class FirebaseApiCredentials : ApiCredentials {
    private val appCheck by lazy {
        FirebaseAppCheck.getInstance().apply { installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance()) }
    }

    override suspend fun idToken(): String? = orNull { FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token }

    override suspend fun appCheckToken(): String? = orNull { appCheck.getAppCheckToken(false).await().token }

    private inline fun orNull(block: () -> String?): String? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
