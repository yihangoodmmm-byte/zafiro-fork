package com.niki914.zafiro.app.conversation

import com.niki914.okia.conversation.SessionSnapshot
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.Message
import com.niki914.zafiro.api.text.SummaryBlock
import com.niki914.zafiro.api.text.TurnTextComposer
import java.text.Normalizer

internal enum class TranscriptRole { User, Assistant }

internal data class TranscriptMessage(val role: TranscriptRole, val text: String)

internal data class ConversationSearchHit(
    val summary: ConversationSummary,
    val snippet: String,
    val role: TranscriptRole?,
)

internal data class ConversationSearchResults(
    val hits: List<ConversationSearchHit>,
    val hasMore: Boolean,
)

internal object ConversationTranscript {
    private const val QUERY_CODE_POINTS = 200
    private const val SNIPPET_RADIUS = 48
    private const val EXPORT_CHAR_LIMIT = 2_000_000
    private val whitespace = Regex("""[\s\p{Zs}]+""")
    private val backticks = Regex("`+")

    fun messages(snapshot: SessionSnapshot): Sequence<TranscriptMessage> = sequence {
        var hasUserTurn = false
        for (entry in ConversationFormatter.projectLeaf(snapshot.entries, snapshot.leafId)) {
            when (val message = entry.message) {
                is Message.User -> {
                    val cut = TurnTextComposer.cutLeadingBlocks(message.content.textBody())
                    if (cut.blocks.any { it.tag == SummaryBlock.TAG }) continue
                    hasUserTurn = true
                    if (cut.text.isNotBlank()) yield(TranscriptMessage(TranscriptRole.User, cut.text))
                }
                is Message.Assistant -> if (hasUserTurn) {
                    val text = message.message.content.textBody()
                    if (text.isNotBlank()) yield(TranscriptMessage(TranscriptRole.Assistant, text))
                }
                is Message.ToolResult -> Unit
            }
        }
    }

    fun normalizeQuery(query: String): String = normalize(query).let { normalized ->
        normalized.substring(0, normalized.offsetByCodePoints(
            0, minOf(QUERY_CODE_POINTS, normalized.codePointCount(0, normalized.length)),
        )).trimEnd()
    }

    fun snippet(text: String, normalizedQuery: String): String? {
        if (normalizedQuery.isEmpty()) return null
        val normalized = normalize(text)
        val hit = normalized.indexOf(normalizedQuery, ignoreCase = true)
        if (hit < 0) return null
        val hitEnd = hit + normalizedQuery.length
        val start = normalized.offsetByCodePoints(
            hit, -minOf(SNIPPET_RADIUS, normalized.codePointCount(0, hit)),
        )
        val end = normalized.offsetByCodePoints(
            hitEnd, minOf(SNIPPET_RADIUS, normalized.codePointCount(hitEnd, normalized.length)),
        )
        return buildString {
            if (start > 0) append('…')
            append(normalized.substring(start, end))
            if (end < normalized.length) append('…')
        }
    }

    fun markdown(
        title: String,
        userLabel: String,
        assistantLabel: String,
        messages: Sequence<TranscriptMessage>,
    ): String = buildString {
        if (title.length > EXPORT_CHAR_LIMIT) throw TranscriptTooLargeException()
        append("# ")
        title.replace(whitespace, " ").trim().forEach { c ->
            if (c in "\\`*_{}[]<>()#+-.!&") append('\\')
            append(c)
        }
        append('\n')
        if (length > EXPORT_CHAR_LIMIT) throw TranscriptTooLargeException()
        for ((role, text) in messages) {
            if (text.length > EXPORT_CHAR_LIMIT - length) throw TranscriptTooLargeException()
            val longestRun = backticks.findAll(text).maxOfOrNull { it.range.last - it.range.first + 1 } ?: 0
            val fenceLength = maxOf(3, longestRun + 1)
            val heading = if (role == TranscriptRole.User) userLabel else assistantLabel
            if (length.toLong() + text.length + 2L * fenceLength + heading.length + 12 > EXPORT_CHAR_LIMIT) {
                throw TranscriptTooLargeException()
            }
            val fence = "`".repeat(fenceLength)
            append("\n## ").append(heading).append("\n\n")
            append(fence).append('\n').append(text)
            if (!text.endsWith('\n')) append('\n')
            append(fence).append('\n')
        }
    }

    private fun List<ContentBlock>.textBody(): String =
        filterIsInstance<ContentBlock.Text>().joinToString("\n") { it.text }

    private fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC).replace(whitespace, " ").trim()
}

internal class TranscriptTooLargeException : IllegalStateException()
