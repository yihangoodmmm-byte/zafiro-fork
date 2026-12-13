package com.niki914.zafiro.app.ui.chat.composable.body.custom

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.elements.MarkdownCodeBackground
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.chat.helper.honestCopyToClipboard
import kotlinx.coroutines.launch

/** 工具行不参与正文选择与横向滚动。换行只改变布局，复制始终使用完整原文。 */
@Composable
internal fun AssistantCodeBlock(
    code: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    language: String? = null,
) {
    var wrap by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val clipboard = LocalClipboard.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val markdownColors = LocalMarkdownColors.current
    MarkdownCodeBackground(
        color = markdownColors.codeBackground,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        showHeader = false,
        code = code,
    ) {
        Column(Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = language ?: stringResource(R.string.read_code),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconToggleButton(checked = wrap, onCheckedChange = { wrap = it }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.WrapText,
                            contentDescription = stringResource(R.string.read_wrap),
                            modifier = Modifier.size(19.dp),
                            tint = if (wrap) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        enabled = code.isNotBlank(),
                        onClick = { scope.launch { honestCopyToClipboard(code, clipboard, haptic) } },
                    ) {
                        Icon(Icons.Outlined.ContentCopy, stringResource(R.string.read_copy_code), Modifier.size(19.dp))
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)
            }
            Text(
                text = code,
                color = style.color.takeOrElse { markdownColors.text },
                style = style,
                softWrap = wrap,
                modifier = Modifier.fillMaxWidth()
                    .then(if (wrap) Modifier else Modifier.horizontalScroll(scroll))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}
