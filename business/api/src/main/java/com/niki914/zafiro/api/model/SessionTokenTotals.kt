package com.niki914.zafiro.api.model

/** Totals for reported model usage on the active conversation branch. */
data class SessionTokenTotals(
    val recordedResponses: Int,
    val responsesWithUsage: Int,
    val uncachedInputTokens: Long,
    val outputTokens: Long,
    val cacheReadTokens: Long,
    val cacheWriteTokens: Long,
) {
    val promptTokens: Long get() = uncachedInputTokens + cacheReadTokens + cacheWriteTokens
}
