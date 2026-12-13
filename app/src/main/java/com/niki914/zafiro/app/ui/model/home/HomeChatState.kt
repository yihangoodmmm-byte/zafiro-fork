package com.niki914.zafiro.app.ui.model.home

import com.niki914.zafiro.api.model.AgentState
import com.niki914.zafiro.api.model.ResponseTokenUsage
import com.niki914.zafiro.api.model.ApprovalDecision
import com.niki914.zafiro.api.model.ApprovalRequest
import com.niki914.zafiro.api.model.ChatReasoningEffort
import com.niki914.zafiro.api.model.ChatTurnOptions
import com.niki914.zafiro.api.model.ContextPreview
import com.niki914.zafiro.api.model.ContextUsage
import com.niki914.zafiro.repo.resolveModelSelection
import com.niki914.zafiro.api.model.ContextCompaction
import com.niki914.zafiro.app.conversation.ConversationRecord
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.conversation.ForkKind
import com.niki914.zafiro.app.conversation.ForkResult
import com.niki914.zafiro.app.conversation.TurnBranchState
import com.niki914.zafiro.app.ui.model.SavedConfigSummary
import com.niki914.zafiro.business.files.WorkspaceAccess
import com.niki914.zafiro.chat.LlmErrorCode
import com.niki914.zafiro.chat.agentic.WorkflowPlanReport
import com.niki914.zafiro.chat.agentic.buildin.StepCheck

internal interface HomeConversationStore {
    suspend fun lastOpenedConversationId(): String
    suspend fun setLastOpenedConversationId(value: String)
    suspend fun loadLastConversationOnStartup(): Boolean
    suspend fun getConversation(id: String): ConversationRecord?
    suspend fun draftText(): String
    suspend fun setDraftText(value: String)
    suspend fun loadTurnOptions(): ChatTurnOptions = ChatTurnOptions()
    suspend fun saveTurnOptions(options: ChatTurnOptions) {}
    suspend fun loadWorkspace(key: String): String? = null
    suspend fun saveWorkspace(key: String, path: String?) {}
    suspend fun assignDraftWorkspace(key: String, path: String) {
        saveWorkspace(key, path)
        saveWorkspace("", null)
    }
    suspend fun bindConfig(conversationId: String)
    suspend fun updateConfigId(conversationId: String, configId: String)
    suspend fun deleteConversation(id: String)
    suspend fun clearUnread(conversationId: String)

    // TODO(收进 Agent)：历史派生操作（reGenerate / fork / rewind）本轮留在业务侧自己组合
    //  fork（仓储）→ load（Agent）→ stream（Agent）。契约暂无 fork / delete 命令，为此不改。
    //  截断点与回填内容由仓储按回合计算，UI 侧不见底层条目与 okia 消息。
    suspend fun editAnswer(sourceId: String, turnIndex: Int, text: String): ForkResult? = null

    suspend fun forkAtTurn(sourceId: String, turnIndex: Int, kind: ForkKind): ForkResult?

    /** 分支组全部成员（按序号升序）；单版本会话返回空列表。 */
    suspend fun branchGroup(conversationId: String): List<ConversationSummary>

    /** 分支组内最新一版的会话 id；查不到时 null。 */
    suspend fun latestBranchId(rootId: String): String?

    /** 删除会话及其整个分支组。 */
    suspend fun branchGroupIds(conversationId: String): List<String>
}


data class AttachmentSource(val uri: String, val photo: Boolean, val cameraPath: String? = null)

data class AttachmentImport(val total: Int, val completed: Int = 0)

data class AttachmentFailure(val source: AttachmentSource, val name: String?, val reason: FileAttachReason)

enum class ActionSource { User, Agent }

/**
 * 消息操作行显示模式：OnTap 点击消息弹出、再点收起；
 * Always 常显、永不收回，按钮去背景只留图标（降噪音）。
 */
enum class MessageActionsDisplay { OnTap, Always }

enum class HomeToolState {
    Running,
    Succeeded,
    Failed,
}

