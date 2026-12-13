package com.niki914.zafiro.app.ui.content

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.niki914.zafiro.app.ui.model.home.TurnBookmark
import com.niki914.zafiro.app.workbench.projectLogLocation
import com.niki914.zafiro.app.workbench.validProjectArtifactPath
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.niki914.logging.Logger
import com.niki914.uikit.base.theme.LocalReduceMotion
import com.niki914.uikit.infra.LocalScreenBackdrop
import com.niki914.uikit.infra.liquidScreenTopPadding
import com.niki914.uikit.infra.scrollbar.LiquidOverscrollContainer
import com.niki914.uikit.infra.scrollbar.LiquidOverscrollController
import com.niki914.uikit.infra.scrollbar.rememberLiquidOverscrollController
import com.niki914.zafiro.api.model.WorkspaceDirectory
import com.niki914.zafiro.api.util.tryIgnore
import com.niki914.zafiro.app.R
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.zafiro.app.ui.model.home.AttachmentSource
import com.niki914.zafiro.app.conversation.TurnBranchState
import com.niki914.zafiro.app.ui.chat.composable.action.AnswerOptionsSheet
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
import com.niki914.zafiro.app.ui.model.home.ActionSource
import com.niki914.zafiro.app.ui.model.home.HomeChatFile
import com.niki914.zafiro.app.ui.model.home.HomeChatImage
import com.niki914.zafiro.app.ui.model.home.HomeChatIntent
import com.niki914.zafiro.app.ui.model.home.HomeChatUiState
import com.niki914.zafiro.app.ui.model.home.MessageActionsDisplay
import com.niki914.zafiro.app.ui.model.home.StartContent
import kotlinx.coroutines.launch

private const val HOME_CHAT_BOTTOM_ANCHOR = "bottom_anchor"

internal val LazyListState.isAtHomeChatBottom: Boolean
    get() = !canScrollForward && layoutInfo.visibleItemsInfo.lastOrNull()?.key == HOME_CHAT_BOTTOM_ANCHOR

/** 附件入口的日志 TAG（只在相机失败这类异常路径上用）。 */
private const val ATTACH_LOG_TAG = "niki914_zafiro_Attach"

/** 图片多选的张数上限。远低于系统的 getPickImagesMaxLimit()，取一个够用且不炸上下文的数。 */
private const val PHOTO_PICK_MAX_ITEMS = 10

