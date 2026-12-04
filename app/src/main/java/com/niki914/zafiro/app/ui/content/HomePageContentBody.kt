package com.niki914.zafiro.app.ui.content

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import com.niki914.uikit.infra.component.OptionSheet
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.niki914.logging.Logger
import com.niki914.uikit.infra.LocalScreenBackdrop
import com.niki914.uikit.infra.liquidScreenTopPadding
import com.niki914.uikit.infra.scrollbar.LiquidOverscrollContainer
import com.niki914.uikit.infra.scrollbar.LiquidOverscrollController
import com.niki914.uikit.infra.scrollbar.rememberLiquidOverscrollController
import com.niki914.zafiro.api.model.ContextCompaction
import com.niki914.zafiro.api.model.WorkspaceDirectory
import com.niki914.zafiro.api.util.tryIgnore
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.TurnBranchState
import com.niki914.zafiro.app.ui.chat.composable.attachment.HomeChatAttachmentRow
import com.niki914.zafiro.app.ui.chat.composable.bubble.UserBubblePosition
import com.niki914.zafiro.app.ui.chat.composable.spacing.ContinuousUserBubbleSpacing
import com.niki914.zafiro.app.ui.chat.composable.spacing.TurnSeparatorSpacing
import com.niki914.zafiro.app.ui.chat.composable.turn.HomeChatTurnItem
import com.niki914.zafiro.app.ui.chat.helper.userBubblePosition
import com.niki914.zafiro.app.ui.chat.helper.userGroupTailIndex
import com.niki914.zafiro.app.ui.chat.helper.userGroupText
import com.niki914.zafiro.app.ui.content.composer.LiquidChatComposer
import com.niki914.zafiro.app.ui.content.helper.CameraTarget
import com.niki914.zafiro.app.ui.content.helper.GrantingTakePicture
import com.niki914.zafiro.app.ui.content.helper.HomeReadoutController
import com.niki914.zafiro.app.ui.content.helper.createCameraTarget
import com.niki914.zafiro.app.ui.content.helper.isImportableImage
import com.niki914.zafiro.app.ui.model.home.ActionSource
import com.niki914.zafiro.app.ui.model.home.HomeChatBlock
import com.niki914.zafiro.app.ui.model.home.HomeChatFile
import com.niki914.zafiro.app.ui.model.home.HomeChatImage
import com.niki914.zafiro.app.ui.model.home.HomeChatUiState
import com.niki914.zafiro.app.ui.model.home.MessageActionsDisplay
import kotlinx.coroutines.launch

/** 附件入口的日志 TAG（只在相机失败这类异常路径上用）。 */
private const val ATTACH_LOG_TAG = "niki914_zafiro_Attach"

/** 图片多选的张数上限。远低于系统的 getPickImagesMaxLimit()，取一个够用且不炸上下文的数。 */
private const val PHOTO_PICK_MAX_ITEMS = 10

