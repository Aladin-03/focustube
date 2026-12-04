package dev.aladins.focustube.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.youtube.YouTubeDataSource
import dev.aladins.focustube.data.settings.ApiKeys
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.data.settings.DevYouTubeKey
import dev.aladins.focustube.data.settings.KeyStatus
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyCheck
import dev.aladins.focustube.domain.model.KeySource
import dev.aladins.focustube.testing.FakeOpenAiApi
import dev.aladins.focustube.testing.FakeSettingsStore
import dev.aladins.focustube.testing.FakeYouTubeApi
import java.io.File
import java.util.Optional
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Both keys are saved, tested and removed by the same code; the YouTube test is one counted unit. */
class DefaultSettingsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store = FakeSettingsStore()
    private val youTubeApi = FakeYouTubeApi()
    private val openAiApi = FakeOpenAiApi()
    private val keyStatus = KeyStatus()
    private val json = Json { ignoreUnknownKeys = true }

    private fun TestScope.repository(devKey: String? = null): Pair<DefaultSettingsRepository, AppPreferences> {
        val prefs =
            AppPreferences(
                PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "p.preferences_pb") }
            )
        val dev = Optional.ofNullable(devKey?.let { value -> DevYouTubeKey { value } })
        val repo =
            DefaultSettingsRepository(
                prefs,
                store,
                ApiKeys(store, prefs, dev),
                keyStatus,
                YouTubeDataSource(youTubeApi, json, keyStatus),
                OpenAiDataSource(openAiApi, store, json, keyStatus),
                backgroundScope
            )
        return repo to prefs
    }

    @Test
    fun savingEitherKeyStoresItTrimmed_thenTestsIt_youTubeForOneUnit_openAiForFree() = runTest {
        val (repo, _) = repository()
        repo.saveAndTestKey(ApiKey.YouTube, "  test-youtube-key  ")
        assertEquals("test-youtube-key", store.key(ApiKey.YouTube))
        assertEquals(KeyCheck.Works, repo.observeKeyCheck(ApiKey.YouTube).first())
        assertEquals(1L, youTubeApi.unitsSpent)

        repo.saveAndTestKey(ApiKey.OpenAi, "test-openai-key")
        assertEquals("test-openai-key", store.key(ApiKey.OpenAi))
        assertEquals(KeyCheck.Works, repo.observeKeyCheck(ApiKey.OpenAi).first())
        assertEquals(1, openAiApi.modelCalls)
        assertEquals(1L, youTubeApi.unitsSpent) // the OpenAI test costs no YouTube units

        repo.saveAndTestKey(ApiKey.OpenAi, "   ") // blank: ignored
        assertEquals("test-openai-key", store.key(ApiKey.OpenAi))
    }

    @Test
    fun aWrongKeyStaysSaved_withTheErrorShown() = runTest {
        val (repo, _) = repository()
        openAiApi.rejectKey = true
        repo.saveAndTestKey(ApiKey.OpenAi, "test-wrong-key")
        assertEquals("test-wrong-key", store.key(ApiKey.OpenAi))
        assertEquals(KeyCheck.Failed(AppError.OpenAiKeyRejected), repo.observeKeyCheck(ApiKey.OpenAi).first())
        assertTrue(repo.observeHasKey(ApiKey.OpenAi).first())
    }

    @Test
    fun removingAKeyForgetsItAndItsCheck_andTheYouTubeOneSwitchesTheDeveloperKeyOff() = runTest {
        val (repo, prefs) = repository(devKey = "dev-youtube")
        assertEquals(KeySource.Developer, repo.observeKeySource(ApiKey.YouTube).first())
        repo.testKey(ApiKey.YouTube)
        assertEquals(KeyCheck.Works, repo.observeKeyCheck(ApiKey.YouTube).first())

        repo.removeKey(ApiKey.YouTube)
        assertEquals(KeySource.None, repo.observeKeySource(ApiKey.YouTube).first())
        assertEquals(KeyCheck.NotTested, repo.observeKeyCheck(ApiKey.YouTube).first())
        assertTrue(prefs.devKeyOff.first())
        assertEquals(listOf(ApiKey.YouTube, ApiKey.OpenAi), repo.observeMissingKeys(ApiKey.entries.toSet()).first())

        store.setKey(ApiKey.OpenAi, "test-openai-key")
        repo.removeKey(ApiKey.OpenAi)
        assertFalse(repo.observeHasKey(ApiKey.OpenAi).first())
    }

    @Test
    fun theKeysWelcomeFlag() = runTest {
        val (repo, _) = repository()
        assertFalse(repo.observeKeysIntroSeen().first())
        repo.setKeysIntroSeen()
        assertTrue(repo.observeKeysIntroSeen().first())
    }
}
