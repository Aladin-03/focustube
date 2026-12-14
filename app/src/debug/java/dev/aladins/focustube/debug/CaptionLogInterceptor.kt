package dev.aladins.focustube.debug

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Debug builds only: logs each caption request as method, host, path, status and time. Never the
 * query (it holds the Innertube key and track signatures), headers, cookies or bodies.
 */
class CaptionLogInterceptor(private val log: (String) -> Unit = { Log.d(TAG, it) }) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val start = System.nanoTime()
        val response = chain.proceed(request)
        val ms = (System.nanoTime() - start) / NANOS_PER_MS
        log("${request.method} ${request.url.host}${request.url.encodedPath} -> ${response.code} ($ms ms)")
        return response
    }

    private companion object {
        const val TAG = "FocusTubeCaptions"
        const val NANOS_PER_MS = 1_000_000
    }
}
