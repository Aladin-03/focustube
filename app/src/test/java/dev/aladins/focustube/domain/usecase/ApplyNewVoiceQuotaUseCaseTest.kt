package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.testing.video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 5 of a Refresh: about 3 New voice and at most 2 Shorts per page of 12. */
class ApplyNewVoiceQuotaUseCaseTest {
    private val apply = ApplyNewVoiceQuotaUseCase()

    /** "b" = big channel, "s" = small creator; a trailing "S" makes it a Short. */
    private fun ranked(vararg kinds: String) = kinds.mapIndexed { i, kind ->
        val small = kind.startsWith("s")
        val short = kind.endsWith("S")
        RankedPick(
            Candidate(
                video("$i-$kind", isShort = short),
                subscriberCount = if (small) 5_000 else 2_000_000,
                country = null
            ),
            reason = "r$i",
            level = null
        )
    }

    private fun page(placed: List<ApplyNewVoiceQuotaUseCase.Placed>, page: Int) = placed.filter { it.page == page }

    @Test
    fun aPageShortOfSmallCreatorsTakesTheBestFromLaterPages_keepingOpenAisOrder() {
        // Page 1 has one small creator; three more sit on page 2.
        val list = ranked(*Array(11) { "b" }, "s", *Array(9) { "b" }, "s", "s", "s")
        val placed = apply(list)
        val first = page(placed, 0)
        assertEquals(12, first.size)
        assertEquals(3, first.count { it.isNewVoice })
        // The two lowest-ranked big ones moved down; the best two small ones of page 2 came up.
        val names = first.map { it.pick.candidate.video.id }
        assertEquals((0..8).map { "$it-b" } + listOf("11-s", "21-s", "22-s"), names)
        assertEquals(listOf("9-b", "10-b"), page(placed, 1).map { it.pick.candidate.video.id }.take(2))
        // Every small creator is tagged, and nothing is lost.
        assertEquals(list.size, placed.size)
        assertTrue(placed.filter { it.pick.candidate.isSmallCreator }.all { it.isNewVoice })
    }

    @Test
    fun onlyPicksThatMayMoveUpAreSwappedOntoAnEarlierPage() {
        // Page 1 has one small creator; page 2 has three, but only the last one (index 23) was judged.
        val list = ranked(*Array(11) { "b" }, "s", *Array(9) { "b" }, "s", "s", "s")
        val placed = apply(list, canMoveUp = { it.candidate.video.id == "23-s" })
        val first = page(placed, 0).map { it.pick.candidate.video.id }
        // Only the judged small creator came up, in place of the lowest-ranked big one.
        assertEquals(12, first.size)
        assertEquals((0..9).map { "$it-b" } + listOf("11-s", "23-s"), first)
        assertTrue("21-s" !in first && "22-s" !in first)
        assertEquals(list.size, placed.size)
    }

    @Test
    fun atMostTwoShortsPerPage_extraShortsMoveDown() {
        val list = ranked("bS", "bS", "bS", "bS", *Array(8) { "s" }, *Array(12) { "b" })
        val placed = apply(list)
        assertEquals(2, page(placed, 0).count { it.pick.candidate.video.isShort })
        assertEquals(12, page(placed, 0).size)
        assertEquals(2, page(placed, 1).count { it.pick.candidate.video.isShort })
    }

    @Test
    fun shortsWithNothingLeftToSwapWithAreDropped_soNoPageHasMoreThanTwo() {
        // The last page: 7 videos, 5 of them Shorts.
        val placed = apply(ranked(*Array(12) { "s" }, "b", "b", "bS", "bS", "bS", "bS", "bS"))
        val last = page(placed, 1)
        assertEquals(2, last.count { it.pick.candidate.video.isShort })
        assertEquals(4, last.size)
        assertEquals(16, placed.size)
    }

    @Test
    fun notEnoughSmallCreators_pageKeepsWhatThereIs_andAShortSmallCreatorRespectsTheCap() {
        val noSmall = apply(ranked(*Array(12) { "b" }))
        assertEquals(0, noSmall.count { it.isNewVoice })

        // Two Shorts already on the page: a small-creator Short can only come in for a Short.
        val list = ranked("bS", "bS", *Array(10) { "b" }, "sS", "s")
        val first = page(apply(list), 0)
        assertEquals(2, first.count { it.pick.candidate.video.isShort })
        assertEquals(2, first.count { it.isNewVoice })
    }

    @Test
    fun thirtySixBecomeThreePages_shorterBatchFewerPages() {
        assertEquals(listOf(0, 1, 2), apply(ranked(*Array(36) { "s" })).map { it.page }.distinct())
        assertEquals(listOf(0, 1), apply(ranked(*Array(20) { "s" })).map { it.page }.distinct())
    }
}
