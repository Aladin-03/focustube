package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.LanguageRegions
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.YouTubeSearch

/**
 * How a build's searches are shared out across content languages (ARCHITECTURE "Content
 * languages"). Pure functions, shared by For you, roadmaps and AI search.
 */
object PlanLanguageSearches {
    /** The searches of one build, and the persona's regions they took turns in (in order). */
    data class Plan(val searches: List<YouTubeSearch>, val personaRegions: List<Region>) {
        /** How far the persona's region turn moves on after this build. */
        val personaRegionSearches: Int get() = personaRegions.size
    }

    /**
     * The language group of each of [count] searches, groups in turn: 1 group gets all, 2 groups
     * 2 + 2 of 4, 3 groups 2 + 1 + 1.
     */
    fun shareOut(languages: ContentLanguages, count: Int): List<LanguageGroup> =
        List(count) { languages.groups[it % languages.groups.size] }

    /**
     * One search per phrase, in its group. English (and a language with no home countries) takes
     * the persona's regions in [personaOrder] in turn; another group takes its home countries in
     * turn. `relevanceLanguage` is sent unless the choice is English only (which stays as in v1.0).
     * Empty when there is nowhere to search.
     */
    fun plan(
        phrases: List<Pair<String, LanguageGroup>>,
        languages: ContentLanguages,
        personaOrder: List<Region>
    ): Plan {
        val usedPersona = mutableListOf<Region>()
        val homeTurns = mutableMapOf<LanguageGroup, Int>()
        val searches =
            phrases.mapNotNull { (phrase, group) ->
                val home = LanguageRegions.of(group)
                val region =
                    if (home.isNotEmpty()) {
                        val turn = homeTurns.getOrDefault(group, 0)
                        homeTurns[group] = turn + 1
                        home[turn % home.size]
                    } else {
                        if (personaOrder.isEmpty()) return@mapNotNull null
                        personaOrder[usedPersona.size % personaOrder.size].also { usedPersona += it }
                    }
                YouTubeSearch(phrase, region, language = if (languages.isEnglishOnly) null else group.searchCode)
            }
        return Plan(searches, usedPersona)
    }

    /**
     * AI search: English only runs the query in the first [englishRegions] of [personaOrder] (the
     * v1.0 rule); otherwise the query as typed once per group (at most [MAX_GROUPS]), then, for each
     * non-English group with one, the query [written] in that language as well (in its next home
     * country).
     */
    fun aiSearch(
        query: String,
        languages: ContentLanguages,
        personaOrder: List<Region>,
        englishRegions: Int,
        written: Map<LanguageGroup, String> = emptyMap()
    ): Plan = if (languages.isEnglishOnly) {
        val regions = personaOrder.take(englishRegions)
        Plan(regions.map { YouTubeSearch(query, it) }, regions)
    } else {
        val groups = aiSearchGroups(languages)
        val asTyped = groups.map { query to it }
        val inLanguage = groups.mapNotNull { group -> written[group]?.let { it to group } }
        plan(asTyped + inLanguage, languages, personaOrder)
    }

    /** The groups an AI search runs the query in: at most [MAX_GROUPS]. */
    fun aiSearchGroups(languages: ContentLanguages): List<LanguageGroup> = languages.groups.take(MAX_GROUPS)

    /** The groups an AI search also writes the query in: the non-English ones of [aiSearchGroups]. */
    fun writtenGroups(languages: ContentLanguages): List<LanguageGroup> =
        if (languages.isEnglishOnly) emptyList() else aiSearchGroups(languages).filter { it != LanguageGroup.ENGLISH }

    /** Countries a build allows beyond the persona's regions: the chosen groups' home countries. */
    fun extraCountries(languages: ContentLanguages): List<Region> = LanguageRegions.of(languages)

    /** AI search runs at most this many language searches. */
    const val MAX_GROUPS = 3
}
