package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.HiddenSet
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.Region
import javax.inject.Inject
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Step 3 of a Refresh (ARCHITECTURE "Picks: For you"): filters gathered videos on numbers, no AI.
 * Plain Kotlin, shared by For you, the roadmap (6.1) and AI search (7), each with its own [Rules].
 *
 * Runs in two passes so hidden videos never cost a detail call: [byId] on the search results
 * before details are fetched, then [invoke] on the details.
 */
class FilterCandidatesUseCase @Inject constructor() {
    /** What a list keeps. */
    data class Rules(
        val hideRule: HideRule,
        /** A channel whose own country is set and not one of these is dropped (no country = kept). */
        val regions: List<Region>,
        /** How many to keep, best first. */
        val keep: Int,
        /** Keep at least this many small creators when there are that many. */
        val smallCreatorFloor: Int,
        /** Shown in recent batches: these go behind every other candidate. */
        val toTheBack: Set<String> = emptySet(),
        /** For views per day. */
        val now: Instant,
        /** How the kept ones are chosen and ordered (For you and roadmaps: views per day). */
        val order: CandidateOrder = CandidateOrder.ViewsPerDay,
        /**
         * v1.1: the chosen content languages' home countries, allowed too for this build only (the
         * persona's [regions] don't change).
         */
        val extraCountries: List<Region> = emptyList(),
        /**
         * v1.1: the chosen content languages. With other languages than English only, a video whose
         * YouTube audio language is set to one not chosen is dropped before ranking (0 units).
         */
        val languages: ContentLanguages = ContentLanguages.ENGLISH
    )

    /** How [invoke] orders candidates before keeping the best. */
    enum class CandidateOrder {
        /** Most views per day first. */
        ViewsPerDay,

        /** As gathered (AI search: YouTube's relevance order). */
        AsGathered
    }

    /** First pass: [ids] in order without duplicates, [alreadyHave] or videos hidden by id. */
    fun byId(
        ids: List<String>,
        hidden: HiddenSet,
        hideRule: HideRule,
        alreadyHave: Set<String> = emptySet()
    ): List<String> = ids.distinct().filter { id -> id !in alreadyHave && !hidden.hides(id, channelId = "", hideRule) }

    /**
     * Second pass: drops duplicates, live or upcoming videos (length 0), hidden videos and channels,
     * and channels from other countries; then keeps the best [Rules.keep] by views per day (videos
     * in [Rules.toTheBack] last), with at least [Rules.smallCreatorFloor] small creators when
     * available. Returned best first.
     */
    operator fun invoke(candidates: List<Candidate>, hidden: HiddenSet, rules: Rules): List<Candidate> {
        val regionCodes = (rules.regions + rules.extraCountries).map { it.code }.toSet()
        val ordered =
            candidates.distinctBy { it.video.id }
                .filter { it.video.durationSeconds > 0 }
                .filterNot { hidden.hides(it.video, rules.hideRule) }
                .filter { it.country == null || it.country.uppercase() in regionCodes }
                .filter { rules.languages.keeps(listOfNotNull(it.video.audioLanguage?.let(LanguageGroup::baseCode))) }
                .sortedWith(
                    when (rules.order) {
                        CandidateOrder.ViewsPerDay ->
                            compareBy<Candidate> {
                                it.video.id in rules.toTheBack
                            }.thenByDescending { viewsPerDay(it, rules.now) }

                        // A stable sort: the gathered order stays within each group.
                        CandidateOrder.AsGathered -> compareBy { it.video.id in rules.toTheBack }
                    }
                )
        val kept = ordered.take(rules.keep).toMutableList()
        val spareSmall = ordered.drop(rules.keep).filter { it.isSmallCreator }.iterator()
        while (kept.count { it.isSmallCreator } < rules.smallCreatorFloor && spareSmall.hasNext()) {
            val weakest = kept.lastOrNull { !it.isSmallCreator } ?: break
            kept.remove(weakest)
            kept += spareSmall.next()
        }
        return kept.sortedBy { ordered.indexOf(it) }
    }

    /** Views per day since publishing (at least one day; no count = 0). */
    private fun viewsPerDay(candidate: Candidate, now: Instant): Double {
        val days = ((now - candidate.video.publishedAt) / 1.days).coerceAtLeast(1.0)
        return (candidate.video.viewCount ?: 0L) / days
    }
}
