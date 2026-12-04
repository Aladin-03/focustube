package dev.aladins.focustube.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.aladins.focustube.domain.model.ApiKey
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real encrypted store on the phone (Android Keystore + Tink). Uses a made-up key. */
@RunWith(AndroidJUnit4::class)
class TinkSettingsStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "secure-test-${UUID.randomUUID()}.preferences_pb")
    private val dataStore = PreferenceDataStoreFactory.create { file }
    private val store = TinkSettingsStore(context, dataStore)

    @Test
    fun bothKeysRoundTrip_areStoredEncrypted_andRemoveOnlyTheirOwn() = runTest {
        val values = ApiKey.entries.associateWith { "test-$it-key-" + UUID.randomUUID() }
        for (key in ApiKey.entries) {
            assertFalse(store.hasKey(key).first())
            assertNull(store.key(key))
        }
        values.forEach { (key, value) -> store.setKey(key, value) }
        for ((key, value) in values) {
            assertTrue(store.hasKey(key).first())
            assertEquals(value, store.key(key))
        }

        // The OpenAI key keeps the preference name it had since M5, so a saved key still loads.
        for (name in listOf("openai_key", "youtube_key")) {
            val stored = dataStore.data.first()[stringPreferencesKey(name)]
            assertNotNull(stored)
            values.values.forEach { assertFalse(stored!!.contains(it)) }
        }
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        values.values.forEach { assertFalse(raw.contains(it)) }

        store.clearKey(ApiKey.YouTube)
        assertNull(store.key(ApiKey.YouTube))
        assertEquals(values[ApiKey.OpenAi], store.key(ApiKey.OpenAi))
        store.clearKey(ApiKey.OpenAi)
        assertNull(store.key(ApiKey.OpenAi))
        file.delete()
    }
}
