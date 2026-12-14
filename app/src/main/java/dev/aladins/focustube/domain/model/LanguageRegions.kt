package dev.aladins.focustube.domain.model

/**
 * The home countries of a non-English language group (ARCHITECTURE "Content languages"): that
 * group's searches use them as `regionCode`, and the filter allows them for that build only. The
 * persona's own regions never change. English has none (it uses the persona's regions); a language
 * not in the table has none either and uses the persona's regions too.
 */
object LanguageRegions {
    private val table: Map<String, List<String>> =
        mapOf(
            LanguageGroup.HI_UR.key to listOf("IN", "PK"),
            "es" to listOf("ES", "MX", "AR", "CO"),
            "fr" to listOf("FR", "BE", "CA"),
            "de" to listOf("DE", "AT", "CH"),
            "it" to listOf("IT"),
            "nl" to listOf("NL", "BE"),
            "pt" to listOf("BR", "PT"),
            "ar" to listOf("EG", "SA", "AE"),
            "tr" to listOf("TR"),
            "ru" to listOf("RU"),
            "pl" to listOf("PL"),
            "ja" to listOf("JP"),
            "ko" to listOf("KR"),
            "zh" to listOf("TW", "HK", "SG"),
            "bn" to listOf("BD", "IN"),
            "ta" to listOf("IN", "LK"),
            "te" to listOf("IN"),
            "mr" to listOf("IN"),
            "pa" to listOf("IN", "PK"),
            "id" to listOf("ID"),
            "vi" to listOf("VN"),
            "fa" to listOf("IR"),
            "sv" to listOf("SE"),
            "uk" to listOf("UA")
        )

    /** [group]'s home countries; empty for English and for languages not in the table. */
    fun of(group: LanguageGroup): List<Region> =
        if (group.isEnglish) emptyList() else table[group.key].orEmpty().map(::Region)

    /** Every home country of [languages]'s non-English groups, in order, without repeats. */
    fun of(languages: ContentLanguages): List<Region> = languages.groups.flatMap { of(it) }.distinct()
}
