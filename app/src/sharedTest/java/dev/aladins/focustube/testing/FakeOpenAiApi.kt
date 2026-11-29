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

    private fun check(authorization: String) {
        lastAuthorization = authorization
        if (rejectKey) throw HttpException(Response.error<Any>(401, "{}".toResponseBody()))
    }
}
