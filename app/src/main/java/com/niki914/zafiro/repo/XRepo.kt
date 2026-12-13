package com.niki914.zafiro.repo

import android.content.Context
import com.niki914.logging.Logger
import com.niki914.store.StoreDescriptorRegistry
import com.niki914.xposed.api.util.ContextProvider
import com.niki914.zafiro.api.model.ChatReasoningEffort
import com.niki914.zafiro.api.model.ChatTurnOptions
import com.niki914.zafiro.app.R
import com.niki914.zafiro.chat.agentic.ToolExecutionPreflight
import com.niki914.zafiro.settings.model.RepetitionSensitivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import com.niki914.zafiro.settings.model.RuntimeAgentMemoryMode as AgentMemoryMode
import com.niki914.zafiro.settings.model.RuntimeAgentProfile as AgentProfile
import com.niki914.zafiro.settings.model.RuntimeCustomPyTool as CustomPyTool

object XRepo {
    private const val LOG_TAG = "niki914_zafiro_XRepo"

    val mcp: McpApi = McpApi(this)
    val textActions: TextActionApi = TextActionApi(this)
    val mcpService: McpServiceApi = McpServiceApi(this)
    val customPyTools: CustomPyToolApi = CustomPyToolApi(this)
    val builtinTools: BuiltinToolApi = BuiltinToolApi(this)
    val memory: MemoryApi = MemoryApi(this)
    val web: WebSettingsApi = WebSettingsApi()
    val executionRules: ExecutionRulesApi = ExecutionRulesApi(this)
    val takeoverRules: TakeoverRulesApi = TakeoverRulesApi(this)
    val agents: AgentApi = AgentApi(this)
    val skills: SkillApi = SkillApi(this)
    val storage: StorageApi = StorageApi(this)
    val llmConfigs = LlmConfigsApi(this)
    val cloudFacts = CloudFactsApi(this)

    private val writeMutex = Mutex()
    private var appContext: Context? = null
    private var installedStoreForTest = false
    internal var store: DomainSettingsStore = XIpcDomainSettingsStore(null)
        private set

    internal fun init(
        context: Context,
        store: DomainSettingsStore = XIpcDomainSettingsStore(null)
    ) {
        if (appContext == null) {
            appContext = context.applicationContext ?: context
            if (!installedStoreForTest) {
                this.store = store
            }
        }
    }

    internal fun installStoreForTest(store: DomainSettingsStore) {
        this.store = store
        installedStoreForTest = true
    }

    internal fun resetForTest() {
        appContext = null
        store = XIpcDomainSettingsStore(null)
        installedStoreForTest = false
        // 响应式 flow 是进程内单例状态：重置回声明默认值，测试互不污染。
        pinnedConversationsField.flow.value = emptyList()
        keepScreenOnField.flow.value = true
        alwaysShowMessageActionsField.flow.value = true
        alwaysShowDetailedToolOutputField.flow.value = false
        voiceAssistantIsolatedSessionField.flow.value = true
        floatingBallEnabledField.flow.value = false
        residentNotificationEnabledField.flow.value = false
        turnNotificationEnabledField.flow.value = false
        floatingBallAutoExpandField.flow.value = true
        mcpService.resetForTest()
        llmConfigs.resetForTest()
    }

    internal suspend fun context(): Context {
        appContext?.let { return it }
        val context = ContextProvider.await()
        init(context)
        return appContext ?: context
    }

    internal suspend fun ensureLongTermMemory() {
        val context = context()
        writeMutex.withLock { migrateLongTermMemoryLocked(context) }
    }

    private suspend fun migrateLongTermMemoryLocked(context: Context) {
        if (store.readJson(context, StoreDescriptorRegistry.LONG_TERM_MEMORY_ID) != "{}") return
        val legacy = store.readJson(context, StoreDescriptorRegistry.AGENT_MAIN_MEMORY_ID)
        writeJsonLocked(context, StoreDescriptorRegistry.LONG_TERM_MEMORY_ID,
            MemorySettingsCodec.encodeMemories(MemorySettingsCodec.parseMemories(legacy), System.currentTimeMillis()))
        writeJsonLocked(context, StoreDescriptorRegistry.AGENT_MAIN_MEMORY_ID, "{}")
    }

    internal suspend fun readJson(storeId: String): String {
        val startedAtMs = System.currentTimeMillis()
        val json = store.readJson(context(), storeId)
        Logger.d(
            LOG_TAG,
            "readJson storeId=$storeId jsonLength=${json.length} " +
                    "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
        )
        return json
    }

