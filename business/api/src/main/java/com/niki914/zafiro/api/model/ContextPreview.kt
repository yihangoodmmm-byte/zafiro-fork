package com.niki914.zafiro.api.model

data class ContextPreview(
    val systemTokens: Long,
    val toolTokens: Long,
    val historyTokens: Long,
    val draftTokens: Long,
    val attachmentTokens: Long,
    val content: String,
)
