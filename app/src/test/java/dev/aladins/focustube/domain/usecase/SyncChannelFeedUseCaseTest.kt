package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.testing.ChannelTestRig
import dev.aladins.focustube.testing.FakePersonaRepository
import dev.aladins.focustube.testing.FakeSettingsRepository
import dev.aladins.focustube.testing.FakeYouTubeApi
import dev.aladins.focustube.testing.persona
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Bringing a persona's feed up to date: back catalog, then scores; nothing twice. */
class SyncChannelFeedUseCaseTest {
    private val clock = object : Clock {
        override fun now() = Instant.parse("2026-11-29T12:00:00Z")
    }
    private val api = FakeYouTubeApi(clock = clock).apply {
        uploadsPerPage = 50
        uploadPages = 3
    }
    private val rig = ChannelTestRig(api = api, clock = clock)
    private val personas =
        FakePersonaRepository(
            listOf(persona(1, "Guitar", goal = "Learn with Fred"), persona(2, "General")),
            currentId = 1
        )
    private val settings = FakeSettingsRepository().apply { openAiKey.value = "test-openai-key" }
    private val sync = rig.sync(personas, settings)

    @Before
    fun setUp() = runTest {
        rig.repository.find(ChannelQuery.Handle("fred"))
        rig.repository.follow(1, "UC_fred")
        rig.repository.follow(2, "UC_fred")
    }

    @Test
    fun withoutAYouTubeKeyItSkipsQuietly_sendingAndCountingNothing() = runTest {
        settings.youTubeKey.value = null
        val units = api.unitsSpent
        assertEquals(AppResult.Success(Unit), sync(1))
        assertEquals(AppResult.Success(Unit), sync.runIfNeeded(1))
        assertEquals(units, api.unitsSpent)
        assertEquals(0, rig.openAi.scoringCalls)
        assertNull(sync.observe(1).first().error)
    }

    @Test
    fun goalPersonaGetsItsBackCatalogAndScores_thenRunningAgainCostsNothing() = runTest {
        val units = api.unitsSpent
        assertEquals(AppResult.Success(Unit), sync(1))
        assertEquals(units + 4, api.unitsSpent) // pages 2 and 3
        assertEquals(3, rig.openAi.scoringCalls)
        assertNull(sync.observe(1).first().step)

        sync(1)
        sync.runIfNeeded(1)
        sync(2) // goal-less: shares the back catalog, never scores
        assertEquals(units + 4, api.unitsSpent)
        assertEquals(3, rig.openAi.scoringCalls)
    }

    @Test
    fun withoutAKeyOnlyTheBackCatalogLoads() = runTest {
        settings.openAiKey.value = null
        sync(1)
        assertEquals(0, rig.openAi.scoringCalls)
        assertEquals(listOf<String>(), rig.repository.withoutBackCatalog(1))
    }

    @Test
    fun afterAnOpenAiErrorOpeningTheFeedDoesNotRetry_butRefreshDoes() = runTest {
        rig.openAi.rejectKey = true
        assertEquals(AppResult.Failure(AppError.OpenAiKeyRejected), sync(1))
        assertEquals(AppError.OpenAiKeyRejected, sync.observe(1).first().error)

        rig.openAi.rejectKey = false
        sync.runIfNeeded(1)
        assertEquals(0, rig.openAi.scoringCalls)

        assertEquals(AppResult.Success(Unit), sync(1))
        assertEquals(3, rig.openAi.scoringCalls)
        assertNull(sync.observe(1).first().error)
    }
}
