package com.niki914.zafiro.app.ui.chat.composable.bubble

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 对方（助手）的展示资料。全部来自设置页，落盘在 AppStateSettings。
 *
 * @param displayName 昵称；空串 = 用默认名。
 * @param avatarEmoji 头像 emoji；空串 = 回退首字母。
 * @param avatarPath 头像图片绝对路径；空串 = 无图片（优先于 emoji）。
 */
data class AgentProfile(
    val displayName: String = "",
    val avatarEmoji: String = "",
    val avatarPath: String = "",
)

/** 全局对方资料单一来源，由 ZafiroApp 提供。 */
val LocalAgentProfile: ProvidableCompositionLocal<AgentProfile> =
    staticCompositionLocalOf { AgentProfile() }

/** 助手输出是否用聊天消息样式（false = 回退终端块样式）。 */
val LocalChatMessageStyle: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { true }
