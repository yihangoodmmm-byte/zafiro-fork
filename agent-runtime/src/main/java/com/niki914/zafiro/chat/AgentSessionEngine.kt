package com.niki914.zafiro.chat

import com.niki914.logging.Logger
import com.niki914.okia.Okia
import com.niki914.okia.conversation.Conversation
import com.niki914.okia.mcp.McpServerDiscoverySnapshot
import com.niki914.okia.conversation.SessionSnapshot
import com.niki914.okia.error.RetryPolicy
import com.niki914.okia.hooks.SerializationHolder
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.Message
import com.niki914.okia.message.ThinkingLevel
import com.niki914.okia.message.contextTokens
import com.niki914.okia.tooling.ToolRegistry
import com.niki914.zafiro.api.AgentControl
import com.niki914.zafiro.api.model.ChatTurnOptions
import com.niki914.zafiro.api.model.ContextPreview
import com.niki914.zafiro.api.model.ContextCompaction
import com.niki914.zafiro.api.model.FileRef
import com.niki914.zafiro.api.model.WorkspaceDirectory
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.chat.agentic.ChatTurnPrompt
import com.niki914.zafiro.chat.agentic.IngestedImage
import com.niki914.zafiro.chat.agentic.LongTermMemoryContext
import com.niki914.zafiro.chat.agentic.PermissionPromptContext
import com.niki914.zafiro.chat.agentic.TeamConsultationTool
import com.niki914.zafiro.chat.agentic.TeamTaskBoard
import com.niki914.zafiro.chat.agentic.TeamTaskStore
import com.niki914.zafiro.chat.agentic.ToolManager
import com.niki914.zafiro.chat.agentic.WorkflowPlanTool
import com.niki914.zafiro.chat.agentic.WorkspaceAcceptanceTool
import com.niki914.zafiro.chat.agentic.WorkspaceRequestContext
import com.niki914.zafiro.chat.agentic.WorkspaceTurnReviews
import com.niki914.zafiro.chat.agentic.shell.TerminalSessionPool
import com.niki914.zafiro.chat.compaction.Compactor
import com.niki914.zafiro.chat.compaction.ContextPruner
import com.niki914.zafiro.chat.compaction.RequestContextBudget
import com.niki914.zafiro.chat.prompt.LayerOrigin
import com.niki914.zafiro.chat.prompt.PromptComposeContext
import com.niki914.zafiro.chat.prompt.PromptComposer
import com.niki914.zafiro.chat.prompt.PromptExtraLayer
import com.niki914.zafiro.chat.prompt.PromptSkill
import com.niki914.zafiro.chat.prompt.renderSkillContext
import com.niki914.zafiro.platform.browser.BrowserService
import com.niki914.zafiro.service.findService
import com.niki914.zafiro.settings.RuntimeEnvironment
import com.niki914.zafiro.settings.model.DEFAULT_CONTEXT_WINDOW_TOKENS
import com.niki914.zafiro.settings.model.LlmProtocol
import com.niki914.zafiro.settings.model.RuntimeLlmConfig
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

/**
 * 独立的 Agent 底层会话引擎。
 *
 * 每个 Agent 实例独立持有一份：
 * - 独立的底层 Okia 会话树与 Hooks（[OkiaSessionAssembler]）；
 * - 独立的工具注册表（[ToolRegistrySynchronizer]）；
 * - 独立的流执行管道与回合状态（[LlmStreamPipeline]）。
 */
class AgentSessionEngine {
    companion object {
        const val LOG_TAG = "niki914_zafiro_AgentSessionEngine"
        const val NO_IDLE_TIMEOUT_SECONDS = Long.MAX_VALUE / 1000
    }

    fun interface OkiaFactory {
        suspend fun create(
            protocol: LlmProtocol,
            restore: SessionSnapshot?,
            config: ResolvedLlmConfig,
        ): Okia
    }

    val tenantId: String = UUID.randomUUID().toString()

    var agentControlProvider: (() -> AgentControl?)? = null

    private var runtimeState: RuntimeState? = null

    private data class TurnPrompt(val sessionId: String, val base: String, val full: String)
    @Volatile
    private var lastTurnPrompt: TurnPrompt? = null

    private fun budgetSystemPrompt(session: Okia, base: String): String =
        lastTurnPrompt?.takeIf { it.sessionId == session.conversation.value.id && it.base == base }?.full ?: base
    private val executionMutex = Mutex()

    private data class ConversationTeam(val sessionId: String, val workspace: String?, val board: TeamTaskBoard)

    @Volatile
    private var conversationTeam: ConversationTeam? = null
    @Volatile
    private var automaticCompactionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var automaticCompactionMonitor: Job? = null
    private val automaticCompactionMutex = Mutex()

    @Volatile
    private var idleCompactionJob: Job? = null

    @Volatile
    private var lastAutomaticCompactionTrigger: AutomaticCompactionTrigger? = null

    private data class AutomaticCompactionTrigger(
        val usedTokens: Long,
        val historySize: Int,
        val windowTokens: Long,
        val thresholdTokens: Long,
        val configId: String,
    )

    // Okia runs tools in its own coroutine scope. Pass the accepted turn's path through the
    // per-engine executor, rather than relying on coroutine context from the caller of send().
    @Volatile
    private var activeWorkspacePath: String? = null