data class HomeToolStatus(
    val callId: String? = null,
    val name: String,
    val state: HomeToolState,
    val resultText: String? = null,
    val failedReason: String? = null,
    /** 本地化显示名 res id；null → 回退 [name]（Custom Tool / MCP）。 */
    val displayNameRes: Int? = null,
    /** 工具参数原文（复制用）；显示预览由 UI 从原文裁剪。null → 只显示标题无预览、无复制。 */
    val inputText: String? = null,
    /** 工具返回的图片引用（view_image / screenshot 等），path 指向 image_cache 落盘文件。 */
    val images: List<HomeChatImage> = emptyList(),
    val workflowReport: WorkflowPlanReport? = null,
    val stepCheck: StepCheck? = null,
    val isInterrupted: Boolean = false,
    val statusLabelRes: Int? = null,
)

sealed interface HomeChatBlock {
    data class Text(val text: String) : HomeChatBlock
    data class Thinking(val id: Int, val text: String, val isComplete: Boolean = false) :
        HomeChatBlock

    data class Tool(val status: HomeToolStatus) : HomeChatBlock
    data class Error(
        val message: String?,
        val code: LlmErrorCode? = null,
        /** RetryExhausted 专属：已耗尽的重试次数。 */
        val attempts: Int? = null,
    ) : HomeChatBlock

    /**
     * 瞬时重试提示：传输层自动重试进行中。不进持久化状态（落盘无意义），
     * 下一个流事件到达即清除（由 `ConversationReducer` 处理）。
     */
    data class Retrying(
        val attempt: Int,
        val maxAttempts: Int,
        val delayMs: Long,
        val reason: String,
    ) : HomeChatBlock
}

data class HomeChatTurn(
    val id: Long,
    val userText: String,
    val images: List<HomeChatImage> = emptyList(),
    val files: List<HomeChatFile> = emptyList(),
    val blocks: List<HomeChatBlock> = emptyList(),
    val responseUsage: List<ResponseTokenUsage> = emptyList(),
    val isCompactedDivider: Boolean = false,
    val isCompacting: Boolean = false,
) {
    val hasReplyText: Boolean
        get() = blocks.any { it is HomeChatBlock.Text && it.text.isNotBlank() }

    /** 复制、朗读、编辑共用同一份正文，不拼入思考过程与工具输出。 */
    fun replyText(): String = blocks.filterIsInstance<HomeChatBlock.Text>()
        .filter { it.text.isNotBlank() }.joinToString("\n\n") { it.text }
}

/**
 * 用户消息附带的图片（落盘路径引用）。
 * 待发送与已发送共用：send 时 pendingImages 移入 turn.images，字段语义不变。
 * path：落盘路径（发送链路与 UI 渲染共用；图片字节在 app 沙箱，重启不丢）。
 */
data class HomeChatImage(
    val id: String,
    val path: String,
)

/**
 * 用户消息附带的文件 / 文件夹引用（**真实路径**，不是沙箱路径 —— 文件不拷贝）。
 * 待发送与已发送共用：send 时 pendingFiles 移入 turn.files，字段语义不变。
 *
 * 显示名是路径的 basename（「诚实的文件命名」）：不另存名字字段，
 * 免得名字和硬盘上的东西脱钩。目录靠末尾 `/` 识别，[name] 会把它去掉。
 */
data class HomeChatFile(
    val id: String,
    val path: String,
) {
    val name: String get() = path.trimEnd('/').substringAfterLast('/')
    val category: HomeChatFileCategory get() = HomeChatFileCategory.fromPath(path)
}

