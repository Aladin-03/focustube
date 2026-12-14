package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.dao.SummaryDao
import dev.aladins.focustube.data.local.entity.VideoSummaryEntity
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.settings.KeyStatus
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.SummarySource
import dev.aladins.focustube.testing.FakeOpenAiApi
import dev.aladins.focustube.testing.FakeSettingsStore
import dev.aladins.focustube.testing.video
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** One OpenAI call, saved per video; a saved summary is read back; an old prompt version or age is ignored. */
class DefaultSummaryRepositoryTest {
    private var now = Instant.parse("2026-12-14T12:00:00Z")
    private val clock = object : Clock {
        override fun now() = now
    }
    private val dao =
        object : SummaryDao {
            val rows = mutableMapOf<String, VideoSummaryEntity>()

            override suspend fun get(videoId: String) = rows[videoId]

            override suspend fun upsert(row: VideoSummaryEntity) {
                rows[row.videoId] = row
            }

            override suspend fun deleteOlderThan(cutoff: Long): Int {
                val old = rows.values.filter { it.createdAt < cutoff }.map { it.videoId }
                old.forEach(rows::remove)
                return old.size
            }
        }
    private val json = Json { ignoreUnknownKeys = true }
    private val openAi =
        FakeOpenAiApi {
            """{"points":["Shows the G chord","Explains finger placement","Practice drill","A short song"],"level":"beginner"}"""
        }
    private val repository =
        DefaultSummaryRepository(
            dao,
            OpenAiDataSource(openAi, FakeSettingsStore("test-openai-key"), json, KeyStatus()),
            json,
            clock
        )

    @Test
    fun summarizeMakesOneCall_savesIt_andSavedReadsItBack() = runTest {
        val result = repository.summarize(video("v1"), "said", SummarySource.Captions)
        val summary = (result as AppResult.Success).value
        assertEquals(4, summary.points.size)
        assertEquals(Level.Beginner, summary.level)
        assertEquals(1, openAi.chatRequests.size)
        assertEquals("BEGINNER", dao.rows.getValue("v1").level)
        assertEquals("CAPTIONS", dao.rows.getValue("v1").source)

        assertEquals(summary, repository.saved("v1"))
        assertEquals(1, openAi.chatRequests.size)
    }

    @Test
    fun anUnusableAnswerIsABadResponse_andNothingIsSaved() = runTest {
        openAi.answer = { """{"points":["Only one"]}""" }
        val result = repository.summarize(video("v1"), "said", SummarySource.Description)
        assertEquals(AppResult.Failure(AppError.OpenAiBadResponse), result)
        assertNull(dao.get("v1"))
    }

    @Test
    fun anOldPromptVersionOrA30DayOldSummaryIsNotReused() = runTest {
        repository.summarize(video("v1"), "said", SummarySource.Captions)
        dao.rows["v1"] = dao.rows.getValue("v1").copy(promptVersion = 0)
        assertNull(repository.saved("v1"))

        repository.summarize(video("v1"), "said", SummarySource.Captions)
        now += 31.days
        assertNull(repository.saved("v1"))
        repository.removeStale()
        assertNull(dao.get("v1"))
    }
}
