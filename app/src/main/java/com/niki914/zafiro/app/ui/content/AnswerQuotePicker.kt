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
import androidx.compose.ui.text.input.TextFieldValue
import com.niki914.uikit.infra.LiquidDialog
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.home.HomeChatIntent

@Composable
internal fun AnswerQuotePicker(
    text: String,
    draftEpoch: Int,
    conversationId: String?,
    onQuote: (HomeChatIntent) -> Unit,
) {
    var selection by remember(text, draftEpoch, conversationId) { mutableStateOf<TextFieldValue?>(null) }
    val title = stringResource(R.string.answer_quote_select)
    TextButton(onClick = { selection = TextFieldValue(text) }) { Text(title) }
    val value = selection ?: return
    val selected = value.text.substring(value.selection.min, value.selection.max)
    LiquidDialog(
        visible = true,
        onDismissRequest = { selection = null },
        accessibilityPaneTitle = title,
        title = { Text(title) },
        actions = {
            TextButton(enabled = selected.isNotBlank(), onClick = {
                onQuote(HomeChatIntent.QuoteSelection(selected, draftEpoch, conversationId))
                selection = null
            }) { Text(stringResource(R.string.answer_quote_insert)) }
        },
    ) {
        OutlinedTextField(value = value, onValueChange = { selection = it }, readOnly = true, maxLines = 8,
            label = { Text(stringResource(R.string.answer_quote_hint)) })
    }
}
