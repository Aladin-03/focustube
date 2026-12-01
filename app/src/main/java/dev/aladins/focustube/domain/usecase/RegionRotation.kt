package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Region

/**
 * The order to search [regions] in when there are more regions than searches (For you, roadmaps).
 * Regions [previous] didn't have (newly added, e.g. India) go first; the rest take turns starting
 * at [start], so successive builds cover every region. Pure; callers keep their own [start] and
 * advance it with [nextStart].
 */
fun orderRegions(regions: List<Region>, previous: List<Region>, start: Int): List<Region> {
    if (regions.isEmpty()) return regions
    val turn = regions.indices.map { regions[(start + it) % regions.size] }
    return (regions.filter { it !in previous } + turn).distinct()
}

/** The turn start for the next build after one that ran [searches] searches. */
fun nextStart(start: Int, searches: Int, regionCount: Int): Int = if (regionCount ==
    0
) {
    0
} else {
    (start + searches) % regionCount
}
