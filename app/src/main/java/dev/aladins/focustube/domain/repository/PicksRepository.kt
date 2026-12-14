package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.PickBatch
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.domain.model.Region
import kotlinx.coroutines.flow.Flow

/** For you: saved batches, the pages reached, and the two OpenAI steps of a Refresh. */
interface PicksRepository {
    /** The persona's newest batch for [languages] (v1.1: each choice keeps its own) with its picks, or null. */
    fun observeLatest(personaId: Long, languages: ContentLanguages = ContentLanguages.ENGLISH): Flow<PickBatch?>

    /** Batch [batchId] with its picks, or null once deleted. */
    suspend fun batch(batchId: Long): PickBatch?

    /** How many pages of batch [batchId] the persona has opened ("Show more"); 1 at first. */
    fun observePagesShown(personaId: Long, batchId: Long): Flow<Int>

    suspend fun setPagesShown(personaId: Long, batchId: Long, pages: Int)

    /** The Picks view ("ForYou" / "Roadmap") the persona had open last; null at first. */
    fun observeView(personaId: Long): Flow<String?>

    suspend fun setView(personaId: Long, view: String)

    /** The hash a batch made for [goal] carries; a batch with another hash is out of date. */
    fun goalHash(goal: String): String

    /**
     * The order the next Refresh searches [regions] in: regions the newest batch didn't have come
     * first, then the rest take turns from where the last Refresh stopped, so with more regions
     * than searches every region gets used over a few Refreshes. Reading doesn't move the turn:
     * [save] does, once a batch is saved, so a failed Refresh leaves it where it was.
     */
    suspend fun searchOrder(personaId: Long, regions: List<Region>): List<Region>

    /** The newest batch's search phrases (the next Refresh writes different ones). */
    suspend fun latestPhrases(personaId: Long): List<String>

    /** Ids of videos in the persona's last [batches] batches (those go to the back of a new one). */
    suspend fun recentPickIds(personaId: Long, batches: Int): Set<String>

    /**
     * OpenAI writes one new search phrase for the goal per item of [groups], each in its language
     * group (unless [languages] is English only: then in the goal's language, as in v1.0). Returns
     * the usable phrases with their groups.
     */
    suspend fun writePhrases(
        goal: String,
        feedback: FeedbackSummary,
        previous: List<String>,
        groups: List<LanguageGroup>,
        languages: ContentLanguages
    ): AppResult<List<Pair<String, LanguageGroup>>>

    /**
     * OpenAI ranks [candidates] for the goal and returns up to [limit], best first. When fewer than
     * [topUpBelow] come back, it is asked once more about the candidates it didn't choose and its
     * extra picks are added after the first ones (if that second call fails, the first answer stands).
     */
    suspend fun rank(
        goal: String,
        feedback: FeedbackSummary,
        candidates: List<Candidate>,
        limit: Int,
        topUpBelow: Int = 0
    ): AppResult<List<RankedPick>>

    /**
     * Saves a batch (picks with page and new-voice already set) and keeps the persona's newest [keep].
     * Then moves the region turn on by the [searches] the Refresh ran (see [searchOrder]).
     */
    suspend fun save(batch: PickBatch, keep: Int, searches: Int): Long

    /**
     * Show more: replaces the picks of batch [batchId] on page [fromPage] and later with [picks]
     * (pages already seen never change). Picks left out are gone from the batch.
     */
    suspend fun replacePages(batchId: Long, fromPage: Int, picks: List<Pick>)

    /** Deletes batches older than 30 days (on app start). */
    suspend fun removeStale()
}
