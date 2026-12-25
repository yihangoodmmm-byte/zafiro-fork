// githooks:ignore-file file-token-limit
package com.niki914.zafiro.app.ui.model.home

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.niki914.zafiro.app.workbench.ProjectFiles
import com.niki914.zafiro.app.workbench.validProjectArtifactPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import android.provider.OpenableColumns
import androidx.lifecycle.viewModelScope
import com.niki914.logging.Logger
import com.niki914.uikit.base.ComposeMVIViewModel
import com.niki914.zafiro.api.Agent
import com.niki914.zafiro.api.AgentManager
import com.niki914.zafiro.api.Approver
import com.niki914.zafiro.api.TurnStart
import com.niki914.zafiro.api.model.AgentState
import com.niki914.zafiro.api.model.ApprovalDecision
import com.niki914.zafiro.api.model.ApprovalRequest
import com.niki914.zafiro.api.model.ConversationId
import com.niki914.zafiro.api.model.TurnId
import com.niki914.zafiro.api.model.ChatTurnOptions
import com.niki914.zafiro.api.model.ContextCompaction
import com.niki914.zafiro.api.model.Conversation
import com.niki914.zafiro.api.model.Draft
import com.niki914.zafiro.api.model.TurnOutcome
import com.niki914.zafiro.api.model.DraftImage
import com.niki914.zafiro.api.model.TurnBlock
import com.niki914.zafiro.api.model.isRunning
import com.niki914.zafiro.app.conversation.ConversationBranchTree
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.conversation.ForkKind
import com.niki914.zafiro.app.ui.model.TextPacer
import com.niki914.zafiro.app.ui.model.summariesOf
import com.niki914.zafiro.business.files.FileAttachResult
import com.niki914.zafiro.business.files.FilesService
import com.niki914.zafiro.business.files.WorkspaceAccess
import com.niki914.zafiro.business.application.ApplicationService
import com.niki914.zafiro.app.ui.content.helper.isImportableImage
import com.niki914.zafiro.repo.LlmConfigsDocument
import com.niki914.zafiro.repo.TokenCountText
import com.niki914.zafiro.repo.XRepo
import com.niki914.zafiro.service.requireService
import kotlinx.coroutines.CancellableContinuation
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.api.util.tryOrDefault
import com.niki914.zafiro.api.util.tryIgnore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

internal data class HomeChatConfigDependencies(
    val loadConfigs: suspend () -> LlmConfigsDocument,
) {
    companion object {
        val Default = HomeChatConfigDependencies(
            loadConfigs = { XRepo.llmConfigs.document() },
        )
    }
}

/**
 * 对话页的 UI 状态持有者。
 *
 * 内容与执行归 [Agent]：回合列表从 `conversation` 映射，生成中从 `status.phase` 派生，
 * 命令全部转发。本类只持有 UI 本地状态（输入框文本、展开态、操作行、标题、加载中）
 * 与打字机节流。
 *
 * 输入框文本以本类为准、单向推给 `Agent.draft`：再加一跳异步读回会加重已知的输入法
 * 乱序问题（见 `Draft` 的契约注释）。待发送图片是例外——落盘是异步的，只能从
 * `draft` 读回。
 *
 * 草稿文本的落盘按按键节流写 Room，契约明确把这一步留在 app 侧。
 */
