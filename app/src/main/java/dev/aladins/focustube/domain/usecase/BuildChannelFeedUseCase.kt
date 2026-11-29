package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.ChannelFeed
import dev.aladins.focustube.domain.model.FeedMode
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.FeedSectionContent
import dev.aladins.focustube.domain.model.FeedVideo
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.time.toJavaInstant

/**
 * Lays out a persona's Channels feed (REQUIREMENTS.md, My channels):
 * - goal-less, or goal without an OpenAI key: This week / This month / Last 6 months, without
 *   levels (scores saved earlier are dropped, so no level meter shows until a key is saved);
 * - goal with a key: **Best for your goal** (any age, score at least [BEST_MIN_SCORE], not in New,
 *   best first, [bestLimit] shown), then **New** (last 30 days, score at least [NEW_MIN_SCORE],
 *   newest first).
 * Scores for an older goal count until they are redone. Watched and completed videos
 * ([hiddenIds]) are left out; empty sections are dropped; [collapsed] sections keep only their
 * header.
 */
class BuildChannelFeedUseCase @Inject constructor(private val groupByAge: GroupByAgeUseCase) {
    @Suppress("LongParameterList")
    operator fun invoke(
        candidates: List<FeedVideo>,
        hiddenIds: Set<String>,
        collapsed: Set<FeedSection>,
        hasGoal: Boolean,
        hasKey: Boolean,
        today: LocalDate,
        zone: ZoneId,
        bestLimit: Int = BEST_PAGE
    ): ChannelFeed {
        val visible = candidates.filterNot { it.video.id in hiddenIds }
        if (!hasGoal || !hasKey) {
            val unscored = visible.map { it.copy(relevance = null) }
            val sections =
                groupByAge(unscored, today, zone) { it.video.publishedAt }.map { (section, videos) ->
                    FeedSectionContent(section, videos, isCollapsed = section in collapsed)
                }
            return ChannelFeed(if (hasGoal) FeedMode.DatedNoKey else FeedMode.Dated, sections)
        }

        val new =
            visible.filter {
                (it.relevance?.score ?: -1) >= NEW_MIN_SCORE && daysAgo(it, today, zone) <= NEW_MAX_DAYS
            }.sortedByDescending { it.video.publishedAt }
        val newIds = new.map { it.video.id }.toSet()
        val best =
            visible.filter { (it.relevance?.score ?: -1) >= BEST_MIN_SCORE && it.video.id !in newIds }
                .sortedWith(
                    compareByDescending<FeedVideo> {
                        it.relevance?.score
                    }.thenByDescending { it.video.publishedAt }
                )
        val sections =
            listOfNotNull(
                best.takeIf { it.isNotEmpty() }?.let {
                    FeedSectionContent(
                        FeedSection.BestForGoal,
                        it.take(bestLimit),
                        isCollapsed = FeedSection.BestForGoal in collapsed,
                        hasMore = it.size > bestLimit
                    )
                },
                new.takeIf { it.isNotEmpty() }?.let {
                    FeedSectionContent(FeedSection.New, it, isCollapsed = FeedSection.New in collapsed)
                }
            )
        return ChannelFeed(FeedMode.Goal, sections)
    }

    private fun daysAgo(item: FeedVideo, today: LocalDate, zone: ZoneId): Long =
        ChronoUnit.DAYS.between(item.video.publishedAt.toJavaInstant().atZone(zone).toLocalDate(), today)

    companion object {
        /** New: relevant uploads from the last 30 days. */
        const val NEW_MIN_SCORE = 60
        const val NEW_MAX_DAYS = 30L

        /** Best for your goal: any age, fairly relevant. */
        const val BEST_MIN_SCORE = 50

        /** Best for your goal shows this many at first, and this many more per "Show more". */
        const val BEST_PAGE = 20
    }
}
