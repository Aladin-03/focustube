package dev.aladins.focustube.feature.channels

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.ChannelFeed
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.domain.model.FeedMode
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.WatchProgress
import dev.aladins.focustube.domain.usecase.BuildChannelFeedUseCase
import dev.aladins.focustube.domain.usecase.CheckUploadsUseCase
import dev.aladins.focustube.domain.usecase.FollowChannelUseCase
import dev.aladins.focustube.domain.usecase.GroupByAgeUseCase
import dev.aladins.focustube.domain.usecase.MarkCompleteUseCase
import dev.aladins.focustube.domain.usecase.ObserveLibraryMarksUseCase
import dev.aladins.focustube.domain.usecase.ToggleWatchLaterUseCase
import dev.aladins.focustube.domain.usecase.UndoCompleteUseCase
import dev.aladins.focustube.navigation.Route
import dev.aladins.focustube.testing.ChannelTestRig
import dev.aladins.focustube.testing.FakeHistoryRepository
import dev.aladins.focustube.testing.FakePersonaRepository
import dev.aladins.focustube.testing.FakeQuotaRepository
import dev.aladins.focustube.testing.FakeSettingsRepository
import dev.aladins.focustube.testing.FakeWatchLaterRepository
import dev.aladins.focustube.testing.FakeYouTubeApi
import dev.aladins.focustube.testing.MainDispatcherRule
import dev.aladins.focustube.testing.persona
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** My channels (08), Add channel (09) and the channel page (10). */
class ChannelsViewModelsTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val now = Instant.parse("2026-11-27T12:00:00Z")
    private val clock = object : Clock {
        override fun now() = this@ChannelsViewModelsTest.now
    }
    private val api = FakeYouTubeApi(clock = clock)
    private val rig = ChannelTestRig(api = api, clock = clock)
    private val personas =
        FakePersonaRepository(listOf(persona(1, "Guitar", goal = "Learn"), persona(2, "General")), currentId = 1)
    private val watchLater = FakeWatchLaterRepository()
    private val history = FakeHistoryRepository()
    private val marks = ObserveLibraryMarksUseCase(watchLater, history)
    private val quota = FakeQuotaRepository()
    private val settings = FakeSettingsRepository()

    private fun myChannels() = ChannelsViewModel(
        personas, rig.repository, quota, marks, ToggleWatchLaterUseCase(watchLater),
        history, MarkCompleteUseCase(history, clock), UndoCompleteUseCase(history),
        CheckUploadsUseCase(rig.repository, clock), settings, sync, BuildChannelFeedUseCase(GroupByAgeUseCase()),
        clock, ZoneId.of("UTC")
    )

    private val sync get() = rig.sync(personas, settings)

    private fun follow() = FollowChannelUseCase(rig.repository, sync)

    private fun channelPage(id: String = "UC_fred") = ChannelViewModel(
        SavedStateHandle(mapOf(Route.Channel.CHANNEL_ID_KEY to id)),
        rig.repository,
        personas,
        follow(),
        quota,
        marks,
        ToggleWatchLaterUseCase(watchLater),
        MarkCompleteUseCase(history, clock),
        UndoCompleteUseCase(history),
        rig.relevance,
        settings,
        sync
    )

    private suspend fun follow(slug: String, vararg personaIds: Long) {
        rig.repository.find(ChannelQuery.Handle(slug))
        personaIds.forEach { rig.repository.follow(it, "UC_$slug") }
    }

    @Test
    fun withoutAYouTubeKeyTheTabShowsTheMissingKeyScreen_andItsContentComesBackWithTheKey() = runTest {
        follow("fred", 1)
        myChannels().uiState.test {
            assertEquals(emptyList<ApiKey>(), expectMostRecentItem().missingKeys)
            settings.youTubeKey.value = null
            val missing = expectMostRecentItem()
            assertEquals(listOf(ApiKey.YouTube), missing.missingKeys)
            assertEquals(listOf("Fred Channel"), missing.channels.map { it.title }) // nothing saved is lost
            settings.youTubeKey.value = "test-youtube-key"
            assertEquals(emptyList<ApiKey>(), expectMostRecentItem().missingKeys)
        }
    }

    @Test
    fun feedGroupsTheCurrentPersonasUploadsByDay() = runTest {
        follow("fred", 1)
        follow("ana", 2)
        myChannels().uiState.test {
            val state = expectMostRecentItem()
            assertEquals(listOf("Fred Channel"), state.channels.map { it.title })
            assertEquals(listOf(FeedSection.ThisWeek), state.feed.sections.map { it.section })
            assertEquals((0..5).map { "fred-u$it" }, state.feed.ids()) // u0..u5, newest first
            assertEquals(now, state.lastCheckedAt)
        }
    }

    @Test
    fun markCompleteLeavesTheFeedAtOnce_undoBringsItBack_andWatchedVideosAreLeftOut() = runTest {
        follow("fred", 1)
        val vm = myChannels()
        vm.uiState.test {
            val first = expectMostRecentItem().feed.sections.first().videos.first().video
            assertEquals("fred-u0", first.id)
            vm.onMarkComplete(first)
            val after = expectMostRecentItem()
            assertEquals(first, after.completeUndo)
            assertFalse("fred-u0" in after.feed.ids())

            vm.onUndoComplete()
            assertEquals("fred-u0", expectMostRecentItem().feed.sections.first().videos.first().video.id)
            assertTrue(history.observe(1).first().isEmpty()) // never played: History is clean again

            history.save(1, "fred-u1", WatchProgress(400, 664, true), now)
            assertFalse("fred-u1" in expectMostRecentItem().feed.ids())
        }
    }

    @Test
    fun channelPageKeepsCompletedVideosWithTheTag() = runTest {
        follow("fred", 1)
        val vm =
            channelPage()
        vm.uiState.test {
            val video = expectMostRecentItem().uploads.first()
            vm.onToggleComplete(video)
            val completed = expectMostRecentItem()
            assertTrue(video.id in completed.marks.completedIds)
            assertEquals(video.id, completed.uploads.first().id)
            vm.onToggleComplete(video)
            assertFalse(video.id in expectMostRecentItem().marks.completedIds)
        }
    }

    @Test
    fun collapsingASectionIsRememberedForThatPersona() = runTest {
        follow("fred", 1)
        val vm = myChannels()
        vm.uiState.test {
            val week = expectMostRecentItem().feed.sections.single()
            vm.onToggleSection(week)
            val collapsed = expectMostRecentItem().feed.sections.single()
            assertTrue(collapsed.isCollapsed)
            assertEquals(setOf(FeedSection.ThisWeek), settings.collapsed.value[1L])
            assertEquals(null, settings.collapsed.value[2L])
            vm.onToggleSection(collapsed)
            assertFalse(expectMostRecentItem().feed.sections.single().isCollapsed)
        }
    }

    private fun ChannelFeed.ids() = sections.flatMap { s -> s.videos.map { it.video.id } }

    @Test
    fun goalPersonaWithAKeySeesNewWithLevels_andReopeningSpendsNothing() = runTest {
        settings.openAiKey.value = "test-openai-key"
        personas.update(1, "Guitar", "Learn with Fred")
        follow("fred", 1)
        follow("ana", 1)
        val vm = myChannels()
        vm.uiState.test {
            vm.onFeedShown()
            val feed = expectMostRecentItem().feed
            assertEquals(FeedMode.Goal, feed.mode)
            val new = feed.sections.single { it.section == FeedSection.New }
            assertEquals((0..11).map { "fred-u$it" }, new.videos.map { it.video.id }) // Ana's don't fit
            assertEquals(Level.Beginner, new.videos.first().relevance?.level)

            val units = api.unitsSpent
            val calls = rig.openAi.scoringCalls
            vm.onFeedHidden()
            vm.onFeedShown()
            assertEquals(units, api.unitsSpent)
            assertEquals(calls, rig.openAi.scoringCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun goalPersonaWithoutAKeySeesDateSectionsAndTheNote() = runTest {
        personas.update(1, "Guitar", "Learn with Fred")
        follow("fred", 1)
        myChannels().uiState.test {
            assertEquals(FeedMode.DatedNoKey, expectMostRecentItem().feed.mode)
        }
        assertEquals(0, rig.openAi.scoringCalls)
    }

    @Test
    fun channelPageSortsBestForGoal_whenTheGoalPersonaFollowsItAndHasAKey() = runTest {
        settings.openAiKey.value = "test-openai-key"
        personas.update(1, "Guitar", "Learn with Fred u3")
        follow("fred", 1)
        sync(1)
        val vm = channelPage()
        vm.uiState.test {
            assertTrue(expectMostRecentItem().canSortByGoal)
            vm.onSort(UploadSort.BestForGoal)
            val best = expectMostRecentItem()
            assertEquals(UploadSort.BestForGoal, best.sort)
            assertEquals(Level.Beginner, best.relevance[best.uploads.first().id]?.level)
        }
    }

    @Test
    fun aFailedMoreUploadsIsShownByTheButton_notUnderTheHeader() = runTest {
        follow("fred", 1)
        val vm = channelPage()
        vm.uiState.test {
            assertTrue(expectMostRecentItem().canLoadMore)
            api.failWith = java.io.IOException("offline")
            vm.onLoadMore()
            val failed = expectMostRecentItem()
            assertEquals(dev.aladins.focustube.core.common.result.AppError.Network, failed.moreError)
            assertNull(failed.error)
            assertTrue(failed.canLoadMore) // the button tries again
            api.failWith = null
            vm.onLoadMore()
            assertNull(expectMostRecentItem().moreError)
        }
    }

    @Test
    fun checkNowFindsNewUploads_andIsOffAtTheDailyLimit() = runTest {
        follow("fred", 1)
        val vm = myChannels()
        vm.uiState.test {
            api.addUpload("fred", "fred-new-1")
            vm.onCheckNow()
            assertEquals("fred-new-1", expectMostRecentItem().feed.sections.first().videos.first().video.id)
            quota.exhaust()
            assertFalse(expectMostRecentItem().canCheck)
        }
    }

    @Test
    fun removingAChannelFromThePersonaCanBeUndone_otherPersonasKeepIt() = runTest {
        follow("fred", 1, 2)
        val vm = myChannels()
        vm.uiState.test {
            val channel = expectMostRecentItem().channels.single()
            vm.onUnfollow(channel)
            val removed = expectMostRecentItem()
            assertTrue(removed.channels.isEmpty())
            assertEquals(setOf(2L), rig.dao.followers("UC_fred").toSet())
            vm.onUndo()
            assertEquals(1, expectMostRecentItem().channels.size)
        }
    }

    @Test
    fun addChannelAddsToTheCurrentPersonaOnly_andShowsAdded() = runTest {
        val vm = AddChannelViewModel(rig.repository, personas, follow(), quota)
        vm.uiState.test {
            vm.query.setTextAndPlaceCursorAtEnd("@fred")
            vm.onSearch()
            val found = expectMostRecentItem()
            val fred = found.results.single()
            assertFalse(found.isAdded(fred))
            assertEquals("Guitar", found.personaName)

            vm.onAdd(fred)
            assertTrue(expectMostRecentItem().isAdded(fred))
        }
        assertEquals(setOf(1L), rig.dao.followers("UC_fred").toSet())
        assertEquals(5L, api.unitsSpent) // lookup 1 + first page 2 + the rest of the back catalog (1 page) 2
    }

    @Test
    fun channelPageSortsByViewsAndLoadsMore() = runTest {
        follow("fred", 1)
        val vm =
            channelPage()
        vm.uiState.test {
            val first = expectMostRecentItem()
            assertTrue(first.isFollowed)
            assertEquals("Guitar", first.personaName)
            assertEquals("fred-u0", first.uploads.first().id)
            assertTrue(first.canLoadMore)

            vm.onLoadMore()
            assertEquals(12, expectMostRecentItem().uploads.size)
            vm.onSort(UploadSort.Popular)
            val popular = expectMostRecentItem()
            assertEquals(popular.uploads.sortedByDescending { it.viewCount }, popular.uploads)
            assertFalse(popular.canLoadMore)
        }
    }

    @Test
    fun channelPageRemovesFromTheCurrentPersonaOnly_withUndo_andAddsBack() = runTest {
        follow("fred", 1, 2)
        val vm =
            channelPage()
        vm.uiState.test {
            assertTrue(expectMostRecentItem().isFollowed)
            vm.onUnfollow()
            val removed = expectMostRecentItem()
            assertFalse(removed.isFollowed)
            assertNotNull(removed.undo)
            assertEquals(setOf(2L), rig.dao.followers("UC_fred").toSet())

            vm.onUndo()
            assertTrue(expectMostRecentItem().isFollowed)
            vm.onUnfollow()
            vm.onUndoDismissed()
            vm.onFollow()
            assertTrue(expectMostRecentItem().isFollowed)
        }
        assertEquals(setOf(1L, 2L), rig.dao.followers("UC_fred").toSet())
    }
}
