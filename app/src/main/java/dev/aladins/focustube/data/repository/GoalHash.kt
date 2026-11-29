package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.remote.openai.OpenAiModels
import dev.aladins.focustube.data.remote.openai.prompts.ScoreVideosPrompt
import java.security.MessageDigest
import java.util.Locale

/**
 * Identifies what a relevance score was made for: the goal (ignoring case and spacing), the prompt
 * version and the model. A score with a different hash is for an older goal and gets redone.
 */
object GoalHash {
    fun of(goal: String): String {
        val normalized = goal.trim().lowercase().replace(Regex("\\s+"), " ")
        val input = "$normalized|v${ScoreVideosPrompt.VERSION}|${OpenAiModels.DEFAULT}"
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .take(HASH_BYTES).joinToString("") { String.format(Locale.ROOT, "%02x", it) }
    }

    private const val HASH_BYTES = 8
}
