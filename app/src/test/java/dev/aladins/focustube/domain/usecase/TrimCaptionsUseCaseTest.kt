package dev.aladins.focustube.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The start plus three later samples, or the whole text when short; descriptions with their chapters. */
class TrimCaptionsUseCaseTest {
    private val trim = TrimCaptionsUseCase(ParseChaptersUseCase())

    private fun words(n: Int) = (0 until n).map { "w$it" }

    @Test
    fun shortText_isKeptWhole_withSpacesTidied() {
        assertEquals("a b c d", trim.captions(listOf("a  b", " c\nd ")))
        val upTo = words(TrimCaptionsUseCase.HEAD_WORDS + 3 * TrimCaptionsUseCase.SAMPLE_WORDS)
        assertEquals(upTo.joinToString(" "), trim.captions(upTo))
    }

    @Test
    fun longText_isTheStartPlusSamplesAt40_65_90Percent() {
        val all = words(10_000)
        val parts = trim.captions(all).split(TrimCaptionsUseCase.GAP)

        assertEquals(4, parts.size)
        assertEquals(all.take(1_500).joinToString(" "), parts[0])
        assertEquals(all.subList(4_000, 4_150).joinToString(" "), parts[1])
        assertEquals(all.subList(6_500, 6_650).joinToString(" "), parts[2])
        assertEquals(all.subList(9_000, 9_150).joinToString(" "), parts[3])
    }

    @Test
    fun samplesNeverOverlapTheStart_orEachOther() {
        val all = words(2_200)
        val parts = trim.captions(all).split(TrimCaptionsUseCase.GAP).map { it.split(" ") }
        val used = parts.flatten()

        assertEquals(used.distinct(), used)
        assertEquals(all.take(1_500), parts[0])
        assertTrue(parts.drop(1).all { it.size <= TrimCaptionsUseCase.SAMPLE_WORDS })
    }

    @Test
    fun description_isCut_andKeepsItsChapters() {
        val long = "x".repeat(2_000)
        val text = "$long\n0:00 Intro\nnot a chapter\n12:30 - Strumming\n(1:02:03) Solo"

        val trimmed = trim.description(text)

        assertEquals("x".repeat(1_500) + "\n0:00 Intro\n12:30 Strumming\n1:02:03 Solo", trimmed)
        // Not YouTube chapters (no 0:00 start): only the start of the description.
        assertEquals("x".repeat(1_500), trim.description("$long\n1:00 A\n2:00 B\n3:00 C"))
        assertEquals("Short one", trim.description("  Short one "))
        assertEquals("", trim.description("   "))
    }
}
