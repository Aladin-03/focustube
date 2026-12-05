package dev.aladins.focustube.feature.picks

import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import dev.aladins.focustube.testing.FakeWatchLaterRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.PicksTestRig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PicksViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.setUp(): Pair<PicksTestRig, PicksViewModel> {
        val rig = PicksTestRig(folder.root, backgroundScope)
        return rig to viewModel(rig)
    }

    /** A Picks screen over [rig] (a second one is the tab reopened, or the app restarted). */
    private fun TestScope.viewModel(rig: PicksTestRig): PicksViewModel {
        val watchLater = FakeWatchLaterRepository()
        val vm = PicksViewModel(
            personas = rig.personas,
            settings = rig.settings,
            quota = rig.quota,
            picks = rig.picks,
            feedback = rig.feedback,
            hiddenChannels = rig.hiddenChannels,
            channels = rig.channelRig.repository,
            watchLater = watchLater,
            observeHidden = rig.observeHidden,
            buildList = rig.buildList,
            refresh = rig.refresh,
            setThumb = rig.setThumb,
            toggleWatchLater = ToggleWatchLaterUseCase(watchLater),
            followChannel =
                FollowChannelUseCase(
                    rig.channelRig.repository,
                    rig.channelRig.sync(rig.personas, rig.settings, backgroundScope)
                )
        )
        backgroundScope.launch { vm.uiState.collect {} }
        settle()
        return vm
    }

    /** Lets everything run, including Refreshes launched in the app scope (the rig's background scope). */
    private fun TestScope.settle() {
        repeat(SETTLE_ROUNDS) {
            advanceUntilIdle()
            runCurrent()
        }
    }

    private fun PicksViewModel.state() = uiState.value

    @Test
    fun theOpenViewIsRememberedPerPersona() = runTest {
        val (rig, vm) = setUp()
        assertEquals(PicksView.ForYou, vm.state().view)
        vm.onViewChange(PicksView.Roadmap)
        settle()
        assertEquals(PicksView.Roadmap, vm.state().view)
        assertEquals(PicksView.Roadmap, viewModel(rig).state().view) // reopened
        rig.personas.setCurrent(2)
        settle()
        assertEquals(PicksView.ForYou, vm.state().view)
    }

    @Test
    fun goalLessAndKeyLessPersonas_picksNeedBothKeys_youTubeFirst() = runTest {
        val (rig, vm) = setUp()
        settle()
        assertTrue(vm.state().hasGoal)
        assertEquals(emptyList<ApiKey>(), vm.state().missingKeys)
        rig.settings.openAiKey.value = null
        settle()
        assertEquals(listOf(ApiKey.OpenAi), vm.state().missingKeys)
        assertFalse(vm.state().canRefresh)
        rig.settings.youTubeKey.value = null
        settle()
        assertEquals(listOf(ApiKey.YouTube, ApiKey.OpenAi), vm.state().missingKeys)
        rig.settings.openAiKey.value = "test-openai-key"
        settle()
        assertEquals(listOf(ApiKey.YouTube), vm.state().missingKeys)
        rig.settings.developerKey.value = true // a debug build's developer key counts as a key
        settle()
        assertEquals(emptyList<ApiKey>(), vm.state().missingKeys)
        rig.personas.setCurrent(2) // General, no goal
        settle()
        assertFalse(vm.state().hasGoal)
    }

    @Test
    fun findPicksShows12_showMoreAddsTheRestForFree_thenTheEnd_andReopeningSpendsNothing() = runTest {
        val (rig, vm) = setUp()
        settle()
        assertFalse(vm.state().hasBatch)
        vm.onRefresh()
        settle()
        assertEquals(12, vm.state().picks.size)
        assertTrue(vm.state().hasMore)
        val units = rig.api.unitsSpent
        val calls = rig.openAi.chatRequests.size

        vm.onShowMore()
        settle()
        assertEquals(24, vm.state().picks.size)
        vm.onShowMore()
        settle()
        assertEquals(36, vm.state().picks.size)
        assertTrue(vm.state().isBatchUsedUp)

        // A new screen (reopening the tab, or after a restart) shows the same picks and pages.
        val again = viewModel(rig)
        settle()
        assertEquals(vm.state().picks, again.state().picks)
        assertEquals(units, rig.api.unitsSpent)
        assertEquals(calls, rig.openAi.chatRequests.size)
    }

    @Test
    fun thumbsDownAndNeverShowDropAPickAtOnce_undoPutsItBackInPlace() = runTest {
        val (rig, vm) = setUp()
        vm.onRefresh()
        settle()
        val before = vm.state().picks
        val third = before[2]

        vm.onThumbDown(third)
        settle()
        assertEquals(11, vm.state().picks.size)
        assertFalse(third in vm.state().picks)
        assertTrue(vm.state().undo is PickUndo.ThumbDown)
        vm.onUndo()
        settle()
        assertEquals(before, vm.state().picks)

        vm.onNeverShowChannel(third)
        settle()
        assertFalse(third in vm.state().picks)
        assertEquals(setOf(third.video.channelId), rig.hiddenChannels.observeIds(1).first())
        vm.onUndo()
        settle()
        assertEquals(before, vm.state().picks)
        assertNull(vm.state().undo)

        vm.onThumbUp(before[0])
        settle()
        assertEquals(Thumb.Up, vm.state().thumbs[before[0].video.id])
        assertEquals(12, vm.state().picks.size)
    }

    @Test
    fun aGoalChangeMarksThePicksOutOfDate_withoutRunningAnything() = runTest {
        val (rig, vm) = setUp()
        vm.onRefresh()
        settle()
        val calls = rig.openAi.chatRequests.size
        rig.personas.update(1, "Guitar", "Learn bass")
        settle()
        assertTrue(vm.state().isGoalChanged)
        assertEquals(12, vm.state().picks.size)
        assertEquals(calls, rig.openAi.chatRequests.size)
    }

    @Test
    fun applyingDifferentRegionsRefreshesWithThem_sameRegionsDoNothing() = runTest {
        val (rig, vm) = setUp()
        settle()
        vm.onRegionsApply(listOf(Region("US"), Region("GB")))
        settle()
        assertEquals(0, rig.api.searchCalls)
        vm.onRegionsApply(listOf(Region("IN")))
        settle()
        assertEquals(listOf("IN", "IN", "IN", "IN"), rig.api.searchedRegions)
        assertEquals(listOf(Region("IN")), vm.state().regions)
        assertTrue(vm.state().hasBatch)
    }

    @Test
    fun atTheDailyLimitRefreshIsOff_andTheSavedPicksStay() = runTest {
        val (rig, vm) = setUp()
        vm.onRefresh()
        settle()
        rig.quota.exhaust()
        settle()
        assertTrue(vm.state().isLimitReached)
        assertFalse(vm.state().canRefresh)
        val units = rig.api.unitsSpent
        vm.onRefresh()
        settle()
        assertEquals(units, rig.api.unitsSpent)
        assertEquals(12, vm.state().picks.size)
    }

    private companion object {
        const val SETTLE_ROUNDS = 5
    }
}
