package com.niki914.zafiro.app.conversation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal object ConversationArchive {
    private const val SEARCH_LIMIT = 60

    suspend fun searchTranscripts(
        query: String,
        pinnedIds: Set<String>?,
        unreadOnly: Boolean,
    ): ConversationSearchResults =
        withContext(Dispatchers.IO) {
            val term = ConversationTranscript.normalizeQuery(query)
            if (term.isEmpty() || pinnedIds?.isEmpty() == true) {
                return@withContext ConversationSearchResults(emptyList(), false)
            }
            val hits = mutableListOf<ConversationSearchHit>()
            for (summary in ConversationRepo.observeConversations().first()) {
                ensureActive()
                if (pinnedIds != null && summary.rootId !in pinnedIds && summary.versionIds.none { it in pinnedIds }) continue
                if (unreadOnly && !summary.hasUnread) continue
                val title = ConversationFormatter.sanitizeDisplayTitle(summary.title)
                val titleHit = ConversationTranscript.snippet(title, term)
                val hit = if (titleHit != null) {
                    ConversationSearchHit(summary, titleHit, role = null)
                } else {
                    val snapshot = ConversationRepo.getConversation(summary.id)?.snapshot ?: continue
                    ConversationTranscript.messages(snapshot).firstNotNullOfOrNull { message ->
                        ensureActive()
                        ConversationTranscript.snippet(message.text, term)?.let {
                            ConversationSearchHit(summary, it, message.role)
                        }
                    }
                }
                if (hit != null) {
                    if (hits.size == SEARCH_LIMIT) return@withContext ConversationSearchResults(hits, true)
                    hits += hit
                }
            }
            ConversationSearchResults(hits, false)
        }

    suspend fun exportTranscript(
        id: String,
        untitled: String,
        userLabel: String,
        assistantLabel: String,
    ): String? = withContext(Dispatchers.IO) {
        val record = ConversationRepo.getConversation(id) ?: return@withContext null
        val title = ConversationFormatter.sanitizeDisplayTitle(record.summary.title).ifBlank { untitled }
        val messages = ConversationTranscript.messages(record.snapshot).map { message ->
            ensureActive()
            message
        }.constrainOnce().iterator()
        if (!messages.hasNext()) return@withContext null
        ConversationTranscript.markdown(title, userLabel, assistantLabel, messages.asSequence())
    }
}
