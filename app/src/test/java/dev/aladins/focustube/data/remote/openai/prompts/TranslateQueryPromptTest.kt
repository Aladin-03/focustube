package dev.aladins.focustube.data.remote.openai.prompts

import dev.aladins.focustube.domain.model.LanguageGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The AI search query written in other languages: the prompt lines and the usable answers. */
class TranslateQueryPromptTest {
    @Test
    fun theUserLineNumbersEachLanguage() {
        val user = TranslateQueryPrompt.user("guitar  chords", listOf(LanguageGroup.HI_UR, LanguageGroup("es")))
        assertEquals("Query: guitar chords\n1. Hindi or Urdu\n2. Spanish\n", user)
        assertTrue(TranslateQueryPrompt.SYSTEM.contains("Roman script"))
    }

    @Test
    fun blankUnchangedAndOverLongAnswersAreLeftOut() {
        val groups = listOf(LanguageGroup.HI_UR, LanguageGroup("es"), LanguageGroup("fr"))
        val answer = TranslateQueryAnswer(listOf(" guitar chords  kaise bajaye ", "Guitar Chords", "x".repeat(101)))
        assertEquals(
            mapOf(LanguageGroup.HI_UR to "guitar chords kaise bajaye"),
            answer.toQueries("guitar chords", groups)
        )
        assertEquals(emptyMap<LanguageGroup, String>(), TranslateQueryAnswer().toQueries("q", groups))
    }
}
