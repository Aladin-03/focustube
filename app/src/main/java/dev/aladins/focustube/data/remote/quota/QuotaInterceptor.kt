package dev.aladins.focustube.data.remote.quota

import dev.aladins.focustube.data.remote.youtube.YouTubeApi
import dev.aladins.focustube.data.remote.youtube.YouTubeErrorReasons
import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/** Thrown instead of sending a request that would pass today's limit. */
class QuotaExceededException : IOException("YouTube daily limit reached")

/** Unit cost of each YouTube endpoint (YouTube's quota table). */
object YouTubeCosts {
    const val SEARCH = 100L
    const val VIDEOS = 1L

    /** Cost by the last path segment; unknown endpoints count as 1. */
    fun forPath(lastSegment: String): Long = when (lastSegment) {
        "search" -> SEARCH
        else -> VIDEOS
    }
}

/**
 * Every YouTube request goes through here: refused if it would pass today's limit, otherwise
 * charged once a response arrives. YouTube charges failed requests too, except those it turns away
 * because of the key (wrong key, API not enabled): those cost nothing, so they aren't counted. A
 * 403 quotaExceeded marks today as used up.
 */
class QuotaInterceptor(private val tracker: QuotaTracker, private val host: String = YouTubeApi.HOST) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != host) return chain.proceed(request)

        val cost = YouTubeCosts.forPath(request.url.pathSegments.lastOrNull().orEmpty())
        if (!tracker.canSpendBlocking(cost)) throw QuotaExceededException()

        val response = chain.proceed(request)
        if (response.isSuccessful) {
            tracker.chargeBlocking(cost)
            return response
        }
        val body = response.peekBody(PEEK_BYTES).string()
        val reasons = REASON.findAll(body).map { it.groupValues[1] }.toList()
        val message = MESSAGE.find(body)?.groupValues?.get(1).orEmpty()
        if (!YouTubeErrorReasons.isKeyRefusal(response.code, reasons, message)) tracker.chargeBlocking(cost)
        if (response.code == 403 && reasons.any { it in YouTubeErrorReasons.QUOTA }) tracker.markExhaustedBlocking()
        return response
    }

    private companion object {
        const val PEEK_BYTES = 16_384L
        val REASON = Regex("\"reason\"\\s*:\\s*\"([^\"]+)\"")
        val MESSAGE = Regex("\"message\"\\s*:\\s*\"([^\"]*)\"")
    }
}
