package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.FeedSection
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/**
 * Puts items into the goal-less feed's date sections by calendar days on the phone: This week
 * (0-7 days ago), This month (8-30), Last 6 months (31-182). Older items are dropped. Newest first
 * within each section; sections in that order, empty ones left out.
 */
class GroupByAgeUseCase @Inject constructor() {
    operator fun <T> invoke(
        items: List<T>,
        today: LocalDate,
        zone: ZoneId,
        instantOf: (T) -> Instant
    ): List<Pair<FeedSection, List<T>>> {
        val bySection =
            items.sortedByDescending(instantOf).groupBy { item ->
                sectionFor(ChronoUnit.DAYS.between(instantOf(item).toJavaInstant().atZone(zone).toLocalDate(), today))
            }
        return DATE_SECTIONS.mapNotNull { section -> bySection[section]?.let { section to it } }
    }

    companion object {
        val DATE_SECTIONS = listOf(FeedSection.ThisWeek, FeedSection.ThisMonth, FeedSection.LastSixMonths)

        /** Oldest upload the goal-less feed shows, in days. */
        const val MAX_AGE_DAYS = 182L

        /** The section for an upload [daysAgo] calendar days old (future dates count as today). */
        fun sectionFor(daysAgo: Long): FeedSection? = when {
            daysAgo <= 7 -> FeedSection.ThisWeek
            daysAgo <= 30 -> FeedSection.ThisMonth
            daysAgo <= MAX_AGE_DAYS -> FeedSection.LastSixMonths
            else -> null
        }
    }
}
