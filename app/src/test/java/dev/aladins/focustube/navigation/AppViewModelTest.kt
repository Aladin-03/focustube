package dev.aladins.focustube.navigation

import dev.aladins.focustube.domain.repository.ContentScoreRepository
import dev.aladins.focustube.domain.repository.SummaryRepository
import dev.aladins.focustube.testing.ChannelTestRig
import dev.aladins.focustube.testing.FakeCaptionRepository
import dev.aladins.focustube.testing.FakePersonaRepository
import dev.aladins.focustube.testing.FakeSearchRepository
import dev.aladins.focustube.testing.FakeSettingsRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.PicksTestRig
import dev.aladins.focustube.testing.fakeChannelRepository
import dev.aladins.focustube.testing.persona
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.appViewModel(repo: FakePersonaRepository, settings: FakeSettingsRepository) = AppViewModel(
        repo,
        FakeSearchRepository(),
        fakeChannelRepository(),
        ChannelTestRig().relevance,
        PicksTestRig(folder.root, backgroundScope).picks,
        settings,
        FakeCaptionRepository(),
        object : ContentScoreRepository {
            override suspend fun removeStale() = Unit
        },
        object : SummaryRepository {
            override suspend fun removeStale() = Unit
        }
    )

    @Test
    fun firstOpenShowsTheKeysWelcome_thenWelcome() = runTest {
        val settings = FakeSettingsRepository()
        val vm = appViewModel(FakePersonaRepository(), settings)
        assertEquals(AppUiState.NeedsKeysIntro, vm.uiState.value)
        settings.setKeysIntroSeen()
        assertEquals(AppUiState.NeedsWelcome, vm.uiState.value)
    }

    @Test
    fun anInstallWithPersonasNeverSeesTheKeysWelcome_evenAfterDeletingThemAll() = runTest {
        val settings = FakeSettingsRepository()
        val repo = FakePersonaRepository(listOf(persona(1, "Guitar")), currentId = 1)
        val vm = appViewModel(repo, settings)
        assertTrue(vm.uiState.value is AppUiState.Ready)
        assertTrue(settings.introSeen.value)
        repo.delete(1)
        assertEquals(AppUiState.NeedsWelcome, vm.uiState.value)
    }

    @Test
    fun onlyArchivedPersonasNeedWelcome_notTheKeysWelcome() = runTest {
        val repo = FakePersonaRepository(listOf(persona(1, "Old", archivedMinute = 9)))
        assertEquals(AppUiState.NeedsWelcome, appViewModel(repo, FakeSettingsRepository()).uiState.value)
    }

    @Test
    fun readyWithCurrentPersona_andFollowsSwitches() = runTest {
        val repo = FakePersonaRepository(listOf(persona(1, "Guitar"), persona(2, "General")), currentId = 2)
        val vm = appViewModel(repo, FakeSettingsRepository())
        assertEquals("General", (vm.uiState.value as AppUiState.Ready).persona.name)
        repo.setCurrent(1)
        assertEquals("Guitar", (vm.uiState.value as AppUiState.Ready).persona.name)
    }
}