    internal suspend fun writeJson(storeId: String, json: String): Boolean {
        val startedAtMs = System.currentTimeMillis()
        val result = writeMutex.withLock {
            writeJsonLocked(context(), storeId, json)
        }
        Logger.i(
            LOG_TAG,
            "writeJson storeId=$storeId result=$result jsonLength=${json.length} " +
                    "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
        )
        return result
    }

    internal suspend fun updateJson(storeId: String, transform: (String) -> String): Boolean {
        val startedAtMs = System.currentTimeMillis()
        val result = writeMutex.withLock {
            val context = context()
            val latest = store.readJson(context, storeId)
            writeJsonLocked(context, storeId, transform(latest))
        }
        Logger.d(
            LOG_TAG,
            "updateJson storeId=$storeId result=$result " +
                    "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
        )
        return result
    }

    internal suspend fun updateJsonOrFalse(
        storeId: String,
        transform: (String) -> String?
    ): Boolean {
        val startedAtMs = System.currentTimeMillis()
        val result = writeMutex.withLock {
            val context = context()
            val latest = store.readJson(context, storeId)
            val updated = transform(latest) ?: return@withLock false
            writeJsonLocked(context, storeId, updated)
        }
        Logger.d(
            LOG_TAG,
            "updateJsonOrFalse storeId=$storeId result=$result " +
                    "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
        )
        return result
    }

    private suspend fun writeJsonLocked(context: Context, storeId: String, json: String): Boolean {
        check(store.writeJsonFromOwner(context, storeId, json)) {
            "Failed to write settings store: $storeId"
        }
        return true
    }

    suspend fun tryPutDefaultSettings(): Boolean {
        val startedAtMs = System.currentTimeMillis()
        val result = writeMutex.withLock {
            val context = context()
            val appState = AppStateSettingsCodec.parse(
                store.readJson(
                    context,
                    StoreDescriptorRegistry.APP_STATE_ID
                )
            )
            if (appState.onboardingCompleted) {
                return@withLock false
            }
            writeJsonLocked(
                context,
                StoreDescriptorRegistry.LLM_CONFIGS_ID,
                LlmConfigsSettingsCodec.encode(
                    LlmConfigsDocument(
                        prompt = LocalSettingsDefaults.DEFAULT_SYSTEM_PROMPT.trimIndent(),
                    )
                ),
            )
            if (store.readJson(context, StoreDescriptorRegistry.LONG_TERM_MEMORY_ID) == "{}") {
                val legacy = store.readJson(context, StoreDescriptorRegistry.AGENT_MAIN_MEMORY_ID)
                val entries = MemorySettingsCodec.parseMemories(legacy)
                writeJsonLocked(context, StoreDescriptorRegistry.LONG_TERM_MEMORY_ID,
                    MemorySettingsCodec.encodeMemories(entries.ifEmpty { LocalSettingsDefaults.defaultMemories(context) }, System.currentTimeMillis()))
                writeJsonLocked(context, StoreDescriptorRegistry.AGENT_MAIN_MEMORY_ID, "{}")
            }
            writeJsonLocked(
                context,
                StoreDescriptorRegistry.AGENT_REGISTRY_ID,
                AgentSettingsCodec.encodeRegistry(listOf(defaultMainAgentProfile(System.currentTimeMillis()))),
            )
            writeJsonLocked(
                context,
                StoreDescriptorRegistry.TOOLS_PY_ID,
                ToolSettingsCodec.encodeCustomPyTools(seedPyToolDefaults(context)),
            )
            writeJsonLocked(
                context,
                StoreDescriptorRegistry.RULES_EXECUTION_ID,
                RuleSettingsCodec.encodeExecutionRules(LocalSettingsDefaults.defaultExecutionRules),
            )
            true
        }
        Logger.i(
            LOG_TAG,
            "tryPutDefaultSettings result=$result " +
                    "reason=${if (result) "initialized" else "alreadyOnboarded"} " +
                    "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
        )
        return result
    }

