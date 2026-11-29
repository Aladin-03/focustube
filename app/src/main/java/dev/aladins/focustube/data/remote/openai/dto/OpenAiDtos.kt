package dev.aladins.focustube.data.remote.openai.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Body of a Chat Completions request (only the fields FocusTube uses). */
@Serializable
data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    @SerialName("response_format") val responseFormat: ResponseFormat,
    val temperature: Double
)

@Serializable
data class ChatMessage(val role: String, val content: String)

/** `{"type": "json_object"}`: the model must answer with one JSON object. */
@Serializable
data class ResponseFormat(val type: String)

@Serializable
data class ChatResponse(val choices: List<ChatChoice> = emptyList(), val usage: ChatUsage? = null)

@Serializable
data class ChatChoice(val message: ChatMessage? = null)

/** Token counts of one call (logged in debug builds to report what testing cost). */
@Serializable
data class ChatUsage(
    @SerialName("prompt_tokens") val promptTokens: Int = 0,
    @SerialName("completion_tokens") val completionTokens: Int = 0
)

/** `GET /v1/models`: only used to test a key (free). */
@Serializable
data class ModelList(val data: List<ModelInfo> = emptyList())

@Serializable
data class ModelInfo(val id: String)
