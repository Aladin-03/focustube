package dev.aladins.focustube.core.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons

/**
 * What to show for an [AppError]: an icon, a title and what to do. [line] is the one-line form for
 * places where title and message share a line (InfoBox, snackbar, the Settings key test).
 */
data class ErrorText(val title: String, val message: String, @DrawableRes val icon: Int, val line: String)

/**
 * The resources behind an [ErrorText]: one mapping for every screen (and testable without a UI).
 * [line] is set only when "Title. Message" would repeat itself; it then replaces that one-line form.
 */
data class ErrorTextRes(
    @StringRes val title: Int,
    @StringRes val message: Int,
    @DrawableRes val icon: Int,
    @StringRes val line: Int? = null
)

/** Plain-language text for every [AppError] (copy style: what happened and what to do). */
@Composable
fun errorText(error: AppError): ErrorText = errorTextRes(error).let { res ->
    val title = stringResource(res.title)
    val message = stringResource(res.message)
    ErrorText(title, message, res.icon, res.line?.let { stringResource(it) } ?: oneLine(title, message))
}

/** "Title. Message", without a double full stop when the title already ends with one. */
fun oneLine(title: String, message: String): String = "${title.trimEnd().removeSuffix(".")}. $message"

/** Which title, message and icon each [AppError] shows. Every screen goes through [errorText]. */
fun errorTextRes(error: AppError): ErrorTextRes = when (error) {
    AppError.Network -> ErrorTextRes(
        R.string.error_offline_title,
        R.string.error_offline_message,
        FocusTubeIcons.Offline
    )

    AppError.QuotaExceeded -> ErrorTextRes(R.string.limit_title, R.string.limit_message, FocusTubeIcons.Clock)

    // One line: the message alone ("Not enough left today. Not enough of today's..." repeated itself).
    AppError.NotEnoughQuota -> ErrorTextRes(
        R.string.error_not_enough_quota_title,
        R.string.error_not_enough_quota_message,
        FocusTubeIcons.Clock,
        line = R.string.error_not_enough_quota_message
    )

    AppError.NoYouTubeKey -> ErrorTextRes(
        R.string.error_no_youtube_key_title,
        R.string.error_no_youtube_key_message,
        FocusTubeIcons.Info
    )

    AppError.YouTubeKeyRejected -> ErrorTextRes(
        R.string.error_youtube_key_rejected_title,
        R.string.error_youtube_key_rejected_message,
        FocusTubeIcons.Info
    )

    AppError.NoOpenAiKey -> ErrorTextRes(
        R.string.error_no_openai_key_title,
        R.string.error_no_openai_key_message,
        FocusTubeIcons.Info
    )

    AppError.OpenAiKeyRejected -> ErrorTextRes(
        R.string.error_openai_key_rejected_title,
        R.string.error_openai_key_rejected_message,
        FocusTubeIcons.Info
    )

    // One line: the message alone (it already starts with "OpenAI is busy").
    AppError.OpenAiBusy -> ErrorTextRes(
        R.string.error_openai_busy_title,
        R.string.error_openai_busy_message,
        FocusTubeIcons.Clock,
        line = R.string.error_openai_busy_message
    )

    AppError.OpenAiBadResponse -> ErrorTextRes(
        R.string.error_openai_bad_response_title,
        R.string.error_openai_bad_response_message,
        FocusTubeIcons.Info
    )

    AppError.TooFewStages -> ErrorTextRes(
        R.string.error_too_few_stages_title,
        R.string.error_too_few_stages_message,
        FocusTubeIcons.Info
    )

    AppError.NoResults -> ErrorTextRes(
        R.string.error_no_results_title,
        R.string.error_no_results_message,
        FocusTubeIcons.Search
    )

    AppError.NotFound -> ErrorTextRes(
        R.string.error_not_found_title,
        R.string.error_not_found_message,
        FocusTubeIcons.Info
    )

    is AppError.Server -> ErrorTextRes(R.string.error_server_title, R.string.error_server_message, FocusTubeIcons.Info)

    AppError.Unknown -> ErrorTextRes(R.string.error_unknown_title, R.string.error_unknown_message, FocusTubeIcons.Info)
}
