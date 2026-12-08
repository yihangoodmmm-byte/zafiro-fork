package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.zafiro.api.model.ContextCompaction
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.home.HomeChatIntent
import com.niki914.zafiro.app.ui.model.home.HomeChatUiState
import com.niki914.zafiro.repo.TokenCountText

@Composable
internal fun ContextOverviewSheet(
    visible: Boolean,
    uiState: HomeChatUiState,
    onDismiss: () -> Unit,
    onCompact: () -> Unit,
    onPreview: () -> Unit,
    onThreshold: () -> Unit,
) {
    OptionSheet(visible = visible, onDismissRequest = onDismiss, title = stringResource(R.string.chat_context_title)) { _ ->
        val model = uiState.displayConfig
        val usage = uiState.contextUsage?.takeIf { it.configId.isNullOrBlank() || it.configId == model?.id }
        val busy = uiState.isGenerating || uiState.isStopping || uiState.isLoadingConversation ||
            uiState.contextCompaction.phase == ContextCompaction.Phase.Running
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            model?.modelId?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            Text(usage?.let { stringResource(R.string.chat_context_current, it.usedTokens) }
                ?: stringResource(R.string.chat_context_unknown), style = MaterialTheme.typography.headlineSmall)
            (usage?.windowTokens ?: model?.declaredWindow)?.let { Text(stringResource(R.string.chat_context_window, it)) }
            val window = usage?.windowTokens ?: model?.declaredWindow
            val reply = (usage?.replyTokens?.toLong() ?: model?.declaredReply)?.let {
                if (window != null) it.coerceIn(1L, (window / 4).coerceAtLeast(1L)) else it
            }
            reply?.let { Text(stringResource(R.string.chat_context_reply, it)) }
            val source = usage?.windowSource ?: if (model?.declaredWindow != null) "user" else null
            val sourceLabel = when (source) {
                "user" -> R.string.chat_context_source_user
                "provider" -> R.string.chat_context_source_provider
                "openrouter" -> R.string.chat_context_source_catalog
                "default" -> R.string.chat_context_source_default
                else -> null
            }
            sourceLabel?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
            val threshold = usage?.compactionThresholdTokens
            TextButton(onClick = onThreshold, enabled = !busy) {
                Text(when {
                    threshold == null -> stringResource(R.string.ui_settings_runtime_compaction_threshold)
                    threshold == 0L -> stringResource(R.string.ui_settings_runtime_compaction_off)
                    else -> stringResource(R.string.chat_context_threshold_value, minOf(threshold, (window ?: threshold) - (reply ?: 0)))
                })
            }
            val maintenance = uiState.contextCompaction
            val phase = when (maintenance.phase) {
                ContextCompaction.Phase.Idle -> null
                ContextCompaction.Phase.Running -> R.string.chat_context_running
                ContextCompaction.Phase.Compacted -> R.string.chat_context_done
                ContextCompaction.Phase.Pruned -> R.string.chat_context_pruned
                ContextCompaction.Phase.Unchanged -> R.string.chat_context_unchanged
                ContextCompaction.Phase.Failed -> R.string.chat_context_failed
                ContextCompaction.Phase.Cancelled -> R.string.chat_context_cancelled
            }
            phase?.let { Text(stringResource(it)) }
            val before = maintenance.beforeTokens
            val after = maintenance.afterTokens
            if (before != null && after != null) Text(stringResource(R.string.chat_context_reduction, before, after))
            usage?.sessionTotals?.takeIf { it.recordedResponses > 0 }?.let {
                Text(stringResource(R.string.chat_session_response_count, it.responsesWithUsage, it.recordedResponses))
                if (it.responsesWithUsage > 0) {
                    Text(stringResource(R.string.chat_session_token_totals, it.promptTokens, it.outputTokens))
                    Text(stringResource(R.string.chat_session_cache_totals, it.cacheReadTokens, it.cacheWriteTokens))
                }
            }
            Text(stringResource(R.string.chat_context_estimate_note), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onPreview, enabled = usage != null && !busy) { Text(stringResource(R.string.chat_context_preview)) }
            TextButton(onClick = onCompact, enabled = !busy) { Text(stringResource(R.string.chat_context_compact)) }
        }
    }
}

@Composable
internal fun ContextDetailDialogs(uiState: HomeChatUiState, onAction: (HomeChatIntent) -> Unit) {
    val threshold = TokenCountText.parse(uiState.contextThresholdInput)
    val usage = uiState.contextUsage
    val capacity = usage?.let { it.windowTokens - (it.replyTokens?.toLong() ?: 4096L).coerceIn(1L, (it.windowTokens / 4).coerceAtLeast(1L)) }
    val maximum = minOf(2_000_000L, capacity ?: 2_000_000L)
    InputLiquidDialog(
        visible = uiState.contextThresholdVisible,
        onDismissRequest = { onAction(HomeChatIntent.CloseContextThreshold) },
        title = stringResource(R.string.ui_settings_runtime_compaction_threshold),
        value = uiState.contextThresholdInput,
        onValueChange = { onAction(HomeChatIntent.EditContextThreshold(it)) },
        placeholder = "80000",
        hint = stringResource(R.string.chat_context_threshold_hint),
        positiveButtonText = stringResource(R.string.chat_context_save),
        positiveEnabled = threshold == 0L || threshold != null && threshold in 1_024L..maximum,
        onPositiveClick = { onAction(HomeChatIntent.SaveContextThreshold) },
    )
    OptionSheet(
        visible = uiState.contextPreviewVisible,
        onDismissRequest = { onAction(HomeChatIntent.CloseContextPreview) },
        title = stringResource(R.string.chat_context_preview),
    ) { _ ->
        val preview = uiState.contextPreview
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(horizontal = 24.dp)) {
            if (preview == null) item { Text(stringResource(R.string.chat_context_unknown)) }
            else {
                item { Text(stringResource(R.string.chat_context_system_tokens, preview.systemTokens)) }
                item { Text(stringResource(R.string.chat_context_tool_tokens, preview.toolTokens)) }
                item { Text(stringResource(R.string.chat_context_history_tokens, preview.historyTokens)) }
                item { Text(stringResource(R.string.chat_context_draft_tokens, preview.draftTokens)) }
                item { Text(stringResource(R.string.chat_context_attachment_tokens, preview.attachmentTokens)) }
                item { Text(stringResource(R.string.chat_context_preview_note), style = MaterialTheme.typography.bodySmall) }
                items(preview.content.chunked(4096)) { chunk ->
                    SelectionContainer { Text(chunk, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}
