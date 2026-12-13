package com.niki914.zafiro.app.ui.content

import android.widget.Toast
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import com.niki914.zafiro.app.ui.model.home.HomeTurnJump
import com.niki914.zafiro.app.ui.model.home.BookmarkRepository
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.ReportTitleBarCollapsed
import com.niki914.uikit.infra.nav.pageViewModel
import com.niki914.uikit.infra.scrollbar.rememberLiquidOverscrollController
import com.niki914.zafiro.api.model.AgentState
import com.niki914.zafiro.api.model.ApprovalDecision
import com.niki914.zafiro.api.model.ApprovalRequest
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.notification.TurnNotificationManager
import com.niki914.zafiro.app.ui.content.dialog.ScreenControlConsentDialog
import com.niki914.zafiro.app.ui.content.dialog.ToolPermissionDialog
import com.niki914.zafiro.app.ui.content.dialog.UpdateAvailableDialog
import com.niki914.zafiro.app.ui.content.header.HomeTopBarContribution
import com.niki914.zafiro.app.ui.model.home.FileAttachReason
import com.niki914.zafiro.api.model.ContextCompaction
import com.niki914.zafiro.app.ui.model.home.HomeChatEffect
import com.niki914.zafiro.app.ui.model.home.HomeChatIntent
import com.niki914.zafiro.app.ui.model.home.HomeChatViewModel
import com.niki914.zafiro.app.ui.model.home.MessageActionsDisplay
import com.niki914.zafiro.app.ui.model.home.ModelCatalogStatus
import com.niki914.zafiro.app.ui.model.home.ModelEntry
import com.niki914.zafiro.business.application.ApplicationService
import com.niki914.zafiro.repo.UpdateCheckHolder
import com.niki914.zafiro.repo.XRepo
import com.niki914.zafiro.service.findService
import kotlinx.coroutines.launch

