package dev.aladins.focustube.data.remote.openai

/** Which OpenAI model FocusTube uses, in one place so it can change (ARCHITECTURE.md, OpenAI). */
object OpenAiModels {
    /** A small, cheap model; good enough to rank videos for a goal. */
    const val DEFAULT = "gpt-4.1-mini"

    /** Same input, same scores: rankings stay stable between runs. */
    const val TEMPERATURE = 0.0
}
