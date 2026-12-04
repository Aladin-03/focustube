package dev.aladins.focustube.debug

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.aladins.focustube.BuildConfig
import dev.aladins.focustube.data.settings.DevYouTubeKey

/**
 * Debug builds only: the developer YouTube key from `local.properties` (BuildConfig.DEV_YOUTUBE_KEY,
 * which exists only in the debug build type). Used when no key is saved; see ApiKeys.
 */
@Module
@InstallIn(SingletonComponent::class)
object DevYouTubeKeyModule {
    @Provides
    fun provideDevYouTubeKey(): DevYouTubeKey = DevYouTubeKey { BuildConfig.DEV_YOUTUBE_KEY }
}
