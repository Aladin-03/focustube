package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.HiddenSet
import dev.aladins.focustube.domain.model.HideRule
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.testing.video
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

/** Step 3 of a Refresh: every filter rule on its own. */
class FilterCandidatesUseCaseTest {
    private val filter = FilterCandidatesUseCase()
    private val now = Instant.parse("2026-11-30T12:00:00Z")

    private fun c(
        id: String,
        views: Long = 1_000,
        daysOld: Int = 1,
        subscribers: Long? = 2_000_000,
        country: String? = null,
        channel: String = "ch-$id",
        length: Long = 600
    ) = Candidate(
        video(
            id
        ).copy(channelId = channel, viewCount = views, publishedAt = now - daysOld.days, durationSeconds = length),
        subscribers,
        country
    )

    private fun rules(
        keep: Int = 60,
        floor: Int = 0,
        hideRule: HideRule = HideRule.HideAll,
        toTheBack: Set<String> = emptySet(),
        regions: List<Region> = listOf(Region("US"), Region("GB"))
    ) = FilterCandidatesUseCase.Rules(hideRule, regions, keep, floor, toTheBack, now)

    private fun ids(list: List<Candidate>) = list.map { it.video.id }

    @Test
    fun byIdDropsDuplicatesWhatWeAlreadyHaveAndHiddenIds() {
        val hidden = HiddenSet(watchedOrCompleted = setOf("watched"), thumbsDown = setOf("down"))
        assertEquals(
            listOf("a", "watched-not"),
            filter.byId(
                listOf("a", "a", "own", "down", "watched", "watched-not"),
                hidden,
                HideRule.HideAll,
                alreadyHave = setOf("own")
            )
        )
        // A roadmap keeps watched videos.
        assertEquals(listOf("watched"), filter.byId(listOf("watched", "down"), hidden, HideRule.KeepProgress))
    }

    @Test
    fun dropsDuplicatesLiveAndHidden_byRule() {
        val hidden =
            HiddenSet(watchedOrCompleted = setOf("done"), thumbsDown = setOf("down"), channelIds = setOf("ch-hidden"))
        val list = listOf(c("a"), c("a"), c("live", length = 0), c("done"), c("down"), c("x", channel = "ch-hidden"))
        assertEquals(listOf("a"), ids(filter(list, hidden, rules())))
        assertEquals(setOf("a", "done"), ids(filter(list, hidden, rules(hideRule = HideRule.KeepProgress))).toSet())
    }

    @Test
    fun channelsFromOtherCountriesGo_noCountryStays() {
        val list =
            listOf(c("us", country = "US"), c("gb", country = "gb"), c("fr", country = "FR"), c("none", country = null))
        assertEquals(setOf("us", "gb", "none"), ids(filter(list, HiddenSet(), rules())).toSet())
    }

    @Test
    fun bestByViewsPerDay_recentPicksToTheBack() {
        val list = listOf(
            c("slow", views = 1_000, daysOld = 10), // 100 a day
            c("fast", views = 1_000, daysOld = 1), // 1,000 a day
            c("medium", views = 5_000, daysOld = 10), // 500 a day
            c("shown", views = 100_000, daysOld = 1) // best, but in a recent batch
        )
        assertEquals(
            listOf("fast", "medium", "slow", "shown"),
            ids(filter(list, HiddenSet(), rules(toTheBack = setOf("shown"))))
        )
        assertEquals(
            listOf("fast", "medium"),
            ids(filter(list, HiddenSet(), rules(keep = 2, toTheBack = setOf("shown"))))
        )
    }

    @Test
    fun smallCreatorBoundsAre500To100000() {
        assertEquals(false, c("a", subscribers = 499).isSmallCreator)
        assertEquals(true, c("a", subscribers = 500).isSmallCreator)
        assertEquals(true, c("a", subscribers = 100_000).isSmallCreator)
        assertEquals(false, c("a", subscribers = 100_001).isSmallCreator)
        assertEquals(false, c("a", subscribers = null).isSmallCreator)
    }

    @Test
    fun keepsAtLeastTheFloorOfSmallCreators_whenThereAreThatMany() {
        val big = (1..10).map { c("big$it", views = 10_000L - it) }
        val small = (1..5).map { c("small$it", views = 100L - it, subscribers = 5_000) }
        val kept = filter(big + small, HiddenSet(), rules(keep = 8, floor = 3))
        assertEquals(8, kept.size)
        assertEquals(listOf("small1", "small2", "small3"), kept.filter { it.isSmallCreator }.map { it.video.id })
        // The weakest big ones made room; the order is still best first.
        assertEquals((1..5).map { "big$it" } + listOf("small1", "small2", "small3"), ids(kept))

        // Fewer small creators than the floor: all of them, the rest big.
        val few = filter(big + small.take(2), HiddenSet(), rules(keep = 8, floor = 3))
        assertEquals(2, few.count { it.isSmallCreator })
        assertEquals(8, few.size)
    }

    @Test
    fun asGatheredKeepsTheGatheredOrder_viewsPerDayStaysTheDefault() {
        val list = listOf(c("slow", views = 10), c("fast", views = 9_000), c("mid", views = 500))
        assertEquals(listOf("fast", "mid", "slow"), ids(filter(list, HiddenSet(), rules())))
        val gathered = rules().copy(order = FilterCandidatesUseCase.CandidateOrder.AsGathered)
        assertEquals(listOf("slow", "fast", "mid"), ids(filter(list, HiddenSet(), gathered)))
        assertEquals(listOf("slow", "fast"), ids(filter(list, HiddenSet(), gathered.copy(keep = 2))))
    }

    @Test
    fun languageCountriesAreAllowedForThisBuildOnly() {
        val indian = c("in", country = "IN")
        val plain = rules()
        assertEquals(emptyList<String>(), ids(filter(listOf(indian), HiddenSet(), plain)))
        // A Hindi · Urdu build allows India and Pakistan too; the persona's regions are not changed.
        val withHindi = plain.copy(extraCountries = listOf(Region("IN"), Region("PK")))
        assertEquals(listOf("in"), ids(filter(listOf(indian), HiddenSet(), withHindi)))
        assertEquals(listOf(Region("US"), Region("GB")), withHindi.regions)
    }

    @Test
    fun withOtherLanguagesChosen_aSetAudioLanguageNotChosenIsDroppedBeforeRanking_englishOnlyDropsNone() {
        fun audio(id: String, lang: String?) = c(id).let { it.copy(video = it.video.copy(audioLanguage = lang)) }
        val list =
            listOf(
                audio("en", "en-US"),
                audio("hi", "hi"),
                audio("ur", "ur"),
                audio("none", null),
                audio("es", "es-419")
            )
        val hindi = rules().copy(languages = ContentLanguages.of(listOf(LanguageGroup.HI_UR)))
        assertEquals(setOf("hi", "ur", "none"), ids(filter(list, HiddenSet(), hindi)).toSet())
        val both = rules().copy(languages = ContentLanguages.of(listOf(LanguageGroup.ENGLISH, LanguageGroup.HI_UR)))
        assertEquals(setOf("en", "hi", "ur", "none"), ids(filter(list, HiddenSet(), both)).toSet())
        // English only (the default) keeps them all.
        assertEquals(5, filter(list, HiddenSet(), rules()).size)
    }
}
