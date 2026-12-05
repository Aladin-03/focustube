package dev.aladins.focustube.data.remote.youtube

/**
 * The `reason` values in YouTube's error bodies that FocusTube acts on, shared by the quota counter
 * and the error mapping so both agree on what a key refusal is.
 */
object YouTubeErrorReasons {
    /** Today's limit is used up. */
    val QUOTA = setOf("quotaExceeded", "dailyLimitExceeded")

    /** The key itself was refused: wrong, the API not enabled for it, or blocked by its restrictions. */
    val KEY =
        setOf(
            "keyInvalid",
            "API_KEY_INVALID",
            "accessNotConfigured",
            "SERVICE_DISABLED",
            "API_KEY_SERVICE_BLOCKED",
            "API_KEY_HTTP_REFERRER_BLOCKED",
            "API_KEY_ANDROID_APP_BLOCKED",
            "ipRefererBlocked"
        )

    /**
     * True when YouTube turned the request away because of the key: a 400 or 403 with a [KEY]
     * reason, or a 400 whose message is about the API key. YouTube charges no units for these.
     */
    fun isKeyRefusal(code: Int, reasons: Collection<String>, message: String): Boolean = (code == 400 || code == 403) &&
        (reasons.any { it in KEY } || (code == 400 && message.contains("API key", ignoreCase = true)))
}
