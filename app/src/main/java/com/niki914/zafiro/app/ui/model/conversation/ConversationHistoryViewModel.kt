package com.niki914.zafiro.app.ui.model.conversation

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.niki914.uikit.base.ComposeMVIViewModel
import com.niki914.zafiro.api.AgentManager
import com.niki914.zafiro.api.model.AgentState
import com.niki914.zafiro.api.model.isRunning
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationArchive
import com.niki914.zafiro.app.conversation.ConversationRepo
import com.niki914.zafiro.app.conversation.TranscriptTooLargeException
import com.niki914.zafiro.business.application.ApplicationService
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.conversation.TrashedConversation
import com.niki914.zafiro.repo.PinnedConversation
import com.niki914.zafiro.repo.XRepo
import com.niki914.zafiro.service.requireService
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.api.util.tryOrDefault
import com.niki914.zafiro.api.util.tryIgnore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class ConversationHistoryViewModelDependencies(
    val observeConversations: () -> Flow<List<ConversationSummary>>,
    val loadPinnedConversations: suspend () -> List<PinnedConversation>,
    val deleteConversation: suspend (String) -> Unit,
    val renameConversation: suspend (String, String) -> Unit,
    val forkConversation: suspend (String) -> String?,
    val setConversationPinned: suspend (String, Boolean) -> Unit,
    val destroyAgent: (String) -> Unit = { id ->
        tryIgnore {
            requireService<AgentManager>().destroy(
                id
            )
        }
    },
    val setHasUnread: suspend (String, Boolean) -> Unit = { id, unread ->
        ConversationRepo.setHasUnread(id, unread)
    },
    val observeActiveStates: () -> Flow<Map<String, AgentState>> = {
        tryOrDefault(MutableStateFlow(emptyMap())) { requireService<AgentManager>().activeStates }
    },
    val branchGroupIds: suspend (String) -> List<String> = { listOf(it) },
    val observeTrash: () -> Flow<List<TrashedConversation>> = { flowOf(emptyList()) },
    val restoreTrash: suspend (String) -> Boolean = { false },
    val purgeTrash: suspend (String) -> Boolean = { false },
    val expireTrash: suspend () -> Unit = {},
) {
    companion object {
        val Default = ConversationHistoryViewModelDependencies(
            observeConversations = { ConversationRepo.observeConversations() },
            loadPinnedConversations = { XRepo.pinnedConversations() },
            branchGroupIds = ConversationRepo::branchGroupIds,
            observeTrash = ConversationRepo::observeTrash,
            restoreTrash = ConversationRepo::restoreTrash,
            purgeTrash = ConversationRepo::purgeTrash,
            expireTrash = ConversationRepo::expireTrash,
            deleteConversation = { id -> ConversationRepo.deleteConversation(id) },
            renameConversation = { id, title -> ConversationRepo.renameConversation(id, title) },
            forkConversation = { id -> ConversationRepo.forkConversation(id) },
            setConversationPinned = { id, pinned -> XRepo.setConversationPinned(id, pinned) },
            destroyAgent = { id -> tryIgnore { requireService<AgentManager>().destroy(id) } },
            setHasUnread = { id, unread -> ConversationRepo.setHasUnread(id, unread) },
            observeActiveStates = {
                tryOrDefault(MutableStateFlow(emptyMap())) { requireService<AgentManager>().activeStates }
            },
        )
    }
}