private enum class ComposerPanel { Attachments, Workspace, TaskOptions, Context }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HomePageContentBody(
    uiState: HomeChatUiState,
    actionsDisplay: MessageActionsDisplay,
    listState: LazyListState,
    overscrollController: LiquidOverscrollController = rememberLiquidOverscrollController(),
    composerBottomPadding: Dp,
    composerGap: Dp,
    composerHeight: MutableState<Dp>,
    composerFocusRequester: FocusRequester,
    followBottom: MutableState<Boolean>,
    isAtBottom: Boolean,
    onContentTap: () -> Unit,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onCompactContext: () -> Unit = {},
    onStopClick: () -> Unit,
    onModelClick: () -> Unit = {},
    modelSelector: (@Composable () -> Unit)? = null,
    onRestoreFailedInput: (Long) -> Unit = {},
    pendingImages: List<HomeChatImage>,
    pendingFiles: List<HomeChatFile>,
    onImageAttached: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onCameraCaptured: (String, String) -> Unit,
    onFileAttached: (String) -> Unit,
    onRemoveFile: (String) -> Unit,
    onComposerFocusChanged: (Boolean) -> Unit,
    onReGenerate: (Long) -> Unit,
    onFork: (Long) -> Unit,
    onRewind: (Long) -> Unit,
    expandedActionTurnId: Long?,
    expandedActionSource: ActionSource?,
    activeThinkingKey: String? = null,
    onToggleActionRow: (Long, ActionSource) -> Unit,
    turnBranches: Map<Long, TurnBranchState> = emptyMap(),
    onSwitchTurnBranch: (Long, Int) -> Unit = { _, _ -> },
    alwaysShowDetailed: Boolean = false,
    onToggleActionKey: (key: String, isExpanded: Boolean) -> Unit = { _, _ -> },
    onWorkspaceSelected: (String) -> Unit = {},
    onClearWorkspace: () -> Unit = {},
    isCurrentPage: Boolean = true,
    onToggleWorkflow: () -> Unit = {},
    onToggleReasoningGuide: () -> Unit = {},
    onOpenQuickSwitch: () -> Unit = {},
) {
    val density = LocalDensity.current
    val chatBackdrop = rememberLayerBackdrop()

    val context = LocalContext.current
    var readoutTurn by remember(context, uiState.currentConversationId, isCurrentPage) { mutableStateOf<Long?>(null) }
    val readout = remember(context, uiState.currentConversationId, isCurrentPage) {
        HomeReadoutController(context) {
            readoutTurn = null
            Toast.makeText(context, R.string.ui_voice_read_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
    DisposableEffect(readout) {
        onDispose { readout.close() }
    }
    var voiceTarget by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    var panel by rememberSaveable { mutableStateOf<ComposerPanel?>(null) }
    var workspacePathDialog by rememberSaveable { mutableStateOf(false) }
    var workspaceDraft by rememberSaveable { mutableStateOf("") }
    var pendingCapture by remember { mutableStateOf<CameraTarget?>(null) }

    fun openPanel(next: ComposerPanel) {
        onContentTap()
        panel = next
    }

    fun openWorkspacePathDialog() {
        workspaceDraft = uiState.turnOptions.workspacePath.orEmpty()
        workspacePathDialog = true
    }

    // 系统图片选择器（photo picker，无权限）：可多选，选完逐张 ingest 落盘 → pendingImages
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(PHOTO_PICK_MAX_ITEMS),
    ) { uris ->
        uris.forEach { onImageAttached(it.toString()) }
    }

    // SAF 文档 / 目录选择器：可多选；把 content uri 原样交给 VM，
    // 由 business:files 逐个解析路径 + 要全局文件访问权，这里不做判断
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        uris.forEach { uri ->
            // 图片走图片管线（不需要路径、不需要存储权限），其余仍走文件引用
            val type = context.contentResolver.getType(uri)
            val asImage = isImportableImage(context, uri, type)
            Logger.i(ATTACH_LOG_TAG, "file picked uri=$uri type=$type asImage=$asImage")
            if (asImage) onImageAttached(uri.toString()) else onFileAttached(uri.toString())
        }
    }
    val voicePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = voiceTarget
        voiceTarget = null
        if (result.resultCode == Activity.RESULT_OK &&
            target == (uiState.currentConversationId to uiState.conversationVersion) && isCurrentPage
        ) {
            val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.trim()?.take(4000).orEmpty()
            if (phrase.isNotEmpty() && !uiState.isLoadingConversation) {
                onInputChange(listOf(uiState.input, phrase).filter { it.isNotBlank() }.joinToString("\n"))
            }
        }
    }
    val startLocalVoice = homeOnDeviceVoiceAction(
        conversationId = uiState.currentConversationId,
        canStart = isCurrentPage && !uiState.isLoadingConversation,
        onPhrase = { phrase ->
            onInputChange(listOf(uiState.input, phrase).filter { it.isNotBlank() }.joinToString("\n"))
        },
    )
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        uri?.let { onFileAttached(it.toString()) }
    }
    // Binding selects a native working directory; it must never create an attachment card.
    val workspacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        uri?.let { onWorkspaceSelected(it.toString()) }
    }

    // 系统相机：输出目标是我们自己 cache 里的临时文件（FileProvider uri）。
    // 删那个临时文件由 VM 在 ingest 完成之后做，这里不能当场删（原文件还没被拷走）。
    val takePicture = rememberLauncherForActivityResult(
        contract = GrantingTakePicture(),
    ) { result ->
        val target = pendingCapture
        pendingCapture = null
        if (result.resultCode == Activity.RESULT_OK && target != null) {
            onCameraCaptured(target.uri.toString(), target.file.path)
        } else {
            // 相机没写成（用户取消 / 相机拒绝）：清掉临时文件
            Logger.w(ATTACH_LOG_TAG, "camera result not ok resultCode=${result.resultCode}")
            target?.file?.let { tryIgnore { it.delete() } }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LiquidOverscrollContainer(
                    overscrollController = overscrollController,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .layerBackdrop(chatBackdrop)
                            .background(MaterialTheme.colorScheme.background)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onContentTap,
                            ),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = liquidScreenTopPadding(12.dp),
                            end = 16.dp,
                            bottom = composerGap,
                        ),
                    ) {
                        itemsIndexed(
                            items = uiState.turns,
                            key = { _, turn -> turn.id },
                        ) { index, turn ->
                            val position = userBubblePosition(uiState.turns, index)
                            val tailIndex = userGroupTailIndex(uiState.turns, index)
                            val tailTurn = uiState.turns[tailIndex]
                            Column(modifier = Modifier.fillMaxWidth()) {
                                when {
                                    index == 0 -> {}
                                    turn.isCompactedDivider -> {}
                                    position == UserBubblePosition.GroupMid || position == UserBubblePosition.GroupLast ->
                                        ContinuousUserBubbleSpacing()

                                    else ->
                                        TurnSeparatorSpacing()
                                }
                                val reply = remember(turn.blocks) {
                                    turn.blocks.filterIsInstance<HomeChatBlock.Text>().joinToString("\n\n") { it.text }
                                }
                                val canRead = isCurrentPage && reply.isNotBlank() &&
                                    !(uiState.isGenerating && index == uiState.turns.lastIndex)
                                HomeChatTurnItem(
                                    turn = turn,
                                    userBubblePosition = position,
                                    isLastTurn = index == uiState.turns.lastIndex,
                                    actionsDisplay = actionsDisplay,
                                    userGroupTailTurnId = tailTurn.id,
                                    userGroupTappable = tailTurn.blocks.isNotEmpty() || tailIndex == uiState.turns.lastIndex,
                                    userGroupText = userGroupText(uiState.turns, index),
                                    onContentTap = onContentTap,
                                    onReGenerate = onReGenerate,
                                    onFork = onFork,
                                    onRewind = onRewind,
                                    isReadingAloud = readoutTurn == turn.id,
                                    onRestoreFailedInput = { onRestoreFailedInput(turn.id) },
                                    onReadAloud = if (!canRead) null else {
                                        {
                                            if (readoutTurn == turn.id) {
                                                readout.stop()
                                                readoutTurn = null
                                            } else {
                                                readoutTurn = turn.id
                                                readout.speak(reply) { readoutTurn = null }
                                            }
                                        }
                                    },
                                    expandedActionTurnId = expandedActionTurnId,
                                    expandedActionSource = expandedActionSource,
                                    activeThinkingKey = activeThinkingKey,
                                    onToggleActionRow = onToggleActionRow,
                                    isGenerating = uiState.isGenerating,
                                    branchIndex = turnBranches[turn.id]?.current ?: 1,
                                    branchCount = turnBranches[turn.id]?.total ?: 1,
                                    onSwitchBranch = { delta -> onSwitchTurnBranch(turn.id, delta) },
                                    alwaysShowDetailed = alwaysShowDetailed,
                                    userToggledKeys = uiState.userToggledKeys,
                                    onToggleAction = onToggleActionKey,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        item(key = "bottom_anchor") {
                            Spacer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp),
                            )
                        }
                    }
                }

                val scrollToBottomScope = rememberCoroutineScope()
                ScrollToBottomButton(
                    visible = !followBottom.value && !isAtBottom,
                    bottomClearance = composerGap,
                    backdrop = chatBackdrop,
                    onClick = {
                        followBottom.value = true
                        scrollToBottomScope.launch {
                            listState.animateScrollToItem(uiState.turns.size)
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                    .onSizeChanged { size -> composerHeight.value = with(density) { size.height.toDp() } }
                    .padding(bottom = composerBottomPadding),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (pendingImages.isNotEmpty() || pendingFiles.isNotEmpty()) {
                    HomeChatAttachmentRow(
                        images = pendingImages,
                        files = pendingFiles,
                        cardSize = 60.dp,
                        cornerRadius = 12.dp,
                        onRemoveImage = onRemoveImage,
                        onRemoveFile = onRemoveFile,
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
                    )
                }
                CompositionLocalProvider(
                    LocalScreenBackdrop provides chatBackdrop,
                ) {
                    LiquidChatComposer(
                        value = uiState.input,
                        onValueChange = onInputChange,
                        onSendClick = onSendClick,
                        onStopClick = onStopClick,
                        isGenerating = uiState.isGenerating,
                        isStopping = uiState.isStopping,
                        modelLabel = uiState.displayConfig?.let { config ->
                            if (config.modelId.isBlank() || config.modelId == config.name) config.name
                            else stringResource(R.string.chat_composer_config_model, config.name, config.modelId)
                        },
                        onModelClick = onModelClick,
                        modelSelector = modelSelector,
                        contextProgress = uiState.contextProgress,
                        onContextClick = { openPanel(ComposerPanel.Context) },
                        pendingImages = pendingImages,
                        pendingFiles = pendingFiles,
                        onAttachImageClick = { openPanel(ComposerPanel.Attachments) },
                        workspacePath = uiState.turnOptions.workspacePath,
                        isResolvingWorkspace = uiState.isResolvingWorkspace,
                        onWorkspaceClick = { openPanel(ComposerPanel.Workspace) },
                        taskOptionsActive = uiState.turnOptions.workflowEnabled || uiState.turnOptions.reasoningGuideEnabled ||
                            uiState.turnOptions.reasoningEffort != null,
                        onTaskOptionsClick = { openPanel(ComposerPanel.TaskOptions) },
                        sendAvailable = !uiState.isLoadingConversation,
                        reasoningEffortLabel = homeReasoningEffortLabel(uiState.turnOptions.reasoningEffort),
                        reasoningEffortShortLabel = uiState.turnOptions.reasoningEffort?.let { homeReasoningEffortLabel(it) },
                        onReasoningEffortClick = onOpenQuickSwitch,
                        backdrop = chatBackdrop,
                        inputModifier = Modifier
                            .onFocusChanged { focusState ->
                                onComposerFocusChanged(focusState.hasFocus)
                            }
                            .focusRequester(composerFocusRequester),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (uiState.isLoadingConversation) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(48.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        HomeAttachmentSheet(
            visible = panel == ComposerPanel.Attachments,
            onDismissRequest = { panel = null },
            onPhotosClick = {
                photoPicker.launch(
                    PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                )
            },
            onCameraClick = {
                val target = createCameraTarget(context)
                if (target == null) {
                    Logger.w(ATTACH_LOG_TAG, "camera: output target unavailable")
                } else {
                    pendingCapture = target
                    takePicture.launch(target.uri)
                }
            },
            onFileClick = { filePicker.launch(arrayOf("*/*")) },
            onFolderClick = { folderPicker.launch(null) },
            onLocalVoiceClick = {
                readout.stop()
                readoutTurn = null
                startLocalVoice()
            },
            onVoiceClick = {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                try {
                    voiceTarget = uiState.currentConversationId to uiState.conversationVersion
                    voicePicker.launch(intent)
                } catch (_: ActivityNotFoundException) {
                    voiceTarget = null
                    Toast.makeText(context, R.string.ui_voice_unavailable, Toast.LENGTH_SHORT).show()
                }
            },
        )
        HomeWorkspaceSheet(
            visible = panel == ComposerPanel.Workspace,
            onDismissRequest = { panel = null },
            path = uiState.turnOptions.workspacePath,
            resolving = uiState.isResolvingWorkspace,
            onPickDirectory = {
                try {
                    workspacePicker.launch(null)
                } catch (_: ActivityNotFoundException) {
                    openWorkspacePathDialog()
                }
            },
            onEnterPath = ::openWorkspacePathDialog,
            onClear = onClearWorkspace,
        )
        InputLiquidDialog(
            visible = workspacePathDialog,
            onDismissRequest = { workspacePathDialog = false },
            title = stringResource(R.string.ui_home_workspace_enter_path),
            value = workspaceDraft,
            onValueChange = { workspaceDraft = it.take(4096) },
            placeholder = "/sdcard/Projects/demo",
            hint = stringResource(R.string.ui_home_workspace_path_hint),
            positiveButtonText = stringResource(R.string.ui_home_workspace_bind),
            positiveEnabled = WorkspaceDirectory.absolutePath(workspaceDraft) != null && !uiState.isResolvingWorkspace,
            onPositiveClick = {
                workspacePathDialog = false
                onWorkspaceSelected(workspaceDraft)
            },
        )
        OptionSheet(
            visible = panel == ComposerPanel.Context,
            onDismissRequest = { panel = null },
            title = stringResource(R.string.chat_context_title),
        ) { _ ->
            val model = uiState.displayConfig
            val usage = uiState.contextUsage?.takeIf { it.configId.isNullOrBlank() || it.configId == model?.id }
            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                model?.modelId?.takeIf { it.isNotBlank() }?.let { Text(it) }
                Text(when {
                    usage != null -> stringResource(R.string.chat_context_usage, usage.usedTokens, usage.windowTokens)
                    model?.declaredWindow != null -> stringResource(R.string.chat_context_window, model.declaredWindow)
                    else -> stringResource(R.string.chat_context_unknown)
                })
                val source = usage?.windowSource ?: if (model?.declaredWindow != null) "user" else null
                val sourceLabel = when (source) {
                    "user" -> R.string.chat_context_source_user
                    "provider" -> R.string.chat_context_source_provider
                    "openrouter" -> R.string.chat_context_source_catalog
                    "default" -> R.string.chat_context_source_default
                    else -> null
                }
                sourceLabel?.let { Text(stringResource(it)) }
                (usage?.replyTokens?.toLong() ?: model?.declaredReply)?.let {
                    Text(stringResource(R.string.chat_context_reply, it))
                }
                val maintenance = uiState.contextCompaction
                val phaseLabel = when (maintenance.phase) {
                    ContextCompaction.Phase.Idle -> null
                    ContextCompaction.Phase.Running -> R.string.chat_context_running
                    ContextCompaction.Phase.Compacted -> R.string.chat_context_done
                    ContextCompaction.Phase.Pruned -> R.string.chat_context_pruned
                    ContextCompaction.Phase.Unchanged -> R.string.chat_context_unchanged
                    ContextCompaction.Phase.Failed -> R.string.chat_context_failed
                    ContextCompaction.Phase.Cancelled -> R.string.chat_context_cancelled
                }
                phaseLabel?.let { Text(stringResource(it)) }
                val before = maintenance.beforeTokens
                val after = maintenance.afterTokens
                if (before != null && after != null) Text(stringResource(R.string.chat_context_reduction, before, after))
                Text(stringResource(R.string.chat_context_estimate_note))
                usage?.sessionTotals?.takeIf { it.recordedResponses > 0 }?.let { totals ->
                    Text(stringResource(R.string.chat_session_response_count, totals.responsesWithUsage, totals.recordedResponses))
                    if (totals.responsesWithUsage > 0) {
                        Text(stringResource(R.string.chat_session_token_totals, totals.promptTokens, totals.outputTokens))
                        Text(stringResource(R.string.chat_session_cache_totals, totals.cacheReadTokens, totals.cacheWriteTokens))
                    }
                }
                TextButton(
                    enabled = !uiState.isGenerating && !uiState.isStopping && !uiState.isLoadingConversation &&
                        maintenance.phase != ContextCompaction.Phase.Running,
                    onClick = { panel = null; onCompactContext() },
                ) { Text(stringResource(R.string.chat_context_compact)) }
            }
        }
        HomeTaskOptionsSheet(
            visible = panel == ComposerPanel.TaskOptions,
            onDismissRequest = { panel = null },
            options = uiState.turnOptions,
            onToggleWorkflow = onToggleWorkflow,
            onToggleReasoningGuide = onToggleReasoningGuide,
            onOpenReasoningEffort = onOpenQuickSwitch,
        )
    }
}
