package dev.aladins.focustube.feature.onboarding.keys

import app.cash.turbine.test
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyCheck
import dev.aladins.focustube.testing.FakeSettingsRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class KeysWelcomeViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val settings = FakeSettingsRepository().apply { youTubeKey.value = null }

    @Test
    fun savingEachKeyTestsIt_likeSettings() = runTest {
        val vm = KeysWelcomeViewModel(settings)
        vm.uiState.test {
            assertFalse(expectMostRecentItem().youTubeKey.hasKey)
            vm.onSaveKey(ApiKey.YouTube, "test-youtube-key")
            assertEquals(KeyCheck.Works, expectMostRecentItem().youTubeKey.check)

            settings.keyTestResult = AppResult.Failure(AppError.OpenAiKeyRejected)
            vm.onSaveKey(ApiKey.OpenAi, "test-wrong-key")
            val state = expectMostRecentItem()
            assertTrue(state.openAiKey.hasKey)
            assertEquals(KeyCheck.Failed(AppError.OpenAiKeyRejected), state.openAiKey.check)
            assertEquals(listOf(ApiKey.YouTube, ApiKey.OpenAi), settings.tested)
        }
    }

    @Test
    fun closeOrContinue_withNoKeys_marksItSeen_thenGoesOn() = runTest {
        val vm = KeysWelcomeViewModel(settings)
        var done = false
        vm.onDone { done = true }
        assertTrue(done)
        assertTrue(settings.introSeen.value)
        assertEquals(null, settings.youTubeKey.value)
        assertEquals(null, settings.openAiKey.value)
    }
}
