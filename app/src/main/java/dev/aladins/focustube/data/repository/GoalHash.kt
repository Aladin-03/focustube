package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.remote.openai.OpenAiModels
import dev.aladins.focustube.data.remote.openai.prompts.ScoreVideosPrompt
import java.security.MessageDigest
import java.util.Locale

/**
 * Short hashes of a persona's goal (ignoring case and spacing), so saved AI results can tell
 * whether they were made for the current goal.
 */
object GoalHash {
    /**
     * What a relevance score was made for: the goal, the scoring prompt's version and the model. A
     * score with a different hash is for an older goal (or prompt) and gets redone. Unchanged
     * since Milestone 5.1, so saved scores stay valid.
     */
    fun forScores(goal: String): String =
        digest("${normalize(goal)}|v${ScoreVideosPrompt.VERSION}|${OpenAiModels.DEFAULT}")

    /** The goal alone (a picks batch): a prompt or model change never makes saved picks look out of date. */
    fun forGoal(goal: String): String = digest(normalize(goal))

    private fun normalize(goal: String): String = goal.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun digest(input: String): String = MessageDigest.getInstance("SHA-256")
        .digest(input.toByteArray(Charsets.UTF_8))
        .take(HASH_BYTES)
        .joinToString("") { String.format(Locale.ROOT, "%02x", it) }

    private const val HASH_BYTES = 8
}
