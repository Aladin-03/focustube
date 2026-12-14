package dev.aladins.focustube.data.remote.captions

import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient

/** Hand-written sample answers from `test/resources/captions`, with `{{BASE}}` set to [server]'s address. */
class CaptionSamples(private val server: MockWebServer) {
    fun text(name: String): String =
        checkNotNull(javaClass.getResource("/captions/$name")) { "missing sample $name" }.readText()
            .replace("{{BASE}}", server.url("/").toString().removeSuffix("/"))

    fun ok(name: String) = MockResponse.Builder().code(OK).body(text(name)).build()

    fun body(body: String, code: Int = OK) = MockResponse.Builder().code(code).body(body).build()

    /** A reader on [server] with its own cookie jar and the given limit per request. */
    fun reader(timeoutMs: Long = 5_000, route: CaptionRoute = CaptionRoute.Full): CaptionReader {
        val cookies = MemoryCookieJar()
        val client = OkHttpClient.Builder().cookieJar(cookies).callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        return CaptionReader(client, cookies, Json { ignoreUnknownKeys = true }, server.url("/")).also {
            it.route =
                route
        }
    }

    private companion object {
        const val OK = 200
    }
}
