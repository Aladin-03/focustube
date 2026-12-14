package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.testing.video
import org.junit.Assert.assertEquals
import org.junit.Test

/** A roadmap stage keeps at most 2 Shorts and 2 videos per channel, filling with the next best. */
class RoadmapStageLimitsTest {
    private fun pick(id: String, channel: String, short: Boolean = false, judged: Boolean = true) = RankedPick(
        Candidate(video(id, isShort = short).copy(channelId = channel), 1_000, null),
        "r",
        level = null,
        contentChecked = judged
    )

    private fun ids(list: List<RankedPick>) = list.map { it.candidate.video.id }

    @Test
    fun atMost2ShortsAnd2PerChannel_theNextBestFillsTheirPlace() {
        val merged =
            listOf(
                pick("s1", "a", short = true),
                pick("s2", "b", short = true),
                pick("s3", "c", short = true),
                pick("a2", "a"),
                pick("a3", "a"),
                pick("d1", "d"),
                pick("e1", "e"),
                pick("f1", "f")
            )
        // s3 is a third Short, a3 a third video from channel a: d1 and e1 take their places.
        assertEquals(listOf("s1", "s2", "a2", "d1", "e1"), ids(BuildRoadmapUseCase.keepForStage(merged)))
    }

    @Test
    fun theUnjudgedFillerUpTo3FollowsTheSameLimits() {
        val merged =
            listOf(
                pick("a1", "a"),
                pick("a2", "a", judged = false),
                pick("a3", "a", judged = false),
                pick("b1", "b", judged = false),
                pick("c1", "c", judged = false)
            )
        assertEquals(listOf("a1", "a2", "b1"), ids(BuildRoadmapUseCase.keepForStage(merged)))
    }
}
