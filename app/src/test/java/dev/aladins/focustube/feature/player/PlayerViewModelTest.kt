package dev.aladins.focustube.feature.player

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.domain.model.Thumb
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.MarkWatchedUseCase
import dev.aladins.focustube.domain.usecase.ParseChaptersUseCase
import dev.aladins.focustube.domain.usecase.SetThumbUseCase
import dev.aladins.focustube.domain.usecase.SummarizeVideoUseCase
import dev.aladins.focustube.domain.usecase.TrimCaptionsUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import dev.aladins.focustube.navigation.Route
import dev.aladins.focustube.testing.FakeCaptionRepository
import dev.aladins.focustube.testing.FakeHistoryRepository
import dev.aladins.focustube.testing.FakeNetworkMonitor
import dev.aladins.focustube.testing.FakePersonaRepository
import dev.aladins.focustube.testing.FakeSettingsRepository
import dev.aladins.focustube.testing.FakeSummaryRepository
import dev.aladins.focustube.testing.FakeVideoRepository
import dev.aladins.focustube.testing.FakeWatchLaterRepository
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.feedbackRepository
import dev.aladins.focustube.testing.persona
import dev.aladins.focustube.testing.video
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val personas = FakePersonaRepository(listOf(persona(1, "Guitar")), currentId = 1)
    private val history = FakeHistoryRepository()
    private val watchLater = FakeWatchLaterRepository()
    private val feedback = feedbackRepository()
    private val clock = object : Clock {
        override fun now() = Instant.parse("2026-11-27T12:00:00Z")
    }

    private fun viewModel(videos: FakeVideoRepository, id: String) = PlayerViewModel(
        SavedStateHandle(mapOf(Route.Player.VIDEO_ID_KEY to id)),
        videos,
        personas,
        watchLater,
        history,
        MarkWatchedUseCase(history, clock),
        MarkCompleteUseCase(history, clock),
        UndoCompleteUseCase(history),
        feedback,
        SetThumbUseCase(feedback),
        settings,
        ParseChaptersUseCase(),
        SummarizeVideoUseCase(captions, summaries, settings, TrimCaptionsUseCase(ParseChaptersUseCase())),
        CoroutineScope(UnconfinedTestDispatcher()),
        network
    )

    private val settings = FakeSettingsRepository().apply { openAiKey.value = "test-openai-key" }
    private val captions = FakeCaptionRepository()
    private val summaries = FakeSummaryRepository()
    private val chaptered =
        video("c1").copy(description = "0:00 Intro\n1:00 The G chord\n3:00 Changing chords\nThanks")

    private val network = FakeNetworkMonitor()

    private val longVideo = video("v1") // 664 s
    private val short = video("s1", isShort = true) // 45 s

    /** Plays from [from] to [to] seconds in 0.25 s ticks, like the player does. */
    private fun PlayerViewModel.play(from: Float, to: Float) {
        var t = from
        while (t <= to) {
            onProgress(t)
            t += 0.25f
        }
    }

    @Test
    fun savedVideoLoadsWithoutFetching() = runTest {
        val videos = FakeVideoRepository(mapOf("v1" to longVideo))
        viewModel(videos, "v1").uiState.test {
            val state = expectMostRecentItem()
            assertEquals("Video v1", state.video?.title)
            assertEquals("Guitar", state.personaName)
            assertFalse(state.isLoading)
        }
        assertEquals(0, videos.fetchCalls)
    }

    @Test
    fun unsavedVideoIsFetched_andErrorsShow() = runTest {
        val videos = FakeVideoRepository().apply { fetchResult = AppResult.Failure(AppError.NotFound) }
        viewModel(videos, "gone").uiState.test {
            assertEquals(AppError.NotFound, expectMostRecentItem().error)
        }
        assertEquals(1, videos.fetchCalls)
    }

    @Test
    fun entersHistoryOnlyAfterAboutTenSecondsOfPlay() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            awaitItem()
            vm.play(0f, 9f)
            vm.onPaused()
            assertNull(history.getProgress(1, "v1"))
            vm.play(9.25f, 11f)
            vm.onPaused()
            assertEquals(11L, history.getProgress(1, "v1")!!.positionSeconds)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun seekingIsNotPlaying() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            awaitItem()
            vm.onProgress(0f)
            vm.onProgress(400f) // jump
            vm.onPaused()
            assertNull(history.getProgress(1, "v1"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun fewWritesWhilePlaying_andWatchedSavedTheMomentItCrossesHalf() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            awaitItem()
            vm.play(0f, 180f)
            // 3 minutes at 4 ticks a second = 720 reports; saves every 15 s once in History.
            assertTrue("saves: ${history.saveCount}", history.saveCount in 10..13)
            assertFalse(history.getProgress(1, "v1")!!.isWatched)

            vm.play(180.25f, 332f)
            assertTrue(history.getProgress(1, "v1")!!.isWatched)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun shortCountsAsWatchedOnlyWhenItEnds() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("s1" to short)), "s1")
        vm.uiState.test {
            awaitItem()
            vm.play(0f, 44f)
            vm.onPaused()
            assertFalse(history.getProgress(1, "s1")!!.isWatched)
            vm.onEnded()
            assertTrue(expectMostRecentItem().hasEnded)
            vm.onLeave() // leaving after the end must not overwrite the full-length save
            assertEquals(WatchProgress(45, 45, true), history.getProgress(1, "s1"))
            vm.onReplay()
            assertFalse(expectMostRecentItem().hasEnded)
        }
    }

    @Test
    fun unwatchedVideoResumesWhereItStopped_watchedOneStartsOver() = runTest {
        history.save(1, "v1", WatchProgress(200, 664, false), Instant.fromEpochMilliseconds(0))
        viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1").uiState.test {
            assertEquals(200f, expectMostRecentItem().positionSeconds)
        }
        history.save(1, "v1", WatchProgress(500, 664, true), Instant.fromEpochMilliseconds(0))
        viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1").uiState.test {
            assertEquals(0f, expectMostRecentItem().positionSeconds)
        }
    }

    @Test
    fun leavingSavesWhereItIs() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            awaitItem()
            vm.play(0f, 12.5f)
            vm.onLeave()
            assertEquals(12L, history.getProgress(1, "v1")!!.positionSeconds)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun watchLaterToggle() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            assertFalse(expectMostRecentItem().isInWatchLater)
            vm.onToggleWatchLater()
            assertTrue(expectMostRecentItem().isInWatchLater)
            vm.onToggleWatchLater()
            assertFalse(expectMostRecentItem().isInWatchLater)
        }
        assertTrue(watchLater.observeIds(1).first().isEmpty())
    }

    @Test
    fun thumbsShowOnlyForAGoalPersona_andToggle() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            assertFalse(expectMostRecentItem().canRate) // Guitar has no goal here
            personas.update(1, "Guitar", "Learn guitar")
            assertTrue(expectMostRecentItem().canRate)
            vm.onThumb(Thumb.Up)
            assertEquals(Thumb.Up, expectMostRecentItem().thumb)
            vm.onThumb(Thumb.Down) // replaces
            assertEquals(Thumb.Down, expectMostRecentItem().thumb)
            vm.onThumb(Thumb.Down) // tap again: taken back
            assertNull(expectMostRecentItem().thumb)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(emptyMap<String, Thumb>(), feedback.observe(1).first())
    }

    @Test
    fun completeToggleMarksAndUndoes_withoutTouchingWatched() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            awaitItem()
            vm.onToggleComplete()
            assertTrue(expectMostRecentItem().isCompleted)
            assertEquals(0L, history.getProgress(1, "v1")?.positionSeconds) // in History at 0:00
            vm.onToggleComplete()
            assertFalse(expectMostRecentItem().isCompleted)
            assertNull(history.getProgress(1, "v1")) // never played: gone from History

            vm.play(0f, 340f) // past half: watched
            vm.onToggleComplete()
            assertTrue(expectMostRecentItem().isCompleted)
            vm.onToggleComplete()
            assertFalse(expectMostRecentItem().isCompleted)
            assertTrue(history.getProgress(1, "v1")!!.isWatched)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun offlineCoversThePlayer_andBackOnlineLoadsItAgainWhereItWas() = runTest {
        val videos = FakeVideoRepository(mapOf("v1" to longVideo))
        val vm = viewModel(videos, "v1")
        vm.uiState.test {
            assertFalse(expectMostRecentItem().isOffline)
            vm.onProgress(1f)
            vm.onProgress(2f)
            network.isOnline.value = false
            val offline = expectMostRecentItem()
            assertTrue(offline.isOffline)
            val key = offline.playerKey
            network.isOnline.value = true
            val back = expectMostRecentItem()
            assertFalse(back.isOffline)
            assertEquals(key + 1, back.playerKey)
            assertEquals(2f, back.positionSeconds)
        }
    }

    @Test
    fun chaptersComeFromTheDescription_theCurrentOneIsRightAfterResume_andAJumpMovesIt() = runTest {
        history.save(1, "c1", WatchProgress(200, 664, false), Instant.fromEpochMilliseconds(0))
        val vm = viewModel(FakeVideoRepository(mapOf("c1" to chaptered)), "c1")
        vm.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(listOf("Intro", "The G chord", "Changing chords"), state.chapters.map { it.title })
            assertEquals(2, state.currentChapter)
            vm.onSeek(60f)
            assertEquals(1, expectMostRecentItem().currentChapter)
        }
    }

    @Test
    fun noChaptersShowNoCard_andCollapsingIsRememberedAppWide() = runTest {
        viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1").uiState.test {
            assertTrue(expectMostRecentItem().chapters.isEmpty())
        }
        val vm = viewModel(FakeVideoRepository(mapOf("c1" to chaptered)), "c1")
        vm.uiState.test {
            assertFalse(expectMostRecentItem().chaptersCollapsed)
            vm.onToggleChapters()
            assertTrue(expectMostRecentItem().chaptersCollapsed)
        }
        assertTrue(settings.chaptersCollapsed.value)
    }

    @Test
    fun summarizeOpensTheSheet_aSecondOpenIsInstantAndFree() = runTest {
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            expectMostRecentItem()
            vm.onSummarize()
            val state = expectMostRecentItem()
            assertTrue(state.isSummaryOpen)
            assertEquals(SummarySource.Captions, (state.summary as SummaryState.Ready).summary.source)
            vm.onDismissSummary()
            assertFalse(expectMostRecentItem().isSummaryOpen)
            vm.onSummarize()
            assertTrue(expectMostRecentItem().summary is SummaryState.Ready)
        }
        assertEquals(1, summaries.calls.size)
    }

    @Test
    fun summarizeWithoutAnOpenAiKey_showsTheMissingKeyState_andRunsAgainOnceAdded() = runTest {
        settings.openAiKey.value = null
        val vm = viewModel(FakeVideoRepository(mapOf("v1" to longVideo)), "v1")
        vm.uiState.test {
            expectMostRecentItem()
            vm.onSummarize()
            assertEquals(SummaryState.Failed(AppError.NoOpenAiKey), expectMostRecentItem().summary)
            settings.openAiKey.value = "test-openai-key"
            vm.onSummarize()
            assertTrue(expectMostRecentItem().summary is SummaryState.Ready)
        }
    }
}
