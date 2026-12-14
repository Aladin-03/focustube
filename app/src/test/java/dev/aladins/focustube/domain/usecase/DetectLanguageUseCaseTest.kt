package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The caption track first, then YouTube's audio language, then the judge; Hinglish counts as both. */
class DetectLanguageUseCaseTest {
    private val detect = DetectLanguageUseCase()

    @Test
    fun theCaptionTrackDecides_beforeAudioLanguageAndTheJudge() {
        assertEquals(setOf("hi"), detect("hi", "en-US", listOf("en")))
    }

    @Test
    fun withoutCaptions_youTubesAudioLanguage_thenTheJudge() {
        assertEquals(setOf("en"), detect(null, "en-GB", listOf("hi")))
        assertEquals(setOf("ur"), detect(null, null, listOf("UR")))
        assertEquals(emptySet<String>(), detect(null, null, emptyList()))
    }

    @Test
    fun hinglishCountsAsHindiAndEnglish() {
        // Captions say Hindi; the judge hears Hindi and English: Hinglish.
        assertEquals(setOf("hi", "en"), detect("hi", null, listOf("hi", "en")))
        // Only from the judge.
        assertEquals(setOf("hi", "en"), detect(null, null, listOf("hi", "en")))
        // English captions with a judge that also hears Hindi stay English.
        assertEquals(setOf("en"), detect("en", null, listOf("hi", "en")))
    }

    @Test
    fun hindiUrduAndHinglishAllCountAsHindiUrdu_unchosenLanguagesAreDropped_noSignalIsKept_englishOnlyDropsNothing() {
        val hindiOnly = ContentLanguages.of(listOf(LanguageGroup.HI_UR))
        assertTrue(detect.allowed(setOf("ur"), hindiOnly))
        assertTrue(detect.allowed(setOf("hi", "en"), hindiOnly))
        assertTrue(detect.allowed(setOf("hi", "en"), ContentLanguages.ENGLISH))
        assertFalse(detect.allowed(setOf("en"), hindiOnly))
        // English only (the default) never drops a video by language.
        assertTrue(detect.allowed(setOf("es"), ContentLanguages.ENGLISH))
        assertTrue(detect.allowed(emptySet(), hindiOnly))
    }

    @Test
    fun theTagPutsEnglishLast() {
        assertEquals("hi,en", detect.tag(setOf("en", "hi"))?.stored)
        assertEquals("HI+EN", detect.tag(setOf("en", "hi"))?.label)
    }
}
