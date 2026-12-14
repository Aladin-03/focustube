package dev.aladins.focustube.domain.usecase

import javax.inject.Inject

/**
 * Cuts a video's text down to what the AI reads (ARCHITECTURE "Trim"). Pure Kotlin.
 *
 * Captions: the first [HEAD_WORDS] words, plus [SAMPLE_WORDS]-word samples from about 40%, 65%
 * and 90% of the length, joined with "[…]", so the AI sees depth and level, not only the intro.
 * Shorter texts are kept whole. Description: its first [DESCRIPTION_CHARS] characters plus the
 * chapter lines ("12:30 Strumming") that come after.
 */
class TrimCaptionsUseCase @Inject constructor() {
    /** [lines] of a transcript, in order. */
    fun captions(lines: List<String>): String {
        val words = lines.flatMap { it.split(WHITESPACE) }.filter { it.isNotEmpty() }
        if (words.size <= HEAD_WORDS + SAMPLES.size * SAMPLE_WORDS) return words.joinToString(" ")
        val parts = mutableListOf(words.subList(0, HEAD_WORDS).joinToString(" "))
        var from = HEAD_WORDS
        for (at in SAMPLES) {
            val start = maxOf(from, (words.size * at).toInt())
            val end = minOf(words.size, start + SAMPLE_WORDS)
            if (start >= end) break
            parts += words.subList(start, end).joinToString(" ")
            from = end
        }
        return parts.joinToString(GAP)
    }

    /** A video [description] for a video without caption tracks; "" when it is blank. */
    fun description(description: String): String {
        val text = description.trim()
        if (text.length <= DESCRIPTION_CHARS) return text
        val head = text.take(DESCRIPTION_CHARS)
        val chapters =
            text.drop(DESCRIPTION_CHARS).lines().map { it.trim() }.filter { CHAPTER.matches(it) }.take(MAX_CHAPTERS)
        return if (chapters.isEmpty()) head else head + "\n" + chapters.joinToString("\n")
    }

    companion object {
        /** Words read from the start. */
        const val HEAD_WORDS = 1_500

        /** Words in each later sample. */
        const val SAMPLE_WORDS = 150

        /** Where the samples start, as a share of the length. */
        val SAMPLES = listOf(0.40, 0.65, 0.90)

        /** Characters of a description read from the start. */
        const val DESCRIPTION_CHARS = 1_500

        /** Chapter lines added after that, at most. */
        const val MAX_CHAPTERS = 40

        /** Put between the parts. */
        const val GAP = " […] "

        private val WHITESPACE = Regex("\\s+")

        /** "0:00 Intro", "(1:02:03) Solo", "12:30 - Strumming". */
        private val CHAPTER = Regex("^\\(?\\d{1,2}:\\d{2}(:\\d{2})?\\)?\\s+\\S.*")
    }
}
