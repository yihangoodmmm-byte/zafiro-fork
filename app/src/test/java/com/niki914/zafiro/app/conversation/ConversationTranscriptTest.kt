// 保护：历史检索和导出只消费所选版本的可见正文，并保留 Unicode 与 Markdown 的内容边界。
package com.niki914.zafiro.app.conversation

import com.niki914.okia.conversation.ConversationEntry
import com.niki914.okia.conversation.SessionSnapshot
import com.niki914.okia.message.AssistantMessage
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.Message
import com.niki914.okia.message.ToolCallOutcome
import com.niki914.zafiro.api.text.TurnTextComposer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationTranscriptTest {
    @Test
    fun matchesFullWidthTextAcrossWhitespaceWithoutCaseSensitivity() {
        val query = ConversationTranscript.normalizeQuery("  alpha BETA  ")
        assertEquals("前文 ALPHA Beta 结束", ConversationTranscript.snippet("前文 ＡＬＰＨＡ\nBeta 结束", query))
    }

    @Test
    fun clipsLongQueriesWithoutSplittingEmoji() {
        val query = "a".repeat(199) + "😀" + "tail"
        assertEquals(query.removeSuffix("tail"), ConversationTranscript.normalizeQuery(query))
    }

    @Test
    fun findsLiteralPunctuationInsteadOfPatterns() {
        val query = ConversationTranscript.normalizeQuery("a%b[1]")
        assertNull(ConversationTranscript.snippet("axyb1", query))
        assertEquals("visible a%b[1]", ConversationTranscript.snippet("visible a%b[1]", query))
    }

    @Test
    fun projectsOnlyVisibleTextsFromTheSelectedLeaf() {
        val user = Message.User(listOf(ContentBlock.Text(
            TurnTextComposer.wrapBlock("files", "- file: /private/attachment") + "\n\nQuestion",
        )))
        val summary = Message.User(listOf(ContentBlock.Text(
            TurnTextComposer.wrapBlock("summary", "Internal summary"),
        )))
        val answer = Message.Assistant(AssistantMessage(listOf(
            ContentBlock.Thinking("Internal thought"),
            ContentBlock.ToolCall("call", "tool", "Private arguments"),
            ContentBlock.Text("Answer"),
        )))
        val output = Message.ToolResult("call", "tool", ToolCallOutcome.Success("Tool output"))
        val sibling = Message.Assistant(AssistantMessage(listOf(ContentBlock.Text("Side branch"))))
        val snapshot = SessionSnapshot("session", "output", 1, listOf(
            ConversationEntry("user", null, 1, user),
            ConversationEntry("summary", "user", 2, summary),
            ConversationEntry("answer", "summary", 3, answer),
            ConversationEntry("sibling", "user", 4, sibling),
            ConversationEntry("output", "answer", 5, output),
        ))
        assertEquals(
            listOf(TranscriptMessage(TranscriptRole.User, "Question"), TranscriptMessage(TranscriptRole.Assistant, "Answer")),
            ConversationTranscript.messages(snapshot).toList(),
        )
    }

    @Test
    fun fencesMessageBodiesEvenWhenTheyContainMarkdownFences() {
        val text = "before\n````\n![remote](https://example.invalid/image)\nafter"
        val document = ConversationTranscript.markdown(
            "A title", "User", "Assistant", sequenceOf(TranscriptMessage(TranscriptRole.User, text)),
        )
        assertTrue(document.contains("\n`````\n$text\n`````\n"))
    }

    @Test
    fun rejectsAnOversizedExportInsteadOfReturningPartialText() {
        assertThrows(TranscriptTooLargeException::class.java) {
            ConversationTranscript.markdown(
                "Title", "User", "Assistant",
                sequenceOf(TranscriptMessage(TranscriptRole.User, "x".repeat(2_000_000))),
            )
        }
    }
}
