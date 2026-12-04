package com.niki914.zafiro.chat.compaction

import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.Message
import com.niki914.okia.message.ToolCallOutcome
import com.niki914.okia.tooling.ToolDescriptor

internal object RequestContextBudget {
    fun reserveReply(window: Long, maxTokens: Int): Int =
        maxTokens.toLong().coerceIn(1L, (window / 4).coerceAtLeast(1L)).toInt()

    data class Allocation(val inputTokens: Long, val replyTokens: Int, val outputTokens: Int, val fits: Boolean)

    fun allocate(window: Long, maxTokens: Int, inputTokens: Long): Allocation {
        val reply = reserveReply(window, maxTokens)
        val remaining = window - inputTokens
        return Allocation(
            inputTokens = inputTokens,
            replyTokens = reply,
            outputTokens = remaining.coerceIn(1L, maxTokens.toLong().coerceAtLeast(1L)).toInt(),
            fits = remaining >= reply,
        )
    }

    fun text(value: String?): Long = value?.let {
        (it.sumOf { char -> if (char.code < 128) 1L else 3L } + 2) / 3
    } ?: 0L

    fun count(system: String?, tools: List<ToolDescriptor>, messages: List<Message>): Long =
        16 + text(system) + tools.sumOf { 12 + text(it.wireName) + text(it.description) + text(it.inputSchemaJson) } +
            messages.sumOf(::message)

    fun message(message: Message): Long = 6 + when (message) {
        is Message.User -> message.content.sumOf(::block)
        is Message.Assistant -> message.message.content.sumOf(::block)
        is Message.ToolResult -> when (val result = message.outcome) {
            is ToolCallOutcome.Success -> text(result.content) + 1024L * result.images.size
            is ToolCallOutcome.Failure -> text(result.content ?: result.message)
            is ToolCallOutcome.Intercepted -> text(result.content ?: result.reason)
            is ToolCallOutcome.Interrupted -> text(result.content)
            is ToolCallOutcome.Unknown -> text(result.content ?: result.message)
        }
    }

    private fun block(block: ContentBlock): Long = when (block) {
        is ContentBlock.Text -> text(block.text)
        is ContentBlock.Image -> 1024L
        is ContentBlock.Thinking -> text(block.text)
        is ContentBlock.ToolCall -> 12 + text(block.name) + text(block.argumentsJson)
    }
}
