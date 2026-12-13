package com.niki914.zafiro.app.ui.chat.composable.bubble

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.niki914.zafiro.app.R
import com.niki914.zafiro.api.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 对方头像直径。 */
internal val AgentAvatarSize: Dp = 36.dp

/** 头像与消息体之间的水平间距。 */
private val AgentAvatarGap: Dp = 10.dp

/** 昵称与消息体之间的垂直间距。 */
private val AgentNameGap: Dp = 6.dp

/** 头像右下角小圆角（消息气泡左下收窄，与用户气泡右下收窄对称）。 */
internal val AgentBubbleCorner = 21.dp
internal val AgentBubbleTailCorner = 12.dp

/** 落盘路径 → 异步解码 ImageBitmap（IO dispatcher）；失败回 null，由调用方回退 emoji / 首字母。 */
@Composable
private fun rememberAvatarBitmap(path: String): ImageBitmap? =
    produceState<ImageBitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) {
            runCatchingCancellable {
                BitmapFactory.decodeFile(path)?.asImageBitmap()
            }.getOrNull()
        }
    }.value

/** 解析后的昵称：设置页留空时用默认名。 */
@Composable
internal fun resolvedAgentName(profile: AgentProfile = LocalAgentProfile.current): String {
    val fallback = stringResource(R.string.chat_agent_default_name)
    return profile.displayName.ifBlank { fallback }
}

/** 头像首字母：取昵称第一个非空白字符，大写。 */
private fun avatarInitial(name: String): String =
    name.trim().firstOrNull()?.uppercase() ?: "?"

/**
 * 对方头像：图片 > emoji > 首字母，三级回退，尺寸由调用方给。
 */
@Composable
internal fun AgentAvatar(
    modifier: Modifier = Modifier,
    size: Dp = AgentAvatarSize,
    profile: AgentProfile = LocalAgentProfile.current,
) {
    val colorScheme = MaterialTheme.colorScheme
    val name = resolvedAgentName(profile)
    val bitmap = if (profile.avatarPath.isNotBlank()) {
        rememberAvatarBitmap(profile.avatarPath)
    } else {
        null
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )

            profile.avatarEmoji.isNotBlank() -> Text(
                text = profile.avatarEmoji,
                style = MaterialTheme.typography.titleMedium,
            )

            else -> Text(
                text = avatarInitial(name),
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSecondaryContainer,
            )
        }
    }
}

/** 身份放在正文上方，表格与代码可使用整行宽度。 */
@Composable
internal fun AgentMessageRow(
    modifier: Modifier = Modifier,
    showName: Boolean = true,
    profile: AgentProfile = LocalAgentProfile.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AgentAvatar(size = 26.dp, profile = profile)
            if (showName) {
                Spacer(Modifier.width(AgentAvatarGap))
                Text(
                    text = resolvedAgentName(profile),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(AgentNameGap))
        content()
    }
}
