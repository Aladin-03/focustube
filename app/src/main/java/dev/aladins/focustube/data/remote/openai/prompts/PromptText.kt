package dev.aladins.focustube.data.remote.openai.prompts

import dev.aladins.focustube.core.common.format.compactCount
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.LanguageGroup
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

    /** Description characters sent per candidate. */
    private const val DESCRIPTION_CHARS = 200

    /**
     * One numbered candidate line, shared by every ranking prompt:
     * "n. title | channel | 12:30[ Short] | 84K | [extra | ]description start". [extra] is a prompt's
     * own column (the stage that found it, "yours"...), left out when null.
     */
    fun candidateLine(n: Int, candidate: Candidate, extra: String? = null): String = buildString {
        val v = candidate.video
        append(n).append(". ")
        append(clean(v.title)).append(" | ")
        append(clean(v.channelTitle)).append(" | ")
        append(length(v.durationSeconds)).append(if (v.isShort) " Short" else "").append(" | ")
        append(candidate.subscriberCount?.let(::compactCount) ?: "hidden").append(" | ")
        if (extra != null) append(extra).append(" | ")
        append(clean(v.description).take(DESCRIPTION_CHARS))
    }

    /**
     * A language group's name for a prompt: "English", "Hindi or Urdu"; other codes by their English
     * name ("es" -> "Spanish").
     */
    fun languageName(group: LanguageGroup): String = if (group == LanguageGroup.HI_UR) {
        "Hindi or Urdu"
    } else {
        Locale.forLanguageTag(group.key).getDisplayLanguage(Locale.ENGLISH).ifBlank { group.key }
    }

    /** What the phrase and plan prompts say about writing phrases in other languages. */
    const val LANGUAGE_RULE: String =
        "Write each phrase in the language given for it. Hindi or Urdu phrases are written the way people " +
            "type them into YouTube, usually in Roman script (for example \"guitar seekhna\")."

    /** "12:30" (minutes can pass 60), or "live" for a live or upcoming video (length 0). */
    fun length(seconds: Long): String =
        if (seconds <= 0) "live" else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}
