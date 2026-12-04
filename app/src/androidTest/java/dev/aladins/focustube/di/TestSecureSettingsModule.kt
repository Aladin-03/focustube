package dev.aladins.focustube.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import dev.aladins.focustube.data.settings.SettingsStore
import dev.aladins.focustube.testing.FakeSettingsStore
import javax.inject.Singleton

/**
 * UI tests use an in-memory secret store, starting with a fake YouTube key (tests of the no-key
 * screens clear it) and no OpenAI key; TinkSettingsStoreTest covers the real one.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [SecureSettingsModule::class])
object TestSecureSettingsModule {
    @Provides
    @Singleton
    fun provideFakeStore(): FakeSettingsStore = FakeSettingsStore(initialYouTubeKey = "test-youtube-key")

    @Provides
    fun provideStore(fake: FakeSettingsStore): SettingsStore = fake
}
