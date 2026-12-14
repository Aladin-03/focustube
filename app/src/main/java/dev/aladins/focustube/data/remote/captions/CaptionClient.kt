package dev.aladins.focustube.data.remote.captions

/**
 * The public route the caption reader uses, in one place, because YouTube changes it (ARCHITECTURE
 * "Caption reader"). Same route as the youtube-transcript-api library (v1.2.6, read for the
 * approach only): the watch page for the Innertube key, then the Innertube player with an Android
 * client context, then the chosen track's timed text.
 */
object CaptionClient {
    /** Innertube client name and version sent to the player. */
    const val NAME = "ANDROID"
    const val VERSION = "20.10.38"

    /** The real host; tests point the reader at a local server instead. */
    const val BASE_URL = "https://www.youtube.com/"

    const val WATCH_PATH = "watch"
    const val PLAYER_PATH = "youtubei/v1/player"

    /** Asked of every request, so YouTube answers in English (as the library does). */
    const val ACCEPT_LANGUAGE = "en-US"

    /** Removed from track URLs so the timed text comes as plain XML. */
    const val SRV3_PARAM = "&fmt=srv3"

    /** Ends the id of a video's original audio track ("hi.4"); auto-dubbed ones end in ".10", others ".3". */
    const val ORIGINAL_AUDIO_SUFFIX = ".4"

    /** In a track URL: YouTube wants a PO token for it. */
    const val PO_TOKEN_MARK = "&exp=xpe"
}

/** How the reader gets the Innertube key (stop 1 times both). */
enum class CaptionRoute {
    /** The watch page for every video, as the library does (3 requests per read). */
    Full,

    /** The watch page once per app run: its key and cookies are kept (2 requests per read); full again if refused. */
    CachedKey
}
