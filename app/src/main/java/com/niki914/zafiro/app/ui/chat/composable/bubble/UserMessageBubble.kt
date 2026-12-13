package com.niki914.zafiro.app.ui.chat.composable.bubble

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.chat.helper.MiniCopyButton
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.shape.G2FieldShape

/** 连续问题的相接侧使用较小圆角；分组依据见 userBubblePosition。 */
enum class UserBubblePosition { Single, GroupFirst, GroupMid, GroupLast }

internal val UserBubbleCornerRadius = 21.dp

@Composable
fun UserMessageBubble(
    text: String,
    modifier: Modifier = Modifier,
    position: UserBubblePosition = UserBubblePosition.Single,
) {
    var expanded by remember(text) { mutableStateOf(false) }
    val hidden = (text.lineSequence().count() - 8).coerceAtLeast(0)
    val colors = MaterialTheme.colorScheme
    val joinAbove = position == UserBubblePosition.GroupMid || position == UserBubblePosition.GroupLast
    val joinBelow = position == UserBubblePosition.GroupMid || position == UserBubblePosition.GroupFirst
    val bubbleShape = G2FieldShape(
        topStart = UserBubbleCornerRadius,
        topEnd = if (joinAbove) 6.dp else UserBubbleCornerRadius,
        bottomEnd = if (joinBelow) 6.dp else 12.dp,
        bottomStart = UserBubbleCornerRadius,
    )

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = minOf(maxWidth * 0.86f, 520.dp))
                .clip(bubbleShape)
                .background(colors.primaryContainer)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            horizontalAlignment = Alignment.End,
        ) {
            SelectionContainer {
                Text(
                    text = if (!expanded && hidden > 0) text.lineSequence().take(8).joinToString("\n") else text,
                    style = MaterialTheme.typography.bodyLarge.copy(letterSpacing = 0.sp),
                    color = colors.onPrimaryContainer,
                    textAlign = TextAlign.Start,
                )
            }
            if (hidden > 0) MiniCopyButton(text = text)
            if (hidden > 0) TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) stringResource(R.string.qw_collapse) else pluralStringResource(R.plurals.qw_more_lines, hidden, hidden))
            }
        }
    }
}
