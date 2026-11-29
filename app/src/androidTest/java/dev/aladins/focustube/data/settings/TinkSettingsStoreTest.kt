package dev.aladins.focustube.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
    fun keyRoundTrips_isStoredEncrypted_andCanBeRemoved() = runTest {
        val key = "test-openai-key-" + UUID.randomUUID()
        assertFalse(store.hasOpenAiKey.first())
        assertNull(store.openAiKey())

        store.setOpenAiKey(key)
        assertTrue(store.hasOpenAiKey.first())
        assertEquals(key, store.openAiKey())

        val stored = dataStore.data.first()[stringPreferencesKey("openai_key")]
        assertNotNull(stored)
        assertFalse(stored!!.contains(key))
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(key))

        store.clearOpenAiKey()
        assertNull(store.openAiKey())
        file.delete()
    }
}
