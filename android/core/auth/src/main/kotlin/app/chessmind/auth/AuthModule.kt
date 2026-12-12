package app.chessmind.auth

import android.content.Context
import android.content.pm.ApplicationInfo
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
     * Firebase when the build has a `google-services.json`; otherwise a device-local stand-in on debuggable builds
     * only. A release build without Firebase can't create accounts at all. Debug builds made with `SKIP_SIGN_IN`
     * (the default for debug; `-Pchessmind.skipSignIn=false` turns it off) sign a local test player in automatically.
     */
    @Provides @Singleton
    fun authRepository(@ApplicationContext context: Context): AuthRepository = when {
        FirebaseApp.getApps(context).isNotEmpty() -> FirebaseAuthRepository(FirebaseAuth.getInstance())
        context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 ->
            LocalDebugAuthRepository(
                context.getSharedPreferences("local_debug_auth", Context.MODE_PRIVATE),
                autoSignIn = app.chessmind.core.auth.BuildConfig.SKIP_SIGN_IN,
            )
        else -> UnconfiguredAuthRepository()
    }
}
