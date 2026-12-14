package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.Region
import org.junit.Assert.assertEquals
import org.junit.Test

/** How a build's searches are shared out across content languages, and where each one searches. */
class PlanLanguageSearchesTest {
    private val english = LanguageGroup.ENGLISH
    private val hindiUrdu = LanguageGroup.HI_UR
    private val spanish = LanguageGroup.SPANISH
    private val persona = listOf(Region("US"), Region("GB"))

    @Test
    fun fourSearchesAreSharedOutInTurn_4_or_2plus2_or_2plus1plus1() {
        assertEquals(List(4) { english }, PlanLanguageSearches.shareOut(ContentLanguages.ENGLISH, 4))
        val two = ContentLanguages.of(listOf(hindiUrdu, english))
        assertEquals(listOf(english, hindiUrdu, english, hindiUrdu), PlanLanguageSearches.shareOut(two, 4))
        val three = ContentLanguages.of(listOf(spanish, hindiUrdu, english))
        assertEquals(listOf(english, hindiUrdu, spanish, english), PlanLanguageSearches.shareOut(three, 4))
        // A roadmap's stages take the languages in turn too.
        assertEquals(listOf(english, hindiUrdu, english), PlanLanguageSearches.shareOut(two, 3))
    }

    @Test
    fun englishUsesThePersonasRegions_otherLanguagesTheirHomeCountries_withRelevanceLanguage() {
        val two = ContentLanguages.of(listOf(english, hindiUrdu))
        val phrases = PlanLanguageSearches.shareOut(two, 4).mapIndexed { i, g -> "p$i" to g }
        val plan = PlanLanguageSearches.plan(phrases, two, persona)

        assertEquals(listOf("US", "IN", "GB", "PK"), plan.searches.map { it.region.code })
        assertEquals(listOf("en", "hi", "en", "hi"), plan.searches.map { it.language })
        // Only the English searches move the persona's region turn on.
        assertEquals(persona, plan.personaRegions)
    }

    @Test
    fun englishOnlySendsNoRelevanceLanguage_asInV1() {
        val phrases = List(4) { "p$it" to english }
        val plan = PlanLanguageSearches.plan(phrases, ContentLanguages.ENGLISH, persona)
        assertEquals(listOf("US", "GB", "US", "GB"), plan.searches.map { it.region.code })
        assertEquals(List(4) { null }, plan.searches.map { it.language })
        assertEquals(4, plan.personaRegionSearches)
    }

    @Test
    fun aLanguageWithoutHomeCountriesUsesThePersonasRegions() {
        val swahili = LanguageGroup("sw")
        val languages = ContentLanguages.of(listOf(swahili))
        val plan = PlanLanguageSearches.plan(listOf("a" to swahili, "b" to swahili), languages, persona)
        assertEquals(listOf("US", "GB"), plan.searches.map { it.region.code })
        assertEquals(listOf("sw", "sw"), plan.searches.map { it.language })
    }

    @Test
    fun aiSearch_englishOnlyKeepsTwoRegions_otherwiseOncePerLanguage_atMost3() {
        val englishOnly = PlanLanguageSearches.aiSearch("chords", ContentLanguages.ENGLISH, persona + Region("DE"), 2)
        assertEquals(listOf("US", "GB"), englishOnly.searches.map { it.region.code })

        val hindi = PlanLanguageSearches.aiSearch("chords", ContentLanguages.of(listOf(hindiUrdu)), persona, 2)
        assertEquals(listOf("IN"), hindi.searches.map { it.region.code })
        assertEquals(listOf("hi"), hindi.searches.map { it.language })
        assertEquals(emptyList<Region>(), hindi.personaRegions)

        val four = ContentLanguages.of(listOf(LanguageGroup.ENGLISH, hindiUrdu, spanish, LanguageGroup("fr")))
        assertEquals(3, PlanLanguageSearches.aiSearch("chords", four, persona, 2).searches.size)
    }

    @Test
    fun theLanguageCountriesAreTheChosenGroupsHomeCountries() {
        val two = ContentLanguages.of(listOf(english, hindiUrdu))
        assertEquals(listOf(Region("IN"), Region("PK")), PlanLanguageSearches.extraCountries(two))
        assertEquals(emptyList<Region>(), PlanLanguageSearches.extraCountries(ContentLanguages.ENGLISH))
    }

    @Test
    fun aiSearch_withOtherLanguages_alsoSearchesTheQueryWrittenInEach_englishOnlyNever() {
        val hindi = ContentLanguages.of(listOf(hindiUrdu))
        val written = mapOf(hindiUrdu to "guitar chords kaise bajaye")
        val plan = PlanLanguageSearches.aiSearch("guitar chords", hindi, persona, 2, written)
        assertEquals(listOf("guitar chords", "guitar chords kaise bajaye"), plan.searches.map { it.phrase })
        assertEquals(listOf("IN", "PK"), plan.searches.map { it.region.code })
        assertEquals(listOf("hi", "hi"), plan.searches.map { it.language })

        // English + Hindi · Urdu: as typed in both, written only in Hindi · Urdu.
        val two = ContentLanguages.of(listOf(english, hindiUrdu))
        assertEquals(listOf(hindiUrdu), PlanLanguageSearches.writtenGroups(two))
        val mixed = PlanLanguageSearches.aiSearch("guitar chords", two, persona, 2, written)
        assertEquals(listOf("US", "IN", "PK"), mixed.searches.map { it.region.code })

        assertEquals(emptyList<LanguageGroup>(), PlanLanguageSearches.writtenGroups(ContentLanguages.ENGLISH))
        val englishOnly = PlanLanguageSearches.aiSearch("guitar chords", ContentLanguages.ENGLISH, persona, 2, written)
        assertEquals(listOf("guitar chords", "guitar chords"), englishOnly.searches.map { it.phrase })
    }

    @Test
    fun aiSearchUnits_englishOnly220_otherwise105PerSearch() {
        assertEquals(220L, SearchAiUseCase.minUnits(ContentLanguages.ENGLISH))
        assertEquals(210L, SearchAiUseCase.minUnits(ContentLanguages.of(listOf(hindiUrdu))))
        assertEquals(315L, SearchAiUseCase.minUnits(ContentLanguages.of(listOf(english, hindiUrdu))))
    }
}
