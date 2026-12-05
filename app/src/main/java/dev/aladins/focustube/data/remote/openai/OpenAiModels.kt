package dev.aladins.focustube.data.remote.openai

/** Which OpenAI model FocusTube uses and how, in one place so it can change (ARCHITECTURE.md, OpenAI). */
object OpenAiModels {
    /**
     * OpenAI's cheapest current small model ($0.10 / $0.50 per million input / output tokens,
     * Dec 2026) and its named replacement for gpt-4.1-mini. Good enough to rank videos for a goal.
     */
    const val DEFAULT = "gpt-6-luna"

    /**
     * No thinking before answering: no reasoning tokens to pay for, and the model then accepts
     * [TEMPERATURE] (it refuses temperature 0 at any other effort).
     */
    const val REASONING_EFFORT = "none"

    /** Same input, same scores: rankings stay stable between runs. */
    const val TEMPERATURE = 0.0
}
