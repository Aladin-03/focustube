package dev.aladins.focustube.data.remote.openai.prompts

import java.util.Locale

/**
 * Text helpers shared by every OpenAI prompt, so YouTube text is shortened and cleaned the same way
 * everywhere: one line, and no "|" (the prompts' field separator).
 */
internal object PromptText {
    private val WHITESPACE = Regex("\\s+")

    /** Whitespace (including line breaks) squeezed to single spaces. */
    fun oneLine(text: String): String = text.trim().replace(WHITESPACE, " ")

    /** [oneLine], with "|" replaced so it can't break a line's fields. */
    fun clean(text: String): String = text.replace(WHITESPACE, " ").replace("|", "/").trim()

    /** "12:30" (minutes can pass 60), or "live" for a live or upcoming video (length 0). */
    fun length(seconds: Long): String =
        if (seconds <= 0) "live" else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}
