package dev.aladins.focustube.data.remote.openai.prompts

import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.testing.video
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The summary prompt's lines and how its answer is read. */
class SummarizePromptTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun answer(text: String) = json.decodeFromString(SummaryAnswer.serializer(), text)

    @Test
    fun theUserTextNamesItsSource() {
        val v = video("v").copy(title = "G | chord", durationSeconds = 754)
        assertEquals(
            "G / chord | Fingerstyle Fred | 12:34\nCAPTIONS: said",
            SummarizePrompt.user(v, "said", SummarySource.Captions)
        )
        assertTrue(SummarizePrompt.user(v, "", SummarySource.Description).endsWith("DESCRIPTION: (none)"))
        assertEquals(1, SummarizePrompt.VERSION)
    }

    @Test
    fun pointsAreTrimmed_blankOnesLeftOut_longOnesCut_atMost6_andTheLevelRead() {
        val a =
            answer(
                """{"points":["- One  point","","Two","Three","${"x".repeat(
                    200
                )}","Five","Six","Seven"],"level":"Intermediate","extra":1}"""
            )
        val points = a.usablePoints()
        assertEquals(6, points.size)
        assertEquals("One point", points[0])
        assertEquals(SummarizePrompt.MAX_POINT_LENGTH, points[3].length)
        assertTrue(points[3].endsWith("…"))
        assertTrue(a.isUsable)
        assertEquals(Level.Intermediate, a.level())
    }

    @Test
    fun fewerThan4Points_isNotUsable_andAnUnknownLevelIsNone() {
        val a = answer("""{"points":["One","Two","  "],"level":"expert"}""")
        assertFalse(a.isUsable)
        assertNull(a.level())
        assertFalse(answer("{}").isUsable)
    }
}
