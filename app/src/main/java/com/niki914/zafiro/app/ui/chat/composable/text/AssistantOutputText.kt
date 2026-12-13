package com.niki914.zafiro.app.ui.chat.composable.text

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownCodeFence
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.elements.MarkdownCheckBox
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.MarkdownTypography
import com.mikepenz.markdown.model.rememberMarkdownState
import com.niki914.uikit.base.BaseTheme
import com.niki914.uikit.base.theme.LocalAppearancePrefs
import com.niki914.zafiro.app.ui.chat.composable.body.custom.AssistantCodeBlock
import com.niki914.zafiro.app.ui.content.AssistantMarkdownTable

val LocalMarkdownScale = compositionLocalOf { 1.0f }

/** 预览样张：同一句 hello 的多文字变体 + 字符表 + 符号，只做字形展示，不作阅读内容。 */
internal const val AssistantMarkdownPreviewText = """
# hello

HELLO 你好 こんにちは ПРИВЕТ HOLA 안녕하세요 ALLÔ CIAO

## ＡＢＣ あいう 日月山川

- ABCDEFGHIJKLMNOPQRSTUVWXYZ
- abcdefghijklmnopqrstuvwxyz
- 0123456789 ! ? . , : ; — … · « » 「 」 『 』
- あいうえお かきくけこ さしすせそ
- 天地玄黄 宇宙洪荒 日月盈昃 辰宿列张

### ▲ ● ■ ◆ ★ ♪ ⚡ ⌘

| A | あ | 永 |
| --- | --- | --- |
| B | か | 空 |
| Γ | さ | 海 |

> ! ? ¿ ¡ : ; ~ ≈ ≠ ∞ °

`Aa` **Aa** *Aa* あ 永 Ж Ω

```kotlin
val hello = "hello 你好 こんにちは ПРИВЕТ"
repeat(8) { print(hello) }
```
"""

@Composable
fun AssistantOutputText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val markdownState = rememberMarkdownState(content = text, retainState = true)

    SelectionContainer(modifier = modifier.fillMaxWidth()) {
        Markdown(
            markdownState = markdownState,
            modifier = Modifier.fillMaxWidth(),
            typography = assistantMarkdownTypography(),
            components = assistantMarkdownComponents(),
        )
    }
}

@Composable
private fun assistantMarkdownComponents(): MarkdownComponents = remember {
    markdownComponents(
        table = { model ->
            AssistantMarkdownTable(
                content = model.content,
                node = model.node,
                style = model.typography.table,
            )
        },
        codeFence = { model ->
            val fenceLabel = remember(model.content, model.node.startOffset) {
                val start = model.node.startOffset.coerceIn(0, model.content.length)
                val end = (start + 64).coerceAtMost(model.content.length)
                model.content.substring(start, end).substringBefore('\n')
                    .trimStart().dropWhile { it == '`' || it == '~' }.trim()
                    .takeWhile { !it.isWhitespace() }.takeIf { it.length in 1..24 }
            }
            MarkdownCodeFence(model.content, model.node, style = model.typography.code) { code, _, style ->
                AssistantCodeBlock(code = code, style = style, language = fenceLabel)
            }
        },
        codeBlock = { model ->
            MarkdownCodeBlock(model.content, model.node, style = model.typography.code) { code, _, style ->
                AssistantCodeBlock(code = code, style = style)
            }
        },
        checkbox = { model -> MarkdownCheckBox(model.content, model.node, model.typography.text) },
    )
}

@Composable
private fun assistantMarkdownTypography(
    scale: Float = LocalMarkdownScale.current,
): MarkdownTypography {
    val factor = scale * if (LocalAppearancePrefs.current.posterTypography) 1.15f else 1f
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = (17f * factor).sp,
        lineHeight = (27f * factor).sp,
        letterSpacing = 0.sp,
    )
    fun heading(size: Int, height: Int): TextStyle = bodyStyle.copy(
        fontSize = (size * factor).sp,
        lineHeight = (height * factor).sp,
        fontWeight = FontWeight.SemiBold,
    )
    val codeStyle = bodyStyle.copy(
        fontSize = (14f * factor).sp,
        lineHeight = (22f * factor).sp,
        fontFamily = FontFamily.Monospace,
    )
    return markdownTypography(
        h1 = heading(23, 32),
        h2 = heading(21, 30),
        h3 = heading(19, 28),
        h4 = heading(18, 27),
        h5 = heading(17, 26),
        h6 = heading(17, 26).copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        text = bodyStyle,
        code = codeStyle,
        inlineCode = codeStyle.copy(fontSize = (15f * factor).sp, lineHeight = bodyStyle.lineHeight),
        quote = bodyStyle.copy(
            fontSize = (16f * factor).sp,
            lineHeight = (25f * factor).sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        paragraph = bodyStyle,
        ordered = bodyStyle,
        bullet = bodyStyle,
        list = bodyStyle,
        table = bodyStyle.copy(fontSize = (15f * factor).sp, lineHeight = (22f * factor).sp),
    )
}

@Preview(
    name = "Assistant Markdown Preview",
    showBackground = true,
    widthDp = 420,
)
@Composable
private fun AssistantOutputTextPreview() {
    BaseTheme {
        AssistantOutputText(
            text = AssistantMarkdownPreviewText.trim(),
            modifier = Modifier.padding(16.dp),
        )
    }
}
