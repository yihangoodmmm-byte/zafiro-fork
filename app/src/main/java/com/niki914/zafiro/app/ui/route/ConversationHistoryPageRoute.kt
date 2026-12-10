package com.niki914.zafiro.app.ui.route

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.niki914.uikit.infra.ConfirmationLiquidDialog
import com.niki914.uikit.infra.nav.pageViewModel
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.PageBackHandler
import com.niki914.zafiro.app.ui.PageChromeContribution
import com.niki914.zafiro.app.ui.PageChromeMenuItem
import com.niki914.zafiro.app.ui.RegisterPageChrome
import com.niki914.zafiro.app.ui.content.ConversationHistoryPageContent
import com.niki914.zafiro.app.ui.content.ConversationHistorySearchContent
import com.niki914.zafiro.app.ui.content.ConversationTrashContent
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryEffect
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryIntent
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryViewModel
import com.niki914.zafiro.app.ui.nav.TextTitle
import com.niki914.zafiro.app.ui.nav.TopBarActionSpec

@Composable
internal fun ConversationHistoryPageRoute(
    activeConversationId: String?,
    onBack: () -> Unit,
    onConversationSelected: (String) -> Unit,
    onCurrentConversationDeleted: suspend (String) -> Unit,
) {
    val viewModel = pageViewModel<ConversationHistoryViewModel>()
    val uiState by viewModel.uiStateFlow.collectAsState()
    val latestContext by rememberUpdatedState(LocalContext.current)
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        viewModel.sendIntent(ConversationHistoryIntent.SaveExport(uri))
    }
    val trashLabel = stringResource(R.string.ui_history_trash_title)
    val closeTrashLabel = stringResource(R.string.ui_history_trash_close)
    val searchLabel = stringResource(R.string.ui_history_search_title)
    val closeSearchLabel = stringResource(R.string.ui_history_search_close)
    val latestOnBack by rememberUpdatedState(onBack)
    val latestOnConversationSelected by rememberUpdatedState(onConversationSelected)
    val latestOnCurrentConversationDeleted by rememberUpdatedState(onCurrentConversationDeleted)
    val deleteLabel = stringResource(R.string.ui_conversation_action_delete)
    val pinLabel = stringResource(R.string.ui_conversation_action_pin)
    val unpinLabel = stringResource(R.string.ui_conversation_action_unpin)
    val selectionCountTitle = stringResource(
        R.string.ui_conversation_selection_count,
        uiState.selectedIds.size,
    )

    LaunchedEffect(viewModel) {
        viewModel.sendIntent(ConversationHistoryIntent.Load)
    }
    LaunchedEffect(viewModel, activeConversationId) {
        viewModel.sendIntent(ConversationHistoryIntent.SetActiveConversation(activeConversationId))
    }
    LaunchedEffect(viewModel) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is ConversationHistoryEffect.ShowExportMessage ->
                    Toast.makeText(latestContext, effect.resourceId, Toast.LENGTH_LONG).show()

                is ConversationHistoryEffect.OpenConversation ->
                    latestOnConversationSelected(effect.id)

                // 活动会话的删除由宿主（ZafiroApp）执行，完成后回报结果，再走与普通删除一致的收尾。
                is ConversationHistoryEffect.DeleteActiveConversation ->
                    runCatchingCancellable { latestOnCurrentConversationDeleted(effect.id) }
                        .onSuccess {
                            viewModel.sendIntent(
                                ConversationHistoryIntent.ActiveConversationDeleted(effect.id),
                            )
                        }
                        .onFailure { throwable ->
                            viewModel.sendIntent(
                                ConversationHistoryIntent.DeleteFailed(
                                    throwable.message ?: throwable::class.java.simpleName,
                                ),
                            )
                        }
            }
        }
    }

    LaunchedEffect(uiState.exportReady) {
        if (uiState.exportReady) {
            viewModel.sendIntent(ConversationHistoryIntent.ExportPickerLaunched)
            try {
                exportLauncher.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "text/markdown"
                    putExtra(Intent.EXTRA_TITLE, "zafiro-conversation.md")
                })
            } catch (_: ActivityNotFoundException) {
                viewModel.sendIntent(ConversationHistoryIntent.ExportPickerUnavailable)
            } catch (_: SecurityException) {
                viewModel.sendIntent(ConversationHistoryIntent.ExportPickerUnavailable)
            }
        }
    }

    // 选择态只在列表有内容时进入才有意义；加载 / 出错时不给入口。
    val canEnterSelection =
        uiState.conversations.isNotEmpty() && !uiState.isLoading && uiState.errorMessage == null
    val pageChromeContribution = remember(
        uiState.selecting,
        uiState.searching,
        uiState.trashOpen,
        trashLabel,
        closeTrashLabel,
        canEnterSelection,
        searchLabel,
        closeSearchLabel,
        selectionCountTitle,
        deleteLabel,
        pinLabel,
        unpinLabel,
    ) {
        if (uiState.trashOpen) {
            PageChromeContribution(
                titleSpec = TextTitle(trashLabel),
                rightAction = TopBarActionSpec(
                    icon = Icons.Default.Close,
                    onClick = { viewModel.sendIntent(ConversationHistoryIntent.CloseTrash) },
                    contentDescription = closeTrashLabel,
                ),
                backHandler = PageBackHandler(
                    shouldConsumeBack = { true },
                    onConsumeBack = { viewModel.sendIntent(ConversationHistoryIntent.CloseTrash) },
                ),
            )
        } else if (uiState.searching) {
            PageChromeContribution(
                titleSpec = TextTitle(searchLabel),
                rightAction = TopBarActionSpec(
                    icon = Icons.Default.Close,
                    onClick = { viewModel.sendIntent(ConversationHistoryIntent.CloseSearch) },
                    contentDescription = closeSearchLabel,
                ),
                backHandler = PageBackHandler(
                    shouldConsumeBack = { true },
                    onConsumeBack = { viewModel.sendIntent(ConversationHistoryIntent.CloseSearch) },
                ),
            )
        } else if (uiState.selecting) {
            PageChromeContribution(
                titleSpec = TextTitle(selectionCountTitle),
                leftAction = TopBarActionSpec(
                    icon = Icons.Default.Close,
                    onClick = { viewModel.sendIntent(ConversationHistoryIntent.ExitSelection) },
                    contentDescription = "Close Button",
                ),
                menuItems = listOf(
                    PageChromeMenuItem(
                        key = "delete",
                        title = deleteLabel,
                        onClick = { viewModel.sendIntent(ConversationHistoryIntent.RequestBatchDelete) },
                    ),
                    PageChromeMenuItem(
                        key = "pin",
                        title = pinLabel,
                        onClick = {
                            viewModel.sendIntent(
                                ConversationHistoryIntent.BatchSetPinned(
                                    true
                                )
                            )
                        },
                    ),
                    PageChromeMenuItem(
                        key = "unpin",
                        title = unpinLabel,
                        onClick = {
                            viewModel.sendIntent(
                                ConversationHistoryIntent.BatchSetPinned(
                                    false
                                )
                            )
                        },
                    ),
                ),
                backHandler = PageBackHandler(
                    shouldConsumeBack = { true },
                    onConsumeBack = { viewModel.sendIntent(ConversationHistoryIntent.ExitSelection) },
                ),
            )
        } else {
            PageChromeContribution(
                leftAction = if (canEnterSelection) {
                    TopBarActionSpec(
                        icon = Icons.Default.Checklist,
                        onClick = { viewModel.sendIntent(ConversationHistoryIntent.EnterSelection) },
                        contentDescription = "Select Button",
                    )
                } else {
                    null
                },
                rightAction = TopBarActionSpec(
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    onClick = { latestOnBack() },
                    contentDescription = "Back Button",
                ),
                backHandler = PageBackHandler(
                    shouldConsumeBack = { true },
                    onConsumeBack = { latestOnBack() },
                ),
            )
        }
    }
    RegisterPageChrome(pageChromeContribution)

    val openConversation: (String) -> Unit = { id ->
        viewModel.sendIntent(ConversationHistoryIntent.ClearUnread(id))
        latestOnConversationSelected(id)
    }
    if (uiState.trashOpen) {
        ConversationTrashContent(
            state = uiState,
            onRetry = { viewModel.sendIntent(ConversationHistoryIntent.OpenTrash) },
            onRestore = { viewModel.sendIntent(ConversationHistoryIntent.RestoreTrash(it)) },
            onPurge = { viewModel.sendIntent(ConversationHistoryIntent.RequestPurge(it)) },
            onDismissPurge = { viewModel.sendIntent(ConversationHistoryIntent.DismissPurge) },
            onConfirmPurge = { viewModel.sendIntent(ConversationHistoryIntent.ConfirmPurge) },
        )
        return
    }
    if (uiState.searching) {
        ConversationHistorySearchContent(
            uiState = uiState,
            onQueryChange = { viewModel.sendIntent(ConversationHistoryIntent.Search(it)) },
            onScopeChange = { viewModel.sendIntent(ConversationHistoryIntent.SetSearchScope(it)) },
            onOpenConversation = openConversation,
        )
        return
    }

    ConversationHistoryPageContent(
        uiState = uiState,
        onOpenTrash = { viewModel.sendIntent(ConversationHistoryIntent.OpenTrash) },
        onConversationClick = openConversation,
        onOpenSearch = { viewModel.sendIntent(ConversationHistoryIntent.OpenSearch) },
        onExport = { viewModel.sendIntent(ConversationHistoryIntent.RequestExport(it)) },
        onConversationDelete = { id ->
            viewModel.sendIntent(ConversationHistoryIntent.Delete(id))
        },
        onConversationRename = { id, newTitle ->
            viewModel.sendIntent(ConversationHistoryIntent.Rename(id, newTitle))
        },
        onConversationFork = { id ->
            viewModel.sendIntent(ConversationHistoryIntent.Fork(id))
        },
        onConversationPin = { id, pinned ->
            viewModel.sendIntent(ConversationHistoryIntent.SetPinned(id, pinned))
        },
        onConversationToggleSelection = { id ->
            viewModel.sendIntent(ConversationHistoryIntent.ToggleSelection(id))
        },
        onConfirmBatchDelete = {
            viewModel.sendIntent(ConversationHistoryIntent.ConfirmBatchDelete)
        },
        onDismissBatchDelete = {
            viewModel.sendIntent(ConversationHistoryIntent.DismissBatchDeleteConfirmation)
        },
    )
    val dismissExport = { viewModel.sendIntent(ConversationHistoryIntent.DismissExport) }
    ConfirmationLiquidDialog(
        visible = uiState.exportConfirmationId != null,
        onDismissRequest = dismissExport,
        title = stringResource(R.string.ui_history_export_action),
        text = stringResource(R.string.ui_history_export_description),
        negativeButtonText = stringResource(R.string.dialog_cancel),
        positiveButtonText = stringResource(R.string.ui_history_export_continue),
        onNegativeClick = dismissExport,
        onPositiveClick = { viewModel.sendIntent(ConversationHistoryIntent.ConfirmExport) },
    )
}
