package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.uikit.infra.component.SettingsGroupCard
import com.niki914.uikit.infra.liquidScreenBottomPadding
import com.niki914.uikit.infra.liquidScreenTopPadding
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryIntent
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryUiState
import com.niki914.zafiro.app.ui.model.conversation.HistoryPanel

@Composable
internal fun ConversationHistoryPageContent(
    uiState: ConversationHistoryUiState,
    onConversationClick: (String) -> Unit,
    onIntent: (ConversationHistoryIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val openTrash: (() -> Unit)? = if (uiState.movingToTrash) null else {
        { onIntent(ConversationHistoryIntent.OpenTrash) }
    }
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when {
                uiState.isLoading -> ConversationHistoryMessageContent(
                    title = stringResource(R.string.ui_conversation_history_loading),
                )
                uiState.errorMessage != null -> ConversationHistoryMessageContent(
                    title = stringResource(R.string.ui_conversation_history_error_title),
                    onRetry = { onIntent(ConversationHistoryIntent.Load) },
                    onOpenTrash = openTrash,
                )
                uiState.conversations.isEmpty() -> ConversationHistoryMessageContent(
                    title = stringResource(R.string.ui_conversation_history_empty_title),
                    body = stringResource(R.string.ui_conversation_history_empty_body),
                    onOpenTrash = openTrash,
                )
                else -> ConversationHistoryListContent(
                    conversations = uiState.conversations,
                    pinnedConversations = uiState.pinnedConversations,
                    runStates = uiState.runStates,
                    activeConversationId = uiState.activeConversationId,
                    selecting = uiState.selecting,
                    selectedIds = uiState.selectedIds,
                    onConversationClick = onConversationClick,
                    onConversationToggleSelection = { onIntent(ConversationHistoryIntent.ToggleSelection(it)) },
                    onOpenSearch = { onIntent(ConversationHistoryIntent.OpenSearch) },
                    onOpenTrash = openTrash,
                    onConversationLongClick = { onIntent(ConversationHistoryIntent.ShowPanel(it.id, HistoryPanel.Options)) },
                )
            }
        }
        when {
            uiState.movingToTrash -> LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(bottom = liquidScreenBottomPadding()),
            )
            uiState.undoTargets.isNotEmpty() || uiState.deleteErrorMessage != null -> TrashResultBar(
                moved = uiState.undoTargets.size,
                hasFailure = uiState.deleteErrorMessage != null,
                onUndo = { onIntent(ConversationHistoryIntent.UndoTrash) },
                onDismiss = { onIntent(ConversationHistoryIntent.DismissUndo) },
            )
        }
    }

    val target = uiState.panelConversation
    val dismiss = { onIntent(ConversationHistoryIntent.ClosePanel) }
    if (target != null && uiState.panel == HistoryPanel.Options) {
        val pinned = uiState.pinnedConversations.any { it.id == target.rootId || it.id in target.versionIds }
        OptionSheet(
            visible = true,
            onDismissRequest = dismiss,
            title = ConversationFormatter.sanitizeDisplayTitle(target.title)
                .ifBlank { stringResource(R.string.ui_conversation_history_untitled) }.take(90),
            bodyModifier = Modifier.verticalScroll(rememberScrollState()),
        ) { dismissThen ->
            OptionRow(
                title = stringResource(if (pinned) R.string.ui_conversation_action_unpin else R.string.ui_conversation_action_pin),
                leadingContent = { Icon(Icons.Default.PushPin, null) },
                onClick = { dismissThen { onIntent(ConversationHistoryIntent.SetPinned(target.id, !pinned)) } },
            )
            OptionRow(
                title = stringResource(R.string.ui_conversation_action_rename),
                leadingContent = { Icon(Icons.Default.Edit, null) },
                onClick = { dismissThen { onIntent(ConversationHistoryIntent.ShowPanel(target.id, HistoryPanel.Rename)) } },
            )
            OptionRow(
                title = stringResource(R.string.ui_conversation_action_load),
                leadingContent = { Icon(Icons.AutoMirrored.Filled.Chat, null) },
                onClick = { dismissThen { onConversationClick(target.id) } },
            )
            OptionRow(
                title = stringResource(R.string.ui_conversation_action_fork),
                leadingContent = { Icon(Icons.AutoMirrored.Filled.CallSplit, null) },
                onClick = { dismissThen { onIntent(ConversationHistoryIntent.Fork(target.id)) } },
            )
            OptionRow(
                title = stringResource(R.string.ui_history_export_action),
                leadingContent = { Icon(Icons.Default.SaveAlt, null) },
                enabled = !uiState.exportInProgress,
                onClick = { dismissThen { onIntent(ConversationHistoryIntent.RequestExport(target.id)) } },
            )
            OptionRow(
                title = stringResource(R.string.library_move),
                enabled = !uiState.movingToTrash,
                leadingContent = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { dismissThen { onIntent(ConversationHistoryIntent.ShowPanel(target.id, HistoryPanel.Delete)) } },
            )
        }
    }
    ConversationHistoryDialogs(uiState, onIntent)
}

@Composable
private fun TrashResultBar(
    moved: Int,
    hasFailure: Boolean,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .padding(bottom = liquidScreenBottomPadding())
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            if (moved > 0) {
                Text(stringResource(R.string.library_moved, moved), style = MaterialTheme.typography.bodyMedium)
            }
            if (hasFailure) {
                Text(
                    stringResource(R.string.library_move_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (moved > 0) {
            TextButton(onClick = onUndo) { Text(stringResource(R.string.library_undo)) }
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, stringResource(R.string.library_done))
        }
    }
}

@Composable
private fun ConversationHistoryMessageContent(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    onOpenTrash: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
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
                if (onRetry != null) {
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.library_retry)) }
                }
                if (onOpenTrash != null) {
                    TextButton(onClick = onOpenTrash) { Text(stringResource(R.string.ui_history_trash_title)) }
                }
            }
        }
    }
}
