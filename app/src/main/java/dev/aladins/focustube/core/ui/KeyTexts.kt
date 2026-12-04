package dev.aladins.focustube.core.ui

import androidx.annotation.StringRes
import dev.aladins.focustube.R
import dev.aladins.focustube.domain.model.ApiKey

/** The texts that differ between the two keys; every key screen reads them from here. */
data class KeyTexts(
    @StringRes val name: Int,
    @StringRes val explainer: Int,
    @StringRes val test: Int,
    @StringRes val failed: Int
)

/** [KeyTexts] for [key]. */
fun keyTexts(key: ApiKey): KeyTexts = when (key) {
    ApiKey.YouTube -> KeyTexts(
        name = R.string.key_youtube,
        explainer = R.string.key_youtube_explainer,
        test = R.string.key_test_youtube,
        failed = R.string.key_youtube_failed
    )

    ApiKey.OpenAi -> KeyTexts(
        name = R.string.key_openai,
        explainer = R.string.key_openai_explainer,
        test = R.string.key_test_openai,
        failed = R.string.key_openai_failed
    )
}
