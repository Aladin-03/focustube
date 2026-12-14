package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.LanguageTag
import javax.inject.Inject

/**
 * A video's real language (ARCHITECTURE "Content languages"), because YouTube's language tags are
 * often missing or wrong: the spoken language of its caption track first, then YouTube's audio
 * language, then the judge's reading of it. Hindi, Urdu and Hinglish all count as Hindi · Urdu;
 * Hinglish (the judge hears Hindi or Urdu and English) also counts as English. Pure Kotlin.
 */
class DetectLanguageUseCase @Inject constructor() {
    /**
     * The video's languages as base codes (e.g. "hi", or "hi" and "en" for Hinglish); empty when
     * nothing says.
     */
    operator fun invoke(captionLanguage: String?, audioLanguage: String?, judged: List<String>): Set<String> {
        val judgedCodes = judged.mapNotNull { LanguageGroup.baseCode(it) }.distinct()
        val first =
            captionLanguage?.let(LanguageGroup::baseCode)
                ?: audioLanguage?.let(LanguageGroup::baseCode)
                ?: return judgedCodes.toSet()
        val hinglish = isHindiUrdu(first) && judgedCodes.any(::isHindiUrdu) && LanguageGroup.ENGLISH_CODE in judgedCodes
        return if (hinglish) setOf(first, LanguageGroup.ENGLISH_CODE) else setOf(first)
    }

    /**
     * Whether a video in [codes] may show for [languages]: no signal keeps it (an unjudged video
     * with no captions and no audio language); otherwise one of its languages must be chosen.
     */
    fun allowed(codes: Set<String>, languages: ContentLanguages): Boolean =
        codes.isEmpty() || languages.allowsAny(codes)

    /** The card tag for [codes] ("hi,en"), or null. */
    fun tag(codes: Set<String>): LanguageTag? = LanguageTag.of(codes)

    private fun isHindiUrdu(code: String) = code == LanguageGroup.HINDI || code == LanguageGroup.URDU
}
