package dev.aladins.focustube.data.remote.captions

import dev.aladins.focustube.debug.CaptionLogInterceptor
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The debug caption logger prints method, host, path and status: never the query, cookies or bodies. */
class CaptionLogInterceptorTest {
    private val server = MockWebServer()
    private val samples = CaptionSamples(server)

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    @Test
    fun logsNoQueryNoCookieNoBody() {
        val lines = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor(CaptionLogInterceptor { lines += it }).build()
        server.enqueue(samples.ok("timedtext.xml"))

        client.newCall(
            Request.Builder().url(server.url("/youtubei/v1/player?key=test-innertube-key&signature=abc"))
                .header("Cookie", "CONSENT=YES+secret").build()
        ).execute().close()

        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("GET ${server.hostName}/youtubei/v1/player -> 200"))
        listOf("test-innertube-key", "signature", "CONSENT", "secret", "G chord").forEach {
            assertFalse(it, it in lines.single())
        }
    }
}