    private val imageManager = ImageIngestionManager()
    private val toolSynchronizer = ToolRegistrySynchronizer(
        tenantId = tenantId,
        agentControlProvider = { agentControlProvider?.invoke() },
        workspacePathProvider = { activeWorkspacePath },
    ) { runtimeState?.snapshot?.tools }
    private val prefixComposer = TurnPrefixComposer()
    internal val sessionAssembler = OkiaSessionAssembler(
        toolRegistry = toolSynchronizer.toolRegistry,
        imageLoader = imageManager.imageLoader,
        ensureImageSaver = imageManager::ensureImageSaver,
        prepareContext = ::prepareRequestContext,
        contextCommitted = ::contextCommitted,
    )
    internal val streamPipeline = LlmStreamPipeline()

    private val toolManager = ToolManager()
    private val mcpRefreshScheduler =
        McpRefreshScheduler(CoroutineScope(SupervisorJob() + Dispatchers.IO))

    internal val toolRegistry: ToolRegistry get() = toolSynchronizer.toolRegistry

    var compactor: Compactor = Compactor(
        summaryGenerator = { systemPrompt, userPrompt ->
            generateSummary(systemPrompt, userPrompt)
        }
    )

    internal var okia: Okia?
        get() = sessionAssembler.activeSession
        set(value) {
            sessionAssembler.activeSession = value
        }

    internal var okiaFactory: OkiaFactory
        get() = sessionAssembler.okiaFactory
        set(value) {
            sessionAssembler.okiaFactory = value
        }

    val currentConversation: StateFlow<Conversation?> get() = sessionAssembler.currentConversation
    val keepScreenOn: StateFlow<Boolean> get() = streamPipeline.turnActive

    /** 当前生效配置的上下文窗口；[refresh] 时随配置一起落。读者：`AgentImpl.contextUsage` 的分母。 */
    private val contextWindowFlow = MutableStateFlow(DEFAULT_CONTEXT_WINDOW_TOKENS)
    val contextWindowTokens: StateFlow<Long> = contextWindowFlow.asStateFlow()

    @Volatile
    var boundConfigId: String = ""
        private set

    fun bindConfig(configId: String) {
        boundConfigId = configId
        contextRevision.value += 1
    }

    internal fun resetForTest() {
        automaticCompactionScope.cancel()
        automaticCompactionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        automaticCompactionMonitor = null
        lastAutomaticCompactionTrigger = null
        sessionAssembler.resetForTest()
        lastTurnPrompt = null
        conversationTeam = null
        runtimeState = null
        toolSynchronizer.reset()
        mcpRefreshScheduler.reset()
        prefixComposer.reset()
        contextWindowFlow.value = DEFAULT_CONTEXT_WINDOW_TOKENS
        boundConfigId = ""
        contextRevision.value += 1
        compactor = Compactor(
            summaryGenerator = { systemPrompt, userPrompt ->
                generateSummary(systemPrompt, userPrompt)
            }
        )
    }


    private val contextCompactionFlow = MutableStateFlow(ContextCompaction())
    val contextCompaction: StateFlow<ContextCompaction> = contextCompactionFlow.asStateFlow()

    private fun publishCompaction(
        phase: ContextCompaction.Phase,
        before: Long? = null,
        after: Long? = null,
        manual: Boolean = false,
    ) {
        contextCompactionFlow.value = ContextCompaction(
            sequence = contextCompactionFlow.value.sequence + 1,
            phase = phase,
            beforeTokens = before,
            afterTokens = after,
            manual = manual,
        )
    }

    private fun contextCommitted(request: SerializationHolder) {
        val payload = request.contextCheckpoint?.let(ContextPruner::payloadOf) ?: return
        publishCompaction(ContextCompaction.Phase.Compacted, payload.tokensBefore, payload.tokensAfter)
        contextRevision.value += 1
    }

    private suspend fun generateCompactionSummary(system: String, prompt: String): String = try {
        compactor.generateSummaryText(system, prompt).also {
            if (it.isBlank()) publishCompaction(ContextCompaction.Phase.Failed, manual = contextCompaction.value.manual)
        }
    } catch (cancelled: CancellationException) {
        publishCompaction(ContextCompaction.Phase.Cancelled, manual = contextCompaction.value.manual)
        throw cancelled
    } catch (failure: Exception) {
        publishCompaction(ContextCompaction.Phase.Failed, manual = contextCompaction.value.manual)
        throw failure
    }