class HomeChatViewModel internal constructor(
    private val conversations: HomeConversationStore = DefaultHomeConversationStore,
    // 节流器可注入：单测传 delayFn = {} 把放出节奏与状态机解耦（同 TextPacerTest 的用法）
    private val textPacer: TextPacer = TextPacer(),
    // thinking 与正文在流中交织（thinking → tool → text），坐标系独立，单独实例
    private val thinkingPacer: TextPacer = TextPacer(),
    private val configDependencies: HomeChatConfigDependencies = HomeChatConfigDependencies.Default,
) : ComposeMVIViewModel<HomeChatIntent, HomeChatUiState, HomeChatEffect>() {
    private val agentManager: AgentManager get() = requireService()
    private val agent: Agent get() = agentManager.main
    private val files: FilesService get() = requireService()
    private var draftSaveJob: Job? = null
    private class ClearedDraft(
        val token: Long,
        val text: String,
        val expiresAt: Long,
        val draftEpoch: Int,
        val conversationId: String?,
        val agent: Agent,
    )

    private var tailDeletionStart: String? = null
    private var clearedDraft: ClearedDraft? = null
    private var clearedDraftSequence = 0L
    private var clearedDraftExpiryJob: Job? = null
    private var startupRestoreAttempted = false
    private var startupRestoreJob: Job? = null
    private var agentObserveJob: Job? = null
    private var currentBoundAgent: Agent? = null

    /**
     * 前台审批来源：请求落到 [HomeChatUiState.pendingApproval]，
     * UI 裁决后经 [HomeChatIntent.ResolveApproval] 回灌。
     * 在途请求被取消（别处先结算 / 回合被停 / 本 ViewModel 销毁）时收起对话框。
     */
    private val approvalApprover = ForegroundDialogApprover { pending ->
        if (pending != null) clearMention()
        updateState {
            copy(pendingApproval = pending, personalPromptEditor = if (pending != null) null else personalPromptEditor, dismissedSlash = if (pending != null) slashEdit else dismissedSlash)
        }
    }

    /** 正在节流的文本块；块 id 变化 = 新段开始，节流器归零。 */
    private var pacedTextBlockId: String? = null

    /** 正在节流的思考块。 */
    private var pacedThinkingBlockId: String? = null
    private var conversationBeingLoaded: String? = null
    private var readingEarlier = false

    private val catalogMutex = Mutex()
    private val turnOptionsMutex = Mutex()
    private var workspaceKey = ""
    private var workspaceCheck: Job? = null
    private val executionOptionsReady = viewModelScope.launch {
        runCatchingCancellable { conversations.loadTurnOptions() }
            .onSuccess { options -> updateState { copy(turnOptions = options) } }
            .onFailure { Logger.w(LOG_TAG, "load chat task options failed", it) }
        val id = agent.conversation.value.id?.value
        val key = if (id == null) "" else {
            tryOrDefault<String?>(null) { conversations.getConversation(id)?.summary?.rootId }
                ?.takeIf { it.isNotBlank() } ?: id
        }
        restoreWorkspace(key)
    }

    private fun draftStore(): DraftRepository = DraftRepository.open(
        requireService<ApplicationService>().getApplication(),
    )

    private fun personalPromptStore(): PersonalPromptStore = PersonalPromptStore(
        requireService<ApplicationService>().getApplication().getSharedPreferences("home_personal_prompts", Context.MODE_PRIVATE),
    )

    init {
        viewModelScope.launch {
            val prompts = withContext(Dispatchers.IO) { tryOrDefault(emptyList()) { personalPromptStore().load() } }
            updateState { copy(personalPrompts = prompts, personalPromptsLoaded = true) }
        }
        observeAgent()
        restoreStartupState()
        viewModelScope.launch {
            refreshSavedConfigs()
        }
        // 抽屉里的「新对话」经请求通道进来：壳层拿不到本 ViewModel。
        if (HomeStartRequests.consumeNewConversation()) {
            viewModelScope.launch { startNewConversation() }
        }
        viewModelScope.launch {
            HomeStartRequests.newConversationEvents.collect {
                if (HomeStartRequests.consumeNewConversation()) startNewConversation()
            }
        }
    }

    override fun initUiState(): HomeChatUiState = HomeChatUiState()

    override suspend fun handleIntent(intent: HomeChatIntent) {
        when (intent) {
            is HomeChatIntent.EditSlashField -> {
                val edit = intent.edit
                if (edit.belongsTo(currentState) && !currentState.isLoadingConversation) {
                    val dismissed = currentState.dismissedSlash?.takeIf { it.belongsTo(currentState) }?.let {
                        if (it.mentionRange() != null) it.rebaseDismissedMention(edit)
                        else it.takeIf { previous -> previous.value.text == edit.value.text }
                    }
                    if (edit.value.text != currentState.input) onInputChanged(edit.value.text, directEdit = true)
                    val panel = currentState.projectMention
                    if (!intent.allowPalette || panel?.owner?.let {
                            it.belongsTo(currentState) && it.sameMentionAnchor(edit)
                        } != true
                    ) clearMention()
                    updateState {
                        copy(slashEdit = edit, dismissedSlash = if (intent.allowPalette && pendingApproval == null) dismissed else edit)
                    }
                }
            }
            is HomeChatIntent.DismissSlash -> {
                if (currentState.slashEdit == intent.edit) clearMention()
                if (currentState.slashEdit == intent.edit) updateState { copy(dismissedSlash = intent.edit) }
            }
            is HomeChatIntent.BrowseMention -> browseMention(intent.edit, intent.directory)
            is HomeChatIntent.PickMention -> pickMention(intent.edit, intent.path)
            HomeChatIntent.OpenPersonalPrompt -> if (currentState.personalPromptsLoaded && currentState.pendingApproval == null) updateState { copy(personalPromptEditor = PersonalPrompt("", "")) }
            HomeChatIntent.ClosePersonalPrompt -> updateState { copy(personalPromptEditor = null) }
            is HomeChatIntent.EditPersonalPrompt -> if (currentState.personalPromptEditor != null) {
                updateState { copy(personalPromptEditor = intent.value.copy(name = intent.value.name.take(24), body = intent.value.body.take(8000))) }
            }
            HomeChatIntent.SavePersonalPrompt -> {
                val prompt = currentState.personalPromptEditor ?: return
                if (!validPersonalPromptName(prompt.name) || prompt.body.isBlank()) return
                val items = currentState.personalPrompts.filterNot { it.name == prompt.name } + prompt
                personalPromptStore().save(items)
                updateState { copy(personalPrompts = items, personalPromptEditor = null) }
            }
            is HomeChatIntent.ChoosePersonalPrompt -> {
                val edit = currentState.activeSlash() ?: return
                if (currentState.personalPromptEditor != null || edit != intent.edit || intent.prompt !in currentState.personalMatches(edit)) return
                val range = edit.trigger ?: return
                val text = edit.value.text.replaceRange(range, intent.prompt.body)
                onInputChanged(text)
                updateState { copy(slashEdit = edit.copy(value = TextFieldValue(text, TextRange(range.first + intent.prompt.body.length)))) }
            }
            is HomeChatIntent.ChooseSlash -> {
                val edit = currentState.activeSlash() ?: return
                if (edit != intent.edit || intent.template !in edit.matches || intent.body.isBlank()) return
                val range = edit.trigger ?: return
                val text = edit.value.text.replaceRange(range, intent.body)
                onInputChanged(text)
                updateState {
                    copy(slashEdit = edit.copy(value = TextFieldValue(text, TextRange(range.first + intent.body.length))))
                }
            }
            is HomeChatIntent.BookmarkTurn -> {
                val state = currentState
                if (state.draftEpoch != intent.epoch || state.currentConversationId != intent.conversationId) return
                val turn = state.turns.firstOrNull { it.id == intent.turnId } ?: return
                val defaultTitle = ""
                BookmarkRepository.init(requireService<ApplicationService>().getApplication())
                val snippet = turn.userText.lineSequence().first().take(120)
                BookmarkRepository.toggle(
                    TurnBookmark(
                        conversationId = requireNotNull(intent.conversationId),
                        turn = turn.id,
                        title = intent.title.ifBlank { defaultTitle },
                        snippet = snippet,
                    ),
                )
            }
            is HomeChatIntent.QuoteQuestion -> {
                val state = currentState
                if (state.isLoadingConversation || state.pendingApproval != null ||
                    state.draftEpoch != intent.epoch || state.currentConversationId != intent.conversationId) return
                val text = state.turns.firstOrNull { it.id == intent.turnId }?.userText ?: return
                appendDraftQuote(text)
            }
            is HomeChatIntent.QuoteSelection -> {
                val state = currentState
                if (state.isLoadingConversation || state.pendingApproval != null ||
                    state.draftEpoch != intent.epoch || state.currentConversationId != intent.conversationId ||
                    intent.text.isBlank()) return
                appendDraftQuote(intent.text)
            }
            is HomeChatIntent.InputChanged -> onInputChanged(intent.value)
            is HomeChatIntent.EditInput -> {
                if (!currentState.isLoadingConversation && currentState.draftEpoch == intent.draftEpoch &&
                    currentState.currentConversationId == intent.conversationId
                ) onInputChanged(intent.value, directEdit = true)
            }
            is HomeChatIntent.RestoreClearedDraft -> restoreClearedDraft(intent.token)
            HomeChatIntent.CheckClearedDraftExpiry -> expireClearedDraft()
            is HomeChatIntent.ReplyViewportChanged -> {
                if (intent.epoch != currentState.replyViewportEpoch || currentState.isLoadingConversation) return
                readingEarlier = !intent.atLatest
                if (intent.atLatest && currentState.hasNewReplyBelow) updateState { copy(hasNewReplyBelow = false) }
            }
            is HomeChatIntent.InsertStarter -> when (currentState.startContent) {
                StartContent.Shortcuts, StartContent.Photos, StartContent.Attachments -> onInputChanged(intent.text)
                else -> Unit
            }
            is HomeChatIntent.AppendRunLog -> {
                val state = currentState
                if (!state.isLoadingConversation && state.pendingApproval == null && state.draftEpoch == intent.epoch &&
                    state.currentConversationId == intent.conversationId && agent.conversation.value.id?.value == intent.conversationId &&
                    state.workspacePath == intent.workspace && intent.text.length <= 8000) appendDraftQuote(intent.text)
            }
            is HomeChatIntent.AppendProjectReference -> {
                val draft = currentState.input
                onInputChanged(draft + (if (draft.isBlank() || draft.endsWith("\n")) "" else "\n") + intent.value)
            }
            is HomeChatIntent.PrepareRecoveryDraft -> {
                if (currentState.isLoadingConversation || currentState.draftEpoch != intent.draftEpoch ||
                    currentState.currentConversationId != intent.conversationId ||
                    agent.conversation.value.id?.value != intent.conversationId || intent.text.isBlank()) return
                val status = agent.status.value as? AgentState.Idle
                if (status != null && (status.lastOutcome == TurnOutcome.Unknown ||
                        status.lastOutcome == TurnOutcome.Interrupted)
                ) {
                    if (currentState.input.isBlank() && agent.draft.value.let {
                            it.text.isBlank() && it.images.isEmpty() && it.files.isEmpty()
                        }
                    ) onInputChanged(intent.text) else sendEffect(HomeChatEffect.RestoreDraftOccupied)
                }
            }
            HomeChatIntent.ContinueAnswer -> continueAnswer()
            is HomeChatIntent.ShowAnswerOptions -> updateState { copy(answerOptionsTurn = intent.turnId) }
            is HomeChatIntent.OpenAnswerEdit -> {
                if (canChangeHistory()) {
                    val turn = currentState.turns.firstOrNull { it.id == intent.turnId }
                    val text = turn?.replyText().orEmpty()
                    if (text.isNotBlank()) updateState { copy(answerEditTurn = intent.turnId, answerEditText = text) }
                }
            }
            is HomeChatIntent.ChangeAnswerEdit -> updateState { copy(answerEditText = intent.text) }
            HomeChatIntent.CloseAnswerEdit -> updateState { copy(answerEditTurn = null, answerEditText = "") }
            HomeChatIntent.SaveAnswerEdit -> {
                val turn = currentState.answerEditTurn
                val id = currentState.currentConversationId
                if (turn != null && id != null && currentState.answerEditText.isNotBlank() && canChangeHistory()) {
                    val result = conversations.editAnswer(id, turn.toInt(), currentState.answerEditText)
                    if (result != null) loadConversation(result.newConversationId)
                    else sendEffect(HomeChatEffect.HistoryActionFailed)
                }
            }
            HomeChatIntent.Send -> sendCurrentInput()
            HomeChatIntent.OpenContextPreview -> {
                val target = currentBoundAgent ?: agent
                val preview = withContext(Dispatchers.Default) { target.previewContext() }
                if (target === (currentBoundAgent ?: agent)) {
                    updateState { copy(contextPreview = preview, contextPreviewVisible = true) }
                }
            }
            HomeChatIntent.CloseContextPreview -> updateState { copy(contextPreviewVisible = false, contextPreview = null) }
            HomeChatIntent.OpenContextThreshold -> {
                val threshold = XRepo.contextCompactionThresholdTokens()
                updateState { copy(contextThresholdVisible = true, contextThresholdInput = threshold.toString()) }
            }
            HomeChatIntent.CloseContextThreshold -> updateState { copy(contextThresholdVisible = false) }
            is HomeChatIntent.EditContextThreshold -> updateState { copy(contextThresholdInput = intent.value.take(16)) }
            HomeChatIntent.SaveContextThreshold -> {
                val value = TokenCountText.parse(currentState.contextThresholdInput)
                val usage = currentState.contextUsage
                val maximum = usage?.let {
                    minOf(2_000_000L, it.windowTokens - (it.replyTokens?.toLong() ?: 4096L).coerceIn(1L, (it.windowTokens / 4).coerceAtLeast(1L)))
                } ?: 2_000_000L
                if (value == 0L || value != null && value in 1_024L..maximum) {
                    XRepo.setContextCompactionThresholdTokens(value!!.toInt())
                    (currentBoundAgent ?: agent).setCompactionThreshold(value.toInt())
                    updateState { copy(contextThresholdVisible = false) }
                }
            }
            HomeChatIntent.CompactContext -> {
                if (currentState.isLoadingConversation) return
                invalidateDraftRecovery()
                val result = (currentBoundAgent ?: agent).compactContext()
                if (result != TurnStart.Started) sendEffect(HomeChatEffect.WorkspaceBusy)
            }
            is HomeChatIntent.RestoreFailedInput -> restoreFailedInput(intent)
            HomeChatIntent.Warmup -> agent.warmup()
            is HomeChatIntent.ImportAttachments -> importAttachments(intent.sources, intent.draftEpoch)
            HomeChatIntent.RetryAttachments -> importAttachments(
                currentState.attachmentFailures.map { it.source }, currentState.draftEpoch,
            )
            is HomeChatIntent.RemoveFailedAttachment -> removeFailedAttachment(intent.source)
            is HomeChatIntent.ImageRemoved -> removeImage(intent.id)
            is HomeChatIntent.FileRemoved -> removeFile(intent.id)
            is HomeChatIntent.WorkspaceSelected -> bindWorkspace(intent.input)
            HomeChatIntent.ClearWorkspace -> if (!currentState.isResolvingWorkspace && !currentState.isLoadingConversation) {
                persistWorkspace(null)
            }
            HomeChatIntent.ReauthorizeWorkspace -> currentState.workspacePath?.let { bindWorkspace(it, reauthorize = true) }
            HomeChatIntent.RefreshWorkspace -> refreshWorkspace()
            HomeChatIntent.OpenWorkspaceWorkbench -> {
                if (!currentState.isResolvingWorkspace && !currentState.isLoadingConversation) {
                    checkedWorkspace()?.let { sendEffect(HomeChatEffect.OpenWorkspaceWorkbench(it)) }
                }
            }
            HomeChatIntent.ToggleWorkflow -> changeTurnOptions { copy(workflowEnabled = !workflowEnabled) }
            HomeChatIntent.ToggleReasoningGuide -> changeTurnOptions {
                copy(reasoningGuideEnabled = !reasoningGuideEnabled)
            }
            is HomeChatIntent.SelectReasoningEffort -> {
                changeTurnOptions { copy(reasoningEffort = intent.effort) }
                updateState { copy(isQuickSwitchVisible = false) }
            }
            HomeChatIntent.StopGenerating -> stopGenerating()
            HomeChatIntent.NewConversation -> startNewConversation()
            is HomeChatIntent.LoadConversation -> {
                startupRestoreJob?.join()
                loadConversation(intent.id, preferLatestBranch = !intent.exact)
            }
            is HomeChatIntent.ClearUnread -> clearUnread(intent.conversationId)
            is HomeChatIntent.DeleteConversation -> deleteConversationNow(intent.id)
            is HomeChatIntent.ToggleActionKey -> toggleActionKey(intent.key, intent.isExpanded)
            is HomeChatIntent.ToggleActionRow -> toggleActionRow(intent.turnId, intent.source)
            is HomeChatIntent.ReGenerateAt -> deriveTurn(intent.turnId, ForkKind.Regenerate)
            is HomeChatIntent.SwitchTurnBranch -> switchTurnBranch(intent.turnId, intent.delta)
            is HomeChatIntent.ForkAt -> deriveTurn(intent.turnId, ForkKind.Fork)
            is HomeChatIntent.RewindAt -> deriveTurn(intent.turnId, ForkKind.Rewind)
            is HomeChatIntent.ResolveApproval -> approvalApprover.settle(intent.request, intent.decision)
            HomeChatIntent.OpenQuickSwitch -> {
                refreshSavedConfigs()
                updateState {
                    copy(isQuickSwitchVisible = catalogStatus == ModelCatalogStatus.Loaded && savedConfigs.isNotEmpty())
                }
            }

            HomeChatIntent.DismissQuickSwitch -> {
                updateState { copy(isQuickSwitchVisible = false) }
            }

            is HomeChatIntent.SelectConfig -> {
                if (!currentState.canSwitchModel ||
                    (currentBoundAgent ?: agent).status.value.isRunning ||
                    currentState.savedConfigs.none { it.id == intent.id }
                ) return
                updateState {
                    copy(
                        boundConfigId = intent.id,
                        contextUsage = null,
                        contextProgress = null,
                        isQuickSwitchVisible = false,
                    )
                }
                (currentBoundAgent ?: agent).bindConfig(intent.id)
                val currentId = currentState.currentConversationId
                if (!currentId.isNullOrBlank()) {
                    viewModelScope.launch {
                        runCatchingCancellable {
                            conversations.updateConfigId(currentId, intent.id)
                        }.onFailure { throwable ->
                            Logger.w(
                                LOG_TAG,
                                "updateConfigId failed id=$currentId: ${throwable.message}"
                            )
                        }
                    }
                }
            }

            HomeChatIntent.RefreshConfigs -> {
                refreshSavedConfigs()
            }
        }
    }

    private suspend fun refreshSavedConfigs() = catalogMutex.withLock {
        if (currentState.catalogStatus == ModelCatalogStatus.Failed) {
            updateState { copy(catalogStatus = ModelCatalogStatus.Loading) }
        }
        runCatchingCancellable {
            val document = configDependencies.loadConfigs()
            updateState {
                copy(
                    catalogStatus = ModelCatalogStatus.Loaded,
                    savedConfigs = summariesOf(document),
                    globalActiveConfigId = document.activeId.orEmpty(),
                )
            }
        }.onFailure { throwable ->
            updateState { copy(catalogStatus = ModelCatalogStatus.Failed, isQuickSwitchVisible = false) }
            Logger.w(LOG_TAG, "refreshSavedConfigs failed: ${throwable.message}")
        }
        Unit
    }

    // ── Agent 观察 ──────────────────────────────────────────────────────────

    private fun detachBoundAgent() {
        agentObserveJob?.cancel()
        agentObserveJob = null
        currentBoundAgent?.removeApprover(approvalApprover)
        approvalApprover.detach()
        currentBoundAgent = null
        timedTurn = null
        if (currentState.turnTiming != null) updateState { copy(turnTiming = null) }
    }

    private fun attachBoundAgent(newAgent: Agent) {
        if (currentBoundAgent === newAgent) return
        invalidateDraftRecovery()
        resetReplyViewport()
        detachBoundAgent()
        newAgent.addApprover(approvalApprover)
        currentBoundAgent = newAgent
        bindAgent(newAgent)
    }

    private fun observeAgent() {
        viewModelScope.launch {
            agentManager.mainFlow.collect { newAgent ->
                attachBoundAgent(newAgent)
            }
        }
    }

    private data class TimedTurn(val id: TurnId, val conversationId: ConversationId?)

    private var timedTurn: TimedTurn? = null

    private fun streamTimed(options: ChatTurnOptions): TurnStart {
        val target = agent
        val before = target.conversation.value
        val start = SystemClock.elapsedRealtime()
        val result = target.stream(options)
        if (result == TurnStart.Started) {
            val after = target.conversation.value
            timedTurn = after.takeIf {
                currentBoundAgent === target && (before.id == null || before.id == after.id) &&
                    after.turns.size == before.turns.size + 1 &&
                    after.turns.last().id != before.turns.lastOrNull()?.id &&
                    !after.turns.last().isCompacting && !after.turns.last().isCompactedDivider
            }?.let { TimedTurn(it.turns.last().id, it.id) }
            updateState { copy(turnTiming = timedTurn?.let { HomeTurnTiming(start) }) }
            refreshTurnTiming(after, target.status.value)
        }
        return result
    }

    private fun refreshTurnTiming(conversation: Conversation, status: AgentState) {
        val owner = timedTurn ?: return
        val timing = currentState.turnTiming ?: return
        val sameTurn = owner.id == conversation.turns.lastOrNull()?.id &&
            (owner.conversationId == null || owner.conversationId == conversation.id)
        val idle = status as? AgentState.Idle
        if (!sameTurn || idle?.restored == true || (timing.finishedAt != null && status.isRunning) ||
            (idle != null && idle.lastOutcome == null)
        ) {
            timedTurn = null
            updateState { copy(turnTiming = null) }
        } else {
            if (owner.conversationId == null && conversation.id != null) {
                timedTurn = owner.copy(conversationId = conversation.id)
            }
            if (idle != null && timing.finishedAt == null) {
                updateState { copy(turnTiming = timing.copy(finishedAt = SystemClock.elapsedRealtime())) }
            }
        }
    }

    private fun bindAgent(targetAgent: Agent) {
        agentObserveJob?.cancel()
        agentObserveJob = viewModelScope.launch {
            launch {
                targetAgent.status.collect { status ->
                    refreshTurnTiming(targetAgent.conversation.value, status)
                    if (status.isRunning && !currentState.isGenerating) invalidateDraftRecovery()
                    updateState { copy(isGenerating = status.isRunning, isStopping = status is AgentState.Stopping, taskStatus = status,
                        canContinue = status is AgentState.Idle && !status.restored && status.lastOutcome == TurnOutcome.Failed) }
                }
            }
            launch {
                var initialSnapshot = true
                targetAgent.conversation.collectLatest { conversation ->
                    refreshTurnTiming(conversation, targetAgent.status.value)
                    val initial = initialSnapshot
                    initialSnapshot = false
                    if (!currentState.isLoadingConversation) {
                        applyConversation(conversation, animateTail = !initial, observeReplyGrowth = !initial)
                    }
                }
            }
            launch {
                var sequence = targetAgent.contextCompaction.value.sequence
                targetAgent.contextCompaction.collect { state ->
                    updateState { copy(contextCompaction = state) }
                    if (state.sequence > sequence && state.manual && state.phase != ContextCompaction.Phase.Running) {
                        sendEffect(HomeChatEffect.ContextNotice(state.phase))
                    }
                    sequence = state.sequence
                }
            }
            launch {
                targetAgent.contextUsage.collect { usage ->
                    updateState { copy(contextProgress = usage?.progress, contextUsage = usage) }
                }
            }
            launch {
                targetAgent.draft.collect { draft ->
                    if (!currentState.isLoadingConversation) {
                        val pendingImages = draft.images.mapNotNull { it.toHomeImage() }
                        val pendingFiles = draft.files.map { it.toHomeFile() }
                        val restoredText = draft.text.takeIf { it.isNotEmpty() && currentState.input.isEmpty() }
                        if (restoredText != null) invalidateDraftRecovery()
                        updateState {
                            copy(
                                input = restoredText ?: input,
                                pendingImages = pendingImages,
                                pendingFiles = pendingFiles,
                            )
                        }
                        if (restoredText != null) {
                            val restoredId = currentState.currentConversationId
                            runCatching { draftStore().save(restoredId, restoredText) }
                                .onFailure { Logger.w(LOG_TAG, "restore draft persistence failed", it) }
                            if (restoredId == null) {
                                runCatchingCancellable { conversations.setDraftText(restoredText) }
                                    .onFailure { Logger.w(LOG_TAG, "restore draft persistence failed", it) }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 契约回合 → UI 回合，尾部文本块与思考块按 [TextPacer] 节奏放出。
     *
     * 节流只作用于展示：`Agent.conversation` 始终是全文，这里按块 id 记住已放出的
     * 长度，新发射到来时从已放出处继续追。`StateFlow` 合并中间发射不影响结果，
     * 追赶的终点是最新全文。
     */
    private suspend fun applyConversation(
        conversation: Conversation,
        animateTail: Boolean = true,
        observeReplyGrowth: Boolean = true,
    ) {
        val loadingId = conversationBeingLoaded
        if (loadingId != null && conversation.id?.value != loadingId) return
        val isLoadedConversation = loadingId != null
        val target = conversation.toHomeTurns().toMutableList()
        val loaded = !animateTail || isLoadedConversation
        if (isLoadedConversation) conversationBeingLoaded = null

        val last = target.lastOrNull()
        var paceBlockIndex = -1
        var paceKind: String? = null
        if (last != null && !loaded) {
            val index = last.blocks.lastIndex
            when (val block = last.blocks.lastOrNull()) {
                is HomeChatBlock.Text -> {
                    val id = "${last.id}:$index"
                    if (id != pacedTextBlockId) {
                        textPacer.reset()
                        pacedTextBlockId = id
                    }
                    paceBlockIndex = index
                    paceKind = "text"
                    target[target.lastIndex] = last.copy(blocks = last.blocks.toMutableList().also {
                        it[index] = block.copy(text = block.text.takeStreamPrefix(textPacer.released))
                    })
                }

                is HomeChatBlock.Thinking -> {
                    val id = "${last.id}:$index"
                    if (id != pacedThinkingBlockId) {
                        thinkingPacer.reset()
                        pacedThinkingBlockId = id
                    }
                    paceBlockIndex = index
                    paceKind = "thinking"
                    target[target.lastIndex] = last.copy(blocks = last.blocks.toMutableList().also {
                        it[index] = block.copy(text = block.text.takeStreamPrefix(thinkingPacer.released))
                    })
                }

                else -> Unit
            }
        } else if (loaded) {
            last?.blocks?.lastIndex?.let { index ->
                when (last.blocks.getOrNull(index)) {
                    is HomeChatBlock.Text -> {
                        textPacer.syncReleased((last.blocks[index] as HomeChatBlock.Text).text.length)
                        pacedTextBlockId = "${last.id}:$index"
                    }

                    is HomeChatBlock.Thinking -> {
                        thinkingPacer.syncReleased((last.blocks[index] as HomeChatBlock.Thinking).text.length)
                        pacedThinkingBlockId = "${last.id}:$index"
                    }

                    else -> Unit
                }
            }
        }

        val id = conversation.id?.value
        val title = when {
            id == null -> null
            isLoadedConversation -> currentState.currentConversationTitle
            id != currentState.currentConversationId -> conversation.turns.firstOrNull()?.userText
                ?.let(ConversationFormatter::titleFromFirstInput)?.takeIf { it.isNotBlank() }

            else -> currentState.currentConversationTitle
        }
        val isFirstConversationAssignment = currentState.currentConversationId == null && id != null
        val family = if (!id.isNullOrBlank()) {
            tryOrDefault(emptyList()) { conversations.branchGroup(id) }
        } else {
            emptyList()
        }
        if (isFirstConversationAssignment && id != null && workspaceKey.isEmpty()) {
            executionOptionsReady.join()
            val key = family.firstOrNull()?.rootId?.takeIf { it.isNotBlank() } ?: id
            val path = currentState.workspacePath
            if (path != null) {
                runCatchingCancellable {
                    conversations.assignDraftWorkspace(key, path)
                }.onFailure { sendEffect(HomeChatEffect.TurnOptionsSaveFailed) }
                workspaceKey = key
            } else restoreWorkspace(key)
        }
        val turnBranches = if (!id.isNullOrBlank()) {
            ConversationBranchTree.computeTurnBranches(
                currentConversationId = id,
                turns = conversation.turns,
                family = family,
            )
        } else {
            emptyMap()
        }
        if (id != currentState.currentConversationId) {
            invalidateDraftRecovery()
            if (!isFirstConversationAssignment) resetReplyViewport()
        }
        val trackReplyGrowth = observeReplyGrowth && !isLoadedConversation
        updateState {
            copy(
                turns = target,
                hasNewReplyBelow = hasNewReplyBelow || (readingEarlier && trackReplyGrowth &&
                    target.lastOrNull().hasTextAddedAfter(turns.lastOrNull())),
                currentConversationId = id,
                currentConversationTitle = title,
                turnBranches = turnBranches,
                conversationVersion = conversationVersion + 1,
                userToggledKeys = if (id != currentConversationId) emptyMap() else userToggledKeys,
            )
        }
        if (isFirstConversationAssignment && !currentState.boundConfigId.isNullOrBlank()) {
            val assignedId = id!!
            val boundConfig = currentState.boundConfigId!!
            viewModelScope.launch {
                tryIgnore {
                    conversations.updateConfigId(assignedId, boundConfig)
                }
            }
        }
        refreshAutoExpandedThinking()

        if (last != null && paceBlockIndex >= 0) {
            val block = last.blocks.getOrNull(paceBlockIndex)
            val fullText = when (paceKind) {
                "text" -> (block as? HomeChatBlock.Text)?.text
                else -> (block as? HomeChatBlock.Thinking)?.text
            }
            if (fullText != null) {
                val pacer = if (paceKind == "text") textPacer else thinkingPacer
                pacer.pace(fullText.length) { _, to ->
                    updateTailBlock(last.id, paceBlockIndex, paceKind == "text", trackReplyGrowth) { currentBlock ->
                        when (currentBlock) {
                            is HomeChatBlock.Text -> currentBlock.copy(text = fullText.takeStreamPrefix(to))
                            is HomeChatBlock.Thinking -> currentBlock.copy(text = fullText.takeStreamPrefix(to))
                            else -> currentBlock
                        }
                    }
                }
            }
        }
    }

    private fun updateTailBlock(
        turnId: Long,
        blockIndex: Int,
        isText: Boolean,
        trackReplyGrowth: Boolean,
        transform: (HomeChatBlock) -> HomeChatBlock,
    ) {
        updateState {
            val turn = turns.lastOrNull()?.takeIf { it.id == turnId } ?: return@updateState this
            val current = turn.blocks.getOrNull(blockIndex) ?: return@updateState this
            if ((isText && current !is HomeChatBlock.Text) || (!isText && current !is HomeChatBlock.Thinking)) {
                return@updateState this
            }
            val next = transform(current)
            val newText = readingEarlier && trackReplyGrowth && !hasNewReplyBelow &&
                current is HomeChatBlock.Text && next is HomeChatBlock.Text &&
                next.text.hasNonBlankSuffix(current.text.length)
            copy(
                hasNewReplyBelow = hasNewReplyBelow || newText,
                turns = turns.toMutableList().also { list ->
                    list[list.lastIndex] = turn.copy(blocks = turn.blocks.toMutableList().also {
                        it[blockIndex] = next
                    })
                },
                conversationVersion = conversationVersion + 1,
            )
        }
    }

    private fun resetReplyViewport() {
        readingEarlier = false
        updateState { copy(replyViewportEpoch = replyViewportEpoch + 1, hasNewReplyBelow = false) }
    }

    private fun refreshAutoExpandedThinking() {
        // TODO: Move the auto-scroll decision from Compose's activeThinkingKey check into ViewModel state.
        val activeKeys = currentState.turns.flatMap { turn ->
            turn.blocks.mapIndexedNotNull { index, block ->
                if (block is HomeChatBlock.Thinking && !block.isComplete) "${turn.id}_$index" else null
            }
        }
        updateState {
            copy(
                activeThinkingKey = activeKeys.lastOrNull(),
            )
        }
    }

    // ── 输入 ────────────────────────────────────────────────────────────────

    private var mentionJob: Job? = null

    private fun clearComposerCandidates() {
        clearMention()
        if (currentState.slashEdit != null || currentState.dismissedSlash != null || currentState.personalPromptEditor != null) {
            updateState { copy(slashEdit = null, dismissedSlash = null, personalPromptEditor = null) }
        }
    }

    private fun clearMention() {
        mentionJob?.cancel()
        mentionJob = null
        if (currentState.projectMention != null) updateState { copy(projectMention = null) }
    }

    private fun browseMention(edit: SlashEdit, directory: String) {
        if (currentState.activeMention() != edit) return
        val root = edit.workspacePath ?: return
        val old = currentState.projectMention?.takeIf { it.owner.belongsTo(currentState) }
        if (directory.isNotEmpty() && (old == null ||
                directory != old.directory.substringBeforeLast('/', "") &&
                old.entries.orEmpty().none { it.directory && it.path == directory })) return
        if (old != null && directory == old.directory && !old.unavailable) return
        mentionJob?.cancel()
        val request = ProjectMention(edit, directory)
        updateState { copy(projectMention = request) }
        mentionJob = viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                tryOrDefault<List<MentionEntry>?>(null) {
                    if (files.workspaceAccess(root) != WorkspaceAccess.Available) null else
                        ProjectFiles.open(root).list(directory).filter { validProjectArtifactPath(it.relativePath) }
                            .map { MentionEntry(it.relativePath, it.directory) }
                }
            }
            if (currentState.projectMention === request && currentState.activeMention()?.let(edit::sameMentionAnchor) == true && edit.belongsTo(currentState)) {
                updateState { copy(projectMention = request.copy(entries = entries, unavailable = entries == null)) }
            }
        }
    }

    private fun pickMention(edit: SlashEdit, path: String) {
        val panel = currentState.projectMention ?: return
        if (currentState.activeMention() != edit || !panel.owner.belongsTo(currentState) || !panel.owner.sameMentionAnchor(edit) ||
            panel.entries.orEmpty().none { !it.directory && it.path == path }) return
        val root = edit.workspacePath ?: return
        val range = edit.mentionRange() ?: return
        mentionJob?.cancel()
        mentionJob = viewModelScope.launch {
            val valid = withContext(Dispatchers.IO) {
                tryOrDefault(false) {
                    files.workspaceAccess(root) == WorkspaceAccess.Available && ProjectFiles.open(root).canReference(path)
                }
            }
            if (currentState.activeMention() != edit || currentState.projectMention !== panel) return@launch
            if (!valid) {
                updateState { copy(projectMention = panel.copy(missing = true)) }
                return@launch
            }
            val insertion = mentionText(path)
            val text = edit.value.text.replaceRange(range, insertion)
            onInputChanged(text)
            updateState {
                copy(projectMention = null, slashEdit = edit.copy(value = TextFieldValue(text, TextRange(range.first + insertion.length))))
            }
        }
    }

    private fun appendDraftQuote(text: String) {
        if (text.isBlank()) return
        val draft = currentState.input
        val quote = text.lineSequence().joinToString("\n") { "> $it" }
        onInputChanged(if (draft.isEmpty()) "$quote\n\n" else "$draft\n\n$quote\n\n")
    }

    private fun onInputChanged(value: String, directEdit: Boolean = false) {
        if (!directEdit) clearMention()
        val previous = currentState.input
        if (directEdit && value == previous) return
        val removed = if (directEdit && value.isEmpty()) tailDeletionStart ?: previous else null
        tailDeletionStart = if (directEdit && value.isNotEmpty() &&
            value.length < previous.length && previous.startsWith(value)
        ) tailDeletionStart ?: previous else null

        val target = agent
        val offer = removed?.takeIf { text ->
            val trimmed = text.trim()
            trimmed.codePointCount(0, trimmed.length) >= MIN_CLEARED_DRAFT_CODE_POINTS
        }?.let { text ->
            ClearedDraft(
                token = ++clearedDraftSequence,
                text = text,
                expiresAt = SystemClock.elapsedRealtime() + CLEARED_DRAFT_WINDOW_MS,
                draftEpoch = currentState.draftEpoch,
                conversationId = currentState.currentConversationId,
                agent = target,
            )
        }
        clearedDraftExpiryJob?.cancel()
        clearedDraftExpiryJob = null
        clearedDraft = offer
        updateState { copy(input = value, clearedDraftToken = offer?.token, slashEdit = null, dismissedSlash = null) }
        target.updateDraft { it.copy(text = value) }
        if (offer != null) {
            val token = offer.token
            val expiresAt = offer.expiresAt
            clearedDraftExpiryJob = viewModelScope.launch {
                delay((expiresAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                expireClearedDraft(token)
            }
        }
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(DRAFT_SAVE_DEBOUNCE_MS)
            val conversationId = currentState.currentConversationId
            runCatching { draftStore().save(conversationId, value) }
                .onFailure { t -> Logger.w(LOG_TAG, "save conversation draft failed: ${t.message}") }
            if (conversationId == null) {
                runCatchingCancellable {
                    conversations.setDraftText(value)
                }.onFailure { t ->
                    Logger.w(LOG_TAG, "save draft failed: ${t.message}")
                }
            }
        }
    }

    private fun expireClearedDraft(token: Long? = null) {
        val offer = clearedDraft ?: return
        if ((token == null || offer.token == token) && SystemClock.elapsedRealtime() >= offer.expiresAt) {
            invalidateDraftRecovery()
        }
    }

    private fun invalidateDraftRecovery() {
        tailDeletionStart = null
        clearedDraftExpiryJob?.cancel()
        clearedDraftExpiryJob = null
        clearedDraft = null
        if (currentState.clearedDraftToken != null) updateState { copy(clearedDraftToken = null) }
    }

    private fun restoreClearedDraft(token: Long) {
        val offer = clearedDraft?.takeIf { it.token == token } ?: return
        val target = agent
        val state = currentState
        if (SystemClock.elapsedRealtime() >= offer.expiresAt || state.isLoadingConversation ||
            state.input.isNotEmpty() || target.draft.value.text.isNotEmpty() ||
            state.draftEpoch != offer.draftEpoch || state.currentConversationId != offer.conversationId ||
            target !== offer.agent || target.conversation.value.id?.value != offer.conversationId
        ) {
            invalidateDraftRecovery()
            return
        }
        onInputChanged(offer.text)
        sendEffect(HomeChatEffect.FocusComposer)
    }

    private fun removeImage(id: String) {
        agent.updateDraft { draft ->
            draft.copy(images = draft.images.filterNot { image ->
                when (image) {
                    is DraftImage.Pending -> image.uri == id
                    is DraftImage.Ready -> image.attachment.path.hashCode().toString() == id
                }
            })
        }
    }

    private fun importAttachments(sources: List<AttachmentSource>, epoch: Int) {
        val items = sources.distinctBy { it.uri }
        if (items.isEmpty()) return
        if (currentState.isLoadingConversation || currentState.draftEpoch != epoch || currentState.attachmentImport != null) {
            items.mapNotNull { it.cameraPath }.forEach(::deleteCameraSource)
            return
        }
        val target = agent
        fun isCurrent() = currentState.draftEpoch == epoch && target === agent
        updateState {
            copy(
                attachmentImport = AttachmentImport(items.size),
                attachmentFailures = attachmentFailures.filterNot { failed -> items.any { it.uri == failed.source.uri } },
            )
        }
        viewModelScope.launch {
            try {
                for ((index, source) in items.withIndex()) {
                    if (!isCurrent()) break
                    var name: String? = null
                    var reason = FileAttachReason.Unreadable
                    val imported = runCatchingCancellable {
                        val uri = Uri.parse(source.uri)
                        val asImage = withContext(Dispatchers.IO) {
                            val app = requireService<ApplicationService>().getApplication()
                            val resolver = app.contentResolver
                            name = runCatchingCancellable {
                                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
                            }.getOrNull()
                            source.photo || isImportableImage(app, uri, resolver.getType(uri))
                        }
                        if (asImage) {
                            val attachment = target.importImage(source.uri)
                            if (attachment != null && isCurrent()) {
                                target.updateDraft { draft ->
                                    if (draft.images.any { it is DraftImage.Ready && it.attachment.path == attachment.path }) draft
                                    else draft.copy(images = draft.images + DraftImage.Ready(attachment))
                                }
                            }
                            attachment != null
                        } else {
                            when (val result = files.attach(source.uri)) {
                                is FileAttachResult.Ok -> {
                                    if (isCurrent()) target.updateDraft { it.copy(files = it.files + result.file) }
                                    true
                                }
                                FileAttachResult.NoPermission -> { reason = FileAttachReason.NoPermission; false }
                                FileAttachResult.Unresolvable -> { reason = FileAttachReason.Unresolvable; false }
                                FileAttachResult.Unreadable -> false
                            }
                        }
                    }.getOrElse {
                        if (it is SecurityException) reason = FileAttachReason.NoPermission
                        false
                    }
                    if (!isCurrent()) break
                    if (imported) source.cameraPath?.let(::deleteCameraSource)
                    updateState {
                        copy(
                            attachmentImport = AttachmentImport(items.size, index + 1),
                            attachmentFailures = if (imported) attachmentFailures
                            else attachmentFailures + AttachmentFailure(source, name, reason),
                        )
                    }
                }
            } finally {
                if (isCurrent()) updateState { copy(attachmentImport = null) }
                else items.mapNotNull { it.cameraPath }.forEach(::deleteCameraSource)
            }
        }
    }

    private fun removeFailedAttachment(source: AttachmentSource) {
        if (currentState.attachmentFailures.none { it.source == source }) return
        source.cameraPath?.let(::deleteCameraSource)
        updateState { copy(attachmentFailures = attachmentFailures.filterNot { it.source == source }) }
    }

    private fun deleteCameraSource(path: String) {
        tryIgnore { File(path).delete() }
    }

    private fun discardAttachmentFailures() {
        currentState.attachmentFailures.mapNotNull { it.source.cameraPath }.forEach(::deleteCameraSource)
    }

    private fun removeFile(id: String) {
        agent.updateDraft { draft ->
            draft.copy(files = draft.files.filterNot { it.path.hashCode().toString() == id })
        }
    }

    private fun bindWorkspace(input: String, reauthorize: Boolean = false) {
        if (currentState.isResolvingWorkspace || currentState.isLoadingConversation) return
        val epoch = currentState.draftEpoch
        updateState { copy(isResolvingWorkspace = true) }
        viewModelScope.launch {
            try {
                executionOptionsReady.join()
                if (epoch != currentState.draftEpoch) return@launch
                val result = runCatchingCancellable { files.bindWorkspace(input) }
                    .onFailure { Logger.w(LOG_TAG, "workspace resolution failed", it) }
                    .getOrDefault(FileAttachResult.Unreadable)
                if (epoch != currentState.draftEpoch || currentState.isLoadingConversation) return@launch
                when (result) {
                    is FileAttachResult.Ok -> if (!reauthorize || result.file.path == input) {
                        persistWorkspace(result.file.path)
                    } else {
                        sendEffect(HomeChatEffect.WorkspaceFailed(FileAttachReason.Unreadable))
                    }
                    FileAttachResult.Unresolvable -> sendEffect(HomeChatEffect.WorkspaceFailed(FileAttachReason.Unresolvable))
                    FileAttachResult.NoPermission -> sendEffect(HomeChatEffect.WorkspaceFailed(FileAttachReason.NoPermission))
                    FileAttachResult.Unreadable -> sendEffect(HomeChatEffect.WorkspaceFailed(FileAttachReason.Unreadable))
                }
            } finally {
                if (epoch == currentState.draftEpoch) {
                    updateState { copy(isResolvingWorkspace = false) }
                    refreshWorkspace()
                }
            }
        }
    }

    private suspend fun persistWorkspace(path: String?) {
        executionOptionsReady.join()
        val epoch = currentState.draftEpoch
        runCatchingCancellable { conversations.saveWorkspace(workspaceKey, path) }
            .onSuccess { if (epoch == currentState.draftEpoch) setWorkspace(path) }
            .onFailure { sendEffect(HomeChatEffect.TurnOptionsSaveFailed) }
    }

    private suspend fun restoreWorkspace(key: String) {
        val path = tryOrDefault<String?>(null) { conversations.loadWorkspace(key) }
        workspaceKey = key
        setWorkspace(path)
    }

    private fun setWorkspace(path: String?) {
        if (path != currentState.workspacePath) clearComposerCandidates()
        workspaceCheck?.cancel()
        updateState { copy(workspacePath = path, workspaceAccess = null) }
        refreshWorkspace()
    }

    private suspend fun inspectWorkspace(path: String): WorkspaceAccess =
        tryOrDefault(WorkspaceAccess.Unavailable) { files.workspaceAccess(path) }

    private fun refreshWorkspace() {
        workspaceCheck?.cancel()
        val path = currentState.workspacePath ?: return
        val epoch = currentState.draftEpoch
        workspaceCheck = viewModelScope.launch {
            val access = inspectWorkspace(path)
            updateState {
                if (draftEpoch == epoch && workspacePath == path) copy(workspaceAccess = access) else this
            }
        }
    }

    private suspend fun checkedWorkspace(): String? {
        workspaceCheck?.cancel()
        val path = currentState.workspacePath ?: return null
        val epoch = currentState.draftEpoch
        val access = inspectWorkspace(path)
        if (epoch != currentState.draftEpoch || path != currentState.workspacePath) return null
        updateState { copy(workspaceAccess = access) }
        if (access != WorkspaceAccess.Available) {
            sendEffect(HomeChatEffect.WorkspaceFailed(
                if (access == WorkspaceAccess.PermissionRequired) FileAttachReason.NoPermission else FileAttachReason.Unreadable,
            ))
            return null
        }
        return path
    }

    private suspend fun changeTurnOptions(update: ChatTurnOptions.() -> ChatTurnOptions) {
        executionOptionsReady.join()
        // Bind can resume from the permission UI concurrently with another settings intent.
        turnOptionsMutex.withLock { saveTurnOptions(currentState.turnOptions.update()) }
    }

    private suspend fun saveTurnOptions(options: ChatTurnOptions) {
        if (options == currentState.turnOptions) return
        runCatchingCancellable { conversations.saveTurnOptions(options) }
            .onSuccess { updateState { copy(turnOptions = options) } }
            .onFailure {
                Logger.w(LOG_TAG, "save chat task options failed", it)
                sendEffect(HomeChatEffect.TurnOptionsSaveFailed)
            }
    }

    private suspend fun optionsForTurn(): ChatTurnOptions? {
        executionOptionsReady.join()
        if (currentState.isResolvingWorkspace) {
            sendEffect(HomeChatEffect.WorkspaceBusy)
            return null
        }
        val options = currentState.turnOptions
        if (currentState.workspacePath == null) return options
        return options.copy(workspacePath = checkedWorkspace() ?: return null)
    }

    private suspend fun sendCurrentInput() {
        if (currentState.isLoadingConversation || currentState.isGenerating || agent.status.value.isRunning) return
        if (currentState.attachmentImport != null || currentState.attachmentFailures.isNotEmpty()) return
        val trimmedInput = currentState.input.trim()
        val hasAttachments =
            currentState.pendingImages.isNotEmpty() || currentState.pendingFiles.isNotEmpty()
        if (trimmedInput.isEmpty() && !hasAttachments) {
            sendEffect(HomeChatEffect.EmptyInputAttempted)
            return
        }
        invalidateDraftRecovery()
        val options = optionsForTurn() ?: return
        agent.updateDraft { it.copy(text = trimmedInput) }
        // stream() is synchronous; don't let it consume Pending images before AgentImpl finishes ingest.
        agent.draft.first { draft -> draft.images.none { it is DraftImage.Pending } }
        updateState { copy(isGenerating = true) }
        val result = streamTimed(options)
        Logger.i(LOG_TAG, "send result=$result")
        if (result != TurnStart.Started) {
            updateState {
                copy(isGenerating = agent.status.value.isRunning)
            }
            return
        }
        draftSaveJob?.cancel()
        draftSaveJob = null
        viewModelScope.launch {
            runCatching { draftStore().clear(currentState.currentConversationId) }
                .onFailure { t -> Logger.w(LOG_TAG, "clear conversation draft failed: ${t.message}") }
            runCatchingCancellable {
                conversations.setDraftText("")
            }.onFailure { t ->
                Logger.w(LOG_TAG, "clear draft failed: ${t.message}")
            }
        }
        clearComposerCandidates()
        // 输入框以本类为准：发起即清空，不从 draft 读回
        updateState {
            copy(
                input = "",
                pendingImages = emptyList(),
                pendingFiles = emptyList(),
                activeThinkingKey = null,
                // 旧回合的操作行随新回合消失：旧 turn 失去 isLastTurn 后
                // canToggleUserAction 变 false，不清则操作行永远挂着无法收回
                expandedActionTurnId = null,
                expandedActionSource = null,
            )
        }
    }

    private suspend fun restoreFailedInput(intent: HomeChatIntent.RestoreFailedInput) {
        val target = agent
        val conversation = target.conversation.value
        if (currentState.isLoadingConversation || target.status.value.isRunning ||
            conversation.id?.value != intent.conversationId || currentState.currentConversationId != intent.conversationId
        ) return
        val turn = conversation.turns.getOrNull(intent.turnId.toInt()) ?: return
        if (turn.blocks.none { it is TurnBlock.Failure }) return
        val draft = target.draft.value
        if (currentState.input.isNotBlank() || draft.text.isNotBlank() || draft.images.isNotEmpty() || draft.files.isNotEmpty() ||
            currentState.attachmentImport != null || currentState.attachmentFailures.isNotEmpty()
        ) {
            sendEffect(HomeChatEffect.RestoreDraftOccupied)
            return
        }
        target.updateDraft {
            it.copy(images = turn.images.map { attachment -> DraftImage.Ready(attachment) }, files = turn.files)
        }
        onInputChanged(turn.userText)
    }

    private suspend fun stopGenerating() {
        if (!currentState.isGenerating) return
        agent.stop()
        updateState { copy(activeThinkingKey = null) }
        applyConversation(agent.conversation.value, animateTail = false)
    }

    // ── 会话切换 ────────────────────────────────────────────────────────────

    private suspend fun startNewConversation() {
        Logger.d(LOG_TAG, "start new conversation")
        clearComposerCandidates()
        invalidateDraftRecovery()
        resetReplyViewport()
        val leavingId = agent.conversation.value.id?.value
        detachBoundAgent()
        draftSaveJob?.cancel()
        draftSaveJob = null
        // 切走前把还压在防抖里的文字落到原会话，避免最后几个字丢失。
        runCatching { draftStore().save(currentState.currentConversationId, currentState.input) }
        resetPacers()
        conversationBeingLoaded = null
        val currentInput = currentState.input
        executionOptionsReady.join()
        discardAttachmentFailures()
        workspaceCheck?.cancel()
        updateState {
            HomeChatUiState(
                personalPrompts = personalPrompts,
                personalPromptsLoaded = personalPromptsLoaded,
                input = currentInput,
                catalogStatus = currentState.catalogStatus,
                savedConfigs = currentState.savedConfigs,
                globalActiveConfigId = currentState.globalActiveConfigId,
                boundConfigId = null,
                isLoadingConversation = true,
                turnOptions = turnOptions,
                draftEpoch = draftEpoch + 1,
                replyViewportEpoch = replyViewportEpoch,
            )
        }
        val startedAtMs = System.currentTimeMillis()
        try {
            refreshSavedConfigs()
            runCatchingCancellable {
                if (!leavingId.isNullOrBlank()) {
                    runCatchingCancellable { conversations.bindConfig(leavingId) }
                        .onFailure { throwable ->
                            Logger.w(LOG_TAG, "bindConfig failed leavingId=$leavingId", throwable)
                        }
                }
                runCatchingCancellable { conversations.saveWorkspace("", null) }
                    .onFailure { sendEffect(HomeChatEffect.TurnOptionsSaveFailed) }
                workspaceKey = ""
                val newAgent = agentManager.startNewConversation()
                attachBoundAgent(newAgent)
                if (currentInput.isNotEmpty()) {
                    newAgent.updateDraft { it.copy(text = currentInput) }
                }
                conversations.setLastOpenedConversationId("")
                Logger.i(
                    LOG_TAG,
                    "new conversation done elapsedMs=${System.currentTimeMillis() - startedAtMs}",
                )
            }.onFailure { throwable ->
                Logger.e(LOG_TAG, "new conversation failed", throwable)
            }
        } finally {
            updateState { copy(isLoadingConversation = false) }
        }
    }

    private fun restoreStartupState() {
        if (startupRestoreAttempted) return
        startupRestoreAttempted = true
        startupRestoreJob = viewModelScope.launch {
            val legacyDraft = tryOrDefault("") { conversations.draftText() }
            // 一次性迁移：旧版只有一份全局草稿，归到未落库的新会话；此后按会话各存各的。
            if (legacyDraft.isNotEmpty() && tryOrDefault("") { draftStore().load(null) }.isEmpty()) {
                runCatching { draftStore().save(null, legacyDraft) }
                agent.updateDraft { it.copy(text = legacyDraft) }
            }
            val draft = legacyDraft
            if (draft.isNotEmpty() && currentState.input.isEmpty() && draftSaveJob == null) {
                invalidateDraftRecovery()
                updateState { copy(input = draft) }
                agent.updateDraft { it.copy(text = draft) }
            }
            val shouldRestore = tryOrDefault(true) { conversations.loadLastConversationOnStartup() }
            if (!shouldRestore) {
                Logger.d(LOG_TAG, "restore skipped loadLastConversationOff")
                return@launch
            }
            val conversationId = conversations.lastOpenedConversationId()
            if (conversationId.isBlank()) {
                Logger.d(LOG_TAG, "restore skipped lastOpenedConversationBlank")
                return@launch
            }
            runCatchingCancellable {
                val lastRunOutcome = conversations.getConversation(conversationId)?.lastRunOutcome
                loadConversation(conversationId, preferLatestBranch = lastRunOutcome !in setOf(
                    TurnOutcome.Unknown.name, TurnOutcome.Interrupted.name,
                ))
            }.onFailure { t ->
                Logger.e(
                    LOG_TAG,
                    "restoreStartupState failed for id=$conversationId, falling back to clean state: ${t.message}",
                    t,
                )
                tryIgnore { conversations.setLastOpenedConversationId("") }
                updateState {
                    HomeChatUiState(
                        personalPrompts = personalPrompts,
                        personalPromptsLoaded = personalPromptsLoaded,
                        input = input,
                        catalogStatus = catalogStatus,
                        savedConfigs = savedConfigs,
                        globalActiveConfigId = globalActiveConfigId,
                        turnOptions = turnOptions,
                        draftEpoch = draftEpoch,
                        replyViewportEpoch = replyViewportEpoch,
                        workspacePath = workspacePath,
                        workspaceAccess = workspaceAccess,
                    ).withClearedTransient()
                }
            }
        }
    }

    /**
     * 载入会话。
     *
     * [preferLatestBranch] 为 true 时（列表点击、冷启动恢复）先落回分支组最新的一版：
     * 「打开这个会话」的语义是看它最新长什么样。
     * 翻页与重新生成后的载入自带明确目标，传 false。
     */
    private suspend fun loadConversation(id: String, preferLatestBranch: Boolean = false) {
        invalidateDraftRecovery()
        val target = if (preferLatestBranch) {
            tryOrDefault(id) {
                val record = conversations.getConversation(id)
                val rootId = record?.summary?.rootId
                if (rootId.isNullOrBlank()) id else conversations.latestBranchId(rootId) ?: id
            }
        } else {
            id
        }
        if (target != id) {
            Logger.i(LOG_TAG, "load conversation id=$id resolved to latest branch=$target")
        }
        val startedAtMs = System.currentTimeMillis()
        Logger.i(LOG_TAG, "load conversation id=$target started")
        val record = conversations.getConversation(target) ?: run {
            Logger.w(LOG_TAG, "load conversation id=$target not found")
            return
        }
        val leavingId = agent.conversation.value.id?.value
        if (leavingId != target) {
            detachBoundAgent()
            if (!leavingId.isNullOrBlank()) {
                runCatchingCancellable { conversations.bindConfig(leavingId) }
                    .onFailure { throwable ->
                        Logger.w(LOG_TAG, "bindConfig failed leavingId=$leavingId", throwable)
                    }
            }
        }
        draftSaveJob?.cancel()
        draftSaveJob = null
        // 切走前把还压在防抖里的文字落到原会话，避免最后几个字丢失。
        runCatching { draftStore().save(currentState.currentConversationId, currentState.input) }
        resetPacers()
        clearComposerCandidates()
        timedTurn = null
        conversationBeingLoaded = target
        readingEarlier = false
        updateState { copy(turnTiming = null, isLoadingConversation = true, replyViewportEpoch = replyViewportEpoch + 1, hasNewReplyBelow = false) }
        try {
            val title = record.summary.title.takeIf { it.isNotBlank() }
            conversationBeingLoaded = target
            val targetAgent = agentManager.switchTo(target)
            attachBoundAgent(targetAgent)
            executionOptionsReady.join()
            if (leavingId != target) discardAttachmentFailures()
            val restoredConversationDraft = if (leavingId != target) {
                runCatching { draftStore().load(target) }.getOrDefault("")
            } else ""
            updateState {
                copy(
                    turns = emptyList(),
                    input = restoredConversationDraft.ifEmpty { if (leavingId == target) input else "" },
                    currentConversationId = target,
                    currentConversationTitle = title,
                    boundConfigId = record.configId,
                    turnBranches = emptyMap(),
                    draftEpoch = if (leavingId != target) draftEpoch + 1 else draftEpoch,
                    attachmentImport = if (leavingId != target) null else attachmentImport,
                    attachmentFailures = if (leavingId != target) emptyList() else attachmentFailures,
                    isResolvingWorkspace = if (leavingId != target) false else isResolvingWorkspace,
                ).withClearedTransient()
            }
            restoreWorkspace(record.summary.rootId.takeIf { it.isNotBlank() } ?: target)
            applyConversation(targetAgent.conversation.value, animateTail = false, observeReplyGrowth = false)
            conversations.setLastOpenedConversationId(target)
            conversations.clearUnread(target)
            Logger.i(
                LOG_TAG,
                "load conversation done id=$target elapsedMs=${System.currentTimeMillis() - startedAtMs}",
            )
        } catch (throwable: Throwable) {
            conversationBeingLoaded = null
            throw throwable
        } finally {
            updateState { copy(isLoadingConversation = false) }
            if (agent.conversation.value.id?.value != target) conversationBeingLoaded = null
        }
    }

    private suspend fun clearUnread(id: String) {
        conversations.clearUnread(id)
    }

    // ── 历史派生操作 ────────────────────────────────────────────────────────
    // TODO(收进 Agent)：契约暂无 fork / delete 命令，组合仍留在业务侧：
    //  仓储按回合截断派生（forkAtTurn）→ load（Agent）→ stream（Agent）。
    //  截断点与回填内容由仓储从持久化条目算，本层只见回合下标与契约类型。

    private suspend fun continueAnswer() {
        if (currentState.isGenerating || currentState.isLoadingConversation || !currentState.canContinue) return
        val options = optionsForTurn() ?: return
        invalidateDraftRecovery()
        val savedDraft = agent.draft.value
        agent.updateDraft { Draft(text = "继续。接着上文中断处继续，不复述已经输出的内容。") }
        try {
            streamTimed(options)
        } finally {
            agent.updateDraft { savedDraft }
        }
    }

    /** 切换会话会替换输入和附件。即使图片尚未入库，也不能当成空草稿。 */
    private fun canChangeHistory(): Boolean {
        if (!currentState.canChangeHistory || agent.status.value.isRunning || currentState.attachmentImport != null) return false
        val draft = agent.draft.value
        if (currentState.input.isNotBlank() || draft.text.isNotBlank() ||
            draft.images.isNotEmpty() || draft.files.isNotEmpty() ||
            currentState.pendingImages.isNotEmpty() || currentState.pendingFiles.isNotEmpty() ||
            currentState.attachmentFailures.isNotEmpty()
        ) {
            sendEffect(HomeChatEffect.RestoreDraftOccupied)
            return false
        }
        return true
    }

    /** 三种操作都先派生新会话。只有重新生成可以自动发起请求。 */
    private suspend fun deriveTurn(turnId: Long, kind: ForkKind) {
        if (!canChangeHistory()) return
        val options = if (kind == ForkKind.Regenerate) {
            optionsForTurn() ?: return
        } else null
        val sourceId = agent.conversation.value.id?.value ?: return
        val result = conversations.forkAtTurn(sourceId, turnId.toInt(), kind)
        if (result == null) {
            sendEffect(HomeChatEffect.HistoryActionFailed)
            return
        }
        val preservedKeys = currentState.userToggledKeys.filterKeys { key ->
            val id = key.substringBefore('_').toLongOrNull()
            id != null && (id < turnId || (kind == ForkKind.Fork && id == turnId))
        }
        loadConversation(result.newConversationId)
        if (currentState.currentConversationId != result.newConversationId) {
            sendEffect(HomeChatEffect.HistoryActionFailed)
            return
        }
        updateState { copy(userToggledKeys = preservedKeys) }
        if (kind == ForkKind.Fork) return

        val images = result.images.map { DraftImage.Ready(it) }
        agent.updateDraft { it.copy(text = result.promptText, images = images, files = result.files) }
        if (options != null && streamTimed(options) == TurnStart.Started) {
            updateState { copy(input = "", pendingImages = emptyList(), pendingFiles = emptyList()) }
            return
        }
        // 回退或未能启动生成时，原问题仍可编辑，不丢附件。
        onInputChanged(result.promptText)
        updateState {
            copy(
                pendingImages = result.images.map { it.toHomeImage() },
                pendingFiles = result.files.map { it.toHomeFile() },
            )
        }
        if (options != null) sendEffect(HomeChatEffect.HistoryActionFailed)
    }

    private suspend fun switchTurnBranch(turnId: Long, delta: Int) {
        if (!canChangeHistory()) return
        val branchState = currentState.turnBranches[turnId] ?: return
        if (branchState.total <= 1) return
        val currentIndex = branchState.current - 1
        val targetIndex = currentIndex + delta
        if (targetIndex !in branchState.variantConversationIds.indices) return
        val targetId = branchState.variantConversationIds[targetIndex]
        if (targetId == currentState.currentConversationId) return
        Logger.i(
            LOG_TAG,
            "switch turn branch turnId=$turnId from=${currentIndex + 1} to=${targetIndex + 1} " +
                    "total=${branchState.total} target=$targetId"
        )
        loadConversation(targetId)
    }

    internal suspend fun deleteConversationNow(id: String) {
        val startedAtMs = System.currentTimeMillis()
        Logger.i(LOG_TAG, "delete conversation id=$id started")
        val groupIds = conversations.branchGroupIds(id)
        val currentOpenId = agent.conversation.value.id?.value
        val deletingCurrent = id == currentOpenId || groupIds.contains(currentOpenId)
        if (deletingCurrent) {
            startNewConversation()
        }
        groupIds.ifEmpty { listOf(id) }.forEach { branchId ->
            agentManager.destroy(branchId)
        }
        conversations.deleteConversation(id)
        if (!deletingCurrent) {
            Logger.d(LOG_TAG, "delete conversation id=$id notCurrent skipped")
            return
        }
        Logger.i(
            LOG_TAG,
            "delete conversation done id=$id elapsedMs=${System.currentTimeMillis() - startedAtMs}",
        )
    }

    // ── 展开态 ──────────────────────────────────────────────────────────────

    private fun toggleActionKey(key: String, isExpanded: Boolean) {
        updateState {
            copy(userToggledKeys = userToggledKeys + (key to isExpanded))
        }
    }

    private fun toggleActionRow(turnId: Long, source: ActionSource) {
        updateState {
            val currentTurnId = expandedActionTurnId
            val currentSource = expandedActionSource
            if (currentTurnId == turnId && currentSource == source) {
                copy(expandedActionTurnId = null, expandedActionSource = null)
            } else {
                copy(expandedActionTurnId = turnId, expandedActionSource = source)
            }
        }
    }

    // ── 内部 ────────────────────────────────────────────────────────────────

    private fun resetPacers() {
        textPacer.reset()
        thinkingPacer.reset()
        pacedTextBlockId = null
        pacedThinkingBlockId = null
    }

    override fun onCleared() {
        invalidateDraftRecovery()
        draftSaveJob?.cancel()
        draftSaveJob = null
        // 在途请求交给其他来源（或按拒绝结算）；本类不再持有来源身份
        approvalApprover.detach()
        detachBoundAgent()
        super.onCleared()
    }

    companion object {
        private const val LOG_TAG = "niki914_zafiro_HomeChatState"
        private const val DRAFT_SAVE_DEBOUNCE_MS = 350L
        private const val MIN_CLEARED_DRAFT_CODE_POINTS = 8
        private const val CLEARED_DRAFT_WINDOW_MS = 20_000L
    }
}

/**
 * 前台对话框的审批来源：单槽挂起，把在途请求交给构造时传入的回调渲染，
 * 等 [settle]（用户裁决）或 [detach]（ViewModel 销毁）回灌。
 * 同一时刻只支持一个在途请求。
 */
private class ForegroundDialogApprover(
    private val onPendingChanged: (ApprovalRequest?) -> Unit,
) : Approver {
    private data class Pending(val request: ApprovalRequest, val cont: CancellableContinuation<ApprovalDecision>)
    private val pending = AtomicReference<Pending?>(null)

    override suspend fun decide(request: ApprovalRequest): ApprovalDecision =
        suspendCancellableCoroutine { current ->
            val entry = Pending(request, current)
            pending.getAndSet(entry)?.cont?.cancel()
            onPendingChanged(request)
            current.invokeOnCancellation {
                if (pending.compareAndSet(entry, null)) onPendingChanged(null)
            }
        }

    /** UI 裁决入口。 */
    fun settle(request: ApprovalRequest, decision: ApprovalDecision) {
        val entry = pending.get()?.takeIf { it.request === request } ?: return
        if (!pending.compareAndSet(entry, null)) return
        onPendingChanged(null)
        entry.cont.resume(decision)
    }

    /** 注销前上报在途请求：取消挂起，让 agent 按「来源没了」继续结算。 */
    fun detach() {
        val current = pending.getAndSet(null)
        onPendingChanged(null)
        current?.cont?.cancel()
    }
}

/** 流只追加尾回合；正文只会扩展原尾块或作为新块出现。重试卡可能从尾部撤下。 */
private fun HomeChatTurn?.hasTextAddedAfter(previous: HomeChatTurn?): Boolean {
    val next = this ?: return false
    if (next.isCompactedDivider || (previous != null && next.id < previous.id)) return false
    val sameTurn = previous?.takeIf { it.id == next.id }
    if (sameTurn != null && next.userText != sameTurn.userText) return false
    val previousBlocks = sameTurn?.blocks.orEmpty()
    val start = previousBlocks.lastIndex.coerceAtLeast(0)
    for (index in start until next.blocks.size) {
        val text = (next.blocks[index] as? HomeChatBlock.Text)?.text ?: continue
        val old = (previousBlocks.getOrNull(index) as? HomeChatBlock.Text)?.text
        if (text.hasNonBlankSuffix(old?.length ?: 0) && (old == null || text.startsWith(old))) return true
    }
    return false
}

private fun String.hasNonBlankSuffix(offset: Int): Boolean {
    for (index in offset until length) {
        if (!this[index].isWhitespace()) return true
    }
    return false
}

private fun String.takeStreamPrefix(offset: Int): String {
    val end = offset.coerceIn(0, length)
    // Keep a trailing high surrogate buffered until its low surrogate arrives.
    return take(if (end > 0 && Character.isHighSurrogate(this[end - 1])) end - 1 else end)
}
