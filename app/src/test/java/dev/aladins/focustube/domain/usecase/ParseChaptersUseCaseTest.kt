package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Chapter
import dev.aladins.focustube.domain.model.currentIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** YouTube's chapter rules: first at 0:00, at least 3, rising, each at least 10 s. */
class ParseChaptersUseCaseTest {
    private val parse = ParseChaptersUseCase()

    @Test
    fun readsTimestampsAtTheStartOrEnd_inBracketsOrWithSeparators() {
        val description = "Welcome!\n0:00 Intro\n(1:30) - Strumming\nPicking pattern 12:05\n[1:02:30] Solo\nThanks"
        assertEquals(
            listOf(
                Chapter(0, "Intro"),
                Chapter(90, "Strumming"),
                Chapter(725, "Picking pattern"),
                Chapter(3750, "Solo")
            ),
            parse(description)
        )
    }

    @Test
    fun noChapters_withoutA0Start_fewerThanThree_outOfOrder_orTooShort() {
        assertTrue(parse("1:00 A\n2:00 B\n3:00 C").isEmpty())
        assertTrue(parse("0:00 A\n2:00 B").isEmpty())
        assertTrue(parse("0:00 A\n3:00 B\n2:00 C").isEmpty())
        assertTrue(parse("0:00 A\n0:05 B\n2:00 C").isEmpty())
        // The last chapter is checked against the length when it is known.
        assertTrue(parse("0:00 A\n1:00 B\n2:00 C", durationSeconds = 125).isEmpty())
        assertEquals(3, parse("0:00 A\n1:00 B\n2:00 C", durationSeconds = 300).size)
    }

    @Test
    fun formatsForTheAi() {
        assertEquals("0:00", ParseChaptersUseCase.format(0))
        assertEquals("12:05", ParseChaptersUseCase.format(725))
        assertEquals("1:02:30", ParseChaptersUseCase.format(3750))
    }

    @Test
    fun hoursAndTimesAfterTheTitle() {
        val description = "Full course\nIntro 0:00:00\nOpen chords - 0:10:00\nBarre chords | 1:05:30\nLinks below"
        assertEquals(
            listOf(Chapter(0, "Intro"), Chapter(600, "Open chords"), Chapter(3930, "Barre chords")),
            parse(description)
        )
    }

    @Test
    fun noTimestampsOrAnEmptyDescription_meanNoChapters() {
        assertTrue(parse("").isEmpty())
        assertTrue(parse("Learn the G chord today.\nSubscribe for more!").isEmpty())
    }

    @Test
    fun theCurrentChapterIsTheLastOneStartedAtThePosition() {
        val chapters = listOf(Chapter(0, "A"), Chapter(60, "B"), Chapter(180, "C"))
        assertEquals(0, chapters.currentIndex(0f))
        assertEquals(0, chapters.currentIndex(59.9f))
        assertEquals(1, chapters.currentIndex(60f))
        // A resumed video: right from its start position.
        assertEquals(2, chapters.currentIndex(400f))
        assertEquals(-1, emptyList<Chapter>().currentIndex(30f))
    }
}
