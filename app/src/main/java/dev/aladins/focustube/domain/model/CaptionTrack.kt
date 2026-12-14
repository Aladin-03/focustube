package dev.aladins.focustube.domain.model

/** One caption track YouTube lists for a video. [isAuto]: auto-generated (its language is the spoken one). */
data class CaptionTrack(val url: String, val languageCode: String, val isAuto: Boolean) {
    /** The language without its region: "en-GB" -> "en". */
    val baseLanguage: String get() = baseLanguage(languageCode)
}

/** A language code without its region or script, lower case: "en-GB" -> "en", "zh-Hans" -> "zh". */
fun baseLanguage(code: String): String = code.substringBefore('-').substringBefore('_').lowercase()
