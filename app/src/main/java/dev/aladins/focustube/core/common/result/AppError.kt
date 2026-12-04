package dev.aladins.focustube.core.common.result

/** Every failure the UI needs to tell apart. Screens map each to plain text (core/ui/AppErrorText). */
sealed interface AppError {
    /** Offline, timeout or the connection dropped. */
    data object Network : AppError

    /** The daily limit of this user's YouTube key is used up (or would be by this request). */
    data object QuotaExceeded : AppError

    /** Too little of today's YouTube limit is left to start a big job (a For you Refresh needs about 410 units). */
    data object NotEnoughQuota : AppError

    /** No YouTube key saved in Settings. Raised before any request is sent, so nothing is counted. */
    data object NoYouTubeKey : AppError

    /** YouTube refused the key (invalid, deleted, API not enabled, or a restriction mismatch). */
    data object YouTubeKeyRejected : AppError

    /** No OpenAI key saved in Settings (goal sorting needs one). */
    data object NoOpenAiKey : AppError

    /** OpenAI refused the key (wrong, revoked, or not allowed to use the model). */
    data object OpenAiKeyRejected : AppError

    /** OpenAI is busy, or the account is out of credit (HTTP 429). */
    data object OpenAiBusy : AppError

    /** OpenAI's answer couldn't be read, even after one retry. */
    data object OpenAiBadResponse : AppError

    /** OpenAI's roadmap plan was readable but had too few usable stages (after one retry). */
    data object TooFewStages : AppError

    /** A search found nothing worth showing (after filtering). */
    data object NoResults : AppError

    /** The video or item no longer exists. */
    data object NotFound : AppError

    /** Any other HTTP error from YouTube or OpenAI. */
    data class Server(val code: Int) : AppError

    data object Unknown : AppError
}

/** Result of a call that can fail with an [AppError]. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>

    data class Failure(val error: AppError) : AppResult<Nothing>
}
