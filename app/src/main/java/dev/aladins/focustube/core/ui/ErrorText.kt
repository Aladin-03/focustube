package dev.aladins.focustube.core.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons

/** What to show for an [AppError]: an icon, a title and what to do. */
data class ErrorText(val title: String, val message: String, @DrawableRes val icon: Int)

/** The resources behind an [ErrorText]: one mapping for every screen (and testable without a UI). */
data class ErrorTextRes(@StringRes val title: Int, @StringRes val message: Int, @DrawableRes val icon: Int)

/** Plain-language text for every [AppError] (copy style: what happened and what to do). */
@Composable
fun errorText(error: AppError): ErrorText =
    errorTextRes(error).let { ErrorText(stringResource(it.title), stringResource(it.message), it.icon) }

/** Which title, message and icon each [AppError] shows. Every screen goes through [errorText]. */
fun errorTextRes(error: AppError): ErrorTextRes = when (error) {
    AppError.Network -> ErrorTextRes(
        R.string.error_offline_title,
        R.string.error_offline_message,
        FocusTubeIcons.Offline
    )

    AppError.QuotaExceeded -> ErrorTextRes(R.string.limit_title, R.string.limit_message, FocusTubeIcons.Clock)

    AppError.NotEnoughQuota -> ErrorTextRes(
        R.string.error_not_enough_quota_title,
        R.string.error_not_enough_quota_message,
        FocusTubeIcons.Clock
    )

    AppError.MissingYouTubeKey -> ErrorTextRes(
        R.string.error_key_missing_title,
        R.string.error_key_missing_message,
        FocusTubeIcons.Info
    )

    AppError.KeyRejected -> ErrorTextRes(
        R.string.error_key_rejected_title,
        R.string.error_key_rejected_message,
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

    AppError.OpenAiBusy -> ErrorTextRes(
        R.string.error_openai_busy_title,
        R.string.error_openai_busy_message,
        FocusTubeIcons.Clock
    )

    AppError.OpenAiBadResponse -> ErrorTextRes(
        R.string.error_openai_bad_response_title,
        R.string.error_openai_bad_response_message,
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
