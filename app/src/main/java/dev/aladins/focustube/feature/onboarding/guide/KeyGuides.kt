package dev.aladins.focustube.feature.onboarding.guide

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.aladins.focustube.R
import dev.aladins.focustube.domain.model.ApiKey

/** One numbered step: one line of text, its picture, and optionally a web page it happens on. */
data class GuideStep(@StringRes val text: Int, @DrawableRes val picture: Int, val link: String? = null)

/** How to get one key (23): the steps as data, the main web page, and the cost note. */
data class KeyGuide(
    @StringRes val title: Int,
    @StringRes val openLabel: Int,
    val url: String,
    val steps: List<GuideStep>,
    @StringRes val cost: Int
)

/** Web pages the guides open (checked 4 Dec 2026). */
object GuideLinks {
    const val YOUTUBE_API = "https://console.cloud.google.com/apis/library/youtube.googleapis.com"
    const val OPENAI_KEYS = "https://platform.openai.com/api-keys"
    const val OPENAI_BILLING = "https://platform.openai.com/settings/organization/billing/overview"
}

/** The guide for [key]. */
fun keyGuide(key: ApiKey): KeyGuide = when (key) {
    ApiKey.YouTube -> KeyGuide(
        title = R.string.guide_youtube_title,
        openLabel = R.string.guide_youtube_open,
        url = GuideLinks.YOUTUBE_API,
        steps =
            listOf(
                GuideStep(R.string.guide_youtube_step_1, R.drawable.guide_youtube_1),
                GuideStep(R.string.guide_youtube_step_2, R.drawable.guide_youtube_2),
                GuideStep(R.string.guide_youtube_step_3, R.drawable.guide_youtube_3),
                GuideStep(R.string.guide_youtube_step_4, R.drawable.guide_youtube_4),
                GuideStep(R.string.guide_youtube_step_5, R.drawable.guide_youtube_5)
            ),
        cost = R.string.guide_youtube_cost
    )

    ApiKey.OpenAi -> KeyGuide(
        title = R.string.guide_openai_title,
        openLabel = R.string.guide_openai_open,
        url = GuideLinks.OPENAI_KEYS,
        steps =
            listOf(
                GuideStep(R.string.guide_openai_step_1, R.drawable.guide_openai_1, GuideLinks.OPENAI_BILLING),
                GuideStep(R.string.guide_openai_step_2, R.drawable.guide_openai_2),
                GuideStep(R.string.guide_openai_step_3, R.drawable.guide_openai_3, GuideLinks.OPENAI_KEYS),
                GuideStep(R.string.guide_openai_step_4, R.drawable.guide_openai_4)
            ),
        cost = R.string.guide_openai_cost
    )
}
