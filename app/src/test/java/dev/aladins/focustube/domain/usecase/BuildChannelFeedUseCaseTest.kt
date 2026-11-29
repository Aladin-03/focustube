package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.FeedMode
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.FeedVideo
import dev.aladins.focustube.testing.video
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Laying out the Channels feed. */
class BuildChannelFeedUseCaseTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 29)
    private val noon = Instant.parse("2026-11-29T12:00:00Z")
    private val build = BuildChannelFeedUseCase(GroupByAgeUseCase())

    private fun item(id: String, daysAgo: Int) = FeedVideo(video(id).copy(publishedAt = noon - daysAgo.days))

    @Test
    fun goalLessFeedLeavesOutHiddenVideos_andKeepsCollapsedHeadersOnly() {
        val feed =
            build(
                listOf(item("a", 1), item("b", 2), item("c", 20), item("d", 100), item("e", 400)),
                hiddenIds = setOf("b"),
                collapsed = setOf(FeedSection.ThisMonth),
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
        val feed = build(listOf(item("a", 1)), setOf("a"), emptySet(), today, zone)
        assertTrue(feed.isEmpty)
    }
}
