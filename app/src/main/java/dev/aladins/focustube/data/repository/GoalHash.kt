package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.format.normalizeText
import dev.aladins.focustube.data.remote.openai.OpenAiModels
import dev.aladins.focustube.data.remote.openai.prompts.JudgeContentPrompt
import dev.aladins.focustube.data.remote.openai.prompts.ScoreVideosPrompt
import dev.aladins.focustube.domain.model.JudgeContext
import java.security.MessageDigest
import java.util.Locale

/**
 * Short hashes of a persona's goal (ignoring case and spacing), so saved AI results can tell
 * whether they were made for the current goal.
 */
object GoalHash {
    /**
     * What a relevance score was made for: the goal, the scoring prompt's version and the model. A
     * score with a different hash is for an older goal, prompt or model and gets redone. The
     * formula is unchanged since Milestone 5.1.
     */
    fun forScores(goal: String): String =
        digest("${normalizeText(goal)}|v${ScoreVideosPrompt.VERSION}|${OpenAiModels.DEFAULT}")

    /** The goal alone (a picks batch): a prompt or model change never makes saved picks look out of date. */
    fun forGoal(goal: String): String = digest(normalizeText(goal))

    /**
     * What a content score was judged against ([JudgeContentPrompt]): the context (goal; topic, stage
     * and learn line; or query and goal), the prompt's version and the model. A saved score with
     * the same hash is reused, never asked again.
     */
    fun forContent(context: JudgeContext): String {
        val what =
            when (context) {
                is JudgeContext.ForYou -> "foryou|${normalizeText(context.goal)}"

                is JudgeContext.Stage ->
                    "stage|${normalizeText(
                        context.topic
                    )}|${context.stage.name}|${normalizeText(context.stage.learnLine)}"

                is JudgeContext.Search -> "search|${normalizeText(
                    context.query
                )}|${context.goal?.let(::normalizeText).orEmpty()}"
            }
        return digest("$what|v${JudgeContentPrompt.VERSION}|${OpenAiModels.DEFAULT}")
    }

    private fun digest(input: String): String = MessageDigest.getInstance("SHA-256")
        .digest(input.toByteArray(Charsets.UTF_8))
        .take(HASH_BYTES)
        .joinToString("") { String.format(Locale.ROOT, "%02x", it) }

    private const val HASH_BYTES = 8
}
