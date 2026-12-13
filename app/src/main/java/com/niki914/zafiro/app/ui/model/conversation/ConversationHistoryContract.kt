package com.niki914.zafiro.app.ui.model.conversation

import android.net.Uri
import com.niki914.zafiro.app.conversation.ConversationSearchResults
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.conversation.TrashedConversation
import com.niki914.zafiro.repo.PinnedConversation

internal enum class HistoryPanel { Options, Rename, Delete }

internal data class TrashReceipt(val rootId: String, val wasPinned: Boolean)

internal enum class ConversationSearchScope { All, Pinned, Unread }

/**
 * 历史对话页的界面状态。
 *
 * [activeConversationId] 由 route 经 [ConversationHistoryIntent.SetActiveConversation] 同步进来：
 * 它驱动当前会话组的标记，并决定删除时是否由宿主先切换到新对话。
 */
internal data class ConversationHistoryUiState(
    val isLoading: Boolean = false,
    val conversations: List<ConversationSummary> = emptyList(),
    val pinnedConversations: List<PinnedConversation> = emptyList(),
    val runStates: Map<String, ConversationRunState> = emptyMap(),
    val errorMessage: String? = null,
    val deleteErrorMessage: String? = null,
    val activeConversationId: String? = null,
    val panel: HistoryPanel? = null,
    val panelConversation: ConversationSummary? = null,
    val renameDraft: String = "",
    val undoTargets: List<TrashReceipt> = emptyList(),
    val movingToTrash: Boolean = false,
    val selecting: Boolean = false,
    /** 选择属于对话组，不能随最近更新的版本变化。 */
    val selectedIds: Set<String> = emptySet(),
    val showBatchDeleteConfirmation: Boolean = false,
    val searching: Boolean = false,
    val query: String = "",
    val searchScope: ConversationSearchScope = ConversationSearchScope.All,
    val searchInProgress: Boolean = false,
    val searchFailed: Boolean = false,
    val searchResults: ConversationSearchResults? = null,
    val exportConfirmationId: String? = null,
    val exportInProgress: Boolean = false,
    val exportReady: Boolean = false,
    val trashOpen: Boolean = false,
    val trashLoading: Boolean = false,
    val trashedConversations: List<TrashedConversation> = emptyList(),
    val trashActionError: Boolean = false,
    val purgeCandidate: TrashedConversation? = null,
)

internal sealed interface ConversationHistoryIntent {
    data class ShowPanel(val id: String, val panel: HistoryPanel) : ConversationHistoryIntent
    data object ClosePanel : ConversationHistoryIntent
    data class ChangeTitle(val value: String) : ConversationHistoryIntent
    data object UndoTrash : ConversationHistoryIntent
    data object DismissUndo : ConversationHistoryIntent
    data object ToggleAll : ConversationHistoryIntent
    data object OpenTrash : ConversationHistoryIntent
    data object CloseTrash : ConversationHistoryIntent
    data class RestoreTrash(val rootId: String) : ConversationHistoryIntent
    data class RequestPurge(val rootId: String) : ConversationHistoryIntent
    data object DismissPurge : ConversationHistoryIntent
    data object ConfirmPurge : ConversationHistoryIntent
    data object OpenSearch : ConversationHistoryIntent
    data object CloseSearch : ConversationHistoryIntent
    data class Search(val query: String) : ConversationHistoryIntent
    data class SetSearchScope(val scope: ConversationSearchScope) : ConversationHistoryIntent
    data class RequestExport(val id: String) : ConversationHistoryIntent
    data object DismissExport : ConversationHistoryIntent
    data object ConfirmExport : ConversationHistoryIntent
    data class SaveExport(val uri: Uri?) : ConversationHistoryIntent
    data object ExportPickerLaunched : ConversationHistoryIntent
    data object ExportPickerUnavailable : ConversationHistoryIntent
    data object Load : ConversationHistoryIntent
    data class SetActiveConversation(val id: String?) : ConversationHistoryIntent
    data class ClearUnread(val id: String) : ConversationHistoryIntent
    data object EnterSelection : ConversationHistoryIntent
    data object ExitSelection : ConversationHistoryIntent
    data class ToggleSelection(val rootId: String) : ConversationHistoryIntent
    data class Delete(val id: String) : ConversationHistoryIntent
    data class Rename(val id: String, val title: String) : ConversationHistoryIntent
    data class Fork(val id: String) : ConversationHistoryIntent
    data class SetPinned(val id: String, val pinned: Boolean) : ConversationHistoryIntent
    data class BatchSetPinned(val pinned: Boolean) : ConversationHistoryIntent
    data object RequestBatchDelete : ConversationHistoryIntent
    data object DismissBatchDeleteConfirmation : ConversationHistoryIntent
    data object ConfirmBatchDelete : ConversationHistoryIntent

    /** 宿主已删除活动会话：route 转发 [ConversationHistoryEffect.DeleteActiveConversation] 后回报结果。 */
    data class ActiveConversationDeleted(val id: String) : ConversationHistoryIntent

    /** 会话删除失败（含活动会话删除失败）。 */
    data class DeleteFailed(val message: String) : ConversationHistoryIntent
}

internal sealed interface ConversationHistoryEffect {
    data class ShowMessage(val resourceId: Int) : ConversationHistoryEffect
    data class ShowExportMessage(val resourceId: Int) : ConversationHistoryEffect
    /** 打开某个会话；分叉产生的新会话也走这里。 */
    data class OpenConversation(val id: String) : ConversationHistoryEffect

    /** 删除的是当前活动会话，须交由 route 转给宿主（ZafiroApp）处理。 */
    data class DeleteActiveConversation(val id: String) : ConversationHistoryEffect
}
