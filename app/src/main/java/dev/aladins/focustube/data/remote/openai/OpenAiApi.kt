package dev.aladins.focustube.data.remote.openai

import dev.aladins.focustube.data.remote.openai.dto.ChatRequest
import dev.aladins.focustube.data.remote.openai.dto.ChatResponse
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * OpenAI's REST API (Retrofit). Only [OpenAiDataSource] calls it. [authorization] is
 * "Bearer <key>"; the debug HTTP logger redacts that header and never logs bodies.
 */
interface OpenAiApi {
    @POST("v1/chat/completions")
    suspend fun chat(@Header("Authorization") authorization: String, @Body request: ChatRequest): ChatResponse

    /**
     * Free; tests a key. The answer isn't read, only whether OpenAI accepted the key (parsing it
     * would need a serializer that R8 removes, as nothing reads the list).
     */
    @GET("v1/models")
    suspend fun models(@Header("Authorization") authorization: String): ResponseBody

    companion object {
        const val BASE_URL = "https://api.openai.com/"
    }
}