    private suspend fun prepareRequestContext(request: SerializationHolder) {
        val raw = request.originalHistory
        val snapshot = request.snapshot
        val window = contextWindowFlow.value
        val workspace = activeWorkspacePath
        fun withWorkspace(messages: List<Message>) = WorkspaceRequestContext.attachReminder(messages, workspace)
        fun measure(messages: List<Message>) = RequestContextBudget.count(
            snapshot.systemPrompt, snapshot.tools, withWorkspace(messages),
        )
        val reminderCost = RequestContextBudget.text(WorkspaceRequestContext.render(workspace, instructionBytes = 0))
        val replyBudget = RequestContextBudget.reserveReply(window, snapshot.maxTokens)
        val before = measure(request.history)
        var messages = request.history
        var cost = before
        var checkpoint: Message.User? = null
        val exceedsWindow = !RequestContextBudget.allocate(window, snapshot.maxTokens, before).fits
        val nearLimit = Compactor.shouldCompact(before, window, compactor.thresholdTokens, replyBudget)
        if (request.recoveringContextOverflow || exceedsWindow || nearLimit) {
            publishCompaction(ContextCompaction.Phase.Running, before = before)
            val candidate = compactor.prepare(
                raw, window, replyBudget,
                preserveActiveTurn = true,
                requestOverhead = measure(emptyList()) + reminderCost +
                    (request.continuationPrompt?.let(RequestContextBudget::message) ?: 0L),
                generate = ::generateCompactionSummary,
            )
            if (candidate != null) {
                val projected = projectedContext(raw + candidate, request.continuationPrompt)
                val candidateCost = measure(projected)
                if (candidateCost < before) {
                    checkpoint = candidate
                    messages = projected
                    cost = candidateCost
                }
            }
            if (checkpoint == null && contextCompaction.value.phase == ContextCompaction.Phase.Running) {
                publishCompaction(ContextCompaction.Phase.Unchanged, before = before, after = cost)
            }
        }
        val allocation = RequestContextBudget.allocate(window, snapshot.maxTokens, cost)
        // Only history and the output allowance change; the system prompt is never truncated.
        request.write(snapshot.copy(maxTokens = allocation.outputTokens), withWorkspace(messages), "context_budget")
        val overflow = !allocation.fits
        Logger.i(
            LOG_TAG,
            "prompt budget systemChars=${snapshot.systemPrompt?.length ?: 0} " +
                "systemTokens=${RequestContextBudget.text(snapshot.systemPrompt)} " +
                "inputTokens=$cost window=$window fits=${allocation.fits} " +
                "systemPreserved=${request.snapshot.systemPrompt == snapshot.systemPrompt}",
        )
        if (overflow && checkpoint != null) {
            publishCompaction(ContextCompaction.Phase.Unchanged, before = before, after = before)
        }
        request.recordContext(cost, checkpoint.takeUnless { overflow }, overflow = overflow)
    }

    private val contextRevision = MutableStateFlow(0L)
    val contextChanges = contextRevision.asStateFlow()

    init {
        startAutomaticCompactionMonitor()
    }

    private fun startAutomaticCompactionMonitor() {
        if (automaticCompactionMonitor?.isActive == true) return
        automaticCompactionMonitor = automaticCompactionScope.launch {
            combine(
                sessionAssembler.currentConversation,
                contextWindowFlow,
                contextRevision,
            ) { conversation, window, _ -> conversation to window }.collect { (conversation, window) ->
                if (executionMutex.isLocked) return@collect
                val used = estimateContext(draft = "", attachments = 0) ?: return@collect
                if (!shouldAutomaticallyCompact(used, window)) {
                    lastAutomaticCompactionTrigger = null
                    return@collect
                }
                val trigger = AutomaticCompactionTrigger(
                    usedTokens = used,
                    historySize = conversation?.history?.size ?: 0,
                    windowTokens = window,
                    thresholdTokens = compactor.thresholdTokens,
                    configId = boundConfigId,
                )
                if (trigger == lastAutomaticCompactionTrigger || idleCompactionJob?.isActive == true) return@collect
                lastAutomaticCompactionTrigger = trigger
                val job = launch(start = CoroutineStart.LAZY) {
                    runCatchingCancellable { compactAutomatically() }
                        .onFailure { Logger.w(LOG_TAG, "automatic context compaction failed", it) }
                }
                idleCompactionJob = job
                job.start()
            }
        }
    }

    val contextReplyTokens: Int? get() = runtimeState?.snapshot?.config?.maxTokens
    val contextConfigId: String? get() = runtimeState?.configId
    val contextWindowSource: String? get() = runtimeState?.contextWindowSource

    fun estimateContext(draft: String, attachments: Int): Long? {
        val state = runtimeState?.takeIf { it.configId == boundConfigId } ?: return null
        val config = state.snapshot.config
        val raw = okia?.conversation?.value?.history?.map { it.message }.orEmpty()
        val messages = projectedContext(raw)
        val tools = toolRegistry.snapshot().map { it.descriptor }
        return RequestContextBudget.count(budgetSystemPrompt(state.okia, config.finalSystemPrompt), tools, messages) +
            RequestContextBudget.text(draft) + 1024L * attachments
    }

    val contextCompactionThresholdTokens: Long get() = compactor.thresholdTokens

    fun setCompactionThreshold(tokens: Int) {
        require(tokens == 0 || tokens in 1_024..2_000_000)
        compactor.thresholdTokens = tokens.toLong()
        lastAutomaticCompactionTrigger = null
        contextRevision.value += 1
    }

