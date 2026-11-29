package dev.aladins.focustube.feature.picks.roadmap

import androidx.lifecycle.SavedStateHandle
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.StageName
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.ObserveLibraryMarksUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import dev.aladins.focustube.navigation.Route
import dev.aladins.focustube.testing.FakeWatchLaterRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.PicksTestRig
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class RoadmapViewModelsTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val watchLater = FakeWatchLaterRepository()

    /** Lets everything run, including builds launched in the app scope (the rig's background scope). */
    private fun TestScope.settle() = repeat(5) {
        advanceUntilIdle()
        runCurrent()
    }

    private fun TestScope.list(rig: PicksTestRig) = RoadmapListViewModel(
        rig.personas,
        rig.settings,
        rig.quota,
        rig.roadmaps,
        rig.buildRoadmap,
        rig.deleteRoadmap
    ).also { vm ->
        backgroundScope.launch { vm.uiState.collect {} }
        settle()
    }

    private fun TestScope.detail(rig: PicksTestRig, id: Long, sameTopic: Boolean = false) = RoadmapViewModel(
        SavedStateHandle(mapOf(Route.Roadmap.ROADMAP_ID_KEY to id, Route.Roadmap.SAME_TOPIC_KEY to sameTopic)),
        rig.personas,
        rig.settings,
        rig.quota,
        rig.channelRig.repository,
        rig.roadmaps,
        rig.hiddenChannels,
        rig.observeHidden,
        ObserveLibraryMarksUseCase(watchLater, rig.history),
        rig.buildRoadmap,
        rig.deleteRoadmap,
        rig.setThumb,
        ToggleWatchLaterUseCase(watchLater),
        MarkCompleteUseCase(rig.history, rig.clock),
        UndoCompleteUseCase(rig.history),
        FollowChannelUseCase(
            rig.channelRig.repository,
            rig.channelRig.sync(rig.personas, rig.settings, backgroundScope)
        ),
        backgroundScope
    ).also { vm ->
        backgroundScope.launch { vm.uiState.collect {} }
        settle()
    }

    @Test
    fun aNewBuildOpensWhenDone_theSameTopicOpensTheSavedOneWithANote_draftRegionsStayOffThePersona() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val vm = list(rig)
        assertEquals("Learn guitar", vm.uiState.value.goal)
        vm.onRegionsApply(listOf(Region("IN")))
        settle()
        assertEquals(listOf(Region("IN")), vm.uiState.value.regions)
        assertEquals(listOf(Region("US"), Region("GB")), rig.personas.observe(1).first()!!.regions)

        vm.onBuild("Learn guitar")
        settle()
        val open = vm.uiState.value.open!!
        assertFalse(open.sameTopic)
        assertEquals(listOf("IN", "IN", "IN"), rig.api.searchedRegions)
        vm.onOpened()
        settle()
        assertEquals(null, vm.uiState.value.open)

        vm.onRegionsApply(listOf(Region("US")))
        vm.onBuild("  learn GUITAR")
        settle()
        assertEquals(OpenRoadmap(open.roadmapId, sameTopic = true), vm.uiState.value.open)
        assertEquals(3, rig.api.searchCalls) // nothing spent
    }

    @Test
    fun deleteHidesItFromTheList_undoBringsItBack() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val id = (
            rig.buildRoadmap(
                1,
                "Learn guitar",
                listOf(Region("US"))
            ) as dev.aladins.focustube.core.common.result.AppResult.Success
            ).value
        val vm = list(rig)
        val screen = detail(rig, id)
        screen.onDelete()
        settle()
        assertTrue(screen.uiState.value.isGone)
        assertTrue(vm.uiState.value.roadmaps.isEmpty())
        assertEquals(id, vm.uiState.value.pendingDelete)
        vm.onUndoDelete(id)
        settle()
        assertEquals(listOf(id), vm.uiState.value.roadmaps.map { it.id })
    }

    @Test
    fun thumbsDownLeavesAtOnce_watchedStays_doneCollapses_newRegionsRebuild() = runTest {
        val rig = PicksTestRig(folder.root, backgroundScope)
        val id = (
            rig.buildRoadmap(
                1,
                "Learn guitar",
                listOf(Region("US"))
            ) as dev.aladins.focustube.core.common.result.AppResult.Success
            ).value
        val vm = detail(rig, id, sameTopic = true)
        assertTrue(vm.uiState.value.showSameTopicNote)
        val beginner = vm.uiState.value.stages.first()
        val (watched, disliked) = beginner.videos.take(2).map { it.video }

        rig.history.save(1, watched.id, WatchProgress(400, 664, true), Instant.fromEpochMilliseconds(0))
        vm.onThumbDown(disliked)
        settle()
        val now = vm.uiState.value.stages.first().videos.map { it.video.id }
        assertTrue(watched.id in now)
        assertFalse(disliked.id in now)
        vm.onUndo()
        settle()
        assertTrue(disliked.id in vm.uiState.value.stages.first().videos.map { it.video.id })

        vm.onToggleDone(beginner)
        settle()
        assertTrue(vm.uiState.value.stages.first().isDone)
        assertEquals(setOf(StageName.Beginner), vm.uiState.value.collapsed)

        val searches = rig.api.searchCalls
        vm.onRegionsApply(listOf(Region("US"), Region("IN")))
        settle()
        assertEquals(searches + 3, rig.api.searchCalls)
        assertEquals("IN", rig.api.searchedRegions[searches])
        assertEquals(listOf(Region("US"), Region("IN")), vm.uiState.value.roadmap!!.regions)
        assertTrue(vm.uiState.value.stages.first().isDone) // Done kept by name
    }
}
