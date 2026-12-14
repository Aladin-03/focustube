package dev.aladins.focustube.domain.model

/**
 * One language a user can choose for content (REQUIREMENTS "Content languages"): Hindi and Urdu are
 * one group ([HI_UR], codes "hi" and "ur", understood alike); every other group is one ISO 639-1
 * code. [key] is the group's id: "hi_ur" or the code.
 */
@JvmInline
value class LanguageGroup(val key: String) {
    /** The ISO 639-1 codes this group allows. */
    val codes: Set<String> get() = if (this == HI_UR) setOf(HINDI, URDU) else setOf(key)

    /** The code sent as YouTube's `relevanceLanguage` ("hi" for Hindi · Urdu). */
    val searchCode: String get() = if (this == HI_UR) HINDI else key

    val isEnglish: Boolean get() = this == ENGLISH

    companion object {
        const val ENGLISH_CODE = "en"
        const val HINDI = "hi"
        const val URDU = "ur"

        val ENGLISH = LanguageGroup(ENGLISH_CODE)
        val HI_UR = LanguageGroup("hi_ur")
        val SPANISH = LanguageGroup("es")

        /** The group [code] belongs to ("ur" -> Hindi · Urdu); null for a blank or odd code. */
        fun of(code: String): LanguageGroup? {
            val base = baseCode(code) ?: return null
            return if (base == HINDI || base == URDU) HI_UR else LanguageGroup(base)
        }

        /** "en-US" / "EN" -> "en"; null unless 2 or 3 letters. */
        fun baseCode(code: String): String? =
            code.trim().lowercase().substringBefore('-').substringBefore('_').takeIf { c ->
                c.length in 2..3 && c.all { it in 'a'..'z' }
            }
    }
}

/**
 * The content languages chosen for one Refresh, roadmap or search (English by default). [groups]
 * are in a fixed order (English, Hindi · Urdu, then the others by code), which is also the order
 * searches are shared out in. At least one group.
 */
class ContentLanguages private constructor(val groups: List<LanguageGroup>) {
    /** Sorted codes as stored in `pick_batch`, `roadmap` and `search_cache` ("en,hi,ur"). */
    val stored: String get() = groups.flatMap { it.codes }.sorted().joinToString(",")

    val isEnglishOnly: Boolean get() = groups == listOf(LanguageGroup.ENGLISH)

    /** Whether English is one of the chosen groups. */
    val hasEnglish: Boolean get() = LanguageGroup.ENGLISH in groups

    /** Cards show a language tag (EN, HI, HI+EN) only when 2 or more groups are chosen. */
    val showsTags: Boolean get() = groups.size >= 2

    /** The card tag for a video tagged [lang] ("HI+EN"), or null (one group chosen, or not known). */
    fun tagLabel(lang: String?): String? = lang?.takeIf { showsTags }?.let { LanguageTag(it).label }?.ifBlank { null }

    /** True when any of [codes] (base codes, e.g. "hi", "en") is in a chosen group. */
    fun allowsAny(codes: Collection<String>): Boolean = codes.any { code -> groups.any { code in it.codes } }

    /**
     * Whether a video whose languages are [codes] stays: English only (the default) never drops a
     * video by language; with other languages chosen, a video with no signal stays and one with a
     * signal must speak a chosen language.
     */
    fun keeps(codes: Collection<String>): Boolean = isEnglishOnly || codes.isEmpty() || allowsAny(codes)

    override fun equals(other: Any?): Boolean = other is ContentLanguages && other.groups == groups

    override fun hashCode(): Int = groups.hashCode()

    override fun toString(): String = "ContentLanguages($stored)"

    companion object {
        val ENGLISH: ContentLanguages = ContentLanguages(listOf(LanguageGroup.ENGLISH))

        /** [groups] in the fixed order, without repeats; none gives English. */
        fun of(groups: Collection<LanguageGroup>): ContentLanguages {
            val ordered =
                groups.distinct().sortedWith(
                    compareBy<LanguageGroup> { !it.isEnglish }.thenBy { it != LanguageGroup.HI_UR }.thenBy { it.key }
                )
            return if (ordered.isEmpty()) ENGLISH else ContentLanguages(ordered)
        }

        /** From a stored value ("en,hi,ur"); null, blank or unreadable gives English. */
        fun fromStored(stored: String?): ContentLanguages =
            of(stored.orEmpty().split(',').mapNotNull { LanguageGroup.of(it) })
    }
}

/** Where a content-language choice is remembered (v1.1): each persona keeps one per view. */
enum class LanguageView { Picks, Roadmap, Search }

/**
 * A detected language tag for a card (`pick.lang` etc.): base codes, English last ("hi,en").
 * [label] is what the card shows ("HI+EN").
 */
@JvmInline
value class LanguageTag(val stored: String) {
    val codes: List<String> get() = stored.split(',').filter { it.isNotBlank() }

    val label: String get() = codes.joinToString("+") { it.uppercase() }

    companion object {
        /** From detected [codes]; null when there are none. */
        fun of(codes: Collection<String>): LanguageTag? = codes.distinct()
            .sortedWith(compareBy<String> { it == LanguageGroup.ENGLISH_CODE }.thenBy { it })
            .takeIf { it.isNotEmpty() }
            ?.let { LanguageTag(it.joinToString(",")) }
    }
}
