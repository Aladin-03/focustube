package dev.aladins.focustube.testing

import dev.aladins.focustube.data.remote.openai.OpenAiApi
import dev.aladins.focustube.data.remote.openai.dto.ChatChoice
import dev.aladins.focustube.data.remote.openai.dto.ChatMessage
import dev.aladins.focustube.data.remote.openai.dto.ChatRequest
import dev.aladins.focustube.data.remote.openai.dto.ChatResponse
import okhttp3.ResponseBody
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

    override suspend fun models(authorization: String): ResponseBody {
        check(authorization)
        modelCalls++
        return """{"object":"list","data":[{"id":"gpt-6-luna","object":"model"}]}""".toResponseBody()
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

        /**
         * Answers the For you prompts: the phrases prompt with [phrases] (numbered by call, so each
         * Refresh asks for different ones), the rank prompt with every candidate in [order] (default:
         * as listed) with a reason and "beginner", anything else like [scoreByKeywords].
         */
        fun picks(
            phrases: (call: Int) -> List<String> = { call -> (1..4).map { "phrase $call $it" } },
            order: (candidates: Int) -> List<Int> = { n -> (1..n).toList() }
        ): (ChatRequest) -> String {
            var phraseCalls = 0
            val scores = scoreByKeywords()
            return { request ->
                val system = request.messages.first().content
                when {
                    system.startsWith("You write YouTube search phrases") -> {
                        phraseCalls++
                        val list = phrases(phraseCalls).joinToString(",") { "\"$it\"" }
                        """{"phrases":[$list]}"""
                    }

                    system.startsWith("You rank YouTube search results") -> searchRank(request)

                    // The query in each numbered language: "<query> in <n>".
                    system.startsWith("You write a YouTube search query in other languages") -> {
                        val user = request.messages.last().content
                        val query = user.lineSequence().first().removePrefix("Query: ")
                        val count = user.lineSequence().count { Regex("""^\d+\. """).containsMatchIn(it) }
                        val list = (1..count).joinToString(",") { "\"$query in $it\"" }
                        """{"queries":[$list]}"""
                    }

                    system.startsWith("You plan a learning roadmap") -> plan(request)

                    system.startsWith("You choose YouTube videos for each stage") -> assign(request)

                    system.startsWith("You choose YouTube videos for one learner") -> {
                        val count = request.messages.last().content.lineSequence().count { CANDIDATE_LINE.matches(it) }
                        val items = order(count).joinToString(",") { n ->
                            """{"n":$n,"reason":"Fits $n","level":"beginner"}"""
                        }
                        """{"items":[$items]}"""
                    }

                    else -> scores(request)
                }
            }
        }

        /** Requests of the For you prompts. */
        fun isPhrases(request: ChatRequest) =
            request.messages.first().content.startsWith("You write YouTube search phrases")

        fun isRank(request: ChatRequest) =
            request.messages.first().content.startsWith("You choose YouTube videos for one learner")

        fun isSearchRank(request: ChatRequest) =
            request.messages.first().content.startsWith("You rank YouTube search results")

        /** AI search: the candidates in order, at most 20 (RankSearchPrompt v2), each "Matches n" and "intermediate". */
        fun searchRank(request: ChatRequest): String {
            val count = request.messages.last().content.lineSequence().count { CANDIDATE_LINE.matches(it) }
            val items = (1..minOf(count, 20)).joinToString(",") { n ->
                """{"n":$n,"reason":"Matches $n","level":"intermediate"}"""
            }
            return """{"items":[$items]}"""
        }

        fun isWriteQuery(request: ChatRequest) =
            request.messages.first().content.startsWith("You write a YouTube search query in other languages")

        /** The content judge (JudgeContentPrompt): one call per group of up to 8 videos. */
        fun isJudge(request: ChatRequest) =
            request.messages.first().content.trimStart().startsWith("You judge YouTube videos")

        fun isPlan(request: ChatRequest) = request.messages.first().content.startsWith("You plan a learning roadmap")

        fun isAssign(request: ChatRequest) =
            request.messages.first().content.startsWith("You choose YouTube videos for each stage")

        /** A roadmap plan: Beginner, Intermediate, Advanced, each searching "<topic> <stage>". */
        fun plan(request: ChatRequest): String {
            val topic = request.messages.last().content.lineSequence().first().removePrefix("Topic: ").trim()
            val stages = listOf("Beginner", "Intermediate", "Advanced").joinToString(",") {
                """{"name":"$it","learn":"Learn the $it part","search":"$topic ${it.lowercase()}"}"""
            }
            return """{"stages":[$stages]}"""
        }

        /** Assigns each stage the first 4 candidates its own search found ("found for stage" column). */
        fun assign(request: ChatRequest): String {
            val user = request.messages.last().content
            val stageLine = user.lineSequence().first { it.startsWith("Stages: ") }
            val stageCount = Regex("""(\d+)\. [A-Za-z]+: """).findAll(stageLine).count()
            val found = user.lineSequence().mapNotNull { CANDIDATE_LINE.matchEntire(it) }.mapNotNull { m ->
                val fields = m.value.split(" | ")
                fields.getOrNull(4)?.toIntOrNull()?.let { stage -> m.value.substringBefore(".").toInt() to stage }
            }.toList()
            val stages = (1..stageCount).joinToString(",") { stage ->
                val picks = found.filter { it.second == stage }.take(4).joinToString(",") { (n, _) ->
                    """{"n":$n,"reason":"Covers stage $stage"}"""
                }
                """{"stage":$stage,"videos":[$picks]}"""
            }
            return """{"stages":[$stages]}"""
        }

        private val CANDIDATE_LINE = Regex("""\d+\. .*""")

        private val VIDEO_LINE = Regex("""(\d+)\. ([^|]*) \|.*""")

        private fun words(text: String) = text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 4 }.toSet()
    }
}
