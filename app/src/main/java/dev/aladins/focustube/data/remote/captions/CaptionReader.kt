package dev.aladins.focustube.data.remote.captions

import dev.aladins.focustube.data.remote.captions.dto.AudioTrackDto
import dev.aladins.focustube.data.remote.captions.dto.PlayerResponseDto
import dev.aladins.focustube.domain.model.BlockedReason
import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.CaptionTrack
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * Reads caption tracks over YouTube's public web route (ARCHITECTURE "Caption reader"; the steps
 * are in [CaptionClient]). Its own client: no YouTube key, no quota, so it costs no units. Our own
 * code; the youtube-transcript-api library (MIT) was read for the route only.
 *
 * [listTracks] gives a video's tracks, [readText] one track's lines; each failure maps to a
 * [CaptionResult]. The Innertube key and cookies are kept in memory while the app runs ([route]
 * [CaptionRoute.CachedKey]); a refused key falls back to the full route once.
 */
class CaptionReader(
    private val client: OkHttpClient,
    private val cookies: MemoryCookieJar,
    private val json: Json,
    private val base: HttpUrl
) {
    /** What [listTracks] found: the tracks (empty: none), or why it couldn't tell. */
    sealed interface Listing {
        /** [pageFetched]: this read fetched the watch page (always on [CaptionRoute.Full]). */
        data class Tracks(val tracks: List<CaptionTrack>, val pageFetched: Boolean) : Listing

        data class Failed(val result: CaptionResult) : Listing
    }

    /** What [readText] got: the track's lines, or why not. */
    sealed interface Text {
        data class Lines(val lines: List<String>) : Text

        data class Failed(val result: CaptionResult) : Text
    }

    @Volatile
    var route: CaptionRoute = DEFAULT_ROUTE

    @Volatile
    private var cachedKey: String? = null

    /** Forgets the kept Innertube key and cookies (debug walks start each run fresh). */
    fun reset() {
        cachedKey = null
        cookies.clear()
    }

    suspend fun listTracks(videoId: String): Listing = withContext(Dispatchers.IO) {
        try {
            list(videoId)
        } catch (_: IOException) {
            Listing.Failed(CaptionResult.Network)
        }
    }

    suspend fun readText(track: CaptionTrack): Text = withContext(Dispatchers.IO) {
        try {
            text(track)
        } catch (_: IOException) {
            Text.Failed(CaptionResult.Network)
        }
    }

    private fun list(videoId: String): Listing {
        val kept = cachedKey.takeIf { route == CaptionRoute.CachedKey }
        if (kept != null) {
            when (val answer = player(videoId, kept)) {
                // The kept key was refused: forget it and take the full route.
                Player.Refused -> cachedKey = null

                is Player.Answer -> return tracksOf(answer.dto, pageFetched = false)

                is Player.Failed -> return Listing.Failed(answer.result)
            }
        }
        val key =
            when (val page = innertubeKey(videoId)) {
                is Page.Failed -> return Listing.Failed(page.result)
                is Page.Key -> page.key
            }
        cachedKey = key
        return when (val answer = player(videoId, key)) {
            is Player.Answer -> tracksOf(answer.dto, pageFetched = true)
            is Player.Failed -> Listing.Failed(answer.result)
            Player.Refused -> Listing.Failed(CaptionResult.Blocked(BlockedReason.HttpError))
        }
    }

    private sealed interface Page {
        data class Key(val key: String) : Page

        data class Failed(val result: CaptionResult) : Page
    }

    /** Step 1: the watch page (once more with the consent cookie if YouTube asks), for its Innertube key. */
    private fun innertubeKey(videoId: String): Page {
        var html =
            when (val page = watchPage(videoId)) {
                is Fetched.Body -> page.body
                is Fetched.Failed -> return Page.Failed(page.result)
            }
        if (CONSENT_FORM in html) {
            val v = CONSENT_VALUE.find(html)?.groupValues?.get(1)
                ?: return Page.Failed(CaptionResult.Blocked(BlockedReason.Consent))
            cookies.add(
                Cookie.Builder().domain(
                    base.host.removePrefix("www.")
                ).path("/").name("CONSENT").value("YES+$v").build()
            )
            html =
                when (val page = watchPage(videoId)) {
                    is Fetched.Body -> page.body
                    is Fetched.Failed -> return Page.Failed(page.result)
                }
            if (CONSENT_FORM in html) return Page.Failed(CaptionResult.Blocked(BlockedReason.Consent))
        }
        INNERTUBE_KEY.find(html)?.let { return Page.Key(it.groupValues[1]) }
        val reason = if (RECAPTCHA in html) BlockedReason.Recaptcha else BlockedReason.Unreadable
        return Page.Failed(CaptionResult.Blocked(reason))
    }

    private fun watchPage(videoId: String): Fetched {
        val url = base.newBuilder().addPathSegments(CaptionClient.WATCH_PATH).addQueryParameter("v", videoId).build()
        return fetch(request(url).get().build())
    }

    private sealed interface Player {
        data class Answer(val dto: PlayerResponseDto) : Player

        /** 400 / 401 / 403: the key wasn't accepted. */
        data object Refused : Player

        data class Failed(val result: CaptionResult) : Player
    }

    /** Step 2: the Innertube player with the Android client context. */
    private fun player(videoId: String, key: String): Player {
        val url = base.newBuilder().addPathSegments(CaptionClient.PLAYER_PATH).addQueryParameter("key", key).build()
        val body =
            buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", CaptionClient.NAME)
                        put("clientVersion", CaptionClient.VERSION)
                    }
                }
                put("videoId", videoId)
            }.toString().toRequestBody(JSON_TYPE)
        client.newCall(request(url).post(body).build()).execute().use { response ->
            if (response.code in REFUSED) return Player.Refused
            failure(response)?.let { return Player.Failed(it) }
            return try {
                Player.Answer(json.decodeFromString(PlayerResponseDto.serializer(), response.body.string()))
            } catch (_: SerializationException) {
                Player.Failed(CaptionResult.Blocked(BlockedReason.Unreadable))
            } catch (_: IllegalArgumentException) {
                Player.Failed(CaptionResult.Blocked(BlockedReason.Unreadable))
            }
        }
    }

    private fun tracksOf(dto: PlayerResponseDto, pageFetched: Boolean): Listing {
        val status = dto.playabilityStatus
        if (status?.status != null && status.status != PLAYABLE) {
            return if (status.status == LOGIN_REQUIRED && status.reason?.contains(BOT_CHECK) == true) {
                Listing.Failed(CaptionResult.Blocked(BlockedReason.BotCheck))
            } else {
                // Age-restricted, unavailable, private or not playable here: no captions for this video.
                Listing.Failed(CaptionResult.None)
            }
        }
        val renderer = dto.captions?.playerCaptionsTracklistRenderer
        val raw = renderer?.captionTracks.orEmpty()
        val original = originalSpeechIndex(raw.map { it.kind == AUTO_KIND }, renderer?.audioTracks.orEmpty())
        val tracks =
            raw.mapIndexedNotNull { i, track ->
                val url = track.baseUrl?.replace(CaptionClient.SRV3_PARAM, "") ?: return@mapIndexedNotNull null
                val language = track.languageCode?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                CaptionTrack(url, language, isAuto = track.kind == AUTO_KIND, isOriginalSpeech = i == original)
            }
        return Listing.Tracks(tracks, pageFetched)
    }

    /**
     * Which auto track transcribes the original audio: the first auto track in the original audio
     * track's caption order (the track whose id ends in ".4", else the first audio track); without
     * audio tracks, the first auto track. Null when there is no auto track.
     */
    private fun originalSpeechIndex(isAuto: List<Boolean>, audio: List<AudioTrackDto>): Int? {
        val order =
            (
                audio.firstOrNull { it.audioTrackId?.endsWith(CaptionClient.ORIGINAL_AUDIO_SUFFIX) == true }
                    ?: audio.firstOrNull()
                )
                ?.captionTrackIndices.orEmpty()
        return order.firstOrNull { isAuto.getOrNull(it) == true } ?: isAuto.indexOf(true).takeIf { it >= 0 }
    }

    /** Step 3: the track's timed text. */
    private fun text(track: CaptionTrack): Text {
        if (CaptionClient.PO_TOKEN_MARK in track.url) return Text.Failed(CaptionResult.Blocked(BlockedReason.PoToken))
        // Only ever sent to YouTube's own host, with its cookies.
        val url = track.url.toHttpUrlOrNull()?.takeIf { it.host == base.host }
            ?: return Text.Failed(CaptionResult.Blocked(BlockedReason.Unreadable))
        val body =
            when (val fetched = fetch(request(url).get().build())) {
                is Fetched.Body -> fetched.body
                is Fetched.Failed -> return Text.Failed(fetched.result)
            }
        if (body.isBlank()) return Text.Failed(CaptionResult.Blocked(BlockedReason.EmptyBody))
        val lines = CaptionXml.parse(body) ?: return Text.Failed(CaptionResult.Blocked(BlockedReason.Unreadable))
        return if (lines.isEmpty()) Text.Failed(CaptionResult.Blocked(BlockedReason.EmptyBody)) else Text.Lines(lines)
    }

    private sealed interface Fetched {
        data class Body(val body: String) : Fetched

        data class Failed(val result: CaptionResult) : Fetched
    }

    private fun fetch(request: Request): Fetched = client.newCall(request).execute().use { response ->
        failure(response)?.let { Fetched.Failed(it) } ?: Fetched.Body(response.body.string())
    }

    private fun failure(response: Response): CaptionResult? = when {
        response.code == TOO_MANY_REQUESTS -> CaptionResult.Blocked(BlockedReason.RateLimited)
        !response.isSuccessful -> CaptionResult.Blocked(BlockedReason.HttpError)
        else -> null
    }

    private fun request(url: HttpUrl) =
        Request.Builder().url(url).header("Accept-Language", CaptionClient.ACCEPT_LANGUAGE)

    companion object {
        /** The route the app uses (decided by the stop 1 walk). */
        val DEFAULT_ROUTE = CaptionRoute.CachedKey

        private const val TOO_MANY_REQUESTS = 429
        private val REFUSED = setOf(400, 401, 403)
        private const val PLAYABLE = "OK"
        private const val LOGIN_REQUIRED = "LOGIN_REQUIRED"
        private const val BOT_CHECK = "not a bot"
        private const val AUTO_KIND = "asr"
        private const val CONSENT_FORM = "action=\"https://consent.youtube.com/s\""
        private const val RECAPTCHA = "class=\"g-recaptcha\""
        private val CONSENT_VALUE = Regex("name=\"v\" value=\"(.*?)\"")
        private val INNERTUBE_KEY = Regex("\"INNERTUBE_API_KEY\":\\s*\"([a-zA-Z0-9_-]+)\"")
        private val JSON_TYPE = "application/json".toMediaType()
    }
}
