package dev.aladins.focustube.navigation

import dev.aladins.focustube.testing.ChannelTestRig
import dev.aladins.focustube.testing.FakePersonaRepository
import dev.aladins.focustube.testing.FakeSearchRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.PicksTestRig
import dev.aladins.focustube.testing.fakeChannelRepository
import dev.aladins.focustube.testing.persona
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun noPersonaNeedsWelcome() = runTest {
        assertEquals(
            AppUiState.NeedsWelcome,
            AppViewModel(
                FakePersonaRepository(),
                FakeSearchRepository(),
                fakeChannelRepository(),
                ChannelTestRig().relevance,
                PicksTestRig(folder.root, backgroundScope).picks
            ).uiState.value
        )
    }

    @Test
    fun readyWithCurrentPersona_andFollowsSwitches() = runTest {
        val repo = FakePersonaRepository(listOf(persona(1, "Guitar"), persona(2, "General")), currentId = 2)
        val vm = AppViewModel(
            repo,
            FakeSearchRepository(),
            fakeChannelRepository(),
            ChannelTestRig().relevance,
            PicksTestRig(folder.root, backgroundScope).picks
        )
        assertEquals("General", (vm.uiState.value as AppUiState.Ready).persona.name)
        repo.setCurrent(1)
        assertEquals("Guitar", (vm.uiState.value as AppUiState.Ready).persona.name)
    }
}
