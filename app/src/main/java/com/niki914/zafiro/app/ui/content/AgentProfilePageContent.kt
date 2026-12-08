package com.niki914.zafiro.app.ui.content

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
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
import com.niki914.zafiro.api.util.runCatchingCancellable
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

private suspend fun copyAvatarToFiles(context: android.content.Context, uri: Uri): String =
    withContext(Dispatchers.IO) {
        runCatchingCancellable {
            writeAgentAvatar(File(context.filesDir, "avatars"), {
                context.contentResolver.openInputStream(uri)
            }) { file ->
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, options)
                options.outWidth > 0 && options.outHeight > 0
            }.absolutePath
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
            } else {
                Toast.makeText(context, R.string.ui_agent_profile_avatar_failed, Toast.LENGTH_SHORT).show()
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
        SettingsGroupCard(title = stringResource(R.string.ui_agent_profile_nickname)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AgentAvatar(
                    size = 56.dp,
                    profile = AgentProfile(displayName, avatarEmoji, avatarPath),
                )
                Spacer(modifier = Modifier.size(12.dp))
                LiquidTextField(
                    value = displayName,
                    onValueChange = { next ->
                        scope.launch { XRepo.setAgentDisplayName(next.take(MaxNicknameLength)) }
                    },
                    placeholder = stringResource(R.string.chat_agent_default_name),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsGroupCard(title = stringResource(R.string.ui_agent_profile_avatar)) {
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