    /**
     * 启动时补齐缺失的 seed py tools（按 name 判缺）。
     *
     * 只追加用户列表里没有的工具，不覆盖用户对同名工具的修改；
     * 用户已删除的 seed 会被复活（tools 无删除墓碑，无法区分"未装过"与"删过"）。
     */
    suspend fun seedPyTools() {
        val context = context()
        updateJsonOrFalse(StoreDescriptorRegistry.TOOLS_PY_ID) { json ->
            val existing = ToolSettingsCodec.parseCustomPyTools(json)
            val existingNames = existing.map { it.name }.toSet()
            val missing = seedPyToolDefaults(context).filter { it.name !in existingNames }
            if (missing.isEmpty()) {
                null
            } else {
                ToolSettingsCodec.encodeCustomPyTools(existing + missing)
            }
        }
    }

    // ---- app-state 单字段读写底座：新增设置只加一行字段声明，读写走通用函数 ----
    // 全文档 read-modify-write（writeMutex 内串行，无 lost-update）；耗时日志由
    // readJson/updateJson 中心层统一打，逐 setter 不再重复。

    /** 普通字段：读盘直取，写盘走通用 read-modify-write。 */
    private class PlainAppStateField<T>(
        private val select: AppStateSettings.() -> T,
        private val update: AppStateSettings.(T) -> AppStateSettings,
        private val normalize: (T) -> T = { it },
    ) {
        suspend fun get(): T = XRepo.readAppStateField(select)

        suspend fun set(value: T) = XRepo.writeAppStateField(normalize(value), update)
    }

    /**
     * 响应式字段：附带进程内热更新 flow。构造时向 hydrateSteps 自注册，
     * hydrateSettings 只需遍历执行，新增响应式设置无需手动登记。
     * 语义与旧手写版一致：读时回填 flow，写时先同步 flow 再落盘。
     */
    private class ReactiveAppStateField<T>(
        default: T,
        private val select: AppStateSettings.() -> T,
        private val update: AppStateSettings.(T) -> AppStateSettings,
    ) {
        val flow = MutableStateFlow(default)

        init {
            XRepo.hydrateSteps.add { flow.value = XRepo.readAppStateField(select) }
        }

        suspend fun get(): T = XRepo.readAppStateField(select).also { flow.value = it }

        suspend fun set(value: T) {
            flow.value = value
            XRepo.writeAppStateField(value, update)
        }
    }

    private suspend fun <T> readAppStateField(select: AppStateSettings.() -> T): T {
        return AppStateSettingsCodec.parse(readJson(StoreDescriptorRegistry.APP_STATE_ID)).select()
    }

    private suspend fun <T> writeAppStateField(
        value: T,
        update: AppStateSettings.(T) -> AppStateSettings,
    ) {
        updateJson(StoreDescriptorRegistry.APP_STATE_ID) { json ->
            AppStateSettingsCodec.encode(AppStateSettingsCodec.parse(json).update(value))
        }
    }

    private val hydrateSteps = mutableListOf<suspend () -> Unit>()

    private val onboardingCompletedField = PlainAppStateField(
        select = { onboardingCompleted },
        update = { copy(onboardingCompleted = it) },
    )
    private val lastOpenedConversationIdField = PlainAppStateField(
        select = { lastOpenedConversationId },
        update = { copy(lastOpenedConversationId = it) },
        normalize = { it.trim() },
    )
    private val languageTagField = PlainAppStateField(
        select = { languageTag },
        update = { copy(languageTag = it) },
        normalize = { it.trim() },
    )
    private val loadLastConversationOnStartupField = PlainAppStateField(
        select = { loadLastConversationOnStartup },
        update = { copy(loadLastConversationOnStartup = it) },
    )
    private val llmIdleTimeoutSecondsField = PlainAppStateField(
        select = { llmIdleTimeoutSeconds },
        update = { copy(llmIdleTimeoutSeconds = it) },
    )
    private val llmRetryMaxAttemptsField = PlainAppStateField(
        select = { llmRetryMaxAttempts },
        update = { copy(llmRetryMaxAttempts = it) },
    )
    private val repetitionSensitivityField = PlainAppStateField(
        select = { repetitionSensitivity },
        update = { copy(repetitionSensitivity = it) },
    )
    private val contextCompactionThresholdTokensField = PlainAppStateField(
        select = { contextCompactionThresholdTokens },
        update = { copy(contextCompactionThresholdTokens = it) },
    )
    private val lastNotifiedUpdateVersionField = PlainAppStateField(
        select = { lastNotifiedUpdateVersion },
        update = { copy(lastNotifiedUpdateVersion = it) },
    )
    private val draftTextField = PlainAppStateField(
        select = { draftText },
        update = { copy(draftText = it) },
    )

    suspend fun onboardingCompleted(): Boolean = onboardingCompletedField.get()

