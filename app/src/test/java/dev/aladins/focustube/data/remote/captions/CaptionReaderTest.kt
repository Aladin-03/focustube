package dev.aladins.focustube.data.remote.captions

import dev.aladins.focustube.domain.model.BlockedReason
import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.CaptionTrack
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The caption route on saved sample answers: requests, track lists and every failure's [CaptionResult]. */
class CaptionReaderTest {
    private val server = MockWebServer()
    private val samples = CaptionSamples(server)

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private suspend fun CaptionReader.tracks(id: String = "vid1"): List<CaptionTrack> {
        val listing = listTracks(id)
        return (listing as? CaptionReader.Listing.Tracks)?.tracks ?: error("expected tracks, got $listing")
    }

    private suspend fun CaptionReader.failure(id: String = "vid1"): CaptionResult =
        (listTracks(id) as? CaptionReader.Listing.Failed)?.result ?: error("expected a failure")

    @Test
    fun manualAndAutoTracks_requestsFollowTheRoute() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_manual_and_auto.json"))
        val reader = samples.reader()

        val listing = reader.listTracks("vid1") as CaptionReader.Listing.Tracks

        assertTrue(listing.pageFetched)
        assertEquals(listOf("en" to false, "hi" to true), listing.tracks.map { it.languageCode to it.isAuto })
        assertTrue(listing.tracks.none { "fmt=srv3" in it.url })
        val page = server.takeRequest()
        assertEquals("GET", page.method)
        assertEquals("/watch", page.url.encodedPath)
        assertEquals("vid1", page.url.queryParameter("v"))
        assertEquals("en-US", page.headers["Accept-Language"])
        val player = server.takeRequest()
        assertEquals("POST", player.method)
        assertEquals("/youtubei/v1/player", player.url.encodedPath)
        assertEquals("test-innertube-key", player.url.queryParameter("key"))
        val body = Json.parseToJsonElement(player.body!!.utf8()).jsonObject
        val client = body.getValue("context").jsonObject.getValue("client").jsonObject
        assertEquals(CaptionClient.NAME, client.getValue("clientName").jsonPrimitive.content)
        assertEquals(CaptionClient.VERSION, client.getValue("clientVersion").jsonPrimitive.content)
        assertEquals("vid1", body.getValue("videoId").jsonPrimitive.content)
    }

    @Test
    fun readText_parsesTheTimedText_withoutSrv3() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_manual_and_auto.json"))
        server.enqueue(samples.ok("timedtext.xml"))
        val reader = samples.reader()
        val track = reader.tracks().first()

        val text = reader.readText(track) as CaptionReader.Text.Lines

        assertEquals(
            listOf(
                "Today we'll learn the G chord",
                "put your third finger on the low E string",
                "Tom & Jerry \"rock\""
            ),
            text.lines
        )
        server.takeRequest()
        server.takeRequest()
        val timed = server.takeRequest()
        assertEquals("/api/timedtext", timed.url.encodedPath)
        assertNull(timed.url.queryParameter("fmt"))
    }

    @Test
    fun autoOnly() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_auto_only.json"))

        val url = trackUrl(samples.text("player_auto_only.json"))
        assertEquals(listOf(CaptionTrack(url, "es", isAuto = true, isOriginalSpeech = true)), samples.reader().tracks())
    }

    @Test
    fun autoDubbedVideo_marksTheOriginalSpeechTrack_notTheFirstAutoTrack() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_dubbed.json"))

        val tracks = samples.reader().tracks()

        // The original audio (id ".4") lists track 3 first: the Hindi speech, not the Arabic or Hindi dub.
        assertEquals(listOf(false, false, false, true, false), tracks.map { it.isOriginalSpeech })
        assertTrue(tracks[3].url.endsWith("lang=hi"))
    }

    @Test
    fun writtenTracksFirstInTheOrder_theFirstAutoTrackThereIsTheSpeech() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_dubbed_written.json"))

        val tracks = samples.reader().tracks()

        assertEquals(listOf("es"), tracks.filter { it.isOriginalSpeech }.map { it.languageCode })
    }

    @Test
    fun noAudioTracks_theFirstAutoTrackIsTheSpeech() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_manual_and_auto.json"))

        assertEquals(listOf(false, true), samples.reader().tracks().map { it.isOriginalSpeech })
    }

    @Test
    fun noTracks_isAnEmptyList() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_no_tracks.json"))

        assertEquals(emptyList<CaptionTrack>(), samples.reader().tracks())
    }

    @Test
    fun ageRestricted_isNone() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_age_restricted.json"))

        assertEquals(CaptionResult.None, samples.reader().failure())
    }

    @Test
    fun botCheck_isBlockedForTheWholeRoute() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_bot_check.json"))

        val result = samples.reader().failure()

        assertEquals(CaptionResult.Blocked(BlockedReason.BotCheck), result)
        assertTrue(BlockedReason.BotCheck.wholeRoute)
    }

    @Test
    fun recaptchaPage_isBlocked() = runTest {
        server.enqueue(samples.ok("recaptcha_page.html"))

        assertEquals(CaptionResult.Blocked(BlockedReason.Recaptcha), samples.reader().failure())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun pageWithoutAKey_isUnreadable() = runTest {
        server.enqueue(samples.ok("watch_page_no_key.html"))

        assertEquals(CaptionResult.Blocked(BlockedReason.Unreadable), samples.reader().failure())
    }

    @Test
    fun consentPage_setsTheConsentCookie_andFetchesThePageAgain() = runTest {
        server.enqueue(samples.ok("consent_page.html"))
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_no_tracks.json"))

        assertEquals(emptyList<CaptionTrack>(), samples.reader().tracks())
        assertNull(server.takeRequest().headers["Cookie"])
        assertEquals("CONSENT=YES+cb.20261214-01-p0.en+FX+042", server.takeRequest().headers["Cookie"])
    }

    @Test
    fun consentPageTwice_isBlocked() = runTest {
        server.enqueue(samples.ok("consent_page.html"))
        server.enqueue(samples.ok("consent_page.html"))

        assertEquals(CaptionResult.Blocked(BlockedReason.Consent), samples.reader().failure())
    }

    @Test
    fun poTokenTrack_isBlocked_withoutARequest() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_po_token.json"))
        val reader = samples.reader()
        val track = reader.tracks().single()

        val text = reader.readText(track)

        assertEquals(CaptionReader.Text.Failed(CaptionResult.Blocked(BlockedReason.PoToken)), text)
        assertFalse(BlockedReason.PoToken.wholeRoute)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun trackOnAnotherHost_isNeverFetched() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_other_host.json"))
        val reader = samples.reader()

        val text = reader.readText(reader.tracks().single())

        assertEquals(CaptionReader.Text.Failed(CaptionResult.Blocked(BlockedReason.Unreadable)), text)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun emptyTimedText_isBlocked() = runTest {
        val reader = samples.reader()
        server.enqueue(samples.body(""))
        assertEquals(
            CaptionReader.Text.Failed(CaptionResult.Blocked(BlockedReason.EmptyBody)),
            reader.readText(track())
        )
        server.enqueue(samples.ok("timedtext_empty_transcript.xml"))
        assertEquals(
            CaptionReader.Text.Failed(CaptionResult.Blocked(BlockedReason.EmptyBody)),
            reader.readText(track())
        )
    }

    @Test
    fun timedTextThatIsNotXml_isUnreadable() = runTest {
        server.enqueue(samples.body("<html>Sorry</html>"))

        assertEquals(
            CaptionReader.Text.Failed(CaptionResult.Blocked(BlockedReason.Unreadable)),
            samples.reader().readText(track())
        )
    }

    @Test
    fun tooManyRequests_isRateLimited_onEveryStep() = runTest {
        server.enqueue(samples.body("", code = 429))
        assertEquals(CaptionResult.Blocked(BlockedReason.RateLimited), samples.reader().failure())

        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.body("", code = 429))
        assertEquals(CaptionResult.Blocked(BlockedReason.RateLimited), samples.reader().failure())

        server.enqueue(samples.body("", code = 429))
        assertEquals(
            CaptionReader.Text.Failed(CaptionResult.Blocked(BlockedReason.RateLimited)),
            samples.reader().readText(track())
        )
        assertTrue(BlockedReason.RateLimited.wholeRoute)
    }

    @Test
    fun serverError_isAnHttpError() = runTest {
        server.enqueue(samples.body("", code = 500))

        assertEquals(CaptionResult.Blocked(BlockedReason.HttpError), samples.reader().failure())
    }

    @Test
    fun playerAnswerThatIsNotJson_isUnreadable() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.body("<html>not json</html>"))

        assertEquals(CaptionResult.Blocked(BlockedReason.Unreadable), samples.reader().failure())
    }

    @Test
    fun timeout_isNetwork() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("late").headersDelay(2, TimeUnit.SECONDS).build())

        assertEquals(CaptionResult.Network, samples.reader(timeoutMs = 200).failure())
    }

    @Test
    fun cachedKey_skipsTheWatchPage_onTheNextRead() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_no_tracks.json"))
        server.enqueue(samples.ok("player_auto_only.json"))
        val reader = samples.reader(route = CaptionRoute.CachedKey)

        assertTrue((reader.listTracks("vid3") as CaptionReader.Listing.Tracks).pageFetched)
        val second = reader.listTracks("vid2") as CaptionReader.Listing.Tracks

        assertFalse(second.pageFetched)
        assertEquals(1, second.tracks.size)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun cachedKeyRefused_takesTheFullRouteAgain() = runTest {
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_no_tracks.json"))
        server.enqueue(samples.body("", code = 403))
        server.enqueue(samples.ok("watch_page.html"))
        server.enqueue(samples.ok("player_auto_only.json"))
        val reader = samples.reader(route = CaptionRoute.CachedKey)
        reader.listTracks("vid3")

        val second = reader.listTracks("vid2") as CaptionReader.Listing.Tracks

        assertTrue(second.pageFetched)
        assertEquals(5, server.requestCount)
    }

    @Test
    fun fullRoute_fetchesThePageEveryTime() = runTest {
        repeat(2) {
            server.enqueue(samples.ok("watch_page.html"))
            server.enqueue(samples.ok("player_no_tracks.json"))
        }
        val reader = samples.reader()

        reader.listTracks("vid3")
        assertTrue((reader.listTracks("vid3") as CaptionReader.Listing.Tracks).pageFetched)
        assertEquals(4, server.requestCount)
    }

    private fun track() = CaptionTrack(server.url("/api/timedtext?v=x&lang=en").toString(), "en", isAuto = false)

    private fun trackUrl(json: String): String =
        Regex("\"baseUrl\": \"([^\"]+)\"").find(json)!!.groupValues[1].replace("&fmt=srv3", "")
}
