package dev.aladins.focustube.feature.onboarding.guide

import androidx.annotation.StringRes
import dev.aladins.focustube.R
import dev.aladins.focustube.domain.model.ApiKey

/** One numbered step: its text, and optionally the web page it happens on. */
data class GuideStep(@StringRes val text: Int, val link: String? = null)

/** How to get one key (23): the steps as data, the main web page, and the cost note. */
data class KeyGuide(
    @StringRes val title: Int,
    @StringRes val openLabel: Int,
    val url: String,
    val steps: List<GuideStep>,
    @StringRes val cost: Int
)

/** Web pages the guides open (checked 5 Dec 2026). */
object GuideLinks {
    const val GOOGLE_CLOUD_NEW_PROJECT = "https://console.cloud.google.com/projectcreate"
    const val YOUTUBE_CREDENTIALS = "https://console.cloud.google.com/apis/credentials"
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
                GuideStep(R.string.guide_youtube_step_1, GuideLinks.GOOGLE_CLOUD_NEW_PROJECT),
                GuideStep(R.string.guide_youtube_step_2, GuideLinks.YOUTUBE_API),
                GuideStep(R.string.guide_youtube_step_3, GuideLinks.YOUTUBE_CREDENTIALS),
                GuideStep(R.string.guide_youtube_step_4),
                GuideStep(R.string.guide_youtube_step_5)
            ),
        cost = R.string.guide_youtube_cost
    )

    ApiKey.OpenAi -> KeyGuide(
        title = R.string.guide_openai_title,
        openLabel = R.string.guide_openai_open,
        url = GuideLinks.OPENAI_KEYS,
        steps =
            listOf(
                GuideStep(R.string.guide_openai_step_1),
                GuideStep(R.string.guide_openai_step_2, GuideLinks.OPENAI_BILLING),
                GuideStep(R.string.guide_openai_step_3, GuideLinks.OPENAI_KEYS),
                GuideStep(R.string.guide_openai_step_4)
            ),
        cost = R.string.guide_openai_cost
    )
}
