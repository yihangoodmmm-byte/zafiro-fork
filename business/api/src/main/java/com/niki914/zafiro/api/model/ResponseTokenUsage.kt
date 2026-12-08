package com.niki914.zafiro.api.model

data class ResponseTokenUsage(
    val inputTokens: Long?,
    val outputTokens: Long,
    val tokensPerSecond: Double?,
    val estimated: Boolean,
)
