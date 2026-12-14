package dev.aladins.focustube.domain.model

/**
 * One caption track YouTube lists for a video. [isAuto]: auto-generated. [isOriginalSpeech]: the
 * auto track of the original audio, so its language is the one spoken (an auto-dubbed video also
 * has auto tracks for each dub, in other languages).
 */
data class CaptionTrack(
    val url: String,
    val languageCode: String,
    val isAuto: Boolean,
    val isOriginalSpeech: Boolean = false
) {
    /** The language without its region: "en-GB" -> "en". */
    val baseLanguage: String get() = baseLanguage(languageCode)
}

/** A language code without its region or script, lower case: "en-GB" -> "en", "zh-Hans" -> "zh". */
fun baseLanguage(code: String): String = code.substringBefore('-').substringBefore('_').lowercase()
