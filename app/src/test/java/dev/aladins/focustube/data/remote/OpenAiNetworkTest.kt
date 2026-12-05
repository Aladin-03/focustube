package dev.aladins.focustube.data.remote

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.remote.openai.OpenAiApi
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.openai.OpenAiModels
import dev.aladins.focustube.data.settings.KeyStatus
import dev.aladins.focustube.debug.redactedLoggingInterceptor
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyCheck
import dev.aladins.focustube.testing.FakeSettingsStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * The real OpenAI Retrofit stack against a local server: the key goes only into the
 * Authorization header, errors never carry it (not even when OpenAI's error body echoes it), the
 * debug logger never prints it, and bad JSON is retried once.
 */
class OpenAiNetworkTest {
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true }
    private val store = FakeSettingsStore(KEY)
    private val keyStatus = KeyStatus()
    private val logLines = mutableListOf<String>()

    @Serializable
    private data class Answer(val ok: Boolean)

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun dataSource(level: HttpLoggingInterceptor.Level? = null): OpenAiDataSource {
        val client =
            OkHttpClient.Builder()
                .addInterceptor(
                    redactedLoggingInterceptor { logLines += it }.apply { if (level != null) this.level = level }
                )
                .build()
        val api =
            Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(OpenAiApi::class.java)
        return OpenAiDataSource(api, store, json, keyStatus)
    }

    private fun chat(content: String) = MockResponse.Builder().code(200).body(
        """{"choices":[{"message":{"role":"assistant","content":${json.encodeToString(content)}}}],""" +
            """"usage":{"prompt_tokens":10,"completion_tokens":5}}"""
    ).build()

    @Test
    fun keyGoesOnlyInTheAuthorizationHeader() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"data":[{"id":"gpt-6-luna"}]}""").build())
        assertEquals(AppResult.Success(Unit), dataSource().testKey())
        val request = server.takeRequest()
        assertEquals("Bearer $KEY", request.headers["Authorization"])
        assertFalse(request.url.toString().contains(KEY))
        assertTrue(logLines.isNotEmpty())
        assertTrue(logLines.none { it.contains(KEY) })
    }

    @Test
    fun rejectedKeyErrorNeverContainsTheKey_evenWhenOpenAiEchoesIt() = runTest {
        // OpenAI's real 401 body quotes (part of) the key; it must never surface anywhere.
        val body = """{"error":{"message":"Incorrect API key provided: $KEY.","code":"invalid_api_key"}}"""
        for (level in listOf(HttpLoggingInterceptor.Level.BASIC, HttpLoggingInterceptor.Level.HEADERS)) {
            server.enqueue(MockResponse.Builder().code(401).body(body).build())
            val result = dataSource(level).testKey()
            assertEquals(AppResult.Failure(AppError.OpenAiKeyRejected), result)
            assertFalse(result.toString().contains(KEY))
        }
        assertTrue(logLines.isNotEmpty())
        assertTrue("log: $logLines", logLines.none { it.contains(KEY) })
        // Settings shows the key as failed as soon as a call finds out.
        assertEquals(KeyCheck.Failed(AppError.OpenAiKeyRejected), keyStatus.current(ApiKey.OpenAi))
    }

    @Test
    fun badJsonIsAskedForOnceMore_thenAClearError() = runTest {
        server.enqueue(chat("not json"))
        server.enqueue(chat("""{"ok":true}"""))
        assertEquals(AppResult.Success(Answer(true)), dataSource().chatJson("s", "u", Answer.serializer()))
        assertEquals(2, server.requestCount)

        server.enqueue(chat("still not json"))
        server.enqueue(chat("""{"nope":1"""))
        assertEquals(
            AppResult.Failure(AppError.OpenAiBadResponse),
            dataSource().chatJson("s", "u", Answer.serializer())
        )
        assertEquals(4, server.requestCount)
    }

    @Test
    fun requestAsksForJsonFromTheConfiguredModel() = runTest {
        server.enqueue(chat("""{"ok":true}"""))
        dataSource().chatJson("system text", "user text", Answer.serializer())
        val sent = server.takeRequest().body!!.utf8()
        assertTrue(sent, sent.contains("\"model\":\"${OpenAiModels.DEFAULT}\""))
        assertTrue(sent, sent.contains("\"reasoning_effort\":\"${OpenAiModels.REASONING_EFFORT}\""))
        assertTrue(sent, sent.contains("\"response_format\":{\"type\":\"json_object\"}"))
        assertTrue(sent, sent.contains("\"temperature\":0.0"))
        assertFalse(sent.contains(KEY))
    }

    @Test
    fun noKeyMeansNoCall_andBusyAndServerErrorsAreMapped() = runTest {
        store.clearKey(ApiKey.OpenAi)
        assertEquals(AppResult.Failure(AppError.NoOpenAiKey), dataSource().testKey())
        assertEquals(0, server.requestCount)

        store.setKey(ApiKey.OpenAi, KEY)
        server.enqueue(MockResponse.Builder().code(429).body("{}").build())
        assertEquals(AppResult.Failure(AppError.OpenAiBusy), dataSource().testKey())
        server.enqueue(MockResponse.Builder().code(503).body("{}").build())
        assertEquals(AppResult.Failure(AppError.Server(503)), dataSource().testKey())
    }

    private companion object {
        /** A made-up key; it doesn't look like a real one so secret scanners stay quiet. */
        const val KEY = "test-openai-key-0123456789abcdef"
    }
}
