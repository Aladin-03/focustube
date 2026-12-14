package dev.aladins.focustube.debug

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dev.aladins.focustube.data.remote.youtube.YouTubeKeyInterceptor
import dev.aladins.focustube.di.CaptionDebugInterceptors
import dev.aladins.focustube.di.DebugInterceptors
import okhttp3.Interceptor
import okhttp3.logging.HttpLoggingInterceptor

/**
 * Debug builds only: logs YouTube and OpenAI request lines (BASIC: no headers, no bodies) with the
 * YouTube key replaced by ██ and the Authorization header (OpenAI key) redacted.
 */
@Module
@InstallIn(SingletonComponent::class)
object DebugNetworkModule {
    @Provides
    @IntoSet
    @DebugInterceptors
    fun provideLoggingInterceptor(): Interceptor = redactedLoggingInterceptor()

    @Provides
    @IntoSet
    @CaptionDebugInterceptors
    fun provideCaptionLogger(): Interceptor = CaptionLogInterceptor()
}

/** HTTP logger that never prints the YouTube or OpenAI key (used by debug builds and the redaction tests). */
fun redactedLoggingInterceptor(
    logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT
): HttpLoggingInterceptor = HttpLoggingInterceptor(logger).apply {
    level = HttpLoggingInterceptor.Level.BASIC
    redactQueryParams(YouTubeKeyInterceptor.KEY_PARAM)
    redactHeader("Authorization")
}
