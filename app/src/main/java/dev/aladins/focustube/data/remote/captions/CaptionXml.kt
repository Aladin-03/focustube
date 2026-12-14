package dev.aladins.focustube.data.remote.captions

/**
 * Reads YouTube's timed text into lines of plain text. Handles the plain format (`<text start
 * dur>…</text>`) and srv3 (`<p t d><s>…</s></p>`). Entities are decoded twice, as YouTube escapes
 * the text inside the XML; tags inside a line are dropped. No XML library: the format is flat and
 * never has nested elements we need.
 */
object CaptionXml {
    /** The lines, or null when [body] isn't timed text. An empty list: timed text with no lines. */
    fun parse(body: String): List<String>? {
        if (!LOOKS_LIKE_TIMED_TEXT.containsMatchIn(body)) return null
        return LINE.findAll(body).map { clean(it.groupValues[2]) }.filter { it.isNotEmpty() }.toList()
    }

    private fun clean(raw: String): String {
        val once = decode(raw)
        val text = decode(TAG.replace(once, ""))
        return WHITESPACE.replace(TAG.replace(text, ""), " ").trim()
    }

    /** Decodes the named entities YouTube uses and every numeric one. */
    internal fun decode(text: String): String = ENTITY.replace(text) { m ->
        val name = m.groupValues[1]
        when {
            name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(HEX)?.let(::codePoint)
            name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePoint)
            else -> NAMED[name]
        } ?: m.value
    }

    private fun codePoint(code: Int): String? =
        if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else null

    private const val HEX = 16
    private val LOOKS_LIKE_TIMED_TEXT = Regex("<(transcript|timedtext)[\\s>]")
    private val LINE = Regex("<(text|p)(?:\\s[^>]*)?>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
    private val TAG = Regex("<[^>]*>")
    private val WHITESPACE = Regex("\\s+")
    private val ENTITY = Regex("&(#[xX]?[0-9a-fA-F]+|[a-zA-Z]+);")
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")
}
