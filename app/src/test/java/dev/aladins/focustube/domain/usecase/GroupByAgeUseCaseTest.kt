package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.FeedSection
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Instant
import kotlin.time.toKotlinInstant
import org.junit.Assert.assertEquals
import org.junit.Test

/** The goal-less feed's date sections, at their edges (calendar days on the phone). */
class GroupByAgeUseCaseTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val today = LocalDate.of(2026, 11, 29)
    private val group = GroupByAgeUseCase()

    /** Noon local time [days] calendar days ago. */
    private fun daysAgo(days: Long, time: LocalTime = LocalTime.NOON): Instant =
        today.minusDays(days).atTime(time).atZone(zone).toInstant().toKotlinInstant()

    private fun sectionsOf(vararg days: Long): Map<FeedSection, List<Long>> =
        group(days.toList(), today, zone) { daysAgo(it) }.toMap()

    @Test
    fun edgesAt7_30And182Days() {
        val sections = sectionsOf(0, 7, 8, 30, 31, 182, 183)
        assertEquals(listOf(0L, 7L), sections[FeedSection.ThisWeek])
        assertEquals(listOf(8L, 30L), sections[FeedSection.ThisMonth])
        assertEquals(listOf(31L, 182L), sections[FeedSection.LastSixMonths])
        assertEquals(3, sections.size) // 183 days: dropped
    }

    @Test
    fun usesCalendarDaysNotHours() {
        // 23:59 eight days ago is less than 8 x 24 h ago but still day 8: This month.
        val lateDay8 = daysAgo(8, LocalTime.of(23, 59))
        val earlyDay7 = daysAgo(7, LocalTime.of(0, 1))
        val result = group(listOf(lateDay8, earlyDay7), today, zone) { it }.toMap()
        assertEquals(listOf(earlyDay7), result[FeedSection.ThisWeek])
        assertEquals(listOf(lateDay8), result[FeedSection.ThisMonth])
    }

    @Test
    fun newestFirst_emptySectionsLeftOut_inSectionOrder() {
        val result = group(listOf(40L, 2L, 35L, 1L), today, zone) { daysAgo(it) }
        assertEquals(listOf(FeedSection.ThisWeek, FeedSection.LastSixMonths), result.map { it.first })
        assertEquals(listOf(1L, 2L), result[0].second)
        assertEquals(listOf(35L, 40L), result[1].second)
    }
}