private enum class ComposerPanel { Attachments, Workspace, TaskOptions, Context, Voice }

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
    onSlashIntent: (HomeChatIntent) -> Unit = {},
    slashPageActive: Boolean = true,
    onVoiceInput: (String) -> Unit = {},
    onRestoreClearedDraft: (Long) -> Unit = {},
    onSendClick: () -> Unit,
    onCompactContext: () -> Unit = {},
    onContextAction: (HomeChatIntent) -> Unit = {},
    onOpenProjectSource: (String, String, Int) -> Unit = { _, _, _ -> },
    bookmarks: List<TurnBookmark> = emptyList(),
    findOpen: Boolean = false,
    onDismissFind: () -> Unit = {},
    onStopClick: () -> Unit,
    onPrepareRecovery: () -> Unit = {},
    onModelClick: () -> Unit = {},
    modelSelector: (@Composable () -> Unit)? = null,
    onRestoreFailedInput: (Long) -> Unit = {},
    pendingImages: List<HomeChatImage>,
    pendingFiles: List<HomeChatFile>,
    onImportAttachments: (List<AttachmentSource>, Int) -> Unit = { _, _ -> },
    onRetryAttachments: () -> Unit = {},
    onRemoveFailedAttachment: (AttachmentSource) -> Unit = {},
    onRemoveImage: (String) -> Unit,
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
    onRefreshWorkspace: () -> Unit = {},
    onReauthorizeWorkspace: () -> Unit = {},
    onOpenWorkspaceWorkbench: () -> Unit = {},
    onClearWorkspace: () -> Unit = {},
    isCurrentPage: Boolean = true,
    onToggleWorkflow: () -> Unit = {},
    onToggleReasoningGuide: () -> Unit = {},
    keyboardActive: Boolean = false,
) {
    val density = LocalDensity.current
    val chatBackdrop = rememberLayerBackdrop()
    val keyboard = LocalSoftwareKeyboardController.current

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
    val findScope = rememberCoroutineScope()
    var voiceTarget by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    var panel by rememberSaveable { mutableStateOf<ComposerPanel?>(null) }
    var workspacePathDialog by rememberSaveable(uiState.draftEpoch) { mutableStateOf(false) }
    var workspaceDraft by rememberSaveable { mutableStateOf("") }
    var attachmentPickerEpoch by rememberSaveable { mutableStateOf<Int?>(null) }
    var workspacePickerEpoch by rememberSaveable { mutableStateOf<Int?>(null) }
    var cameraEpoch by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingCapture by remember { mutableStateOf<CameraTarget?>(null) }

    fun openPanel(next: ComposerPanel) {
        onContentTap()
        if (next == ComposerPanel.Workspace) onRefreshWorkspace()
        panel = next
    }

    fun openWorkspacePathDialog() {
        workspaceDraft = uiState.workspacePath.orEmpty()
        workspacePathDialog = true
    }

    fun receiveAttachments(uris: List<Uri>, photo: Boolean) {
        val epoch = attachmentPickerEpoch
        attachmentPickerEpoch = null
        if (epoch != null && uris.isNotEmpty()) {
            onImportAttachments(uris.map { AttachmentSource(it.toString(), photo) }, epoch)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(PHOTO_PICK_MAX_ITEMS),
    ) { receiveAttachments(it, photo = true) }

    fun pickPhotos() {
        if (uiState.attachmentImport != null || uiState.isLoadingConversation) return
        onContentTap()
        attachmentPickerEpoch = uiState.draftEpoch
        try {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            attachmentPickerEpoch = null
            Toast.makeText(context, R.string.start_picker_missing, Toast.LENGTH_SHORT).show()
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { receiveAttachments(it, photo = false) }

    fun pickFiles() {
        if (uiState.attachmentImport != null || uiState.isLoadingConversation) return
        onContentTap()
        attachmentPickerEpoch = uiState.draftEpoch
        try {
            filePicker.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            attachmentPickerEpoch = null
            Toast.makeText(context, R.string.start_picker_missing, Toast.LENGTH_SHORT).show()
        }
    }

    fun editDraft() {
        composerFocusRequester.requestFocus()
        keyboard?.show()
    }

    val voicePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = voiceTarget
        voiceTarget = null
        if (result.resultCode == Activity.RESULT_OK &&
            target == (uiState.currentConversationId to uiState.conversationVersion) && isCurrentPage
        ) {
            val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.trim()?.take(4000).orEmpty()
            if (phrase.isEmpty()) {
                Toast.makeText(context, R.string.ui_voice_no_match, Toast.LENGTH_SHORT).show()
            } else if (!uiState.isLoadingConversation) {
                onVoiceInput(listOf(uiState.input, phrase).filter { it.isNotBlank() }.joinToString("\n"))
            }
        }
    }
    fun dictate() {
        onContentTap()
        readout.stop()
        readoutTurn = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        try {
            voiceTarget = uiState.currentConversationId to uiState.conversationVersion
            voicePicker.launch(intent)
        } catch (_: ActivityNotFoundException) {
            voiceTarget = null
            Toast.makeText(context, R.string.ui_voice_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    val startLocalVoice = homeOnDeviceVoiceAction(
        conversationId = uiState.currentConversationId,
        canStart = isCurrentPage && !uiState.isLoadingConversation,
        onPhrase = { phrase ->
            onVoiceInput(listOf(uiState.input, phrase).filter { it.isNotBlank() }.joinToString("\n"))
        },
    )
    val workspacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val epoch = workspacePickerEpoch
        workspacePickerEpoch = null
        if (uri != null && epoch == uiState.draftEpoch) onWorkspaceSelected(uri.toString())
    }

    val takePicture = rememberLauncherForActivityResult(
        contract = GrantingTakePicture(),
    ) { result ->
        val target = pendingCapture
        pendingCapture = null
        val epoch = cameraEpoch
        cameraEpoch = null
        if (result.resultCode == Activity.RESULT_OK && target != null && epoch != null) {
            onImportAttachments(listOf(AttachmentSource(target.uri.toString(), photo = true, cameraPath = target.file.path)), epoch)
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
                        verticalArrangement = if (uiState.turns.isEmpty()) Arrangement.Center else Arrangement.Top,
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
                            key = { _, turn -> "${uiState.currentConversationId}:${turn.id}" },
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
                                val canRead = isCurrentPage && turn.hasReplyText &&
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
                                    onMore = { id ->
                                        onContentTap()
                                        onContextAction(HomeChatIntent.ShowAnswerOptions(id))
                                    },
                                    canChangeHistory = isCurrentPage && uiState.canChangeHistory,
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
                                                readout.speak(turn.replyText()) { readoutTurn = null }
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
                                val workspace = uiState.workspacePath
                                if (workspace != null && uiState.pendingApproval == null && isCurrentPage && canRead) {
                                    val location = remember(turn.blocks) {
                                        projectLogLocation(turn.replyText())?.takeIf {
                                            validProjectArtifactPath(it.path) && '/' in it.path
                                        }
                                    }
                                    if (location != null) TextButton(onClick = {
                                        onOpenProjectSource(workspace, location.path, location.line)
                                    }) { Text(stringResource(R.string.project_run_open_source) + " · ${location.path}:${location.line}") }
                                }
                                if (canRead && uiState.pendingApproval == null) {
                                    AnswerQuotePicker(
                                        text = turn.replyText(),
                                        draftEpoch = uiState.draftEpoch,
                                        conversationId = uiState.currentConversationId,
                                        onQuote = onContextAction,
                                    )
                                }
                                if (index == uiState.turns.lastIndex && uiState.canContinue &&
                                    isCurrentPage && uiState.canChangeHistory && !turn.isCompactedDivider
                                ) {
                                    TextButton(onClick = { onContextAction(HomeChatIntent.ContinueAnswer) }) {
                                        Text(stringResource(R.string.chat_continue_answer))
                                    }
                                }
                            }
                        }
                        // 保持尾锚索引等于 turns.size，首屏不引入额外的列表项。
                        item(key = HOME_CHAT_BOTTOM_ANCHOR) {
                            val start = uiState.startContent
                            if (start == StartContent.Hidden || (keyboardActive && start != StartContent.Model)) {
                                Spacer(Modifier.height(1.dp))
                            } else {
                                HomeStartContent(
                                    content = start,
                                    entry = uiState.modelEntry,
                                    onModelClick = onModelClick,
                                    onPhotosClick = ::pickPhotos,
                                    onProjectFilesClick = if (uiState.workspacePath == null) null else {
                                        { openPanel(ComposerPanel.Workspace) }
                                    },
                                    onFilesClick = ::pickFiles,
                                    onEdit = ::editDraft,
                                    onInsert = { text ->
                                        onContextAction(HomeChatIntent.InsertStarter(text))
                                        editDraft()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                key(uiState.replyViewportEpoch) {
                    val scrollToBottomScope = rememberCoroutineScope()
                    val latestAnchor by rememberUpdatedState(uiState.turns.size)
                    val reduceMotion = LocalReduceMotion.current
                    ScrollToBottomButton(
                        visible = !uiState.isLoadingConversation && uiState.turns.isNotEmpty() &&
                            !followBottom.value && !isAtBottom,
                        bottomClearance = composerGap,
                        hasNewReply = uiState.hasNewReplyBelow,
                        onClick = {
                            scrollToBottomScope.launch {
                                if (reduceMotion) listState.scrollToItem(latestAnchor)
                                else listState.animateScrollToItem(latestAnchor)
                                if (listState.canScrollForward) listState.scrollToItem(latestAnchor)
                                if (listState.isAtHomeChatBottom) followBottom.value = true
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
                    .onSizeChanged { size -> composerHeight.value = with(density) { size.height.toDp() } }
                    .padding(bottom = composerBottomPadding),
            ) {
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
                HomeAttachmentImportStatus(
                    progress = uiState.attachmentImport,
                    failures = uiState.attachmentFailures,
                    onRetry = onRetryAttachments,
                    onRemove = onRemoveFailedAttachment,
                )
                CompositionLocalProvider(
                    LocalScreenBackdrop provides chatBackdrop,
                ) {
                    LiquidChatComposer(
                        state = uiState,
                        onValueChange = onInputChange,
                        onSlashIntent = onSlashIntent,
                        slashAvailable = slashPageActive && panel == null,
                        onRestoreClearedDraft = onRestoreClearedDraft,
                        onSendClick = onSendClick,
                        onStopClick = onStopClick,
                        onPrepareRecovery = onPrepareRecovery,
                        onVoiceClick = { openPanel(ComposerPanel.Voice) },
                        onModelClick = onModelClick,
                        modelSelector = modelSelector,
                        onContextClick = { openPanel(ComposerPanel.Context) },
                        onAttachClick = { openPanel(ComposerPanel.Attachments) },
                        onWorkspaceClick = { openPanel(ComposerPanel.Workspace) },
                        onTaskOptionsClick = { openPanel(ComposerPanel.TaskOptions) },
                        backdrop = chatBackdrop,
                        inputModifier = Modifier
                            .onFocusChanged { focusState ->
                                onComposerFocusChanged(focusState.hasFocus)
                            }
                            .focusRequester(composerFocusRequester),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 12.dp, bottom = 8.dp),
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
            onPhotosClick = ::pickPhotos,
            onCameraClick = {
                val target = createCameraTarget(context)
                if (target == null) {
                    Toast.makeText(context, R.string.start_camera_missing, Toast.LENGTH_SHORT).show()
                } else {
                    cameraEpoch = uiState.draftEpoch
                    pendingCapture = target
                    try {
                        takePicture.launch(target.uri)
                    } catch (_: ActivityNotFoundException) {
                        cameraEpoch = null
                        pendingCapture = null
                        tryIgnore { target.file.delete() }
                        Toast.makeText(context, R.string.start_camera_missing, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onFileClick = ::pickFiles,
            enabled = uiState.attachmentImport == null && !uiState.isLoadingConversation,
        )
        OptionSheet(
            visible = panel == ComposerPanel.Voice,
            onDismissRequest = { panel = null },
            title = stringResource(R.string.ui_voice_input),
        ) { dismissThen ->
            OptionRow(title = stringResource(R.string.ui_voice_input), onClick = { dismissThen(::dictate) })
            OptionRow(title = stringResource(R.string.ui_voice_local_input), onClick = {
                dismissThen {
                    readout.stop()
                    readoutTurn = null
                    startLocalVoice()
                }
            })
        }
        HomeWorkspaceSheet(
            visible = panel == ComposerPanel.Workspace,
            onDismissRequest = { panel = null },
            path = uiState.workspacePath,
            resolving = uiState.isResolvingWorkspace || uiState.isLoadingConversation,
            access = uiState.workspaceAccess,
            onAuthorize = onReauthorizeWorkspace,
            onOpenWorkbench = onOpenWorkspaceWorkbench,
            onPickDirectory = {
                try {
                    workspacePickerEpoch = uiState.draftEpoch
                    workspacePicker.launch(null)
                } catch (_: ActivityNotFoundException) {
                    workspacePickerEpoch = null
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
        ContextOverviewSheet(
            visible = panel == ComposerPanel.Context,
            uiState = uiState,
            onDismiss = { panel = null },
            onCompact = { panel = null; onCompactContext() },
            onPreview = { panel = null; onContextAction(HomeChatIntent.OpenContextPreview) },
            onThreshold = { panel = null; onContextAction(HomeChatIntent.OpenContextThreshold) },
        )
        uiState.answerOptionsTurn?.let { id ->
            val turn = uiState.turns.firstOrNull { it.id == id }
            if (turn != null && isCurrentPage) {
                AnswerOptionsSheet(
                    turn = turn,
                    canChangeHistory = uiState.canChangeHistory,
                    onDismiss = { onContextAction(HomeChatIntent.ShowAnswerOptions(null)) },
                    onEdit = { onContextAction(HomeChatIntent.OpenAnswerEdit(id)) },
                    onQuoteQuestion = {
                        onContextAction(HomeChatIntent.QuoteQuestion(id, uiState.draftEpoch, uiState.currentConversationId))
                    },
                    onFork = { onFork(id) },
                    version = turnBranches[id],
                    onVersion = { delta -> onSwitchTurnBranch(id, delta) },
                    onShare = { shareVisibleReply(context, turn.replyText()) },
                    bookmarked = remember(turn.id, bookmarks) {
                        bookmarks.any { it.conversationId == uiState.currentConversationId && it.turn == turn.id }
                    },
                    onBookmark = {
                        onContextAction(HomeChatIntent.BookmarkTurn(turn.id, uiState.draftEpoch,
                            uiState.currentConversationId, uiState.currentConversationTitle.orEmpty()))
                    },
                )
            }
        }
        InputLiquidDialog(
            visible = uiState.answerEditTurn != null,
            hint = stringResource(R.string.read_branch_hint),
            onDismissRequest = { onContextAction(HomeChatIntent.CloseAnswerEdit) },
            title = stringResource(R.string.chat_edit_answer),
            value = uiState.answerEditText,
            onValueChange = { onContextAction(HomeChatIntent.ChangeAnswerEdit(it)) },
            placeholder = "",
            singleLine = false,
            minLines = 5,
            maxLines = 14,
            positiveButtonText = stringResource(R.string.chat_save_answer),
            positiveEnabled = uiState.answerEditText.isNotBlank() && !uiState.isGenerating && !uiState.isLoadingConversation,
            onPositiveClick = { onContextAction(HomeChatIntent.SaveAnswerEdit) },
        )
        if (findOpen && isCurrentPage && uiState.pendingApproval == null && !uiState.isLoadingConversation) {
            ConversationFindDialog(uiState.turns, onDismiss = onDismissFind) { index ->
                onDismissFind()
                followBottom.value = false
                findScope.launch { listState.scrollToItem(index) }
            }
        }
        ContextDetailDialogs(uiState, onContextAction)
        HomeTaskOptionsSheet(
            visible = panel == ComposerPanel.TaskOptions,
            onDismissRequest = { panel = null },
            options = uiState.turnOptions,
            onToggleWorkflow = onToggleWorkflow,
            onToggleReasoningGuide = onToggleReasoningGuide,
        )
    }
}
