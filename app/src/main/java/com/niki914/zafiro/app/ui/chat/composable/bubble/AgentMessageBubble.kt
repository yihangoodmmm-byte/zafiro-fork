package com.niki914.zafiro.app.ui.chat.composable.bubble

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.shape.G2FieldShape

/** 对方气泡左右内收。 */
private val AgentBubblePadX = 14.dp

/** 对方气泡上下内收。 */
private val AgentBubblePadY = 10.dp

/**
 * 对方消息气泡容器：左上 / 右上 / 右下圆角，左下收窄成尾巴，与用户气泡右下收窄对称。
 *
 * 只做形状与底色，内容（Markdown 正文 / 工具输出）由调用方给，配色走 colorScheme，不引入新色。
 */
@Composable
internal fun AgentMessageBubble(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = G2FieldShape(
        topStart = AgentBubbleCorner,
        topEnd = AgentBubbleCorner,
        bottomEnd = AgentBubbleCorner,
        bottomStart = AgentBubbleTailCorner,
    )
    Column(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, shape)
            .padding(horizontal = AgentBubblePadX, vertical = AgentBubblePadY),
        content = content,
    )
}
