package com.niki914.zafiro.app.ui.content

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.niki914.uikit.infra.LiquidDialog
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.home.HomeChatTurn

@Composable
internal fun ConversationFindDialog(turns: List<HomeChatTurn>, onDismiss: () -> Unit, onJump: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    val needle = query.trim()
    val matches = remember(turns, needle) {
        if (needle.isEmpty()) emptyList() else turns.mapIndexedNotNull { index, turn ->
            val hit = sequenceOf(turn.userText, turn.replyText()).firstOrNull { it.contains(needle, ignoreCase = true) }
            hit?.let { index to it.drop((it.indexOf(needle, ignoreCase = true) - 35).coerceAtLeast(0)).take(130) }
        }
    }
    val title = stringResource(R.string.qw_find)
    LiquidDialog(visible = true, onDismissRequest = onDismiss, accessibilityPaneTitle = title, title = { Text(title) }) {
        OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(title) })
        if (needle.isNotEmpty() && matches.isEmpty()) Text(stringResource(R.string.qw_no_matches))
        matches.forEach { (index, snippet) -> TextButton(onClick = { onJump(index) }) { Text(snippet) } }
    }
}