@Composable
fun HomePageContent(
    isCurrentPage: Boolean = true,
    selectedConversationId: String?,
    exactConversationSelection: Boolean,
    onConversationSelectionConsumed: (String) -> Unit,
    onActiveConversationChanged: (String?) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenModelSettings: () -> Unit,
    onOpenProjectSource: (String, String, Int) -> Unit = { _, _, _ -> },
    onOpenWorkspaceWorkbench: (String) -> Unit = {},
) {
    val viewModel = pageViewModel<HomeChatViewModel>()
    val recoveryDraft = stringResource(R.string.batch06_recovery_draft)
    val latestViewModel by rememberUpdatedState(viewModel)
    val latestOpenWorkspaceWorkbench by rememberUpdatedState(onOpenWorkspaceWorkbench)
    val latestOnOpenHistory by rememberUpdatedState(onOpenHistory)
    val latestOnConversationSelectionConsumed by rememberUpdatedState(
        onConversationSelectionConsumed
    )
    val latestOnActiveConversationChanged by rememberUpdatedState(onActiveConversationChanged)
    val uiState by viewModel.uiStateFlow.collectAsState()
    val latestUiState by rememberUpdatedState(uiState)
    val loadingConversation by rememberUpdatedState(uiState.isLoadingConversation)
    val latestIsCurrentPage by rememberUpdatedState(isCurrentPage)
    val composerFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val view = LocalView.current
    DisposableEffect(view, viewModel, isCurrentPage) {
        val lifecycle = if (isCurrentPage) view.findViewTreeLifecycleOwner()?.lifecycle else null
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.sendIntent(HomeChatIntent.CheckClearedDraftExpiry)
                viewModel.sendIntent(HomeChatIntent.RefreshWorkspace)
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    val attachToastContext = LocalContext.current
    LaunchedEffect(viewModel, keyboardController) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is HomeChatEffect.OpenWorkspaceWorkbench -> latestOpenWorkspaceWorkbench(effect.path)

                is HomeChatEffect.WorkspaceFailed -> Toast.makeText(
                    attachToastContext,
                    when (effect.reason) {
                        FileAttachReason.Unresolvable -> R.string.ui_home_workspace_invalid
                        FileAttachReason.NoPermission -> R.string.workspace_permission_lost
                        FileAttachReason.Unreadable -> R.string.ui_home_workspace_unavailable
                    },
                    Toast.LENGTH_LONG,
                ).show()

                HomeChatEffect.WorkspaceBusy -> Toast.makeText(
                    attachToastContext, R.string.ui_home_workspace_busy, Toast.LENGTH_SHORT,
                ).show()

                HomeChatEffect.TurnOptionsSaveFailed -> Toast.makeText(
                    attachToastContext, R.string.ui_home_task_options_save_failed, Toast.LENGTH_SHORT,
                ).show()

                HomeChatEffect.HistoryActionFailed -> Toast.makeText(
                    attachToastContext, R.string.read_change_failed, Toast.LENGTH_LONG,
                ).show()

                HomeChatEffect.FocusComposer -> {
                    if (latestIsCurrentPage && !latestUiState.isLoadingConversation && latestUiState.pendingApproval == null) {
                        composerFocusRequester.requestFocus()
                        keyboardController?.show()
                    }
                }

                HomeChatEffect.RestoreDraftOccupied -> Toast.makeText(
                    attachToastContext, R.string.chat_restore_draft_occupied, Toast.LENGTH_LONG,
                ).show()

                is HomeChatEffect.ContextNotice -> {
                    val message = when (effect.phase) {
                        ContextCompaction.Phase.Compacted -> R.string.chat_context_done
                        ContextCompaction.Phase.Pruned -> R.string.chat_context_pruned
                        ContextCompaction.Phase.Failed -> R.string.chat_context_failed
                        ContextCompaction.Phase.Cancelled -> R.string.chat_context_cancelled
                        else -> R.string.chat_context_unchanged
                    }
                    Toast.makeText(attachToastContext, message, Toast.LENGTH_LONG).show()
                }
                HomeChatEffect.EmptyInputAttempted -> Toast.makeText(
                    attachToastContext,
                    R.string.ui_toast_empty_input,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val alwaysShowActions by XRepo.alwaysShowMessageActionsSetting.collectAsState()
    val alwaysShowDetailedToolOutput by XRepo.alwaysShowDetailedToolOutputSetting.collectAsState()
    val actionsDisplay = if (alwaysShowActions) {
        MessageActionsDisplay.Always
    } else {
        MessageActionsDisplay.OnTap
    }
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val bookmarks by BookmarkRepository.items.collectAsState()
    LaunchedEffect(uiState.currentConversationId, uiState.turns.size) {
        val target = HomeTurnJump.consume(uiState.currentConversationId) ?: return@LaunchedEffect
        if (uiState.turns.isEmpty()) return@LaunchedEffect
        shouldFollowBottom = false
        listState.scrollToItem(target.coerceIn(0, uiState.turns.lastIndex))
    }
    val overscrollController = rememberLiquidOverscrollController()

    // Home 必须显式接管顶栏折叠信号：列表位置会由程序化驱动（自动贴底），且工具结果框
    // 自带滚动子树——两者都是壳层累积量看不见的位移；当向上超滚时，内容推入顶栏区，顶栏需变实体遮挡。
    ReportTitleBarCollapsed {
        listState.firstVisibleItemIndex > 0 ||
            listState.firstVisibleItemScrollOffset > 0 ||
            overscrollController.overscrollOffset.value < 0f
    }

    val imeBottom = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val navigationBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    var isComposerFocused by remember { mutableStateOf(false) }
    val effectiveImeBottom = if (isComposerFocused) imeBottom else 0.dp
    val isKeyboardActive = imeBottom > 0.dp || (isComposerFocused && uiState.input.isNotEmpty())
    LaunchedEffect(isKeyboardActive) {
        if (isKeyboardActive) {
            viewModel.sendIntent(HomeChatIntent.Warmup)
        }
    }
    val composerGap = 12.dp
    val composerBottomPadding = effectiveImeBottom.coerceAtLeast(navigationBottom)
    // 首帧按双行输入区预留空间，后续跟随实测高度。
    val composerHeight = remember { mutableStateOf(100.dp) }
    val lastTurn = uiState.turns.lastOrNull()
    // 贴底由「滚动位置 + contentPadding」共同决定：composer 几何（ime 动画、多行输入
    // 长高）变化时 padding 跟着变，也必须重新贴底，否则最后一条消息被 composer 遮住
    val bottomContentVersion = remember(
        uiState.turns.size,
        uiState.conversationVersion,
        lastTurn?.id,
        lastTurn?.blocks?.size,
        composerBottomPadding,
        composerHeight.value,
    ) {
        listOf(
            uiState.turns.size,
            uiState.conversationVersion,
            lastTurn?.id,
            lastTurn?.blocks?.size,
            composerBottomPadding,
            composerHeight.value,
        )
    }
    val isAtBottom by remember(listState) { derivedStateOf { listState.isAtHomeChatBottom } }
    val shouldFollowBottomState = key(uiState.replyViewportEpoch) {
        rememberScrollFollowState(
            interactionSource = listState.interactionSource,
            isScrollInProgress = { listState.isScrollInProgress },
            isAtEnd = { isAtBottom },
        )
    }
    var shouldFollowBottom by shouldFollowBottomState
    val dismissInputFocus = remember(focusManager, keyboardController) {
        {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    var readingAnchor by remember(uiState.currentConversationId, uiState.replyViewportEpoch) {
        mutableStateOf<Pair<Int, Int>?>(null)
    }
    LaunchedEffect(isCurrentPage, uiState.replyViewportEpoch) {
        if (!isCurrentPage) return@LaunchedEffect
        readingAnchor?.let { (index, offset) ->
            if (index in uiState.turns.indices) {
                shouldFollowBottom = false
                listState.scrollToItem(index, offset)
            }
        }
        snapshotFlow {
            if (shouldFollowBottom && listState.isAtHomeChatBottom) null
            else listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect { readingAnchor = it }
    }

    // 上翻时暂停，流式增量、输入框增高和键盘动画都不能把读者拉回底部。
    LaunchedEffect(uiState.currentConversationId, uiState.replyViewportEpoch, bottomContentVersion) {
        if (uiState.turns.isNotEmpty() && shouldFollowBottom && !listState.isScrollInProgress) {
            listState.scrollToItem(uiState.turns.size)
        }
    }
    LaunchedEffect(viewModel, isCurrentPage, listState, shouldFollowBottomState, uiState.replyViewportEpoch) {
        if (!isCurrentPage) return@LaunchedEffect
        val epoch = uiState.replyViewportEpoch
        snapshotFlow {
            when {
                loadingConversation -> null
                isAtBottom && (shouldFollowBottom || listState.isScrollInProgress) -> true
                !shouldFollowBottom && listState.canScrollForward -> false
                else -> null
            }
        }.collect { atLatest ->
            if (atLatest != null) viewModel.sendIntent(HomeChatIntent.ReplyViewportChanged(epoch, atLatest))
        }
    }
    LaunchedEffect(selectedConversationId, exactConversationSelection) {
        val id = selectedConversationId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        latestViewModel.sendIntent(HomeChatIntent.LoadConversation(id, exact = exactConversationSelection))
        latestOnConversationSelectionConsumed(id)
        TurnNotificationManager.cancelNotification(id)
    }
    LaunchedEffect(uiState.currentConversationId) {
        latestOnActiveConversationChanged(uiState.currentConversationId)
    }
    DisposableEffect(isCurrentPage, uiState.currentConversationId) {
        findService<ApplicationService>()?.setHomeChatActive(isCurrentPage)
        TurnNotificationManager.visibleConversationId =
            if (isCurrentPage) uiState.currentConversationId else null
        onDispose {
            findService<ApplicationService>()?.setHomeChatActive(false)
            if (TurnNotificationManager.visibleConversationId == uiState.currentConversationId) {
                TurnNotificationManager.visibleConversationId = null
            }
        }
    }
    LaunchedEffect(isCurrentPage, uiState.currentConversationId, uiState.isGenerating) {
        if (isCurrentPage && !uiState.isGenerating) {
            val id = uiState.currentConversationId
            if (!id.isNullOrBlank()) {
                latestViewModel.sendIntent(HomeChatIntent.ClearUnread(id))
            }
        }
    }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            latestViewModel.sendIntent(HomeChatIntent.DismissQuickSwitch)
        } else if (latestUiState.catalogStatus != ModelCatalogStatus.Loading) {
            latestViewModel.sendIntent(HomeChatIntent.RefreshConfigs)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (latestUiState.isQuickSwitchVisible) {
                latestViewModel.sendIntent(HomeChatIntent.DismissQuickSwitch)
            }
        }
    }


    var findOpen by remember(uiState.currentConversationId) { mutableStateOf(false) }
    HomeTopBarContribution(
        isQuickSwitchVisible = uiState.isQuickSwitchVisible,
        onDismissQuickSwitch = {
            latestViewModel.sendIntent(HomeChatIntent.DismissQuickSwitch)
        },
        onOpenHistory = latestOnOpenHistory,
        onFind = if (uiState.turns.isNotEmpty() && !uiState.isLoadingConversation && uiState.pendingApproval == null) {
            { dismissInputFocus(); findOpen = true }
        } else null,
        titleContent = {
            Text(
                text = uiState.currentConversationTitle?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.app_name),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )

    val openModel: () -> Unit = {
        dismissInputFocus()
        when (uiState.modelEntry) {
            ModelEntry.Setup -> onOpenModelSettings()
            ModelEntry.Retry -> viewModel.sendIntent(HomeChatIntent.RefreshConfigs)
            ModelEntry.Choose, ModelEntry.Ready -> viewModel.sendIntent(HomeChatIntent.OpenQuickSwitch)
            ModelEntry.Loading -> Unit
        }
    }

    HomePageContentBody(
        uiState = uiState,
        isCurrentPage = isCurrentPage,
        actionsDisplay = actionsDisplay,
        listState = listState,
        overscrollController = overscrollController,
        composerBottomPadding = composerBottomPadding,
        composerGap = composerGap,
        keyboardActive = imeBottom > 0.dp,
        composerHeight = composerHeight,
        composerFocusRequester = composerFocusRequester,
        followBottom = shouldFollowBottomState,
        isAtBottom = isAtBottom,
        onContentTap = dismissInputFocus,
        onInputChange = { value ->
            viewModel.sendIntent(HomeChatIntent.EditInput(value, uiState.draftEpoch, uiState.currentConversationId))
        },
        onSlashIntent = viewModel::sendIntent,
        slashPageActive = isCurrentPage,
        onVoiceInput = { value -> viewModel.sendIntent(HomeChatIntent.InputChanged(value)) },
        onRestoreClearedDraft = { token -> viewModel.sendIntent(HomeChatIntent.RestoreClearedDraft(token)) },
        onSendClick = {
            val query = uiState.input.trim()
            val hasAttachments =
                uiState.pendingImages.isNotEmpty() || uiState.pendingFiles.isNotEmpty()
            if (query.isNotEmpty() || hasAttachments) {
                dismissInputFocus()
                shouldFollowBottom = true
            }
            viewModel.sendIntent(HomeChatIntent.Send)
        },
        onCompactContext = { viewModel.sendIntent(HomeChatIntent.CompactContext) },
        onContextAction = { viewModel.sendIntent(it) },
        findOpen = findOpen,
        onOpenProjectSource = onOpenProjectSource,
        onDismissFind = { findOpen = false },
        bookmarks = bookmarks,
        onPrepareRecovery = { viewModel.sendIntent(HomeChatIntent.PrepareRecoveryDraft(recoveryDraft, uiState.draftEpoch, uiState.currentConversationId)) },
        onStopClick = {
            viewModel.sendIntent(HomeChatIntent.StopGenerating)
        },
        modelSelector = {
            HomeQuickSwitchIsland(
                uiStateProvider = { uiState },
                onClick = openModel,
                onDismissRequest = { viewModel.sendIntent(HomeChatIntent.DismissQuickSwitch) },
                onManageModels = onOpenModelSettings,
                onSelectConfig = { viewModel.sendIntent(HomeChatIntent.SelectConfig(it)) },
                onSelectReasoningEffort = { viewModel.sendIntent(HomeChatIntent.SelectReasoningEffort(it)) },
            )
        },
        onModelClick = openModel,
        onRestoreFailedInput = { turnId ->
            viewModel.sendIntent(HomeChatIntent.RestoreFailedInput(turnId, uiState.currentConversationId))
        },
        pendingImages = uiState.pendingImages,
        pendingFiles = uiState.pendingFiles,
        onImportAttachments = { sources, epoch ->
            viewModel.sendIntent(HomeChatIntent.ImportAttachments(sources, epoch))
        },
        onRetryAttachments = { viewModel.sendIntent(HomeChatIntent.RetryAttachments) },
        onRemoveFailedAttachment = { viewModel.sendIntent(HomeChatIntent.RemoveFailedAttachment(it)) },
        onRemoveImage = { id ->
            viewModel.sendIntent(HomeChatIntent.ImageRemoved(id))
        },
        onRemoveFile = { id ->
            viewModel.sendIntent(HomeChatIntent.FileRemoved(id))
        },
        onWorkspaceSelected = { viewModel.sendIntent(HomeChatIntent.WorkspaceSelected(it)) },
        onRefreshWorkspace = { viewModel.sendIntent(HomeChatIntent.RefreshWorkspace) },
        onReauthorizeWorkspace = { viewModel.sendIntent(HomeChatIntent.ReauthorizeWorkspace) },
        onOpenWorkspaceWorkbench = { viewModel.sendIntent(HomeChatIntent.OpenWorkspaceWorkbench) },
        onClearWorkspace = { viewModel.sendIntent(HomeChatIntent.ClearWorkspace) },
        onToggleWorkflow = { viewModel.sendIntent(HomeChatIntent.ToggleWorkflow) },
        onToggleReasoningGuide = { viewModel.sendIntent(HomeChatIntent.ToggleReasoningGuide) },
        onComposerFocusChanged = { focused ->
            isComposerFocused = focused
        },
        onReGenerate = { id ->
            viewModel.sendIntent(HomeChatIntent.ReGenerateAt(id))
        },
        onFork = { id ->
            viewModel.sendIntent(HomeChatIntent.ForkAt(id))
        },
        onRewind = { id ->
            viewModel.sendIntent(HomeChatIntent.RewindAt(id))
        },
        expandedActionTurnId = uiState.expandedActionTurnId,
        expandedActionSource = uiState.expandedActionSource,
        activeThinkingKey = uiState.activeThinkingKey,
        onToggleActionRow = { turnId, source ->
            viewModel.sendIntent(
                HomeChatIntent.ToggleActionRow(turnId, source)
            )
        },
        turnBranches = uiState.turnBranches,
        onSwitchTurnBranch = { turnId, delta ->
            viewModel.sendIntent(HomeChatIntent.SwitchTurnBranch(turnId, delta))
        },
        alwaysShowDetailed = alwaysShowDetailedToolOutput,
        onToggleActionKey = { key, isExpanded ->
            viewModel.sendIntent(HomeChatIntent.ToggleActionKey(key, isExpanded))
        },
    )

    val updateCheckResult by UpdateCheckHolder.result.collectAsState()
    val dismissUpdateScope = rememberCoroutineScope()
    UpdateAvailableDialog(
        update = updateCheckResult,
        onDismiss = { dismissUpdateScope.launch { UpdateCheckHolder.dismiss() } },
    )

    when (val request = uiState.pendingApproval.takeIf { isCurrentPage && !uiState.isLoadingConversation && !uiState.isStopping }) {
        is ApprovalRequest.ToolExecution -> {
            ToolPermissionDialog(
                request = request,
                onAllow = { viewModel.sendIntent(HomeChatIntent.ResolveApproval(ApprovalDecision.Allow, request)) },
                onDeny = { viewModel.sendIntent(HomeChatIntent.ResolveApproval(ApprovalDecision.Deny, request)) },
                onStop = if ((uiState.taskStatus as? AgentState.WaitingApproval)?.canStop == true) ({
                    viewModel.sendIntent(HomeChatIntent.StopGenerating)
                }) else null,
            )
        }

        is ApprovalRequest.ScreenControlConsent -> {
            ScreenControlConsentDialog(
                request = request,
                onAgree = { viewModel.sendIntent(HomeChatIntent.ResolveApproval(ApprovalDecision.Allow, request)) },
                onDeny = { viewModel.sendIntent(HomeChatIntent.ResolveApproval(ApprovalDecision.Deny, request)) },
                onStop = if ((uiState.taskStatus as? AgentState.WaitingApproval)?.canStop == true) ({
                    viewModel.sendIntent(HomeChatIntent.StopGenerating)
                }) else null,
            )
        }

        null -> {}
    }
}
