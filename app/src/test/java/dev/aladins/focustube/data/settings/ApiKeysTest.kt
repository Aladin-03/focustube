package dev.aladins.focustube.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeySource
import dev.aladins.focustube.testing.FakeSettingsStore
import java.io.File
import java.util.Optional
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Which key a call uses: saved first, then (debug only, YouTube only) the developer key unless switched off. */
class ApiKeysTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store = FakeSettingsStore()

    private fun TestScope.keys(devKey: String?, file: String = "p"): Pair<ApiKeys, AppPreferences> {
        val prefs =
            AppPreferences(
                PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "$file.preferences_pb") }
            )
        val dev = Optional.ofNullable(devKey?.let { value -> DevYouTubeKey { value } })
        return ApiKeys(store, prefs, dev) to prefs
    }

    @Test
    fun releaseAndStaging_noBinding_meanNoKeyUntilOneIsSaved() = runTest {
        val (keys, _) = keys(devKey = null)
        for (key in ApiKey.entries) {
            assertEquals(KeySource.None, keys.source(key).first())
            assertNull(keys.value(key))
        }
        store.setKey(ApiKey.YouTube, "saved-youtube")
        assertEquals(KeySource.Saved, keys.source(ApiKey.YouTube).first())
        assertEquals("saved-youtube", keys.value(ApiKey.YouTube))
    }

    @Test
    fun debug_theDeveloperKeyIsTheFallback_forYouTubeOnly_andASavedKeyWins() = runTest {
        val (keys, _) = keys(devKey = "dev-youtube")
        assertEquals(KeySource.Developer, keys.source(ApiKey.YouTube).first())
        assertEquals("dev-youtube", keys.value(ApiKey.YouTube))
        assertEquals(KeySource.None, keys.source(ApiKey.OpenAi).first())
        assertNull(keys.value(ApiKey.OpenAi))

        store.setKey(ApiKey.YouTube, "saved-youtube")
        assertEquals(KeySource.Saved, keys.source(ApiKey.YouTube).first())
        assertEquals("saved-youtube", keys.value(ApiKey.YouTube))
    }

    @Test
    fun debug_switchedOff_orBlankInLocalProperties_meansNoKey() = runTest {
        val (keys, prefs) = keys(devKey = "dev-youtube")
        prefs.setDevKeyOff(true)
        assertEquals(KeySource.None, keys.source(ApiKey.YouTube).first())
        assertNull(keys.value(ApiKey.YouTube))
        prefs.setDevKeyOff(false)
        assertEquals("dev-youtube", keys.value(ApiKey.YouTube))

        val (blank, _) = keys(devKey = "  ", file = "blank")
        assertEquals(KeySource.None, blank.source(ApiKey.YouTube).first())
        assertNull(blank.value(ApiKey.YouTube))
    }
}
