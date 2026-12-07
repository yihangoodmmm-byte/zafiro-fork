package com.niki914.zafiro.app.ui.content

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.LiquidTextField
import com.niki914.uikit.infra.component.SettingsGroupCard
import com.niki914.uikit.infra.liquidScreenBottomPadding
import com.niki914.uikit.infra.liquidScreenTopPadding
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.chat.composable.bubble.AgentAvatar
import com.niki914.zafiro.app.ui.chat.composable.bubble.AgentProfile
import com.niki914.zafiro.repo.XRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 头像 emoji 候选。 */
private val AvatarEmojiOptions = listOf(
    "🤖", "🧠", "🦊", "🐱", "🐼", "🦉", "🐙", "🦄", "🌙", "⚡", "🔥", "🌊",
)

/** 昵称长度上限（超出截断，避免挤压气泡）。 */
private const val MaxNicknameLength = 24

/**
 * 把相册 URI 复制进应用私有目录，返回绝对路径；失败回空串。
 * 头像只存一份，重复选择直接覆盖。
 */
private suspend fun copyAvatarToFiles(context: android.content.Context, uri: Uri): String =
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "avatars").apply { mkdirs() }
            val target = File(dir, "agent_avatar")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching ""
            target.absolutePath
        }.getOrDefault("")
    }

/**
 * 对方资料：昵称 + 头像（emoji 或相册图片）。改动即时落盘并热更新到聊天流。
 */
@Composable
fun AgentProfilePageContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val displayName by XRepo.agentDisplayNameSetting.collectAsState()
    val avatarEmoji by XRepo.agentAvatarEmojiSetting.collectAsState()
    val avatarPath by XRepo.agentAvatarPathSetting.collectAsState()

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val path = copyAvatarToFiles(context, uri)
            if (path.isNotBlank()) {
                XRepo.setAgentAvatarPath(path)
                XRepo.setAgentAvatarEmoji("")
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                top = liquidScreenTopPadding(16.dp),
                bottom = liquidScreenBottomPadding(120.dp),
            )
            .padding(horizontal = 16.dp),
    ) {
        // 预览：与聊天流里完全一致的头像 + 昵称
        SettingsGroupCard(title = stringResource(R.string.ui_agent_profile_preview)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AgentAvatar(
                    size = 56.dp,
                    profile = AgentProfile(displayName, avatarEmoji, avatarPath),
                )
                Spacer(modifier = Modifier.size(12.dp))
                Text(
                    text = displayName.ifBlank { stringResource(R.string.chat_agent_default_name) },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsGroupCard(title = stringResource(R.string.ui_agent_profile_nickname)) {
            LiquidTextField(
                value = displayName,
                onValueChange = { next ->
                    scope.launch { XRepo.setAgentDisplayName(next.take(MaxNicknameLength)) }
                },
                placeholder = stringResource(R.string.chat_agent_default_name),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsGroupCard(title = stringResource(R.string.ui_agent_profile_avatar_emoji)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                AvatarEmojiOptions.chunked(6).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { emoji ->
                            val selected = emoji == avatarEmoji && avatarPath.isBlank()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        }
                                    )
                                    .clickable {
                                        scope.launch {
                                            XRepo.setAgentAvatarPath("")
                                            XRepo.setAgentAvatarEmoji(emoji)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = emoji, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsGroupCard(title = stringResource(R.string.ui_agent_profile_avatar_image)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { picker.launch("image/*") }) {
                    Text(stringResource(R.string.ui_agent_profile_avatar_pick))
                }
                TextButton(
                    onClick = {
                        scope.launch {
                            XRepo.setAgentAvatarPath("")
                            XRepo.setAgentAvatarEmoji("")
                        }
                    },
                    enabled = avatarPath.isNotBlank() || avatarEmoji.isNotBlank(),
                ) {
                    Text(stringResource(R.string.ui_agent_profile_avatar_reset))
                }
            }
        }
    }
}
