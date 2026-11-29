package dev.aladins.focustube.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.aladins.focustube.R
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons

/** What to show for an [AppError]: an icon, a title and what to do. */
data class ErrorText(val title: String, val message: String, @DrawableRes val icon: Int)

/** Plain-language text for every [AppError] (copy style: what happened and what to do). */
@Composable
fun errorText(error: AppError): ErrorText = when (error) {
    AppError.Network -> ErrorText(
        stringResource(R.string.error_offline_title),
        stringResource(R.string.error_offline_message),
        FocusTubeIcons.Offline
    )

    AppError.QuotaExceeded -> ErrorText(
        stringResource(R.string.limit_title),
        stringResource(R.string.limit_message),
        FocusTubeIcons.Clock
    )

    AppError.NotEnoughQuota -> ErrorText(
        stringResource(R.string.error_not_enough_quota_title),
        stringResource(R.string.error_not_enough_quota_message),
        FocusTubeIcons.Clock
    )

    AppError.MissingYouTubeKey ->
        ErrorText(
            stringResource(R.string.error_key_missing_title),
            stringResource(R.string.error_key_missing_message),
            FocusTubeIcons.Info
        )

    AppError.KeyRejected ->
        ErrorText(
            stringResource(R.string.error_key_rejected_title),
            stringResource(R.string.error_key_rejected_message),
            FocusTubeIcons.Info
        )

    AppError.NoOpenAiKey ->
        ErrorText(
            stringResource(R.string.error_no_openai_key_title),
            stringResource(R.string.error_no_openai_key_message),
            FocusTubeIcons.Info
        )

    AppError.OpenAiKeyRejected ->
        ErrorText(
            stringResource(R.string.error_openai_key_rejected_title),
            stringResource(R.string.error_openai_key_rejected_message),
            FocusTubeIcons.Info
        )

    AppError.OpenAiBusy ->
        ErrorText(
            stringResource(R.string.error_openai_busy_title),
            stringResource(R.string.error_openai_busy_message),
            FocusTubeIcons.Clock
        )

    AppError.OpenAiBadResponse ->
        ErrorText(
            stringResource(R.string.error_openai_bad_response_title),
            stringResource(R.string.error_openai_bad_response_message),
            FocusTubeIcons.Info
        )

    AppError.NoResults -> ErrorText(
        stringResource(R.string.error_no_results_title),
        stringResource(R.string.error_no_results_message),
        FocusTubeIcons.Search
    )

    AppError.NotFound -> ErrorText(
        stringResource(R.string.error_not_found_title),
        stringResource(R.string.error_not_found_message),
        FocusTubeIcons.Info
    )

    is AppError.Server -> ErrorText(
        stringResource(R.string.error_server_title),
        stringResource(R.string.error_server_message),
        FocusTubeIcons.Info
    )

    AppError.Unknown -> ErrorText(
        stringResource(R.string.error_unknown_title),
        stringResource(R.string.error_unknown_message),
        FocusTubeIcons.Info
    )
}
