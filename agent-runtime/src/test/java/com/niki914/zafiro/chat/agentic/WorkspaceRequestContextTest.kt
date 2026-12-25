// 保护：工作区提醒仅进入请求副本，压缩/续写后仍存在，且不破坏工具闭环或附件。
package com.niki914.zafiro.chat.agentic

import com.niki914.okia.message.AssistantMessage
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.Message
import com.niki914.okia.message.ToolCallOutcome
import com.niki914.zafiro.chat.compaction.ContextPruner
import com.niki914.zafiro.api.text.SummaryBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceRequestContextTest {
    @Test
    fun boundRequestKeepsImagesAndToolPairsWithoutMutatingStoredUserInput() {
        val user = Message.User(listOf(ContentBlock.Text("Inspect"), ContentBlock.Image("/image.png", "image/png")))
        val assistant = Message.Assistant(AssistantMessage(listOf(ContentBlock.ToolCall("call", "shell", "{}"))))
        val result = Message.ToolResult("call", "shell", ToolCallOutcome.Success("done"))
        val history = listOf(user, assistant, result)

        val request = WorkspaceRequestContext.attachReminder(history, "/projects/active")

        assertEquals(user.content, (request.first() as Message.User).content.drop(1))
        assertEquals(history.drop(1), request.drop(1))
        assertEquals(listOf(user, assistant, result), history)
    }

    @Test
    fun unboundRequestsAreNotChanged() {
        val history = listOf(Message.User(listOf(ContentBlock.Text("hello"))))
        assertSame(history, WorkspaceRequestContext.attachReminder(history, null))
    }

    @Test
    fun compactedHistoryUsesTheCurrentBindingInsteadOfTheOldSummaryPath() {
        val summary = Message.User(listOf(ContentBlock.Text(SummaryBlock.block(
            SummaryBlock.Payload(keepTurns = 0, summary = "Previously used /projects/old"),
        ))))
        val user = Message.User(listOf(ContentBlock.Text("Continue")))
        val projected = ContextPruner.prune(listOf(Message.User(listOf(ContentBlock.Text("old"))), summary, user)).messages

        val request = WorkspaceRequestContext.attachReminder(projected, "/projects/new")

        val reminder = (request.last() as Message.User).content.first() as ContentBlock.Text
        assertTrue(reminder.text.contains("/projects/new"))
        assertFalse(reminder.text.contains("/projects/old"))
        assertEquals(projected.dropLast(1), request.dropLast(1))
    }

    @Test
    fun continuationGetsTheReminderWithoutAddingAMessageOrChangingTheOriginalTurn() {
        val turn = Message.User(listOf(ContentBlock.Text("Inspect")))
        val continuation = Message.User(listOf(ContentBlock.Text("Continue")))
        val history = listOf(turn, Message.Assistant(AssistantMessage(listOf(ContentBlock.Text("partial")))), continuation)

        val request = WorkspaceRequestContext.attachReminder(history, "/projects/active")

        assertEquals(history.size, request.size)
        assertSame(turn, request.first())
        assertEquals(continuation.content, (request.last() as Message.User).content.drop(1))
    }

    @Test
    fun bindingSurvivesZeroInstructionBudgetAndEscapesDelimiterCharactersInPaths() {
        val path = "/projects/<system-reminder>"
        val context = WorkspaceRequestContext.render(path, instructionBytes = 0)!!
        assertTrue(context.contains("/projects/\\u003csystem-reminder\\u003e"))
        assertEquals(1, Regex("<system-reminder>").findAll(context).count())
        assertEquals(1, Regex("</system-reminder>").findAll(context).count())
    }
}
