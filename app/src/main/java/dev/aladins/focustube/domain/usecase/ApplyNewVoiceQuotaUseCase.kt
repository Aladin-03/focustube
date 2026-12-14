package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.PICKS_PER_PAGE
import dev.aladins.focustube.domain.model.RankedPick
import javax.inject.Inject

/**
 * Step 5 of a Refresh: cuts OpenAI's ranked list into pages of [PICKS_PER_PAGE] so each page has at
 * least [MIN_NEW_VOICE] small creators when the batch allows, and never more than [MAX_SHORTS] Shorts.
 *
 * A page short of small creators swaps its lowest-ranked other picks for the best-ranked small
 * creators on later pages; a page with too many Shorts swaps its lowest-ranked Shorts for the
 * best-ranked videos on later pages, and drops the Shorts nothing is left to swap with. Within a page, picks stay in OpenAI's order. Every small
 * creator is tagged "New voice". [canMoveUp] limits which later picks may be swapped onto an
 * earlier page (v1.1: after judging, only judged picks, so an unjudged one never jumps the queue).
 */
class ApplyNewVoiceQuotaUseCase @Inject constructor() {
    /** A ranked pick placed on [page]. */
    data class Placed(val pick: RankedPick, val page: Int, val isNewVoice: Boolean)

    operator fun invoke(ranked: List<RankedPick>, canMoveUp: (RankedPick) -> Boolean = { true }): List<Placed> {
        val rank = ranked.withIndex().associate { (i, pick) -> pick to i }
        var rest = ranked.toMutableList()
        val placed = mutableListOf<Placed>()
        var page = 0
        while (rest.isNotEmpty()) {
            val current = rest.take(PICKS_PER_PAGE).toMutableList()
            val later = rest.drop(PICKS_PER_PAGE).toMutableList()
            capShorts(current, later, canMoveUp)
            fillNewVoice(current, later, canMoveUp)
            current.sortedBy { rank.getValue(it) }.forEach { placed += Placed(it, page, it.isSmall) }
            rest = later.sortedBy { rank.getValue(it) }.toMutableList()
            page++
        }
        return placed
    }

    /** Swaps extra Shorts for later videos; Shorts with nothing left to swap with are dropped. */
    private fun capShorts(
        page: MutableList<RankedPick>,
        later: MutableList<RankedPick>,
        canMoveUp: (RankedPick) -> Boolean
    ) {
        while (page.count { it.isShort } > MAX_SHORTS) {
            // Keep the page's small-creator count when possible.
            val victim = page.last { it.isShort }
            val replacement =
                later.firstOrNull { !it.isShort && it.isSmall == victim.isSmall && canMoveUp(it) }
                    ?: later.firstOrNull { !it.isShort && canMoveUp(it) }
            if (replacement == null) {
                page.remove(victim)
                later.remove(victim)
            } else {
                swap(page, victim, later, replacement)
            }
        }
    }

    private fun fillNewVoice(
        page: MutableList<RankedPick>,
        later: MutableList<RankedPick>,
        canMoveUp: (RankedPick) -> Boolean
    ) {
        while (page.count { it.isSmall } < MIN_NEW_VOICE) {
            val shortsFull = page.count { it.isShort } >= MAX_SHORTS
            // A small creator's Short may only come in for another Short once the page has its two.
            val swap =
                later.asSequence().filter { it.isSmall && canMoveUp(it) }.firstNotNullOfOrNull { into ->
                    val out = if (into.isShort && shortsFull) {
                        page.lastOrNull { !it.isSmall && it.isShort }
                    } else {
                        page.lastOrNull { !it.isSmall }
                    }
                    out?.let { it to into }
                } ?: return
            swap(page, swap.first, later, swap.second)
        }
    }

    private fun swap(page: MutableList<RankedPick>, out: RankedPick, later: MutableList<RankedPick>, into: RankedPick) {
        page.remove(out)
        later.remove(into)
        page += into
        later += out
    }

    private val RankedPick.isSmall: Boolean get() = candidate.isSmallCreator
    private val RankedPick.isShort: Boolean get() = candidate.video.isShort

    companion object {
        /** Small creators wanted per page ("about 3 of every 12"). */
        const val MIN_NEW_VOICE = 3

        /** Shorts allowed per page. */
        const val MAX_SHORTS = 2
    }
}
