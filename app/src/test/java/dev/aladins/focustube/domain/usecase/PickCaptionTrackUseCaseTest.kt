package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.CaptionTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Own language before English, written before auto within a language, else a written one, else the first. */
class PickCaptionTrackUseCaseTest {
    private val pick = PickCaptionTrackUseCase()

    private fun manual(lang: String) = CaptionTrack("m.$lang", lang, isAuto = false)

    private fun auto(lang: String) = CaptionTrack("a.$lang", lang, isAuto = true)

    private fun speech(lang: String) = CaptionTrack("speech.$lang", lang, isAuto = true, isOriginalSpeech = true)

    @Test
    fun writtenBeforeAuto_inTheSpokenLanguage() {
        val choice = pick(listOf(auto("hi"), manual("en"), manual("hi")))!!
        assertEquals(manual("hi"), choice.track)
        assertEquals("hi", choice.spokenLanguage)
    }

    @Test
    fun spokenLanguageAuto_beatsAnEnglishTranslation() {
        assertEquals(auto("hi"), pick(listOf(manual("en"), auto("hi")))!!.track)
    }

    @Test
    fun englishWhenTheSpokenLanguageHasNoTrack() {
        val choice = pick(listOf(manual("de"), manual("en-GB")), audioLanguage = "ur")!!
        assertEquals(manual("en-GB"), choice.track)
        assertEquals("ur", choice.spokenLanguage)
    }

    @Test
    fun regionsAreIgnored_whenMatching() {
        assertEquals(manual("es-419"), pick(listOf(auto("es"), manual("es-419")))!!.track)
    }

    @Test
    fun otherwiseTheFirstWrittenTrack_spokenUnknown() {
        val choice = pick(listOf(manual("fr"), manual("de")))!!
        assertEquals(manual("fr"), choice.track)
        assertNull(choice.spokenLanguage)
    }

    @Test
    fun onlyAnAutoTrack_isItsOwnSpokenLanguage() {
        val choice = pick(listOf(auto("ja")))!!
        assertEquals(auto("ja"), choice.track)
        assertEquals("ja", choice.spokenLanguage)
    }

    @Test
    fun autoDubbed_theOriginalSpeechDecides_notTheFirstAutoTrack() {
        val tracks = listOf(auto("ar"), auto("bn"), auto("hi"), speech("hi"), auto("es-US"))

        val choice = pick(tracks, audioLanguage = "en-US")!!

        assertEquals(speech("hi"), choice.track)
        assertEquals("hi", choice.spokenLanguage)
    }

    @Test
    fun theOriginalSpeech_stillLosesToAWrittenTrackInItsLanguage() {
        val choice = pick(listOf(manual("en"), auto("en-US"), manual("es"), speech("es")))!!

        assertEquals(manual("es"), choice.track)
        assertEquals("es", choice.spokenLanguage)
    }

    @Test
    fun noTracks_noChoice() {
        assertNull(pick(emptyList()))
    }
}
