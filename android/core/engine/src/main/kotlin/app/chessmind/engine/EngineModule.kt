package app.chessmind.engine

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import app.chessmind.common.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher

@Module
@InstallIn(SingletonComponent::class)
object EngineModule {
    @Provides
    @Singleton
    fun engineGateway(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher): EngineGateway =
        StockfishEngineGateway(context, io)
}