internal class ConversationHistoryViewModel internal constructor(
    private val dependencies: ConversationHistoryViewModelDependencies,
) : ComposeMVIViewModel<
        ConversationHistoryIntent,
        ConversationHistoryUiState,
        ConversationHistoryEffect,
        >() {

    constructor() : this(ConversationHistoryViewModelDependencies.Default)

    override fun initUiState(): ConversationHistoryUiState =
        ConversationHistoryUiState(isLoading = true)

    override suspend fun handleIntent(intent: ConversationHistoryIntent) {
        when (intent) {
            ConversationHistoryIntent.Load -> load()
            ConversationHistoryIntent.OpenTrash -> openTrash()
            ConversationHistoryIntent.CloseTrash -> closeTrash()
            is ConversationHistoryIntent.RestoreTrash -> if (currentState.trashOpen) {
                performTrashAction { dependencies.restoreTrash(intent.rootId) }
            }
            is ConversationHistoryIntent.RequestPurge -> if (currentState.trashOpen) {
                updateState { copy(purgeCandidate = trashedConversations.firstOrNull { it.summary.rootId == intent.rootId }) }
            }
            ConversationHistoryIntent.DismissPurge -> updateState { copy(purgeCandidate = null) }
            ConversationHistoryIntent.ConfirmPurge -> {
                val candidate = currentState.purgeCandidate
                updateState { copy(purgeCandidate = null) }
                if (currentState.trashOpen && candidate != null) {
                    performTrashAction { dependencies.purgeTrash(candidate.summary.rootId) }
                }
            }
            ConversationHistoryIntent.OpenSearch -> updateState { copy(searching = true) }
            ConversationHistoryIntent.CloseSearch -> closeSearch()
            is ConversationHistoryIntent.Search -> search(intent.query, currentState.searchScope)
            is ConversationHistoryIntent.SetSearchScope -> search(currentState.query, intent.scope)
            is ConversationHistoryIntent.RequestExport -> updateState {
                if (exportInProgress) this else copy(exportConfirmationId = intent.id)
            }
            ConversationHistoryIntent.DismissExport -> updateState { copy(exportConfirmationId = null) }
            ConversationHistoryIntent.ConfirmExport -> prepareExport()
            is ConversationHistoryIntent.SaveExport -> saveExport(intent.uri)
            ConversationHistoryIntent.ExportPickerLaunched -> updateState { copy(exportReady = false) }
            ConversationHistoryIntent.ExportPickerUnavailable -> {
                if (pendingMarkdown != null) {
                    pendingMarkdown = null
                    finishExport(R.string.ui_history_export_picker_unavailable)
                }
            }
            is ConversationHistoryIntent.SetActiveConversation -> updateState {
                copy(activeConversationId = intent.id)
            }

            is ConversationHistoryIntent.ClearUnread -> clearUnread(intent.id)
            ConversationHistoryIntent.EnterSelection -> updateState { copy(selecting = true) }
            ConversationHistoryIntent.ExitSelection -> updateState {
                copy(
                    selecting = false,
                    selectedIds = emptySet(),
                    showBatchDeleteConfirmation = false,
                )
            }

            is ConversationHistoryIntent.ToggleSelection -> toggleSelection(intent.id)
            is ConversationHistoryIntent.Delete -> delete(intent.id)
            is ConversationHistoryIntent.Rename -> rename(intent.id, intent.title)
            is ConversationHistoryIntent.Fork -> fork(intent.id)
            is ConversationHistoryIntent.SetPinned -> setPinned(intent.id, intent.pinned)
            is ConversationHistoryIntent.BatchSetPinned -> batchSetPinned(intent.pinned)
            ConversationHistoryIntent.RequestBatchDelete -> requestBatchDelete()
            ConversationHistoryIntent.DismissBatchDeleteConfirmation -> dismissBatchDeleteConfirmation()
            ConversationHistoryIntent.ConfirmBatchDelete -> confirmBatchDelete()
            is ConversationHistoryIntent.ActiveConversationDeleted -> afterDelete(intent.id)
            is ConversationHistoryIntent.DeleteFailed -> updateState {
                copy(deleteErrorMessage = intent.message)
            }
        }
    }

    private var trashJob: Job? = null

    private fun openTrash() {
        trashJob?.cancel()
        updateState { copy(trashOpen = true, trashLoading = true, trashActionError = false, purgeCandidate = null) }
        trashJob = viewModelScope.launch {
            runCatchingCancellable {
                dependencies.expireTrash()
                dependencies.observeTrash().collect { rows ->
                    updateState { copy(trashedConversations = rows, trashLoading = false) }
                }
            }.onFailure {
                updateState { copy(trashLoading = false, trashActionError = true) }
            }
        }
    }

    private fun closeTrash() {
        trashJob?.cancel()
        trashJob = null
        updateState {
            copy(trashOpen = false, trashLoading = false, trashedConversations = emptyList(),
                trashActionError = false, purgeCandidate = null)
        }
    }

    private suspend fun performTrashAction(action: suspend () -> Boolean) {
        val succeeded = runCatchingCancellable { action() }.getOrDefault(false)
        updateState { copy(trashActionError = !succeeded) }
    }

    private var searchJob: Job? = null
    private var pendingMarkdown: String? = null

    private fun closeSearch() {
        searchJob?.cancel()
        updateState {
            copy(
                searching = false, query = "", searchScope = ConversationSearchScope.All,
                searchResults = null, searchInProgress = false, searchFailed = false,
            )
        }
    }

    private fun search(input: String, scope: ConversationSearchScope) {
        if (!currentState.searching) return
        val query = input.take(400).dropLastWhile { Character.isHighSurrogate(it) }
        searchJob?.cancel()
        updateState {
            copy(
                query = query, searchScope = scope, searchResults = null,
                searchInProgress = query.isNotBlank(), searchFailed = false,
            )
        }
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(250)
            runCatchingCancellable {
                val pinnedIds = if (scope == ConversationSearchScope.Pinned) {
                    dependencies.loadPinnedConversations().map { it.id }.toSet()
                } else {
                    null
                }
                ConversationArchive.searchTranscripts(
                    query = query,
                    pinnedIds = pinnedIds,
                    unreadOnly = scope == ConversationSearchScope.Unread,
                )
            }.fold(
                onSuccess = { results -> updateState { copy(searchResults = results, searchInProgress = false) } },
                onFailure = { updateState { copy(searchFailed = true, searchInProgress = false) } },
            )
        }
    }

    private fun prepareExport() {
        val id = currentState.exportConfirmationId ?: return
        if (currentState.exportInProgress) return
        updateState { copy(exportConfirmationId = null, exportInProgress = true, exportReady = false) }
        viewModelScope.launch {
            runCatchingCancellable {
                val app = requireService<ApplicationService>().getApplication()
                ConversationArchive.exportTranscript(
                    id,
                    app.getString(R.string.ui_conversation_history_untitled),
                    app.getString(R.string.ui_history_role_user),
                    app.getString(R.string.ui_history_role_assistant),
                )
            }.fold(
                onSuccess = { markdown ->
                    if (markdown == null) {
                        finishExport(R.string.ui_history_export_empty)
                    } else {
                        pendingMarkdown = markdown
                        updateState { copy(exportReady = true) }
                    }
                },
                onFailure = { error ->
                    finishExport(if (error is TranscriptTooLargeException) {
                        R.string.ui_history_export_too_large
                    } else {
                        R.string.ui_history_export_failed
                    })
                },
            )
        }
    }

    private fun saveExport(uri: Uri?) {
        val markdown = pendingMarkdown ?: return
        pendingMarkdown = null
        if (uri == null) {
            updateState { copy(exportInProgress = false, exportReady = false) }
            return
        }
        viewModelScope.launch {
            runCatchingCancellable {
                withContext(Dispatchers.IO) {
                    val resolver = requireService<ApplicationService>().getApplication().contentResolver
                    require(uri.scheme == "content")
                    val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException()
                    stream.bufferedWriter(Charsets.UTF_8).use { it.write(markdown) }
                }
            }.fold(
                onSuccess = { finishExport(R.string.ui_history_export_saved) },
                onFailure = { finishExport(R.string.ui_history_export_failed) },
            )
        }
    }

    private fun finishExport(resourceId: Int) {
        updateState { copy(exportInProgress = false, exportReady = false) }
        sendEffect(ConversationHistoryEffect.ShowExportMessage(resourceId))
    }

    private fun toggleSelection(id: String) {
        updateState {
            copy(selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id)
        }
    }

    private var observeJob: Job? = null

    private fun load() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            combine(
                dependencies.observeConversations().distinctUntilChanged(),
                dependencies.observeActiveStates(),
            ) { conversations, activeStates ->
                conversations to activeStates
            }
                .catch { throwable ->
                    updateState {
                        copy(
                            isLoading = false,
                            errorMessage = throwable.message ?: throwable::class.java.simpleName,
                        )
                    }
                }
                .collect { (conversations, activeStates) ->
                    val runStates = calculateRunStates(
                        conversations = conversations,
                        activeStates = activeStates,
                    )
                    val pinnedConversations = loadPinnedSafely()
                    updateState {
                        copy(
                            isLoading = false,
                            conversations = conversations,
                            pinnedConversations = pinnedConversations,
                            runStates = runStates,
                            errorMessage = null,
                            deleteErrorMessage = null,
                        )
                    }
                }
        }
    }

    private fun calculateRunStates(
        conversations: List<ConversationSummary>,
        activeStates: Map<String, AgentState>,
    ): Map<String, ConversationRunState> {
        val result = mutableMapOf<String, ConversationRunState>()
        for (summary in conversations) {
            val state = activeStates[summary.id]
            val runState = when {
                state is AgentState.WaitingApproval -> ConversationRunState.WaitingApproval
                state?.isRunning == true -> ConversationRunState.Running
                summary.hasUnread -> ConversationRunState.UnreadCompleted
                else -> ConversationRunState.Idle
            }
            if (runState != ConversationRunState.Idle) {
                result[summary.id] = runState
            }
        }
        return result
    }

    private suspend fun clearUnread(id: String) {
        tryIgnore { dependencies.setHasUnread(id, false) }
    }

    private suspend fun loadPinnedSafely(): List<PinnedConversation> =
        tryOrDefault(emptyList()) { dependencies.loadPinnedConversations() }

    private suspend fun refreshPinned() {
        val pinned = loadPinnedSafely()
        updateState { copy(pinnedConversations = pinned) }
    }

    private suspend fun delete(id: String) {
        updateState { copy(deleteErrorMessage = null) }
        runCatchingCancellable {
            val branchIds = dependencies.branchGroupIds(id)
            val activeId = currentState.activeConversationId
            if (activeId != null && (activeId == id || activeId in branchIds)) {
                sendEffect(ConversationHistoryEffect.DeleteActiveConversation(id))
                return
            }
            branchIds.ifEmpty { listOf(id) }.forEach(dependencies.destroyAgent)
            dependencies.deleteConversation(id)
        }.fold(
            onSuccess = { afterDelete(id) },
            onFailure = { throwable ->
                updateState {
                    copy(
                        deleteErrorMessage = throwable.message ?: throwable::class.java.simpleName,
                    )
                }
            },
        )
    }

    /** 删除成功后的收尾：解置顶；活动会话由宿主删完后经同样路径收尾。列表行变动由 Room Flow 自动推送。 */
    private suspend fun afterDelete(id: String) {
        tryIgnore { dependencies.setConversationPinned(id, false) }
        refreshPinned()
    }

    private suspend fun rename(id: String, title: String) {
        tryIgnore { dependencies.renameConversation(id, title) }
    }

    private suspend fun fork(id: String) {
        runCatchingCancellable { dependencies.forkConversation(id) }.onSuccess { newId ->
            if (newId != null) {
                sendEffect(ConversationHistoryEffect.OpenConversation(newId))
            }
        }
    }

    private suspend fun setPinned(id: String, pinned: Boolean) {
        runCatchingCancellable { dependencies.setConversationPinned(id, pinned) }.onSuccess {
            refreshPinned()
        }
    }

    private suspend fun batchSetPinned(pinned: Boolean) {
        val ids = currentState.selectedIds
        if (ids.isEmpty()) return
        ids.forEach { id ->
            tryIgnore { dependencies.setConversationPinned(id, pinned) }
        }
        refreshPinned()
    }

    private fun requestBatchDelete() {
        if (currentState.selectedIds.isEmpty()) return
        updateState { copy(showBatchDeleteConfirmation = true) }
    }

    private fun dismissBatchDeleteConfirmation() {
        updateState { copy(showBatchDeleteConfirmation = false) }
    }

    private suspend fun confirmBatchDelete() {
        val targetIds = currentState.selectedIds
        if (targetIds.isEmpty()) {
            updateState { copy(showBatchDeleteConfirmation = false) }
            return
        }
        val activeId = currentState.activeConversationId
        var activeTargetId: String? = null

        updateState {
            copy(
                selecting = false,
                selectedIds = emptySet(),
                showBatchDeleteConfirmation = false,
                deleteErrorMessage = null,
            )
        }

        var failureMessage: String? = null
        targetIds.forEach { id ->
            runCatchingCancellable {
                val branchIds = dependencies.branchGroupIds(id)
                if (activeId != null && (id == activeId || activeId in branchIds)) {
                    activeTargetId = id
                } else {
                    branchIds.ifEmpty { listOf(id) }.forEach(dependencies.destroyAgent)
                    dependencies.deleteConversation(id)
                    dependencies.setConversationPinned(id, false)
                }
            }.onFailure { throwable ->
                if (failureMessage == null) {
                    failureMessage = throwable.message ?: throwable::class.java.simpleName
                }
            }
        }

        if (failureMessage != null) {
            updateState { copy(deleteErrorMessage = failureMessage) }
        }

        refreshPinned()
        activeTargetId?.let { sendEffect(ConversationHistoryEffect.DeleteActiveConversation(it)) }
    }
}
