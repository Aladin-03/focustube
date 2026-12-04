package dev.aladins.focustube.domain.model

import dev.aladins.focustube.core.common.result.AppError

/** The two keys each user brings: YouTube (videos, channels, search) and OpenAI (picks, roadmaps, AI search). */
enum class ApiKey {
    YouTube,
    OpenAi
}

/** Where the key in use comes from. Only a debug build can have [Developer]. */
enum class KeySource {
    None,
    Saved,
    Developer
}

/** What a key screen shows for one key: where it comes from and its last check. */
data class KeyState(val source: KeySource = KeySource.None, val check: KeyCheck = KeyCheck.NotTested) {
    val hasKey: Boolean get() = source != KeySource.None
}

/** The result of the last test of a key, or of a call that YouTube or OpenAI refused. */
sealed interface KeyCheck {
    data object NotTested : KeyCheck

    data object Checking : KeyCheck

    data object Works : KeyCheck

    data class Failed(val error: AppError) : KeyCheck
}

/** Which of [needed] can't be used, YouTube first (that's the one the missing-key screen offers first). */
fun missingKeys(needed: Set<ApiKey>, hasYouTube: Boolean, hasOpenAi: Boolean): List<ApiKey> = buildList {
    if (ApiKey.YouTube in needed && !hasYouTube) add(ApiKey.YouTube)
    if (ApiKey.OpenAi in needed && !hasOpenAi) add(ApiKey.OpenAi)
}
