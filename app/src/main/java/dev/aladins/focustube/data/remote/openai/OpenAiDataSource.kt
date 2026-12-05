package dev.aladins.focustube.data.remote.openai

import android.util.Log
import dev.aladins.focustube.BuildConfig
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.remote.openai.dto.ChatMessage
import dev.aladins.focustube.data.remote.openai.dto.ChatRequest
import dev.aladins.focustube.data.remote.openai.dto.ResponseFormat
import dev.aladins.focustube.data.settings.KeyStatus
import dev.aladins.focustube.data.settings.SettingsStore
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.model.KeyCheck
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/**
 * The only way the app reaches OpenAI. Reads the key from [SettingsStore] for each call (no key ->
 * [AppError.NoOpenAiKey]); asks for JSON and parses it, retrying once on a bad answer.
 *
 * Failures become [AppError]s built from status codes only: OpenAI's error bodies (which can echo
 * part of the key) are never read, logged or shown, and no exception message is passed on.
 */
@Singleton
class OpenAiDataSource @Inject constructor(
    private val api: OpenAiApi,
    private val store: SettingsStore,
    private val json: Json,
    private val keyStatus: KeyStatus
) {
    /** Checks the saved key with a free call. */
    suspend fun testKey(): AppResult<Unit> = withKey { auth ->
        api.models(auth).close()
        AppResult.Success(Unit)
    }

    /**
     * Sends [system] and [user] to the model and parses its JSON answer with [deserializer]. A
     * missing or unparsable answer, or one [isUsable] rejects (e.g. too few items), is asked for
     * once more, then [AppError.OpenAiBadResponse].
     */
    suspend fun <T> chatJson(
        system: String,
        user: String,
        deserializer: DeserializationStrategy<T>,
        isUsable: (T) -> Boolean = { true },
        unusable: AppError = AppError.OpenAiBadResponse
    ): AppResult<T> = withKey { auth ->
        val request =
            ChatRequest(
                model = OpenAiModels.DEFAULT,
                messages = listOf(ChatMessage("system", system), ChatMessage("user", user)),
                responseFormat = ResponseFormat("json_object"),
                reasoningEffort = OpenAiModels.REASONING_EFFORT,
                temperature = OpenAiModels.TEMPERATURE
            )
        var error: AppError = AppError.OpenAiBadResponse
        repeat(ATTEMPTS) {
            val response = api.chat(auth, request)
            response.usage?.let { logUsage(it.promptTokens, it.completionTokens) }
            val content = response.choices.firstOrNull()?.message?.content
            error = AppError.OpenAiBadResponse
            if (content != null) {
                try {
                    val answer = json.decodeFromString(deserializer, content)
                    if (isUsable(answer)) return@withKey AppResult.Success(answer)
                    // Readable, but not enough in it: the last answer decides the error.
                    error = unusable
                } catch (_: SerializationException) {
                    // Ask again.
                } catch (_: IllegalArgumentException) {
                    // Ask again.
                }
            }
        }
        AppResult.Failure(error)
    }

    private suspend fun <T> withKey(block: suspend (authorization: String) -> AppResult<T>): AppResult<T> {
        val key = store.key(ApiKey.OpenAi)?.takeIf { it.isNotBlank() } ?: return AppResult.Failure(AppError.NoOpenAiKey)
        return try {
            block("Bearer $key")
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            val error = errorFor(e.code())
            // Settings shows the key as failed as soon as any call finds out.
            if (error == AppError.OpenAiKeyRejected) keyStatus.set(ApiKey.OpenAi, KeyCheck.Failed(error))
            AppResult.Failure(error)
        } catch (_: IOException) {
            AppResult.Failure(AppError.Network)
        } catch (_: SerializationException) {
            AppResult.Failure(AppError.OpenAiBadResponse)
        } catch (_: RuntimeException) {
            AppResult.Failure(AppError.Unknown)
        }
    }

    private fun logUsage(promptTokens: Int, completionTokens: Int) {
        if (BuildConfig.DEBUG) {
            Log.d(
                LOG_TAG,
                "OpenAI call: $promptTokens prompt tokens, $completionTokens completion tokens"
            )
        }
    }

    companion object {
        private const val ATTEMPTS = 2
        private const val LOG_TAG = "FocusTubeOpenAi"

        /** The app's error for an OpenAI HTTP status. */
        fun errorFor(code: Int): AppError = when (code) {
            401, 403 -> AppError.OpenAiKeyRejected
            429 -> AppError.OpenAiBusy
            else -> AppError.Server(code)
        }
    }
}
