package com.niki914.zafiro.chat

import com.niki914.okia.message.AssistantMessage
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.Usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResponseTokenUsageMapperTest {
    @Test
    fun measuredUsageIncludesCachedInputAndUsesOnlyGenerationDuration() {
        val result = AssistantMessage(
            content = listOf(ContentBlock.Text("answer")),
            usage = Usage(inputTokens = 20, outputTokens = 100, cacheReadTokens = 60, cacheWriteTokens = 10),
            generationDurationNanos = 2_000_000_000L,
        ).responseTokenUsage()
        assertEquals(90L, result.inputTokens)
        assertEquals(100L, result.outputTokens)
        assertEquals(50.0, result.tokensPerSecond!!, 0.001)
        assertFalse(result.estimated)
    }

    @Test
    fun missingUsageIsMarkedEstimatedAndMissingTimingNeverInventsSpeed() {
        val result = AssistantMessage(content = listOf(ContentBlock.Text("abcdef"))).responseTokenUsage()
        assertTrue(result.estimated)
        assertEquals(2L, result.outputTokens)
        assertNull(result.inputTokens)
        assertNull(result.tokensPerSecond)
    }
}