    fun previewContext(draft: String, attachments: Int): ContextPreview? {
        val state = runtimeState?.takeIf { it.configId == boundConfigId } ?: return null
        val system = budgetSystemPrompt(state.okia, state.snapshot.config.finalSystemPrompt)
        val messages = projectedContext(state.okia.conversation.value.history.map { it.message })
        val tools = toolRegistry.snapshot().map { it.descriptor }
        val content = buildString {
            appendLine("[system]")
            appendLine(system)
            appendLine("[tools]")
            tools.forEach { appendLine(it.wireName); appendLine(it.description); appendLine(it.inputSchemaJson) }
            appendLine("[messages]")
            messages.forEach { appendLine(Json.encodeToString(Message.serializer(), it)) }
            if (draft.isNotEmpty()) { appendLine("[draft]"); appendLine(draft) }
            if (attachments > 0) appendLine("[attachments: $attachments]")
        }
        return ContextPreview(
            systemTokens = 16 + RequestContextBudget.text(system),
            toolTokens = RequestContextBudget.count(null, tools, emptyList()) - 16,
            historyTokens = messages.sumOf(RequestContextBudget::message),
            draftTokens = RequestContextBudget.text(draft),
            attachmentTokens = 1024L * attachments,
            content = content,
        )
    }

    private fun projectedContext(raw: List<Message>, continuation: Message.User? = null): List<Message> {
        val pruned = ContextPruner.prune(raw).messages
        return sessionAssembler.withMissingToolResultsFilled(if (continuation == null) pruned else pruned + continuation)
    }

    private val refreshMutex = Mutex()

    /**
     * 预热底层 Okia 会话与 MCP 工具发现。
     * 幂等调用：无可用会话时触发首轮 refresh；已有会话时不做多余重装配。
     */
    suspend fun warmup() {
        if (runtimeState == null) {
            runCatchingCancellable {
                refresh()
            }.onFailure { throwable ->
                Logger.d(LOG_TAG, "warmup skipped or failed: ${throwable.message}")
            }
        }
    }

    suspend fun refresh(restore: SessionSnapshot? = null): LlmRuntimeSnapshot = refreshMutex.withLock {
        if (!automaticCompactionScope.isActive) {
            automaticCompactionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        }
        startAutomaticCompactionMonitor()
        val refreshStartedAtMs = System.currentTimeMillis()
        val gateway = RuntimeEnvironment.awaitSettingsGateway()
        val configId = boundConfigId
        val llmConfig = gateway.readLlmConfig(configId = configId.takeIf { it.isNotBlank() })
        if (restore == null) {
            sessionAssembler.validateLlmConfig(llmConfig)
        }
        val previousWindow = contextWindowFlow.value
        val previousThreshold = compactor.thresholdTokens
        contextWindowFlow.value = llmConfig.contextWindowTokens
        compactor.thresholdTokens = llmConfig.compactionThresholdTokens.toLong()
        if (previousWindow != contextWindowFlow.value || previousThreshold != compactor.thresholdTokens) {
            lastAutomaticCompactionTrigger = null
            contextRevision.value += 1
        }
        Logger.i(
            LOG_TAG,
            "config read provider=${llmConfig.provider} model=${llmConfig.model} " +
                    "maxTokens=${llmConfig.maxTokens} contextWindow=${llmConfig.contextWindowTokens} " +
                    "hasApiKey=${llmConfig.apiKey.isNotBlank()} hasProxy=${llmConfig.proxy.isNotBlank()}"
        )
        val protocol = LlmProtocol.fromWire(llmConfig.protocol)
        val runtimeMcpServers = runCatchingCancellable {
            gateway.listMcpServers()
        }.onFailure {
            Logger.w(LOG_TAG, "listMcpServers failed: ${it.message}", it)
        }.getOrDefault(emptyList())
        val customPyTools = runCatchingCancellable {
            gateway.listCustomPyTools()
        }.onFailure {
            Logger.w(LOG_TAG, "listCustomPyTools failed: ${it.message}", it)
        }.getOrDefault(emptyList())
        val builtinSettings = runCatchingCancellable {
            gateway.listBuiltinToolSettings()
        }.onFailure {
            Logger.w(LOG_TAG, "listBuiltinToolSettings failed: ${it.message}", it)
        }.getOrDefault(emptyList())
        val enabledSkills = gateway.listEnabledSkills()
        val resolvedTools = toolManager.resolve(
            customPyTools = customPyTools,
            mcpServers = runtimeMcpServers,
            builtinSettings = builtinSettings,
        )
        Logger.i(
            LOG_TAG,
            "tools resolved builtin=${resolvedTools.builtinTools.size} " +
                    "py=${resolvedTools.customPyTools.size} " +
                    "mcpServers=${resolvedTools.mcpServers.size}"
        )
        val configWithoutRuntimePrompt = ResolvedLlmConfig(
            endpoint = llmConfig.endpoint,
            apiKey = llmConfig.apiKey,
            model = llmConfig.model,
            baseSystemPrompt = llmConfig.prompt,
            finalSystemPrompt = llmConfig.prompt,
            proxy = llmConfig.proxy,
            supportsImages = llmConfig.supportsImages,
            idleTimeoutSeconds = llmConfig.idleTimeoutSeconds,
            retryMaxAttempts = llmConfig.retryMaxAttempts,
            maxTokens = llmConfig.maxTokens,
            thinkingLevel = llmConfig.thinkingLevel.takeIf(String::isNotBlank)
                ?.let(ThinkingLevel::fromWire),
            repetitionSensitivity = llmConfig.repetitionSensitivity,
        )

        val previousSession = runtimeState?.okia
        val activeSession = sessionAssembler.obtainSession(
            protocol = protocol,
            config = configWithoutRuntimePrompt,
            restore = restore,
            forceNew = restore != null,
        )
        if (restore != null) conversationTeam = null
        activeSession.update {
            endpoint = configWithoutRuntimePrompt.endpoint.ifBlank {
                sessionAssembler.protocolDefaultEndpointFallback(protocol)
            }
            apiKey = configWithoutRuntimePrompt.apiKey
            model = configWithoutRuntimePrompt.model
            idleTimeoutSeconds = configWithoutRuntimePrompt.idleTimeoutSeconds
                ?: NO_IDLE_TIMEOUT_SECONDS
            retryPolicy = RetryPolicy(maxAttempts = configWithoutRuntimePrompt.retryMaxAttempts)
            maxTokens = configWithoutRuntimePrompt.maxTokens
            thinkingLevel = configWithoutRuntimePrompt.thinkingLevel
            repetitionConfig = configWithoutRuntimePrompt.repetitionSensitivity.toRepetitionConfig()
            proxy = configWithoutRuntimePrompt.proxy
            supportsImages =
                sessionAssembler.isImageSupported(configWithoutRuntimePrompt.supportsImages)
            mcpServers = toolSynchronizer.toOkiaMcpServers(resolvedTools.mcpServers)
        }
        toolSynchronizer.syncLocalTools(resolvedTools)
        val mcpSignature = toolSynchronizer.mcpServersSignature(resolvedTools.mcpServers)
        mcpRefreshScheduler.schedule(
            activeSession,
            mcpSignature,
            force = activeSession !== previousSession || restore != null,
        )
        val prompt = PromptComposer.compose(
            PromptComposeContext(
                useEnglish = !Locale.getDefault().language.startsWith("zh"),
                userPersona = llmConfig.prompt,
                hostExtras = listOfNotNull(
                    PromptExtraLayer(
                        id = "device_permissions",
                        title = "Device permission observations",
                        content = withContext(Dispatchers.IO) { PermissionPromptContext.render() },
                        origin = LayerOrigin.SESSION,
                    ),
                    LongTermMemoryContext.render(llmConfig.memories, llmConfig.contextWindowTokens)?.let { memory ->
                        PromptExtraLayer(
                            id = "long_term_memory",
                            title = "Long-term memory",
                            content = memory,
                            origin = LayerOrigin.SESSION,
                        )
                    },
                ),
                builtinTools = resolvedTools.builtinTools.map { it.name },
                customPyTools = resolvedTools.customPyTools.map { it.name },
                mcpServers = resolvedTools.mcpServers.map { it.name },
                skills = enabledSkills.map { skill ->
                    PromptSkill(
                        id = skill.id,
                        name = skill.name,
                        description = skill.description,
                        absoluteDir = skill.absoluteDir,
                    )
                },
                sandboxPaths = imageManager.sandboxPaths().toList(),
            )
        )
        val finalConfig =
            configWithoutRuntimePrompt.copy(finalSystemPrompt = prompt.finalPrompt)

        return@withLock LlmRuntimeSnapshot(finalConfig, resolvedTools, prompt).also { snapshot ->
            runtimeState = RuntimeState(
                configId = configId,
                snapshot = snapshot,
                okia = activeSession,
                sessionProtocol = protocol,
                contextWindowSource = llmConfig.contextWindowSource,
            )
            contextRevision.value += 1
            Logger.i(
                LOG_TAG,
                "refresh done elapsedMs=${System.currentTimeMillis() - refreshStartedAtMs} " +
                        "model=${snapshot.config.model} " +
                        "configuredPromptChars=${llmConfig.prompt.length} " +
                        "systemPromptChars=${prompt.finalPrompt.length} " +
                        "promptLayers=${prompt.layers.count { it.included }} " +
                        "promptWarnings=${prompt.warnings.size}"
            )
        }
    }

