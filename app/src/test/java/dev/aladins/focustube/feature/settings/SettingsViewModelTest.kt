package dev.aladins.focustube.feature.settings

import app.cash.turbine.test
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyCheck
import dev.aladins.focustube.domain.model.KeySource
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.testing.FakePersonaRepository
import dev.aladins.focustube.testing.FakeQuotaRepository
import dev.aladins.focustube.testing.FakeSettingsRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.persona
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun showsDefaultsQuotaAndArchivedCount_andSavesNewDefaults() = runTest {
        val settings = FakeSettingsRepository()
        val vm =
            SettingsViewModel(
                settings,
                FakeQuotaRepository(used = 1_240),
                FakePersonaRepository(listOf(persona(1, "Guitar"), persona(2, "Old", archivedMinute = 9)))
            )
        vm.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(Region.Defaults, state.defaultRegions)
            assertEquals(1_240L, state.quota?.usedToday)
            assertEquals(1, state.archivedCount)

            vm.onDefaultRegionsApply(listOf(Region("NL"), Region("DE")))
            assertEquals(listOf("NL", "DE"), expectMostRecentItem().defaultRegions.map { it.code })
        }
    }

    @Test
    fun bothKeysSaveTestAndRemoveThroughTheSameCode() = runTest {
        val settings = FakeSettingsRepository().apply { youTubeKey.value = null }
        val vm = SettingsViewModel(settings, FakeQuotaRepository(), FakePersonaRepository(listOf(persona(1, "Guitar"))))
        vm.uiState.test {
            for (key in ApiKey.entries) {
                val stored = if (key == ApiKey.YouTube) settings.youTubeKey else settings.openAiKey
                settings.keyTestResult = AppResult.Success(Unit)
                assertFalse(vm.uiState.value.key(key).hasKey)
                vm.onSaveKey(key, "   ") // blank: ignored
                assertEquals(null, stored.value)

                vm.onSaveKey(key, "  test-$key-1  ")
                val saved = vm.uiState.value.key(key)
                assertEquals(KeySource.Saved, saved.source)
                assertEquals(KeyCheck.Works, saved.check)
                assertEquals("test-$key-1", stored.value)

                // A key that fails stays saved, with the error shown.
                val rejected = if (key == ApiKey.YouTube) AppError.YouTubeKeyRejected else AppError.OpenAiKeyRejected
                settings.keyTestResult = AppResult.Failure(rejected)
                vm.onSaveKey(key, "test-$key-wrong")
                val wrong = vm.uiState.value.key(key)
                assertTrue(wrong.hasKey)
                assertEquals(KeyCheck.Failed(rejected), wrong.check)

                vm.onTestKey(key) // the same result again: the state doesn't change

                vm.onRemoveKey(key)
                val removed = vm.uiState.value.key(key)
                assertEquals(KeySource.None, removed.source)
                assertEquals(KeyCheck.NotTested, removed.check)
            }
            assertEquals(
                listOf(ApiKey.YouTube, ApiKey.YouTube, ApiKey.YouTube, ApiKey.OpenAi, ApiKey.OpenAi, ApiKey.OpenAi),
                settings.tested
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun theDeveloperKeyShowsAsSuch_andRemovingItSwitchesItOff() = runTest {
        val settings = FakeSettingsRepository().apply {
            youTubeKey.value = null
            developerKey.value = true
        }
        val vm = SettingsViewModel(settings, FakeQuotaRepository(), FakePersonaRepository(listOf(persona(1, "Guitar"))))
        vm.uiState.test {
            assertEquals(KeySource.Developer, expectMostRecentItem().youTubeKey.source)
            vm.onRemoveKey(ApiKey.YouTube)
            assertEquals(KeySource.None, expectMostRecentItem().youTubeKey.source)
        }
    }
}
