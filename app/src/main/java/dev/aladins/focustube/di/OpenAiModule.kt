package dev.aladins.focustube.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.aladins.focustube.data.remote.openai.OpenAiApi
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * OpenAI's Retrofit API on its own OkHttp client: no YouTube key, no YouTube quota counting,
 * longer timeouts (ranking 50 videos can take a while). The key is added per call by
 * OpenAiDataSource; the debug logger redacts it.
 */
@Module
@InstallIn(SingletonComponent::class)
object OpenAiModule {
    private const val TIMEOUT_SECONDS = 60L

    @Provides
    @Singleton
    fun provideOpenAiApi(
        @PlainHttpClient plain: OkHttpClient,
        @DebugInterceptors debugInterceptors: Set<@JvmSuppressWildcards Interceptor>,
        json: Json
    ): OpenAiApi {
        val client =
            plain.newBuilder()
                .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .apply { debugInterceptors.forEach { addInterceptor(it) } }
                .build()
        return Retrofit.Builder()
            .baseUrl(OpenAiApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenAiApi::class.java)
    }
}
