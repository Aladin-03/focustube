package dev.aladins.focustube.data.settings

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.aladins.focustube.di.SecurePreferences
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * [SettingsStore] encrypted with Tink (AES-256-GCM). Tink's keyset is itself encrypted by a master
 * key in the Android Keystore, so the key can't be read off the phone's storage. Only the
 * ciphertext is written to the separate `secure_settings` DataStore. If decryption ever fails
 * (e.g. the Keystore key was reset), the key counts as not set and the user types it again.
 */
@Singleton
class TinkSettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @SecurePreferences private val dataStore: DataStore<Preferences>
) : SettingsStore {
    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    override val hasOpenAiKey: Flow<Boolean> = dataStore.data.map { it[OPENAI_KEY] != null }

    override suspend fun openAiKey(): String? = withContext(Dispatchers.IO) {
        val stored = dataStore.data.first()[OPENAI_KEY] ?: return@withContext null
        try {
            String(aead.decrypt(Base64.decode(stored, Base64.NO_WRAP), ASSOCIATED_DATA), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override suspend fun setOpenAiKey(key: String) = withContext(Dispatchers.IO) {
        val encrypted = Base64.encodeToString(
            aead.encrypt(key.toByteArray(Charsets.UTF_8), ASSOCIATED_DATA),
            Base64.NO_WRAP
        )
        dataStore.edit { it[OPENAI_KEY] = encrypted }
        Unit
    }

    override suspend fun clearOpenAiKey() {
        dataStore.edit { it.remove(OPENAI_KEY) }
    }

    private companion object {
        val OPENAI_KEY = stringPreferencesKey("openai_key")
        val ASSOCIATED_DATA = "focustube.openai_key".toByteArray(Charsets.UTF_8)
        const val KEYSET_NAME = "focustube_keyset"
        const val KEYSET_PREFS = "focustube_keyset_prefs"
        const val MASTER_KEY_URI = "android-keystore://focustube_master_key"
    }
}
