// 保护：工具多轮执行触发请求压缩时，当前轮的用户原文和配对工具链不得被摘要替换。
package com.niki914.zafiro.chat.compaction

import com.niki914.okia.message.AssistantMessage
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.Message
import com.niki914.okia.message.ToolCallOutcome
import com.niki914.zafiro.chat.util.SilentLoggerRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ActiveInstructionCompactionTest {
    @get:Rule
    val silentLogger = SilentLoggerRule()

    @Test
    fun `pressure summarizes older history but not the current instruction or its tool chain`() = runTest {
        val olderHistory = listOf(
            user("old request ".repeat(100)),
            Message.Assistant(AssistantMessage(listOf(ContentBlock.Text("old answer ".repeat(100))))),
        )
        val activeTurn = activeTurn()
        val history = olderHistory + activeTurn
        val summaryInputs = mutableListOf<String>()
        val compactor = Compactor(summaryGenerator = { _, prompt ->
            summaryInputs += prompt
            "Previous turn finished."
        })

        val checkpoint = compactor.prepare(history, window = 4_096L, replyTokens = 512, preserveActiveTurn = true)

        assertNotNull(checkpoint)
        assertFalse(summaryInputs.any { "Keep the final answer short" in it })
        val projected = ContextPruner.prune(history + requireNotNull(checkpoint)).messages
        assertEquals(activeTurn, projected.drop(1))
    }

    @Test
    fun `pressure does not invoke the summarizer when only the active turn exists`() = runTest {
        var called = false
        val compactor = Compactor(summaryGenerator = { _, _ ->
            called = true
            "This would replace the user's exact instruction."
        })

        val checkpoint = compactor.prepare(
            activeTurn(), window = 2_048L, replyTokens = 512, preserveActiveTurn = true,
        )

        assertNull(checkpoint)
        assertFalse(called)
    }

    private fun activeTurn(): List<Message> = listOf(
        user("Keep the final answer short"),
        Message.Assistant(AssistantMessage(listOf(ContentBlock.ToolCall("read-1", "read_note", "{}")))),
        Message.ToolResult("read-1", "read_note", ToolCallOutcome.Success(content = "tool output ".repeat(820))),
    )

    private fun user(text: String) = Message.User(listOf(ContentBlock.Text(text)))
}