data class HomeChatUiState(
    val input: String = "",
    val answerOptionsTurn: Long? = null,
    val answerEditTurn: Long? = null,
    val answerEditText: String = "",
    val canContinue: Boolean = false,
    /** 待发送图片（composer 上方图片条）。send 时移入新 turn.images 并清空。 */
    val pendingImages: List<HomeChatImage> = emptyList(),
    /** 待发送文件 / 文件夹（composer 上方文件条）。send 时移入新 turn.files 并清空。 */
    val pendingFiles: List<HomeChatFile> = emptyList(),
    val turns: List<HomeChatTurn> = emptyList(),
    val isGenerating: Boolean = false,
    val isStopping: Boolean = false,
    val turnTiming: HomeTurnTiming? = null,
    val taskStatus: AgentState = AgentState.Idle(),
    val isLoadingConversation: Boolean = false,
    /** 内容发射版本，用于 Compose 贴底触发；不携带事件类型。 */
    val conversationVersion: Int = 0,
    val currentConversationId: String? = null,
    val currentConversationTitle: String? = null,
    /**
     * 按 Turn ID 映射的局部变体分支状态。
     */
    val turnBranches: Map<Long, TurnBranchState> = emptyMap(),
    val userToggledKeys: Map<String, Boolean> = emptyMap(),
    val expandedActionTurnId: Long? = null,
    val expandedActionSource: ActionSource? = null,
    /** 当前正在流式产生的思考块 key；仅驱动 thinking 块内滚动跟随。 */
    val activeThinkingKey: String? = null,
    /**
     * 前台待裁决的审批请求；非空即渲染对应对话框。裁决用
     * [HomeChatIntent.ResolveApproval]，结算后归 null。
     */
    val pendingApproval: ApprovalRequest? = null,
    val catalogStatus: ModelCatalogStatus = ModelCatalogStatus.Loading,
    val savedConfigs: List<SavedConfigSummary> = emptyList(),
    val globalActiveConfigId: String = "",
    val boundConfigId: String? = null,
    val isQuickSwitchVisible: Boolean = false,
    /**
     * 上下文占用进度（0f..1f），给 Composer 的环用；null = 无数据（首轮之前、
     * 或模型未上报 usage），此时不画环。
     */
    val contextProgress: Float? = null,
    val contextUsage: ContextUsage? = null,
    val contextPreview: ContextPreview? = null,
    val contextPreviewVisible: Boolean = false,
    val contextThresholdVisible: Boolean = false,
    val contextThresholdInput: String = "80000",

    val contextCompaction: ContextCompaction = ContextCompaction(),
    val turnOptions: ChatTurnOptions = ChatTurnOptions(),
    val isResolvingWorkspace: Boolean = false,
    val workspacePath: String? = null,
    val workspaceAccess: WorkspaceAccess? = null,
    val draftEpoch: Int = 0,
    val projectMention: ProjectMention? = null,
    val personalPromptsLoaded: Boolean = false,
    val personalPrompts: List<PersonalPrompt> = emptyList(),
    val personalPromptEditor: PersonalPrompt? = null,
    val slashEdit: SlashEdit? = null,
    val dismissedSlash: SlashEdit? = null,
    val attachmentImport: AttachmentImport? = null,
    val attachmentFailures: List<AttachmentFailure> = emptyList(),
    val clearedDraftToken: Long? = null,
    val replyViewportEpoch: Long = 0L,
    val hasNewReplyBelow: Boolean = false,
) {
    val displayConfig: SavedConfigSummary?
        get() = resolveModelSelection(savedConfigs, boundConfigId, globalActiveConfigId, SavedConfigSummary::id)

    val activeConfigId: String?
        get() = displayConfig?.id

    internal val modelEntry: ModelEntry
        get() = modelEntry(catalogStatus, savedConfigs.isNotEmpty(), displayConfig != null)

    internal val composerAction: ComposerAction
        get() = composerAction(
            entry = modelEntry,
            hasPayload = input.isNotBlank() || pendingImages.isNotEmpty() || pendingFiles.isNotEmpty(),
            generating = isGenerating && (taskStatus as? AgentState.WaitingApproval)?.canStop != false,
            stopping = isStopping,
            busy = (taskStatus as? AgentState.WaitingApproval)?.canStop == false || isLoadingConversation || isResolvingWorkspace || attachmentImport != null || attachmentFailures.isNotEmpty(),
        )

    internal val startContent: StartContent
        get() = startContent(
            entry = modelEntry,
            idle = turns.isEmpty() && canChangeHistory,
            hasText = input.isNotEmpty(),
            hasImages = pendingImages.isNotEmpty(),
            hasFiles = pendingFiles.isNotEmpty(),
        )

    val canChangeHistory: Boolean
        get() = !isLoadingConversation && !isGenerating && !isStopping

    val canSwitchModel: Boolean
        get() = canChangeHistory
}

