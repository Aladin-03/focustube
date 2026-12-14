package dev.aladins.focustube.domain.model

import kotlin.time.Instant

/** One pick: a video with OpenAI's one-line [reason] and [level], on page [page] (0, 1, 2) of its batch. */
data class Pick(
    val video: Video,
    /** Place in the whole batch, 0 first. */
    val rank: Int,
    val page: Int,
    val reason: String,
    val level: Level?,
    /** From a small creator (500 to 100,000 subscribers): tagged "New voice". */
    val isNewVoice: Boolean,
    /** v1.1: true = judged from its content, false = ranked by title only, null = not judged (yet). */
    val contentChecked: Boolean? = null,
    /** v1.1: the detected language tag ("hi,en", see [LanguageTag]); null when not known. */
    val lang: String? = null
)

/**
 * One Refresh of For you: up to 36 picks in pages of 12. [goalHash] is `GoalHash.forGoal` of the
 * goal it was made for; [phrases] are the search phrases it used (the next Refresh writes new ones).
 */
data class PickBatch(
    val id: Long,
    val personaId: Long,
    val createdAt: Instant,
    val regions: List<Region>,
    val goalHash: String,
    val phrases: List<String>,
    val picks: List<Pick>,
    /** v1.1: the content languages it was built for. */
    val languages: ContentLanguages = ContentLanguages.ENGLISH
) {
    /** Number of pages (of [PICKS_PER_PAGE]) the batch has. */
    val pageCount: Int get() = (picks.maxOfOrNull { it.page } ?: -1) + 1
}

/** A candidate OpenAI chose for a batch, best first, with its one-line reason and level. */
data class RankedPick(
    val candidate: Candidate,
    val reason: String,
    val level: Level?,
    /** As [Pick.contentChecked]. */
    val contentChecked: Boolean? = null,
    /** As [Pick.lang]. */
    val lang: String? = null
)

/** What For you shows: the visible picks of the pages reached, and whether more pages are left. */
data class PicksList(val picks: List<Pick>, val hasMore: Boolean, val isBatchUsedUp: Boolean)

/** Picks shown per page (and per "Show more"). */
const val PICKS_PER_PAGE = 12
