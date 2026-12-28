package app.chessmind.auth

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AuthModule {
    /**
     * Firebase when the build has a `google-services.json`; otherwise a device-local stand-in on test builds only
     * (`LOCAL_AUTH`: this library's debug variant, which both the debug and the non-debuggable "internal" app builds
     * use). A release build without Firebase can't create accounts at all. Debug builds made with `SKIP_SIGN_IN`
     * (the default for debug; `-Pchessmind.skipSignIn=false` turns it off) sign a local test player in automatically.
     */
    @Provides @Singleton
    fun authRepository(@ApplicationContext context: Context): AuthRepository = when {
        FirebaseApp.getApps(context).isNotEmpty() -> FirebaseAuthRepository(FirebaseAuth.getInstance())
        app.chessmind.core.auth.BuildConfig.LOCAL_AUTH ->
            LocalDebugAuthRepository(
                context.getSharedPreferences("local_debug_auth", Context.MODE_PRIVATE),
                autoSignIn = app.chessmind.core.auth.BuildConfig.SKIP_SIGN_IN,
            )
        else -> UnconfiguredAuthRepository()
    }

    @Provides @Singleton
    fun apiCredentials(@ApplicationContext context: Context): ApiCredentials =
        if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseApiCredentials() else NoApiCredentials
}