/**
 * 会话切换时的统一瞬态清理：三组展开态 + 操作行 + active thinking 指针 + 自动展开记录全清，
 * 新会话不复用任何展开状态。所有会话切换路径（restore/load/new/delete）统一调用。
 */
fun HomeChatUiState.withClearedTransient() = copy(
    answerOptionsTurn = null,
    answerEditTurn = null,
    answerEditText = "",
    canContinue = false,
    pendingImages = emptyList(),
    pendingFiles = emptyList(),
    userToggledKeys = emptyMap(),
    expandedActionTurnId = null,
    expandedActionSource = null,
    activeThinkingKey = null,
    isQuickSwitchVisible = false,
    contextProgress = null,
    contextUsage = null,
    contextPreview = null,
    contextPreviewVisible = false,
    contextThresholdVisible = false,
    contextCompaction = ContextCompaction(),
    clearedDraftToken = null,
)

sealed interface HomeChatIntent {
    data class InputChanged(val value: String) : HomeChatIntent
    data class EditSlashField(val edit: SlashEdit, val allowPalette: Boolean) : HomeChatIntent
    data class BrowseMention(val edit: SlashEdit, val directory: String) : HomeChatIntent
    data class PickMention(val edit: SlashEdit, val path: String) : HomeChatIntent
    data object OpenPersonalPrompt : HomeChatIntent
    data object ClosePersonalPrompt : HomeChatIntent
    data object SavePersonalPrompt : HomeChatIntent
    data class EditPersonalPrompt(val value: PersonalPrompt) : HomeChatIntent
    data class ChoosePersonalPrompt(val edit: SlashEdit, val prompt: PersonalPrompt) : HomeChatIntent
    data class BookmarkTurn(val turnId: Long, val epoch: Int, val conversationId: String?, val title: String) : HomeChatIntent
    data class QuoteQuestion(val turnId: Long, val epoch: Int, val conversationId: String?) : HomeChatIntent
    data class QuoteSelection(val text: String, val epoch: Int, val conversationId: String?) : HomeChatIntent
    data class ChooseSlash(val edit: SlashEdit, val template: SlashTemplate, val body: String) : HomeChatIntent
    data class DismissSlash(val edit: SlashEdit) : HomeChatIntent
    data class EditInput(val value: String, val draftEpoch: Int, val conversationId: String?) : HomeChatIntent
    data class RestoreClearedDraft(val token: Long) : HomeChatIntent
    data object CheckClearedDraftExpiry : HomeChatIntent
    data class ReplyViewportChanged(val epoch: Long, val atLatest: Boolean) : HomeChatIntent
    data class InsertStarter(val text: String) : HomeChatIntent
    data class AppendRunLog(val text: String, val epoch: Int, val conversationId: String?, val workspace: String) : HomeChatIntent
    data class AppendProjectReference(val value: String) : HomeChatIntent
    data object CompactContext : HomeChatIntent
    data object OpenContextPreview : HomeChatIntent
    data object CloseContextPreview : HomeChatIntent
    data object OpenContextThreshold : HomeChatIntent
    data object CloseContextThreshold : HomeChatIntent
    data class EditContextThreshold(val value: String) : HomeChatIntent
    data object SaveContextThreshold : HomeChatIntent
    data class PrepareRecoveryDraft(val text: String, val draftEpoch: Int, val conversationId: String?) : HomeChatIntent
    data object ContinueAnswer : HomeChatIntent
    data class ShowAnswerOptions(val turnId: Long?) : HomeChatIntent
    data class OpenAnswerEdit(val turnId: Long) : HomeChatIntent
    data class ChangeAnswerEdit(val text: String) : HomeChatIntent
    data object CloseAnswerEdit : HomeChatIntent
    data object SaveAnswerEdit : HomeChatIntent
    data object Send : HomeChatIntent
    data class RestoreFailedInput(val turnId: Long, val conversationId: String?) : HomeChatIntent
    data object Warmup : HomeChatIntent

