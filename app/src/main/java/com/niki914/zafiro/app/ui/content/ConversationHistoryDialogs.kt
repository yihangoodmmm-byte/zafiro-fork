package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.ConfirmationLiquidDialog
import com.niki914.uikit.infra.LiquidDialog
import com.niki914.uikit.infra.component.LiquidTextField
import com.niki914.uikit.infra.component.MaterialTintLiquidButton
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.conversation.ConversationSummary
import kotlinx.coroutines.delay

@Composable
internal fun ConversationRenameDialog(
    conversation: ConversationSummary?,
    onDismissRequest: () -> Unit,
    onConfirmClick: (ConversationSummary, String) -> Unit,
) {
    var retainedConversation by remember { mutableStateOf<ConversationSummary?>(null) }
    var titleInput by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(conversation) {
        if (conversation != null) {
            retainedConversation = conversation
            titleInput = ConversationFormatter.sanitizeDisplayTitle(conversation.title)
            delay(100)
            focusRequester.requestFocus()
        }
    }

    val activeConversation = conversation ?: retainedConversation

    LiquidDialog(
        visible = conversation != null,
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = stringResource(R.string.ui_conversation_rename_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        content = {
            Box(modifier = Modifier.padding(horizontal = 2.dp)) {
                Text(
                    text = stringResource(R.string.ui_conversation_rename_dialog_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LiquidTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                placeholder = stringResource(R.string.ui_conversation_rename_dialog_hint),
                singleLine = true,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        },
        actions = {
            MaterialTintLiquidButton(
                text = stringResource(R.string.ui_conversation_rename_dialog_cancel),
                onClick = onDismissRequest,
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
            MaterialTintLiquidButton(
                text = stringResource(R.string.ui_conversation_rename_dialog_confirm),
                enabled = titleInput.isNotBlank(),
                onClick = {
                    activeConversation?.let { onConfirmClick(it, titleInput.trim()) }
                },
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    )
}

@Composable
internal fun ConversationDeleteConfirmationDialog(
    conversation: ConversationSummary?,
    onDismissRequest: () -> Unit,
    onConfirmClick: (ConversationSummary) -> Unit,
) {
    var retainedConversation by remember { mutableStateOf<ConversationSummary?>(null) }
    LaunchedEffect(conversation) {
        if (conversation != null) {
            retainedConversation = conversation
        }
    }
    val activeConversation = conversation ?: retainedConversation
    val untitledConversation = stringResource(R.string.ui_conversation_history_untitled)
    val title = activeConversation?.title?.let { ConversationFormatter.sanitizeDisplayTitle(it) }
        ?.ifBlank { untitledConversation }
        .orEmpty()
    ConfirmationLiquidDialog(
        visible = conversation != null,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.ui_conversation_history_delete_dialog_title),
        text = stringResource(R.string.ui_conversation_history_delete_dialog_text, title),
        negativeButtonText = stringResource(R.string.ui_conversation_history_delete_dialog_cancel),
        positiveButtonText = stringResource(R.string.ui_conversation_history_delete_dialog_confirm),
        onNegativeClick = onDismissRequest,
        onPositiveClick = {
            activeConversation?.let(onConfirmClick)
        },
    )
}

@Composable
internal fun ConversationBatchDeleteConfirmationDialog(
    visible: Boolean,
    count: Int,
    onDismissRequest: () -> Unit,
    onConfirmClick: () -> Unit,
) {
    var retainedCount by remember { mutableStateOf(count) }
    LaunchedEffect(count) {
        if (count > 0) {
            retainedCount = count
        }
    }
    ConfirmationLiquidDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.ui_conversation_history_delete_dialog_title),
        text = stringResource(
            R.string.ui_conversation_history_batch_delete_dialog_text,
            retainedCount,
        ),
        negativeButtonText = stringResource(R.string.ui_conversation_history_delete_dialog_cancel),
        positiveButtonText = stringResource(R.string.ui_conversation_history_delete_dialog_confirm),
        onNegativeClick = onDismissRequest,
        onPositiveClick = onConfirmClick,
    )
}
