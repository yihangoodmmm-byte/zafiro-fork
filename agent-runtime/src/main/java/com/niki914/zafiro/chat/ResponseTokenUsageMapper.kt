package com.niki914.zafiro.chat

import com.niki914.okia.message.AssistantMessage
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.contextTokens
import com.niki914.zafiro.api.model.ResponseTokenUsage
import com.niki914.zafiro.chat.compaction.RequestContextBudget

fun AssistantMessage.responseTokenUsage(): ResponseTokenUsage {
    val output = usage?.outputTokens ?: content.sumOf {
        when (it) {
            is ContentBlock.Text -> RequestContextBudget.text(it.text)
            is ContentBlock.Thinking -> RequestContextBudget.text(it.text)
            is ContentBlock.ToolCall -> RequestContextBudget.text(it.name) + RequestContextBudget.text(it.argumentsJson)
            is ContentBlock.Image -> 1024L
        }
    }
    return ResponseTokenUsage(
        inputTokens = usage?.contextTokens,
        outputTokens = output,
        tokensPerSecond = generationDurationNanos?.takeIf { it > 0L }?.let { output * 1_000_000_000.0 / it },
        estimated = usage == null,
    )
}