    suspend fun setOnboardingCompleted(value: Boolean) = onboardingCompletedField.set(value)

    suspend fun lastOpenedConversationId(): String = lastOpenedConversationIdField.get()

    suspend fun setLastOpenedConversationId(value: String) =
        lastOpenedConversationIdField.set(value)

    suspend fun languageTag(): String = languageTagField.get()

    suspend fun setLanguageTag(tag: String) = languageTagField.set(tag)

    suspend fun loadLastConversationOnStartup(): Boolean = loadLastConversationOnStartupField.get()

    suspend fun llmIdleTimeoutSeconds(): Long = llmIdleTimeoutSecondsField.get()

    suspend fun setLlmIdleTimeoutSeconds(value: Long) = llmIdleTimeoutSecondsField.set(value)

    suspend fun llmRetryMaxAttempts(): Int = llmRetryMaxAttemptsField.get()

    suspend fun setLlmRetryMaxAttempts(value: Int) = llmRetryMaxAttemptsField.set(value)

    suspend fun repetitionSensitivity(): RepetitionSensitivity =
        RepetitionSensitivity.fromWire(repetitionSensitivityField.get())

    suspend fun setRepetitionSensitivity(value: RepetitionSensitivity) =
        repetitionSensitivityField.set(value.wireValue)

    suspend fun contextCompactionThresholdTokens(): Int =
        contextCompactionThresholdTokensField.get()

    suspend fun setContextCompactionThresholdTokens(value: Int) =
        contextCompactionThresholdTokensField.set(value)

    suspend fun lastNotifiedUpdateVersion(): String = lastNotifiedUpdateVersionField.get()

    suspend fun setLastNotifiedUpdateVersion(version: String) =
        lastNotifiedUpdateVersionField.set(version)

    suspend fun setLoadLastConversationOnStartup(value: Boolean) =
        loadLastConversationOnStartupField.set(value)

    /** 全局输入框草稿文本（跨会话/新建会话保持，冷启动自动恢复）。 */
    suspend fun draftText(): String = draftTextField.get()

    suspend fun setDraftText(text: String) = draftTextField.set(text)

    private val chatTurnOptionsField = PlainAppStateField(
        select = {
            ChatTurnOptions(
                workflowEnabled = chatWorkflowEnabled,
                reasoningGuideEnabled = chatReasoningGuideEnabled,
                reasoningEffort = ChatReasoningEffort.fromWire(chatReasoningEffort),
            )
        },
        update = {
            copy(
                chatWorkflowEnabled = it.workflowEnabled,
                chatReasoningGuideEnabled = it.reasoningGuideEnabled,
                chatReasoningEffort = it.reasoningEffort?.wireValue.orEmpty(),
            )
        },
    )

    internal suspend fun chatTurnOptions() = chatTurnOptionsField.get()

    internal suspend fun setChatTurnOptions(options: ChatTurnOptions) =
        chatTurnOptionsField.set(options)

    internal suspend fun chatWorkspace(key: String): String? = readAppStateField { chatWorkspaces[key] }

    internal suspend fun setChatWorkspace(key: String, path: String?) =
        writeAppStateField(path) {
            copy(chatWorkspaces = if (it == null) chatWorkspaces - key else chatWorkspaces + (key to it))
        }

    internal suspend fun assignDraftWorkspace(key: String, path: String) =
        writeAppStateField(path) { copy(chatWorkspaces = chatWorkspaces - "" + (key to it)) }

    /** Keep Alive 设置的进程内热更新通道：读时回填初值，写时同步。 */
    private val keepScreenOnField = ReactiveAppStateField(
        default = true,
        select = { keepScreenOn },
        update = { copy(keepScreenOn = it) },
    )
    val keepScreenOnSetting: MutableStateFlow<Boolean> get() = keepScreenOnField.flow

    suspend fun keepScreenOn(): Boolean = keepScreenOnField.get()

    suspend fun setKeepScreenOn(value: Boolean) = keepScreenOnField.set(value)

    /** 消息操作行常显开关的进程内热更新通道：读时回填初值，写时同步。 */
    private val alwaysShowMessageActionsField = ReactiveAppStateField(
        default = true,
        select = { alwaysShowMessageActions },
        update = { copy(alwaysShowMessageActions = it) },
    )
    val alwaysShowMessageActionsSetting: MutableStateFlow<Boolean>
        get() = alwaysShowMessageActionsField.flow

