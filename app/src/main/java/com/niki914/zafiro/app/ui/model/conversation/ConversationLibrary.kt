package com.niki914.zafiro.app.ui.model.conversation

import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.repo.PinnedConversation

/** 抽屉和时间线共享分组。兼容保存在任一旧版本上的置顶，打开时仍选择最新版本。 */
internal data class ConversationLibrary(
    val pinned: List<ConversationSummary>,
    val recent: List<ConversationSummary>,
)

internal fun conversationLibrary(
    conversations: List<ConversationSummary>,
    pins: List<PinnedConversation>,
): ConversationLibrary {
    val times = pins.associate { it.id to it.pinnedAt }
    val pinned = mutableListOf<Pair<ConversationSummary, Long>>()
    val recent = mutableListOf<ConversationSummary>()
    for (row in conversations) {
        val at = times[row.rootId] ?: row.versionIds.mapNotNull { times[it] }.maxOrNull()
        if (at == null) recent += row else pinned += row to maxOf(at, row.updatedAt)
    }
    return ConversationLibrary(pinned.sortedByDescending { it.second }.map { it.first }, recent)
}
