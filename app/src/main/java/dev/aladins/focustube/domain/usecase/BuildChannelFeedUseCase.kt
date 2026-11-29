package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.ChannelFeed
import dev.aladins.focustube.domain.model.FeedMode
import dev.aladins.focustube.domain.model.FeedSection
import dev.aladins.focustube.domain.model.FeedSectionContent
import dev.aladins.focustube.domain.model.FeedVideo
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Lays out a persona's Channels feed (REQUIREMENTS.md, My channels). Watched and completed videos
 * ([hiddenIds]) are left out; empty sections are dropped; [collapsed] sections keep only their
 * header.
 */
class BuildChannelFeedUseCase @Inject constructor(private val groupByAge: GroupByAgeUseCase) {
    operator fun invoke(
        candidates: List<FeedVideo>,
        hiddenIds: Set<String>,
        collapsed: Set<FeedSection>,
        today: LocalDate,
        zone: ZoneId
    ): ChannelFeed {
        val visible = candidates.filterNot { it.video.id in hiddenIds }
        val sections =
            groupByAge(visible, today, zone) { it.video.publishedAt }.map { (section, videos) ->
                FeedSectionContent(section, videos, isCollapsed = section in collapsed)
            }
        return ChannelFeed(FeedMode.Dated, sections)
    }
}
