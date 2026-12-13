package com.niki914.zafiro.app.ui.model.conversation

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.niki914.uikit.base.ComposeMVIViewModel
import com.niki914.zafiro.api.AgentManager
import com.niki914.zafiro.api.model.AgentState
import com.niki914.zafiro.api.model.isRunning
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.api.util.tryIgnore
import com.niki914.zafiro.api.util.tryOrDefault
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationArchive
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.conversation.ConversationRepo
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.conversation.TranscriptTooLargeException
import com.niki914.zafiro.app.conversation.TrashedConversation
import com.niki914.zafiro.business.application.ApplicationService
import com.niki914.zafiro.repo.PinnedConversation
import com.niki914.zafiro.repo.XRepo
import com.niki914.zafiro.service.requireService
import java.io.IOException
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
            is ConversationHistoryIntent.ShowPanel -> {
                val row = currentState.conversations.firstOrNull { intent.id in it.versionIds } ?: return
                updateState {
                    copy(
                        panel = intent.panel,
                        panelConversation = row,
                        renameDraft = ConversationFormatter.sanitizeDisplayTitle(row.title),
                    )
                }
            }
            ConversationHistoryIntent.ClosePanel -> closePanel()
            is ConversationHistoryIntent.ChangeTitle -> updateState { copy(renameDraft = intent.value) }
            ConversationHistoryIntent.UndoTrash -> undoTrash()
            ConversationHistoryIntent.DismissUndo -> updateState {
                copy(undoTargets = emptyList(), deleteErrorMessage = null)
            }
            ConversationHistoryIntent.ToggleAll -> updateState {
                val ids = conversations.mapTo(mutableSetOf()) { it.rootId }
                if (!selecting) this else copy(selectedIds = if (ids == selectedIds) emptySet() else ids)
            }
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

            is ConversationHistoryIntent.ToggleSelection -> toggleSelection(intent.rootId)
            is ConversationHistoryIntent.Delete -> delete(intent.id)
            is ConversationHistoryIntent.Rename -> rename(intent.id, intent.title)
            is ConversationHistoryIntent.Fork -> fork(intent.id)
            is ConversationHistoryIntent.SetPinned -> setPinned(intent.id, intent.pinned)
            is ConversationHistoryIntent.BatchSetPinned -> batchSetPinned(intent.pinned)
            ConversationHistoryIntent.RequestBatchDelete -> requestBatchDelete()
            ConversationHistoryIntent.DismissBatchDeleteConfirmation -> dismissBatchDeleteConfirmation()
            ConversationHistoryIntent.ConfirmBatchDelete -> confirmBatchDelete()
            is ConversationHistoryIntent.ActiveConversationDeleted -> {
                pendingActive?.takeIf { it.id == intent.id }?.let { recordDeletion(it) }
                pendingActive = null
                refreshPinned()
                updateState { copy(movingToTrash = false) }
            }
            is ConversationHistoryIntent.DeleteFailed -> {
                pendingActive = null
                updateState { copy(deleteErrorMessage = intent.message, movingToTrash = false) }
            }
        }
    }

    private fun closePanel() {
        updateState { copy(panel = null, panelConversation = null, renameDraft = "") }
    }

    private fun showFailure() = sendEffect(ConversationHistoryEffect.ShowMessage(R.string.library_failed))

    private var trashJob: Job? = null

    private fun openTrash() {
        trashJob?.cancel()
        updateState {
            copy(
                trashOpen = true, trashLoading = true, trashActionError = false,
                purgeCandidate = null, undoTargets = emptyList(), deleteErrorMessage = null,
            )
        }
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
                onSuccess = { results ->
                    updateState {
                        if (!searching || this.query != query || searchScope != scope) this
                        else copy(searchResults = results, searchInProgress = false)
                    }
                },
                onFailure = {
                    updateState {
                        if (!searching || this.query != query || searchScope != scope) this
                        else copy(searchFailed = true, searchInProgress = false)
                    }
                },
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

    private fun toggleSelection(rootId: String) {
        updateState {
            copy(selectedIds = if (rootId in selectedIds) selectedIds - rootId else selectedIds + rootId)
        }
    }

    private var observeJob: Job? = null

    private fun load() {
        if (observeJob?.isActive == true) return
        updateState { copy(isLoading = true, errorMessage = null) }
        observeJob = viewModelScope.launch {
            // 置顶在进入和写入之后刷新，不在每次 Agent 状态变化时读设置文件。
            refreshPinned()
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
                    updateState {
                        val retained: Set<String> = if (selectedIds.isEmpty()) emptySet() else {
                            conversations.mapNotNullTo(mutableSetOf()) { row ->
                                row.rootId.takeIf { it in selectedIds }
                            }
                        }
                        val target = panelConversation?.let { old ->
                            conversations.firstOrNull { it.rootId == old.rootId }
                        }
                        copy(
                            isLoading = false,
                            conversations = conversations,
                            runStates = runStates,
                            errorMessage = null,
                            panel = if (target == null) null else panel,
                            panelConversation = target,
                            selectedIds = retained,
                            showBatchDeleteConfirmation = showBatchDeleteConfirmation && retained == selectedIds,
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
            val states = summary.versionIds.mapNotNull { activeStates[it] }
            val runState = when {
                states.any { it is AgentState.WaitingApproval } -> ConversationRunState.WaitingApproval
                states.any { it.isRunning } -> ConversationRunState.Running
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

    private data class DeleteTarget(
        val id: String,
        val rootId: String,
        val pinIds: Set<String>,
    )

    // 活动会话由宿主销毁。Room 可能先移除它，必须在交给宿主之前保留根标识。
    private var pendingActive: DeleteTarget? = null

    private fun targetFor(id: String): DeleteTarget {
        val row = currentState.conversations.firstOrNull { id in it.versionIds }
        val pins = currentState.pinnedConversations.mapTo(mutableSetOf()) { it.id }
        return row?.asTarget(pins) ?: DeleteTarget(id, id, setOf(id).intersect(pins))
    }

    private fun ConversationSummary.asTarget(pins: Set<String>): DeleteTarget {
        val marked = versionIds.filterTo(mutableSetOf()) { it in pins }
        if (rootId in pins) marked += rootId
        return DeleteTarget(id, rootId, marked)
    }

    private fun selectedTargets(): List<DeleteTarget> {
        val state = currentState
        val pins = state.pinnedConversations.mapTo(mutableSetOf()) { it.id }
        return state.conversations.mapNotNull { row ->
            if (row.rootId in state.selectedIds) row.asTarget(pins) else null
        }
    }

    private suspend fun delete(id: String) {
        closePanel()
        moveToTrash(listOf(targetFor(id)))
    }

    private suspend fun moveToTrash(targets: List<DeleteTarget>) {
        if (targets.isEmpty() || currentState.movingToTrash) return
        val activeId = currentState.activeConversationId
        updateState { copy(undoTargets = emptyList(), deleteErrorMessage = null, movingToTrash = true) }
        for (target in targets) {
            runCatchingCancellable {
                val versions = dependencies.branchGroupIds(target.id).ifEmpty { listOf(target.id) }
                if (activeId != null && (activeId == target.id || activeId in versions)) {
                    pendingActive = target
                } else {
                    versions.forEach(dependencies.destroyAgent)
                    dependencies.deleteConversation(target.id)
                    recordDeletion(target)
                }
            }.onFailure { error ->
                updateState { copy(deleteErrorMessage = error.message ?: error::class.java.simpleName) }
            }
        }
        refreshPinned()
        val active = pendingActive
        if (active == null) updateState { copy(movingToTrash = false) }
        else sendEffect(ConversationHistoryEffect.DeleteActiveConversation(active.id))
    }

    private suspend fun recordDeletion(target: DeleteTarget) {
        val receipt = TrashReceipt(target.rootId, target.pinIds.isNotEmpty())
        updateState { copy(undoTargets = undoTargets + receipt) }
        runCatchingCancellable { writePin(target, false) }.onFailure { showFailure() }
    }

    private suspend fun undoTrash() {
        val targets = currentState.undoTargets
        if (targets.isEmpty() || currentState.movingToTrash) return
        updateState { copy(undoTargets = emptyList(), deleteErrorMessage = null) }
        val failed = mutableListOf<TrashReceipt>()
        for (target in targets) {
            val restored = runCatchingCancellable { dependencies.restoreTrash(target.rootId) }.getOrDefault(false)
            if (!restored) {
                failed += target
            } else if (target.wasPinned) {
                runCatchingCancellable { dependencies.setConversationPinned(target.rootId, true) }
                    .onFailure { showFailure() }
            }
        }
        refreshPinned()
        updateState { copy(undoTargets = failed) }
        sendEffect(ConversationHistoryEffect.ShowMessage(
            if (failed.isEmpty()) R.string.library_restored else R.string.ui_history_trash_error,
        ))
    }

    private suspend fun rename(id: String, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        runCatchingCancellable { dependencies.renameConversation(id, trimmed) }
            .onSuccess { closePanel() }
            .onFailure { showFailure() }
    }

    private suspend fun fork(id: String) {
        val newId = runCatchingCancellable { dependencies.forkConversation(id) }.getOrNull()
        if (newId == null) showFailure() else sendEffect(ConversationHistoryEffect.OpenConversation(newId))
    }

    /** 新置顶使用稳定的根 ID；取消时一并清除旧版本上的标记。 */
    private suspend fun writePin(target: DeleteTarget, pinned: Boolean) {
        dependencies.setConversationPinned(target.rootId, pinned)
        for (oldId in target.pinIds) {
            if (oldId != target.rootId) dependencies.setConversationPinned(oldId, false)
        }
    }

    private suspend fun setPinned(id: String, pinned: Boolean) {
        runCatchingCancellable { writePin(targetFor(id), pinned) }.onFailure { showFailure() }
        refreshPinned()
    }

    private suspend fun batchSetPinned(pinned: Boolean) {
        val targets = selectedTargets()
        if (targets.isEmpty()) return
        var failed = false
        for (target in targets) {
            runCatchingCancellable { writePin(target, pinned) }.onFailure { failed = true }
        }
        refreshPinned()
        if (failed) showFailure()
    }

    private fun requestBatchDelete() {
        if (currentState.selectedIds.isEmpty()) return
        updateState { copy(showBatchDeleteConfirmation = true) }
    }

    private fun dismissBatchDeleteConfirmation() {
        updateState { copy(showBatchDeleteConfirmation = false) }
    }

    private suspend fun confirmBatchDelete() {
        val targets = selectedTargets()
        updateState { copy(selecting = false, selectedIds = emptySet(), showBatchDeleteConfirmation = false) }
        moveToTrash(targets)
    }
}