    suspend fun alwaysShowMessageActions(): Boolean = alwaysShowMessageActionsField.get()

    suspend fun setAlwaysShowMessageActions(value: Boolean) =
        alwaysShowMessageActionsField.set(value)

    /** 总是展示工具详细输出开关的进程内热更新通道：默认关闭（精简模式）。 */
    private val alwaysShowDetailedToolOutputField = ReactiveAppStateField(
        default = false,
        select = { alwaysShowDetailedToolOutput },
        update = { copy(alwaysShowDetailedToolOutput = it) },
    )
    val alwaysShowDetailedToolOutputSetting: MutableStateFlow<Boolean>
        get() = alwaysShowDetailedToolOutputField.flow

    suspend fun alwaysShowDetailedToolOutput(): Boolean = alwaysShowDetailedToolOutputField.get()

    suspend fun setAlwaysShowDetailedToolOutput(value: Boolean) =
        alwaysShowDetailedToolOutputField.set(value)

    /** 语音助手独享会话开关的进程内热更新通道：读时回填初值，写时同步。默认开启。 */
    private val voiceAssistantIsolatedSessionField = ReactiveAppStateField(
        default = true,
        select = { voiceAssistantIsolatedSession },
        update = { copy(voiceAssistantIsolatedSession = it) },
    )
    val voiceAssistantIsolatedSessionSetting: MutableStateFlow<Boolean>
        get() = voiceAssistantIsolatedSessionField.flow

    suspend fun voiceAssistantIsolatedSession(): Boolean = voiceAssistantIsolatedSessionField.get()

    suspend fun setVoiceAssistantIsolatedSession(value: Boolean) =
        voiceAssistantIsolatedSessionField.set(value)

    /** 悬浮球开关的进程内热更新通道：读时回填初值，写时同步。 */
    private val floatingBallEnabledField = ReactiveAppStateField(
        default = false,
        select = { floatingBallEnabled },
        update = { copy(floatingBallEnabled = it) },
    )
    val floatingBallEnabledSetting: MutableStateFlow<Boolean>
        get() = floatingBallEnabledField.flow

    suspend fun floatingBallEnabled(): Boolean = floatingBallEnabledField.get()

    suspend fun setFloatingBallEnabled(value: Boolean) = floatingBallEnabledField.set(value)

    /** 常驻通知栏开关的进程内热更新通道 */
    private val residentNotificationEnabledField = ReactiveAppStateField(
        default = false,
        select = { residentNotificationEnabled },
        update = { copy(residentNotificationEnabled = it) },
    )
    val residentNotificationEnabledSetting: MutableStateFlow<Boolean>
        get() = residentNotificationEnabledField.flow

    suspend fun residentNotificationEnabled(): Boolean = residentNotificationEnabledField.get()

    suspend fun setResidentNotificationEnabled(value: Boolean) =
        residentNotificationEnabledField.set(value)

    /** 回合事件通知开关的进程内热更新通道 */
    private val turnNotificationEnabledField = ReactiveAppStateField(
        default = false,
        select = { turnNotificationEnabled },
        update = { copy(turnNotificationEnabled = it) },
    )
    val turnNotificationEnabledSetting: MutableStateFlow<Boolean>
        get() = turnNotificationEnabledField.flow

    suspend fun turnNotificationEnabled(): Boolean = turnNotificationEnabledField.get()

    suspend fun setTurnNotificationEnabled(value: Boolean) =
        turnNotificationEnabledField.set(value)

    /** 悬浮球自动展开开关的进程内热更新通道（app 以外的消费方经 XSettings 读）。 */
    private val floatingBallAutoExpandField = ReactiveAppStateField(
        default = true,
        select = { floatingBallAutoExpand },
        update = { copy(floatingBallAutoExpand = it) },
    )
    val floatingBallAutoExpandSetting: MutableStateFlow<Boolean>
        get() = floatingBallAutoExpandField.flow

    suspend fun floatingBallAutoExpand(): Boolean = floatingBallAutoExpandField.get()

    suspend fun setFloatingBallAutoExpand(value: Boolean) =
        floatingBallAutoExpandField.set(value)

    private val reduceMotionField = ReactiveAppStateField(
        default = false,
        select = { reduceMotion },
        update = { copy(reduceMotion = it) },
    )
    val reduceMotionSetting: StateFlow<Boolean> get() = reduceMotionField.flow

    suspend fun setReduceMotion(value: Boolean) = reduceMotionField.set(value)