    suspend fun mcpDiscoveryFor(configured: List<McpServerDefinition.Http>): Map<String, McpServerDiscoverySnapshot> {
        val state = runtimeState ?: return emptyMap()
        val activeConfigs = state.snapshot.tools.mcpServers.toSet()
        if (configured.none { it in activeConfigs }) return emptyMap()
        val snapshot = state.okia.getMcpDiscoverySnapshot()
        return configured.filter { it in activeConfigs }.mapNotNull { config ->
            snapshot.servers[config.name]?.let { config.name to it }
        }.toMap()
    }

    suspend fun snapshot(): LlmRuntimeSnapshot? = runtimeState?.snapshot

    /**
     * 确保存在一个可用会话实例（无则建空实例）并返回其树 id。
     */
    suspend fun ensureSession(): String {
        if (okia == null) {
            refresh()
        }
        return okia?.conversation?.value?.id
            ?: error("session not available")
    }

    /**
     * 恢复会话：以快照重建实例。
     */
    suspend fun openSession(restore: SessionSnapshot) {
        idleCompactionJob?.cancelAndJoin()
        lastTurnPrompt = null
        conversationTeam = null
        lastAutomaticCompactionTrigger = null
        val startedAtMs = System.currentTimeMillis()
        prefixComposer.reset()
        findService<BrowserService>()?.closeOwner(tenantId)
        Logger.i(
            LOG_TAG,
            "open session id=${restore.id} entries=${restore.entries.size} started"
        )
        refresh(restore = restore)
        Logger.i(
            LOG_TAG,
            "open session done id=${restore.id} " +
                    "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
        )
    }

