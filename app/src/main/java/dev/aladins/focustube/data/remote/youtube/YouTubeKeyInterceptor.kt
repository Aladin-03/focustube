package dev.aladins.focustube.data.remote.youtube

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/** Thrown before any request is sent when no YouTube key is saved (so nothing is counted). */
class NoYouTubeKeyException : IOException("No YouTube key")

/**
 * Adds the user's YouTube key as the `key` query parameter, only for YouTube API requests. [key]
 * is read for each request on OkHttp's thread (never the main thread). Runs before the quota
 * interceptor, so a missing key throws before anything is counted. Never logs the key; the
 * debug-only HTTP logger redacts it.
 */
class YouTubeKeyInterceptor(private val host: String = YouTubeApi.HOST, private val key: () -> String?) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != host) return chain.proceed(request)
        val apiKey = key()?.takeIf { it.isNotBlank() } ?: throw NoYouTubeKeyException()
        val url = request.url.newBuilder().setQueryParameter(KEY_PARAM, apiKey).build()
        return chain.proceed(request.newBuilder().url(url).build())
    }

    companion object {
        const val KEY_PARAM = "key"
    }
}
