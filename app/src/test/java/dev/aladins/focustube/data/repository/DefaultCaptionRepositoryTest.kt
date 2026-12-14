package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.entity.VideoCaptionEntity
import dev.aladins.focustube.data.remote.captions.CaptionBudget
import dev.aladins.focustube.data.remote.captions.CaptionDebugSwitch
import dev.aladins.focustube.data.remote.captions.CaptionSamples
import dev.aladins.focustube.domain.model.BlockedReason
import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.VideoCaptions
import dev.aladins.focustube.domain.usecase.ParseChaptersUseCase
import dev.aladins.focustube.domain.usecase.PickCaptionTrackUseCase
import dev.aladins.focustube.domain.usecase.TrimCaptionsUseCase
import dev.aladins.focustube.testing.FakeCaptionBlockStore
import dev.aladins.focustube.testing.FakeCaptionDao
import dev.aladins.focustube.testing.video
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Cache first, what is saved, the caption budget and blocks, the debug switch, 2 downloads at a time and the 30-day rule. */
class DefaultCaptionRepositoryTest {
    private val server = MockWebServer()
    private val samples = CaptionSamples(server)
    private val dao = FakeCaptionDao()
    private val debugSwitch = CaptionDebugSwitch()
    private var now = Instant.fromEpochMilliseconds(100.days.inWholeMilliseconds)
    private val clock = object : Clock {
        override fun now() = now
    }
    private val budget = CaptionBudget(clock, debugSwitch, FakeCaptionBlockStore())
    private val repository by lazy {
        DefaultCaptionRepository(
            samples.reader(),
            dao,
            PickCaptionTrackUseCase(),
            TrimCaptionsUseCase(ParseChaptersUseCase()),
            budget,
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
    fun readsTrimsAndSaves_thenAnswersFromTheSavedCopy_withoutADownload() = runTest {
        enqueueRead("player_manual_and_auto.json")
        val first = repository.read(listOf(video("vid1")), downloads = 1)
        val captions = first.captions.getValue("vid1")

        // The spoken language is Hindi (the auto track), so the Hindi auto track is read.
        assertEquals(CaptionSource.Auto, captions.source)
        assertEquals("hi", captions.language)
        assertEquals("hi", captions.spokenLanguage)
        assertTrue(captions.text.startsWith("Today we'll learn"))
        assertEquals(1, first.downloads)
        assertFalse(first.paused)
        assertEquals(
            VideoCaptionEntity("vid1", "AUTO", "hi", captions.text, now.toEpochMilliseconds()),
            dao.rows.value["vid1"]
        )

        val again = repository.read(listOf(video("vid1")), downloads = 1)
        assertEquals(captions, again.captions.getValue("vid1"))
        assertEquals(0, again.downloads)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun noTracks_givesTheDescription_orNothing_andIsSaved() = runTest {
        enqueueRead("player_no_tracks.json", text = null)
        enqueueRead("player_no_tracks.json", text = null)

        val described = repository.read(listOf(video("vid3").copy(description = "All about chords")), downloads = 1)
        val none = repository.read(listOf(video("vid9").copy(description = " ")), downloads = 1)

        assertEquals(
            VideoCaptions("vid3", CaptionSource.Description, null, null, "All about chords"),
            described.captions["vid3"]
        )
        assertTrue(none.captions.isEmpty())
        assertEquals("NONE", dao.rows.value.getValue("vid9").source)
        assertEquals(0, repository.read(listOf(video("vid9")), downloads = 1).downloads)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun onlyTheFirstVideosAreDownloaded_savedOnesAfterThemStillCount_andDontUseTheBudget() = runTest {
        dao.upsert(VideoCaptionEntity("saved", "MANUAL", "en", "saved text", now.toEpochMilliseconds()))
        enqueueRead("player_auto_only.json")

        val reading = repository.read(listOf(video("a"), video("b"), video("saved")), downloads = 1)

        assertEquals(setOf("a", "saved"), reading.captions.keys)
        assertEquals(1, reading.downloads)
        assertFalse(reading.paused)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun aPoTokenTrack_isBlockedForThatVideoOnly_andNotSaved() = runTest {
        enqueueRead("player_po_token.json", text = null)

        val reading = repository.read(listOf(video("vid4")), downloads = 1)

        assertTrue(reading.captions.isEmpty())
        assertFalse(reading.paused)
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun a429_pausesCaptions_untilA30MinuteProbeWorks() = runTest {
        server.enqueue(samples.body("", code = 429))

        val blocked = repository.read(listOf(video("a")), downloads = 1)
        assertTrue(blocked.paused)
        assertTrue(blocked.captions.isEmpty())
        assertEquals(1, server.requestCount)

        now += 29.minutes
        assertTrue(repository.read(listOf(video("b")), downloads = 1).paused)
        assertEquals(1, server.requestCount)

        now += 2.minutes
        enqueueRead("player_auto_only.json")
        val probed = repository.read(listOf(video("b")), downloads = 1)
        assertEquals(setOf("b"), probed.captions.keys)
        assertFalse(probed.paused)
        assertFalse(budget.isBlocked)
    }

    @Test
    fun threeBlockedInARow_pauseCaptions() = runTest {
        repeat(3) { enqueueRead("player_po_token.json", text = null) }

        val readings = (1..3).map { repository.read(listOf(video("v$it")), downloads = 1) }

        assertFalse(readings[1].paused)
        assertTrue(readings[2].paused)
        assertTrue(budget.isBlocked)
        assertTrue(repository.read(listOf(video("v4")), downloads = 1).paused)
        assertEquals(6, server.requestCount)
    }

    @Test
    fun forcedOff_readsNothing_evenSavedCaptions_andIsPaused() = runTest {
        dao.upsert(VideoCaptionEntity("vid1", "MANUAL", "en", "text", now.toEpochMilliseconds()))
        debugSwitch.forceFail = true

        val reading = repository.read(listOf(video("vid1")), downloads = 1)

        assertTrue(reading.captions.isEmpty())
        assertTrue(reading.paused)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun savedCopyOlderThan30Days_isReadAgain_andRemoveStaleDropsIt() = runTest {
        val old = (now - 31.days).toEpochMilliseconds()
        dao.upsert(VideoCaptionEntity("old", "MANUAL", "en", "text", old))
        dao.upsert(VideoCaptionEntity("new", "MANUAL", "en", "text", (now - 29.days).toEpochMilliseconds()))
        enqueueRead("player_no_tracks.json", text = null)

        assertEquals(1, repository.read(listOf(video("old").copy(description = "")), downloads = 1).downloads)
        dao.upsert(VideoCaptionEntity("old", "MANUAL", "en", "text", old))
        repository.removeStale()

        assertEquals(setOf("new"), dao.rows.value.keys)
    }

    @Test
    fun atMostTwoDownloadsAtATime() = runBlocking {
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

        withContext(Dispatchers.IO) {
            repository.read((1..6).map { video("v$it").copy(description = "") }, downloads = 6)
        }

        assertEquals(2, most.get())
        assertEquals(12, server.requestCount)
    }

    private companion object {
        const val SLOW_MS = 100L
    }
}
