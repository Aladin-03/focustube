package dev.aladins.focustube.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import dev.aladins.focustube.data.settings.DevYouTubeKey
import dev.aladins.focustube.debug.DevYouTubeKeyModule

/** UI tests never use the developer key from local.properties: keys come only from the fake store. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DevYouTubeKeyModule::class])
object TestDevYouTubeKeyModule {
    @Provides
    fun provideNoDevKey(): DevYouTubeKey = DevYouTubeKey { "" }
}
