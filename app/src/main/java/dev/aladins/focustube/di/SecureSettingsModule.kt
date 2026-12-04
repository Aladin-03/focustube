package dev.aladins.focustube.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.aladins.focustube.data.settings.DevYouTubeKey
import dev.aladins.focustube.data.settings.SettingsStore
import dev.aladins.focustube.data.settings.TinkSettingsStore
import javax.inject.Qualifier
import javax.inject.Singleton

/** The DataStore that holds only encrypted values (the YouTube and OpenAI keys), apart from app preferences. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SecurePreferences

/** Provides the encrypted [SettingsStore] (Tink + Android Keystore) and its own DataStore file. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SecureSettingsModule {
    @Binds
    abstract fun bindSettingsStore(store: TinkSettingsStore): SettingsStore

    companion object {
        private const val SECURE_SETTINGS_FILE = "secure_settings"

        @Provides
        @Singleton
        @SecurePreferences
        fun provideSecurePreferences(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile(SECURE_SETTINGS_FILE) }
    }
}

/**
 * Declares the optional developer YouTube key. Only the debug build binds it (src/debug); release
 * and staging leave it empty, so their code has no way to reach a key.
 */
@Module
@InstallIn(SingletonComponent::class)
interface DevYouTubeKeyDeclarations {
    @BindsOptionalOf
    fun devYouTubeKey(): DevYouTubeKey
}
