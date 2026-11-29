package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.FeedMode
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.FeedVideo
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.Relevance
import dev.aladins.focustube.testing.video
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Laying out the Channels feed. */
class BuildChannelFeedUseCaseTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 29)
    private val noon = Instant.parse("2026-11-29T12:00:00Z")
    private val build = BuildChannelFeedUseCase(GroupByAgeUseCase())

    private fun item(id: String, daysAgo: Int, score: Int? = null, current: Boolean = true) = FeedVideo(
        video(id).copy(publishedAt = noon - daysAgo.days),
        score?.let { Relevance(it, Level.Beginner, isCurrent = current) }
    )

    private fun goalFeed(vararg items: FeedVideo, hidden: Set<String> = emptySet(), bestLimit: Int = 20) =
        build(items.toList(), hidden, emptySet(), hasGoal = true, hasKey = true, today, zone, bestLimit)

    private fun sectionIds(feed: dev.aladins.focustube.domain.model.ChannelFeed, section: FeedSection) =
        feed.sections.firstOrNull { it.section == section }?.videos?.map { it.video.id }

    @Test
    fun goalLessFeedLeavesOutHiddenVideos_andKeepsCollapsedHeadersOnly() {
        val feed =
            build(
                listOf(item("a", 1), item("b", 2), item("c", 20), item("d", 100), item("e", 400)),
                hiddenIds = setOf("b"),
                collapsed = setOf(FeedSection.ThisMonth),
                hasGoal = false,
                hasKey = false,
                today = today,
                zone = zone
            )
        assertEquals(FeedMode.Dated, feed.mode)
        assertEquals(
            listOf(FeedSection.ThisWeek, FeedSection.ThisMonth, FeedSection.LastSixMonths),
            feed.sections.map { it.section }
        )
        assertEquals(listOf("a"), feed.sections[0].videos.map { it.video.id })
        assertTrue(feed.sections[1].isCollapsed)
        assertEquals(listOf("d"), feed.sections[2].videos.map { it.video.id })
    }

    @Test
    fun nothingLeft_isEmpty() {
        val feed = build(listOf(item("a", 1)), setOf("a"), emptySet(), false, false, today, zone)
        assertTrue(feed.isEmpty)
    }

    @Test
    fun newIsTheLast30DaysScored60OrMore_newestFirst() {
        val feed =
            goalFeed(
                item("new-60", 2, 60),
                item("new-day30", 30, 95),
                item("low-59", 1, 59),
                item("old-day31", 31, 95),
                item("unscored", 1)
            )
        assertEquals(FeedMode.Goal, feed.mode)
        assertEquals(listOf("new-60", "new-day30"), sectionIds(feed, FeedSection.New))
    }

    @Test
    fun bestIsAnyAgeScored50OrMore_notInNew_bestFirst() {
        val feed =
            goalFeed(
                item("new", 1, 90),
                item("best-80", 200, 80),
                item("best-50", 3, 50), // recent, but under 60: Best, not New
                item("best-80-newer", 100, 80),
                item("low-49", 50, 49)
            )
        assertEquals(listOf("new"), sectionIds(feed, FeedSection.New))
        assertEquals(listOf("best-80-newer", "best-80", "best-50"), sectionIds(feed, FeedSection.BestForGoal))
        assertEquals(listOf(FeedSection.BestForGoal, FeedSection.New), feed.sections.map { it.section })
    }

    @Test
    fun bestShows20ThenMore_hiddenVideosLeftOut_oldScoresStillCount() {
        val many = (1..45).map { item("b$it", 40 + it, 70) }.toTypedArray()
        val first = goalFeed(*many, hidden = setOf("b1"))
        val best = first.sections.single()
        assertEquals(20, best.videos.size)
        assertTrue(best.hasMore)
        assertEquals(false, "b1" in best.videos.map { it.video.id })
        assertFalse(goalFeed(*many, bestLimit = 60).sections.single().hasMore)

        val old = goalFeed(item("old-goal", 2, 90, current = false))
        assertEquals(listOf("old-goal"), sectionIds(old, FeedSection.New))
    }

    @Test
    fun goalWithoutKeyShowsDateSectionsWithTheNoteMode_andNoLevels() {
        val feed = build(listOf(item("a", 1, 90)), emptySet(), emptySet(), hasGoal = true, hasKey = false, today, zone)
        assertEquals(FeedMode.DatedNoKey, feed.mode)
        assertEquals(listOf(FeedSection.ThisWeek), feed.sections.map { it.section })
        assertEquals(null, feed.sections.single().videos.single().relevance) // scored earlier, but no key now

        val goalLess = build(listOf(item("a", 1, 90)), emptySet(), emptySet(), false, false, today, zone)
        assertEquals(null, goalLess.sections.single().videos.single().relevance)
    }
}
