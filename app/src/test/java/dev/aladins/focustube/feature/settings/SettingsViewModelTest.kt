package dev.aladins.focustube.feature.settings

import app.cash.turbine.test
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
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
    fun savingAKeyTestsIt_failuresShowTheError_andRemoveClearsIt() = runTest {
        val settings = FakeSettingsRepository()
        val vm = SettingsViewModel(settings, FakeQuotaRepository(), FakePersonaRepository(listOf(persona(1, "Guitar"))))
        vm.uiState.test {
            assertFalse(expectMostRecentItem().hasOpenAiKey)
            vm.onSaveOpenAiKey("   ") // blank: ignored
            assertEquals(null, settings.openAiKey.value)

            vm.onSaveOpenAiKey("  test-openai-key-1  ")
            val saved = expectMostRecentItem()
            assertTrue(saved.hasOpenAiKey)
            assertEquals(KeyCheck.Works, saved.keyCheck)
            assertEquals("test-openai-key-1", settings.openAiKey.value)

            settings.keyTestResult = AppResult.Failure(AppError.OpenAiKeyRejected)
            vm.onTestOpenAiKey()
            assertEquals(KeyCheck.Failed(AppError.OpenAiKeyRejected), expectMostRecentItem().keyCheck)

            vm.onRemoveOpenAiKey()
            val removed = expectMostRecentItem()
            assertFalse(removed.hasOpenAiKey)
            assertEquals(KeyCheck.NotTested, removed.keyCheck)
        }
    }
}
