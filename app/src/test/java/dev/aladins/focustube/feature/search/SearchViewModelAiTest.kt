package dev.aladins.focustube.feature.search

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.ui.PickUndo
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.SearchMode
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.ObserveLibraryMarksUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import dev.aladins.focustube.testing.FakeNetworkMonitor
import dev.aladins.focustube.testing.FakeOpenAiApi
import dev.aladins.focustube.testing.FakeWatchLaterRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.PicksTestRig
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** The Search tab in AI mode over real repositories with the fake YouTube and OpenAI APIs. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelAiTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val watchLater = FakeWatchLaterRepository()
    private val network = FakeNetworkMonitor()

    /** Lets everything run, including searches launched in the app scope (the rig's background scope). */
    private fun TestScope.settle() = repeat(5) {
        advanceUntilIdle()
        runCurrent()
    }

    private fun TestScope.screen(rig: PicksTestRig) = SearchViewModel(
        rig.personas,
        rig.searches,
        rig.quota,
        rig.settings,
        ObserveLibraryMarksUseCase(watchLater, rig.history),
        ToggleWatchLaterUseCase(watchLater),
        rig.searchAi,
        rig.observeHidden,
        rig.channelRig.repository,
        rig.hiddenChannels,
        rig.setThumb,
        MarkCompleteUseCase(rig.history, rig.clock),
        UndoCompleteUseCase(rig.history),
        FollowChannelUseCase(
            rig.channelRig.repository,
            rig.channelRig.sync(rig.personas, rig.settings, backgroundScope)
        ),
        backgroundScope,
        network
    ).also { vm ->
        backgroundScope.launch { vm.uiState.collect {} }
        settle()
    }

    private fun TestScope.search(vm: SearchViewModel, text: String) {
        vm.query.setTextAndPlaceCursorAtEnd(text)
        Snapshot.sendApplyNotifications()
        settle()
        vm.onSearch()
        settle()
    }

    @Test
    fun aiFirstForAPersonaWithAGoalAndAKey_resultsHaveReasons_reopeningIsFree() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        assertEquals(SearchMode.Ai, vm.uiState.value.mode)
        search(vm, "travis picking")
        val state = vm.uiState.value
        assertEquals(15, state.aiResults.size)
        assertEquals("Judged travis-picking-US-p1-0", state.aiResults.first().reason)
        assertNull(state.aiProgress)
        assertFalse(state.goalChanged)
        assertFalse(state.canLoadMore)
        val units = rig.api.unitsSpent

        val again = screen(rig)
        search(again, "Travis Picking")
        assertEquals(15, again.uiState.value.aiResults.size)
        assertEquals(units, rig.api.unitsSpent)
        assertEquals(1, rig.searchRankCalls)
    }

    @Test
    fun theToggleIsRememberedPerPersona_andReSubmitsCacheFirst() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        search(vm, "travis picking")
        val units = rig.api.unitsSpent
        vm.onModeChange(SearchMode.Classic)
        settle()
        assertEquals(SearchMode.Classic, vm.uiState.value.mode)
        assertEquals(units + 101, rig.api.unitsSpent) // Classic page 1
        vm.onModeChange(SearchMode.Ai)
        settle()
        assertEquals(15, vm.uiState.value.aiResults.size)
        assertEquals(units + 101, rig.api.unitsSpent) // the saved AI copy
        assertEquals(1, rig.searchRankCalls)
        vm.onModeChange(SearchMode.Classic)
        settle()
        assertEquals(SearchMode.Classic, screen(rig).uiState.value.mode)
    }

    @Test
    fun aGoalLessPersonaStartsInClassic_andAiStillWorksThere() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        rig.personas.setCurrent(2)
        val vm = screen(rig)
        assertEquals(SearchMode.Classic, vm.uiState.value.mode)
        vm.onModeChange(SearchMode.Ai)
        search(vm, "sourdough starter")
        assertEquals(15, vm.uiState.value.aiResults.size)
        assertFalse(vm.uiState.value.hasGoal)
    }

    @Test
    fun withoutAKeyAiShowsTheKeyStateAndSpendsNothing() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        rig.settings.openAiKey.value = null
        val vm = screen(rig)
        assertEquals(SearchMode.Classic, vm.uiState.value.mode) // first time: no key -> Classic
        vm.onModeChange(SearchMode.Ai)
        search(vm, "travis picking")
        assertEquals(listOf(ApiKey.OpenAi), vm.uiState.value.missingKeys)
        assertFalse(vm.uiState.value.needsYouTubeKey) // the toggle stays, with Use Classic search
        assertEquals(0L, rig.api.unitsSpent)
        assertEquals(0, rig.openAi.chatRequests.size)
    }

    @Test
    fun withoutAYouTubeKeyNeitherModeSearches_andNothingIsSpent() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        rig.settings.youTubeKey.value = null
        val vm = screen(rig)
        vm.onModeChange(SearchMode.Classic)
        search(vm, "travis picking")
        assertEquals(listOf(ApiKey.YouTube), vm.uiState.value.missingKeys)
        assertTrue(vm.uiState.value.needsYouTubeKey)
        vm.onModeChange(SearchMode.Ai)
        search(vm, "travis picking")
        assertEquals(listOf(ApiKey.YouTube), vm.uiState.value.missingKeys)
        rig.settings.openAiKey.value = null
        search(vm, "travis picking")
        assertEquals(listOf(ApiKey.YouTube, ApiKey.OpenAi), vm.uiState.value.missingKeys)
        assertEquals(0L, rig.api.unitsSpent)
        assertEquals(0, rig.openAi.chatRequests.size)
    }

    @Test
    fun thumbsDownHiddenChannelAndCompleteLeaveAtOnce_undoPutsThemBack() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        search(vm, "travis picking")
        val (first, second, third) = vm.uiState.value.aiResults.take(3).map { it.video }

        vm.onThumbDown(first)
        settle()
        assertFalse(first.id in vm.uiState.value.aiResults.map { it.video.id })
        assertTrue(vm.uiState.value.undo is PickUndo.ThumbDown)
        vm.onUndo()
        settle()
        assertTrue(first.id in vm.uiState.value.aiResults.map { it.video.id })

        vm.onNeverShowChannel(second)
        settle()
        assertFalse(second.id in vm.uiState.value.aiResults.map { it.video.id })
        vm.onUndo()
        settle()
        assertTrue(second.id in vm.uiState.value.aiResults.map { it.video.id })

        vm.onToggleComplete(third)
        settle()
        assertFalse(third.id in vm.uiState.value.aiResults.map { it.video.id })
        assertEquals(third, vm.uiState.value.completeUndo)
        vm.onUndoComplete()
        settle()
        assertTrue(third.id in vm.uiState.value.aiResults.map { it.video.id })
        assertEquals(15, vm.uiState.value.aiResults.size)
    }

    @Test
    fun aChangedGoalMarksTheResultsOutOfDate_refreshRanksAgain() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        search(vm, "travis picking")
        rig.personas.update(1, "Guitar", "Learn jazz chords")
        settle()
        assertTrue(vm.uiState.value.goalChanged)
        vm.onRefresh()
        settle()
        assertFalse(vm.uiState.value.goalChanged)
        assertEquals(2, rig.searchRankCalls)
    }

    @Test
    fun aFailedRankShowsTheErrorOverTheSavedResults_tryAgainOnlyRanks() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        search(vm, "travis picking")
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isSearchRank(request)) "not json" else good(request) }
        vm.onRefresh()
        settle()
        assertEquals(15, vm.uiState.value.aiResults.size)
        assertTrue(vm.uiState.value.error != null)
        val units = rig.api.unitsSpent
        rig.openAi.answer = good
        vm.onTryAgain()
        settle()
        assertNull(vm.uiState.value.error)
        assertEquals(units, rig.api.unitsSpent)
    }

    @Test
    fun recentAiSearchesAreSeparateFromClassic() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        search(vm, "travis picking")
        vm.query.setTextAndPlaceCursorAtEnd("")
        Snapshot.sendApplyNotifications()
        settle()
        assertEquals(listOf("travis picking"), vm.uiState.value.recent.map { it.query })
        vm.onModeChange(SearchMode.Classic)
        settle()
        assertEquals(emptyList<String>(), vm.uiState.value.recent.map { it.query })
    }

    @Test
    fun anOfflineRefreshErrorGoesWhenBackOnline_theSavedResultsStayAndNothingRuns() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        search(vm, "travis picking")
        network.isOnline.value = false
        rig.api.failWith = java.io.IOException("offline")
        vm.onRefresh()
        settle()
        assertEquals(AppError.Network, vm.uiState.value.error)
        assertEquals(15, vm.uiState.value.aiResults.size)
        rig.api.failWith = null
        val calls = rig.api.searchCalls

        network.isOnline.value = true
        settle()
        assertNull(vm.uiState.value.error)
        assertEquals(15, vm.uiState.value.aiResults.size)
        assertEquals("travis picking", vm.uiState.value.submittedQuery)
        assertEquals(calls, rig.api.searchCalls)
        assertEquals(1, rig.searchRankCalls)
    }

    @Test
    fun withNothingSavedBackOnlineGoesBackToRecent_theQueryStaysInTheField() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        network.isOnline.value = false
        rig.api.failWith = java.io.IOException("offline")
        search(vm, "hybrid picking")
        assertEquals(AppError.Network, vm.uiState.value.error)
        rig.api.failWith = null

        network.isOnline.value = true
        settle()
        assertNull(vm.uiState.value.error)
        assertNull(vm.uiState.value.submittedQuery)
        assertEquals("hybrid picking", vm.query.text.toString())
        assertEquals(0, rig.searchRankCalls)
    }

    @Test
    fun otherErrorsStayWhenBackOnline_aNewClassicSearchClearsANetworkError() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = screen(rig)
        search(vm, "travis picking")
        val good = rig.openAi.answer
        rig.openAi.answer = { request -> if (FakeOpenAiApi.isSearchRank(request)) "not json" else good(request) }
        network.isOnline.value = false
        vm.onRefresh()
        settle()
        network.isOnline.value = true
        settle()
        assertEquals(AppError.OpenAiBadResponse, vm.uiState.value.error) // not a network error: stays
        rig.openAi.answer = good
        vm.onTryAgain() // ranks the kept candidates and saves, so the next Refresh searches anew
        settle()
        assertNull(vm.uiState.value.error)

        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 9_900)
        network.isOnline.value = false
        vm.onRefresh()
        settle()
        network.isOnline.value = true
        settle()
        assertEquals(AppError.NotEnoughQuota, vm.uiState.value.error)
        rig.quota.status.value = rig.quota.status.value.copy(usedToday = 0)

        // A network error, then a Classic search (while still offline in the app's eyes): it goes.
        rig.api.failWith = java.io.IOException("offline")
        vm.onRefresh()
        settle()
        assertEquals(AppError.Network, vm.uiState.value.error)
        rig.api.failWith = null
        vm.onModeChange(SearchMode.Classic)
        settle()
        vm.onModeChange(SearchMode.Ai)
        settle()
        assertNull(vm.uiState.value.error)
        assertEquals(15, vm.uiState.value.aiResults.size)
    }
}
