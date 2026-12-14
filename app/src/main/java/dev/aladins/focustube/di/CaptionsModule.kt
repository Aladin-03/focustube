package dev.aladins.focustube.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import dev.aladins.focustube.data.remote.captions.CaptionClient
import dev.aladins.focustube.data.remote.captions.CaptionReader
import dev.aladins.focustube.data.remote.captions.MemoryCookieJar
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient

/** Debug interceptors for the caption client (a logger that prints only method, host, path and status). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CaptionDebugInterceptors

/** Declares the (possibly empty) set of caption debug interceptors. */
@Module
@InstallIn(SingletonComponent::class)
interface CaptionDebugInterceptorsDeclarations {
    @Multibinds
    @CaptionDebugInterceptors
    fun captionDebugInterceptors(): Set<Interceptor>
}

/**
 * The caption reader's own OkHttp client (ARCHITECTURE "Caption reader"): no YouTube key and no
 * quota interceptor (these calls cost no units), cookies in memory only, a 15 s limit per request.
 * The user's keys are never sent to these hosts.
 */
@Module
@InstallIn(SingletonComponent::class)
object CaptionsModule {
    private const val TIMEOUT_SECONDS = 15L

    @Provides
    @Singleton
    fun provideCookieJar(): MemoryCookieJar = MemoryCookieJar()

    @Provides
    @Singleton
    fun provideCaptionReader(
        cookies: MemoryCookieJar,
        json: Json,
        @CaptionDebugInterceptors debugInterceptors: Set<@JvmSuppressWildcards Interceptor>
    ): CaptionReader {
        val client = OkHttpClient.Builder()
            .cookieJar(cookies)
            .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .apply { debugInterceptors.forEach { addInterceptor(it) } }
            .build()
        return CaptionReader(client, cookies, json, CaptionClient.BASE_URL.toHttpUrl())
    }
}
