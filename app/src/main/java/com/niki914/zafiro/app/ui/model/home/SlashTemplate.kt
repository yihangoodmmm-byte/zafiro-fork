package com.niki914.zafiro.app.ui.model.home

import androidx.compose.ui.text.input.TextFieldValue
import com.niki914.zafiro.app.R

enum class SlashTemplate(val token: String, val titleRes: Int, val bodyRes: Int) {
    Plan("/plan", R.string.slash_plan_title, R.string.slash_plan_body),
    Review("/review", R.string.slash_review_title, R.string.slash_review_body),
    Fix("/fix", R.string.slash_fix_title, R.string.slash_fix_body),
    Explain("/explain", R.string.slash_explain_title, R.string.slash_explain_body),
}

data class SlashEdit(
    val value: TextFieldValue,
    val epoch: Int,
    val conversationId: String?,
    val workspacePath: String?,
) {
    fun belongsTo(state: HomeChatUiState): Boolean = epoch == state.draftEpoch &&
        conversationId == state.currentConversationId && workspacePath == state.workspacePath

    val trigger: IntRange?
        get() {
            if (!value.selection.collapsed || value.composition != null) return null
            val text = value.text
            val end = value.selection.end
            if (end < text.length && !text[end].isWhitespace() && text[end] !in ",.!?;:，。！？；：、)]}）】") return null
            var start = end
            while (start > 0 && (text[start - 1] in 'a'..'z' || text[start - 1] in 'A'..'Z')) start--
            if (start == 0 || text[start - 1] != '/') return null
            start--
            if (start > 0 && !text[start - 1].isWhitespace()) return null
            return start until end
        }

    val matches: List<SlashTemplate>
        get() = trigger?.let { range ->
            val query = value.text.substring(range)
            SlashTemplate.entries.filter { it.token.startsWith(query, ignoreCase = true) }
        }.orEmpty()
}

fun HomeChatUiState.activeSlash(): SlashEdit? = slashEdit?.takeIf {
    it.belongsTo(this) && it.value.text == input && !isLoadingConversation && pendingApproval == null &&
        dismissedSlash?.let { dismissed -> dismissed.belongsTo(this) &&
            dismissed.value.text == it.value.text && dismissed.trigger == it.trigger } != true &&
        (it.matches.isNotEmpty() || personalMatches(it).isNotEmpty())
}

fun HomeChatUiState.personalMatches(edit: SlashEdit): List<PersonalPrompt> {
    val range = edit.trigger ?: return emptyList()
    val prefix = edit.value.text.substring(range).drop(1)
    return personalPrompts.filter { it.name.startsWith(prefix, ignoreCase = true) }.sortedByDescending { it.pinned }
}

fun validPersonalPromptName(name: String): Boolean = name.length in 1..24 &&
    name.all { it in 'a'..'z' } && SlashTemplate.entries.none { it.token == "/$name" }
