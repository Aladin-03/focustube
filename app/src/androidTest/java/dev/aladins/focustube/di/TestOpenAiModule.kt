package dev.aladins.focustube.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import dev.aladins.focustube.data.remote.openai.OpenAiApi
import dev.aladins.focustube.testing.FakeOpenAiApi
import javax.inject.Singleton

/** UI tests never call OpenAI: the API is [FakeOpenAiApi], scoring by goal keywords (tests inject it to check calls). */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [OpenAiModule::class])
object TestOpenAiModule {
    @Provides
    @Singleton
    fun provideFakeOpenAiApi(): FakeOpenAiApi = FakeOpenAiApi(FakeOpenAiApi.scoreByKeywords())

    @Provides
    fun provideOpenAiApi(fake: FakeOpenAiApi): OpenAiApi = fake
}
