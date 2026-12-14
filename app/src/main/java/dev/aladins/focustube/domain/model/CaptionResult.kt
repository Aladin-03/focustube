package dev.aladins.focustube.domain.model

/**
 * What reading a video's captions gave (ARCHITECTURE "Caption reader"). None of these is shown as
 * an error: a caller that gets no [Found] falls back to the title ranking.
 */
sealed interface CaptionResult {
    /** Captions (or, when the video has no tracks, its description) ready for the AI. */
    data class Found(val captions: VideoCaptions) : CaptionResult

    /** The video has no caption track and no description to fall back on. */
    data object None : CaptionResult

    /** YouTube listed a track but wouldn't give the text, or refused the request. */
    data class Blocked(val reason: BlockedReason) : CaptionResult

    /** Offline or a timeout. */
    data object Network : CaptionResult
}

/** Why a read was [CaptionResult.Blocked]. [wholeRoute]: the route itself looks blocked, so the reader rests. */
enum class BlockedReason(val wholeRoute: Boolean) {
    /** HTTP 429. */
    RateLimited(wholeRoute = true),

    /** The watch page is a reCAPTCHA page. */
    Recaptcha(wholeRoute = true),

    /** "Sign in to confirm you're not a bot". */
    BotCheck(wholeRoute = true),

    /** The track's URL asks for a PO token (`exp=xpe`): this video only. */
    PoToken(wholeRoute = false),

    /** The timed text came back empty. */
    EmptyBody(wholeRoute = false),

    /** An answer we couldn't read (no Innertube key, bad JSON or XML, a track on another host). */
    Unreadable(wholeRoute = false),

    /** Another HTTP error. */
    HttpError(wholeRoute = false),

    /** The consent page came back even with the consent cookie. */
    Consent(wholeRoute = false),

    /** The reader is resting after the route looked blocked (no request was made). */
    Resting(wholeRoute = false),

    /** Debug builds: reading is switched off to test the fallback (no request was made). */
    ForcedOff(wholeRoute = false)
}

/** Where a video's text for the AI came from. */
enum class CaptionSource {
    /** A caption track a person wrote. */
    Manual,

    /** YouTube's auto-generated track. */
    Auto,

    /** No caption track: the description and its chapter lines. */
    Description
}

/**
 * A video's trimmed text for the AI: [language] is the chosen track's language, [spokenLanguage]
 * the language spoken in the video when known (from the auto track, else YouTube's audio language).
 */
data class VideoCaptions(
    val videoId: String,
    val source: CaptionSource,
    val language: String?,
    val spokenLanguage: String?,
    val text: String
)

/**
 * What one build's caption reading gave: [captions] by video id (saved or downloaded; a video with
 * no tracks gives its description), the [downloads] made, and whether captions were [paused]
 * (blocked by YouTube, the 10-minute budget used up, or switched off in a debug build).
 */
data class CaptionReading(val captions: Map<String, VideoCaptions>, val downloads: Int, val paused: Boolean)
