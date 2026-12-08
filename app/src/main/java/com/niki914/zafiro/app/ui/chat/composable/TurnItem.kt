package com.niki914.zafiro.app.ui.chat.composable

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.niki914.zafiro.app.R
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import java.util.Locale
import androidx.compose.ui.unit.dp
import com.niki914.zafiro.app.ui.chat.composable.section.SectionList
import com.niki914.zafiro.app.ui.chat.composable.section.WorkflowReportCard
import com.niki914.zafiro.app.ui.chat.model.TurnSection
import com.niki914.zafiro.app.ui.chat.model.TurnUiModel
import com.niki914.zafiro.app.ui.chat.composable.action.TurnActionRow
import com.niki914.zafiro.app.ui.chat.composable.attachment.HomeChatAttachmentRow
import com.niki914.zafiro.app.ui.chat.composable.bubble.AgentMessageRow
import com.niki914.zafiro.app.ui.chat.composable.bubble.LocalChatMessageStyle
import com.niki914.zafiro.app.ui.chat.composable.bubble.UserBubbleCornerRadius
import com.niki914.zafiro.app.ui.chat.composable.bubble.UserBubblePosition
import com.niki914.zafiro.app.ui.chat.composable.bubble.UserMessageBubble
import com.niki914.zafiro.app.ui.chat.composable.spacing.AssistantSectionSpacing
import com.niki914.zafiro.app.ui.chat.composable.spacing.AssistantToActionSpacing
import com.niki914.zafiro.app.ui.chat.composable.spacing.UserAttachmentToTextSpacing
import com.niki914.zafiro.app.ui.chat.composable.spacing.UserBubbleToActionSpacing
import com.niki914.zafiro.app.ui.chat.composable.spacing.UserToAssistantSpacing
import com.niki914.zafiro.app.ui.model.home.ActionSource
import com.niki914.zafiro.app.ui.model.home.MessageActionsDisplay

/**
 * Level 1: 回合分流器（TurnItem）。
 *
 * 严格分为两大分支：
 * 1. 用户输入流（UserTurnContent）
 * 2. 助手生成流（SectionList）
 */
@Composable
internal fun TurnItem(
    turn: TurnUiModel,
    userBubblePosition: UserBubblePosition = UserBubblePosition.Single,
    isUserGroupTail: Boolean = true,
    userRowEligible: Boolean = true,
    userGroupTappable: Boolean = true,
    userGroupText: String = turn.userText,
    showUserActionRow: Boolean = false,
    showAgentActionRow: Boolean = false,
    canToggleAgentAction: Boolean = true,
    actionsDisplay: MessageActionsDisplay = MessageActionsDisplay.OnTap,
    onContentTap: () -> Unit = {},
    onToggleUserAction: () -> Unit = {},
    onToggleAgentAction: () -> Unit = {},
    onCopyText: (String) -> Unit = {},
    onReGenerate: () -> Unit = {},
    onFork: () -> Unit = {},
    onRewind: () -> Unit = {},
    onReadAloud: (() -> Unit)? = null,
    isReadingAloud: Boolean = false,
    branchIndex: Int = 1,
    branchCount: Int = 1,
    onSwitchBranch: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
    isTurnActive: Boolean = false,
    onRestoreFailedInput: (() -> Unit)? = null,
) {
    val alwaysVisible = actionsDisplay == MessageActionsDisplay.Always
    val messageStyle = LocalChatMessageStyle.current

    Column(modifier = modifier.fillMaxWidth()) {
        // ── 1. 用户内容流 ──
        val hasAttachments = turn.userImages.isNotEmpty() || turn.userFiles.isNotEmpty()
        if (hasAttachments) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                HomeChatAttachmentRow(
                    images = turn.userImages,
                    files = turn.userFiles,
                    cardSize = 120.dp,
                    cornerRadius = UserBubbleCornerRadius,
                    modifier = Modifier.widthIn(max = maxWidth * 0.82f),
                )
            }
        }

        if (hasAttachments && turn.userText.isNotEmpty()) {
            UserAttachmentToTextSpacing()
        }

        if (turn.userText.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            onContentTap()
                            if (!alwaysVisible && userGroupTappable) {
                                onToggleUserAction()
                            }
                        },
                    ),
                contentAlignment = Alignment.CenterEnd,
            ) {
                UserMessageBubble(text = turn.userText, position = userBubblePosition)
            }
        }

        // 用户操作栏
        AnimatedVisibility(
            visible = isUserGroupTail && userRowEligible && (alwaysVisible || showUserActionRow),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                UserBubbleToActionSpacing()
                TurnActionRow(
                    source = ActionSource.User,
                    onCopy = { onCopyText(userGroupText) },
                    onReGenerate = onReGenerate,
                    onFork = onFork,
                    onRewind = onRewind,
                )
            }
        }

        // ── 2. 助手生成流 ──
        if (turn.sections.isNotEmpty() || turn.workflowReport != null) {
            UserToAssistantSpacing()
            val assistantStream: @Composable () -> Unit = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                turn.workflowReport?.let { report ->
                    WorkflowReportCard(report = report, active = isTurnActive)
                    if (turn.sections.isNotEmpty()) AssistantSectionSpacing()
                }
                SectionList(
                    sections = turn.sections,
                    onContentTap = {
                        onContentTap()
                        if (!alwaysVisible) {
                            onToggleAgentAction()
                        }
                    },
                )

                turn.responseUsage.forEachIndexed { index, usage ->
                    val input = usage.inputTokens?.toString() ?: "—"
                    val rate = usage.tokensPerSecond?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—"
                    val label = stringResource(R.string.chat_response_token_usage, index + 1, input, usage.outputTokens, rate)
                    Text(
                        text = if (usage.estimated) stringResource(R.string.chat_response_token_estimated, label) else label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (onRestoreFailedInput != null) {
                    TextButton(onClick = onRestoreFailedInput) {
                        Text(stringResource(R.string.chat_restore_failed_input))
                    }
                }

                // 助手操作栏：严格遵守完成态护栏（生成中绝不露出）
                AnimatedVisibility(
                    visible = canToggleAgentAction && (alwaysVisible || showAgentActionRow || isReadingAloud),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AssistantToActionSpacing()
                        TurnActionRow(
                            source = ActionSource.Agent,
                            onCopy = {
                                val allText = turn.sections
                                    .filterIsInstance<TurnSection.Text>()
                                    .joinToString("\n\n") { it.text }
                                onCopyText(allText)
                            },
                            onReGenerate = onReGenerate,
                            onFork = onFork,
                            onRewind = onRewind,
                            onReadAloud = onReadAloud,
                            isReadingAloud = isReadingAloud,
                            branchIndex = branchIndex,
                            branchCount = branchCount,
                            onSwitchBranch = onSwitchBranch,
                        )
                    }
                }
            }
            }
            if (messageStyle) {
                AgentMessageRow { assistantStream() }
            } else {
                assistantStream()
            }
        }
    }
}