    private val interfaceHapticsField = ReactiveAppStateField(
        default = true,
        select = { interfaceHapticsEnabled },
        update = { copy(interfaceHapticsEnabled = it) },
    )
    val interfaceHapticsSetting: StateFlow<Boolean> get() = interfaceHapticsField.flow

    suspend fun setInterfaceHapticsEnabled(value: Boolean) = interfaceHapticsField.set(value)

    /** Markdown 排版缩放比例的进程内热更新通道：基准 1.0f。 */
    private val markdownScaleField = ReactiveAppStateField(
        default = 1.0f,
        select = { markdownScale },
        update = { copy(markdownScale = it) },
    )
    val markdownScaleSetting: MutableStateFlow<Float>
        get() = markdownScaleField.flow

    suspend fun markdownScale(): Float = markdownScaleField.get()

    suspend fun setMarkdownScale(value: Float) = markdownScaleField.set(value)

    /** 毛玻璃液态效果总开关的进程内热更新通道。 */
    private val liquidGlassEnabledField = ReactiveAppStateField(
        default = true,
        select = { liquidGlassEnabled },
        update = { copy(liquidGlassEnabled = it) },
    )
    val liquidGlassEnabledSetting: MutableStateFlow<Boolean>
        get() = liquidGlassEnabledField.flow

    suspend fun liquidGlassEnabled(): Boolean = liquidGlassEnabledField.get()

    suspend fun setLiquidGlassEnabled(value: Boolean) = liquidGlassEnabledField.set(value)

    /** 毛玻璃模糊半径（dp，0..48）的进程内热更新通道。 */
    private val liquidGlassBlurDpField = ReactiveAppStateField(
        default = 24f,
        select = { liquidGlassBlurDp },
        update = { copy(liquidGlassBlurDp = it) },
    )
    val liquidGlassBlurDpSetting: MutableStateFlow<Float>
        get() = liquidGlassBlurDpField.flow

    suspend fun liquidGlassBlurDp(): Float = liquidGlassBlurDpField.get()

    suspend fun setLiquidGlassBlurDp(value: Float) =
        liquidGlassBlurDpField.set(value.coerceIn(0f, 48f))

    /** 毛玻璃底色不透明度（0.2..0.95）的进程内热更新通道。 */
    private val liquidGlassOpacityField = ReactiveAppStateField(
        default = 0.72f,
        select = { liquidGlassOpacity },
        update = { copy(liquidGlassOpacity = it) },
    )
    val liquidGlassOpacitySetting: MutableStateFlow<Float>
        get() = liquidGlassOpacityField.flow

    suspend fun liquidGlassOpacity(): Float = liquidGlassOpacityField.get()

    suspend fun setLiquidGlassOpacity(value: Float) =
        liquidGlassOpacityField.set(value.coerceIn(0.2f, 0.95f))

    /** 大字报排版开关的进程内热更新通道。 */
    private val posterTypographyEnabledField = ReactiveAppStateField(
        default = false,
        select = { posterTypographyEnabled },
        update = { copy(posterTypographyEnabled = it) },
    )
    val posterTypographyEnabledSetting: MutableStateFlow<Boolean>
        get() = posterTypographyEnabledField.flow

    suspend fun posterTypographyEnabled(): Boolean = posterTypographyEnabledField.get()

    suspend fun setPosterTypographyEnabled(value: Boolean) =
        posterTypographyEnabledField.set(value)

    /** 聊天消息样式开关的进程内热更新通道。 */
    private val chatMessageStyleEnabledField = ReactiveAppStateField(
        default = true,
        select = { chatMessageStyleEnabled },
        update = { copy(chatMessageStyleEnabled = it) },
    )
    val chatMessageStyleEnabledSetting: MutableStateFlow<Boolean>
        get() = chatMessageStyleEnabledField.flow

    suspend fun chatMessageStyleEnabled(): Boolean = chatMessageStyleEnabledField.get()

    suspend fun setChatMessageStyleEnabled(value: Boolean) =
        chatMessageStyleEnabledField.set(value)

    /** 对方（助手）显示昵称；空串 = 默认名。 */
    private val agentDisplayNameField = ReactiveAppStateField(
        default = "",
        select = { agentDisplayName },
        update = { copy(agentDisplayName = it) },
    )
    val agentDisplayNameSetting: MutableStateFlow<String>
        get() = agentDisplayNameField.flow

