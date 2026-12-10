package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.LiquidTextField
import com.niki914.uikit.infra.component.SettingsGroupCard
import com.niki914.uikit.infra.component.SettingsItemSurface
import com.niki914.uikit.infra.liquidScreenBottomPadding
import com.niki914.uikit.infra.liquidScreenTopPadding
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.conversation.ConversationSearchHit
import com.niki914.zafiro.app.conversation.ConversationTranscript
import com.niki914.zafiro.app.conversation.TranscriptRole
import com.niki914.zafiro.app.ui.model.conversation.ConversationHistoryUiState
import com.niki914.zafiro.app.ui.model.conversation.ConversationSearchScope

@Composable
internal fun ConversationHistorySearchContent(
    uiState: ConversationHistoryUiState,
    onQueryChange: (String) -> Unit,
    onScopeChange: (ConversationSearchScope) -> Unit,
    onOpenConversation: (String) -> Unit,
) {
    val term = remember(uiState.query) { ConversationTranscript.normalizeQuery(uiState.query) }
    Column(
        modifier = Modifier.fillMaxSize().imePadding()
            .padding(horizontal = 16.dp)
            .padding(top = liquidScreenTopPadding(16.dp)),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LiquidTextField(
            value = uiState.query,
            onValueChange = onQueryChange,
            placeholder = stringResource(R.string.ui_history_search_hint),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingContent = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingContent = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Clear, stringResource(R.string.ui_history_search_clear))
                    }
                }
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (scope in ConversationSearchScope.entries) {
                FilterChip(
                    selected = uiState.searchScope == scope,
                    onClick = { onScopeChange(scope) },
                    label = { Text(stringResource(scope.labelRes())) },
                )
            }
        }

        val hits = uiState.searchResults?.hits.orEmpty()
        val status = when {
            term.isEmpty() -> R.string.ui_history_search_prompt
            uiState.searchInProgress -> R.string.ui_history_search_loading
            uiState.searchFailed -> R.string.ui_history_search_failed
            hits.isEmpty() -> R.string.ui_history_search_empty
            else -> null
        }
        if (status != null) {
            SearchStatus(stringResource(status), Modifier.padding(bottom = liquidScreenBottomPadding()))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = liquidScreenBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(hits, key = { it.summary.id }) { hit ->
                    SearchHitCard(hit, term, onClick = { onOpenConversation(hit.summary.id) })
                }
                if (uiState.searchResults?.hasMore == true) {
                    item(key = "result_limit") {
                        SearchStatus(stringResource(R.string.ui_history_search_limited))
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchStatus(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = 4.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SearchHitCard(hit: ConversationSearchHit, term: String, onClick: () -> Unit) {
    val title = ConversationFormatter.sanitizeDisplayTitle(hit.summary.title)
        .ifBlank { stringResource(R.string.ui_conversation_history_untitled) }
    val highlight = MaterialTheme.colorScheme.secondaryContainer
    val highlightText = MaterialTheme.colorScheme.onSecondaryContainer
    val snippet = remember(hit.snippet, term, highlight, highlightText) {
        buildAnnotatedString {
            append(hit.snippet)
            val start = hit.snippet.indexOf(term, ignoreCase = true)
            if (term.isNotEmpty() && start >= 0) {
                addStyle(SpanStyle(color = highlightText, background = highlight), start, start + term.length)
            }
        }
    }
    SettingsGroupCard {
        SettingsItemSurface(onClick = onClick) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val roleLabel = when (hit.role) {
                    TranscriptRole.User -> R.string.ui_history_role_user
                    TranscriptRole.Assistant -> R.string.ui_history_role_assistant
                    null -> R.string.ui_history_search_title_match
                }
                Text(
                    stringResource(roleLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun ConversationSearchScope.labelRes(): Int = when (this) {
    ConversationSearchScope.All -> R.string.ui_history_search_all
    ConversationSearchScope.Pinned -> R.string.ui_history_search_pinned
    ConversationSearchScope.Unread -> R.string.ui_history_search_unread
}
