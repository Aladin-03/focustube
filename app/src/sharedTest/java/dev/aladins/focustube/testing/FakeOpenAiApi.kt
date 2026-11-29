package dev.aladins.focustube.testing

import dev.aladins.focustube.data.remote.openai.OpenAiApi
import dev.aladins.focustube.data.remote.openai.dto.ChatChoice
import dev.aladins.focustube.data.remote.openai.dto.ChatMessage
import dev.aladins.focustube.data.remote.openai.dto.ChatRequest
import dev.aladins.focustube.data.remote.openai.dto.ChatResponse
import dev.aladins.focustube.data.remote.openai.dto.ModelInfo
import dev.aladins.focustube.data.remote.openai.dto.ModelList
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response

/**
 * OpenAI without the network. Tests never call the real API. [answer] builds the model's JSON
 * reply from the request (the default replies "{}"); [rejectKey] makes every call fail with 401.
 */
class FakeOpenAiApi(var answer: (ChatRequest) -> String = { "{}" }) : OpenAiApi {
    /** Chat calls made, with their requests. */
    val chatRequests = mutableListOf<ChatRequest>()
    var modelCalls = 0
        private set
    var rejectKey = false
    var lastAuthorization: String? = null
        private set

    override suspend fun chat(authorization: String, request: ChatRequest): ChatResponse {
        check(authorization)
        chatRequests += request
        return ChatResponse(listOf(ChatChoice(ChatMessage("assistant", answer(request)))))
    }

    override suspend fun models(authorization: String): ModelList {
        check(authorization)
        modelCalls++
        return ModelList(listOf(ModelInfo("gpt-4.1-mini")))
    }

    /** Scoring calls so far (one per batch of up to 50 videos, plus retries). */
    val scoringCalls: Int get() = chatRequests.size

    private fun check(authorization: String) {
        lastAuthorization = authorization
        if (rejectKey) throw HttpException(Response.error<Any>(401, "{}".toResponseBody()))
    }

    companion object {
        /**
         * Answers the scoring prompt like a very literal model: a video whose title shares a word
         * (4+ letters) with the goal scores 90 and is "beginner", others score 20 "advanced".
         */
        fun scoreByKeywords(): (ChatRequest) -> String = { request ->
            val user = request.messages.last().content
            val goalWords = words(user.lineSequence().first().removePrefix("Goal: "))
            val items =
                user.lineSequence().mapNotNull { line -> VIDEO_LINE.matchEntire(line) }.map { match ->
                    val n = match.groupValues[1]
                    val relevant = words(match.groupValues[2]).any { it in goalWords }
                    val score = if (relevant) 90 else 20
                    val level = if (relevant) "beginner" else "advanced"
                    """{"n":$n,"score":$score,"level":"$level"}"""
                }
            """{"items":[${items.joinToString(",")}]}"""
        }

        private val VIDEO_LINE = Regex("""(\d+)\. ([^|]*) \|.*""")

        private fun words(text: String) = text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 4 }.toSet()
    }
}
