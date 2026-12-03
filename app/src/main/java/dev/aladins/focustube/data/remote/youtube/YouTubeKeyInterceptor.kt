package dev.aladins.focustube.data.remote.youtube

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/** Thrown before any request when the build has no YouTube key. */
class MissingYouTubeKeyException : IOException("YouTube key missing")

/**
 * Adds the YouTube key as the `key` query parameter, only for YouTube API requests, plus the
 * `X-Android-Package` and `X-Android-Cert` headers Google checks when the key is restricted to
 * Android apps (plain REST calls don't send them by themselves). [signature] is read on the first
 * request, off the main thread. Never logs the key; the debug-only HTTP logger redacts it.
 */
class YouTubeKeyInterceptor(
    private val apiKey: String,
    private val host: String = YouTubeApi.HOST,
    signature: () -> AppSignature? = { null }
) : Interceptor {
    private val signature by lazy(signature)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != host) return chain.proceed(request)
        if (apiKey.isBlank()) throw MissingYouTubeKeyException()
        val url = request.url.newBuilder().setQueryParameter(KEY_PARAM, apiKey).build()
        val builder = request.newBuilder().url(url)
        signature?.let { app ->
            builder.header(PACKAGE_HEADER, app.packageName)
            app.certSha1?.let { builder.header(CERT_HEADER, it) }
        }
        return chain.proceed(builder.build())
    }

    companion object {
        const val KEY_PARAM = "key"
        const val PACKAGE_HEADER = "X-Android-Package"
        const val CERT_HEADER = "X-Android-Cert"
    }
}
