package dev.aladins.focustube.domain.model

/** The skill level a video suits (LevelMeter: 1, 2 or 3 bars). */
enum class Level { Beginner, Intermediate, Advanced }

/**
 * How well a video fits a persona's goal, from OpenAI: [score] 0-100 and the [level] it suits.
 * [isCurrent] is false when it was scored for an older goal (kept on screen until re-scored).
 */
data class Relevance(val score: Int, val level: Level?, val isCurrent: Boolean = true)
