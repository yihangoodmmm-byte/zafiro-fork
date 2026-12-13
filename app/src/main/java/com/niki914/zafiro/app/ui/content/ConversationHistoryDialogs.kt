package com.niki914.zafiro.app.ui.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.niki914.uikit.infra.ConfirmationLiquidDialog
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.CONVERSATION_TRASH_KEEP_DAYS
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryIntent
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryUiState
import com.niki914.zafiro.app.ui.model.conversation.HistoryPanel

@Composable
internal fun ConversationHistoryDialogs(
    state: ConversationHistoryUiState,
    onIntent: (ConversationHistoryIntent) -> Unit,
) {
    val target = state.panelConversation
    val original = target?.let { ConversationFormatter.sanitizeDisplayTitle(it.title) }.orEmpty()
    val trimmed = state.renameDraft.trim()
    val dismiss = { onIntent(ConversationHistoryIntent.ClosePanel) }
    InputLiquidDialog(
        visible = state.panel == HistoryPanel.Rename && target != null,
        onDismissRequest = dismiss,
        title = stringResource(R.string.ui_conversation_rename_dialog_title),
        value = state.renameDraft,
        onValueChange = { onIntent(ConversationHistoryIntent.ChangeTitle(it)) },
        placeholder = stringResource(R.string.ui_conversation_rename_dialog_hint),
        hint = if ((target?.versionIds?.size ?: 0) > 1) stringResource(R.string.library_rename_group) else null,
        positiveButtonText = stringResource(R.string.ui_conversation_rename_dialog_confirm),
        positiveEnabled = trimmed.isNotEmpty() && trimmed != original.trim(),
        onPositiveClick = { if (target != null) onIntent(ConversationHistoryIntent.Rename(target.id, trimmed)) },
    )

    val batch = state.showBatchDeleteConfirmation
    val deleting = state.panel == HistoryPanel.Delete && target != null
    val rows = if (batch) state.conversations.filter { it.rootId in state.selectedIds } else listOfNotNull(target)
    val closeConfirmation = {
        if (batch) onIntent(ConversationHistoryIntent.DismissBatchDeleteConfirmation) else dismiss()
    }
    val name = original.ifBlank { stringResource(R.string.ui_conversation_history_untitled) }
    val impact = stringResource(
        R.string.library_impact, rows.size, rows.sumOf { it.versionIds.size }, CONVERSATION_TRASH_KEEP_DAYS,
    )
    val current = state.activeConversationId
    val activeWarning = if (current != null && rows.any { current in it.versionIds }) {
        "\n" + stringResource(R.string.library_active_warning)
    } else ""
    ConfirmationLiquidDialog(
        visible = batch || deleting,
        onDismissRequest = closeConfirmation,
        title = stringResource(R.string.library_move),
        text = (if (batch) "" else name.take(60) + "\n\n") + impact + activeWarning,
        negativeButtonText = stringResource(R.string.dialog_cancel),
        positiveButtonText = stringResource(R.string.library_move),
        onNegativeClick = closeConfirmation,
        onPositiveClick = {
            if (batch) onIntent(ConversationHistoryIntent.ConfirmBatchDelete)
            else if (target != null) onIntent(ConversationHistoryIntent.Delete(target.id))
        },
    )
}
