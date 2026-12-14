package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Chapter
import java.util.Locale
import javax.inject.Inject

/**
 * Reads a video's chapters from its description the way YouTube does (ARCHITECTURE "Chapters in the
 * player"): lines with a timestamp ("0:00", "1:02:30", optionally in brackets) at the start or the
 * end and a title, the first at 0:00, at least [MIN_CHAPTERS], in rising order, each at least
 * [MIN_SECONDS] long. Anything else means no chapters. Pure Kotlin; shared by the description
 * fallback for judging (stop 2) and the player's chapters card (stop 4).
 */
class ParseChaptersUseCase @Inject constructor() {
    operator fun invoke(description: String, durationSeconds: Long? = null): List<Chapter> {
        val chapters = description.lineSequence().mapNotNull(::chapterOf).toList()
        if (chapters.size < MIN_CHAPTERS || chapters.first().startSeconds != 0L) return emptyList()
        val ends = chapters.drop(1).map { it.startSeconds } + listOfNotNull(durationSeconds?.takeIf { it > 0 })
        val longEnough = chapters.zip(ends).all { (chapter, end) -> end - chapter.startSeconds >= MIN_SECONDS }
        return if (longEnough) chapters else emptyList()
    }

    private fun chapterOf(line: String): Chapter? {
        val text = line.trim()
        val match = AT_START.matchEntire(text) ?: AT_END.matchEntire(text) ?: return null
        val title = match.groups["title"]!!.value.trim(*SEPARATORS).trim()
        if (title.isEmpty()) return null
        return Chapter(seconds(match.groups["time"]!!.value), title)
    }

    private fun seconds(time: String): Long = time.split(':').fold(0L) { total, part -> total * 60 + part.toLong() }

    companion object {
        /** Chapters needed before YouTube shows any. */
        const val MIN_CHAPTERS = 3

        /** The shortest chapter YouTube allows, in seconds. */
        const val MIN_SECONDS = 10L

        private const val TIME = """(?<time>(?:\d{1,2}:)?\d{1,2}:\d{2})"""
        private val AT_START = Regex("""^[(\[]?$TIME[)\]]?\s*[-–—:|.]?\s+(?<title>\S.*)$""")
        private val AT_END = Regex("""^(?<title>.*\S)\s+[-–—:|]?\s*[(\[]?$TIME[)\]]?$""")
        private val SEPARATORS = charArrayOf('-', '–', '—', ':', '|', ' ')

        /** "12:30" or "1:02:30", for chapter lines the AI reads. */
        fun format(seconds: Long): String = if (seconds >= 3_600) {
            String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3_600, seconds % 3_600 / 60, seconds % 60)
        } else {
            String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
        }
    }
}
