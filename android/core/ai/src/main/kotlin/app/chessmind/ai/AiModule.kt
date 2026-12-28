package app.chessmind.ai

import app.chessmind.auth.ApiCredentials
import app.chessmind.common.IoDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher

@Module
@InstallIn(SingletonComponent::class)
object AiModule {
    /**
     * The gateway when the build knows its address; otherwise debug builds with a test key talk to Gemini directly, and
     * everything else has no AI: the coach uses its own words.
     */
    @Provides @Singleton
    fun aiCoach(@IoDispatcher io: CoroutineDispatcher, credentials: ApiCredentials): AiCoach {
        val gateway = app.chessmind.core.ai.BuildConfig.GATEWAY_URL
        val key = app.chessmind.core.ai.BuildConfig.GEMINI_TEST_KEY
        return when {
            gateway.isNotBlank() -> GatewayAiCoach(gateway, credentials, io)
            key.isNotBlank() -> GeminiAiCoach(GeminiClient(key), io)
            else -> UnavailableAiCoach()
        }
    }
}
