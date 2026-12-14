package dev.aladins.focustube.domain.model

import dev.aladins.focustube.core.common.format.normalizeText
import kotlin.time.Instant

/** Search modes: plain YouTube results, or the 15 most relevant ranked by AI (Milestone 7). */
enum class SearchMode { Classic, Ai }

/** Results filter, applied to saved results on the phone (costs nothing). */
enum class ShortsFilter {
    All,
    Videos,
    Shorts
    ;

    fun apply(videos: List<Video>): List<Video> = when (this) {
        All -> videos
        Videos -> videos.filterNot { it.isShort }
        Shorts -> videos.filter { it.isShort }
    }
}

/**
 * What identifies a saved search (REQUIREMENTS.md): persona, query, mode, regions and (v1.1)
 * content languages. The query is compared normalised; regions as a set. The Shorts filter is not
 * part of it. Classic search is always English (it has no language chip).
 */
data class SearchKey(
    val personaId: Long,
    val query: String,
    val mode: SearchMode,
    /** In the persona's order: page 1 uses the first region. */
    val regions: List<Region>,
    /** v1.1, AI search: the content languages searched in. */
    val languages: ContentLanguages = ContentLanguages.ENGLISH
) {
    val normalizedQuery: String get() = normalizeQuery(query)

    /** Regions as stored in the cache key: sorted, so order doesn't create a second search. */
    val regionsKey: String get() = regions.map { it.code }.sorted().joinToString(",")

    companion object {
        /** Trimmed, inner spaces collapsed, lower case. */
        fun normalizeQuery(query: String): String = normalizeText(query)
    }
}

/** A saved result; AI search results also carry OpenAI's one-line [reason], a [level] and New voice. */
data class SearchResult(
    val video: Video,
    val reason: String? = null,
    val level: Level? = null,
    val isNewVoice: Boolean = false,
    /** As [Pick.contentChecked]. */
    val contentChecked: Boolean? = null,
    /** As [Pick.lang]. */
    val lang: String? = null
)

/** A saved search with its results in order. */
data class SavedSearch(
    val query: String,
    val results: List<SearchResult>,
    val savedAt: Instant,
    /** "More results" can load another page (Classic only). */
    val hasMore: Boolean,
    /** AI search: `GoalHash.forGoal` of the goal it was ranked for; null when ranked without one. */
    val goalHash: String? = null
) {
    val videos: List<Video> get() = results.map { it.video }
}

/**
 * One YouTube `search.list` of a build: [phrase] searched in [region], with [language] sent as
 * `relevanceLanguage` (null: none, as in v1.0 for English only).
 */
data class YouTubeSearch(val phrase: String, val region: Region, val language: String? = null)

/** A saved search listed under "Recent" when the search field is empty. */
data class RecentSearch(
    val query: String,
    val regions: List<Region>,
    val lastUsedAt: Instant,
    /** v1.1: the content languages it was searched in (Classic: English). */
    val languages: ContentLanguages = ContentLanguages.ENGLISH
)

/** Today's YouTube usage from this phone, and when the shared daily limit resets. */
data class QuotaStatus(
    val usedToday: Long,
    val dailyLimit: Long,
    val resetsAt: Instant,
    /** Used up: no new YouTube requests until [resetsAt]. */
    val isExhausted: Boolean
)
