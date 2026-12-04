package dev.aladins.focustube.domain.model

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.ui.keyToFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which keys each tab misses, and which key an error points to. */
class ApiKeyTest {
    private val youTube = setOf(ApiKey.YouTube)
    private val both = setOf(ApiKey.YouTube, ApiKey.OpenAi)

    @Test
    fun missingKeysPerTabAndKeyCombination_youTubeFirst() {
        // Channels and Classic search need YouTube; Picks and AI search need both.
        for ((hasYouTube, hasOpenAi) in listOf(false to false, true to false, false to true, true to true)) {
            assertEquals(
                if (hasYouTube) emptyList() else listOf(ApiKey.YouTube),
                missingKeys(youTube, hasYouTube, hasOpenAi)
            )
            assertEquals(
                listOfNotNull(ApiKey.YouTube.takeIf { !hasYouTube }, ApiKey.OpenAi.takeIf { !hasOpenAi }),
                missingKeys(both, hasYouTube, hasOpenAi)
            )
        }
        // Library and the player need neither.
        assertEquals(emptyList<ApiKey>(), missingKeys(emptySet(), hasYouTube = false, hasOpenAi = false))
    }

    @Test
    fun keyErrorsPointToTheirKey_othersToNone() {
        assertEquals(ApiKey.YouTube, AppError.NoYouTubeKey.keyToFix())
        assertEquals(ApiKey.YouTube, AppError.YouTubeKeyRejected.keyToFix())
        assertEquals(ApiKey.OpenAi, AppError.NoOpenAiKey.keyToFix())
        assertEquals(ApiKey.OpenAi, AppError.OpenAiKeyRejected.keyToFix())
        assertNull(AppError.Network.keyToFix())
        assertNull(AppError.QuotaExceeded.keyToFix())
    }
}
