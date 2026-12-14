package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.domain.model.RecentSearch
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.SavedSearch
import dev.aladins.focustube.domain.model.SearchKey
import dev.aladins.focustube.domain.model.SearchMode
import kotlinx.coroutines.flow.Flow

/**
 * Saved searches. Cache first: [search] calls YouTube only when nothing usable is saved for the
 * key, or when [search] is asked to refresh.
 */
interface SearchRepository {
    /** The saved search for [key], or null if there is none. */
    fun observe(key: SearchKey): Flow<SavedSearch?>

    /** Classic only: makes sure [key] has saved results; fetches page 1 only if missing, stale or [refresh]. */
    suspend fun search(key: SearchKey, refresh: Boolean): AppResult<Unit>

    /** Marks a saved search as just used (it moves up its recent list). */
    suspend fun touch(key: SearchKey)

    /**
     * AI search: saves [results] (best first) for [key] in one transaction, replacing any saved
     * copy. [searched] are the regions it searched; [goal] the persona's goal when ranked (or null).
     * Only then does the persona's region turn move on past the searched regions.
     */
    suspend fun saveAi(key: SearchKey, searched: List<Region>, goal: String?, results: List<RankedPick>)

    /** The hash an AI search ranked for [goal] carries; a saved one with another hash is out of date. */
    fun goalHash(goal: String): String

    /**
     * The order an AI search takes [regions] in: regions the persona's most recent AI search didn't
     * have go first, the rest take turns from where the last saved one stopped. Reading it doesn't
     * move the turn ([saveAi] does), so a failed search tries the same regions again.
     */
    suspend fun searchOrder(personaId: Long, regions: List<Region>): List<Region>

    /** OpenAI ranks [candidates] for [query] (and [goal] if any): up to [limit], most relevant first. */
    suspend fun rankAi(
        query: String,
        goal: String?,
        feedback: FeedbackSummary,
        candidates: List<Candidate>,
        yours: Set<String>,
        limit: Int
    ): AppResult<List<RankedPick>>

    /**
     * v1.1: OpenAI writes [query] once per group of [groups] (non-English content languages), as
     * people would search for it on YouTube in that language. Groups without a usable answer are
     * left out.
     */
    suspend fun writeQuery(query: String, groups: List<LanguageGroup>): AppResult<Map<LanguageGroup, String>>

    /** The Search mode (AI / Classic) the persona used last; null at first. */
    fun observeMode(personaId: Long): Flow<SearchMode?>

    suspend fun setMode(personaId: Long, mode: SearchMode)

    /** Loads the next page, taking the persona's regions in turn. */
    suspend fun loadMore(key: SearchKey): AppResult<Unit>

    /** The persona's saved searches for [mode], most recently used first. */
    fun observeRecent(personaId: Long, mode: SearchMode): Flow<List<RecentSearch>>

    /** Removes a saved search (it is only a cache). */
    suspend fun remove(key: SearchKey)

    /** Drops saved searches and unused video details older than 30 days (YouTube API policy). */
    suspend fun removeStale()
}