    suspend fun agentDisplayName(): String = agentDisplayNameField.get()

    suspend fun setAgentDisplayName(value: String) = agentDisplayNameField.set(value.trim())

    /** 对方头像 emoji；空串 = 回退首字母。 */
    private val agentAvatarEmojiField = ReactiveAppStateField(
        default = "",
        select = { agentAvatarEmoji },
        update = { copy(agentAvatarEmoji = it) },
    )
    val agentAvatarEmojiSetting: MutableStateFlow<String>
        get() = agentAvatarEmojiField.flow

    suspend fun agentAvatarEmoji(): String = agentAvatarEmojiField.get()

    suspend fun setAgentAvatarEmoji(value: String) = agentAvatarEmojiField.set(value.trim())

    /** 对方头像图片绝对路径；空串 = 无图片。 */
    private val agentAvatarPathField = ReactiveAppStateField(
        default = "",
        select = { agentAvatarPath },
        update = { copy(agentAvatarPath = it) },
    )
    val agentAvatarPathSetting: MutableStateFlow<String>
        get() = agentAvatarPathField.flow

    suspend fun agentAvatarPath(): String = agentAvatarPathField.get()

    suspend fun setAgentAvatarPath(value: String) = agentAvatarPathField.set(value.trim())

    /**
     * 回填型设置 flow 的统一冷启动回填：flow 初值是猜的默认值，必须有人调一次
     * 读盘才能对齐真值。MainActivity.onCreate 同步调用。
     * 响应式字段构造时已自注册到 hydrateSteps，新增无需手动登记。
     */
    suspend fun hydrateSettings() {
        hydrateSteps.forEach { it() }
    }

    private val themeModeField = PlainAppStateField(
        select = { themeMode },
        update = { copy(themeMode = it) },
    )

    suspend fun themeMode(): String = themeModeField.get()

    suspend fun setThemeMode(mode: String) = themeModeField.set(mode)

    private val pinnedConversationsField = ReactiveAppStateField(
        default = emptyList<PinnedConversation>(),
        select = { pinnedConversations },
        update = { copy(pinnedConversations = it) },
    )

    internal val pinnedConversationUpdates: StateFlow<List<PinnedConversation>> get() = pinnedConversationsField.flow

    internal suspend fun pinnedConversations(): List<PinnedConversation> =
        pinnedConversationsField.get()

    /**
     * 置顶/取消置顶一条会话。整个文档 read-modify-write 在 writeMutex 内串行，
     * 同会话重复置顶只保留最新时刻。
     */
    internal suspend fun setConversationPinned(
        conversationId: String,
        pinned: Boolean,
        now: Long = System.currentTimeMillis(),
    ) {
        val id = conversationId.trim()
        if (id.isEmpty()) return
        writeMutex.withLock {
            val context = context()
            val storeId = StoreDescriptorRegistry.APP_STATE_ID
            val state = AppStateSettingsCodec.parse(store.readJson(context, storeId))
            val remaining = state.pinnedConversations.filterNot { it.id == id }
            val updated = if (pinned) remaining + PinnedConversation(id, now) else remaining
            if (updated != state.pinnedConversations) {
                val json = AppStateSettingsCodec.encode(state.copy(pinnedConversations = updated))
                writeJsonLocked(context, storeId, json)
            }
            pinnedConversationsField.flow.value = updated
        }
    }

    private val SCHEMA_WEB_SEARCH =
        """{"type":"object","properties":{"query":{"type":"string"},"engine":{"type":"string","enum":["all","baidu","sogou","ddg"],"description":"search engine; \"all\" (default) merges Baidu + Sogou + DuckDuckGo"},"max_results":{"type":"integer","description":"default: 8"}},"required":["query"]}"""

    // Seed custom py tools 全量列表：新增 seed 时在此追加，
    // seedPyTools() 每次启动补齐缺失，老用户升级后自动获得新工具。
    internal fun seedPyToolDefaults(context: Context): List<CustomPyTool> =
        listOf(
            seedWebSearchTool(context),
            seedWebReadTool(context),
            seedLaunchWechatTool(context),
            seedInstallApkTool(context),
            seedDownloadFileTool(context),
        )

    // Seed custom py tools: code lives in res/raw，此处只负责组装。
    private fun seedWebSearchTool(context: Context) = CustomPyTool(
        name = "py_web_search",
        description = "Search the web (default: multi-engine merge of Baidu + Sogou + DuckDuckGo; or engine=baidu/sogou/ddg). Returns a list of {title, url, snippet}.",
        schemaJson = SCHEMA_WEB_SEARCH,
        code = readRawResource(context, R.raw.seed_py_web_search),
    )

