package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.ConfirmationLiquidDialog
import com.niki914.uikit.infra.LiquidDialog
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.uikit.infra.component.SettingsGroupCard
import com.niki914.uikit.infra.liquidScreenBottomPadding
import com.niki914.uikit.infra.liquidScreenTopPadding
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryUiState

@Composable
internal fun ConversationHistoryPageContent(
    uiState: ConversationHistoryUiState,
    onConversationClick: (String) -> Unit,
    onConversationDelete: (String) -> Unit,
    onConversationToggleSelection: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onExport: (String) -> Unit,
    onConversationRename: ((String, String) -> Unit)? = null,
    onConversationFork: ((String) -> Unit)? = null,
    onConversationPin: ((String, Boolean) -> Unit)? = null,
    onConfirmBatchDelete: (() -> Unit)? = null,
    onDismissBatchDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onOpenTrash: (() -> Unit)? = null,
) {
    var sheetConversation by remember { mutableStateOf<ConversationSummary?>(null) }
    var renamingConversation by remember { mutableStateOf<ConversationSummary?>(null) }
    var deleteConfirmation by remember { mutableStateOf<ConversationSummary?>(null) }
    val pinnedIdSet = remember(uiState.pinnedConversations) {
        uiState.pinnedConversations.map { it.id }.toSet()
    }

    when {
        uiState.isLoading -> ConversationHistoryMessageContent(
            title = stringResource(R.string.ui_conversation_history_loading),
            modifier = modifier,
        )

        uiState.errorMessage != null -> ConversationHistoryMessageContent(
            title = stringResource(R.string.ui_conversation_history_error_title),
            body = uiState.errorMessage,
            modifier = modifier,
        )

        uiState.conversations.isEmpty() -> ConversationHistoryMessageContent(
            title = stringResource(R.string.ui_conversation_history_empty_title),
            body = stringResource(R.string.ui_conversation_history_empty_body),
            modifier = modifier,
            onOpenTrash = onOpenTrash,
        )

        else -> ConversationHistoryListContent(
            conversations = uiState.conversations,
            pinnedConversations = uiState.pinnedConversations,
            runStates = uiState.runStates,
            activeConversationId = uiState.activeConversationId,
            deleteErrorMessage = uiState.deleteErrorMessage,
            selecting = uiState.selecting,
            selectedIds = uiState.selectedIds,
            onConversationClick = onConversationClick,
            onConversationToggleSelection = onConversationToggleSelection,
            onOpenSearch = onOpenSearch,
            onOpenTrash = onOpenTrash,
            onConversationLongClick = { conversation ->
                sheetConversation = conversation
            },
            modifier = modifier,
        )
    }

    // 底部选项单 (OptionSheet)：载入、分叉、重命名、删除
    OptionSheet(
        visible = sheetConversation != null && renamingConversation == null && deleteConfirmation == null,
        onDismissRequest = { sheetConversation = null },
        title = sheetConversation?.let {
            ConversationFormatter.sanitizeDisplayTitle(it.title).ifBlank {
                stringResource(R.string.ui_conversation_history_untitled)
            }
        },
    ) { dismissThen ->
        OptionRow(
            title = stringResource(R.string.ui_conversation_action_load),
            leadingContent = {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
            },
            onClick = {
                val target = sheetConversation
                dismissThen {
                    sheetConversation = null
                    target?.let { onConversationClick(it.id) }
                }
            },
        )
        if (onConversationFork != null) {
            OptionRow(
                title = stringResource(R.string.ui_conversation_action_fork),
                leadingContent = {
                    Icon(Icons.AutoMirrored.Filled.CallSplit, contentDescription = null)
                },
                onClick = {
                    val target = sheetConversation
                    dismissThen {
                        sheetConversation = null
                        target?.let { onConversationFork(it.id) }
                    }
                },
            )
        }
        if (onConversationPin != null) {
            val sheetId = sheetConversation?.id
            val isPinned = sheetId != null && sheetId in pinnedIdSet
            OptionRow(
                title = stringResource(
                    if (isPinned) {
                        R.string.ui_conversation_action_unpin
                    } else {
                        R.string.ui_conversation_action_pin
                    },
                ),
                leadingContent = {
                    Icon(Icons.Default.PushPin, contentDescription = null)
                },
                onClick = {
                    val target = sheetConversation
                    dismissThen {
                        sheetConversation = null
                        target?.let { onConversationPin(it.id, !isPinned) }
                    }
                },
            )
        }
        if (!uiState.exportInProgress) {
            OptionRow(
                title = stringResource(R.string.ui_history_export_action),
                leadingContent = { Icon(Icons.Default.SaveAlt, contentDescription = null) },
                onClick = {
                    val target = sheetConversation
                    dismissThen {
                        sheetConversation = null
                        target?.let { onExport(it.id) }
                    }
                },
            )
        }
        OptionRow(
            title = stringResource(R.string.ui_conversation_action_rename),
            leadingContent = {
                Icon(Icons.Default.Edit, contentDescription = null)
            },
            onClick = {
                val target = sheetConversation
                dismissThen {
                    sheetConversation = target
                    renamingConversation = target
                }
            },
        )
        OptionRow(
            title = stringResource(R.string.ui_conversation_action_delete),
            leadingContent = {
                Icon(Icons.Default.Delete, contentDescription = null)
            },
            onClick = {
                val target = sheetConversation
                dismissThen {
                    sheetConversation = target
                    deleteConfirmation = target
                }
            },
        )
    }

    // 重命名对话框 (LiquidDialog)
    ConversationRenameDialog(
        conversation = renamingConversation,
        onDismissRequest = {
            renamingConversation = null
        },
        onConfirmClick = { conversation, newTitle ->
            renamingConversation = null
            sheetConversation = null
            onConversationRename?.invoke(conversation.id, newTitle)
        },
    )

    // 删除确认对话框 (ConfirmationLiquidDialog)
    ConversationDeleteConfirmationDialog(
        conversation = deleteConfirmation,
        onDismissRequest = {
            deleteConfirmation = null
        },
        onConfirmClick = { conversation ->
            deleteConfirmation = null
            sheetConversation = null
            onConversationDelete(conversation.id)
        },
    )

    // 批量删除确认对话框 (ConfirmationLiquidDialog)
    ConversationBatchDeleteConfirmationDialog(
        visible = uiState.showBatchDeleteConfirmation,
        count = uiState.selectedIds.size,
        onDismissRequest = { onDismissBatchDelete?.invoke() },
        onConfirmClick = { onConfirmBatchDelete?.invoke() },
    )
}

@Composable
private fun ConversationHistoryMessageContent(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    onOpenTrash: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = liquidScreenTopPadding(24.dp), bottom = liquidScreenBottomPadding()),
        contentAlignment = Alignment.TopCenter,
    ) {
        SettingsGroupCard {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (!body.isNullOrBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                if (onOpenTrash != null) {
                    TextButton(onClick = onOpenTrash) { Text(stringResource(R.string.ui_history_trash_title)) }
                }
            }
        }
    }
}
