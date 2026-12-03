package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.HiddenSet
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.PickBatch
import dev.aladins.focustube.domain.model.PicksList
import javax.inject.Inject

/**
 * What For you shows from a saved batch: the picks on the pages the persona has opened, minus
 * everything hidden. Pages are fixed: when a pick drops out, later picks don't move up, and Undo
 * puts it back in its place. A page whose picks are all hidden is skipped by "Show more".
 */
class BuildPicksListUseCase @Inject constructor() {
    operator fun invoke(batch: PickBatch, hidden: HiddenSet, pagesShown: Int): PicksList {
        val visible = visible(batch, hidden)
        val hasMore = visible.any { it.page >= pagesShown }
        return PicksList(picks = visible.filter { it.page < pagesShown }, hasMore = hasMore, isBatchUsedUp = !hasMore)
    }

    /** "Show more": the page count that shows the next page with something visible on it. */
    fun nextPagesShown(batch: PickBatch, hidden: HiddenSet, pagesShown: Int): Int {
        val next = visible(batch, hidden).filter { it.page >= pagesShown }.minOfOrNull { it.page } ?: return pagesShown
        return next + 1
    }

    private fun visible(batch: PickBatch, hidden: HiddenSet): List<Pick> =
        batch.picks.filterNot { hidden.hides(it.video, HideRule.HideAll) }
}
