package com.niki914.zafiro.app.ui.model.home

import androidx.compose.ui.text.TextRange

data class MentionEntry(val path: String, val directory: Boolean) {
    val name: String get() = path.substringAfterLast('/')
}

data class ProjectMention(
    val owner: SlashEdit,
    val directory: String,
    val entries: List<MentionEntry>? = null,
    val unavailable: Boolean = false,
    val missing: Boolean = false,
)

fun SlashEdit.mentionRange(): IntRange? {
    if (!value.selection.collapsed || value.composition != null) return null
    val text = value.text
    val end = value.selection.end
    if (end < text.length && !text[end].isWhitespace() && text[end] !in ",.!?;:，。！？；：、)]}）】") return null
    var start = end
    while (start > 0 && !text[start - 1].isWhitespace()) start--
    if (start == end || text[start] != '@') return null
    if (text.substring(start + 1, end).any { it in "@/\\`" }) return null
    return start until end
}

internal fun SlashEdit.sameMentionAnchor(next: SlashEdit): Boolean {
    val start = mentionRange()?.first ?: return false
    return start == next.mentionRange()?.first &&
        value.text.regionMatches(0, next.value.text, 0, start + 1)
}

internal fun SlashEdit.rebaseDismissedMention(next: SlashEdit): SlashEdit? {
    val range = mentionRange() ?: return null
    val old = value.text
    val text = next.value.text
    val prefix = old.commonPrefixWith(text).length
    val suffix = old.substring(prefix).commonSuffixWith(text.substring(prefix)).length
    val end = range.last + 1
    val offset = when {
        end <= prefix -> 0
        range.first >= old.length - suffix -> text.length - old.length
        else -> return null
    }
    val moved = next.copy(value = next.value.copy(selection = TextRange(end + offset), composition = null))
    val movedRange = moved.mentionRange() ?: return null
    return moved.takeIf { movedRange.first == range.first + offset && text.substring(movedRange) == old.substring(range) }
}

fun HomeChatUiState.activeMention(): SlashEdit? = slashEdit?.takeIf {
    it.belongsTo(this) && it.value.text == input && !isLoadingConversation && pendingApproval == null &&
        it.mentionRange() != null && dismissedSlash?.let { dismissed ->
            dismissed.belongsTo(this) && dismissed.value.text == it.value.text && dismissed.mentionRange() == it.mentionRange()
        } != true
}

internal fun mentionText(path: String): String {
    val fence = "`".repeat(1 + (Regex("`+").findAll(path).maxOfOrNull { it.value.length } ?: 0))
    val pad = if (path.first().let { it == '`' || it == ' ' } || path.last().let { it == '`' || it == ' ' }) " " else ""
    return fence + pad + path + pad + fence
}
