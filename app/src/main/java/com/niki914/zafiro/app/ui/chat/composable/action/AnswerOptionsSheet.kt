package com.niki914.zafiro.app.ui.chat.composable.action

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.TurnBranchState
import com.niki914.zafiro.app.ui.model.home.HomeChatTurn
import java.util.Locale

/** 只在用户打开时格式化分次用量，避免长工具链把正文和下一条提问隔开。 */
@Composable
internal fun AnswerOptionsSheet(
    turn: HomeChatTurn,
    canChangeHistory: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onFork: () -> Unit,
    onQuoteQuestion: () -> Unit,
    version: TurnBranchState? = null,
    onVersion: (Int) -> Unit = {},
    onShare: () -> Unit = {},
    bookmarked: Boolean = false,
    onBookmark: (() -> Unit)? = null,
) {
    OptionSheet(
        visible = true,
        title = stringResource(R.string.read_options),
        onDismissRequest = onDismiss,
        bodyModifier = Modifier.verticalScroll(rememberScrollState()),
    ) { dismissThen ->
        Text(
            text = stringResource(if (canChangeHistory) R.string.read_branch_hint else R.string.ui_toast_generating),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (turn.userText.isNotBlank()) {
            OptionRow(title = stringResource(R.string.quote_question), onClick = { dismissThen(onQuoteQuestion) })
        }
        if (onBookmark != null) {
            OptionRow(
                title = stringResource(if (bookmarked) R.string.quickwin_bookmark_remove else R.string.quickwin_bookmark_add),
                onClick = { dismissThen(onBookmark) },
            )
        }
        if (turn.replyText().isNotBlank()) {
            OptionRow(title = stringResource(R.string.qw_share), onClick = { dismissThen(onShare) })
        }
        if (version != null && version.total > 1 && version.variantConversationIds.size == version.total) {
            for (index in 1..version.total) {
                OptionRow(
                    title = stringResource(if (index == version.current) R.string.qw_version_current else R.string.qw_version, index),
                    enabled = canChangeHistory && index != version.current,
                    onClick = { dismissThen { onVersion(index - version.current) } },
                )
            }
        }
        if (turn.hasReplyText) {
            OptionRow(
                title = stringResource(R.string.chat_edit_answer),
                leadingContent = { Icon(Icons.Outlined.Edit, null) },
                enabled = canChangeHistory,
                onClick = { dismissThen(onEdit) },
            )
        }
        OptionRow(
            title = stringResource(R.string.read_fork),
            leadingContent = { Icon(Icons.AutoMirrored.Filled.CallSplit, null) },
            enabled = canChangeHistory,
            onClick = { dismissThen(onFork) },
        )
        if (turn.responseUsage.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.read_usage), style = MaterialTheme.typography.titleSmall)
                turn.responseUsage.forEachIndexed { index, usage ->
                    val rate = usage.tokensPerSecond?.let { String.format(Locale.getDefault(), "%.1f", it) }
                    val label = stringResource(
                        R.string.chat_response_token_usage, index + 1,
                        usage.inputTokens?.toString() ?: "—", usage.outputTokens, rate ?: "—",
                    )
                    Text(
                        text = if (usage.estimated) stringResource(R.string.chat_response_token_estimated, label) else label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}
