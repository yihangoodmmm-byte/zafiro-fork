package com.niki914.zafiro.app.ui.content

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.ConfirmationLiquidDialog
import com.niki914.uikit.infra.component.SettingsGroupCard
import com.niki914.uikit.infra.liquidScreenBottomPadding
import com.niki914.uikit.infra.liquidScreenTopPadding
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.CONVERSATION_TRASH_KEEP_DAYS
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryUiState

@Composable
internal fun ConversationTrashContent(
    state: ConversationHistoryUiState,
    onRetry: () -> Unit,
    onRestore: (String) -> Unit,
    onPurge: (String) -> Unit,
    onDismissPurge: () -> Unit,
    onConfirmPurge: () -> Unit,
) {
    val context = LocalContext.current
    val untitled = stringResource(R.string.ui_conversation_history_untitled)
    val purgeLabel = stringResource(R.string.ui_history_trash_purge)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = liquidScreenTopPadding(24.dp), bottom = liquidScreenBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text(stringResource(R.string.ui_history_trash_retention, CONVERSATION_TRASH_KEEP_DAYS)) }
        if (state.trashActionError) {
            item {
                Text(stringResource(R.string.ui_history_trash_error), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.ui_history_trash_reload)) }
            }
        }
        if (state.trashLoading) {
            item { Text(stringResource(R.string.ui_conversation_history_loading)) }
        } else if (state.trashedConversations.isEmpty() && !state.trashActionError) {
            item { Text(stringResource(R.string.ui_history_trash_empty)) }
        }
        items(state.trashedConversations, key = { it.summary.rootId }) { item ->
            val title = ConversationFormatter.sanitizeDisplayTitle(item.summary.title).ifBlank { untitled }
            val date = DateUtils.formatDateTime(context, item.deletedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
            SettingsGroupCard {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(date, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onRestore(item.summary.rootId) }) {
                            Text(stringResource(R.string.ui_history_trash_restore))
                        }
                        TextButton(onClick = { onPurge(item.summary.rootId) }) { Text(purgeLabel) }
                    }
                }
            }
        }
    }
    val candidate = state.purgeCandidate
    ConfirmationLiquidDialog(
        visible = candidate != null,
        onDismissRequest = onDismissPurge,
        title = purgeLabel,
        text = stringResource(R.string.ui_history_trash_purge_prompt,
            candidate?.summary?.title?.let(ConversationFormatter::sanitizeDisplayTitle)?.ifBlank { untitled } ?: untitled),
        negativeButtonText = stringResource(R.string.dialog_cancel),
        positiveButtonText = purgeLabel,
        onNegativeClick = onDismissPurge,
        onPositiveClick = onConfirmPurge,
    )
}
