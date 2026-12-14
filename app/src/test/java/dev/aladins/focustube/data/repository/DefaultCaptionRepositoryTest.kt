package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.entity.VideoCaptionEntity
import dev.aladins.focustube.data.remote.captions.CaptionDebugSwitch
import dev.aladins.focustube.data.remote.captions.CaptionSamples
import dev.aladins.focustube.domain.model.BlockedReason
import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.VideoCaptions
import dev.aladins.focustube.domain.usecase.PickCaptionTrackUseCase
import dev.aladins.focustube.domain.usecase.TrimCaptionsUseCase
import dev.aladins.focustube.testing.FakeCaptionDao
import dev.aladins.focustube.testing.video
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Cache first, what is saved, the rest rule, the debug switch, 4 reads at a time and the 30-day rule. */
class DefaultCaptionRepositoryTest {
    private val server = MockWebServer()
    private val samples = CaptionSamples(server)
    private val dao = FakeCaptionDao()
    private val debugSwitch = CaptionDebugSwitch()
    private var now = Instant.fromEpochMilliseconds(100.days.inWholeMilliseconds)
    private val clock = object : Clock {
        override fun now() = now
    }
    private val repository by lazy {
        DefaultCaptionRepository(
            samples.reader(),
            dao,
            PickCaptionTrackUseCase(),
            TrimCaptionsUseCase(),
            debugSwitch,
            clock
        )
    }

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun enqueueRead(player: String, text: String? = "timedtext.xml") {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok(player))
        if (text != null) server.enqueue(samples.ok(text))
    }

    @Test
    fun readsTrimsAndSaves_thenAnswersFromTheSavedCopy() = runTest {
        enqueueRead("player_manual_and_auto.json")

        val first = repository.captions(video("vid1")) as CaptionResult.Found

        // The spoken language is Hindi (the auto track), so the Hindi auto track is read.
        assertEquals(CaptionSource.Auto, first.captions.source)
        assertEquals("hi", first.captions.language)
        assertEquals("hi", first.captions.spokenLanguage)
        assertTrue(first.captions.text.startsWith("Today we'll learn"))
        assertEquals(
            VideoCaptionEntity("vid1", "AUTO", "hi", first.captions.text, now.toEpochMilliseconds()),
            dao.rows.value["vid1"]
        )

        assertEquals(first, repository.captions(video("vid1")))
        assertEquals(3, server.requestCount)
    }

    @Test
    fun noTracks_givesTheDescription_orNone_andIsSaved() = runTest {
        enqueueRead("player_no_tracks.json", text = null)
        enqueueRead("player_no_tracks.json", text = null)

        val described = repository.captions(video("vid3").copy(description = "0:00 Intro\nAll about chords"))
        val none = repository.captions(video("vid9").copy(description = " "))

        assertEquals(
            CaptionResult.Found(
                VideoCaptions("vid3", CaptionSource.Description, null, null, "0:00 Intro\nAll about chords")
            ),
            described
        )
        assertEquals(CaptionResult.None, none)
        assertEquals("NONE", dao.rows.value.getValue("vid9").source)
        assertEquals(CaptionResult.None, repository.captions(video("vid9")))
        assertEquals(4, server.requestCount)
    }

    @Test
    fun blockedAndNetwork_areNotSaved() = runTest {
        enqueueRead("player_po_token.json", text = null)

        assertEquals(CaptionResult.Blocked(BlockedReason.PoToken), repository.captions(video("vid4")))
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun aWholeRouteBlock_restsForAnHour_withoutRequests() = runTest {
        server.enqueue(samples.body("", code = 429))

        assertEquals(CaptionResult.Blocked(BlockedReason.RateLimited), repository.captions(video("a")))
        assertEquals(CaptionResult.Blocked(BlockedReason.Resting), repository.captions(video("b")))
        assertEquals(1, server.requestCount)

        now += 1.hours
        enqueueRead("player_auto_only.json")
        assertTrue(repository.captions(video("b")) is CaptionResult.Found)
    }

    @Test
    fun threeBlockedInARow_rest() = runTest {
        repeat(3) { enqueueRead("player_po_token.json", text = null) }

        repeat(3) { repository.captions(video("v$it")) }

        assertEquals(CaptionResult.Blocked(BlockedReason.Resting), repository.captions(video("v4")))
        assertEquals(6, server.requestCount)
    }

    @Test
    fun forcedOff_answersAtOnce_evenForSavedCaptions() = runTest {
        dao.upsert(VideoCaptionEntity("vid1", "MANUAL", "en", "text", now.toEpochMilliseconds()))
        debugSwitch.forceFail = true

        assertEquals(CaptionResult.Blocked(BlockedReason.ForcedOff), repository.captions(video("vid1")))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun savedCopyOlderThan30Days_isReadAgain_andRemoveStaleDropsIt() = runTest {
        val old = (now - 31.days).toEpochMilliseconds()
        dao.upsert(VideoCaptionEntity("old", "MANUAL", "en", "text", old))
        dao.upsert(VideoCaptionEntity("new", "MANUAL", "en", "text", (now - 29.days).toEpochMilliseconds()))
        enqueueRead("player_no_tracks.json", text = null)

        assertEquals(CaptionResult.None, repository.captions(video("old").copy(description = "")))
        dao.upsert(VideoCaptionEntity("old", "MANUAL", "en", "text", old))
        repository.removeStale()

        assertEquals(setOf("new"), dao.rows.value.keys)
    }

    @Test
    fun atMostFourReadsAtATime() = runBlocking {
        val running = AtomicInteger()
        val most = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val now = running.incrementAndGet()
                most.accumulateAndGet(now) { a, b -> maxOf(a, b) }
                Thread.sleep(SLOW_MS)
                running.decrementAndGet()
                return when (request.url.encodedPath) {
                    "/watch" -> samples.ok("watch_page.html")
                    else -> samples.ok("player_no_tracks.json")
                }
            }
        }

        (1..10).map { i ->
            async(Dispatchers.IO) { repository.captions(video("v$i").copy(description = "")) }
        }.awaitAll()

        assertEquals(4, most.get())
        assertEquals(20, server.requestCount)
    }

    private companion object {
        const val SLOW_MS = 100L
    }
}