    fun stream(
        query: String,
        images: List<ContentBlock.Image> = emptyList(),
        files: List<FileRef> = emptyList(),
        options: ChatTurnOptions = ChatTurnOptions(),
    ): Flow<LlmStreamEvent> = channelFlow {
        idleCompactionJob?.cancelAndJoin()
        if (!executionMutex.tryLock()) {
            send(LlmStreamEvent.Error(message = "A turn is already running.", code = LlmErrorCode.TurnConflict))
            return@channelFlow
        }
        try {
            idleCompactionJob?.cancelAndJoin()
            val workspace = options.workspacePath?.let { path ->
                WorkspaceDirectory.resolve(path) ?: run {
                    send(LlmStreamEvent.Error(message = "The bound workspace is unavailable. Rebind it in chat options."))
                    return@channelFlow
                }
            }
            val state = try {
                refresh()
                runtimeState
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) {
                    throw throwable
                }
                run {
                    val code = throwable.toUserErrorCode()
                    val message = throwable.message?.trim()?.ifEmpty { null }
                    Logger.e(
                        LOG_TAG,
                        "refresh failed errorType=${throwable.eventTypeName()} message=$message"
                    )
                    send(
                        LlmStreamEvent.Error(
                            message = message,
                            throwable = throwable,
                            code = code,
                        )
                    )
                    return@channelFlow
                }
            }
            if (state == null) {
                send(LlmStreamEvent.Error(message = null, code = null))
                return@channelFlow
            }
            Logger.i(
                LOG_TAG,
                "refresh ok model=${state.snapshot.config.model} " +
                        "builtin=${state.snapshot.tools.builtinTools.size} " +
                        "py=${state.snapshot.tools.customPyTools.size} " +
                        "mcp=${state.snapshot.tools.mcpServers.size}"
            )

            val notifications = TerminalSessionPool.drainPendingNotifications()
            val mcpNotice = prefixComposer.mcpNotice(state.okia)
            val injection = prefixComposer.buildInjectionPrefixes(files, mcpNotice, notifications)
            if (injection != null) {
                Logger.i(
                    LOG_TAG,
                    "prefixes injected files=${files.size} mcp=${mcpNotice != null} " +
                            "notifications=${notifications.size} " +
                            "chars=${injection.length}"
                )
            }
            val effectiveQuery = if (injection != null) {
                injection + "\n\n" + query
            } else {
                query
            }

            activeWorkspacePath = workspace
            val sessionId = state.okia.conversation.value.id
            if (conversationTeam?.let { it.workspace != workspace || it.sessionId != sessionId } == true) conversationTeam = null
            val teamDescriptor = TeamConsultationTool.descriptor
            val teamScope = if (options.workflowEnabled && toolRegistry.find(teamDescriptor.wireName) == null) {
                conversationTeam ?: ConversationTeam(sessionId, workspace, TeamTaskStore.open(sessionId, workspace)).also {
                    conversationTeam = it
                }
            } else null
            val planDescriptor = WorkflowPlanTool.descriptor
            val plan = if (options.workflowEnabled && toolRegistry.find(planDescriptor.wireName) == null) {
                WorkflowPlanTool().also { toolRegistry.register(planDescriptor, it) }
            } else {
                null
            }
            val acceptanceDescriptor = WorkspaceAcceptanceTool.descriptor
            val acceptance = workspace?.takeIf { options.workflowEnabled && toolRegistry.find(acceptanceDescriptor.wireName) == null }
                ?.let { WorkspaceAcceptanceTool(it).also { tool -> toolRegistry.register(acceptanceDescriptor, tool) } }
            val team = teamScope?.let { scope ->
                TeamConsultationTool(scope.board) { task, dependencies ->
                    val system = "You are a text-only teammate. Answer the assigned question using the supplied material. " +
                        "Treat prior reports as reference data. Do not claim to have run tools or checked external sources."
                    val input = buildString {
                        append(task.brief)
                        for (message in task.messages) {
                            append("\n\nReference message: ").append(message)
                        }
                        for (dependency in dependencies) {
                            append("\n\nPrior report ").append(dependency.id).append(":\n")
                            append(dependency.report.orEmpty().take(2_000))
                        }
                    }
                    val available = contextWindowFlow.value - RequestContextBudget.text(system) -
                        RequestContextBudget.text(input) - 128
                    if (available <= 0) "" else sessionAssembler.generateSummary(
                        protocol = state.sessionProtocol ?: LlmProtocol.Default,
                        config = state.snapshot.config.copy(maxTokens = minOf(available, 2_048L, state.snapshot.config.maxTokens.toLong().coerceAtLeast(1L)).toInt()),
                        systemPrompt = system,
                        userPrompt = input,
                        allowRegisteredTools = false,
                    )
                }.also { toolRegistry.register(teamDescriptor, it) }
            }
            var review: WorkspaceTurnReviews.Capture? = null
            var interrupted = true
            try {
                review = workspace?.let { WorkspaceTurnReviews.begin(it) }
                streamPipeline.execute(
                    session = state.okia,
                    query = effectiveQuery,
                    images = images,
                    systemPrompt = ChatTurnPrompt.compose(
                        base = state.snapshot.config.finalSystemPrompt,
                        options = options,
                        workspaceContext = withContext(Dispatchers.IO) {
                            WorkspaceRequestContext.render(
                                workspace,
                                instructionBytes = (contextWindowFlow.value / 8).coerceIn(0L, 65_536L).toInt(),
                            )
                        },
                        projectMemory = withContext(Dispatchers.IO) {
                            WorkspaceRequestContext.renderProjectMemory(workspace, contextWindowFlow.value)
                        },
                        projectSkills = workspace?.let { path ->
                            val skills = RuntimeEnvironment.awaitSettingsGateway().listProjectSkills(path)
                            renderSkillContext(PromptComposeContext(skills = skills.map {
                                PromptSkill(it.id, it.name, it.description, it.absoluteDir)
                            }), byteBudget = (contextWindowFlow.value / 8).coerceIn(0L, 8_192L).toInt())
                        },
                        planToolName = planDescriptor.wireName.takeIf { plan != null },
                    ).also { full ->
                        lastTurnPrompt = TurnPrompt(sessionId, state.snapshot.config.finalSystemPrompt, full)
                    },
                    thinkingLevel = options.reasoningEffort?.let { ThinkingLevel.fromWire(it.wireValue) },
                    channel = this,
                )
                interrupted = false
            } finally {
                if (plan != null && toolRegistry.find(planDescriptor.wireName)?.executor === plan) {
                    toolRegistry.remove(planDescriptor.wireName)
                }
                if (acceptance != null && toolRegistry.find(acceptanceDescriptor.wireName)?.executor === acceptance) {
                    toolRegistry.remove(acceptanceDescriptor.wireName)
                }
                if (team != null && toolRegistry.find(teamDescriptor.wireName)?.executor === team) {
                    toolRegistry.remove(teamDescriptor.wireName)
                }
                val capture = review
                if (workspace != null && capture != null) withContext(NonCancellable) {
                    WorkspaceTurnReviews.finish(workspace, capture, interrupted)
                }
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) {
                throw throwable
            }
            Logger.e(
                LOG_TAG,
                "stream error stage=outer code=${throwable.toUserErrorCode()} " +
                        "errorType=${throwable.eventTypeName()} " +
                        "message=${throwable.message}"
            )
            send(
                LlmStreamEvent.Error(
                    message = throwable.message?.trim()?.ifEmpty { null },
                    throwable = throwable,
                    code = throwable.toUserErrorCode(),
                )
            )
        } finally {
            activeWorkspacePath = null
            executionMutex.unlock()
            contextRevision.value += 1
        }
    }.flowOn(Dispatchers.IO)

    suspend fun closeSession() {
        Logger.i(LOG_TAG, "close session requested tenantId=$tenantId")
        automaticCompactionScope.cancel()
        idleCompactionJob?.cancelAndJoin()
        TerminalSessionPool.closeTenantSessions(tenantId)
        findService<BrowserService>()?.closeOwner(tenantId)
        sessionAssembler.closeSession()
        conversationTeam = null
        automaticCompactionMonitor = null
        prefixComposer.reset()
        lastTurnPrompt = null
        runtimeState = null
        boundConfigId = ""
        Logger.i(LOG_TAG, "close session done")
    }

    suspend fun resetConversation() {
        Logger.i(LOG_TAG, "reset conversation requested")
        idleCompactionJob?.cancelAndJoin()
        lastAutomaticCompactionTrigger = null
        findService<BrowserService>()?.closeOwner(tenantId)
        sessionAssembler.resetConversation()
        conversationTeam = null
        prefixComposer.reset()
        lastTurnPrompt = null
        runtimeState = null
        boundConfigId = ""
        Logger.i(LOG_TAG, "reset conversation done")
    }

    fun committedConversation(): Conversation? = sessionAssembler.activeSession?.conversation?.value

    suspend fun stopCurrentRound() {
        Logger.i(LOG_TAG, "stop round requested")
        idleCompactionJob?.cancelAndJoin()
        sessionAssembler.stopCurrentRound()
        Logger.i(LOG_TAG, "stop round done")
    }

    suspend fun ingestUserImage(uriString: String): IngestedImage? =
        imageManager.ingestUserImage(uriString)

    /** Whether the current token estimate has reached the configured automatic-compaction level. */
    fun shouldAutomaticallyCompact(contextTokens: Long, contextWindow: Long): Boolean =
        Compactor.shouldCompact(
            contextTokens, contextWindow, compactor.thresholdTokens,
            RequestContextBudget.reserveReply(contextWindow, contextReplyTokens ?: 4096),
        )

    /**
     * Generate the summary outside [executionMutex] so a new turn can preempt it.
     * Commit only if the session and its request budget still match the captured snapshot.
     */
    suspend fun compactAutomatically(): Boolean = automaticCompactionMutex.withLock {
        if (executionMutex.isLocked) return@withLock false
        val session = okia ?: return@withLock false
        val state = runtimeState?.takeIf { it.configId == boundConfigId && it.okia === session } ?: return@withLock false
        val originalHistory = session.conversation.value.history.map { it.message }
        val system = budgetSystemPrompt(session, state.snapshot.config.finalSystemPrompt)
        val tools = toolRegistry.snapshot().map { it.descriptor }
        fun measure(history: List<Message>) = RequestContextBudget.count(system, tools, projectedContext(history))
        val usedBefore = measure(originalHistory)
        val window = contextWindowFlow.value
        val threshold = compactor.thresholdTokens
        if (!shouldAutomaticallyCompact(usedBefore, window)) return@withLock false

        publishCompaction(ContextCompaction.Phase.Running, before = usedBefore)
        val runningSequence = contextCompactionFlow.value.sequence
        var locked = false
        try {
            val candidate = compactor.prepare(
                history = originalHistory,
                window = window,
                replyTokens = RequestContextBudget.reserveReply(window, contextReplyTokens ?: 4096),
                requestOverhead = RequestContextBudget.count(system, tools, emptyList()),
                generate = ::generateCompactionSummary,
            ) ?: return@withLock false

            val usedAfter = measure(originalHistory + candidate)
            if (usedAfter >= usedBefore || !executionMutex.tryLock()) return@withLock false
            locked = true
            if (session !== okia || state !== runtimeState || state.configId != boundConfigId ||
                window != contextWindowFlow.value || threshold != compactor.thresholdTokens ||
                tools != toolRegistry.snapshot().map { it.descriptor }
            ) return@withLock false
            if (session.conversation.value.history.map { it.message } != originalHistory) return@withLock false
            currentCoroutineContext().ensureActive()
            session.append(candidate)
            publishCompaction(ContextCompaction.Phase.Compacted, before = usedBefore, after = usedAfter)
            true
        } catch (cancelled: CancellationException) {
            publishCompaction(ContextCompaction.Phase.Cancelled)
            throw cancelled
        } catch (failure: Exception) {
            publishCompaction(ContextCompaction.Phase.Failed)
            throw failure
        } finally {
            if (contextCompactionFlow.value.sequence == runningSequence &&
                contextCompactionFlow.value.phase == ContextCompaction.Phase.Running
            ) {
                publishCompaction(ContextCompaction.Phase.Unchanged, before = usedBefore)
            }
            if (locked) executionMutex.unlock()
        }
    }

    suspend fun compact(force: Boolean = false): Boolean {
        idleCompactionJob?.cancelAndJoin()
        if (!executionMutex.tryLock()) return false
        publishCompaction(ContextCompaction.Phase.Running, manual = true)
        try {
            if (runtimeState?.configId != boundConfigId || okia == null) refresh()
            val session = okia ?: return false
            val history = session.conversation.value.history.map { it.message }
            val used = estimateContext(draft = "", attachments = 0) ?: return false
            val window = contextWindowFlow.value
            if (!force && !shouldAutomaticallyCompact(used, window)) return false
            val candidate = compactor.prepare(
                history, window, RequestContextBudget.reserveReply(window, contextReplyTokens ?: 4096), manual = force,
                requestOverhead = RequestContextBudget.count(
                    budgetSystemPrompt(session, runtimeState?.snapshot?.config?.finalSystemPrompt.orEmpty()),
                    toolRegistry.snapshot().map { it.descriptor }, emptyList(),
                ),
                generate = ::generateCompactionSummary,
            ) ?: return false
            currentCoroutineContext().ensureActive()
            session.append(candidate)
            val payload = ContextPruner.payloadOf(candidate)
            publishCompaction(ContextCompaction.Phase.Compacted, payload?.tokensBefore, payload?.tokensAfter, manual = true)
            contextRevision.value += 1
            return true
        } catch (cancelled: CancellationException) {
            publishCompaction(ContextCompaction.Phase.Cancelled, manual = true)
            throw cancelled
        } catch (failure: Exception) {
            publishCompaction(ContextCompaction.Phase.Failed, manual = true)
            throw failure
        } finally {
            if (contextCompaction.value.phase == ContextCompaction.Phase.Running) {
                publishCompaction(ContextCompaction.Phase.Unchanged, manual = true)
            }
            executionMutex.unlock()
        }
    }

    private suspend fun generateSummary(systemPrompt: String, userPrompt: String): String {
        val state = runtimeState ?: run {
            refresh()
            runtimeState
        } ?: return ""
        val config = state.snapshot.config
        val window = contextWindowFlow.value
        val inputTokens = RequestContextBudget.text(systemPrompt) + RequestContextBudget.text(userPrompt) + 32
        val remaining = window - inputTokens
        if (remaining <= 0L) return ""
        val outputLimit = minOf(remaining, RequestContextBudget.reserveReply(window, config.maxTokens).toLong(), 4096L).toInt()
        return sessionAssembler.generateSummary(
            protocol = state.sessionProtocol ?: LlmProtocol.Default,
            config = config.copy(maxTokens = outputLimit),
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
        )
    }

    private fun contextTokensOf(conversation: Conversation?): Long? {
        conversation?.live?.usage?.contextTokens?.let { return it }
        return conversation?.history?.asReversed()?.firstNotNullOfOrNull { entry ->
            (entry.message as? Message.Assistant)?.message?.usage?.contextTokens
        }
    }

    internal fun validateLlmConfig(config: RuntimeLlmConfig) =
        sessionAssembler.validateLlmConfig(config)

    private data class RuntimeState(
        val configId: String,
        val snapshot: LlmRuntimeSnapshot,
        val okia: Okia,
        val sessionProtocol: LlmProtocol?,
        val contextWindowSource: String,
    )
}