    data class ImportAttachments(val sources: List<AttachmentSource>, val draftEpoch: Int) : HomeChatIntent
    data object RetryAttachments : HomeChatIntent
    data class RemoveFailedAttachment(val source: AttachmentSource) : HomeChatIntent
    data class ImageRemoved(val id: String) : HomeChatIntent
    data class FileRemoved(val id: String) : HomeChatIntent

    data class WorkspaceSelected(val input: String) : HomeChatIntent
    data object ClearWorkspace : HomeChatIntent
    data object ReauthorizeWorkspace : HomeChatIntent
    data object RefreshWorkspace : HomeChatIntent
    data object OpenWorkspaceWorkbench : HomeChatIntent
    data object ToggleWorkflow : HomeChatIntent
    data object ToggleReasoningGuide : HomeChatIntent
    data class SelectReasoningEffort(val effort: ChatReasoningEffort?) : HomeChatIntent

    data object StopGenerating : HomeChatIntent
    data object NewConversation : HomeChatIntent
    data class LoadConversation(val id: String, val exact: Boolean = false) : HomeChatIntent
    data class ClearUnread(val conversationId: String) : HomeChatIntent
    data class DeleteConversation(val id: String) : HomeChatIntent
    data class ToggleActionKey(val key: String, val isExpanded: Boolean) : HomeChatIntent
    data class ToggleActionRow(val turnId: Long, val source: ActionSource) : HomeChatIntent
    data class ReGenerateAt(val turnId: Long) : HomeChatIntent

    /** 翻页到指定 Turn 的相邻分支：-1 上一版、+1 下一版；超出范围忽略。 */
    data class SwitchTurnBranch(val turnId: Long, val delta: Int) : HomeChatIntent
    data class ForkAt(val turnId: Long) : HomeChatIntent
    data class RewindAt(val turnId: Long) : HomeChatIntent

    /** 前台对话框的裁决回灌；由 [com.niki914.zafiro.api.Approver] 实现侧等待。 */
    data class ResolveApproval(val decision: ApprovalDecision, val request: ApprovalRequest) : HomeChatIntent

    data object OpenQuickSwitch : HomeChatIntent
    data object DismissQuickSwitch : HomeChatIntent
    data class SelectConfig(val id: String) : HomeChatIntent
    data object RefreshConfigs : HomeChatIntent
}

/**
 * 一次性效果。**持久**的状态（对话框、展开态）继续走 [HomeChatUiState]；
 * 用过即弃的提示走这里，不污染状态。
 */
sealed interface HomeChatEffect {
    data class OpenWorkspaceWorkbench(val path: String) : HomeChatEffect
    data class WorkspaceFailed(val reason: FileAttachReason) : HomeChatEffect
    data object WorkspaceBusy : HomeChatEffect
    data object TurnOptionsSaveFailed : HomeChatEffect
    data object EmptyInputAttempted : HomeChatEffect
    data object RestoreDraftOccupied : HomeChatEffect
    data object FocusComposer : HomeChatEffect
    data object HistoryActionFailed : HomeChatEffect
    data class ContextNotice(val phase: ContextCompaction.Phase) : HomeChatEffect
}

/**
 * 附件导入或工作区绑定失败原因。
 * 定义在这里而不是直接用那个类型：content 包不依赖 `business:api` / `business:files`，
 * 契约类型到 UI 模型的翻译只发生在 mapper 与 ViewModel 里。
 */
enum class FileAttachReason {
    /** 解析不出真实路径（云盘 / SD 卡 / 其它 provider）。 */
    Unresolvable,

    /** 没拿到全局文件访问权。 */
    NoPermission,

    /** 权限拿到了但路径读不到。 */
    Unreadable,
}

data class HomeTurnTiming(val startedAt: Long, val finishedAt: Long? = null)
