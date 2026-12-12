package app.chessmind.ai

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
    /** Debug builds with a test key talk to Gemini directly; everything else has no AI until the gateway exists. */
    @Provides @Singleton
    fun aiCoach(@IoDispatcher io: CoroutineDispatcher): AiCoach {
        val key = app.chessmind.core.ai.BuildConfig.GEMINI_TEST_KEY
        return if (key.isBlank()) UnavailableAiCoach() else GeminiAiCoach(GeminiClient(key), io)
    }
}