    private val SCHEMA_WEB_READ =
        """{"type":"object","properties":{"url":{"type":"string","description":"Page URL"},"keyword":{"type":"string","description":"Return only the section around this keyword"},"max_chars":{"type":"integer","description":"Max characters to return (default 6000)"},"timeout":{"type":"integer","description":"HTTP timeout seconds (default 25)"}},"required":["url"]}"""

    // 抓取网页正文：与 py_web_search 配套，搜索只给摘要时读全文。
    private fun seedWebReadTool(context: Context) = CustomPyTool(
        name = "py_web_read",
        description = "Fetch a URL and extract readable article text. Optional keyword returns only the section around it. Companion to py_web_search when snippets are not enough.",
        schemaJson = SCHEMA_WEB_READ,
        code = readRawResource(context, R.raw.seed_py_web_read),
    )

    private fun seedLaunchWechatTool(context: Context) = CustomPyTool(
        name = "py_launch_wechat",
        description = "启动微信 (Launch WeChat).",
        schemaJson = """{"type":"object","properties":{},"required":[]}""",
        code = readRawResource(context, R.raw.seed_py_launch_wechat),
    )

    private val SCHEMA_INSTALL_APK =
        """{"type":"object","properties":{"url":{"type":"string","description":"APK direct URL"},"force":{"type":"boolean","description":"Overwrite install; skip if already installed by default"},"path":{"type":"string","description":"Optional download directory. Defaults to the app private downloads directory. External paths may require storage permission."}},"required":["url"]}"""

    // 下载+安装大 APK 可能超过默认 30s，直接设到上限 120s。
    // 默认下载目录在播种时烘进脚本（占位符替换）。
    private fun seedInstallApkTool(context: Context) = CustomPyTool(
        name = "py_install_apk",
        description = "Download an APK from a URL and install it via su. The APK is saved to the app private downloads directory before install. Non-force by default: skips if the app is already installed; set force=true to overwrite.",
        schemaJson = SCHEMA_INSTALL_APK,
        code = readRawResource(context, R.raw.seed_py_install_apk).replace(
            "__DEFAULT_DOWNLOAD_DIR__",
            File(context.filesDir, "downloads/py_install_apk").absolutePath,
        ),
        timeoutMs = CustomPyTool.MAX_CUSTOM_PY_TOOL_TIMEOUT_MS,
    )

    private val SCHEMA_DOWNLOAD_FILE =
        """{"type":"object","properties":{"url":{"type":"string","description":"URL of the file to download"},"filename":{"type":"string","description":"Optional filename; extracted from URL if omitted"},"path":{"type":"string","description":"Optional download directory. Defaults to the app private downloads directory. External paths may require storage permission."}},"required":["url"]}"""

    // 从 URL 下载文件到私有 downloads 子目录；path 可指定其他目录（外部路径可能需要存储权限）。
    // 默认目录在播种时烘进脚本（占位符替换），运行时零注入成本。
    // 执行期存储权限预检由 CustomPyToolExecutor 经 ToolExecutionPreflight.ensurePathAccess 处理：
    // 沙箱内路径直接放行；命中外部路径时挂起申请 Permission.STORAGE。
    private fun seedDownloadFileTool(context: Context) = CustomPyTool(
        name = "py_download_file",
        description = "Download a file from a URL and return its local file path. By default the file is saved to the app private downloads directory; prefer private directories unless you have a special reason.",
        schemaJson = SCHEMA_DOWNLOAD_FILE,
        code = readRawResource(context, R.raw.seed_py_download_file).replace(
            "__DEFAULT_DOWNLOAD_DIR__",
            File(context.filesDir, "downloads/py_download_file").absolutePath,
        ),
    )

    private fun readRawResource(context: Context, rawId: Int): String {
        return context.resources.openRawResource(rawId).bufferedReader().use { it.readText() }
    }

    private fun defaultMainAgentProfile(nowMillis: Long): AgentProfile {
        return AgentProfile(
            id = StoreDescriptorRegistry.MAIN_AGENT_ID,
            name = "Main",
            alias = StoreDescriptorRegistry.MAIN_AGENT_ID,
            enabled = true,
            order = 0,
            memoryMode = AgentMemoryMode.SharedMain,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        )
    }
}
